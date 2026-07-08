package com.spy.advancedchatv2.managers;

import com.spy.advancedchatv2.AdvancedChatv2;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Loads blocked words and IP/domain patterns from block.yml.
 * All checks are in-memory — zero file I/O during gameplay.
 */
public class ChatFilterManager {

    private final AdvancedChatv2 plugin;

    // Plain lowercase word list (e.g. "buy", "discord.gg")
    private final List<String> blockedWords = new ArrayList<>();

    // Regex patterns for IP addresses and domain extensions
    private final List<Pattern> domainPatterns = new ArrayList<>();

    public ChatFilterManager(AdvancedChatv2 plugin) {
        this.plugin = plugin;
    }

    public void load() {
        blockedWords.clear();
        domainPatterns.clear();

        File blockFile = new File(plugin.getDataFolder(), "block.yml");
        FileConfiguration cfg = YamlConfiguration.loadConfiguration(blockFile);

        // Load plain blocked words
        List<String> words = cfg.getStringList("blocked-words");
        for (String w : words) {
            if (w != null && !w.isEmpty()) {
                blockedWords.add(w.toLowerCase(Locale.ROOT).trim());
            }
        }

        // Load domain extensions and build regex for each
        List<String> extensions = cfg.getStringList("blocked-extensions");
        for (String ext : extensions) {
            if (ext == null || ext.isEmpty()) continue;
            // Matches any word followed by the extension, e.g. "something.com"
            // Pattern: \S+\.ext(\b|/) — word chars + dot + extension
            String escaped = Pattern.quote(ext.toLowerCase(Locale.ROOT).trim().replaceFirst("^\\.", ""));
            domainPatterns.add(Pattern.compile(
                    "\\S+\\." + escaped + "(\\s|/|$|,|!|\\?)",
                    Pattern.CASE_INSENSITIVE
            ));
        }

        // Always include a broad IP pattern: e.g. 192.168.1.1
        domainPatterns.add(Pattern.compile(
                "\\b(\\d{1,3}\\.){3}\\d{1,3}\\b"
        ));

        plugin.getLogger().info("ChatFilter loaded: " + blockedWords.size() +
                " words, " + domainPatterns.size() + " patterns (incl. IP).");
    }

    /**
     * Returns true if the message should be blocked.
     * Called from async chat event — must be thread-safe (read-only after load).
     */
    public boolean isBlocked(String message) {
        String lower = message.toLowerCase(Locale.ROOT);

        // Check plain blocked words (substring match)
        for (String word : blockedWords) {
            if (lower.contains(word)) return true;
        }

        // Check domain/IP patterns
        for (Pattern pattern : domainPatterns) {
            // Append space so trailing-end pattern matches at end of string
            if (pattern.matcher(lower + " ").find()) return true;
        }

        return false;
    }
}
