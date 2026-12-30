package io.github.n7onx.astershop;

import org.bukkit.Material;

final class ShopItem {
    final String id;
    final String category;
    final String configuredMaterial;
    final Material material;
    final String displayName;
    final double buy;
    final double sell;

    ShopItem(String id, String category, String configuredMaterial, Material material, String displayName, double buy, double sell) {
        this.id = id;
        this.category = category;
        this.configuredMaterial = configuredMaterial;
        this.material = material;
        this.displayName = displayName;
        this.buy = buy;
        this.sell = sell;
    }
}
