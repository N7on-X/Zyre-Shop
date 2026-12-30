package io.github.n7onx.astershop;

import org.bukkit.Material;

import java.util.Locale;

final class MaterialCompat {
    private MaterialCompat() {}

    /** Returns the first of the comma separated names that exists on this server, or null. */
    static Material resolve(String aliases) {
        if (aliases == null) return null;
        for (String alias : aliases.split(",")) {
            Material material = Material.matchMaterial(alias.trim());
            if (material != null) return material;
        }
        return null;
    }

    static String pretty(String raw) {
        StringBuilder out = new StringBuilder();
        for (String part : raw.toLowerCase(Locale.ROOT).replace('-', '_').split("_")) {
            if (part.isEmpty()) continue;
            if (!out.isEmpty()) out.append(' ');
            out.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return out.toString();
    }
}
