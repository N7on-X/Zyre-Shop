package fun.zyremc.shop;

import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.entity.Player;

final class ShopListener implements Listener {
    private final ZyreShopPlugin plugin;
    private final ShopManager manager;

    ShopListener(ZyreShopPlugin plugin, ShopManager manager) {
        this.plugin = plugin;
        this.manager = manager;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) return;
        Player player = (Player) event.getWhoClicked();
        MenuSession session = manager.getSession(player);
        if (session == null || !event.getView().getTopInventory().equals(session.inventory)) return;
        event.setCancelled(true);
        if (event.getRawSlot() < 0 || event.getRawSlot() >= session.inventory.getSize()) return;
        manager.handleClick(player, event.getRawSlot(), event.isLeftClick(), event.isRightClick(), event.isShiftClick());
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) return;
        Player player = (Player) event.getWhoClicked();
        MenuSession session = manager.getSession(player);
        if (session == null || !event.getView().getTopInventory().equals(session.inventory)) return;
        int topSize = session.inventory.getSize();
        for (Integer slot : event.getRawSlots()) {
            if (slot < topSize) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler
    public void onClose(final InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player)) return;
        final Player player = (Player) event.getPlayer();
        final MenuSession closing = manager.getSession(player);
        if (closing == null || closing.inventory != event.getInventory()) return;

        // Inventory transitions fire a close event too. Delaying this check keeps
        // the new category/menu session alive after Back or category clicks.
        Bukkit.getScheduler().runTask(plugin, new Runnable() {
            @Override public void run() {
                MenuSession current = manager.getSession(player);
                if (current != null && current.inventory == closing.inventory) {
                    manager.removeSession(player);
                }
            }
        });
    }
}
