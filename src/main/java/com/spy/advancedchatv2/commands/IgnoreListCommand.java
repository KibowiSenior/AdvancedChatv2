package com.spy.advancedchatv2.commands;

import com.spy.advancedchatv2.AdvancedChatv2;
import com.spy.advancedchatv2.managers.PlayerDataManager;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class IgnoreListCommand implements CommandExecutor {

    private final AdvancedChatv2 plugin;
    private final PlayerDataManager dataManager;

    public IgnoreListCommand(AdvancedChatv2 plugin) {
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

        Set<UUID> list = dataManager.getIgnoreList(player.getUniqueId());

        if (list.isEmpty()) {
            player.sendMessage(colorize(plugin.getConfig().getString(
                    "messages.ignorelist-empty",
                    "&eYou are not ignoring anyone. Use &f/ignore <player> &eto ignore someone.")));
            return true;
        }

        // Resolve UUIDs to names — use Bukkit's cache (no blocking I/O)
        List<String> names = new ArrayList<>();
        for (UUID uuid : list) {
            @SuppressWarnings("deprecation")
            OfflinePlayer op = Bukkit.getOfflinePlayer(uuid);
            String name = op.getName();
            names.add(name != null ? name : uuid.toString());
        }
        Collections.sort(names);

        String header = colorize(plugin.getConfig().getString(
                "messages.ignorelist-header",
                "&8&m----&r &eIgnored Players &7(" + list.size() + ") &8&m----"));
        // Replace size placeholder if present
        header = header.replace("{size}", String.valueOf(list.size()));

        String entryFormat = colorize(plugin.getConfig().getString(
                "messages.ignorelist-entry", "&7- &f{player}"));

        String footer = colorize(plugin.getConfig().getString(
                "messages.ignorelist-footer",
                "&8&m----&r &7Use &f/ignore <player> &7to unignore &8&m----"));

        player.sendMessage(header);
        for (String name : names) {
            player.sendMessage(entryFormat.replace("{player}", name));
        }
        player.sendMessage(footer);

        return true;
    }

    private String colorize(String text) {
        return text.replace("&", "\u00a7");
    }
}
