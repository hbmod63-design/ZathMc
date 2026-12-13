package me.zath.shulkers;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.Repairable;

import java.util.List;

public final class ItemStacker {

    public static void merge(Player player) {
        if (!player.isOnline()
                || player.getOpenInventory().getType() != InventoryType.CRAFTING) return;

        ItemStack[] items = player.getInventory().getStorageContents();
        int held = player.getInventory().getHeldItemSlot();
        boolean changed = false;

        for (int n = -1; n < items.length; n++) {
            int i = n < 0 ? held : n; // الأولوية للي بيدك
            ItemStack a = items[i];
            if (a == null) continue;

            for (int j = 0; j < items.length; j++) {
                ItemStack b = items[j];
                if (j == i || j == held || b == null || a.getAmount() >= a.getMaxStackSize()) continue;
                // المتطابقة أصلاً نتركها حتى لا نخرب تقسيمك لها
                if (a.isSimilar(b) || !normalize(a).isSimilar(normalize(b))) continue;

                int move = Math.min(a.getMaxStackSize() - a.getAmount(), b.getAmount());
                a.setAmount(a.getAmount() + move);
                if (move == b.getAmount()) items[j] = null;
                else b.setAmount(b.getAmount() - move);
                changed = true;
            }
        }
        if (changed) player.getInventory().setStorageContents(items);
    }

    // يتجاهل الفروقات المخفية فقط، ويبقي الاسم والـ lore والتطويرات وباقي البيانات
    private static ItemStack normalize(ItemStack item) {
        ItemStack copy = item.clone();
        ItemMeta meta = copy.getItemMeta();
        if (meta == null) return copy;

        if (meta instanceof Repairable repairable) repairable.setRepairCost(0);
        if (meta.hasDisplayName()) meta.displayName(clean(meta.displayName()));

        List<Component> lore = meta.lore();
        meta.lore(lore == null || lore.isEmpty()
                ? null : lore.stream().map(ItemStacker::clean).toList());

        copy.setItemMeta(meta);
        return copy;
    }

    private static Component clean(Component text) {
        LegacyComponentSerializer legacy = LegacyComponentSerializer.legacySection();
        return legacy.deserialize(legacy.serialize(text));
    }
}
