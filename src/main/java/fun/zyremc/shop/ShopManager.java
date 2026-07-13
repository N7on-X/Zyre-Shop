package fun.zyremc.shop;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.io.File;
import java.text.DecimalFormat;
import java.util.*;
import java.util.logging.Level;

final class ShopManager {
    private final ZyreShopPlugin plugin;
    private final EconomyBridge economy;
    private final Map<String, Category> categories = new LinkedHashMap<String, Category>();
    private final Map<UUID, MenuSession> sessions = new HashMap<UUID, MenuSession>();
    private final Map<UUID, Long> cooldowns = new HashMap<UUID, Long>();
    private DecimalFormat moneyFormat = new DecimalFormat("#,##0.##");
    private YamlConfiguration gui;
    private int itemCount;

    ShopManager(ZyreShopPlugin plugin, EconomyBridge economy) {
        this.plugin = plugin;
        this.economy = economy;
    }

    void reload() {
        categories.clear();
        sessions.clear();
        itemCount = 0;
        gui = YamlConfiguration.loadConfiguration(new File(plugin.getDataFolder(), "gui.yml"));
        moneyFormat = new DecimalFormat(plugin.getConfig().getString("settings.decimal-format", "#,##0.##"));
        File shopsFile = new File(plugin.getDataFolder(), "shops.yml");
        YamlConfiguration shops = YamlConfiguration.loadConfiguration(shopsFile);
        int generated = new AutoCatalog(plugin).addMissing(shopsFile, shops);
        if (generated > 0) plugin.getLogger().info("Added " + generated + " safe vanilla items to shops.yml. Existing prices were not changed.");
        ConfigurationSection configuredCategories = plugin.getConfig().getConfigurationSection("categories");
        if (configuredCategories == null) return;

        for (String id : configuredCategories.getKeys(false)) {
            ConfigurationSection c = configuredCategories.getConfigurationSection(id);
            if (c == null) continue;
            Material icon = MaterialCompat.resolve(c.getString("icon", "CHEST"));
            if (icon == null) icon = Material.CHEST;
            String title = shops.getString(id + ".title", "&8Shop: " + id);
            Category category = new Category(id.toLowerCase(), c.getInt("slot", 0), Chat.color(c.getString("name", id)), icon,
                    Chat.color(c.getStringList("lore")), Chat.color(title));
            ConfigurationSection items = shops.getConfigurationSection(id + ".items");
            if (items != null) {
                for (String itemId : items.getKeys(false)) {
                    ConfigurationSection i = items.getConfigurationSection(itemId);
                    if (i == null) continue;
                    String aliases = i.getString("material", itemId);
                    Material material = MaterialCompat.resolve(aliases);
                    if (material == null || !material.isItem()) {
                        plugin.getLogger().info("Skipping unsupported/non-item material in " + id + ": " + aliases);
                        continue;
                    }
                    String display = Chat.color(i.getString("name", Chat.pretty(itemId)));
                    ShopItem item = new ShopItem(itemId, id, aliases, material, display, i.getDouble("buy", -1), i.getDouble("sell", -1));
                    category.items.add(item);
                    itemCount++;
                }
            }
            categories.put(category.id, category);
        }
    }

    int getItemCount() { return itemCount; }
    Set<String> getCategoryIds() { return categories.keySet(); }
    MenuSession getSession(Player player) { return sessions.get(player.getUniqueId()); }
    void removeSession(Player player) { sessions.remove(player.getUniqueId()); }

    void openCategories(Player player) {
        int size = normalizedSize(guiInt("menus.categories.size", plugin.getConfig().getInt("settings.rows", 3) * 9));
        Inventory inventory = Bukkit.createInventory(null, size, trimTitle(guiText("menus.categories.title", plugin.getConfig().getString("settings.title", "&8ZyreMC Shop"))));
        fill(inventory, "menus.categories.filler");
        MenuSession session = new MenuSession(MenuType.CATEGORIES, null, 0, inventory);
        for (Category category : categories.values()) {
            if (category.slot < 0 || category.slot >= inventory.getSize()) continue;
            ItemStack icon = createItem(category.icon, category.name, category.lore);
            inventory.setItem(category.slot, icon);
            session.categorySlots.put(category.slot, category.id);
        }
        setGuiButton(inventory, "menus.categories.close", size - 1, Material.BARRIER, Collections.<String, String>emptyMap());
        player.openInventory(inventory);
        sessions.put(player.getUniqueId(), session);
    }

    boolean openCategory(Player player, String categoryId, int page) {
        Category category = categories.get(categoryId.toLowerCase());
        if (category == null) return false;
        int size = normalizedSize(guiInt("menus.category.size", 54));
        List<Integer> contentSlots = guiSlots("menus.category.content-slots", defaultContentSlots(size));
        int pageSize = Math.max(1, contentSlots.size());
        int maxPage = Math.max(0, (category.items.size() - 1) / pageSize);
        page = Math.max(0, Math.min(maxPage, page));
        Map<String, String> placeholders = new HashMap<String, String>();
        placeholders.put("{category}", Chat.strip(category.name));
        placeholders.put("{page}", String.valueOf(page + 1));
        placeholders.put("{pages}", String.valueOf(maxPage + 1));
        Inventory inventory = Bukkit.createInventory(null, size, trimTitle(apply(guiText("menus.category.title", "&8Shop: &f{category} &7({page}/{pages})"), placeholders)));
        fill(inventory, "menus.category.filler");
        MenuSession session = new MenuSession(MenuType.ITEMS, category.id, page, inventory);
        int from = page * pageSize;
        int to = Math.min(category.items.size(), from + pageSize);
        for (int index = from; index < to; index++) {
            ShopItem item = category.items.get(index);
            int slot = contentSlots.get(index - from);
            Map<String, String> ph = itemPlaceholders(player, item, 1);
            List<String> lore = guiLore("menus.category.item.lore", Arrays.asList("", "&aBuy: &f{buy}", "&eSell: &f{sell}", "", "&eClick to trade"), ph);
            String name = apply(guiText("menus.category.item.name", "&f{item}"), ph);
            inventory.setItem(slot, createItem(item.material, name, lore));
            session.itemSlots.put(slot, item);
        }
        setGuiButton(inventory, "menus.category.back", size - 9, Material.ARROW, placeholders);
        if (page > 0) setGuiButton(inventory, "menus.category.previous", size - 6, Material.PAPER, placeholders);
        setGuiButton(inventory, "menus.category.close", size - 5, Material.BARRIER, placeholders);
        if (page < maxPage) setGuiButton(inventory, "menus.category.next", size - 4, Material.PAPER, placeholders);
        player.openInventory(inventory);
        sessions.put(player.getUniqueId(), session);
        return true;
    }

    void openTransaction(Player player, ShopItem item, String categoryId, int page) {
        int size = normalizedSize(guiInt("menus.trade.size", 45));
        Map<String, String> base = itemPlaceholders(player, item, 1);
        Inventory inventory = Bukkit.createInventory(null, size, trimTitle(apply(guiText("menus.trade.title", "&8Trade: &f{item}"), base)));
        fill(inventory, "menus.trade.filler");

        int itemSlot = guiInt("menus.trade.item.slot", 13);
        if (validSlot(itemSlot, size)) {
            List<String> info = guiLore("menus.trade.item.lore", Arrays.asList("", "&aBuy: &f{buy} each", "&cSell: &f{sell} each", "", "&7Balance: &f{balance}", "&7Owned: &f{owned}"), base);
            inventory.setItem(itemSlot, createItem(item.material, apply(guiText("menus.trade.item.name", "&b&l{item}"), base), info));
        }

        String[] buyKeys = new String[]{"buy-1", "buy-16", "buy-32", "buy-64"};
        int[] buyAmounts = new int[]{1, 16, 32, 64};
        for (int i = 0; i < buyKeys.length; i++) setTradeButton(inventory, player, item, "menus.trade.buttons." + buyKeys[i], buyAmounts[i], true);
        String[] sellKeys = new String[]{"sell-1", "sell-16", "sell-32", "sell-64"};
        int[] sellAmounts = new int[]{1, 16, 32, 64};
        for (int i = 0; i < sellKeys.length; i++) setTradeButton(inventory, player, item, "menus.trade.buttons." + sellKeys[i], sellAmounts[i], false);

        Map<String, String> all = itemPlaceholders(player, item, count(player, item.material));
        all.put("{amount}", "ALL");
        setGuiButton(inventory, "menus.trade.buttons.sell-all", 32, Material.CHEST, all);
        setGuiButton(inventory, "menus.trade.balance", size - 5, Material.EMERALD, base);
        setGuiButton(inventory, "menus.trade.back", size - 9, Material.ARROW, base);
        setGuiButton(inventory, "menus.trade.close", size - 1, Material.BARRIER, base);
        player.openInventory(inventory);
        sessions.put(player.getUniqueId(), new MenuSession(MenuType.TRANSACTION, categoryId, page, inventory, item));
    }

    void handleClick(Player player, int rawSlot, boolean left, boolean right, boolean shift) {
        MenuSession session = sessions.get(player.getUniqueId());
        if (session == null) return;
        if (session.type == MenuType.CATEGORIES) {
            String category = session.categorySlots.get(rawSlot);
            if (category != null) openCategory(player, category, 0);
            else if (rawSlot == guiInt("menus.categories.close.slot", session.inventory.getSize() - 1)) player.closeInventory();
            return;
        }
        if (session.type == MenuType.ITEMS) {
            if (rawSlot == guiInt("menus.category.back.slot", session.inventory.getSize() - 9)) { openCategories(player); return; }
            if (rawSlot == guiInt("menus.category.previous.slot", session.inventory.getSize() - 6) && session.page > 0) { openCategory(player, session.category, session.page - 1); return; }
            if (rawSlot == guiInt("menus.category.close.slot", session.inventory.getSize() - 5)) { player.closeInventory(); return; }
            if (rawSlot == guiInt("menus.category.next.slot", session.inventory.getSize() - 4)) { openCategory(player, session.category, session.page + 1); return; }
            ShopItem item = session.itemSlots.get(rawSlot);
            if (item != null) openTransaction(player, item, session.category, session.page);
            return;
        }
        if (session.type == MenuType.TRANSACTION) {
            ShopItem item = session.selectedItem;
            if (item == null) return;
            if (rawSlot == guiInt("menus.trade.back.slot", session.inventory.getSize() - 9)) { openCategory(player, session.category, session.page); return; }
            if (rawSlot == guiInt("menus.trade.close.slot", session.inventory.getSize() - 1)) { player.closeInventory(); return; }
            if (!checkCooldown(player)) return;
            int amount = amountForTradeSlot(rawSlot, true);
            if (amount > 0) {
                buy(player, item, amount);
                if (sessions.containsKey(player.getUniqueId())) openTransaction(player, item, session.category, session.page);
                return;
            }
            amount = amountForTradeSlot(rawSlot, false);
            if (amount > 0) {
                sell(player, item, amount);
                if (sessions.containsKey(player.getUniqueId())) openTransaction(player, item, session.category, session.page);
                return;
            }
            if (rawSlot == guiInt("menus.trade.buttons.sell-all.slot", 32)) {
                sell(player, item, count(player, item.material));
                if (sessions.containsKey(player.getUniqueId())) openTransaction(player, item, session.category, session.page);
            }
        }
    }

    private void buy(Player player, ShopItem item, int amount) {
        if (item.buy < 0) { message(player, "buy-disabled"); return; }
        double total = item.buy * amount;
        if (economy.balance(player) + 0.00001D < total) {
            message(player, "insufficient-money", "%price%", format(total));
            failSound(player); return;
        }
        ItemStack stack = new ItemStack(item.material, amount);
        if (!canFit(player, stack)) { message(player, "inventory-full"); failSound(player); return; }
        if (!economy.withdraw(player, total)) { message(player, "economy-missing"); return; }
        Map<Integer, ItemStack> leftovers = player.getInventory().addItem(stack);
        if (!leftovers.isEmpty()) {
            economy.deposit(player, total);
            message(player, "inventory-full"); return;
        }
        message(player, "bought", "%amount%", String.valueOf(amount), "%item%", item.displayName, "%price%", format(total));
        successSound(player);
        log(player, "BUY", item, amount, total);
        closeIfConfigured(player);
    }

    private void sell(Player player, ShopItem item, int amount) {
        if (item.sell < 0) { message(player, "sell-disabled"); return; }
        if (amount <= 0) { message(player, "nothing-to-sell"); return; }
        int removed = remove(player, item.material, amount);
        if (removed <= 0) { message(player, "nothing-to-sell"); failSound(player); return; }
        double total = item.sell * removed;
        if (!economy.deposit(player, total)) {
            player.getInventory().addItem(new ItemStack(item.material, removed));
            message(player, "economy-missing"); return;
        }
        message(player, "sold", "%amount%", String.valueOf(removed), "%item%", item.displayName, "%price%", format(total));
        successSound(player);
        log(player, "SELL", item, removed, total);
        closeIfConfigured(player);
    }

    double sellAll(Player player, String materialFilter) {
        Material filter = materialFilter == null ? null : MaterialCompat.resolve(materialFilter);
        Map<Material, ShopItem> sellable = new HashMap<Material, ShopItem>();
        for (Category category : categories.values()) {
            for (ShopItem item : category.items) if (item.sell >= 0 && !sellable.containsKey(item.material)) sellable.put(item.material, item);
        }
        double total = 0;
        int totalItems = 0;
        ItemStack[] contents = player.getInventory().getContents();
        for (int slot = 0; slot < contents.length; slot++) {
            ItemStack stack = contents[slot];
            if (stack == null || stack.getType() == Material.AIR) continue;
            if (filter != null && stack.getType() != filter) continue;
            ShopItem item = sellable.get(stack.getType());
            if (item == null) continue;
            if (!plugin.getConfig().getBoolean("settings.sell-damaged-items", false) && stack.getDurability() > 0) continue;
            total += item.sell * stack.getAmount();
            totalItems += stack.getAmount();
            contents[slot] = null;
        }
        if (totalItems == 0) { message(player, "nothing-to-sell"); return 0; }
        if (!economy.deposit(player, total)) { message(player, "economy-missing"); return 0; }
        player.getInventory().setContents(contents);
        message(player, "sold", "%amount%", String.valueOf(totalItems), "%item%", "items", "%price%", format(total));
        successSound(player);
        return total;
    }

    private int count(Player player, Material material) {
        int total = 0;
        for (ItemStack stack : player.getInventory().getContents()) {
            if (stack != null && stack.getType() == material && allowedDamage(stack)) total += stack.getAmount();
        }
        return total;
    }

    private int remove(Player player, Material material, int wanted) {
        int remaining = wanted;
        ItemStack[] contents = player.getInventory().getContents();
        for (int slot = 0; slot < contents.length && remaining > 0; slot++) {
            ItemStack stack = contents[slot];
            if (stack == null || stack.getType() != material || !allowedDamage(stack)) continue;
            int take = Math.min(remaining, stack.getAmount());
            stack.setAmount(stack.getAmount() - take);
            remaining -= take;
            if (stack.getAmount() <= 0) contents[slot] = null;
        }
        player.getInventory().setContents(contents);
        return wanted - remaining;
    }

    private boolean allowedDamage(ItemStack stack) {
        return plugin.getConfig().getBoolean("settings.sell-damaged-items", false) || stack.getDurability() == 0;
    }

    private boolean canFit(Player player, ItemStack wanted) {
        int remaining = wanted.getAmount();
        for (ItemStack stack : player.getInventory().getContents()) {
            if (stack == null || stack.getType() == Material.AIR) remaining -= wanted.getMaxStackSize();
            else if (stack.isSimilar(wanted)) remaining -= Math.max(0, stack.getMaxStackSize() - stack.getAmount());
            if (remaining <= 0) return true;
        }
        return false;
    }

    private boolean checkCooldown(Player player) {
        if (player.hasPermission("zyreshop.bypasscooldown")) return true;
        long now = System.currentTimeMillis();
        long delay = plugin.getConfig().getLong("settings.transaction-cooldown-ms", 250L);
        Long previous = cooldowns.get(player.getUniqueId());
        if (previous != null && now - previous < delay) { message(player, "cooldown"); return false; }
        cooldowns.put(player.getUniqueId(), now);
        return true;
    }

    private void fill(Inventory inventory, String path) {
        if (!guiBool(path + ".enabled", true)) return;
        Material fallback = MaterialCompat.resolve("BLACK_STAINED_GLASS_PANE,STAINED_GLASS_PANE");
        Material material = guiMaterial(path + ".material", fallback);
        String name = guiText(path + ".name", " ");
        List<String> lore = guiLore(path + ".lore", Collections.<String>emptyList(), Collections.<String, String>emptyMap());
        ItemStack filler = createItem(material, name, lore);
        for (int i = 0; i < inventory.getSize(); i++) inventory.setItem(i, filler);
    }

    private void setGuiButton(Inventory inventory, String path, int fallbackSlot, Material fallbackMaterial, Map<String, String> placeholders) {
        if (!guiBool(path + ".enabled", true)) return;
        int slot = guiInt(path + ".slot", fallbackSlot);
        if (!validSlot(slot, inventory.getSize())) return;
        Material material = guiMaterial(path + ".material", fallbackMaterial);
        String name = apply(guiText(path + ".name", " "), placeholders);
        List<String> lore = guiLore(path + ".lore", Collections.<String>emptyList(), placeholders);
        inventory.setItem(slot, createItem(material, name, lore));
    }

    private void setTradeButton(Inventory inventory, Player player, ShopItem item, String path, int amount, boolean buy) {
        if (!guiBool(path + ".enabled", true)) return;
        Map<String, String> ph = itemPlaceholders(player, item, amount);
        ph.put("{amount}", String.valueOf(amount));
        double unit = buy ? item.buy : item.sell;
        ph.put("{total}", unit >= 0 ? format(unit * amount) : guiText("text.unavailable", "Unavailable"));
        Material fallback = MaterialCompat.resolve(buy ? "LIME_STAINED_GLASS_PANE,STAINED_GLASS_PANE" : "RED_STAINED_GLASS_PANE,STAINED_GLASS_PANE");
        setGuiButton(inventory, path, -1, fallback, ph);
    }

    private int amountForTradeSlot(int slot, boolean buy) {
        String prefix = buy ? "buy-" : "sell-";
        int[] amounts = new int[]{1, 16, 32, 64};
        for (int amount : amounts) if (slot == guiInt("menus.trade.buttons." + prefix + amount + ".slot", -999)) return amount;
        return -1;
    }

    private Map<String, String> itemPlaceholders(Player player, ShopItem item, int amount) {
        Map<String, String> ph = new HashMap<String, String>();
        ph.put("{item}", Chat.strip(item.displayName));
        ph.put("{material}", item.material.name());
        ph.put("{buy}", item.buy >= 0 ? format(item.buy) : guiText("text.unavailable", "Unavailable"));
        ph.put("{sell}", item.sell >= 0 ? format(item.sell) : guiText("text.unavailable", "Unavailable"));
        ph.put("{balance}", format(economy.balance(player)));
        ph.put("{owned}", String.valueOf(count(player, item.material)));
        ph.put("{amount}", String.valueOf(amount));
        ph.put("{total}", item.buy >= 0 ? format(item.buy * amount) : guiText("text.unavailable", "Unavailable"));
        ph.put("{receive}", item.sell >= 0 ? format(item.sell * amount) : guiText("text.unavailable", "Unavailable"));
        return ph;
    }

    private int normalizedSize(int requested) {
        int size = Math.max(9, Math.min(54, requested));
        return ((size + 8) / 9) * 9;
    }

    private boolean validSlot(int slot, int size) { return slot >= 0 && slot < size; }

    private List<Integer> defaultContentSlots(int size) {
        List<Integer> slots = new ArrayList<Integer>();
        int limit = Math.max(0, size - 9);
        for (int i = 0; i < limit; i++) slots.add(i);
        return slots;
    }

    private List<Integer> guiSlots(String path, List<Integer> fallback) {
        List<Integer> values = gui.getIntegerList(path);
        return values == null || values.isEmpty() ? fallback : values;
    }

    private Material guiMaterial(String path, Material fallback) {
        Material material = MaterialCompat.resolve(gui.getString(path, fallback == null ? "STONE" : fallback.name()));
        return material == null || !material.isItem() ? (fallback == null ? Material.STONE : fallback) : material;
    }

    private String guiText(String path, String fallback) { return Chat.color(gui.getString(path, fallback)); }
    private int guiInt(String path, int fallback) { return gui.getInt(path, fallback); }
    private boolean guiBool(String path, boolean fallback) { return gui.getBoolean(path, fallback); }

    private List<String> guiLore(String path, List<String> fallback, Map<String, String> placeholders) {
        List<String> source = gui.isList(path) ? gui.getStringList(path) : fallback;
        List<String> result = new ArrayList<String>();
        for (String line : source) result.add(apply(Chat.color(line), placeholders));
        return result;
    }

    private String apply(String value, Map<String, String> placeholders) {
        String out = value == null ? "" : value;
        for (Map.Entry<String, String> entry : placeholders.entrySet()) out = out.replace(entry.getKey(), entry.getValue());
        return Chat.color(out);
    }

    private ItemStack createItem(Material material, String name, List<String> lore) {
        Material safe = material;
        if (safe == null || !safe.isItem()) safe = Material.STONE;
        ItemStack item = new ItemStack(safe, 1);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(name);
            if (lore != null && !lore.isEmpty()) meta.setLore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }

    void message(Player player, String key, String... replacements) {
        String value = plugin.getConfig().getString("messages." + key, key);
        for (int i = 0; i + 1 < replacements.length; i += 2) value = value.replace(replacements[i], replacements[i + 1]);
        player.sendMessage(Chat.color(plugin.getConfig().getString("messages.prefix", "") + value));
    }

    String format(double value) {
        return plugin.getConfig().getString("settings.currency-symbol", "$") + moneyFormat.format(value);
    }

    boolean economyAvailable() { return economy.available(); }

    private void closeIfConfigured(Player player) {
        if (plugin.getConfig().getBoolean("settings.close-after-transaction", false)) player.closeInventory();
    }

    private void successSound(Player player) { play(player, "ENTITY_EXPERIENCE_ORB_PICKUP", "ORB_PICKUP", 1.2F); }
    private void failSound(Player player) { play(player, "ENTITY_VILLAGER_NO", "VILLAGER_NO", 1.0F); }

    private void play(Player player, String modern, String legacy, float pitch) {
        if (!plugin.getConfig().getBoolean("settings.sounds", true)) return;
        try { player.playSound(player.getLocation(), Sound.valueOf(modern), 0.7F, pitch); }
        catch (Throwable ignored) {
            try { player.playSound(player.getLocation(), Sound.valueOf(legacy), 0.7F, pitch); } catch (Throwable ignoredAgain) {}
        }
    }

    private String trimTitle(String title) {
        return title.length() > 32 ? title.substring(0, 32) : title;
    }

    private void log(Player player, String action, ShopItem item, int amount, double total) {
        if (!plugin.getConfig().getBoolean("settings.log-transactions", true)) return;
        plugin.getLogger().log(Level.INFO, "{0} {1} {2}x {3} for {4}", new Object[]{player.getName(), action, amount, item.material.name(), total});
    }
}
