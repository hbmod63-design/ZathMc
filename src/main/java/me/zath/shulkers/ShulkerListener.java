package me.zath.shulkers;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.*;
import org.bukkit.block.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.*;
import org.bukkit.persistence.PersistentDataType;

import java.util.*;

public final class ShulkerListener implements Listener {

    private final ZathShulkers plugin;
    private final NamespacedKey key;
    private final Map<UUID, ShulkerHolder> sessions = new HashMap<>();
    private final Map<UUID, Long> cooldowns = new HashMap<>();

    public ShulkerListener(ZathShulkers plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(plugin, "open_id");
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onRightClick(PlayerInteractEvent e) {
        Action action = e.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;

        Player player = e.getPlayer();
        if (sessions.containsKey(player.getUniqueId())) {
            e.setCancelled(true);
            return;
        }

        EquipmentSlot hand = e.getHand();
        ItemStack item = e.getItem();
        if (hand == null || !isShulker(item) || item.getAmount() != 1) return;
        if (player.getGameMode() == GameMode.SPECTATOR) return;

        // الصناديق والأبواب تعمل بشكل طبيعي إذا لم تكن ضاغط شفت
        if (action == Action.RIGHT_CLICK_BLOCK && !player.isSneaking()
                && isUsable(e.getClickedBlock())) return;

        e.setCancelled(true);

        long left = cooldowns.getOrDefault(player.getUniqueId(), 0L) - System.currentTimeMillis();
        if (left > 0) {
            send(player, "&cWait " + (left + 999) / 1000 + "s before opening again!");
            return;
        }
        open(player, hand, item);
    }

    private void open(Player player, EquipmentSlot hand, ItemStack item) {
        if (!(item.getItemMeta() instanceof BlockStateMeta meta)
                || !(meta.getBlockState() instanceof ShulkerBox box)) return;

        ShulkerHolder holder = new ShulkerHolder();
        Component title = meta.hasDisplayName() ? meta.displayName() : Component.text("Shulker Box");
        holder.inventory = Bukkit.createInventory(holder, InventoryType.SHULKER_BOX, title);
        holder.inventory.setContents(box.getSnapshotInventory().getContents());

        meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, holder.id);
        item.setItemMeta(meta);
        player.getInventory().setItem(hand, item);

        sessions.put(player.getUniqueId(), holder);
        if (player.openInventory(holder.inventory) == null) {
            sessions.remove(player.getUniqueId());
            return;
        }
        send(player, "&aYou have opened shulkerbox!");
        playSound(player, Sound.BLOCK_SHULKER_BOX_OPEN);
    }

    // ===== الحماية من التكرار (Dupe) =====

    @EventHandler(ignoreCancelled = true)
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof ShulkerHolder holder)) return;
        Player player = (Player) e.getWhoClicked();

        ItemStack hotbar = e.getHotbarButton() >= 0
                ? player.getInventory().getItem(e.getHotbarButton()) : null;
        ItemStack offhand = e.getClick() == ClickType.SWAP_OFFHAND
                ? player.getInventory().getItemInOffHand() : null;

        if (isShulker(e.getCurrentItem()) || isShulker(e.getCursor())
                || isShulker(hotbar) || isShulker(offhand)) {
            e.setCancelled(true);
            return;
        }
        syncLater(player, holder);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrag(InventoryDragEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof ShulkerHolder holder)) return;
        if (isShulker(e.getOldCursor())) e.setCancelled(true);
        else syncLater((Player) e.getWhoClicked(), holder);
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (sessions.containsKey(e.getPlayer().getUniqueId())) e.setCancelled(true);
    }

    @EventHandler
    public void onSwap(PlayerSwapHandItemsEvent e) {
        if (sessions.containsKey(e.getPlayer().getUniqueId())) e.setCancelled(true);
    }

    @EventHandler
    public void onEntity(PlayerInteractEntityEvent e) {
        if (sessions.containsKey(e.getPlayer().getUniqueId())) e.setCancelled(true);
    }

    @EventHandler
    public void onArmorStand(PlayerArmorStandManipulateEvent e) {
        if (sessions.containsKey(e.getPlayer().getUniqueId())) e.setCancelled(true);
    }

    // ===== الإغلاق =====

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        Player player = (Player) e.getPlayer();
        if (e.getInventory().getHolder() instanceof ShulkerHolder holder) close(player, holder);

        Bukkit.getScheduler().runTask(plugin, () -> ItemStacker.merge(player));
    }

    @EventHandler(ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent e) {
        if (e.getEntity() instanceof Player player) {
            Bukkit.getScheduler().runTask(plugin, () -> ItemStacker.merge(player));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDeath(PlayerDeathEvent e) {
        Player player = e.getEntity();
        ShulkerHolder holder = sessions.get(player.getUniqueId());
        if (holder == null) return;

        for (ItemStack drop : e.getDrops()) {
            if (matches(drop, holder)) write(drop, holder, true);
        }
        close(player, holder);
        player.closeInventory();
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        ShulkerHolder holder = sessions.get(e.getPlayer().getUniqueId());
        if (holder != null) close(e.getPlayer(), holder);
    }

    public void closeAll() {
        for (UUID uuid : new ArrayList<>(sessions.keySet())) {
            Player player = Bukkit.getPlayer(uuid);
            if (player == null) continue;
            close(player, sessions.get(uuid));
            player.closeInventory();
        }
    }

    private void close(Player player, ShulkerHolder holder) {
        if (!sessions.remove(player.getUniqueId(), holder)) return;
        sync(player, holder, true);

        long seconds = plugin.getConfig().getLong("cooldown-seconds");
        cooldowns.put(player.getUniqueId(), System.currentTimeMillis() + seconds * 1000);
        send(player, "&cYou have closed shulkerbox!");
        playSound(player, Sound.BLOCK_SHULKER_BOX_CLOSE);
    }

    // ===== الحفظ =====

    private void syncLater(Player player, ShulkerHolder holder) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (sessions.get(player.getUniqueId()) == holder) sync(player, holder, false);
        });
    }

    private void sync(Player player, ShulkerHolder holder, boolean removeTag) {
        PlayerInventory inv = player.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack item = inv.getItem(i);
            if (!matches(item, holder)) continue;
            write(item, holder, removeTag);
            inv.setItem(i, item);
            return;
        }
    }

    private void write(ItemStack item, ShulkerHolder holder, boolean removeTag) {
        BlockStateMeta meta = (BlockStateMeta) item.getItemMeta();
        ShulkerBox box = (ShulkerBox) meta.getBlockState();
        box.getSnapshotInventory().setContents(holder.inventory.getContents());
        meta.setBlockState(box);
        if (removeTag) meta.getPersistentDataContainer().remove(key);
        item.setItemMeta(meta);
    }

    private boolean matches(ItemStack item, ShulkerHolder holder) {
        return isShulker(item) && item.hasItemMeta() && holder.id.equals(
                item.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING));
    }

    // ===== أدوات مساعدة =====

    private static boolean isShulker(ItemStack item) {
        return item != null && Tag.SHULKER_BOXES.isTagged(item.getType());
    }

    private static boolean isUsable(Block block) {
        if (block == null) return false;
        Material type = block.getType();
        return block.getState() instanceof Container
                || type == Material.ENDER_CHEST || type == Material.CRAFTING_TABLE
                || type == Material.ENCHANTING_TABLE || Tag.ANVIL.isTagged(type)
                || Tag.DOORS.isTagged(type) || Tag.TRAPDOORS.isTagged(type)
                || Tag.BUTTONS.isTagged(type) || Tag.FENCE_GATES.isTagged(type)
                || Tag.BEDS.isTagged(type) || type == Material.LEVER;
    }

    private static void playSound(Player player, Sound sound) {
        player.getWorld().playSound(player.getLocation(), sound, SoundCategory.BLOCKS, 1f, 1f);
    }

    private static void send(Player player, String message) {
        player.sendMessage(LegacyComponentSerializer.legacyAmpersand().deserialize(message));
    }
}
