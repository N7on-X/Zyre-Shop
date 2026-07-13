package fun.zyremc.shop;

import org.bukkit.Material;

final class MaterialCompat {
    private MaterialCompat() {}

    static Material resolve(String aliases) {
        if (aliases == null) return null;
        for (String alias : aliases.split(",")) {
            String name = alias.trim().toUpperCase();
            Material material = Material.matchMaterial(name);
            if (material == null) {
                try { material = Material.valueOf(name); } catch (IllegalArgumentException ignored) {}
            }
            if (material != null) return material;
        }
        return null;
    }

    static boolean same(Material a, Material b) {
        return a != null && b != null && a == b;
    }
}
