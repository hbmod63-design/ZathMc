package me.zath.shulkers;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.UUID;

public final class ShulkerHolder implements InventoryHolder {

    final String id = UUID.randomUUID().toString();
    Inventory inventory;

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
