package com.spy.advancedchatv2.commands;

import com.spy.advancedchatv2.AdvancedChatv2;
import com.spy.advancedchatv2.managers.PlayerDataManager;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class ChatToggleCommand implements CommandExecutor {

    private final AdvancedChatv2 plugin;
    private final PlayerDataManager dataManager;

    public ChatToggleCommand(AdvancedChatv2 plugin) {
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

        if (!player.hasPermission("advancedchat.toggle")) {
            player.sendMessage(colorize(plugin.getConfig().getString(
                    "messages.no-permission", "&cYou do not have permission to use this command.")));
            return true;
        }

        boolean nowDisabled = dataManager.toggleChat(player.getUniqueId());

        if (nowDisabled) {
            player.sendMessage(colorize(plugin.getConfig().getString(
                    "messages.chat-disabled",
                    "&aChat has been &cdisabled&a. You will no longer see public chat.")));
        } else {
            player.sendMessage(colorize(plugin.getConfig().getString(
                    "messages.chat-enabled",
                    "&aChat has been &aenabled&a. You can now see public chat again.")));
        }

        // Save async so the toggle persists even if the server crashes later
        dataManager.saveAsync();
        return true;
    }

    private String colorize(String text) {
        return text.replace("&", "\u00a7");
    }
}
