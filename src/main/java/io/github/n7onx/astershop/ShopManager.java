package io.github.n7onx.astershop;

import io.github.n7onx.astershop.util.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.permissions.PermissionAttachmentInfo;

import java.io.File;
import java.text.DecimalFormat;
import java.util.*;
import java.util.logging.Level;

final class ShopManager {
    private final AsterShop plugin;
    private final EconomyBridge economy;
    private final Map<String, Category> categories = new LinkedHashMap<String, Category>();
    private final Map<UUID, MenuSession> sessions = new HashMap<UUID, MenuSession>();
    private final Map<UUID, Long> cooldowns = new HashMap<UUID, Long>();
    private DecimalFormat moneyFormat = new DecimalFormat("#,##0.##");
    private YamlConfiguration gui;
    private final Map<Material, Double> sellPrices = new EnumMap<>(Material.class);
    /** What it costs to buy or craft each item from the shop. Empty when prevent-exploits is off. */
    private final Map<Material, Double> cheapest = new EnumMap<>(Material.class);
    private int itemCount;

    ShopManager(AsterShop plugin, EconomyBridge economy) {
        this.plugin = plugin;
        this.economy = economy;
    }

    void reload() {
        categories.clear();
        sessions.clear();
        sellPrices.clear();
        cheapest.clear();
        itemCount = 0;
        gui = YamlConfiguration.loadConfiguration(new File(plugin.getDataFolder(), "gui.yml"));
        moneyFormat = new DecimalFormat(plugin.getConfig().getString("settings.decimal-format", "#,##0.##"));
        Prices prices = new Prices();
        File shopsFile = new File(plugin.getDataFolder(), "shops.yml");
        YamlConfiguration shops = YamlConfiguration.loadConfiguration(shopsFile);
        int generated = new AutoCatalog(plugin, prices).addMissing(shopsFile, shops);
        if (generated > 0) plugin.getLogger().info("Added " + generated + " safe vanilla items to shops.yml. Existing prices were not changed.");
        ConfigurationSection configuredCategories = plugin.getConfig().getConfigurationSection("categories");
        if (configuredCategories == null) return;

        for (String id : configuredCategories.getKeys(false)) {
            ConfigurationSection c = configuredCategories.getConfigurationSection(id);
            if (c == null) continue;
            Material icon = MaterialCompat.resolve(c.getString("icon", "CHEST"));
            if (icon == null) icon = Material.CHEST;
            String title = shops.getString(id + ".title", "&8Shop: " + id);
            Category category = new Category(id.toLowerCase(), c.getInt("slot", 0), c.getString("name", id), icon,
                    c.getStringList("lore"), title);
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
                    String display = i.getString("name", MaterialCompat.pretty(itemId));
                    ShopItem item = new ShopItem(itemId, id, aliases, material, display, i.getDouble("buy", -1), i.getDouble("sell", -1));
                    category.items.add(item);
                    itemCount++;
                }
            }
            categories.put(category.id, category);
        }
        setSellPrices(prices);
    }

    /** Collects what the shop pays per material, lowered where buying and crafting would make money from nothing. */
    private void setSellPrices(Prices prices) {
        Map<Material, Double> buy = new EnumMap<>(Material.class);
        for (Category category : categories.values()) {
            for (ShopItem item : category.items) {
                if (item.buy >= 0) buy.merge(item.material, item.buy, Math::min);
                if (item.sell >= 0) sellPrices.merge(item.material, item.sell, Math::max);
            }
        }
        if (!plugin.getConfig().getBoolean("settings.prevent-exploits")) return;
        cheapest.putAll(prices.cheapest(buy));
        for (Map.Entry<Material, Double> entry : sellPrices.entrySet()) {
            double cost = cheapest.getOrDefault(entry.getKey(), Double.POSITIVE_INFINITY);
            if (entry.getValue() <= cost + 1e-9) continue;
            plugin.getLogger().warning(entry.getKey() + " sells for " + entry.getValue() + " but can be bought or crafted from the shop for "
                    + String.format(Locale.ROOT, "%.2f", cost) + ". Paying that instead. Fix the prices in shops.yml.");
        }
    }

    /** @return what this player gets for one, or -1 if the shop doesn't buy it */
    private double sellPrice(Player player, Material material) {
        Double price = sellPrices.get(material);
        if (price == null) return -1;
        // Never more than it costs to get from the shop, whatever multiplier the player has.
        return Math.min(price * multiplier(player), cheapest.getOrDefault(material, Double.POSITIVE_INFINITY));
    }

    /** The best astershop.multiplier.N permission, where N is a percentage: 150 pays 1.5 times as much. */
    private double multiplier(Player player) {
        double best = 100;
        for (PermissionAttachmentInfo info : player.getEffectivePermissions()) {
            if (!info.getValue() || !info.getPermission().startsWith("astershop.multiplier.")) continue;
            try {
                best = Math.max(best, Integer.parseInt(info.getPermission().substring(21)));
            } catch (NumberFormatException ignored) {
            }
        }
        return best / 100;
    }

    void closeMenus() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            Inventory top = player.getOpenInventory().getTopInventory();
            MenuSession session = sessions.get(player.getUniqueId());
            if (top.getHolder(false) instanceof SellMenu) {
                // The close event no longer reaches this plugin while it is being disabled.
                giveBack(player, top);
                player.closeInventory();
            } else if (session != null && session.inventory.equals(top)) player.closeInventory();
        }
        sessions.clear();
    }

    void forget(Player player) {
        sessions.remove(player.getUniqueId());
        cooldowns.remove(player.getUniqueId());
    }

    int getItemCount() { return itemCount; }
    Set<String> getCategoryIds() { return categories.keySet(); }
    MenuSession getSession(Player player) { return sessions.get(player.getUniqueId()); }
    void removeSession(Player player) { sessions.remove(player.getUniqueId()); }

    void openCategories(Player player) {
        int size = normalizedSize(guiInt("menus.categories.size", plugin.getConfig().getInt("settings.rows", 3) * 9));
        Inventory inventory = Bukkit.createInventory(null, size, Text.of(guiText("menus.categories.title", plugin.getConfig().getString("settings.title", "&8Shop"))));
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
        Category category = categoryId.startsWith("search:") ? search(categoryId.substring(7)) : categories.get(categoryId.toLowerCase());
        if (category == null) return false;
        int size = normalizedSize(guiInt("menus.category.size", 54));
        List<Integer> contentSlots = guiSlots("menus.category.content-slots", defaultContentSlots(size));
        int pageSize = Math.max(1, contentSlots.size());
        int maxPage = Math.max(0, (category.items.size() - 1) / pageSize);
        page = Math.max(0, Math.min(maxPage, page));
        Map<String, String> placeholders = new HashMap<String, String>();
        placeholders.put("{category}", Text.plain(category.name));
        placeholders.put("{page}", String.valueOf(page + 1));
        placeholders.put("{pages}", String.valueOf(maxPage + 1));
        Inventory inventory = Bukkit.createInventory(null, size, Text.of(apply(guiText("menus.category.title", "&8Shop: &f{category} &7({page}/{pages})"), placeholders)));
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

    private Category search(String text) {
        Category results = new Category("search:" + text, -1, "Search", Material.COMPASS, List.of(), "");
        Set<Material> seen = new HashSet<>();
        String wanted = text.toLowerCase(Locale.ROOT);
        for (Category category : categories.values()) {
            for (ShopItem item : category.items) {
                String name = Text.plain(item.displayName).toLowerCase(Locale.ROOT);
                boolean match = name.contains(wanted) || item.material.name().toLowerCase(Locale.ROOT).replace('_', ' ').contains(wanted);
                if (match && seen.add(item.material)) results.items.add(item);
            }
        }
        return results;
    }

    void openSearch(Player player, String text) {
        if (search(text).items.isEmpty()) message(player, "nothing-found", "%search%", text);
        else openCategory(player, "search:" + text, 0);
    }

    void openTransaction(Player player, ShopItem item, String categoryId, int page) {
        int size = normalizedSize(guiInt("menus.trade.size", 45));
        Map<String, String> base = itemPlaceholders(player, item, 1);
        Inventory inventory = Bukkit.createInventory(null, size, Text.of(apply(guiText("menus.trade.title", "&8Trade: &f{item}"), base)));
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

    void handleClick(Player player, int rawSlot) {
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
        player.getInventory().addItem(stack);
        message(player, "bought", "%amount%", String.valueOf(amount), "%item%", item.displayName, "%price%", format(total));
        successSound(player);
        log(player, "BUY", item, amount, total);
        closeIfConfigured(player);
    }

    private void sell(Player player, ShopItem item, int amount) {
        double each = sellPrice(player, item.material);
        if (each < 0) { message(player, "sell-disabled"); return; }
        int removed = amount <= 0 ? 0 : remove(player, item.material, amount);
        if (removed <= 0) { message(player, "nothing-to-sell"); failSound(player); return; }
        double total = cents(each * removed);
        if (!economy.deposit(player, total)) {
            player.getInventory().addItem(new ItemStack(item.material, removed));
            message(player, "deposit-failed"); return;
        }
        message(player, "sold", "%amount%", String.valueOf(removed), "%item%", item.displayName, "%price%", format(total));
        successSound(player);
        log(player, "SELL", item, removed, total);
        closeIfConfigured(player);
    }

    private static double cents(double value) {
        return Math.floor(value * 100 + 1e-6) / 100;
    }

    /** Sells everything sellable in these slots and empties them. Leaves the slots alone if the payment fails. */
    private boolean sellSlots(Player player, ItemStack[] slots, Material filter) {
        double total = 0;
        int amount = 0;
        List<Integer> sold = new ArrayList<>();
        for (int slot = 0; slot < slots.length; slot++) {
            ItemStack stack = slots[slot];
            if (stack == null || stack.isEmpty() || (filter != null && stack.getType() != filter)) continue;
            double each = sellPrice(player, stack.getType());
            if (each < 0 || !isPlain(stack)) continue;
            total += each * stack.getAmount();
            amount += stack.getAmount();
            sold.add(slot);
        }
        total = cents(total);
        if (amount == 0) { message(player, "nothing-to-sell"); failSound(player); return false; }
        if (!economy.deposit(player, total)) { message(player, "deposit-failed"); return false; }
        for (int slot : sold) slots[slot] = null;
        message(player, "sold", "%amount%", String.valueOf(amount), "%item%", amount == 1 ? "item" : "items", "%price%", format(total));
        successSound(player);
        if (plugin.getConfig().getBoolean("settings.log-transactions", true)) {
            plugin.getLogger().info(player.getName() + " SELL " + amount + " items for " + total);
        }
        return true;
    }

    void sellAll(Player player, String materialFilter) {
        Material filter = materialFilter == null ? null : MaterialCompat.resolve(materialFilter);
        if (materialFilter != null && filter == null) { message(player, "nothing-found", "%search%", materialFilter); return; }
        ItemStack[] contents = player.getInventory().getStorageContents();
        if (sellSlots(player, contents, filter)) player.getInventory().setStorageContents(contents);
    }

    void sellHand(Player player) {
        ItemStack[] hand = {player.getInventory().getItemInMainHand()};
        if (sellSlots(player, hand, null)) player.getInventory().setItemInMainHand(null);
    }

    void openSellMenu(Player player) {
        player.openInventory(new SellMenu(Text.of(guiText("text.sell-title", "<dark_gray>Put items here to sell"))).getInventory());
    }

    void sellContents(Player player, Inventory inventory) {
        if (inventory.isEmpty()) return;
        ItemStack[] contents = inventory.getContents();
        if (sellSlots(player, contents, null)) inventory.setContents(contents);
        giveBack(player, inventory);
    }

    private void giveBack(Player player, Inventory inventory) {
        for (ItemStack item : inventory.getContents()) {
            if (item == null) continue;
            for (ItemStack left : player.getInventory().addItem(item).values()) {
                player.getWorld().dropItem(player.getLocation(), left, drop -> drop.setOwner(player.getUniqueId()));
            }
        }
        inventory.clear();
    }

    void worth(Player player) {
        ItemStack hand = player.getInventory().getItemInMainHand();
        double each = hand.isEmpty() || !isPlain(hand) ? -1 : sellPrice(player, hand.getType());
        if (each < 0) message(player, "sell-disabled");
        else message(player, "worth", "%item%", MaterialCompat.pretty(hand.getType().name()), "%price%", format(each),
                "%total%", format(cents(each * hand.getAmount())), "%amount%", String.valueOf(hand.getAmount()));
    }

    private int count(Player player, Material material) {
        int total = 0;
        for (ItemStack stack : player.getInventory().getStorageContents()) {
            if (stack != null && stack.getType() == material && isPlain(stack)) total += stack.getAmount();
        }
        return total;
    }

    private int remove(Player player, Material material, int wanted) {
        int remaining = wanted;
        ItemStack[] contents = player.getInventory().getStorageContents();
        for (int slot = 0; slot < contents.length && remaining > 0; slot++) {
            ItemStack stack = contents[slot];
            if (stack == null || stack.getType() != material || !isPlain(stack)) continue;
            int take = Math.min(remaining, stack.getAmount());
            stack.setAmount(stack.getAmount() - take);
            remaining -= take;
            if (stack.getAmount() <= 0) contents[slot] = null;
        }
        player.getInventory().setStorageContents(contents);
        return wanted - remaining;
    }

    /** Named, enchanted and filled items are worth more than the shop pays, so they are never sold. */
    private boolean isPlain(ItemStack stack) {
        ItemStack compare = stack;
        if (plugin.getConfig().getBoolean("settings.sell-damaged-items", false) && stack.getItemMeta() instanceof Damageable) {
            compare = stack.clone();
            compare.editMeta(Damageable.class, meta -> meta.setDamage(0));
        }
        return compare.isSimilar(ItemStack.of(stack.getType()));
    }

    private boolean canFit(Player player, ItemStack wanted) {
        int remaining = wanted.getAmount();
        for (ItemStack stack : player.getInventory().getStorageContents()) {
            if (stack == null || stack.isEmpty()) remaining -= wanted.getMaxStackSize();
            else if (stack.isSimilar(wanted)) remaining -= Math.max(0, stack.getMaxStackSize() - stack.getAmount());
            if (remaining <= 0) return true;
        }
        return false;
    }

    private boolean checkCooldown(Player player) {
        if (player.hasPermission("astershop.bypasscooldown")) return true;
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
        double unit = buy ? item.buy : sellPrice(player, item.material);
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
        ph.put("{item}", Text.plain(item.displayName));
        ph.put("{material}", item.material.name());
        ph.put("{buy}", item.buy >= 0 ? format(item.buy) : guiText("text.unavailable", "Unavailable"));
        double sell = sellPrice(player, item.material);
        ph.put("{sell}", sell >= 0 ? format(sell) : guiText("text.unavailable", "Unavailable"));
        ph.put("{balance}", format(economy.balance(player)));
        ph.put("{owned}", String.valueOf(count(player, item.material)));
        ph.put("{amount}", String.valueOf(amount));
        ph.put("{total}", item.buy >= 0 ? format(item.buy * amount) : guiText("text.unavailable", "Unavailable"));
        ph.put("{receive}", sell >= 0 ? format(cents(sell * amount)) : guiText("text.unavailable", "Unavailable"));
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

    private String guiText(String path, String fallback) { return gui.getString(path, fallback); }
    private int guiInt(String path, int fallback) { return gui.getInt(path, fallback); }
    private boolean guiBool(String path, boolean fallback) { return gui.getBoolean(path, fallback); }

    private List<String> guiLore(String path, List<String> fallback, Map<String, String> placeholders) {
        List<String> source = gui.isList(path) ? gui.getStringList(path) : fallback;
        List<String> result = new ArrayList<String>();
        for (String line : source) result.add(apply(line, placeholders));
        return result;
    }

    private String apply(String value, Map<String, String> placeholders) {
        String out = value == null ? "" : value;
        for (Map.Entry<String, String> entry : placeholders.entrySet()) out = out.replace(entry.getKey(), entry.getValue());
        return out;
    }

    private ItemStack createItem(Material material, String name, List<String> lore) {
        Material safe = material;
        if (safe == null || !safe.isItem()) safe = Material.STONE;
        ItemStack item = ItemStack.of(safe);
        item.editMeta(meta -> {
            meta.displayName(Text.item(name));
            if (lore != null) meta.lore(Text.items(lore));
        });
        return item;
    }

    void message(CommandSender to, String key, String... replacements) {
        Object[] pairs = new Object[replacements.length];
        for (int i = 0; i < pairs.length; i++) {
            // Item names come from shops.yml and may be coloured. The rest is plain text.
            if (i % 2 == 0) pairs[i] = replacements[i].replace("%", "");
            else pairs[i] = replacements[i - 1].equals("%item%") ? Text.of(replacements[i]) : replacements[i];
        }
        Component text = Text.of(plugin.getConfig().getString("messages." + key), pairs);
        to.sendMessage(Text.of(plugin.getConfig().getString("messages.prefix")).append(text));
    }

    String format(double value) {
        return plugin.getConfig().getString("settings.currency-symbol", "$") + moneyFormat.format(value);
    }

    boolean economyAvailable() { return economy.available(); }

    private void closeIfConfigured(Player player) {
        if (plugin.getConfig().getBoolean("settings.close-after-transaction", false)) player.closeInventory();
    }

    private void successSound(Player player) { play(player, "sounds.success", 1.2F); }
    private void failSound(Player player) { play(player, "sounds.failure", 1.0F); }

    private void play(Player player, String path, float pitch) {
        if (!plugin.getConfig().getBoolean("settings.sounds", true)) return;
        for (String name : gui.getString(path, "").split(",")) {
            for (Sound sound : Registry.SOUND_EVENT) {
                NamespacedKey key = Registry.SOUND_EVENT.getKey(sound);
                if (key == null || !key.getKey().replace('.', '_').equalsIgnoreCase(name.trim().replace('.', '_'))) continue;
                player.playSound(player.getLocation(), sound, 0.7F, pitch);
                return;
            }
        }
    }

    private void log(Player player, String action, ShopItem item, int amount, double total) {
        if (!plugin.getConfig().getBoolean("settings.log-transactions", true)) return;
        plugin.getLogger().log(Level.INFO, "{0} {1} {2}x {3} for {4}", new Object[]{player.getName(), action, amount, item.material.name(), total});
    }
}
