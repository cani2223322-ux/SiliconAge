package com.sc.util;

import java.io.File;
import java.util.EnumMap;
import java.util.Map;

import net.minecraftforge.common.config.Configuration;

/**
 * Forge Configuration wrapper. Step 2 requirement: "Вынеси диапазоны в Configuration (.cfg),
 * чтобы их можно было тюнить без пересборки" - every ore's Y-range and vein size from
 * OreEntry's built-in defaults is re-read from the .cfg here, so a server owner can retune
 * generation without touching code.
 */
public final class ConfigSC {

    /** Veins a chunk for every ore by default (2026-12-02: 6, was 4). */
    public static final int DEFAULT_VEINS_PER_CHUNK = 6;
    private static final Map<OreEntry, OreGenSettings> ORE_SETTINGS = new EnumMap<OreEntry, OreGenSettings>(OreEntry.class);

    /**
     * Sounds: working machines / generators / quarries play their loops; the volume of every mod sound (0..1).
     * A client's own preference gets @ConfigSyncSC.ClientOnly - else a server overwrites it on joining.
     */
    @com.sc.handler.ConfigSyncSC.ClientOnly
    public static boolean machineSounds = true;
    @com.sc.handler.ConfigSyncSC.ClientOnly
    public static float soundVolume = 1F;
    /** Radiation: reactors and RTGs irradiate players nearby (off: no dose, no effects); every level multiplied by this. */
    public static boolean radiation = true;
    public static float radiationMultiplier = 1F;
    /** Energy: machines explode on overvoltage / overheat (off: the block stays, smokes and refuses the energy); blast power x this; an overheat blast breaks the blocks around. */
    public static boolean explosions = true;
    public static float explosionPower = 1F;
    public static boolean overheatBreaksBlocks = true;

    /** Balance (section "balance"), all 1 = as designed. Machines: work speed, EU a tick. */
    public static float machineSpeed = 1F, machineEnergy = 1F;
    /** Buffers: energy storages, portable batteries, suit pieces. */
    public static float storageCapacity = 1F, batteryCapacity = 1F, armorCapacity = 1F;
    /** EU a suit spends on each point of damage it absorbs. */
    public static float armorDamageCost = 1F;
    /** The lead suit: % of the radiation each piece stops (Защита свинцового костюма за одну часть, %). */
    public static int leadSuitPartProtection = 22;
    /** The field generator's upkeep; quarries' and the Exo rig's speed. */
    public static float fieldUpkeep = 1F, quarrySpeed = 1F;
    /** КР-8 (audit 2026-10-20): the quarries' and the Exo rig's EU a block, times this; their Chunk Loader module works at all. */
    public static float quarryEnergy = 1F;
    public static boolean quarryChunkLoading = true;
    /** 2026-12-02: chunks a quarry's Chunk Loader holds of its digging - the one it digs in and the next ones on its way. */
    public static int quarryChunkWindow = 2;
    /**
     * ГН-6 (audit 2026-10-20, section "generators"): every generator's EU/t and every fuel generator's fuel a tick, times these;
     * the Combustion Generator's fuels "fluid=EU/mB" (a String[] - ConfigSyncSC sends it after the numbers; read it through
     * combustionEuPerMb / combustionFuelNames, never by hand).
     */
    public static float generatorOutput = 1F, generatorFuel = 1F;
    public static String[] combustionFuels = defaultCombustionFuels();
    /** Wireless: transmitter range (XV stays unlimited), the loss over distance, the quantum pair's upkeep; translators load chunks. */
    public static float wirelessRange = 1F, wirelessLoss = 1F, quantumUpkeep = 1F;
    public static boolean quantumChunkLoading = true;
    /** With IC2: a cable also burns out when the current through it stays above its rating for a few ticks. */
    public static boolean ic2CableCurrentLimit = false;
    /** The Exo blade's execute finishes off players too (off: a player takes the plain blow). */
    public static boolean bladeExecutePlayers = false;
    /** A private field zone is refused over other mods' claims (BreakEvent probes as the owner). */
    public static boolean fieldClaimCheck = true;
    /** A drill stops drawing on the chestplate once its charge is below this %; an overheated chestplate never feeds it. */
    public static int drillArmorReserve = 15;
    /**
     * The Energy Converter: units of the other energies one EU is worth (RF, Mekanism J, Galacticraft gJ;
     * gJ 0 = Galacticraft's own rate when it is installed, else 16 / 2.44) and the conversion loss, %.
     */
    public static float converterRfPerEu = 4F, converterJPerEu = 10F, converterGjPerEu = 0F;
    public static int converterLoss = 5;
    /** Dimensions the mod's ores and limestone generate in (worldgen is server-side; sent to clients (ConfigSyncSC) for tooltips and NEI). */
    public static int[] oreDimensions = {0};
    /** 2026-12-02: wild heveas (HeveaGenSC) - on at all, how often (x the biome's chance), the dimensions. */
    public static boolean heveaTrees = true;
    public static float heveaFrequency = 1F;
    public static int[] heveaDimensions = {0};
    /** «Есть обновление»: ask the site for the latest version (UpdateCheckSC); which releases to tell about; where. */
    @com.sc.handler.ConfigSyncSC.ClientOnly
    public static boolean updateCheck = true;
    public static String updateChannel = "beta", updateUrl = UpdateCheckSC.DEFAULT_URL;
    /** «У мода есть свой сайт»: a chat line with links on every world / server join (SiteMessageSC). */
    @com.sc.handler.ConfigSyncSC.ClientOnly
    public static boolean siteMessage = true;
    /** 2026-12-02: the mod's ores' crystals glow in the dark (OreGlowRendererSC); the client's own taste. */
    @com.sc.handler.ConfigSyncSC.ClientOnly
    public static boolean oreGlow = true;
    /** Bridges (section "bridge", docs/plan-ground-bridge.md §10): on at all; Space Bridge trips to other dimensions; EU and gases x this. */
    public static boolean bridgeEnabled = true, bridgeCrossDimension = true;
    public static float bridgeCostMultiplier = 1F;
    /**
     * The Singular armour and its station (section "singular", SingularStationMath / SingularLevel): modernisation, Б-1
     * and branch costs - EU and gases apart; process time; level score thresholds. The tables stay in code, scaled.
     */
    public static float singularEnergy = 1F, singularGas = 1F, singularTime = 1F, singularScore = 1F;
    /**
     * ПЭ-1 «Подавитель электроники» (section "weapons.pe1", docs/plan-pe1.md §9; server-side, synced to clients): the gun works
     * at all; it affects players; suppression time, siphon speed, ПЭ-1 heat and helium boil-off x these; the siphon's base loss, %;
     * the immunity after a suppression, seconds.
     */
    public static boolean empEnabled = true, empAffectsPlayers = true;
    /** ПЭ-1 respects private fields and other mods' claims (off by default: the gun works in someone else's claim too). */
    public static boolean empRespectClaims = false;
    public static float empDurationMultiplier = 1F, empSiphonRateMultiplier = 1F, empHeatMultiplier = 1F, empHeliumBoilMultiplier = 1F;
    public static int empSiphonLoss = 25, empImmunitySeconds = 20;

    /** A whole number scaled by a multiplier, at least `min`, capped to an int. */
    public static int scale(int base, float mul, int min) {
        return (int) Math.max(min, Math.min(Integer.MAX_VALUE, Math.round((double) base * mul)));
    }

    public static long scale(long base, float mul) {
        return Math.max(1L, Math.round(base * (double) mul));
    }

    // ------------------------------------------------------------------ ГН-6: the Combustion Generator's fuels

    /**
     * The Combustion Generator's fuels by default: the ones it always took (GeneratorType.euPerMb before ГН-6) and, at moderate
     * values, EnderIO's (hootch, rocket_fuel, fire_water), Thermal Foundation's (coal) and Forestry's (biomass). TODO(pack): the
     * exact fluid names of the user's pack are not checked (its folder is not to be opened) - a wrong name just never matches.
     */
    public static String[] defaultCombustionFuels() {
        return new String[]{"diesel=16", "fuel=24", "biodiesel=20", "ethanol=12", "bioethanol=12", "biofuel=10", "crudeoil=5", "oil=5",
                "ic2biogas=4", "hootch=10", "rocket_fuel=24", "fire_water=20", "coal=12", "biomass=5"};
    }

    /** The parsed combustionFuels (name -> EU/mB, in the list's order) and the array it was parsed from (swapped whole by the sync). */
    private static volatile Map<String, Double> fuelTable;
    private static volatile String[] fuelTableOf;

    /** EU one mB of `fluid` gives in the Combustion Generator (combustionFuels), 0 when it isn't one of them. */
    public static double combustionEuPerMb(String fluid) {
        if (fluid == null) {
            return 0;
        }
        Double v = fuels().get(fluid);
        return v == null ? 0 : v.doubleValue();
    }

    /** The Combustion Generator's fuel names in the list's order (the handbook, NEI, the screen, the fluid drops). */
    public static String[] combustionFuelNames() {
        return fuels().keySet().toArray(new String[0]);
    }

    private static Map<String, Double> fuels() {
        String[] src = combustionFuels;
        Map<String, Double> t = fuelTable;
        if (t == null || fuelTableOf != src) {
            t = parseFuels(src);
            fuelTable = t;
            fuelTableOf = src;
        }
        return t;
    }

    /**
     * Pure: "fluid=EU/mB" entries (spaces round either side ignored); a line without "=", an empty name, a number that isn't one or
     * isn't in (0, 1000] is skipped; a name given twice - the first counts.
     */
    public static Map<String, Double> parseFuels(String[] lines) {
        Map<String, Double> out = new java.util.LinkedHashMap<String, Double>();
        if (lines == null) {
            return out;
        }
        for (String line : lines) {
            int eq = line == null ? -1 : line.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            String name = line.substring(0, eq).trim();
            double v;
            try {
                v = Double.parseDouble(line.substring(eq + 1).trim());
            } catch (NumberFormatException e) {
                continue;
            }
            if (name.length() > 0 && v > 0 && v <= 1000 && !Double.isNaN(v) && !out.containsKey(name)) {
                out.put(name, Double.valueOf(v));
            }
        }
        return out;
    }

    private ConfigSC() {
    }

    public static void load(File configFile) {
        Configuration config = new Configuration(configFile);
        try {
            config.load();
            for (OreEntry ore : OreEntry.values()) {
                String category = "worldgen.ore." + ore.oreName;
                int minY = config.getInt("minY", category, ore.defaultMinY, 0, 255,
                        "Minimum generation height for " + ore.oreName + " / Наименьшая высота генерации " + ore.oreName);
                int maxY = config.getInt("maxY", category, ore.defaultMaxY, 0, 255,
                        "Maximum generation height for " + ore.oreName + " / Наибольшая высота генерации " + ore.oreName);
                // Capped at 32: WorldGenMinable's reach grows with vein size, and past ~40 it
                // writes into not-yet-generated neighbour chunks (cascading worldgen).
                int veinSize = config.getInt("veinSize", category, ore.defaultVeinSize, 1, 32,
                        "Blocks per vein for " + ore.oreName + " / Блоков в жиле " + ore.oreName);
                int veinsPerChunk = config.getInt("veinsPerChunk", category, DEFAULT_VEINS_PER_CHUNK, 0, 64,
                        "Attempted veins per chunk / Попыток жил на чанк");
                ORE_SETTINGS.put(ore, new OreGenSettings(minY, maxY, veinSize, veinsPerChunk));
            }
            oreDimensions = config.get("worldgen", "oreDimensions", new int[] {0},
                    "Dimension ids the mod's ores and limestone generate in (0 = Overworld) / Id измерений, где генерируются руды и известняк мода (0 - Верхний мир)")
                    .getIntList();
            String hv = "worldgen.hevea";
            config.setCategoryComment(hv, "Wild heveas (rubber trees): everywhere trees grow but deserts, savannas and mountains"
                    + " / Дикие гевеи (каучуковые деревья): везде, где растут деревья, кроме пустынь, саванн и гор");
            heveaTrees = config.getBoolean("enabled", hv, true, "Heveas grow in new chunks / Гевеи растут в новых чанках");
            heveaFrequency = num(config, "frequency", hv, 1F, 0F, 10F,
                    "How often: x the biome's own chance (jungle and swamp 1 chunk in 3, forest 1 in 6, others 1 in 14)"
                    + " / Как часто: множитель шанса биома (джунгли и болото - 1 чанк из 3, лес - 1 из 6, остальные - 1 из 14)");
            heveaDimensions = config.get(hv, "dimensions", new int[] {0},
                    "Dimension ids heveas grow in (0 = Overworld) / Id измерений, где растут гевеи (0 - Верхний мир)").getIntList();
            String up = "updates";
            config.setCategoryComment(up, "Update check: one request for the latest version number to the mod's site, nothing about the player is sent"
                    + " / Проверка обновлений: один запрос номера последней версии на сайт мода, о игроке ничего не отправляется");
            updateCheck = config.getBoolean("check", up, true,
                    "Tell in the chat when a newer version is out (clients: once a session; servers: to operators and in the log)"
                    + " / Сообщать в чате о новой версии (клиент - раз за запуск; сервер - операторам и в лог)");
            updateChannel = config.getString("channel", up, "beta",
                    "beta = every release, stable = only stable ones / beta - обо всех версиях, stable - только о стабильных",
                    new String[]{"beta", "stable"});
            updateUrl = config.getString("url", up, UpdateCheckSC.DEFAULT_URL, "Where the version file is / Адрес файла версии");
            siteMessage = config.getBoolean("message", "site", true,
                    "On joining a world or server, tell in the chat about the mod's site (guides, handbook, calculator) with links"
                    + " / При входе в мир или на сервер писать в чате о сайте мода (гайды, справочник, калькулятор) со ссылками");
            oreGlow = config.getBoolean("oreGlow", "client", true,
                    "The crystals of the mod's ores glow in the dark: seen from afar in a cave, yet they light nothing up (off: plain"
                    + " blocks; needs a restart) / Кристаллы руд мода светятся в темноте: видны издалека в пещере, но ничего вокруг не"
                    + " освещают (выкл. - обычные блоки; нужен перезапуск)");
            machineSounds = config.getBoolean("machines", "sounds", true,
                    "Working machines, generators and quarries make their sound / Работающие машины, генераторы и карьеры звучат");
            soundVolume = num(config, "volume", "sounds", 1F, 0F, 1F,
                    "Volume of every Silicon Age sound (0 = silent) / Громкость всех звуков Silicon Age (0 - тишина)");
            radiation = config.getBoolean("enabled", "radiation", true,
                    "RTGs and reactors irradiate players nearby: a dose builds up and makes them ill (lead, suits and fields protect)"
                    + " / РИТЭГи и реакторы облучают игроков рядом: копится доза, от неё болеют (защищают свинец, костюмы и поля)");
            radiationMultiplier = num(config, "multiplier", "radiation", 1F, 0F, 10F,
                    "Every radiation level is multiplied by this (0.5 = half as strong) / Каждый уровень радиации умножается на это (0.5 - вдвое слабее)");
            String en = "energy";
            config.setCategoryComment(en, "Overvoltage and overheat explosions / Взрывы от перенапряжения и перегрева");
            explosions = config.getBoolean("explosions", en, true,
                    "Overloaded machines explode (off: the block stays, smokes and refuses the energy; cables still burn out)"
                    + " / Перегруженные машины взрываются (выкл.: блок остаётся, дымит и не принимает энергию; кабели сгорают как раньше)");
            explosionPower = num(config, "explosionPower", en, 1F, 0.1F, 10F,
                    "Explosion power, times this / Сила взрыва, множитель");
            overheatBreaksBlocks = config.getBoolean("overheatBreaksBlocks", en, true,
                    "An overheat explosion breaks the blocks around (off: it only hurts and knocks back, like overvoltage)"
                    + " / Взрыв от перегрева ломает блоки вокруг (выкл.: только ранит и отбрасывает, как при перенапряжении)");
            String b = "balance";
            config.setCategoryComment(b, "Multipliers on the mod's balance (1 = as designed); on a server players get these values on joining"
                    + " / Множители баланса мода (1 - как задумано); на сервере игроки получают эти значения при входе");
            machineSpeed = num(config, "machineSpeed", b, 1F, 0.1F, 10F,
                    "Machines work this many times faster (2 = recipes take half the time, at twice the EU a tick - the same EU an operation)"
                    + " / Машины работают во столько раз быстрее (2 - рецепт вдвое короче при вдвое большем EU/t - тот же EU на операцию)");
            machineEnergy = num(config, "machineEnergy", b, 1F, 0.1F, 10F,
                    "Machines use this many times the EU (below ~0.7 - ~0.87 with 4 Economizers - water electrolysis + a fuel cell starts to give free energy)"
                    + " / Машины тратят во столько раз больше EU (ниже ~0.7 - с 4 экономайзерами ниже ~0.87 - электролиз воды и топливный элемент начинают давать бесплатную энергию)");
            storageCapacity = num(config, "storageCapacity", b, 1F, 0.1F, 10F, "Energy storages hold this many times the EU / Энергонакопители вмещают во столько раз больше EU");
            batteryCapacity = num(config, "batteryCapacity", b, 1F, 0.1F, 10F, "Portable batteries hold this many times the EU / Переносные аккумуляторы вмещают во столько раз больше EU");
            armorCapacity = num(config, "armorCapacity", b, 1F, 0.1F, 10F, "Suit pieces (Nano, Quantum, Exo) hold this many times the EU / Части брони (Нано, Квант, Экзо) вмещают во столько раз больше EU");
            armorDamageCost = num(config, "armorDamageCost", b, 1F, 0.1F, 10F,
                    "EU a suit spends on each point of damage it stops, times this (lower = stronger armour)"
                    + " / Множитель EU, которые броня тратит на каждую единицу поглощённого урона (меньше - броня сильнее)");
            leadSuitPartProtection = config.getInt("leadSuitPartProtection", b, 22, 0, 25,
                    "Radiation each lead suit piece stops, % (4 pieces at 25 = all of it) / Защита от радиации за каждую часть свинцового костюма, %");
            fieldUpkeep = num(config, "fieldUpkeep", b, 1F, 0.1F, 10F, "The field generator's upkeep, times this / Множитель поддержания генератора поля");
            fieldClaimCheck = config.getBoolean("fieldClaimCheck", b, true,
                    "A private field zone can't be switched on over other mods' claims (checked with fake BreakEvents as the owner; off if block loggers or quests count them)"
                    + " / Приватную зону поля нельзя включить поверх клеймов других модов (проверка ложными BreakEvent от имени владельца; выкл., если их считают логгеры или квесты)");
            quarrySpeed = num(config, "quarrySpeed", b, 1F, 0.1F, 10F, "Quarries and the Exo Drilling Rig dig this many times faster / Карьеры и Экзо-установка копают во столько раз быстрее");
            quarryEnergy = num(config, "quarryEnergy", b, 1F, 0.1F, 10F,
                    "Quarries and the Exo Drilling Rig use this many times the EU a block / Карьеры и Экзо-установка тратят во столько раз больше EU на блок");
            quarryChunkLoading = config.getBoolean("quarryChunkLoading", b, true,
                    "The quarries' and the Exo rig's Chunk Loader module keeps their chunks loaded (off: the module does nothing, a player must be near)"
                    + " / Модуль „Удержание чанков“ карьеров и Экзо-установки держит их чанки загруженными (выкл.: модуль не работает, нужен игрок рядом)");
            quarryChunkWindow = config.getInt("quarryChunkWindow", b, 2, 1, 9,
                    "Chunks of its digging a quarry's Chunk Loader holds: the one it digs in and the next ones on its way (its own chunk"
                    + " and the ones beside it on top) / Сколько чанков копки держит модуль „Удержание чанков“: где копает бур и следующие"
                    + " по ходу (плюс чанк карьера и соседние)");
            wirelessRange = num(config, "wirelessRange", b, 1F, 0.1F, 10F, "Wireless transmitters reach this many times as far (XV stays unlimited) / Дальность энергопередатчиков, множитель (у XV без предела)");
            wirelessLoss = num(config, "wirelessLoss", b, 1F, 0F, 10F, "Wireless loss over distance, times this (0 = no loss) / Множитель потерь беспроводной передачи на расстояние (0 - без потерь)");
            quantumUpkeep = num(config, "quantumUpkeep", b, 1F, 0F, 10F, "The quantum translator pair's upkeep, times this / Множитель поддержания пары квантовых трансляторов");
            quantumChunkLoading = config.getBoolean("quantumChunkLoading", b, true,
                    "Quantum translators keep their chunks loaded (off: both ends must be loaded by players)"
                    + " / Квантовые трансляторы держат свои чанки загруженными (выкл.: оба конца должны загружать игроки)");
            ic2CableCurrentLimit = config.getBoolean("ic2CableCurrentLimit", b, false,
                    "With IC2: a cable also burns when the current through it stays above its rating (voltage x amps) for a few ticks, not only on overvoltage"
                    + " / С IC2 кабель сгорает и при превышении тока (напряжение x ток) несколько тиков подряд, а не только при перенапряжении");
            bladeExecutePlayers = config.getBoolean("bladeExecutePlayers", b, false,
                    "The Exo blade's Execute (absolute blow below 20% health) works on players too (off: players take the plain blow)"
                    + " / „Добивание“ клинка Экзо действует и на игроков (выкл.: по игроку обычный удар)");
            drillArmorReserve = config.getInt("drillArmorReserve", b, 15, 0, 90,
                    "A drill stops taking energy from the chestplate below this % of its charge (an overheated chestplate never feeds it)"
                    + " / Бур не берёт энергию с нагрудника, если его заряд ниже этого % (перегретый нагрудник не питает)");
            String gn = "generators";
            config.setCategoryComment(gn, "Generators (1 = as designed); on a server players get these values on joining"
                    + " / Генераторы (1 - как задумано); на сервере игроки получают эти значения при входе");
            generatorOutput = num(config, "generatorOutput", gn, 1F, 0.1F, 10F,
                    "Every generator makes this many times the EU a tick (above ~1.4 - ~1.15 with 4 Economizers - water electrolysis + a fuel cell starts to give free energy, as machineEnergy below ~0.7)"
                    + " / Генераторы вырабатывают во столько раз больше EU/t (выше ~1.4 - с 4 экономайзерами выше ~1.15 - электролиз воды и топливный элемент начинают давать бесплатную энергию, как machineEnergy ниже ~0.7)");
            generatorFuel = num(config, "generatorFuel", gn, 1F, 0.1F, 10F,
                    "Fuel generators burn this many times the fuel a tick (below ~0.7 - ~0.87 with 4 Economizers - water electrolysis + a fuel cell starts to give free energy)"
                    + " / Генераторы на топливе сжигают во столько раз больше топлива за тик (ниже ~0.7 - с 4 экономайзерами ниже ~0.87 - электролиз воды и топливный элемент начинают давать бесплатную энергию)");
            combustionFuels = config.getStringList("combustionFuels", gn, defaultCombustionFuels(),
                    "The Combustion Generator's fuels, fluid=EU per mB (the fluid's registered name; one that isn't there just never matches)"
                    + " / Топливо генератора внутреннего сгорания: жидкость=EU за мБ (зарегистрированное имя жидкости; несуществующее просто не подходит)");
            String cv = "converter";
            config.setCategoryComment(cv, "The Energy Converter: exchange rates and loss / Преобразователь энергии: курсы и потери");
            converterRfPerEu = num(config, "rfPerEu", cv, 4F, 0.1F, 1000F, "RF for one EU / RF за 1 EU");
            converterJPerEu = num(config, "jPerEu", cv, 10F, 0.1F, 1000F, "Mekanism joules (J) for one EU / Джоулей Mekanism за 1 EU");
            converterGjPerEu = num(config, "gjPerEu", cv, 0F, 0F, 1000F,
                    "Galacticraft gJ for one EU; 0 = Galacticraft's own rate (16 / 2.44 without it) / gJ Galacticraft за 1 EU; 0 - курс самого Galacticraft");
            converterLoss = config.getInt("lossPercent", cv, 5, 0, 50,
                    "Conversion loss, %; each Efficiency module takes 2 off (at most 2 count) / Потери преобразования, %; модуль КПД снимает 2 (до 2 шт.)");
            String br = "bridge";
            config.setCategoryComment(br, "Ground and Space Bridges / Наземный и Космический мосты");
            bridgeEnabled = config.getBoolean("enabled", br, true,
                    "Bridges can open (off: every order is refused) / Мосты открываются (выкл.: любой приказ отклоняется)");
            bridgeCrossDimension = config.getBoolean("crossDimension", br, true,
                    "The Space Bridge may lead to other dimensions (off: its own dimension only) / Космический мост ведёт в другие измерения (выкл.: только в своё)");
            bridgeCostMultiplier = num(config, "costMultiplier", br, 1F, 0.1F, 10F,
                    "EU and gases of opening and holding a bridge, times this / Множитель EU и газов на открытие и удержание моста");
            String sg = "singular";
            config.setCategoryComment(sg, "The Singular armour and the Singular Service Station (1 = as designed)"
                    + " / Сингулярная броня и Сингулярная станция обслуживания (1 - как задумано)");
            singularEnergy = num(config, "energy", sg, 1F, 0.1F, 10F,
                    "EU of modernisation, conversion (Б-1), transfer and sync, times this / Множитель EU модернизации, переделки (Б-1), переноса и синхронизации");
            singularGas = num(config, "gases", sg, 1F, 0.1F, 10F,
                    "Singular matter, helium, deuterium and krypton of the same processes and of a branch change, times this"
                    + " / Множитель сингулярной материи, гелия, дейтерия и криптона тех же процессов и смены ветки");
            singularTime = num(config, "time", sg, 1F, 0.1F, 10F,
                    "The station's process time, times this / Множитель времени процессов станции");
            singularScore = num(config, "score", sg, 1F, 0.1F, 10F,
                    "Points the Singular armour and tools need for each level, times this / Множитель очков на каждый уровень сингулярной брони и инструментов");
            String pe = "weapons.pe1";
            config.setCategoryComment(pe, "PE-1 electronics suppressor gun (1 = as designed) / ПЭ-1 „Подавитель электроники“ (1 - как задумано)");
            empEnabled = config.getBoolean("enabled", pe, true,
                    "The PE-1 works at all (off: it never fires) / ПЭ-1 работает (выкл.: не стреляет)");
            empAffectsPlayers = config.getBoolean("affectsPlayers", pe, true,
                    "The PE-1 affects players (off: mobs only, Slowness) / ПЭ-1 действует на игроков (выкл.: только мобы, Медлительность)");
            empRespectClaims = config.getBoolean("respectClaims", pe, false,
                    "The PE-1 refuses inside someone else's private field or another mod's claim (off: it works there too; PvP and friends still count) / ПЭ-1 не работает в чужом приватном поле и привате других модов (выкл.: работает и там; PvP и „свои“ учитываются)");
            empDurationMultiplier = num(config, "durationMultiplier", pe, 1F, 0.1F, 10F,
                    "Suppression time, times this / Множитель времени подавления");
            empSiphonRateMultiplier = num(config, "siphonRateMultiplier", pe, 1F, 0.1F, 10F,
                    "Siphon speed, times this / Множитель скорости сифона");
            empSiphonLoss = config.getInt("siphonLoss", pe, 25, 0, 90,
                    "Siphon loss, % (the Efficient siphon module: 10/25 of it; a suppressed suit: none) / Потери сифона, % (модуль „Эффективный сифон“: 10/25 от них; по подавленной броне - 0)");
            empImmunitySeconds = config.getInt("immunitySeconds", pe, 20, 0, 600,
                    "Immunity after a suppression ends, seconds / Невосприимчивость после конца подавления, секунд");
            empHeatMultiplier = num(config, "heatMultiplier", pe, 1F, 0F, 10F,
                    "Heat the PE-1 gives the target's suit, times this / Множитель нагрева брони цели от ПЭ-1");
            empHeliumBoilMultiplier = num(config, "heliumBoilMultiplier", pe, 1F, 0F, 10F,
                    "Extra helium boil-off from the PE-1, times this / Множитель усиленного выкипания гелия от ПЭ-1");
            // Подложка (Si-14): its own holder, NOT fields of this class - ConfigSyncSC would overwrite the ids with the server's
            // after the client had registered its world with its own (docs/plan-substrate-tech.md §2)
            com.sc.dim.SubstrateConfigSC.load(config);
        } finally {
            // СТ-5 (audit 2026-10-20): always - Forge's setCategoryComment / get(..., comment) don't mark the config changed, so
            // without this an existing file would keep its old (one-language) comments; the values are not touched
            config.save();
        }
    }

    /**
     * Forge's getFloat clamps to [min, max] by comparisons, and "NaN" in the .cfg passes both (every
     * comparison with NaN is false): a NaN multiplier then reached the machines and buffers. NaN or an
     * infinity in the file: the default.
     */
    private static float num(Configuration config, String name, String category, float def, float min, float max, String comment) {
        float v = config.getFloat(name, category, def, min, max, comment);
        return Float.isNaN(v) || Float.isInfinite(v) ? def : v;
    }

    /**
     * A fingerprint of the synced options (ConfigSyncSC): the handbook builds its pages once and keeps
     * them while this stays the same - joining a server with other numbers, or leaving it, builds them again.
     */
    public static int stamp() {
        int h = 1;
        for (java.lang.reflect.Field f : ConfigSC.class.getDeclaredFields()) {
            int m = f.getModifiers();
            if (java.lang.reflect.Modifier.isPublic(m) && java.lang.reflect.Modifier.isStatic(m) && !java.lang.reflect.Modifier.isFinal(m)
                    && (f.getType().isPrimitive() || f.getType() == String[].class)) {
                try {
                    Object v = f.get(null);
                    h = 31 * h + (v instanceof String[] ? java.util.Arrays.hashCode((String[]) v) : String.valueOf(v).hashCode());
                } catch (Exception ignored) {
                    // not counted
                }
            }
        }
        return h;
    }

    public static OreGenSettings settingsFor(OreEntry ore) {
        OreGenSettings settings = ORE_SETTINGS.get(ore);
        if (settings == null) {
            // load() wasn't called (e.g. in a unit test) - fall back to the doc's defaults.
            settings = new OreGenSettings(ore.defaultMinY, ore.defaultMaxY, ore.defaultVeinSize, 4);
        }
        return settings;
    }

    public static final class OreGenSettings {
        public final int minY;
        public final int maxY;
        public final int veinSize;
        public final int veinsPerChunk;

        public OreGenSettings(int minY, int maxY, int veinSize, int veinsPerChunk) {
            this.minY = minY;
            this.maxY = maxY;
            this.veinSize = veinSize;
            this.veinsPerChunk = veinsPerChunk;
        }
    }
}
