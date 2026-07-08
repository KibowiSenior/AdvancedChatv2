package com.spy.advancedchatv2;

import com.spy.advancedchatv2.commands.ChatToggleCommand;
import com.spy.advancedchatv2.commands.IgnoreCommand;
import com.spy.advancedchatv2.commands.IgnoreListCommand;
import com.spy.advancedchatv2.listeners.ChatListener;
import com.spy.advancedchatv2.managers.ChatFilterManager;
import com.spy.advancedchatv2.managers.PlayerDataManager;
import org.bukkit.plugin.java.JavaPlugin;

public final class AdvancedChatv2 extends JavaPlugin {

    private PlayerDataManager playerDataManager;
    private ChatFilterManager chatFilterManager;

    @Override
    public void onEnable() {
        // Save default configs
        saveDefaultConfig();
        saveResource("block.yml", false);

        // Init managers (data loaded from JSON immediately — all in-memory after)
        playerDataManager = new PlayerDataManager(this);
        playerDataManager.load();

        chatFilterManager = new ChatFilterManager(this);
        chatFilterManager.load();

        // Register listener
        getServer().getPluginManager().registerEvents(new ChatListener(this), this);

        // Register commands
        getCommand("chattoggle").setExecutor(new ChatToggleCommand(this));
        IgnoreCommand ignoreCommand = new IgnoreCommand(this);
        getCommand("ignore").setExecutor(ignoreCommand);
        getCommand("ignore").setTabCompleter(ignoreCommand);
        getCommand("ignorelist").setExecutor(new IgnoreListCommand(this));

        getLogger().info("AdvancedChatv2 enabled — toggle, ignore & filter ready.");
    }

    @Override
    public void onDisable() {
        // Sync save on shutdown so no data is lost
        if (playerDataManager != null) {
            playerDataManager.save();
        }
        getLogger().info("AdvancedChatv2 disabled — data saved.");
    }

    public PlayerDataManager getPlayerDataManager() {
        return playerDataManager;
    }

    public ChatFilterManager getChatFilterManager() {
        return chatFilterManager;
    }
}
