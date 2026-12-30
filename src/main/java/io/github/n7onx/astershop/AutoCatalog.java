package io.github.n7onx.astershop;

import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.*;

/** Adds safe vanilla materials that are missing from shops.yml without overwriting owner edits. */
final class AutoCatalog {
    private final AsterShop plugin;

    private final Prices prices;

    AutoCatalog(AsterShop plugin, Prices prices) {
        this.plugin = plugin;
        this.prices = prices;
    }

    int addMissing(File file, YamlConfiguration shops) {
        if (!plugin.getConfig().getBoolean("auto-catalog.enabled", true)) return 0;
        if (plugin.getConfig().getBoolean("auto-catalog.clean-generated-on-startup", true)) {
            removeGenerated(shops);
        }

        Set<String> blocked = new HashSet<String>(Arrays.asList(
                "ELYTRA", "NETHER_STAR", "DRAGON_EGG", "SPAWNER", "TRIAL_SPAWNER", "VAULT",
                "OMINOUS_TRIAL_KEY", "TRIAL_KEY", "MACE", "HEAVY_CORE", "TRIDENT", "BEACON",
                "NETHERITE_INGOT", "NETHERITE_BLOCK", "ANCIENT_DEBRIS", "COMMAND_BLOCK",
                "CHAIN_COMMAND_BLOCK", "REPEATING_COMMAND_BLOCK", "COMMAND_BLOCK_MINECART",
                "STRUCTURE_BLOCK", "STRUCTURE_VOID", "JIGSAW", "BARRIER", "BEDROCK", "DEBUG_STICK",
                "LIGHT", "END_PORTAL_FRAME", "END_PORTAL", "NETHER_PORTAL", "REINFORCED_DEEPSLATE",
                "BUNDLE"
        ));
        blocked.addAll(upperSet(plugin.getConfig().getStringList("auto-catalog.blocked-materials")));
        List<String> blockedPatterns = new ArrayList<String>(Arrays.asList(
                "*_SPAWN_EGG", "*_HEAD", "*_SKULL", "*_MUSIC_DISC", "MUSIC_DISC_*",
                "*_ARMOR_TRIM_SMITHING_TEMPLATE"
        ));
        blockedPatterns.addAll(upperList(plugin.getConfig().getStringList("auto-catalog.blocked-patterns")));
        Set<String> existing = collectExisting(shops);
        Map<Material, Double> worth = prices.worth(sellPrices(shops));
        int added = 0;

        for (Material material : Material.values()) {
            if (material == null || !material.isItem()) continue;
            String name = material.name();
            if (name.startsWith("LEGACY_") || name.equals("AIR") || name.endsWith("_AIR")) continue;
            if (existing.contains(name) || isBlocked(name, blocked, blockedPatterns)) continue;
            if (!isSafeCatalogItem(name, material)) continue;

            String category = classify(name, material);
            if (category == null || shops.getConfigurationSection(category) == null) continue;

            String id = name.toLowerCase(Locale.ENGLISH);
            String path = category + ".items." + id;
            if (shops.contains(path)) continue;

            shops.set(path + ".material", name);
            // Never cheaper than what it can be turned into, or buying iron blocks and selling ingots makes money.
            double buy = Math.max(defaultBuy(category, name), Math.ceil(worth.getOrDefault(material, 0.0) * 1.5));
            double sell = plugin.getConfig().getBoolean("auto-catalog.enable-generated-selling", false)
                    ? defaultSell(category, name) : -1.0D;
            shops.set(path + ".buy", buy);
            shops.set(path + ".sell", sell);
            shops.set(path + ".generated", true);
            shops.set(path + ".generated-prices", Arrays.asList(buy, sell));
            existing.add(name);
            added++;
        }

        if (added > 0) {
            try {
                shops.save(file);
            } catch (IOException exception) {
                plugin.getLogger().warning("Could not save generated shop catalogue: " + exception.getMessage());
            }
        }
        return added;
    }


    private void removeGenerated(YamlConfiguration shops) {
        for (String category : Arrays.asList("blocks", "farming", "food", "ores", "redstone", "decoration", "mobs", "workstations", "misc")) {
            org.bukkit.configuration.ConfigurationSection section = shops.getConfigurationSection(category + ".items");
            if (section == null) continue;
            for (String id : new ArrayList<String>(section.getKeys(false))) {
                if (shops.getBoolean(category + ".items." + id + ".generated", false) && !edited(shops, category, id)) {
                    shops.set(category + ".items." + id, null);
                }
            }
        }
    }

    /** Whether the owner changed a generated price. Entries made before 4.0 are compared with the old defaults. */
    private boolean edited(YamlConfiguration shops, String category, String id) {
        String path = category + ".items." + id;
        String name = id.toUpperCase(Locale.ENGLISH);
        double buy = shops.getDouble(path + ".buy");
        double sell = shops.getDouble(path + ".sell");
        List<Double> generated = shops.getDoubleList(path + ".generated-prices");
        if (generated.size() == 2) return buy != generated.get(0) || sell != generated.get(1);
        return buy != defaultBuy(category, name) || (sell != -1 && sell != defaultSell(category, name));
    }

    private Map<Material, Double> sellPrices(YamlConfiguration shops) {
        Map<Material, Double> prices = new EnumMap<>(Material.class);
        for (String category : shops.getKeys(false)) {
            org.bukkit.configuration.ConfigurationSection items = shops.getConfigurationSection(category + ".items");
            if (items == null) continue;
            for (String id : items.getKeys(false)) {
                Material material = MaterialCompat.resolve(items.getString(id + ".material", id));
                double sell = items.getDouble(id + ".sell", -1);
                if (material != null && sell >= 0) prices.merge(material, sell, Math::max);
            }
        }
        return prices;
    }

    private Set<String> collectExisting(YamlConfiguration shops) {
        Set<String> names = new HashSet<String>();
        for (String category : Arrays.asList("blocks", "farming", "food", "ores", "redstone", "decoration", "mobs", "workstations", "misc")) {
            if (shops.getConfigurationSection(category + ".items") == null) continue;
            for (String id : shops.getConfigurationSection(category + ".items").getKeys(false)) {
                String aliases = shops.getString(category + ".items." + id + ".material", "");
                for (String alias : aliases.split(",")) names.add(alias.trim().toUpperCase(Locale.ENGLISH));
            }
        }
        return names;
    }

    private boolean isBlocked(String name, Set<String> blocked, List<String> patterns) {
        if (blocked.contains(name)) return true;
        for (String pattern : patterns) {
            if (pattern.startsWith("*") && name.endsWith(pattern.substring(1))) return true;
            if (pattern.endsWith("*") && name.startsWith(pattern.substring(0, pattern.length() - 1))) return true;
            if (pattern.startsWith("*") && pattern.endsWith("*") && pattern.length() > 2
                    && name.contains(pattern.substring(1, pattern.length() - 1))) return true;
        }
        return false;
    }

    private boolean isSafeCatalogItem(String name, Material material) {
        // Technical/non-obtainable states and duplicate block states.
        if (name.startsWith("POTTED_") || name.startsWith("WALL_") && name.endsWith("_TORCH")) return false;
        // One ore can drop far more than it costs with Fortune.
        if (name.endsWith("_ORE")) return false;
        if (name.contains("WALL_SIGN") || name.contains("WALL_HANGING_SIGN")) return false;
        if (name.endsWith("_WALL_BANNER") || name.endsWith("_WALL_SKULL") || name.endsWith("_WALL_HEAD")) return false;
        if (name.endsWith("_STEM") || name.endsWith("_CROP") || name.endsWith("_BUSH")) return false;
        if (name.contains("CAVE_AIR") || name.contains("VOID_AIR") || name.contains("MOVING_PISTON")) return false;
        if (name.equals("FIRE") || name.equals("SOUL_FIRE") || name.equals("WATER") || name.equals("LAVA")) return false;
        if (containsAny(name, "INFESTED_", "TECHNICAL", "PORTAL", "COMMAND_BLOCK", "STRUCTURE_", "JIGSAW", "BARRIER", "BEDROCK", "SPAWNER", "END_GATEWAY")) return false;

        // Keep equipment and high-impact special items out of automatic generation.
        if (name.endsWith("_SWORD") || name.endsWith("_PICKAXE") || name.endsWith("_AXE") ||
                name.endsWith("_SHOVEL") || name.endsWith("_HOE") || name.endsWith("_HELMET") ||
                name.endsWith("_CHESTPLATE") || name.endsWith("_LEGGINGS") || name.endsWith("_BOOTS")) return false;
        if (name.endsWith("_HORSE_ARMOR") || name.endsWith("_MUSIC_DISC") || name.startsWith("MUSIC_DISC_")) return false;
        if (name.startsWith("POTION") || name.contains("SPLASH_POTION") || name.contains("LINGERING_POTION")) return false;
        if (name.equals("ENCHANTED_BOOK") || name.equals("WRITTEN_BOOK") || name.equals("KNOWLEDGE_BOOK")) return false;

        // Most block materials and normal components are safe to list as buy-only.
        return material.isBlock() || isNormalItemName(name);
    }

    private boolean isNormalItemName(String name) {
        return name.endsWith("_DYE") || name.endsWith("_BOAT") || name.endsWith("_RAFT") ||
                name.endsWith("_MINECART") || name.endsWith("_BUCKET") || name.endsWith("_SEEDS") ||
                name.endsWith("_SAPLING") || name.endsWith("_SIGN") || name.endsWith("_HANGING_SIGN") ||
                name.endsWith("_BANNER") || name.endsWith("_BED") || name.endsWith("_CANDLE") ||
                name.endsWith("_SHERD") || name.endsWith("_POTTERY_SHERD") || name.endsWith("_TRIM_SMITHING_TEMPLATE") ||
                containsAny(name, "INGOT", "NUGGET", "RAW_", "COAL", "CHARCOAL", "DIAMOND", "EMERALD", "LAPIS", "QUARTZ", "AMETHYST", "COPPER", "REDSTONE", "STRING", "BONE", "ROTTEN_FLESH", "GUNPOWDER", "SLIME_BALL", "BLAZE_", "ENDER_PEARL", "LEATHER", "FEATHER", "INK_SAC", "GLOW_INK_SAC", "PRISMARINE", "SCUTE", "PHANTOM_MEMBRANE", "RABBIT_", "SPIDER_EYE", "FERMENTED_SPIDER_EYE", "MAGMA_CREAM", "GHAST_TEAR", "NAUTILUS_SHELL", "HEART_OF_THE_SEA", "HONEY", "PAPER", "BOOK", "MAP", "COMPASS", "CLOCK", "NAME_TAG", "SADDLE", "LEAD", "FIREWORK", "ARROW", "BOWL", "STICK", "FLINT", "BRICK", "CLAY_BALL", "SNOWBALL", "EGG", "APPLE", "BREAD", "COOKED_", "BEEF", "PORKCHOP", "CHICKEN", "MUTTON", "RABBIT", "COD", "SALMON", "TROPICAL_FISH", "PUFFERFISH", "CARROT", "POTATO", "BEETROOT", "WHEAT", "MELON", "PUMPKIN", "SUGAR", "COOKIE", "CAKE", "PIE", "STEW", "SOUP", "KELP", "BERRIES", "CHORUS_FRUIT", "GLOW_BERRIES", "COCOA_BEANS", "BAMBOO", "CACTUS", "SUGAR_CANE");
    }

    private String classify(String name, Material material) {
        if (isFarming(name)) return "farming";
        if (isFood(name)) return "food";
        if (isOre(name)) return "ores";
        if (isRedstone(name)) return "redstone";
        if (isWorkstation(name)) return "workstations";
        if (isMobDrop(name)) return "mobs";
        if (isDecoration(name)) return "decoration";
        if (material.isBlock()) return "blocks";
        return "misc";
    }

    private boolean isFarming(String n) {
        return n.endsWith("_SEEDS") || n.endsWith("_SAPLING") || containsAny(n, "WHEAT", "CARROT", "POTATO", "BEETROOT", "PUMPKIN", "MELON", "SUGAR_CANE", "CACTUS", "COCOA_BEANS", "BAMBOO", "KELP", "BERRIES", "NETHER_WART", "CHORUS_FRUIT", "HONEY", "COMPOSTER", "HAY_BLOCK");
    }

    private boolean isFood(String n) {
        return containsAny(n, "BREAD", "APPLE", "COOKED_", "BEEF", "PORKCHOP", "CHICKEN", "MUTTON", "RABBIT", "COD", "SALMON", "TROPICAL_FISH", "PUFFERFISH", "COOKIE", "CAKE", "PIE", "STEW", "SOUP", "DRIED_KELP", "GOLDEN_CARROT");
    }

    private boolean isOre(String n) {
        return n.endsWith("_ORE") || n.endsWith("_INGOT") || n.endsWith("_NUGGET") || n.startsWith("RAW_") ||
                containsAny(n, "COAL", "CHARCOAL", "DIAMOND", "EMERALD", "LAPIS", "QUARTZ", "AMETHYST", "COPPER", "REDSTONE_BLOCK");
    }

    private boolean isRedstone(String n) {
        return containsAny(n, "REDSTONE", "PISTON", "HOPPER", "OBSERVER", "REPEATER", "COMPARATOR", "DISPENSER", "DROPPER", "LEVER", "TRIPWIRE", "PRESSURE_PLATE", "DAYLIGHT_DETECTOR", "SCULK_SENSOR", "TARGET", "LIGHTNING_ROD");
    }

    private boolean isWorkstation(String n) {
        return containsAny(n, "CRAFTING_TABLE", "FURNACE", "SMOKER", "BLAST_FURNACE", "CHEST", "BARREL", "ANVIL", "ENCHANTING_TABLE", "BREWING_STAND", "SMITHING_TABLE", "GRINDSTONE", "STONECUTTER", "LOOM", "CARTOGRAPHY_TABLE", "FLETCHING_TABLE", "LECTERN", "COMPOSTER", "CAULDRON");
    }

    private boolean isMobDrop(String n) {
        return containsAny(n, "ROTTEN_FLESH", "BONE", "STRING", "SPIDER_EYE", "GUNPOWDER", "ENDER_PEARL", "BLAZE_ROD", "SLIME_BALL", "LEATHER", "FEATHER", "INK_SAC", "PRISMARINE", "SCUTE", "PHANTOM_MEMBRANE", "GHAST_TEAR", "MAGMA_CREAM", "RABBIT_FOOT", "RABBIT_HIDE");
    }

    private boolean isDecoration(String n) {
        return n.endsWith("_WOOL") || n.endsWith("_CARPET") || n.endsWith("_TERRACOTTA") ||
                n.contains("GLAZED_TERRACOTTA") || n.endsWith("_CONCRETE") || n.endsWith("_CONCRETE_POWDER") ||
                n.endsWith("_GLASS") || n.endsWith("_GLASS_PANE") || n.endsWith("_BANNER") ||
                n.endsWith("_BED") || n.endsWith("_CANDLE") || n.endsWith("_FLOWER") ||
                containsAny(n, "PAINTING", "ITEM_FRAME", "FLOWER_POT", "BOOKSHELF", "LANTERN", "CHAIN", "END_ROD", "SEA_LANTERN", "GLOWSTONE", "SHROOMLIGHT", "CORAL", "LEAVES", "VINE", "LILY_PAD", "MOSS", "AZALEA");
    }

    private double defaultBuy(String category, String name) {
        if (category.equals("blocks")) {
            if (name.contains("OBSIDIAN")) return 40.0D;
            if (name.contains("GLASS")) return 4.0D;
            if (name.contains("LOG") || name.contains("WOOD")) return 5.0D;
            return 3.0D;
        }
        if (category.equals("decoration")) return 12.0D;
        if (category.equals("farming")) return 8.0D;
        if (category.equals("food")) return 18.0D;
        if (category.equals("redstone")) return 35.0D;
        if (category.equals("workstations")) return 80.0D;
        if (category.equals("mobs")) return 20.0D;
        if (category.equals("ores")) {
            if (name.contains("DIAMOND")) return 180.0D;
            if (name.contains("EMERALD")) return 220.0D;
            if (name.contains("GOLD")) return 40.0D;
            if (name.contains("IRON")) return 24.0D;
            return 12.0D;
        }
        return 25.0D;
    }

    private double defaultSell(String category, String name) {
        return Math.max(0.1D, defaultBuy(category, name) * 0.15D);
    }

    private static boolean containsAny(String value, String... needles) {
        for (String needle : needles) if (value.contains(needle)) return true;
        return false;
    }

    private static Set<String> upperSet(List<String> values) {
        return new HashSet<String>(upperList(values));
    }

    private static List<String> upperList(List<String> values) {
        List<String> result = new ArrayList<String>();
        for (String value : values) result.add(value.trim().toUpperCase(Locale.ENGLISH));
        return result;
    }
}
