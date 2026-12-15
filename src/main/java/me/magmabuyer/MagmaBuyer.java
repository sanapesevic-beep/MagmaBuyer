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
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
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
    private final Map<Material, String> ruNames = new HashMap<>();

    private final String PREFIX = ChatColor.translateAlternateColorCodes('&', "&6&lMAGMA &8» &f");
    private final String TITLE_MAIN = ChatColor.translateAlternateColorCodes('&', "&4&lMagma &8| &0Скупщик ресурсов");
    private final String TITLE_CATS = ChatColor.translateAlternateColorCodes('&', "&4&lMagma &8| &0Ассортимент");
    private final String TITLE_SHOP = ChatColor.translateAlternateColorCodes('&', "&4&lMagma &8| &0Баер-Шоп");
    private final String TITLE_AUTO = ChatColor.translateAlternateColorCodes('&', "&4&lMagma &8| &0Автопродажа");

    @Override
    public void onEnable() {
        saveDefaultConfig();
        setupPlayersFile();
        initPrices();
        loadCustomAssortment();
        getServer().getPluginManager().registerEvents(this, this);

        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (!setupEconomy()) {
                getLogger().severe("[MagmaBuyer] Экономика (CMI/Vault) не найдена!");
            } else {
                getLogger().info("[MagmaBuyer] Экономика подключена (" + econ.getName() + ")!");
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

    private void reg(Map<Material, Double> cat, Material mat, String name, double price) {
        cat.put(mat, price);
        ruNames.put(mat, name);
        allPrices.put(mat, price);
    }
        private Map<Material, Double> getCategoryMap(String cat) {
        return switch (cat.toLowerCase()) {
            case "mine", "шахта" -> mineItems;
            case "blocks", "блоки" -> blockItems;
            case "farm", "растительность" -> farmItems;
            case "mobs", "мобы" -> mobItems;
            default -> null;
        };
    }

    private void loadCustomAssortment() {
        ConfigurationSection sec = getConfig().getConfigurationSection("assortment");
        if (sec == null) return;
        for (String catKey : sec.getKeys(false)) {
            Map<Material, Double> target = getCategoryMap(catKey);
            if (target == null) continue;
            ConfigurationSection itemsSec = sec.getConfigurationSection(catKey);
            if (itemsSec == null) continue;
            for (String matName : itemsSec.getKeys(false)) {
                Material mat = Material.matchMaterial(matName);
                if (mat == null) continue;
                reg(target, mat, itemsSec.getString(matName + ".name", mat.name()), itemsSec.getDouble(matName + ".price"));
            }
        }
    }

    private void initPrices() {
        reg(mineItems, Material.COAL, "Уголь", 0.50);
        reg(mineItems, Material.COPPER_INGOT, "Медный слиток", 0.50);
        reg(mineItems, Material.IRON_INGOT, "Железный слиток", 0.80);
        reg(mineItems, Material.GOLD_INGOT, "Золотой слиток", 0.80);
        reg(mineItems, Material.LAPIS_LAZULI, "Лазурит", 0.10);
        reg(mineItems, Material.REDSTONE, "Редстоун пыль", 0.15);
        reg(mineItems, Material.DIAMOND, "Алмаз", 1.00);
        reg(mineItems, Material.EMERALD, "Изумруд", 1.00);
        reg(mineItems, Material.NETHERITE_SCRAP, "Незеритовый лом", 50.00);
        reg(mineItems, Material.ANCIENT_DEBRIS, "Древний обломок", 45.00);
        reg(mineItems, Material.NETHERITE_INGOT, "Незеритовый слиток", 210.00);
        reg(mineItems, Material.AMETHYST_SHARD, "Осколок аметиста", 5.00);
        reg(mineItems, Material.FLINT, "Кремень", 1.00);
        reg(mineItems, Material.RAW_COPPER, "Рудная медь", 0.40);
        reg(mineItems, Material.RAW_IRON, "Рудное железо", 0.65);
        reg(mineItems, Material.RAW_GOLD, "Рудное золото", 0.65);
        reg(mineItems, Material.RAW_COPPER_BLOCK, "Блок рудной меди", 3.60);
        reg(mineItems, Material.RAW_IRON_BLOCK, "Блок рудного железа", 5.85);
        reg(mineItems, Material.RAW_GOLD_BLOCK, "Блок рудного золота", 5.85);

        reg(blockItems, Material.STONE, "Камень", 0.10);
        reg(blockItems, Material.COBBLESTONE, "Булыжник", 0.10);
        reg(blockItems, Material.ANDESITE, "Андезит", 0.25);
        reg(blockItems, Material.DIORITE, "Диорит", 0.25);
        reg(blockItems, Material.GRANITE, "Гранит", 0.25);
        reg(blockItems, Material.COBBLED_DEEPSLATE, "Колотый глубинный сланец", 0.15);
        reg(blockItems, Material.DEEPSLATE, "Глубинный сланец", 0.15);
        reg(blockItems, Material.TUFF, "Туф", 0.25);
        reg(blockItems, Material.CALCITE, "Кальцит", 0.50);
        reg(blockItems, Material.DRIPSTONE_BLOCK, "Блок капельника", 1.00);
        reg(blockItems, Material.POINTED_DRIPSTONE, "Капельник", 1.00);
        reg(blockItems, Material.OBSIDIAN, "Обсидиан", 5.00);
        reg(blockItems, Material.END_STONE, "Эндерняк", 0.50);
        reg(blockItems, Material.GRASS_BLOCK, "Дёрн", 0.25);
        reg(blockItems, Material.DIRT, "Земля", 0.15);
        reg(blockItems, Material.GRAVEL, "Гравий", 0.10);
        reg(blockItems, Material.SAND, "Песок", 0.30);
        reg(blockItems, Material.SOUL_SAND, "Песок душ", 0.50);
        reg(blockItems, Material.SOUL_SOIL, "Почва душ", 0.70);
        reg(blockItems, Material.OAK_LOG, "Дубовое бревно", 1.00);
        reg(blockItems, Material.SPRUCE_LOG, "Еловое бревно", 1.00);
        reg(blockItems, Material.BIRCH_LOG, "Берёзовое бревно", 1.00);
        reg(blockItems, Material.JUNGLE_LOG, "Бревно тропического дерева", 1.00);
        reg(blockItems, Material.ACACIA_LOG, "Акациевое бревно", 1.00);
        reg(blockItems, Material.DARK_OAK_LOG, "Бревно тёмного дуба", 1.00);
        reg(blockItems, Material.MANGROVE_LOG, "Мангровое бревно", 1.00);
        reg(blockItems, Material.CHERRY_LOG, "Вишнёвое бревно", 1.00);
        reg(blockItems, Material.CRIMSON_STEM, "Багровый стебель", 1.00);
        reg(blockItems, Material.WARPED_STEM, "Искажённый стебель", 1.00);
                reg(farmItems, Material.WHEAT, "Пшеница", 3.00);
        reg(farmItems, Material.WHEAT_SEEDS, "Семена пшеницы", 0.50);
        reg(farmItems, Material.CARROT, "Морковь", 3.00);
        reg(farmItems, Material.POTATO, "Картофель", 3.00);
        reg(farmItems, Material.POISONOUS_POTATO, "Ядовитый картофель", 35.00);
        reg(farmItems, Material.BEETROOT, "Свёкла", 5.00);
        reg(farmItems, Material.BEETROOT_SEEDS, "Семена свёклы", 1.00);
        reg(farmItems, Material.PUMPKIN, "Тыква", 10.00);
        reg(farmItems, Material.PUMPKIN_SEEDS, "Семена тыквы", 2.00);
        reg(farmItems, Material.MELON_SLICE, "Ломтик арбуза", 1.00);
        reg(farmItems, Material.COCOA_BEANS, "Какао-бобы", 10.00);
        reg(farmItems, Material.SUGAR_CANE, "Сахарный тростник", 7.00);
        reg(farmItems, Material.SUGAR, "Сахар", 8.00);
        reg(farmItems, Material.BAMBOO, "Бамбук", 4.00);
        reg(farmItems, Material.CACTUS, "Кактус", 4.00);
        reg(farmItems, Material.NETHER_WART, "Незер-нарост", 4.00);
        reg(farmItems, Material.SWEET_BERRIES, "Сладкие ягоды", 6.00);
        reg(farmItems, Material.CHORUS_FRUIT, "Плод хоруса", 5.00);
        reg(farmItems, Material.KELP, "Ламинария", 2.00);
        reg(farmItems, Material.APPLE, "Яблоко", 50.00);
        reg(farmItems, Material.OAK_SAPLING, "Саженец дуба", 2.00);
        reg(farmItems, Material.SPRUCE_SAPLING, "Саженец ели", 2.00);
        reg(farmItems, Material.BIRCH_SAPLING, "Саженец берёзы", 2.00);
        reg(farmItems, Material.JUNGLE_SAPLING, "Саженец тропического дерева", 2.00);
        reg(farmItems, Material.ACACIA_SAPLING, "Саженец акации", 2.00);
        reg(farmItems, Material.DARK_OAK_SAPLING, "Саженец тёмного дуба", 2.00);
        reg(farmItems, Material.MANGROVE_PROPAGULE, "Мангровый отросток", 2.00);
        reg(farmItems, Material.CHERRY_SAPLING, "Саженец вишни", 2.00);

        reg(mobItems, Material.ROTTEN_FLESH, "Гнилая плоть", 5.00);
        reg(mobItems, Material.BONE, "Кость", 5.00);
        reg(mobItems, Material.ARROW, "Стрела", 2.00);
        reg(mobItems, Material.STRING, "Нить", 10.00);
        reg(mobItems, Material.SPIDER_EYE, "Паучий глаз", 5.00);
        reg(mobItems, Material.GUNPOWDER, "Порох", 20.00);
        reg(mobItems, Material.ENDER_PEARL, "Эндер-жемчуг", 0.50);
        reg(mobItems, Material.SLIME_BALL, "Сгусток слизи", 20.00);
        reg(mobItems, Material.MAGMA_CREAM, "Сгусток магмы", 20.00);
        reg(mobItems, Material.BLAZE_ROD, "Огненный стержень", 25.00);
        reg(mobItems, Material.BREEZE_ROD, "Вихревой стержень", 25.00);
        reg(mobItems, Material.GHAST_TEAR, "Слеза гаста", 100.00);
        reg(mobItems, Material.WITHER_SKELETON_SKULL, "Череп визер-скелета", 50.00);
        reg(mobItems, Material.SHULKER_SHELL, "Панцирь шалкера", 50.00);
        reg(mobItems, Material.LEATHER, "Кожа", 5.00);
        reg(mobItems, Material.FEATHER, "Перо", 5.00);
        reg(mobItems, Material.HONEYCOMB, "Пчелиные соты", 50.00);
        reg(mobItems, Material.COD, "Сырая треска", 10.00);
        reg(mobItems, Material.SALMON, "Сырой лосось", 10.00);
        reg(mobItems, Material.PUFFERFISH, "Иглобрюх", 150.00);
        reg(mobItems, Material.TROPICAL_FISH, "Тропическая рыба", 150.00);
        reg(mobItems, Material.WHITE_WOOL, "Белая шерсть", 3.00);
        reg(mobItems, Material.ORANGE_WOOL, "Оранжевая шерсть", 3.00);
        reg(mobItems, Material.MAGENTA_WOOL, "Пурпурная шерсть", 3.00);
        reg(mobItems, Material.LIGHT_BLUE_WOOL, "Голубая шерсть", 3.00);
        reg(mobItems, Material.YELLOW_WOOL, "Жёлтая шерсть", 3.00);
        reg(mobItems, Material.LIME_WOOL, "Лаймовая шерсть", 3.00);
        reg(mobItems, Material.PINK_WOOL, "Розовая шерсть", 3.00);
        reg(mobItems, Material.GRAY_WOOL, "Серая шерсть", 3.00);
        reg(mobItems, Material.LIGHT_GRAY_WOOL, "Светло-серая шерсть", 3.00);
        reg(mobItems, Material.CYAN_WOOL, "Бирюзовая шерсть", 3.00);
        reg(mobItems, Material.PURPLE_WOOL, "Фиолетовая шерсть", 3.00);
        reg(mobItems, Material.BLUE_WOOL, "Синяя шерсть", 3.00);
        reg(mobItems, Material.BROWN_WOOL, "Коричневая шерсть", 3.00);
        reg(mobItems, Material.GREEN_WOOL, "Зелёная шерсть", 3.00);
        reg(mobItems, Material.RED_WOOL, "Красная шерсть", 3.00);
        reg(mobItems, Material.BLACK_WOOL, "Чёрная шерсть", 3.00);
    }

    private int getUpgradeLevel(UUID uuid) { return playersConfig.getInt(uuid + ".level", 0); }
    private double getMultiplier(UUID uuid) { return Math.round((1.0 + (getUpgradeLevel(uuid) * 0.1)) * 10.0) / 10.0; }
    private int getPoints(UUID uuid) { return playersConfig.getInt(uuid + ".points", 0); }
    private void addPoints(UUID uuid, int amount) { playersConfig.set(uuid + ".points", getPoints(uuid) + amount); savePlayers(); }
    private boolean isAutoSellEnabled(UUID uuid) { return playersConfig.getBoolean(uuid + ".autosell.enabled", false); }
    private boolean isItemAutoSell(UUID uuid, Material mat) { return playersConfig.getBoolean(uuid + ".autosell.items." + mat.name(), false); }
        public void openMainMenu(Player p) {
        Inventory inv = Bukkit.createInventory(null, 54, TITLE_MAIN);
        UUID uuid = p.getUniqueId();
        double mult = getMultiplier(uuid);
        int lvl = getUpgradeLevel(uuid);
        int points = getPoints(uuid);
        boolean autoOn = isAutoSellEnabled(uuid);

        ItemStack glass = createItem(Material.ORANGE_STAINED_GLASS_PANE, "&6&lMAGMA");
        for (int i = 45; i < 54; i++) inv.setItem(i, glass);

        // Слот 45: Автопродажа
        inv.setItem(45, createItem(autoOn ? Material.LIME_DYE : Material.GRAY_DYE,
                "&6&lАвтопродажа Magma",
                "&7Статус: " + (autoOn ? "&aВКЛЮЧЕНА" : "&cВЫКЛЮЧЕНА"),
                "&7Автоматически продаёт выбранные",
                "&7ресурсы сразу при подборе!",
                "",
                "&eНажмите, чтобы настроить"));

        // Слот 47: Баер-Шоп
        inv.setItem(47, createItem(Material.MAGMA_CREAM,
                "&6&lMagma &c&lБаер-Шоп",
                "&7Обменивайте очки скупщика на редкие",
                "&7предметы сервера &6Magma&7!",
                "&fВаши очки: &e" + points + " ★",
                "",
                "&aНажмите, чтобы открыть"));

        // Слот 49: Кнопка Продать (с подсчётом)
        updateSellButton(p, inv);

        // Слот 51: Прокачка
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

        // Слот 53: Ассортимент
        inv.setItem(53, createItem(Material.BOOK,
                "&e&lАссортимент Magma",
                "&7Посмотреть все принимаемые ресурсы",
                "&7по категориям и их базовую цену."));

        p.openInventory(inv);
    }

    private void updateSellButton(Player p, Inventory inv) {
        double mult = getMultiplier(p.getUniqueId());
        double total = 0;
        int count = 0;
        for (int i = 0; i < 45; i++) {
            ItemStack item = inv.getItem(i);
            if (item == null || item.getType() == Material.AIR) continue;
            if (item.hasItemMeta() && item.getItemMeta().hasDisplayName()) continue;
            Double price = allPrices.get(item.getType());
            if (price != null) {
                total += (price * item.getAmount()) * mult;
                count += item.getAmount();
            }
        }
        total = Math.round(total * 100.0) / 100.0;
        inv.setItem(49, createItem(Material.EMERALD_BLOCK,
                "&a&lПРОДАТЬ ПРЕДМЕТЫ",
                "&7Положите ресурсы в свободные слоты выше",
                "&7и нажмите сюда для продажи.",
                "",
                "&fИтого выйдет: &6&l" + total + " монет &7(" + count + " шт.)",
                "&fТекущий множитель: &6" + mult + "x",
                "&fБонус: &e+" + count + " очков Magma"));
    }

    public void openAutoSellMenu(Player p) {
        Inventory inv = Bukkit.createInventory(null, 27, TITLE_AUTO);
        UUID uuid = p.getUniqueId();
        boolean autoOn = isAutoSellEnabled(uuid);

        inv.setItem(10, createItem(Material.DIAMOND_PICKAXE, "&6&lАвтопродажа: Шахта", "&7Выбрать ресурсы из шахты"));
        inv.setItem(12, createItem(Material.MAGMA_BLOCK, "&c&lАвтопродажа: Блоки", "&7Выбрать блоки для автопродажи"));
        inv.setItem(14, createItem(Material.WHEAT, "&a&lАвтопродажа: Растительность", "&7Выбрать урожай и семена"));
        inv.setItem(16, createItem(Material.BLAZE_ROD, "&e&lАвтопродажа: Мобы", "&7Выбрать лут с мобов"));

        inv.setItem(19, createItem(Material.LIME_WOOL, "&a&lВключить все предметы", "&7Активировать автопродажу для всего списка"));
        inv.setItem(21, createItem(autoOn ? Material.EMERALD_BLOCK : Material.REDSTONE_BLOCK,
                autoOn ? "&a&lАВТОПРОДАЖА: ВКЛЮЧЕНА" : "&c&lАВТОПРОДАЖА: ВЫКЛЮЧЕНА",
                "&eНажмите, чтобы переключить"));
        inv.setItem(23, createItem(Material.RED_WOOL, "&c&lВыключить все предметы", "&7Отключить автопродажу для всех предметов"));
        inv.setItem(26, createItem(Material.ARROW, "&cНазад в скупщика Magma"));
        p.openInventory(inv);
    }

    public void openAutoSellCategory(Player p, String catName, Map<Material, Double> items) {
        Inventory inv = Bukkit.createInventory(null, 54, ChatColor.translateAlternateColorCodes('&', "&4&lMagma Авто &8| &0" + catName));
        UUID uuid = p.getUniqueId();
        int slot = 0;
        for (Material mat : items.keySet()) {
            if (slot >= 45) break;
            boolean enabled = isItemAutoSell(uuid, mat);
            String displayName = ruNames.getOrDefault(mat, mat.name());
            inv.setItem(slot++, createItem(mat,
                    (enabled ? "&a✔ " : "&c✖ ") + "&6" + displayName,
                    "&7Автопродажа предмета: " + (enabled ? "&aВКЛЮЧЕНА" : "&cВЫКЛЮЧЕНА"),
                    "",
                    "&eНажмите, чтобы переключить"));
        }
        inv.setItem(49, createItem(Material.ARROW, "&cНазад к настройкам автопродажи"));
        p.openInventory(inv);
                                   }
        public void openCategoriesMenu(Player p) {
        Inventory inv = Bukkit.createInventory(null, 27, TITLE_CATS);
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
            String displayName = ruNames.getOrDefault(entry.getKey(), entry.getKey().name());
            inv.setItem(slot++, createItem(entry.getKey(),
                    "&6" + displayName,
                    "&7Базовая цена: &a" + base + " монет",
                    "&7С вашим множителем (" + mult + "x): &e" + withMult + " монет"));
        }
        inv.setItem(49, createItem(Material.ARROW, "&cНазад к категориям"));
        p.openInventory(inv);
    }

    public void openBuyerShop(Player p) {
        Inventory inv = Bukkit.createInventory(null, 54, TITLE_SHOP);
        int points = getPoints(p.getUniqueId());
        boolean isAdmin = p.isOp() || p.hasPermission("magmabuyer.admin");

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
                    if (isAdmin) lore.add(color("&8[Админ] Слот #" + slot + " (/buyershop remove " + slot + ")"));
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
    public void onPickup(EntityPickupItemEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        UUID uuid = p.getUniqueId();
        if (!isAutoSellEnabled(uuid)) return;

        ItemStack item = e.getItem().getItemStack();
        if (item.hasItemMeta() && item.getItemMeta().hasDisplayName()) return;
        Material mat = item.getType();
        if (!isItemAutoSell(uuid, mat)) return;

        Double price = allPrices.get(mat);
        if (price == null || econ == null) return;

        int amount = item.getAmount();
        double earned = Math.round(((price * amount) * getMultiplier(uuid)) * 100.0) / 100.0;
        e.setCancelled(true);
        e.getItem().remove();
        econ.depositPlayer(p, earned);
        addPoints(uuid, amount);
        p.sendActionBar(color("&6&lMAGMA АВТО &8» &a+" + earned + " монет &7(+" + amount + " ★)"));
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent e) {
        if (e.getView().getTitle().equals(TITLE_MAIN) && e.getWhoClicked() instanceof Player p) {
            Bukkit.getScheduler().runTaskLater(this, () -> updateSellButton(p, e.getView().getTopInventory()), 1L);
        }
            }
        @EventHandler
    public void onInventoryClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        String title = e.getView().getTitle();
        int slot = e.getRawSlot();
        UUID uuid = p.getUniqueId();

        if (title.equals(TITLE_MAIN)) {
            if (slot >= 45 && slot < 54) {
                e.setCancelled(true);
                if (slot == 45) {
                    returnItemsToPlayer(p, e.getView().getTopInventory());
                    openAutoSellMenu(p);
                } else if (slot == 49) {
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
                    p.sendMessage(PREFIX + color("&aМножитель скупщика Magma прокачан до &6" + getMultiplier(uuid) + "x&a!"));
                    returnItemsToPlayer(p, e.getView().getTopInventory());
                    openMainMenu(p);
                } else if (slot == 53) {
                    returnItemsToPlayer(p, e.getView().getTopInventory());
                    openCategoriesMenu(p);
                }
            } else {
                Bukkit.getScheduler().runTaskLater(this, () -> updateSellButton(p, e.getView().getTopInventory()), 1L);
            }
        } else if (title.equals(TITLE_AUTO)) {
            e.setCancelled(true);
            if (slot == 10) openAutoSellCategory(p, "Шахта", mineItems);
            else if (slot == 12) openAutoSellCategory(p, "Блоки", blockItems);
            else if (slot == 14) openAutoSellCategory(p, "Растительность", farmItems);
            else if (slot == 16) openAutoSellCategory(p, "Мобы", mobItems);
            else if (slot == 19) {
                for (Material m : allPrices.keySet()) playersConfig.set(uuid + ".autosell.items." + m.name(), true);
                savePlayers();
                p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1f);
                p.sendMessage(PREFIX + color("&aАвтопродажа включена для ВСЕХ предметов!"));
            } else if (slot == 21) {
                playersConfig.set(uuid + ".autosell.enabled", !isAutoSellEnabled(uuid));
                savePlayers();
                p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1f);
                openAutoSellMenu(p);
            } else if (slot == 23) {
                playersConfig.set(uuid + ".autosell.items", null);
                savePlayers();
                p.playSound(p.getLocation(), Sound.ENTITY_ITEM_BREAK, 1f, 1f);
                p.sendMessage(PREFIX + color("&cАвтопродажа выключена для всех предметов!"));
            } else if (slot == 26) openMainMenu(p);
        } else if (title.startsWith(ChatColor.translateAlternateColorCodes('&', "&4&lMagma Авто &8| &0"))) {
            e.setCancelled(true);
            if (slot == 49) {
                openAutoSellMenu(p);
                return;
            }
            if (slot >= 0 && slot < 45 && e.getCurrentItem() != null) {
                Material mat = e.getCurrentItem().getType();
                playersConfig.set(uuid + ".autosell.items." + mat.name(), !isItemAutoSell(uuid, mat));
                savePlayers();
                String cat = ChatColor.stripColor(title).replace("Magma Авто | ", "");
                Map<Material, Double> map = getCategoryMap(cat);
                if (map != null) openAutoSellCategory(p, cat, map);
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
            if (slot == 49) { openMainMenu(p); return; }
            if (slot >= 0 && slot < 45 && e.getCurrentItem() != null) {
                ConfigurationSection sec = getConfig().getConfigurationSection("shop." + slot);
                if (sec == null) return;
                int cost = sec.getInt("cost");
                ItemStack reward = sec.getItemStack("item");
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
                for (ItemStack drop : left.values()) p.getWorld().dropItemNaturally(p.getLocation(), drop);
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

        if (cmd.equals("/buyeradd")) {
            e.setCancelled(true);
            Player p = e.getPlayer();
            if (!p.isOp() && !p.hasPermission("magmabuyer.admin")) { p.sendMessage(PREFIX + color("&cНужны права OP!")); return; }
            if (args.length < 3) { p.sendMessage(PREFIX + color("&cИспользование: /buyeradd <mine|blocks|farm|mobs> <цена> [название]")); return; }
            Map<Material, Double> target = getCategoryMap(args[1]);
            if (target == null) { p.sendMessage(PREFIX + color("&cКатегории: mine, blocks, farm, mobs")); return; }
            ItemStack hand = p.getInventory().getItemInMainHand();
            if (hand.getType() == Material.AIR) { p.sendMessage(PREFIX + color("&cВозьмите предмет в руку!")); return; }
            double price;
            try { price = Double.parseDouble(args[2]); } catch (NumberFormatException ex) { p.sendMessage(PREFIX + color("&cНеверная цена!")); return; }
            String customName = args.length >= 4 ? String.join(" ", Arrays.copyOfRange(args, 3, args.length)) : hand.getType().name();
            String catKey = args[1].toLowerCase();
            reg(target, hand.getType(), customName, price);
            getConfig().set("assortment." + catKey + "." + hand.getType().name() + ".price", price);
            getConfig().set("assortment." + catKey + "." + hand.getType().name() + ".name", customName);
            saveConfig();
            p.sendMessage(PREFIX + color("&aПредмет &6" + customName + " &aдобавлен в &e" + catKey + " &aза &6" + price + " монет&a!"));
            return;
        }

        if (cmd.equals("/buyerremove")) {
            e.setCancelled(true);
            Player p = e.getPlayer();
            if (!p.isOp() && !p.hasPermission("magmabuyer.admin")) { p.sendMessage(PREFIX + color("&cНужны права OP!")); return; }
            ItemStack hand = p.getInventory().getItemInMainHand();
            if (hand.getType() == Material.AIR) { p.sendMessage(PREFIX + color("&cВозьмите предмет в руку!")); return; }
            Material mat = hand.getType();
            mineItems.remove(mat); blockItems.remove(mat); farmItems.remove(mat); mobItems.remove(mat);
            allPrices.remove(mat); ruNames.remove(mat);
            for (String c : List.of("mine", "blocks", "farm", "mobs", "шахта", "блоки", "растительность", "мобы")) {
                getConfig().set("assortment." + c + "." + mat.name(), null);
            }
            saveConfig();
            p.sendMessage(PREFIX + color("&aПредмет &6" + mat.name() + " &aудалён из скупщика!"));
            return;
        }

        if (cmd.equals("/buyershop")) {
            e.setCancelled(true);
            Player p = e.getPlayer();
            if (!p.isOp() && !p.hasPermission("magmabuyer.admin")) { p.sendMessage(PREFIX + color("&cНужны права OP!")); return; }
            if (args.length >= 3 && args[1].equalsIgnoreCase("add")) {
                ItemStack hand = p.getInventory().getItemInMainHand();
                if (hand.getType() == Material.AIR) { p.sendMessage(PREFIX + color("&cВозьмите предмет в руку!")); return; }
                int cost;
                try { cost = Integer.parseInt(args[2]); } catch (NumberFormatException ex) { p.sendMessage(PREFIX + color("&cУкажите целое число!")); return; }
                int freeSlot = -1;
                for (int i = 0; i < 45; i++) { if (!getConfig().contains("shop." + i)) { freeSlot = i; break; } }
                if (freeSlot == -1) { p.sendMessage(PREFIX + color("&cМагазин переполнен!")); return; }
                getConfig().set("shop." + freeSlot + ".item", hand.clone());
                getConfig().set("shop." + freeSlot + ".cost", cost);
                saveConfig();
                p.sendMessage(PREFIX + color("&aТовар добавлен в Баер-Шоп (слот #" + freeSlot + ") за " + cost + " очков!"));
                return;
            }
            if (args.length >= 3 && args[1].equalsIgnoreCase("remove")) {
                int slotToRemove;
                try { slotToRemove = Integer.parseInt(args[2]); } catch (NumberFormatException ex) { p.sendMessage(PREFIX + color("&cНеверный слот!")); return; }
                if (!getConfig().contains("shop." + slotToRemove)) { p.sendMessage(PREFIX + color("&cСлот пуст!")); return; }
                getConfig().set("shop." + slotToRemove, null);
                saveConfig();
                p.sendMessage(PREFIX + color("&aТовар из слота #" + slotToRemove + " удалён!"));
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
