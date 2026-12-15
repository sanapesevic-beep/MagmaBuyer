package me.magmabuyer;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.*;

public class MagmaBuyer extends JavaPlugin implements Listener {

    private Economy econ;
    private File playersFile;
    private FileConfiguration playersConfig;

    private final Map<Material, Double> mineItems = new LinkedHashMap<>();
    private final Map<Material, Double> blockItems = new LinkedHashMap<>();
    private final Map<Material, Double> farmItems = new LinkedHashMap<>();
    private final Map<Material, Double> mobItems = new LinkedHashMap<>();
    private final Map<Material, Double> allPrices = new HashMap<>();

    private final String PREFIX = ChatColor.translateAlternateColorCodes('&', "&6&lMAGMA &8» &f");
    private final String TITLE_MAIN = ChatColor.translateAlternateColorCodes('&', "&4&lMagma &8| &0Скупщик ресурсов");
    private final String TITLE_CATS = ChatColor.translateAlternateColorCodes('&', "&4&lMagma &8| &0Ассортимент");
    private final String TITLE_SHOP = ChatColor.translateAlternateColorCodes('&', "&4&lMagma &8| &0Баер-Шоп");

        @Override
    public void onEnable() {
        saveDefaultConfig();
        setupPlayersFile();
        initPrices();
        getServer().getPluginManager().registerEvents(this, this);

        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (!setupEconomy()) {
                getLogger().severe("[MagmaBuyer] ВНИМАНИЕ: Экономика (CMI/Vault) не найдена! Проверь настройку Economy в CMI.");
            } else {
                getLogger().info("[MagmaBuyer] Экономика успешно подключена (" + econ.getName() + ")!");
            }
        }, 40L);
    }

    private boolean setupEconomy() {
        if (getServer().getPluginManager().getPlugin("Vault") == null) return false;
        RegisteredServiceProvider<Economy> rsp = getServer().getServicesManager().getRegistration(Economy.class);
        if (rsp == null) return false;
        econ = rsp.getProvider();
        return econ != null;
    }

    private void setupPlayersFile() {
        playersFile = new File(getDataFolder(), "players.yml");
        if (!playersFile.exists()) {
            try { playersFile.createNewFile(); } catch (IOException ignored) {}
        }
        playersConfig = YamlConfiguration.loadConfiguration(playersFile);
    }

    private void savePlayers() {
        try { playersConfig.save(playersFile); } catch (IOException ignored) {}
    }

    private void initPrices() {
        mineItems.put(Material.COAL, 0.50);
        mineItems.put(Material.COPPER_INGOT, 0.50);
        mineItems.put(Material.IRON_INGOT, 0.80);
        mineItems.put(Material.GOLD_INGOT, 0.80);
        mineItems.put(Material.LAPIS_LAZULI, 0.10);
        mineItems.put(Material.REDSTONE, 0.15);
        mineItems.put(Material.DIAMOND, 1.00);
        mineItems.put(Material.EMERALD, 1.00);
        mineItems.put(Material.NETHERITE_SCRAP, 50.00);
        mineItems.put(Material.ANCIENT_DEBRIS, 45.00);
        mineItems.put(Material.NETHERITE_INGOT, 210.00);
        mineItems.put(Material.AMETHYST_SHARD, 5.00);
        mineItems.put(Material.FLINT, 1.00);
        mineItems.put(Material.RAW_COPPER, 0.40);
        mineItems.put(Material.RAW_IRON, 0.65);
        mineItems.put(Material.RAW_GOLD, 0.65);
                mineItems.put(Material.RAW_COPPER_BLOCK, 3.60);
        mineItems.put(Material.RAW_IRON_BLOCK, 5.85);
        mineItems.put(Material.RAW_GOLD_BLOCK, 5.85);

        blockItems.put(Material.STONE, 0.10);
        blockItems.put(Material.COBBLESTONE, 0.10);
        blockItems.put(Material.ANDESITE, 0.25);
        blockItems.put(Material.DIORITE, 0.25);
        blockItems.put(Material.GRANITE, 0.25);
        blockItems.put(Material.COBBLED_DEEPSLATE, 0.15);
        blockItems.put(Material.DEEPSLATE, 0.15);
        blockItems.put(Material.TUFF, 0.25);
        blockItems.put(Material.CALCITE, 0.50);
        blockItems.put(Material.DRIPSTONE_BLOCK, 1.00);
        blockItems.put(Material.POINTED_DRIPSTONE, 1.00);
        blockItems.put(Material.OBSIDIAN, 5.00);
        blockItems.put(Material.END_STONE, 0.50);
        blockItems.put(Material.GRASS_BLOCK, 0.25);
        blockItems.put(Material.DIRT, 0.15);
        blockItems.put(Material.GRAVEL, 0.10);
        blockItems.put(Material.SAND, 0.30);
        blockItems.put(Material.SOUL_SAND, 0.50);
        blockItems.put(Material.SOUL_SOIL, 0.70);
        Material[] logs = {Material.OAK_LOG, Material.SPRUCE_LOG, Material.BIRCH_LOG, Material.JUNGLE_LOG,
                Material.ACACIA_LOG, Material.DARK_OAK_LOG, Material.MANGROVE_LOG, Material.CHERRY_LOG,
                Material.CRIMSON_STEM, Material.WARPED_STEM};
        for (Material log : logs) blockItems.put(log, 1.00);

        farmItems.put(Material.WHEAT, 3.00);
        farmItems.put(Material.WHEAT_SEEDS, 0.50);
        farmItems.put(Material.CARROT, 3.00);
        farmItems.put(Material.POTATO, 3.00);
        farmItems.put(Material.POISONOUS_POTATO, 35.00);
        farmItems.put(Material.BEETROOT, 5.00);
        farmItems.put(Material.BEETROOT_SEEDS, 1.00);
        farmItems.put(Material.PUMPKIN, 10.00);
        farmItems.put(Material.PUMPKIN_SEEDS, 2.00);
        farmItems.put(Material.MELON_SLICE, 1.00);
        farmItems.put(Material.COCOA_BEANS, 10.00);
        farmItems.put(Material.SUGAR_CANE, 7.00);
        farmItems.put(Material.SUGAR, 8.00);
        farmItems.put(Material.BAMBOO, 4.00);
        farmItems.put(Material.CACTUS, 4.00);
        farmItems.put(Material.NETHER_WART, 4.00);
        farmItems.put(Material.SWEET_BERRIES, 6.00);
        farmItems.put(Material.CHORUS_FRUIT, 5.00);
        farmItems.put(Material.KELP, 2.00);
        farmItems.put(Material.APPLE, 50.00);
        Material[] saplings = {Material.OAK_SAPLING, Material.SPRUCE_SAPLING, Material.BIRCH_SAPLING,
                Material.JUNGLE_SAPLING, Material.ACACIA_SAPLING, Material.DARK_OAK_SAPLING,
                Material.MANGROVE_PROPAGULE, Material.CHERRY_SAPLING};
        for (Material sap : saplings) farmItems.put(sap, 2.00);

        mobItems.put(Material.ROTTEN_FLESH, 5.00);
        mobItems.put(Material.BONE, 5.00);
        mobItems.put(Material.ARROW, 2.00);
        mobItems.put(Material.STRING, 10.00);
        mobItems.put(Material.SPIDER_EYE, 5.00);
        mobItems.put(Material.GUNPOWDER, 20.00);
        mobItems.put(Material.ENDER_PEARL, 0.50);
        mobItems.put(Material.SLIME_BALL, 20.00);
        mobItems.put(Material.MAGMA_CREAM, 20.00);
        mobItems.put(Material.BLAZE_ROD, 25.00);
        mobItems.put(Material.BREEZE_ROD, 25.00);
        mobItems.put(Material.GHAST_TEAR, 100.00);
        mobItems.put(Material.WITHER_SKELETON_SKULL, 50.00);
        mobItems.put(Material.SHULKER_SHELL, 50.00);
        mobItems.put(Material.LEATHER, 5.00);
        mobItems.put(Material.FEATHER, 5.00);
        mobItems.put(Material.HONEYCOMB, 50.00);
        mobItems.put(Material.COD, 10.00);
        mobItems.put(Material.SALMON, 10.00);
        mobItems.put(Material.PUFFERFISH, 150.00);
        mobItems.put(Material.TROPICAL_FISH, 150.00);
        for (Material m : Material.values()) {
            if (m.name().endsWith("_WOOL")) mobItems.put(m, 3.00);
        }

        allPrices.putAll(mineItems);
        allPrices.putAll(blockItems);
        allPrices.putAll(farmItems);
        allPrices.putAll(mobItems);
    }

    private int getUpgradeLevel(UUID uuid) { return playersConfig.getInt(uuid + ".level", 0); }
    private double getMultiplier(UUID uuid) { return Math.round((1.0 + (getUpgradeLevel(uuid) * 0.1)) * 10.0) / 10.0; }
    private int getPoints(UUID uuid) { return playersConfig.getInt(uuid + ".points", 0); }
    private void addPoints(UUID uuid, int amount) { playersConfig.set(uuid + ".points", getPoints(uuid) + amount); savePlayers(); }
        public void openMainMenu(Player p) {
        Inventory inv = Bukkit.createInventory(null, 54, TITLE_MAIN);
        UUID uuid = p.getUniqueId();
        double mult = getMultiplier(uuid);
        int lvl = getUpgradeLevel(uuid);
        int points = getPoints(uuid);

        ItemStack glass = createItem(Material.ORANGE_STAINED_GLASS_PANE, "&6&lMAGMA");
        for (int i = 45; i < 54; i++) inv.setItem(i, glass);

        inv.setItem(47, createItem(Material.MAGMA_CREAM,
                "&6&lMagma &c&lБаер-Шоп",
                "&7Обменивайте очки скупщика на редкие",
                "&7предметы сервера &6Magma&7!",
                "&fВаши очки: &e" + points + " ★",
                "",
                "&aНажмите, чтобы открыть"));

        inv.setItem(49, createItem(Material.EMERALD_BLOCK,
                "&a&lПРОДАТЬ ПРЕДМЕТЫ",
                "&7Положите ресурсы в свободные слоты выше",
                "&7и нажмите сюда для продажи.",
                "",
                "&fТекущий множитель: &6" + mult + "x",
                "&fБонус за 1 предмет: &e+1 очко Magma"));

        List<String> upgLore = new ArrayList<>();
        upgLore.add("&7Текущий уровень: &e" + lvl + " / 20");
        upgLore.add("&7Текущий множитель: &6" + mult + "x");
        upgLore.add("");
        if (lvl < 20) {
            double nextMult = Math.round((mult + 0.1) * 10.0) / 10.0;
            upgLore.add("&7Следующий уровень: &6" + nextMult + "x");
            upgLore.add("&7Стоимость улучшения: &a10,000 монет");
            upgLore.add("");
            upgLore.add("&eНажмите, чтобы прокачать!");
        } else {
            upgLore.add("&c&lМАКСИМАЛЬНЫЙ УРОВЕНЬ (3.0x)");
        }
        inv.setItem(51, createItem(Material.BLAZE_POWDER, "&6&lПрокачка множителя Magma", upgLore.toArray(new String[0])));

        inv.setItem(53, createItem(Material.BOOK,
                "&e&lАссортимент Magma",
                "&7Посмотреть все принимаемые ресурсы",
                "&7по категориям и их базовую цену."));

        p.openInventory(inv);
    }

    public void openCategoriesMenu(Player p) {
        Inventory inv = Bukkit.createInventory(null, 27, TITLE_CATS);
        ItemStack glass = createItem(Material.BLACK_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 27; i++) inv.setItem(i, glass);

        inv.setItem(10, createItem(Material.DIAMOND_PICKAXE, "&6&lШахта", "&7Руды, слитки, самоцветы", "&eНажмите, чтобы открыть"));
        inv.setItem(12, createItem(Material.MAGMA_BLOCK, "&c&lБлоки", "&7Камень, земля, дерево, обсидиан", "&eНажмите, чтобы открыть"));
        inv.setItem(14, createItem(Material.WHEAT, "&a&lРастительность", "&7Урожай, семена, саженцы", "&eНажмите, чтобы открыть"));
        inv.setItem(16, createItem(Material.BLAZE_ROD, "&e&lМобы", "&7Лут с мобов, рыба, шерсть", "&eНажмите, чтобы открыть"));
        inv.setItem(22, createItem(Material.ARROW, "&cНазад в скупщика Magma"));
        p.openInventory(inv);
    }

    public void openCategoryItems(Player p, String catName, Map<Material, Double> items) {
        Inventory inv = Bukkit.createInventory(null, 54, ChatColor.translateAlternateColorCodes('&', "&4&lMagma &8| &0" + catName));
        double mult = getMultiplier(p.getUniqueId());
        int slot = 0;
        for (Map.Entry<Material, Double> entry : items.entrySet()) {
            if (slot >= 45) break;
            double base = entry.getValue();
            double withMult = Math.round((base * mult) * 100.0) / 100.0;
            inv.setItem(slot++, createItem(entry.getKey(),
                    "&6" + entry.getKey().name(),
                    "&7Базовая цена: &a" + base + " монет",
                    "&7С вашим множителем (" + mult + "x): &e" + withMult + " монет"));
        }
        inv.setItem(49, createItem(Material.ARROW, "&cНазад к категориям"));
        p.openInventory(inv);
    }

    public void openBuyerShop(Player p) {
        Inventory inv = Bukkit.createInventory(null, 54, TITLE_SHOP);
        int points = getPoints(p.getUniqueId());
        boolean isAdmin = p.hasPermission("magmabuyer.admin");

        ConfigurationSection sec = getConfig().getConfigurationSection("shop");
        if (sec != null) {
            for (String key : sec.getKeys(false)) {
                int slot = Integer.parseInt(key);
                if (slot < 0 || slot >= 45) continue;
                ItemStack item = sec.getItemStack(key + ".item");
                int cost = sec.getInt(key + ".cost");
                if (item != null) {
                    ItemStack display = item.clone();
                    ItemMeta meta = display.getItemMeta();
                    List<String> lore = meta.hasLore() ? meta.getLore() : new ArrayList<>();
                    lore.add("");
                    lore.add(color("&7Цена: &e" + cost + " очков Magma"));
                    lore.add(color("&7Ваши очки: &f" + points));
                    lore.add(color(points >= cost ? "&aНажмите, чтобы купить!" : "&cНедостаточно очков!"));
                    if (isAdmin) {
                        lore.add(color("&8[Админ] Слот #" + slot + " (/buyershop remove " + slot + ")"));
                    }
                    meta.setLore(lore);
                    display.setItemMeta(meta);
                    inv.setItem(slot, display);
                }
            }
        }
        inv.setItem(49, createItem(Material.ARROW, "&cНазад в скупщика Magma"));
        p.openInventory(inv);
    }
        @EventHandler
    public void onInventoryClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        String title = e.getView().getTitle();
        int slot = e.getRawSlot();

        if (title.equals(TITLE_MAIN)) {
            if (slot >= 45 && slot < 54) {
                e.setCancelled(true);
                UUID uuid = p.getUniqueId();

                if (slot == 49) {
                    sellItemsInMenu(p, e.getView().getTopInventory());
                } else if (slot == 47) {
                    returnItemsToPlayer(p, e.getView().getTopInventory());
                    openBuyerShop(p);
                } else if (slot == 51) {
                    int lvl = getUpgradeLevel(uuid);
                    if (lvl >= 20) {
                        p.sendMessage(PREFIX + color("&cУ вас уже максимальный множитель 3.0x!"));
                        return;
                    }
                    if (econ.getBalance(p) < 10000) {
                        p.sendMessage(PREFIX + color("&cНедостаточно монет! Нужно 10,000 монет."));
                        return;
                    }
                    econ.withdrawPlayer(p, 10000);
                    playersConfig.set(uuid + ".level", lvl + 1);
                    savePlayers();
                    p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
                    p.sendMessage(PREFIX + color("&aВы прокачали множитель скупщика Magma до &6" + getMultiplier(uuid) + "x&a!"));
                    returnItemsToPlayer(p, e.getView().getTopInventory());
                    openMainMenu(p);
                } else if (slot == 53) {
                    returnItemsToPlayer(p, e.getView().getTopInventory());
                    openCategoriesMenu(p);
                }
            }
        } else if (title.equals(TITLE_CATS)) {
            e.setCancelled(true);
            if (slot == 10) openCategoryItems(p, "Шахта", mineItems);
            else if (slot == 12) openCategoryItems(p, "Блоки", blockItems);
            else if (slot == 14) openCategoryItems(p, "Растительность", farmItems);
            else if (slot == 16) openCategoryItems(p, "Мобы", mobItems);
            else if (slot == 22) openMainMenu(p);
        } else if (title.startsWith(ChatColor.translateAlternateColorCodes('&', "&4&lMagma &8| &0")) && !title.equals(TITLE_SHOP)) {
            e.setCancelled(true);
            if (slot == 49) openCategoriesMenu(p);
        } else if (title.equals(TITLE_SHOP)) {
            e.setCancelled(true);
            if (slot == 49) {
                openMainMenu(p);
                return;
            }
            if (slot >= 0 && slot < 45 && e.getCurrentItem() != null) {
                ConfigurationSection sec = getConfig().getConfigurationSection("shop." + slot);
                if (sec == null) return;
                int cost = sec.getInt("cost");
                ItemStack reward = sec.getItemStack("item");
                UUID uuid = p.getUniqueId();
                int points = getPoints(uuid);

                if (points < cost) {
                    p.sendMessage(PREFIX + color("&cНедостаточно очков Magma!"));
                    return;
                }
                playersConfig.set(uuid + ".points", points - cost);
                savePlayers();
                p.getInventory().addItem(reward.clone());
                p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1f);
                p.sendMessage(PREFIX + color("&aВы успешно купили предмет за &e" + cost + " очков Magma&a!"));
                openBuyerShop(p);
            }
        }
    }

    private void sellItemsInMenu(Player p, Inventory inv) {
        double totalMoney = 0;
        int totalItemsSold = 0;
        double mult = getMultiplier(p.getUniqueId());

        for (int i = 0; i < 45; i++) {
            ItemStack item = inv.getItem(i);
            if (item == null || item.getType() == Material.AIR) continue;
            if (item.hasItemMeta() && item.getItemMeta().hasDisplayName()) continue;

            Double price = allPrices.get(item.getType());
            if (price != null) {
                int amount = item.getAmount();
                totalMoney += (price * amount) * mult;
                totalItemsSold += amount;
                inv.setItem(i, null);
            }
        }

        if (totalItemsSold == 0) {
            p.sendMessage(PREFIX + color("&cВ меню нет предметов, которые покупает скупщик!"));
            return;
        }

        totalMoney = Math.round(totalMoney * 100.0) / 100.0;
        econ.depositPlayer(p, totalMoney);
        addPoints(p.getUniqueId(), totalItemsSold);

        p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_YES, 1f, 1f);
        p.sendMessage(PREFIX + color("&aВы продали &f" + totalItemsSold + " шт. &aна сумму &6" + totalMoney + " монет &7(множитель " + mult + "x)&a!"));
        p.sendMessage(PREFIX + color("&e+ " + totalItemsSold + " очков скупщика Magma!"));
        openMainMenu(p);
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent e) {
        if (e.getView().getTitle().equals(TITLE_MAIN) && e.getPlayer() instanceof Player p) {
            returnItemsToPlayer(p, e.getInventory());
        }
    }

    private void returnItemsToPlayer(Player p, Inventory inv) {
        for (int i = 0; i < 45; i++) {
            ItemStack item = inv.getItem(i);
            if (item != null && item.getType() != Material.AIR) {
                HashMap<Integer, ItemStack> left = p.getInventory().addItem(item);
                for (ItemStack drop : left.values()) {
                    p.getWorld().dropItemNaturally(p.getLocation(), drop);
                }
                inv.setItem(i, null);
            }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onCommandPreprocess(PlayerCommandPreprocessEvent e) {
        String msg = e.getMessage().trim();
        String[] args = msg.split(" ");
        String cmd = args[0].toLowerCase();

        if (cmd.equals("/buyer") || cmd.equals("/b") || cmd.equals("/skup") || cmd.equals("/magmabuyer")) {
            e.setCancelled(true);
            openMainMenu(e.getPlayer());
            return;
        }

        if (cmd.equals("/buyershop")) {
            e.setCancelled(true);
            Player p = e.getPlayer();
            if (!p.hasPermission("magmabuyer.admin")) {
                p.sendMessage(PREFIX + color("&cУ вас нет прав!"));
                return;
            }
            if (args.length >= 3 && args[1].equalsIgnoreCase("add")) {
                ItemStack hand = p.getInventory().getItemInMainHand();
                if (hand.getType() == Material.AIR) {
                    p.sendMessage(PREFIX + color("&cВозьмите предмет в главную руку!"));
                    return;
                }
                int cost;
                try {
                    cost = Integer.parseInt(args[2]);
                } catch (NumberFormatException ex) {
                    p.sendMessage(PREFIX + color("&cУкажите целое число очков!"));
                    return;
                }

                int freeSlot = -1;
                for (int i = 0; i < 45; i++) {
                    if (!getConfig().contains("shop." + i)) {
                        freeSlot = i;
                        break;
                    }
                }
                if (freeSlot == -1) {
                    p.sendMessage(PREFIX + color("&cMagma Баер-Шоп переполнен (максимум 45 предметов)!"));
                    return;
                }

                getConfig().set("shop." + freeSlot + ".item", hand.clone());
                getConfig().set("shop." + freeSlot + ".cost", cost);
                saveConfig();
                p.sendMessage(PREFIX + color("&aПредмет добавлен в Magma Баер-Шоп (слот #" + freeSlot + ") за " + cost + " очков!"));
                return;
            }

            if (args.length >= 3 && args[1].equalsIgnoreCase("remove")) {
                int slotToRemove;
                try {
                    slotToRemove = Integer.parseInt(args[2]);
                } catch (NumberFormatException ex) {
                    p.sendMessage(PREFIX + color("&cУкажите номер слота (от 0 до 44)!"));
                    return;
                }
                if (!getConfig().contains("shop." + slotToRemove)) {
                    p.sendMessage(PREFIX + color("&cВ слоте #" + slotToRemove + " нет предмета!"));
                    return;
                }
                getConfig().set("shop." + slotToRemove, null);
                saveConfig();
                p.sendMessage(PREFIX + color("&aПредмет из слота #" + slotToRemove + " успешно удалён из Magma Баер-Шопа!"));
                return;
            }

            p.sendMessage(PREFIX + color("&cИспользование: /buyershop add <цена> или /buyershop remove <слот>"));
        }
    }

    private ItemStack createItem(Material mat, String name, String... loreLines) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(color(name));
        if (loreLines.length > 0) {
            List<String> lore = new ArrayList<>();
            for (String line : loreLines) lore.add(color(line));
            meta.setLore(lore);
        }
        item.setItemMeta(meta);
        return item;
    }

    private String color(String s) {
        return ChatColor.translateAlternateColorCodes('&', s);
    }
}
