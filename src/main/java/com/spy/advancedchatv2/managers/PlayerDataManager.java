package com.spy.advancedchatv2.managers;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.spy.advancedchatv2.AdvancedChatv2;
import org.bukkit.scheduler.BukkitRunnable;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Manages per-player chat-toggle and ignore lists.
 *
 * Thread-safety model:
 * - {@code chatDisabled} and {@code ignored} use ConcurrentHashMap-backed sets/maps,
 *   so they are safe to read from the async chat event thread and write from the
 *   main thread simultaneously without explicit locking.
 * - Persistence snapshots are taken from these concurrent structures; snapshot
 *   iteration is safe because ConcurrentHashMap iterators are weakly-consistent
 *   (no ConcurrentModificationException, and captures state at snapshot time).
 * - A monotonic {@code saveSerial} counter ensures that, if multiple async saves
 *   are queued (e.g. many players quitting rapidly), only the most-recent snapshot
 *   is ever written — stale/out-of-order writes are silently dropped.
 *
 * JSON structure:
 * {
 *   "chatDisabled": ["uuid", ...],
 *   "ignored": { "observer-uuid": ["target-uuid", ...] }
 * }
 */
public class PlayerDataManager {

    private final AdvancedChatv2 plugin;
    private final File dataFile;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();

    // ── Thread-safe in-memory state ───────────────────────────────────────────

    /** UUIDs of players who have toggled chat OFF. */
    private final Set<UUID> chatDisabled =
            Collections.newSetFromMap(new ConcurrentHashMap<UUID, Boolean>());

    /**
     * Key   = observer UUID
     * Value = concurrent set of ignored target UUIDs
     */
    private final ConcurrentHashMap<UUID, Set<UUID>> ignored = new ConcurrentHashMap<>();

    /**
     * Monotonically increasing counter.  Each saveAsync() call increments it
     * and captures the new value.  The async write task only commits if the
     * counter has not been incremented again by the time it runs — ensuring
     * that older snapshots never overwrite newer ones.
     */
    private final AtomicLong saveSerial = new AtomicLong(0);

    // ─────────────────────────────────────────────────────────────────────────

    public PlayerDataManager(AdvancedChatv2 plugin) {
        this.plugin = plugin;
        this.dataFile = new File(plugin.getDataFolder(), "playerdata.json");
    }

    // ── Public API — O(1), zero I/O, safe from any thread ────────────────────

    /** Returns true if the player has toggled their chat OFF. */
    public boolean isChatDisabled(UUID uuid) {
        return chatDisabled.contains(uuid);
    }

    /**
     * Toggles chat visibility for the player.
     * @return true  if chat is now DISABLED (player will not see chat)
     *         false if chat is now ENABLED
     */
    public boolean toggleChat(UUID uuid) {
        if (chatDisabled.contains(uuid)) {
            chatDisabled.remove(uuid);
            return false;
        }
        chatDisabled.add(uuid);
        return true;
    }

    /** Returns true if {@code observer} is currently ignoring {@code target}. */
    public boolean isIgnoring(UUID observer, UUID target) {
        Set<UUID> list = ignored.get(observer);
        return list != null && list.contains(target);
    }

    /**
     * Toggles ignore status.
     * @return true  if {@code target} is now ignored
     *         false if {@code target} is no longer ignored
     */
    public boolean toggleIgnore(UUID observer, UUID target) {
        Set<UUID> list = ignored.computeIfAbsent(observer,
                k -> Collections.newSetFromMap(new ConcurrentHashMap<UUID, Boolean>()));
        if (list.contains(target)) {
            list.remove(target);
            // Clean up: remove the map entry entirely when the list is empty,
            // so observers with no ignores don't occupy memory indefinitely.
            if (list.isEmpty()) ignored.remove(observer, list);
            return false;
        }
        list.add(target);
        return true;
    }

    /**
     * Returns an unmodifiable snapshot of the ignore list for {@code observer}.
     * Always returns a non-null set (empty if no one is ignored).
     * Safe to call from any thread.
     */
    public Set<UUID> getIgnoreList(UUID observer) {
        Set<UUID> list = ignored.get(observer);
        if (list == null || list.isEmpty()) return Collections.emptySet();
        return Collections.unmodifiableSet(new HashSet<>(list));
    }

    // ── Persistence ───────────────────────────────────────────────────────────

    /**
     * Loads data from disk.  Called once on plugin enable — main thread only.
     */
    public void load() {
        if (!dataFile.exists()) return;
        try (BufferedReader reader = new BufferedReader(new FileReader(dataFile))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) sb.append(line);

            JsonObject root = JsonParser.parseString(sb.toString()).getAsJsonObject();

            if (root.has("chatDisabled")) {
                for (JsonElement el : root.getAsJsonArray("chatDisabled")) {
                    chatDisabled.add(UUID.fromString(el.getAsString()));
                }
            }

            if (root.has("ignored")) {
                JsonObject ignoredObj = root.getAsJsonObject("ignored");
                for (String observerStr : ignoredObj.keySet()) {
                    UUID observer = UUID.fromString(observerStr);
                    Set<UUID> targets =
                            Collections.newSetFromMap(new ConcurrentHashMap<UUID, Boolean>());
                    for (JsonElement el : ignoredObj.getAsJsonArray(observerStr)) {
                        targets.add(UUID.fromString(el.getAsString()));
                    }
                    if (!targets.isEmpty()) ignored.put(observer, targets);
                }
            }

            plugin.getLogger().info("PlayerData loaded: " + chatDisabled.size() +
                    " chat-disabled, " + ignored.size() + " ignore lists.");
        } catch (Exception e) {
            plugin.getLogger().warning("Failed to load playerdata.json: " + e.getMessage());
        }
    }

    /**
     * Async save — safe to call from any event (e.g. player quit, command).
     *
     * Takes a snapshot of current state immediately (on the calling thread),
     * then schedules a write task.  The write is skipped if a newer snapshot
     * has been queued before the task executes, preventing stale overwrites.
     */
    public void saveAsync() {
        // Snapshot on the calling thread (safe; concurrent collections)
        final Set<UUID> disabledSnap = new HashSet<>(chatDisabled);
        final Map<UUID, Set<UUID>> ignoredSnap = new HashMap<>();
        for (Map.Entry<UUID, Set<UUID>> entry : ignored.entrySet()) {
            Set<UUID> copy = new HashSet<>(entry.getValue());
            if (!copy.isEmpty()) ignoredSnap.put(entry.getKey(), copy);
        }

        // Claim a serial number for this save attempt
        final long serial = saveSerial.incrementAndGet();

        new BukkitRunnable() {
            @Override
            public void run() {
                // Drop this write if a newer save has already been queued
                if (saveSerial.get() != serial) return;
                writeJson(disabledSnap, ignoredSnap);
            }
        }.runTaskAsynchronously(plugin);
    }

    /**
     * Sync save — must be called on the main thread (used in onDisable).
     * Increments the serial so any in-flight async writes will be discarded,
     * then writes the definitive final state synchronously.
     */
    public void save() {
        // Invalidate any pending async writes
        saveSerial.incrementAndGet();
        writeJson(new HashSet<>(chatDisabled), snapshotIgnored());
    }

    // ── Private helpers ───────────────────────────────────────────────────────

    private Map<UUID, Set<UUID>> snapshotIgnored() {
        Map<UUID, Set<UUID>> snap = new HashMap<>();
        for (Map.Entry<UUID, Set<UUID>> entry : ignored.entrySet()) {
            Set<UUID> copy = new HashSet<>(entry.getValue());
            if (!copy.isEmpty()) snap.put(entry.getKey(), copy);
        }
        return snap;
    }

    private void writeJson(Set<UUID> disabledSnap, Map<UUID, Set<UUID>> ignoredSnap) {
        try {
            plugin.getDataFolder().mkdirs();

            JsonObject root = new JsonObject();

            JsonArray disabledArr = new JsonArray();
            for (UUID uuid : disabledSnap) disabledArr.add(uuid.toString());
            root.add("chatDisabled", disabledArr);

            JsonObject ignoredObj = new JsonObject();
            for (Map.Entry<UUID, Set<UUID>> entry : ignoredSnap.entrySet()) {
                JsonArray targets = new JsonArray();
                for (UUID t : entry.getValue()) targets.add(t.toString());
                ignoredObj.add(entry.getKey().toString(), targets);
            }
            root.add("ignored", ignoredObj);

            try (BufferedWriter writer = new BufferedWriter(new FileWriter(dataFile))) {
                writer.write(gson.toJson(root));
            }
        } catch (IOException e) {
            plugin.getLogger().warning("Failed to save playerdata.json: " + e.getMessage());
        }
    }
}
