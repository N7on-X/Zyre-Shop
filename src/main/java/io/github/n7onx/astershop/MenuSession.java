package io.github.n7onx.astershop;

import org.bukkit.inventory.Inventory;

import java.util.HashMap;
import java.util.Map;

enum MenuType { CATEGORIES, ITEMS, TRANSACTION }

final class MenuSession {
    final MenuType type;
    final String category;
    final int page;
    final Inventory inventory;
    final ShopItem selectedItem;
    final Map<Integer, ShopItem> itemSlots = new HashMap<Integer, ShopItem>();
    final Map<Integer, String> categorySlots = new HashMap<Integer, String>();

    MenuSession(MenuType type, String category, int page, Inventory inventory) {
        this(type, category, page, inventory, null);
    }

    MenuSession(MenuType type, String category, int page, Inventory inventory, ShopItem selectedItem) {
        this.type = type;
        this.category = category;
        this.page = page;
        this.inventory = inventory;
        this.selectedItem = selectedItem;
    }
}
