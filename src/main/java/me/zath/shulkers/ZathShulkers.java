package me.zath.shulkers;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

public final class ZathShulkers extends JavaPlugin {

    private ShulkerListener shulkers;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        shulkers = new ShulkerListener(this);
        getServer().getPluginManager().registerEvents(shulkers, this);
        getServer().getScheduler().runTaskTimer(this, new FireworkFixer(this), 1L, 2L);
    }

    @Override
    public void onDisable() {
        if (shulkers != null) shulkers.closeAll();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length != 1 || !args[0].toLowerCase().matches("\\d{1,6}[sm]?")) return false;

        String input = args[0].toLowerCase();
        int value = Integer.parseInt(input.replaceAll("[sm]", ""));
        int seconds = input.endsWith("m") ? value * 60 : value;

        getConfig().set("cooldown-seconds", seconds);
        saveConfig();
        sender.sendMessage("§aShulker cooldown set to " + seconds + "s");
        return true;
    }
}
