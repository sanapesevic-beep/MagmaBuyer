package me.magmabuyer;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.Statistic;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.*;

public class MagmaBuyer extends JavaPlugin implements Listener {

    private record QuestSpec(
            int level,
            String type,
            String title,
            String description,
            Material material,
            EntityType entityType,
            int amount,
            double bonusPercent
    ) {}

    private Economy econ;
    private File playersFile;
    private FileConfiguration playersConfig;
    private BukkitTask autoSellTask;
    private BukkitTask questTrackTask;

    private final Map<Material, Double> mineItems = new LinkedHashMap<>();
    private final Map<Material, Double> blockItems = new LinkedHashMap<>();
    private final Map<Material, Double> farmItems = new LinkedHashMap<>();
    private final Map<Material, Double> mobItems = new LinkedHashMap<>();

    private final Map<Material, Double> allPrices = new HashMap<>();
    private final Map<Material, Double> allPoints = new HashMap<>();
    private final Map<Material, String> ruNames = new HashMap<>();
    private final Map<Integer, QuestSpec> questsByLevel = new HashMap<>();

    private final Set<UUID> sellingGuiPlayers = new HashSet<>();
    private final Set<UUID> autoProcessingPlayers = new HashSet<>();
    private final Set<UUID> questNotifiedPlayers = new HashSet<>();
    private final Map<UUID, Long> buyerHintCooldown = new HashMap<>();

    private final DecimalFormat fmt = new DecimalFormat("0.##", DecimalFormatSymbols.getInstance(Locale.US));

    private final String PREFIX = color("&6&lMAGMA &8» &f");
    private final String TITLE_MAIN = color("&4&lMagma &8| &0Скупщик ресурсов");
    private final String TITLE_CATS = color("&4&lMagma &8| &0Ассортимент");
    private final String TITLE_SHOP = color("&4&lMagma &8| &0Баер-Шоп");
    private final String TITLE_AUTO = color("&4&lMagma &8| &0Автопродажа");

    private static final double MAX_PRICE_MULTIPLIER = 5.0;
    private static final int MAX_QUEST_LEVELS = 50;

    private String upgradeMode = "quests";
    private double moneyUpgradeCost = 10000.0;
    private double eventMoneyMult = 1.0;
    private double eventPointsMult = 1.0;
    private long eventEndsAt = 0L;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        setupPlayersFile();
        reloadBuyerData();
        getServer().getPluginManager().registerEvents(this, this);

        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (!setupEconomy()) {
                getLogger().severe("[MagmaBuyer] Экономика (CMI/Vault) не найдена!");
            } else {
                getLogger().info("[MagmaBuyer] Экономика подключена (" + econ.getName() + ")!");
            }
            for (Player p : Bukkit.getOnlinePlayers()) {
                syncStatBaselines(p);
            }
        }, 40L);

        autoSellTask = Bukkit.getScheduler().runTaskTimer(this, this::tickAutoSell, 20L, 20L);
        questTrackTask = Bukkit.getScheduler().runTaskTimer(this, this::tickMovementQuests, 40L, 40L);
    }

    @Override
    public void onDisable() {
        if (autoSellTask != null) autoSellTask.cancel();
        if (questTrackTask != null) questTrackTask.cancel();
        savePlayers();
    }

    private void reloadBuyerData() {
        reloadConfig();
        mineItems.clear();
        blockItems.clear();
        farmItems.clear();
        mobItems.clear();
        allPrices.clear();
        allPoints.clear();
        ruNames.clear();
        questsByLevel.clear();

        initPricesAndPoints();
        loadCustomAssortment();
        loadUpgradeSettings();
        loadEventSettings();
        loadQuests();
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
            try {
                playersFile.getParentFile().mkdirs();
                playersFile.createNewFile();
            } catch (IOException ignored) {
            }
        }
        playersConfig = YamlConfiguration.loadConfiguration(playersFile);
    }

    private void savePlayers() {
        try {
            playersConfig.save(playersFile);
        } catch (IOException ignored) {
        }
    }

    private void reg(Map<Material, Double> cat, Material mat, String name, double price, double points) {
        cat.put(mat, price);
        ruNames.put(mat, name);
        allPrices.put(mat, price);
        allPoints.put(mat, points);
    }

    private Map<Material, Double> getCategoryMap(String cat) {
        return switch (cat.toLowerCase(Locale.ROOT)) {
            case "mine", "шахта" -> mineItems;
            case "blocks", "блоки" -> blockItems;
            case "farm", "растительность" -> farmItems;
            case "mobs", "мобы" -> mobItems;
            default -> null;
        };
    }

    private double getDefaultPointsForCategory(String cat, Material mat) {
        if (mat == Material.NETHERITE_INGOT) return 500.0;
        if (mat == Material.NETHERITE_SCRAP) return 100.0;
        if (mat == Material.ANCIENT_DEBRIS) return 70.0;
        if (mat == Material.ENDER_PEARL) return 0.25;

        return switch (cat.toLowerCase(Locale.ROOT)) {
            case "mine", "шахта" -> 0.25;
            case "blocks", "блоки" -> 0.05;
            case "farm", "растительность", "mobs", "мобы" -> 2.50;
            default -> 0.0;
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
                String name = itemsSec.getString(matName + ".name", ruNames.getOrDefault(mat, mat.name()));
                double price = itemsSec.getDouble(matName + ".price", allPrices.getOrDefault(mat, 0.0));
                double pts = itemsSec.getDouble(matName + ".points",
                        allPoints.getOrDefault(mat, getDefaultPointsForCategory(catKey, mat)));
                reg(target, mat, name, price, pts);
            }
        }
    }

    private void loadUpgradeSettings() {
        upgradeMode = getConfig().getString("upgrade.mode", "quests").toLowerCase(Locale.ROOT);
        moneyUpgradeCost = Math.max(0.0, getConfig().getDouble("upgrade.money-cost", 10000.0));
    }

    private void loadEventSettings() {
        eventMoneyMult = Math.max(0.1, getConfig().getDouble("event.money-multiplier", 1.0));
        eventPointsMult = Math.max(0.0, getConfig().getDouble("event.points-multiplier", 1.0));
        eventEndsAt = getConfig().getLong("event.ends-at", 0L);
    }

    private void saveEventSettings() {
        getConfig().set("event.money-multiplier", eventMoneyMult);
        getConfig().set("event.points-multiplier", eventPointsMult);
        getConfig().set("event.ends-at", eventEndsAt);
        saveConfig();
    }

    private void checkEventExpiration() {
        if (eventEndsAt > 0L && System.currentTimeMillis() >= eventEndsAt) {
            eventMoneyMult = 1.0;
            eventPointsMult = 1.0;
            eventEndsAt = 0L;
            saveEventSettings();
        }
    }

    private double getActiveMoneyEventMult() {
        checkEventExpiration();
        return eventMoneyMult;
    }

    private double getActivePointsEventMult() {
        checkEventExpiration();
        return eventPointsMult;
    }

    private void loadQuests() {
        ConfigurationSection sec = getConfig().getConfigurationSection("quests");
        if (sec == null) return;
        for (String key : sec.getKeys(false)) {
            try {
                int targetLevel = Integer.parseInt(key);
                if (targetLevel < 1 || targetLevel > MAX_QUEST_LEVELS) continue;
                ConfigurationSection qSec = sec.getConfigurationSection(key);
                if (qSec == null) continue;

                String type = qSec.getString("type", "sell").toLowerCase(Locale.ROOT);
                int amount = Math.max(1, qSec.getInt("amount", 1));
                double bonusPercent = Math.max(0.0, qSec.getDouble("bonus-percent", 8.0));

                Material mat = null;
                if ("sell".equals(type)) {
                    mat = Material.matchMaterial(qSec.getString("material", ""));
                    if (mat == null) continue;
                }

                EntityType entityType = null;
                if ("kill".equals(type)) {
                    String entityName = qSec.getString("entity", "");
                    try {
                        entityType = EntityType.valueOf(entityName.toUpperCase(Locale.ROOT));
                    } catch (IllegalArgumentException ignored) {
                        continue;
                    }
                }

                String defaultTitle = "Уровень " + targetLevel;
                String defaultDesc = switch (type) {
                    case "kill" -> "Убейте " + amount + " " + (entityType != null ? entityType.name() : "мобов");
                    case "walk" -> "Пройдите/пробегите " + amount + " блоков";
                    case "fly" -> "Пролетите " + amount + " блоков";
                    default -> "Сдайте " + amount + " " + (mat != null ? ruNames.getOrDefault(mat, mat.name()) : "ресурсов");
                };

                String title = qSec.getString("title", defaultTitle);
                String desc = qSec.getString("description", defaultDesc);

                questsByLevel.put(targetLevel, new QuestSpec(
                        targetLevel, type, title, desc, mat, entityType, amount, bonusPercent
                ));
            } catch (NumberFormatException ignored) {
            }
        }
    }
        private int getMaxLevel() {
        if ("quests".equals(upgradeMode)) {
            int maxKey = questsByLevel.keySet().stream().mapToInt(Integer::intValue).max().orElse(0);
            return Math.min(MAX_QUEST_LEVELS, Math.max(1, maxKey));
        }
        return MAX_QUEST_LEVELS;
    }

    private void initPricesAndPoints() {
        reg(mineItems, Material.COAL, "Уголь", 0.50, 0.25);
        reg(mineItems, Material.COPPER_INGOT, "Медный слиток", 0.50, 0.25);
        reg(mineItems, Material.IRON_INGOT, "Железный слиток", 0.80, 0.25);
        reg(mineItems, Material.GOLD_INGOT, "Золотой слиток", 0.80, 0.25);
        reg(mineItems, Material.LAPIS_LAZULI, "Лазурит", 0.10, 0.25);
        reg(mineItems, Material.REDSTONE, "Редстоун пыль", 0.15, 0.25);
        reg(mineItems, Material.DIAMOND, "Алмаз", 1.00, 0.25);
        reg(mineItems, Material.EMERALD, "Изумруд", 1.00, 0.25);
        reg(mineItems, Material.NETHERITE_SCRAP, "Незеритовый лом", 50.00, 100.0);
        reg(mineItems, Material.ANCIENT_DEBRIS, "Древний обломок", 45.00, 70.0);
        reg(mineItems, Material.NETHERITE_INGOT, "Незеритовый слиток", 210.00, 500.0);
        reg(mineItems, Material.AMETHYST_SHARD, "Осколок аметиста", 5.00, 0.25);
        reg(mineItems, Material.FLINT, "Кремень", 1.00, 0.25);
        reg(mineItems, Material.RAW_COPPER, "Рудная медь", 0.40, 0.25);
        reg(mineItems, Material.RAW_IRON, "Рудное железо", 0.65, 0.25);
        reg(mineItems, Material.RAW_GOLD, "Рудное золото", 0.65, 0.25);
        reg(mineItems, Material.RAW_COPPER_BLOCK, "Блок рудной меди", 3.60, 0.25);
        reg(mineItems, Material.RAW_IRON_BLOCK, "Блок рудного железа", 5.85, 0.25);
        reg(mineItems, Material.RAW_GOLD_BLOCK, "Блок рудного золота", 5.85, 0.25);

        reg(blockItems, Material.STONE, "Камень", 0.10, 0.05);
        reg(blockItems, Material.COBBLESTONE, "Булыжник", 0.10, 0.05);
        reg(blockItems, Material.ANDESITE, "Андезит", 0.25, 0.05);
        reg(blockItems, Material.DIORITE, "Диорит", 0.25, 0.05);
        reg(blockItems, Material.GRANITE, "Гранит", 0.25, 0.05);
        reg(blockItems, Material.COBBLED_DEEPSLATE, "Колотый глубинный сланец", 0.15, 0.05);
        reg(blockItems, Material.DEEPSLATE, "Глубинный сланец", 0.15, 0.05);
        reg(blockItems, Material.TUFF, "Туф", 0.25, 0.05);
        reg(blockItems, Material.CALCITE, "Кальцит", 0.50, 0.05);
        reg(blockItems, Material.DRIPSTONE_BLOCK, "Блок капельника", 1.00, 0.05);
        reg(blockItems, Material.POINTED_DRIPSTONE, "Капельник", 1.00, 0.05);
        reg(blockItems, Material.OBSIDIAN, "Обсидиан", 5.00, 0.05);
        reg(blockItems, Material.END_STONE, "Эндерняк", 0.50, 0.05);
        reg(blockItems, Material.GRASS_BLOCK, "Дёрн", 0.25, 0.05);
        reg(blockItems, Material.DIRT, "Земля", 0.15, 0.05);
        reg(blockItems, Material.GRAVEL, "Гравий", 0.10, 0.05);
        reg(blockItems, Material.SAND, "Песок", 0.30, 0.05);
        reg(blockItems, Material.SOUL_SAND, "Песок душ", 0.50, 0.05);
        reg(blockItems, Material.SOUL_SOIL, "Почва душ", 0.70, 0.05);
        reg(blockItems, Material.OAK_LOG, "Дубовое бревно", 1.00, 0.05);
        reg(blockItems, Material.SPRUCE_LOG, "Еловое бревно", 1.00, 0.05);
        reg(blockItems, Material.BIRCH_LOG, "Берёзовое бревно", 1.00, 0.05);
        reg(blockItems, Material.JUNGLE_LOG, "Бревно тропического дерева", 1.00, 0.05);
        reg(blockItems, Material.ACACIA_LOG, "Акациевое бревно", 1.00, 0.05);
        reg(blockItems, Material.DARK_OAK_LOG, "Бревно тёмного дуба", 1.00, 0.05);
        reg(blockItems, Material.MANGROVE_LOG, "Мангровое бревно", 1.00, 0.05);
        reg(blockItems, Material.CHERRY_LOG, "Вишнёвое бревно", 1.00, 0.05);
        reg(blockItems, Material.CRIMSON_STEM, "Багровый стебель", 1.00, 0.05);
        reg(blockItems, Material.WARPED_STEM, "Искажённый стебель", 1.00, 0.05);

        reg(farmItems, Material.WHEAT, "Пшеница", 3.00, 2.50);
        reg(farmItems, Material.WHEAT_SEEDS, "Семена пшеницы", 0.50, 2.50);
        reg(farmItems, Material.CARROT, "Морковь", 3.00, 2.50);
        reg(farmItems, Material.POTATO, "Картофель", 3.00, 2.50);
        reg(farmItems, Material.POISONOUS_POTATO, "Ядовитый картофель", 35.00, 2.50);
        reg(farmItems, Material.BEETROOT, "Свёкла", 5.00, 2.50);
        reg(farmItems, Material.BEETROOT_SEEDS, "Семена свёклы", 1.00, 2.50);
        reg(farmItems, Material.PUMPKIN, "Тыква", 10.00, 2.50);
        reg(farmItems, Material.PUMPKIN_SEEDS, "Семена тыквы", 2.00, 2.50);
        reg(farmItems, Material.MELON_SLICE, "Ломтик арбуза", 1.00, 2.50);
        reg(farmItems, Material.COCOA_BEANS, "Какао-бобы", 10.00, 2.50);
        reg(farmItems, Material.SUGAR_CANE, "Сахарный тростник", 7.00, 2.50);
        reg(farmItems, Material.SUGAR, "Сахар", 8.00, 2.50);
        reg(farmItems, Material.BAMBOO, "Бамбук", 4.00, 2.50);
        reg(farmItems, Material.CACTUS, "Кактус", 4.00, 2.50);
        reg(farmItems, Material.NETHER_WART, "Незер-нарост", 4.00, 2.50);
        reg(farmItems, Material.SWEET_BERRIES, "Сладкие ягоды", 6.00, 2.50);
        reg(farmItems, Material.CHORUS_FRUIT, "Плод хоруса", 5.00, 2.50);
        reg(farmItems, Material.KELP, "Ламинария", 2.00, 2.50);
        reg(farmItems, Material.APPLE, "Яблоко", 50.00, 2.50);
        reg(farmItems, Material.OAK_SAPLING, "Саженец дуба", 2.00, 2.50);
        reg(farmItems, Material.SPRUCE_SAPLING, "Саженец ели", 2.00, 2.50);
        reg(farmItems, Material.BIRCH_SAPLING, "Саженец берёзы", 2.00, 2.50);
        reg(farmItems, Material.JUNGLE_SAPLING, "Саженец тропического дерева", 2.00, 2.50);
        reg(farmItems, Material.ACACIA_SAPLING, "Саженец акации", 2.00, 2.50);
        reg(farmItems, Material.DARK_OAK_SAPLING, "Саженец тёмного дуба", 2.00, 2.50);
        reg(farmItems, Material.MANGROVE_PROPAGULE, "Мангровый отросток", 2.00, 2.50);
        reg(farmItems, Material.CHERRY_SAPLING, "Саженец вишни", 2.00, 2.50);

        reg(mobItems, Material.ROTTEN_FLESH, "Гнилая плоть", 5.00, 2.50);
        reg(mobItems, Material.BONE, "Кость", 5.00, 2.50);
        reg(mobItems, Material.ARROW, "Стрела", 2.00, 2.50);
        reg(mobItems, Material.STRING, "Нить", 10.00, 2.50);
        reg(mobItems, Material.SPIDER_EYE, "Паучий глаз", 5.00, 2.50);
        reg(mobItems, Material.GUNPOWDER, "Порох", 20.00, 2.50);
        reg(mobItems, Material.ENDER_PEARL, "Эндер-жемчуг", 0.50, 0.25);
        reg(mobItems, Material.SLIME_BALL, "Сгусток слизи", 20.00, 2.50);
        reg(mobItems, Material.MAGMA_CREAM, "Сгусток магмы", 20.00, 2.50);
        reg(mobItems, Material.BLAZE_ROD, "Огненный стержень", 25.00, 2.50);
        reg(mobItems, Material.BREEZE_ROD, "Вихревой стержень", 25.00, 2.50);
        reg(mobItems, Material.GHAST_TEAR, "Слеза гаста", 100.00, 2.50);
        reg(mobItems, Material.WITHER_SKELETON_SKULL, "Череп визер-скелета", 50.00, 2.50);
        reg(mobItems, Material.SHULKER_SHELL, "Панцирь шалкера", 50.00, 2.50);
        reg(mobItems, Material.LEATHER, "Кожа", 5.00, 2.50);
        reg(mobItems, Material.FEATHER, "Перо", 5.00, 2.50);
        reg(mobItems, Material.HONEYCOMB, "Пчелиные соты", 50.00, 2.50);
        reg(mobItems, Material.COD, "Сырая треска", 10.00, 2.50);
        reg(mobItems, Material.SALMON, "Сырой лосось", 10.00, 2.50);
        reg(mobItems, Material.PUFFERFISH, "Иглобрюх", 150.00, 2.50);
        reg(mobItems, Material.TROPICAL_FISH, "Тропическая рыба", 150.00, 2.50);
        for (Material wool : List.of(
                Material.WHITE_WOOL, Material.ORANGE_WOOL, Material.MAGENTA_WOOL, Material.LIGHT_BLUE_WOOL,
                Material.YELLOW_WOOL, Material.LIME_WOOL, Material.PINK_WOOL, Material.GRAY_WOOL,
                Material.LIGHT_GRAY_WOOL, Material.CYAN_WOOL, Material.PURPLE_WOOL, Material.BLUE_WOOL,
                Material.BROWN_WOOL, Material.GREEN_WOOL, Material.RED_WOOL, Material.BLACK_WOOL
        )) {
            reg(mobItems, wool, "Шерсть", 3.00, 2.50);
        }
    }

    private int getUpgradeLevel(UUID uuid) { return playersConfig.getInt(uuid + ".level", 0); }

    private double getMultiplier(UUID uuid) {
        int lvl = Math.max(0, getUpgradeLevel(uuid));
        double bonusSum = 0.0;
        if ("quests".equals(upgradeMode) && !questsByLevel.isEmpty()) {
            for (int i = 1; i <= lvl; i++) {
                QuestSpec spec = questsByLevel.get(i);
                if (spec != null) bonusSum += Math.max(0.0, spec.bonusPercent());
            }
        } else {
            bonusSum = lvl * 10.0;
        }
        double mult = Math.min(MAX_PRICE_MULTIPLIER, 1.0 + (bonusSum / 100.0));
        return Math.round(mult * 100.0) / 100.0;
    }

    private double getPoints(UUID uuid) { return playersConfig.getDouble(uuid + ".points", 0.0); }
    private int getQuestProgress(UUID uuid) { return playersConfig.getInt(uuid + ".quest_progress", 0); }

    private void setPoints(UUID uuid, double amount) {
        playersConfig.set(uuid + ".points", Math.max(0.0, Math.round(amount * 100.0) / 100.0));
        savePlayers();
    }

    private void addPoints(UUID uuid, double amount) {
        setPoints(uuid, getPoints(uuid) + amount);
    }

    private void addQuestProgressAmount(UUID uuid, int delta) {
        if (delta <= 0) return;
        int nextLvl = getUpgradeLevel(uuid) + 1;
        QuestSpec spec = questsByLevel.get(nextLvl);
        if (spec == null) return;

        int prev = getQuestProgress(uuid);
        int updated = Math.min(spec.amount(), prev + delta);
        playersConfig.set(uuid + ".quest_progress", updated);
        savePlayers();

        if (prev < spec.amount() && updated >= spec.amount() && questNotifiedPlayers.add(uuid)) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null && p.isOnline()) {
                p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1.1f);
                p.sendMessage(PREFIX + color("&aПоздравляю! Ты выполнил квест и можешь двигаться дальше &6+"
                        + fmt.format(spec.bonusPercent()) + "% &aк твоему множителю!"));
            }
        }
    }

    private void addQuestProgress(UUID uuid, Map<Material, Integer> soldByMat) {
        int nextLvl = getUpgradeLevel(uuid) + 1;
        QuestSpec spec = questsByLevel.get(nextLvl);
        if (spec == null || !"sell".equals(spec.type()) || spec.material() == null) return;
        addQuestProgressAmount(uuid, soldByMat.getOrDefault(spec.material(), 0));
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent e) {
        syncStatBaselines(e.getPlayer());
    }

    private void syncStatBaselines(Player p) {
        UUID uuid = p.getUniqueId();
        long walkCm = getWalkCm(p);
        long flyCm = getFlyCm(p);
        if (!playersConfig.contains(uuid + ".stats.walk_cm")) {
            playersConfig.set(uuid + ".stats.walk_cm", walkCm);
        }
        if (!playersConfig.contains(uuid + ".stats.fly_cm")) {
            playersConfig.set(uuid + ".stats.fly_cm", flyCm);
        }
        savePlayers();
    }

    private long getWalkCm(Player p) {
        return (long) p.getStatistic(Statistic.WALK_ONE_CM) + (long) p.getStatistic(Statistic.SPRINT_ONE_CM);
    }

    private long getFlyCm(Player p) {
        return (long) p.getStatistic(Statistic.AVIATE_ONE_CM);
    }

    private void tickMovementQuests() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            UUID uuid = p.getUniqueId();
            long walkCm = getWalkCm(p);
            long flyCm = getFlyCm(p);

            long prevWalk = playersConfig.getLong(uuid + ".stats.walk_cm", walkCm);
            long prevFly = playersConfig.getLong(uuid + ".stats.fly_cm", flyCm);

            long deltaWalkCm = Math.max(0L, walkCm - prevWalk);
            long deltaFlyCm = Math.max(0L, flyCm - prevFly);

            playersConfig.set(uuid + ".stats.walk_cm", walkCm);
            playersConfig.set(uuid + ".stats.fly_cm", flyCm);

            int nextLvl = getUpgradeLevel(uuid) + 1;
            QuestSpec spec = questsByLevel.get(nextLvl);
            if (spec != null) {
                if ("walk".equals(spec.type()) && deltaWalkCm >= 100L) {
                    addQuestProgressAmount(uuid, (int) (deltaWalkCm / 100L));
                } else if ("fly".equals(spec.type()) && deltaFlyCm >= 100L) {
                    addQuestProgressAmount(uuid, (int) (deltaFlyCm / 100L));
                }
            }
        }
        savePlayers();
    }

    @EventHandler
    public void onEntityDeath(EntityDeathEvent e) {
        Player killer = e.getEntity().getKiller();
        if (killer == null) return;
        UUID uuid = killer.getUniqueId();
        int nextLvl = getUpgradeLevel(uuid) + 1;
        QuestSpec spec = questsByLevel.get(nextLvl);
        if (spec == null || !"kill".equals(spec.type()) || spec.entityType() == null) return;
        if (e.getEntityType() == spec.entityType()) {
            addQuestProgressAmount(uuid, 1);
        }
    }

    private boolean isAutoSellEnabled(UUID uuid) { return playersConfig.getBoolean(uuid + ".autosell.enabled", false); }
    private boolean isItemAutoSell(UUID uuid, Material mat) { return playersConfig.getBoolean(uuid + ".autosell.items." + mat.name(), false); }

    private void tickAutoSell() {
        if (econ == null) return;
        double evMoney = getActiveMoneyEventMult();
        double evPts = getActivePointsEventMult();

        for (Player p : Bukkit.getOnlinePlayers()) {
            UUID uuid = p.getUniqueId();
            if (!isAutoSellEnabled(uuid)) continue;
            if (sellingGuiPlayers.contains(uuid)) continue;
            if (!autoProcessingPlayers.add(uuid)) continue;

            try {
                Inventory inv = p.getInventory();
                double totalMoney = 0.0;
                double totalPoints = 0.0;
                int soldCount = 0;
                double mult = getMultiplier(uuid);
                Map<Material, Integer> soldByMat = new HashMap<>();

                for (int slot = 0; slot < inv.getSize(); slot++) {
                    ItemStack item = inv.getItem(slot);
                    if (item == null || item.getType() == Material.AIR) continue;
                    if (item.hasItemMeta() && item.getItemMeta().hasDisplayName()) continue;

                    Material mat = item.getType();
                    if (!isItemAutoSell(uuid, mat)) continue;

                    Double price = allPrices.get(mat);
                    if (price == null) continue;

                    int amt = item.getAmount();
                    double pts = allPoints.getOrDefault(mat, 0.0);

                    totalMoney += (price * amt) * mult * evMoney;
                    totalPoints += (pts * amt) * evPts;
                    soldCount += amt;
                    soldByMat.merge(mat, amt, Integer::sum);
                    inv.setItem(slot, null);
                }

                if (soldCount > 0) {
                    totalMoney = Math.round(totalMoney * 100.0) / 100.0;
                    totalPoints = Math.round(totalPoints * 100.0) / 100.0;
                    econ.depositPlayer(p, totalMoney);
                    addPoints(uuid, totalPoints);
                    addQuestProgress(uuid, soldByMat);
                    p.sendActionBar(color("&6&lMAGMA АВТО &8» &a+" + fmt.format(totalMoney)
                            + " монет &7(+" + fmt.format(totalPoints) + " ★)"));
                }
            } finally {
                autoProcessingPlayers.remove(uuid);
            }
        }
    }
        private void sendBuyerHints(Player p) {
        if (!p.isOp()) return;

        UUID uuid = p.getUniqueId();
        int lvl = getUpgradeLevel(uuid);
        int maxLvl = getMaxLevel();
        double mult = getMultiplier(uuid);
        double points = getPoints(uuid);
        QuestSpec spec = questsByLevel.get(lvl + 1);

        String statusBar = (lvl >= maxLvl || mult >= MAX_PRICE_MULTIPLIER)
                ? "&6Множитель макс. (" + fmt.format(mult) + "x) &8| &e" + fmt.format(points) + " ★"
                : (spec != null
                    ? "&eКвест " + (lvl + 1) + ": &f" + getQuestProgress(uuid) + "/" + spec.amount()
                        + " &8| &6" + fmt.format(mult) + "x &8| &e" + fmt.format(points) + " ★"
                    : "&6" + fmt.format(mult) + "x &8| &e" + fmt.format(points) + " ★");
        p.sendActionBar(color(statusBar));

        long now = System.currentTimeMillis();
        if (now < buyerHintCooldown.getOrDefault(uuid, 0L)) return;
        buyerHintCooldown.put(uuid, now + 45_000L);

        p.sendMessage(PREFIX + color("&7Положи предметы в верхние слоты и жми &aизумрудный блок &7для продажи."));
        if (lvl >= maxLvl || mult >= MAX_PRICE_MULTIPLIER) {
            p.sendMessage(PREFIX + color("&6У тебя максимальный множитель цены 5.0x &7(очки продолжают копиться)."));
        } else if (spec != null) {
            int progress = getQuestProgress(uuid);
            if (progress >= spec.amount()) {
                p.sendMessage(PREFIX + color("&aКвест готов! Нажми &6огненный порошок &7в меню, чтобы забрать &a+"
                        + fmt.format(spec.bonusPercent()) + "%&a."));
            } else {
                p.sendMessage(PREFIX + color("&7Текущий квест: &f" + spec.description()
                        + " &e(" + progress + "/" + spec.amount() + ") &8| &a+" + fmt.format(spec.bonusPercent()) + "%"));
            }
        }
    }

    public void openMainMenu(Player p) {
        Inventory inv = Bukkit.createInventory(null, 54, TITLE_MAIN);
        UUID uuid = p.getUniqueId();
        double mult = getMultiplier(uuid);
        int lvl = getUpgradeLevel(uuid);
        int maxLvl = getMaxLevel();
        double points = getPoints(uuid);
        boolean autoOn = isAutoSellEnabled(uuid);
        double evMoney = getActiveMoneyEventMult();
        double evPts = getActivePointsEventMult();

        ItemStack glass = createItem(Material.ORANGE_STAINED_GLASS_PANE, "&6&lMAGMA");
        for (int i = 45; i < 54; i++) inv.setItem(i, glass);

        inv.setItem(45, createItem(autoOn ? Material.LIME_DYE : Material.GRAY_DYE,
                "&6&lАвтопродажа Magma",
                "&7Статус: " + (autoOn ? "&aВКЛЮЧЕНА" : "&cВЫКЛЮЧЕНА"),
                "&7Продаёт выбранные ресурсы из инвентаря,",
                "&7включая предметы с магнита и чаров.",
                "",
                "&eНажмите, чтобы настроить"));

        inv.setItem(47, createItem(Material.MAGMA_CREAM,
                "&6&lMagma &c&lБаер-Шоп",
                "&7Обменивайте очки скупщика на редкие",
                "&7предметы сервера &6Magma&7!",
                "&fВаши очки: &e" + fmt.format(points) + " ★",
                "",
                "&aНажмите, чтобы открыть"));

        updateSellButton(p, inv);

        List<String> upgLore = new ArrayList<>();
        upgLore.add("&7Текущий уровень: &e" + lvl + " / " + maxLvl);
        upgLore.add("&7Текущий множитель: &6" + fmt.format(mult) + "x &8(макс. 5x)");
        if (evMoney > 1.0 || evPts > 1.0) {
            upgLore.add("&7Ивент: &dмонеты " + fmt.format(evMoney) + "x &8| &eочки " + fmt.format(evPts) + "x");
        }
        upgLore.add("");

        if (lvl >= maxLvl || mult >= MAX_PRICE_MULTIPLIER) {
            upgLore.add("&c&lМАКСИМАЛЬНЫЙ МНОЖИТЕЛЬ (5.0x)");
        } else if ("quests".equals(upgradeMode)) {
            QuestSpec spec = questsByLevel.get(lvl + 1);
            if (spec != null) {
                int progress = getQuestProgress(uuid);
                boolean ready = progress >= spec.amount();
                upgLore.add("&7Квест: &f" + spec.title());
                upgLore.add("&7Задача: &f" + spec.description());
                upgLore.add("&7Награда: &a+" + fmt.format(spec.bonusPercent()) + "% &7к цене");
                upgLore.add("&7Прогресс: &e" + progress + " / " + spec.amount());
                upgLore.add("");
                if (ready) {
                    upgLore.add("&aНажмите, чтобы забрать уровень!");
                } else {
                    upgLore.add(switch (spec.type()) {
                        case "kill" -> "&7Убивайте нужных мобов для прогресса.";
                        case "walk" -> "&7Двигайтесь пешком/бегом для прогресса.";
                        case "fly" -> "&7Летайте для прогресса.";
                        default -> "&7Сдавайте нужный ресурс для прогресса.";
                    });
                }
            } else {
                upgLore.add("&7Квест для уровня " + (lvl + 1) + " не задан в config.yml.");
            }
        } else {
            double nextMult = Math.min(MAX_PRICE_MULTIPLIER, Math.round((mult + 0.1) * 100.0) / 100.0);
            upgLore.add("&7Следующий уровень: &6" + fmt.format(nextMult) + "x");
            upgLore.add("&7Стоимость улучшения: &a" + fmt.format(moneyUpgradeCost) + " монет");
            upgLore.add("");
            upgLore.add("&eНажмите, чтобы прокачать!");
        }
        inv.setItem(51, createItem(Material.BLAZE_POWDER, "&6&lПрокачка множителя Magma", upgLore.toArray(new String[0])));

        inv.setItem(53, createItem(Material.BOOK,
                "&e&lАссортимент Magma",
                "&7Посмотреть все принимаемые ресурсы",
                "&7по категориям, цену и очки."));

        sellingGuiPlayers.add(uuid);
        sendBuyerHints(p);
        p.openInventory(inv);
    }

    private void updateSellButton(Player p, Inventory inv) {
        double mult = getMultiplier(p.getUniqueId());
        double evMoney = getActiveMoneyEventMult();
        double evPts = getActivePointsEventMult();
        double total = 0;
        double pointsSum = 0;
        int count = 0;

        for (int i = 0; i < 45; i++) {
            ItemStack item = inv.getItem(i);
            if (item == null || item.getType() == Material.AIR) continue;
            if (item.hasItemMeta() && item.getItemMeta().hasDisplayName()) continue;
            Double price = allPrices.get(item.getType());
            if (price != null) {
                int amt = item.getAmount();
                total += (price * amt) * mult * evMoney;
                pointsSum += (allPoints.getOrDefault(item.getType(), 0.0) * amt) * evPts;
                count += amt;
            }
        }
        total = Math.round(total * 100.0) / 100.0;
        pointsSum = Math.round(pointsSum * 100.0) / 100.0;

        inv.setItem(49, createItem(Material.EMERALD_BLOCK,
                "&a&lПРОДАТЬ ПРЕДМЕТЫ",
                "&7Положите ресурсы в свободные слоты выше",
                "&7и нажмите сюда для продажи.",
                "",
                "&fИтого выйдет: &6&l" + fmt.format(total) + " монет &7(" + count + " шт.)",
                "&fТекущий множитель: &6" + fmt.format(mult) + "x",
                "&fБонус: &e+" + fmt.format(pointsSum) + " очков Magma"));
    }

    public void openAutoSellMenu(Player p) {
        Inventory inv = Bukkit.createInventory(null, 27, TITLE_AUTO);
        boolean autoOn = isAutoSellEnabled(p.getUniqueId());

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
        Inventory inv = Bukkit.createInventory(null, 54, color("&4&lMagma Авто &8| &0" + catName));
        UUID uuid = p.getUniqueId();
        int slot = 0;
        for (Material mat : items.keySet()) {
            if (slot >= 45) break;
            boolean enabled = isItemAutoSell(uuid, mat);
            String displayName = ruNames.getOrDefault(mat, mat.name());
            double pts = allPoints.getOrDefault(mat, 0.0);
            inv.setItem(slot++, createItem(mat,
                    (enabled ? "&a✔ " : "&c✖ ") + "&6" + displayName,
                    "&7Автопродажа предмета: " + (enabled ? "&aВКЛЮЧЕНА" : "&cВЫКЛЮЧЕНА"),
                    "&7Очки за шт.: &e+" + fmt.format(pts) + " ★",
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
        Inventory inv = Bukkit.createInventory(null, 54, color("&4&lMagma &8| &0" + catName));
        double mult = getMultiplier(p.getUniqueId());
        int slot = 0;
        for (Map.Entry<Material, Double> entry : items.entrySet()) {
            if (slot >= 45) break;
            Material mat = entry.getKey();
            double base = entry.getValue();
            double withMult = Math.round((base * mult) * 100.0) / 100.0;
            double pts = allPoints.getOrDefault(mat, 0.0);
            String displayName = ruNames.getOrDefault(mat, mat.name());
            inv.setItem(slot++, createItem(mat,
                    "&6" + displayName,
                    "&7Базовая цена: &a" + fmt.format(base) + " монет",
                    "&7С вашим множителем (" + fmt.format(mult) + "x): &e" + fmt.format(withMult) + " монет",
                    "&7Очки за шт.: &e+" + fmt.format(pts) + " ★"));
        }
        inv.setItem(49, createItem(Material.ARROW, "&cНазад к категориям"));
        p.openInventory(inv);
    }

    public void openBuyerShop(Player p) {
        Inventory inv = Bukkit.createInventory(null, 54, TITLE_SHOP);
        double points = getPoints(p.getUniqueId());
        boolean isAdmin = p.isOp() || p.hasPermission("magmabuyer.admin");

        ConfigurationSection sec = getConfig().getConfigurationSection("shop");
        if (sec != null) {
            for (String key : sec.getKeys(false)) {
                int slot = Integer.parseInt(key);
                if (slot < 0 || slot >= 45) continue;
                ItemStack item = sec.getItemStack(key + ".item");
                double cost = sec.getDouble(key + ".cost");
                if (item != null) {
                    ItemStack display = item.clone();
                    ItemMeta meta = display.getItemMeta();
                    List<String> lore = meta != null && meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
                    lore.add("");
                    lore.add(color("&7Цена: &e" + fmt.format(cost) + " очков Magma"));
                    lore.add(color("&7Ваши очки: &f" + fmt.format(points)));
                    lore.add(color(points + 1e-9 >= cost ? "&aНажмите, чтобы купить!" : "&cНедостаточно очков!"));
                    if (isAdmin) lore.add(color("&8[Админ] Слот #" + slot + " (/buyershop remove " + slot + ")"));
                    if (meta != null) {
                        meta.setLore(lore);
                        display.setItemMeta(meta);
                    }
                    inv.setItem(slot, display);
                }
            }
        }
        inv.setItem(49, createItem(Material.ARROW, "&cНазад в скупщика Magma"));
        p.openInventory(inv);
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
                    sellingGuiPlayers.remove(uuid);
                    returnItemsToPlayer(p, e.getView().getTopInventory());
                    openAutoSellMenu(p);
                } else if (slot == 49) {
                    sellItemsInMenu(p, e.getView().getTopInventory());
                } else if (slot == 47) {
                    sellingGuiPlayers.remove(uuid);
                    returnItemsToPlayer(p, e.getView().getTopInventory());
                    openBuyerShop(p);
                } else if (slot == 51) {
                    handleUpgradeClick(p, e.getView().getTopInventory());
                } else if (slot == 53) {
                    sellingGuiPlayers.remove(uuid);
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
        } else if (title.startsWith(color("&4&lMagma Авто &8| &0"))) {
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
        } else if (title.startsWith(color("&4&lMagma &8| &0")) && !title.equals(TITLE_SHOP)) {
            e.setCancelled(true);
            if (slot == 49) openCategoriesMenu(p);
        } else if (title.equals(TITLE_SHOP)) {
            e.setCancelled(true);
            if (slot == 49) { openMainMenu(p); return; }
            if (slot >= 0 && slot < 45 && e.getCurrentItem() != null) {
                ConfigurationSection sec = getConfig().getConfigurationSection("shop." + slot);
                if (sec == null) return;
                double cost = sec.getDouble("cost");
                ItemStack reward = sec.getItemStack("item");
                double points = getPoints(uuid);
                if (points + 1e-9 < cost) {
                    p.sendMessage(PREFIX + color("&cНедостаточно очков Magma!"));
                    return;
                }
                setPoints(uuid, points - cost);
                if (reward != null) p.getInventory().addItem(reward.clone());
                p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1f);
                p.sendMessage(PREFIX + color("&aВы успешно купили предмет за &e" + fmt.format(cost) + " очков Magma&a!"));
                openBuyerShop(p);
            }
        }
    }

    private void handleUpgradeClick(Player p, Inventory topInv) {
        UUID uuid = p.getUniqueId();
        int lvl = getUpgradeLevel(uuid);
        int maxLvl = getMaxLevel();
        if (lvl >= maxLvl || getMultiplier(uuid) >= MAX_PRICE_MULTIPLIER) {
            p.sendMessage(PREFIX + color("&cУ вас уже максимальный множитель 5.0x!"));
            return;
        }

        if ("quests".equals(upgradeMode)) {
            QuestSpec spec = questsByLevel.get(lvl + 1);
            if (spec == null) {
                p.sendMessage(PREFIX + color("&cКвест для уровня " + (lvl + 1) + " не настроен в config.yml."));
                return;
            }
            int progress = getQuestProgress(uuid);
            if (progress < spec.amount()) {
                p.sendMessage(PREFIX + color("&cКвест не выполнен: " + spec.description() + " (" + progress + "/" + spec.amount() + ")"));
                return;
            }
            playersConfig.set(uuid + ".level", lvl + 1);
            playersConfig.set(uuid + ".quest_progress", 0);
            questNotifiedPlayers.remove(uuid);
            syncStatBaselines(p);
            savePlayers();
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
            p.sendMessage(PREFIX + color("&aКвест выполнен! Множитель скупщика Magma повышен до &6" + fmt.format(getMultiplier(uuid)) + "x&a!"));
            sellingGuiPlayers.remove(uuid);
            returnItemsToPlayer(p, topInv);
            openMainMenu(p);
            return;
        }

        if (econ == null || econ.getBalance(p) < moneyUpgradeCost) {
            p.sendMessage(PREFIX + color("&cНедостаточно монет! Нужно " + fmt.format(moneyUpgradeCost) + " монет."));
            return;
        }
        econ.withdrawPlayer(p, moneyUpgradeCost);
        playersConfig.set(uuid + ".level", lvl + 1);
        savePlayers();
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
        p.sendMessage(PREFIX + color("&aМножитель скупщика Magma прокачан до &6" + fmt.format(getMultiplier(uuid)) + "x&a!"));
        sellingGuiPlayers.remove(uuid);
        returnItemsToPlayer(p, topInv);
        openMainMenu(p);
    }

    private void sellItemsInMenu(Player p, Inventory inv) {
        double totalMoney = 0;
        double totalPoints = 0;
        int totalItemsSold = 0;
        double mult = getMultiplier(p.getUniqueId());
        double evMoney = getActiveMoneyEventMult();
        double evPts = getActivePointsEventMult();
        Map<Material, Integer> soldByMat = new HashMap<>();

        for (int i = 0; i < 45; i++) {
            ItemStack item = inv.getItem(i);
            if (item == null || item.getType() == Material.AIR) continue;
            if (item.hasItemMeta() && item.getItemMeta().hasDisplayName()) continue;

            Material mat = item.getType();
            Double price = allPrices.get(mat);
            if (price != null) {
                int amount = item.getAmount();
                totalMoney += (price * amount) * mult * evMoney;
                totalPoints += (allPoints.getOrDefault(mat, 0.0) * amount) * evPts;
                totalItemsSold += amount;
                soldByMat.merge(mat, amount, Integer::sum);
                inv.setItem(i, null);
            }
        }

        if (totalItemsSold == 0) {
            p.sendMessage(PREFIX + color("&cВ меню нет предметов, которые покупает скупщик!"));
            return;
        }

        totalMoney = Math.round(totalMoney * 100.0) / 100.0;
        totalPoints = Math.round(totalPoints * 100.0) / 100.0;
        if (econ != null) econ.depositPlayer(p, totalMoney);
        addPoints(p.getUniqueId(), totalPoints);
        addQuestProgress(p.getUniqueId(), soldByMat);

        p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_YES, 1f, 1f);
        p.sendMessage(PREFIX + color("&aВы продали &f" + totalItemsSold + " шт. &aна сумму &6" + fmt.format(totalMoney)
                + " монет &7(множитель " + fmt.format(mult) + "x)&a!"));
        p.sendMessage(PREFIX + color("&e+" + fmt.format(totalPoints) + " очков скупщика Magma!"));
        sellingGuiPlayers.remove(p.getUniqueId());
        openMainMenu(p);
    }

    private void resetPlayerBuyerData(UUID uuid) {
        playersConfig.set(uuid + ".level", 0);
        playersConfig.set(uuid + ".quest_progress", 0);
        playersConfig.set(uuid + ".points", 0.0);
        playersConfig.set(uuid + ".stats.walk_cm", 0L);
        playersConfig.set(uuid + ".stats.fly_cm", 0L);
        questNotifiedPlayers.remove(uuid);

        Player online = Bukkit.getPlayer(uuid);
        if (online != null && online.isOnline()) {
            playersConfig.set(uuid + ".stats.walk_cm", getWalkCm(online));
            playersConfig.set(uuid + ".stats.fly_cm", getFlyCm(online));
        }
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent e) {
        if (e.getView().getTitle().equals(TITLE_MAIN) && e.getPlayer() instanceof Player p) {
            sellingGuiPlayers.remove(p.getUniqueId());
            returnItemsToPlayer(p, e.getInventory());
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent e) {
        UUID uuid = e.getPlayer().getUniqueId();
        sellingGuiPlayers.remove(uuid);
        autoProcessingPlayers.remove(uuid);
        questNotifiedPlayers.remove(uuid);
        buyerHintCooldown.remove(uuid);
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
        String cmd = args[0].toLowerCase(Locale.ROOT);
        Player p = e.getPlayer();

        if (cmd.equals("/buyer") || cmd.equals("/b") || cmd.equals("/skup") || cmd.equals("/magmabuyer")) {
            e.setCancelled(true);
            openMainMenu(p);
            return;
        }

        if (cmd.equals("/buyerreload")) {
            e.setCancelled(true);
            if (!p.isOp() && !p.hasPermission("magmabuyer.admin")) { p.sendMessage(PREFIX + color("&cНужны права OP!")); return; }
            reloadBuyerData();
            p.sendMessage(PREFIX + color("&aКонфиг и квесты MagmaBuyer перезагружены!"));
            return;
        }

        if (cmd.equals("/buyerreset")) {
            e.setCancelled(true);
            if (!p.isOp() && !p.hasPermission("magmabuyer.admin")) { p.sendMessage(PREFIX + color("&cНужны права OP!")); return; }
            if (args.length < 2) {
                p.sendMessage(PREFIX + color("&cИспользование: /buyerreset <игрок> или /buyerreset all confirm"));
                return;
            }
            if (args[1].equalsIgnoreCase("all")) {
                if (args.length < 3 || !args[2].equalsIgnoreCase("confirm")) {
                    p.sendMessage(PREFIX + color("&cПодтвердите сброс всем: &e/buyerreset all confirm"));
                    return;
                }
                for (String key : new HashSet<>(playersConfig.getKeys(false))) {
                    try { resetPlayerBuyerData(UUID.fromString(key)); } catch (IllegalArgumentException ignored) {}
                }
                for (Player online : Bukkit.getOnlinePlayers()) resetPlayerBuyerData(online.getUniqueId());
                savePlayers();
                Bukkit.broadcastMessage(PREFIX + color("&eПрогресс квестов и очки скупщика Magma сброшены всем игрокам!"));
                return;
            }
            Player target = Bukkit.getPlayerExact(args[1]);
            UUID targetUuid = target != null ? target.getUniqueId() : null;
            if (targetUuid == null) {
                try { targetUuid = UUID.fromString(args[1]); } catch (IllegalArgumentException ex) {
                    p.sendMessage(PREFIX + color("&cИгрок не в сети (или укажите UUID)."));
                    return;
                }
            }
            resetPlayerBuyerData(targetUuid);
            savePlayers();
            p.sendMessage(PREFIX + color("&aКвесты и очки скупщика сброшены для &f" + args[1] + "&a!"));
            return;
        }

        if (cmd.equals("/buyerevent")) {
            e.setCancelled(true);
            if (!p.isOp() && !p.hasPermission("magmabuyer.admin")) { p.sendMessage(PREFIX + color("&cНужны права OP!")); return; }
            if (args.length >= 2 && args[1].equalsIgnoreCase("stop")) {
                eventMoneyMult = 1.0; eventPointsMult = 1.0; eventEndsAt = 0L;
                saveEventSettings();
                Bukkit.broadcastMessage(PREFIX + color("&eИвент скупщика Magma завершён."));
                return;
            }
            if (args.length < 4) {
                p.sendMessage(PREFIX + color("&cИспользование: /buyerevent <money|points> <множитель> <минуты> или /buyerevent stop"));
                return;
            }
            double mult; int minutes;
            try { mult = Double.parseDouble(args[2]); minutes = Integer.parseInt(args[3]); }
            catch (NumberFormatException ex) { p.sendMessage(PREFIX + color("&cНеверные числа!")); return; }
            eventEndsAt = System.currentTimeMillis() + minutes * 60_000L;
            if (args[1].equalsIgnoreCase("money")) {
                eventMoneyMult = Math.max(0.1, mult); saveEventSettings();
                Bukkit.broadcastMessage(PREFIX + color("&6Ивент скупщика: &aмонеты " + fmt.format(eventMoneyMult) + "x &7на " + minutes + " мин."));
            } else if (args[1].equalsIgnoreCase("points")) {
                eventPointsMult = Math.max(0.0, mult); saveEventSettings();
                Bukkit.broadcastMessage(PREFIX + color("&6Ивент скупщика: &eочки " + fmt.format(eventPointsMult) + "x &7на " + minutes + " мин."));
            } else {
                p.sendMessage(PREFIX + color("&cТип ивента: money или points"));
            }
            return;
        }

        if (cmd.equals("/buyerpoints")) {
            e.setCancelled(true);
            if (!p.isOp() && !p.hasPermission("magmabuyer.admin")) { p.sendMessage(PREFIX + color("&cНужны права OP!")); return; }
            if (args.length < 4) { p.sendMessage(PREFIX + color("&cИспользование: /buyerpoints <give|take|set> <игрок> <число>")); return; }
            Player target = Bukkit.getPlayerExact(args[2]);
            if (target == null) { p.sendMessage(PREFIX + color("&cИгрок не в сети!")); return; }
            double val;
            try { val = Double.parseDouble(args[3]); } catch (NumberFormatException ex) { p.sendMessage(PREFIX + color("&cНеверное число!")); return; }
            UUID tUuid = target.getUniqueId();
            switch (args[1].toLowerCase(Locale.ROOT)) {
                case "give" -> addPoints(tUuid, val);
                case "take" -> setPoints(tUuid, getPoints(tUuid) - val);
                case "set" -> setPoints(tUuid, val);
                default -> { p.sendMessage(PREFIX + color("&cДействия: give, take, set")); return; }
            }
            p.sendMessage(PREFIX + color("&aОчки &f" + target.getName() + "&a: &e" + fmt.format(getPoints(tUuid))));
            return;
        }

        if (cmd.equals("/buyeradd")) {
            e.setCancelled(true);
            if (!p.isOp() && !p.hasPermission("magmabuyer.admin")) { p.sendMessage(PREFIX + color("&cНужны права OP!")); return; }
            if (args.length < 3) { p.sendMessage(PREFIX + color("&cИспользование: /buyeradd <mine|blocks|farm|mobs> <цена> [название]")); return; }
            Map<Material, Double> target = getCategoryMap(args[1]);
            if (target == null) { p.sendMessage(PREFIX + color("&cКатегории: mine, blocks, farm, mobs")); return; }
            ItemStack hand = p.getInventory().getItemInMainHand();
            if (hand.getType() == Material.AIR) { p.sendMessage(PREFIX + color("&cВозьмите предмет в руку!")); return; }
            double price;
            try { price = Double.parseDouble(args[2]); } catch (NumberFormatException ex) { p.sendMessage(PREFIX + color("&cНеверная цена!")); return; }
            String customName = args.length >= 4 ? String.join(" ", Arrays.copyOfRange(args, 3, args.length)) : hand.getType().name();
            String catKey = args[1].toLowerCase(Locale.ROOT);
            double pts = getDefaultPointsForCategory(catKey, hand.getType());
            reg(target, hand.getType(), customName, price, pts);
            getConfig().set("assortment." + catKey + "." + hand.getType().name() + ".price", price);
            getConfig().set("assortment." + catKey + "." + hand.getType().name() + ".points", pts);
            getConfig().set("assortment." + catKey + "." + hand.getType().name() + ".name", customName);
            saveConfig();
            p.sendMessage(PREFIX + color("&aПредмет &6" + customName + " &aдобавлен в &e" + catKey + " &aза &6" + fmt.format(price) + " монет&a!"));
            return;
        }

        if (cmd.equals("/buyerremove")) {
            e.setCancelled(true);
            if (!p.isOp() && !p.hasPermission("magmabuyer.admin")) { p.sendMessage(PREFIX + color("&cНужны права OP!")); return; }
            ItemStack hand = p.getInventory().getItemInMainHand();
            if (hand.getType() == Material.AIR) { p.sendMessage(PREFIX + color("&cВозьмите предмет в руку!")); return; }
            Material mat = hand.getType();
            mineItems.remove(mat); blockItems.remove(mat); farmItems.remove(mat); mobItems.remove(mat);
            allPrices.remove(mat); allPoints.remove(mat); ruNames.remove(mat);
            for (String c : List.of("mine", "blocks", "farm", "mobs", "шахта", "блоки", "растительность", "мобы")) {
                getConfig().set("assortment." + c + "." + mat.name(), null);
            }
            saveConfig();
            p.sendMessage(PREFIX + color("&aПредмет &6" + mat.name() + " &aудалён из скупщика!"));
            return;
        }

        if (cmd.equals("/buyershop")) {
            e.setCancelled(true);
            if (!p.isOp() && !p.hasPermission("magmabuyer.admin")) { p.sendMessage(PREFIX + color("&cНужны права OP!")); return; }
                       if (!p.isOp() && !p.hasPermission("magmabuyer.admin")) { p.sendMessage(PREFIX + color("&cНужны права OP!")); return; }
            if (args.length >= 3 && args[1].equalsIgnoreCase("add")) {
                ItemStack hand = p.getInventory().getItemInMainHand();
                if (hand.getType() == Material.AIR) { p.sendMessage(PREFIX + color("&cВозьмите предмет в руку!")); return; }
                double cost;
                try { cost = Double.parseDouble(args[2]); } catch (NumberFormatException ex) { p.sendMessage(PREFIX + color("&cУкажите число!")); return; }
                int freeSlot = -1;
                for (int i = 0; i < 45; i++) { if (!getConfig().contains("shop." + i)) { freeSlot = i; break; } }
                if (freeSlot == -1) { p.sendMessage(PREFIX + color("&cМагазин переполнен!")); return; }
                getConfig().set("shop." + freeSlot + ".item", hand.clone());
                getConfig().set("shop." + freeSlot + ".cost", cost);
                saveConfig();
                p.sendMessage(PREFIX + color("&aТовар добавлен в Баер-Шоп (слот #" + freeSlot + ") за " + fmt.format(cost) + " очков!"));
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
        if (meta != null) {
            meta.setDisplayName(color(name));
            if (loreLines.length > 0) {
                List<String> lore = new ArrayList<>();
                for (String line : loreLines) lore.add(color(line));
                meta.setLore(lore);
            }
            item.setItemMeta(meta);
        }
        return item;
    }

    private String color(String s) {
        return ChatColor.translateAlternateColorCodes('&', s);
    }
}
