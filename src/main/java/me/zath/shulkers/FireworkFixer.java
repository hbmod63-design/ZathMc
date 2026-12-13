package me.zath.shulkers;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.permissions.PermissionAttachment;

public final class FireworkFixer implements Runnable {

    private final ZathShulkers plugin;

    public FireworkFixer(ZathShulkers plugin) {
        this.plugin = plugin;
    }

    @Override
    public void run() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (needsFix(player.getInventory().getItemInMainHand())) {
                useItemEdit(player);
                fix(player, EquipmentSlot.HAND); // احتياط إذا لم ينفذ ItemEdit الأمر
            }
            fix(player, EquipmentSlot.OFF_HAND);
        }
    }

    private void useItemEdit(Player player) {
        if (!Bukkit.getPluginManager().isPluginEnabled("ItemEdit")) return;
        PermissionAttachment temp =
                player.addAttachment(plugin, "itemedit.itemedit.firework", true);
        try {
            player.performCommand("itemedit:itemedit firework power 0");
        } finally {
            player.removeAttachment(temp);
        }
    }

    private void fix(Player player, EquipmentSlot slot) {
        ItemStack item = player.getInventory().getItem(slot);
        if (!needsFix(item)) return;
        FireworkMeta meta = (FireworkMeta) item.getItemMeta();
        meta.setPower(0);
        item.setItemMeta(meta);
        player.getInventory().setItem(slot, item);
    }

    private boolean needsFix(ItemStack item) {
        return item != null && item.getType() == Material.FIREWORK_ROCKET
                && item.getItemMeta() instanceof FireworkMeta meta && meta.getPower() > 1;
    }
}
