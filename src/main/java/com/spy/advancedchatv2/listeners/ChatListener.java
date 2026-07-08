package com.spy.advancedchatv2.listeners;

import com.spy.advancedchatv2.AdvancedChatv2;
import com.spy.advancedchatv2.managers.ChatFilterManager;
import com.spy.advancedchatv2.managers.PlayerDataManager;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Iterator;
import java.util.UUID;

public class ChatListener implements Listener {

    private final AdvancedChatv2 plugin;
    private final PlayerDataManager dataManager;
    private final ChatFilterManager filterManager;

    public ChatListener(AdvancedChatv2 plugin) {
        this.plugin = plugin;
        this.dataManager = plugin.getPlayerDataManager();
        this.filterManager = plugin.getChatFilterManager();
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChat(AsyncPlayerChatEvent event) {
        Player sender = event.getPlayer();
        String message = event.getMessage();

        // ── 1. Ad / filter check ──────────────────────────────────────────────
        if (filterManager.isBlocked(message)) {
            // Only block if sender does not have bypass permission
            if (!sender.hasPermission("advancedchat.bypass.filter")) {
                event.setCancelled(true);
                String blocked = plugin.getConfig().getString(
                        "messages.filter-blocked",
                        "&cYour message was blocked because it contains advertising or restricted content."
                );
                sender.sendMessage(colorize(blocked));
                return;
            }
        }

        // ── 2. Per-recipient: remove those who have chat disabled or ignored sender ──
        UUID senderUUID = sender.getUniqueId();
        Iterator<Player> it = event.getRecipients().iterator();
        while (it.hasNext()) {
            Player recipient = it.next();
            UUID recipientUUID = recipient.getUniqueId();

            // Skip the sender themselves — they always see their own message
            if (recipientUUID.equals(senderUUID)) continue;

            // Remove recipient if they have chat toggled off
            if (dataManager.isChatDisabled(recipientUUID)) {
                it.remove();
                continue;
            }

            // Remove recipient if they are ignoring the sender
            if (dataManager.isIgnoring(recipientUUID, senderUUID)) {
                it.remove();
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        // Async save when a player leaves — no main-thread lag
        dataManager.saveAsync();
    }

    private String colorize(String text) {
        return text.replace("&", "\u00a7");
    }
}
