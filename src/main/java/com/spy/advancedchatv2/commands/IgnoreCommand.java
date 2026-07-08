package com.spy.advancedchatv2.commands;

import com.spy.advancedchatv2.AdvancedChatv2;
import com.spy.advancedchatv2.managers.PlayerDataManager;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

public class IgnoreCommand implements CommandExecutor, TabCompleter {

    private final AdvancedChatv2 plugin;
    private final PlayerDataManager dataManager;

    public IgnoreCommand(AdvancedChatv2 plugin) {
        this.plugin = plugin;
        this.dataManager = plugin.getPlayerDataManager();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage(colorize(plugin.getConfig().getString(
                    "messages.players-only", "&cOnly players can use this command.")));
            return true;
        }

        Player player = (Player) sender;

        if (!player.hasPermission("advancedchat.ignore")) {
            player.sendMessage(colorize(plugin.getConfig().getString(
                    "messages.no-permission", "&cYou do not have permission to use this command.")));
            return true;
        }

        if (args.length < 1) {
            player.sendMessage(colorize(plugin.getConfig().getString(
                    "messages.ignore-usage", "&eUsage: &f/ignore <player>")));
            return true;
        }

        String targetName = args[0];

        // Allow ignoring offline players by name (look up from Bukkit cache)
        @SuppressWarnings("deprecation")
        OfflinePlayer target = Bukkit.getOfflinePlayer(targetName);

        if (!target.hasPlayedBefore() && !target.isOnline()) {
            player.sendMessage(colorize(plugin.getConfig().getString(
                    "messages.player-not-found",
                    "&cPlayer &f{player} &cwas not found.").replace("{player}", targetName)));
            return true;
        }

        if (target.getUniqueId().equals(player.getUniqueId())) {
            player.sendMessage(colorize(plugin.getConfig().getString(
                    "messages.ignore-self", "&cYou cannot ignore yourself.")));
            return true;
        }

        boolean nowIgnored = dataManager.toggleIgnore(player.getUniqueId(), target.getUniqueId());

        String targetDisplay = target.getName() != null ? target.getName() : targetName;
        if (nowIgnored) {
            player.sendMessage(colorize(plugin.getConfig().getString(
                    "messages.now-ignoring",
                    "&aYou are now ignoring &f{player}&a's chat.")
                    .replace("{player}", targetDisplay)));
        } else {
            player.sendMessage(colorize(plugin.getConfig().getString(
                    "messages.no-longer-ignoring",
                    "&aYou are no longer ignoring &f{player}&a's chat.")
                    .replace("{player}", targetDisplay)));
        }

        dataManager.saveAsync();
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> suggestions = new ArrayList<>();
        if (args.length == 1) {
            String partial = args[0].toLowerCase();
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (!p.equals(sender) && p.getName().toLowerCase().startsWith(partial)) {
                    suggestions.add(p.getName());
                }
            }
        }
        return suggestions;
    }

    private String colorize(String text) {
        return text.replace("&", "\u00a7");
    }
}
