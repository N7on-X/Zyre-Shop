package io.github.n7onx.astershop;

import org.bukkit.Material;

import java.util.ArrayList;
import java.util.List;

final class Category {
    final String id;
    final int slot;
    final String name;
    final Material icon;
    final List<String> lore;
    final String title;
    final List<ShopItem> items = new ArrayList<ShopItem>();

    Category(String id, int slot, String name, Material icon, List<String> lore, String title) {
        this.id = id;
        this.slot = slot;
        this.name = name;
        this.icon = icon;
        this.lore = lore;
        this.title = title;
    }
}
