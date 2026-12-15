package com.sc;

import com.sc.handler.GuiHandlerSC;
import com.sc.init.ModBlocks;
import com.sc.init.ModFluids;
import com.sc.init.ModItems;
import com.sc.init.ModRecipesComponents;
import com.sc.init.ModRecipesCrafting;
import com.sc.init.ModRecipesInfrastructure;
import com.sc.init.ModRecipesMachineBlocks;
import com.sc.init.ModRecipesMachines;
import com.sc.init.ModRecipesOreProcessing;
import com.sc.init.ModRecipesUpgradeStation;
import com.sc.proxy.CommonProxy;
import com.sc.util.ConfigSC;
import com.sc.worldgen.OreGenSC;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.registry.GameRegistry;

@Mod(modid = Reference.MODID, name = Reference.NAME, version = Reference.VERSION,
        dependencies = "after:" + Reference.IC2_MODID + ";after:GalacticraftCore")
public class SCMod {

    @Mod.Instance(Reference.MODID)
    public static SCMod instance;

    @SidedProxy(clientSide = Reference.CLIENT_PROXY, serverSide = Reference.COMMON_PROXY)
    public static CommonProxy proxy;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        ConfigSC.load(event.getSuggestedConfigurationFile());
        ModFluids.init();
        ModBlocks.init();
        ModItems.init();
        // CommonEventHandler only subscribes to cpw.mods.fml.common.gameevent types (TickEvent,
        // PlayerEvent), and those are posted ONLY to FML's own bus - FMLCommonHandler's
        // onPre/PostWorldTick, onPlayerPre/PostTick and firePlayerCraftingEvent all go through
        // bus().post(...), and that class never touches MinecraftForge.EVENT_BUS at all.
        // Registering on the Forge bus instead silently did nothing: the fallback EnergyNet never
        // ticked (so no power moved without IC2), armour heat never accumulated, and the manual
        // was never handed out on first craft/pickup.
        FMLCommonHandler.instance().bus().register(new CommonEventHandler());
        FMLCommonHandler.instance().bus().register(new com.sc.energy.Ic2LoadQueueSC());   // energy tiles join IC2's net a tick late
        // World events (explosions) live on the Forge bus, not FML's.
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(new ShieldEventHandler());
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(new com.sc.bridge.BridgeSoftLandSC());   // §7б soft landing out of an air end
        // sneak + left-click with the wrench on a storage's face: an extra output (Output Splitter)
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(new com.sc.item.ItemWrenchSC.StorageFaceClick());
        // ...and so does WorldEvent.Unload, which frees the fallback energy net's cache of that world.
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(com.sc.energy.EnergyNetSC.instance());
        NetworkRegistry.INSTANCE.registerGuiHandler(this, new GuiHandlerSC());
        com.sc.handler.ArmorNetSC.init();
        com.sc.handler.FieldNetSC.init();
        com.sc.handler.QuarryNetSC.init();
        com.sc.handler.ReplicatorNetSC.init();
        com.sc.handler.FilterNetSC.init();              // the fluid filter screen's list clicks
        com.sc.handler.NetViewNetSC.init();             // the wrench's network overview, server -> client
        com.sc.bridge.BridgeNetSC.init();
        com.sc.handler.ConfigSyncSC.init();             // the server's config to joining clients
        com.sc.radiation.RadiationNetSC.init();
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(new com.sc.radiation.RadiationEventsSC());
        // the Singular blade's and drill's events (docs/plan-singular-tools.md): Forge's (hits, drops, block breaks) and FML's (ticks)
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(com.sc.item.BladeEventsSC.INSTANCE);
        FMLCommonHandler.instance().bus().register(com.sc.item.BladeEventsSC.INSTANCE);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(com.sc.item.DrillEventsSC.INSTANCE);
        FMLCommonHandler.instance().bus().register(com.sc.item.DrillEventsSC.INSTANCE);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(com.sc.item.PlacedChunksSC.INSTANCE);   // СТ-2: placed marks in the chunks
        // ПЭ-1 (docs/plan-pe1-tech.md): login / tracking sync, package A's per-tick work
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(com.sc.emp.EmpEventsSC.INSTANCE);
        FMLCommonHandler.instance().bus().register(com.sc.emp.EmpEventsSC.INSTANCE);
        // Подложка (Si-14), docs/plan-substrate-tech.md: the server's ids / rules to clients, the entry rules (package E),
        // the delayed teleports, the mobs' events and the spawn director (package M)
        com.sc.dim.SubstrateNetSC.init();
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(com.sc.dim.SubstrateEntrySC.INSTANCE);
        FMLCommonHandler.instance().bus().register(com.sc.dim.SubstrateEntrySC.INSTANCE);
        FMLCommonHandler.instance().bus().register(com.sc.dim.TeleportQueueSC.INSTANCE);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(com.sc.mob.MobEventsSC.INSTANCE);
        FMLCommonHandler.instance().bus().register(com.sc.mob.MobEventsSC.INSTANCE);
        FMLCommonHandler.instance().bus().register(com.sc.mob.SpawnDirectorSC.INSTANCE);
        // Подложка Ф2, docs/plan-substrate-tech-f2.md: the settlements' protection (package C - Forge's bus, priority HIGH,
        // before ShieldEventHandler), the economy's events (package T), the docks / capsule / death mark (package B)
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(com.sc.settle.SettlementProtectSC.INSTANCE);
        FMLCommonHandler.instance().bus().register(com.sc.settle.SettlementProtectSC.INSTANCE);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(com.sc.settle.trade.EconomyEventsSC.INSTANCE);
        FMLCommonHandler.instance().bus().register(com.sc.settle.trade.EconomyEventsSC.INSTANCE);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(com.sc.settle.travel.TravelEventsSC.INSTANCE);
        FMLCommonHandler.instance().bus().register(com.sc.settle.travel.TravelEventsSC.INSTANCE);
        // Подложка Ф3, docs/plan-substrate-tech-f3.md: the elites' world tick (the Avenger's blasts - package A), the blast
        // sparing items (Forge's ExplosionEvent.Detonate)
        FMLCommonHandler.instance().bus().register(com.sc.mob.EliteSC.INSTANCE);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(com.sc.mob.EliteSC.INSTANCE);
        // Подложка Ф4, docs/plan-substrate-tech-f4.md: the EMP storm, the raids, the bridge's echo (package S - FML's bus: the world /
        // server ticks, logins, dimension changes; Forge's for the world events), the camps' and Vaults' slow life (package C), the
        // Scrapper's errands (package N - Forge's PlayerDropsEvent, FML's world tick)
        FMLCommonHandler.instance().bus().register(com.sc.hazard.EmpStormSC.INSTANCE);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(com.sc.hazard.EmpStormSC.INSTANCE);
        FMLCommonHandler.instance().bus().register(com.sc.hazard.RaidSC.INSTANCE);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(com.sc.hazard.RaidSC.INSTANCE);
        FMLCommonHandler.instance().bus().register(com.sc.hazard.BridgeEchoSC.INSTANCE);
        FMLCommonHandler.instance().bus().register(com.sc.ruin.RuinWorldSC.INSTANCE);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(com.sc.ruin.RuinWorldSC.INSTANCE);
        FMLCommonHandler.instance().bus().register(com.sc.mob.ScrapperSC.INSTANCE);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(com.sc.mob.ScrapperSC.INSTANCE);
        // Подложка Ф5, docs/plan-substrate-tech-f5.md: the arenas' slow life (package A - FML's world tick, Forge's chunk events), the
        // Warden's loot kept for later (package B - FML's logins and respawns), the Lithographers' Signal (package J - FML's world
        // tick and logins, Forge's chunk events), the caravans (package K - the same)
        FMLCommonHandler.instance().bus().register(com.sc.arena.ArenaWorldSC.INSTANCE);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(com.sc.arena.ArenaWorldSC.INSTANCE);
        FMLCommonHandler.instance().bus().register(com.sc.mob.WardenLootSC.INSTANCE);
        FMLCommonHandler.instance().bus().register(com.sc.lore.SignalSC.INSTANCE);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(com.sc.lore.SignalSC.INSTANCE);
        FMLCommonHandler.instance().bus().register(com.sc.settle.caravan.CaravanSC.INSTANCE);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(com.sc.settle.caravan.CaravanSC.INSTANCE);
        // Forge's chunk saving: a chunk being written stays readable (the crash of 2026-10-22 - a null chunk in the block ticks)
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(com.sc.worldgen.ChunkSaveGuardSC.INSTANCE);
        // Подложка Ф6, docs/plan-substrate-tech-f6.md: the embassies' generation (package G - Forge's ReplaceBiomeBlocks and world
        // load on EVENT_BUS, the populate and decorate bans on TERRAIN_GEN_BUS), the flights' windows (package R - FML's ticks and
        // logouts), the beams (package S - FML's logins, dimension changes, ticks), the first login's line (package T - FML's logins),
        // a lost core's Heart put back (package G - FML's world ticks)
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(com.sc.embassy.EmbassyWorldGenSC.INSTANCE);
        net.minecraftforge.common.MinecraftForge.TERRAIN_GEN_BUS.register(com.sc.embassy.EmbassyWorldGenSC.DECOR);
        FMLCommonHandler.instance().bus().register(com.sc.embassy.FlightSC.INSTANCE);
        FMLCommonHandler.instance().bus().register(com.sc.embassy.EmbassyBeamSC.INSTANCE);
        FMLCommonHandler.instance().bus().register(com.sc.embassy.EmbassyHintSC.INSTANCE);
        FMLCommonHandler.instance().bus().register(com.sc.embassy.EmbassyRepairSC.INSTANCE);
        // the proposal of 2026-10-26 (docs/plan-ideas-2026-10-26.md, the coordinator's wiring): ПД-1's contract events (FML's player
        // tick), ПД-2's squads (Forge's interactions, FML's logouts), ПД-4's wanted Renegade, ПД-5's Gatherers, ПД-7's relay posts (FML's
        // world ticks, Forge's deaths / attacks / placing)
        FMLCommonHandler.instance().bus().register(com.sc.settle.trade.ContractEventsSC.INSTANCE);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(com.sc.settle.SquadSC.INSTANCE);
        FMLCommonHandler.instance().bus().register(com.sc.settle.SquadSC.INSTANCE);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(com.sc.mob.WantedSC.INSTANCE);
        FMLCommonHandler.instance().bus().register(com.sc.mob.WantedSC.INSTANCE);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(com.sc.settle.GathererSC.INSTANCE);
        FMLCommonHandler.instance().bus().register(com.sc.settle.GathererSC.INSTANCE);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(com.sc.settle.RelayPostSC.INSTANCE);
        FMLCommonHandler.instance().bus().register(com.sc.settle.RelayPostSC.INSTANCE);
        proxy.preInit();
        // Developer check only (see SelfTestSC): run early, since a dedicated test server
        // without an accepted EULA never gets past preInit.
        if (Boolean.getBoolean("sc.selftest")) {
            registerRecipes();
            com.sc.item.ItemFluidBucketSC.registerContainers(ModItems.fluidBucket);
            com.sc.achievement.AchievementsSC.init();
            com.sc.debug.SelfTestSC.run();
        }
        if (System.getProperty("sc.dumpRecipes") != null) {
            registerRecipes();
            com.sc.debug.RecipeDumpSC.dump(System.getProperty("sc.dumpRecipes"));
        }
    }

    private boolean recipesRegistered;

    private void registerRecipes() {
        if (recipesRegistered) {
            return;
        }
        recipesRegistered = true;
        ModRecipesOreProcessing.init();
        ModRecipesMachines.init();
        ModRecipesInfrastructure.init();
        ModRecipesUpgradeStation.init();
        ModRecipesComponents.init();
        ModRecipesCrafting.init();
        ModRecipesMachineBlocks.init();
        com.sc.dim.SubstrateRecipesSC.init();            // the Substrate's blocks (package W)
        com.sc.mob.MobRecipesSC.init();                  // the Substrate mobs' combat loot (package M)
        com.sc.finale.FinaleRecipesSC.init();            // Ф5: the Breakdown Key, the Navigation Record (the coordinator's)
        com.sc.embassy.EmbassyRecipesSC.init();          // Ф6: the Embassy Direction Finder (the coordinator's)
        com.sc.init.ModRecipesIdeasSC.init();            // 2026-10-26 (docs/plan-ideas-2026-10-26.md): one method an item
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        // Weight 0, like most ore generators - runs alongside vanilla ore gen each chunk.
        GameRegistry.registerWorldGenerator(new OreGenSC(), 0);
        GameRegistry.registerWorldGenerator(new com.sc.worldgen.HeveaGenSC(), 5);   // wild heveas, after the vanilla trees
        // Подложка (Si-14): biomes, provider, dimension - each with its check, IMC (docs/plan-substrate-tech.md §1);
        // its mobs in this mod's own entity pool
        com.sc.dim.SubstrateSC.init();
        com.sc.mob.MobEntitiesSC.init();
        com.sc.settle.SettlementSC.init();               // Ф2: the settlements' structure names (MapGenStructureIO), the IMC
        com.sc.ruin.RuinSC.init();                       // Ф3: the Dead Nodes' and the lithographs' structure names
        com.sc.arena.ArenaSC.init();                     // Ф5: the Breakdown Epicentres', the Lithographers' bridge wrecks' names
        com.sc.embassy.EmbassySC.init();                 // Ф6: the Tuners' Embassies' structure names (MapGenStructureIO, "SCOwEmb*")
        // Ф6: the embassies' pieces in the Overworld's populate - weight 1000, after every other mod's generator (package G)
        GameRegistry.registerWorldGenerator(com.sc.embassy.EmbassyWorldGenSC.INSTANCE, com.sc.embassy.EmbassyWorldGenSC.WEIGHT);
        net.minecraftforge.common.ForgeChunkManager.setForcedChunkLoadingCallback(instance, new com.sc.energy.ChunkLoaderSC());
        registerRecipes();
        com.sc.achievement.AchievementsSC.init();        // the "Silicon Age" achievements page
        com.sc.item.ItemFluidBucketSC.registerContainers(ModItems.fluidBucket);
        // WAILA finds its plugin through IMC and loads the class itself - nothing of WAILA's is
        // touched when it isn't installed.
        cpw.mods.fml.common.event.FMLInterModComms.sendMessage("Waila", "register", "com.sc.compat.WailaSC.callbackRegister");
        proxy.init();
    }

    @Mod.EventHandler
    public void postInit(FMLPostInitializationEvent event) {
        ModRecipesCrafting.metalBlocksLate();            // after every mod's ore dictionary and recipes
        ModRecipesOreProcessing.registerForeignOres();   // МШ-7: other mods' oreCopper, oreTin... crush into 2 crushed ores
        com.sc.compat.Ae2CompatSC.postInit();            // AE2: its quartz and fluix in the Crusher; sand -> silicon (AE2 / Ender IO)
        ModRecipesCrafting.foreignOreLensesLate();       // ore lenses for other mods' ores (their OreDictionary entries are in now)
        if (System.getProperty("sc.selftest") != null) {
            com.sc.debug.SelfTestAe2SC.run();            // those recipes, once AE2's items are there
        }
        proxy.postInit();
    }

    /** Every mod has registered everything: the Substrate's ids checked against Galacticraft and the biome slots again. */
    @Mod.EventHandler
    public void loadComplete(cpw.mods.fml.common.event.FMLLoadCompleteEvent event) {
        com.sc.machine.ExoOreTableSC.resetForeign();
        ModRecipesCrafting.foreignOreLensesLate();       // the last mods' ores, if any turned up after our postInit
        if (System.getProperty("sc.selftest") != null) {
            com.sc.debug.SelfTestAe2SC.loadComplete();   // AE2 names its materials after our postInit
        }
        com.sc.dim.SubstrateSC.loadComplete();
    }

    /** The server has stopped (single player: back to the title): registries of that server's tiles are emptied. */
    @Mod.EventHandler
    public void serverStopped(cpw.mods.fml.common.event.FMLServerStoppedEvent event) {
        com.sc.tileentity.TileEntityWirelessSC.forgetWorld(null);
        com.sc.radiation.RadiationSC.clearSources();
        com.sc.energy.Ic2LoadQueueSC.clear();
        com.sc.tileentity.TileEntityGeneratorSC.forgetPorts(null);
        com.sc.bridge.BridgeConsentSC.reset();
        com.sc.tileentity.TileEntityBridgeControllerSC.TEST_PLAYERS.clear();
        com.sc.item.BladeSingularSC.clearAll();          // the Singular tools' queued keys, collapses, tethers, per-player state
        com.sc.item.SingularPowersSC.clearAll();         // the Singular suit's queued keys, pinned / held mobs, fields
        com.sc.emp.EmpSC.clearAll();                     // ПЭ-1: the cached per-player states
        com.sc.emp.EmpGunLogicSC.forget(null);           // ПЭ-1: streams / charge-ups (package A)
        com.sc.item.DrillEventsSC.INSTANCE.clearAll();   // the drill's queued forgets and tracked falling blocks (no World kept between sessions)
        com.sc.item.PlacedChunksSC.INSTANCE.clearAll();  // СТ-2: the loaded chunks' placed marks
        com.sc.tileentity.TileEntityMachineSC.clearSmeltCache();   // furnace answers: the next world may bring changed furnace recipes
        com.sc.dim.TeleportQueueSC.clear();              // Подложка: the queued moves, the arrival grants, the director's counts
        com.sc.dim.SubstrateEntrySC.clearAll();
        com.sc.mob.SpawnDirectorSC.clearAll();
        com.sc.settle.SettlementProtectSC.clearAll();    // Ф2: the escalation windows, the guards' grudges, the trade screens, the capsules
        com.sc.settle.GuardAlertSC.clearAll();
        com.sc.settle.trade.TradeServerSC.clearAll();
        com.sc.settle.trade.EconomyEventsSC.clearAll();
        com.sc.settle.travel.TravelEventsSC.clearAll();
        com.sc.mob.EliteSC.clearAll();                   // Ф3: the Avenger's pending blasts, mobs' ПЭ-1 charge-ups, the stations' pending restorings
        com.sc.emp.EmpMobGunSC.clearAll();
        com.sc.mob.TrophyRestoreSC.clearAll();
        com.sc.dim.SubstrateCellsSC.clearAll();          // Ф4: the cells' cache, the storm's and raids' memory, the echo's squads,
        com.sc.hazard.EmpStormSC.clearAll();             // the camps' / Vaults' and the Scrapper's
        com.sc.hazard.RaidSC.clearAll();
        com.sc.hazard.BridgeEchoSC.clearAll();
        com.sc.ruin.RuinWorldSC.clearAll();
        com.sc.mob.ScrapperSC.clearAll();
        com.sc.arena.ArenaWorldSC.clearAll();            // Ф5: the arenas' countdowns, the kept loot's cache, the Signal, the caravans
        com.sc.mob.WardenLootSC.clearAll();
        com.sc.lore.SignalSC.clearAll();
        com.sc.settle.caravan.CaravanSC.clearAll();
        com.sc.embassy.EmbassySC.clearAll();             // Ф6: the sites' cache, the map generator, the windows, the beams, the hints
        com.sc.settle.trade.ContractEventsSC.clearAll(); // 2026-10-26: the plazas' timers, the squads' invitations, the alarms, the
        com.sc.settle.SquadSC.clearAll();                // wanted's cache, the outings, the protocols' timers, the relay defences
        com.sc.hazard.RaidAlarmSC.clearAll();
        com.sc.mob.WantedSC.clearAll();
        com.sc.settle.GathererSC.clearAll();
        com.sc.arena.BreachFightSC.clearAll();
        com.sc.settle.RelayPostSC.clearAll();
    }

    /** /scenergy: what the energy nets see (debugging a network that doesn't move energy). */
    @Mod.EventHandler
    public void serverStarting(cpw.mods.fml.common.event.FMLServerStartingEvent event) {
        com.sc.tileentity.TileEntityMachineSC.clearSmeltCache();   // МШ-8: furnace answers are taken afresh for this world (MineTweaker scripts and the like)
        com.sc.machine.MachineRecipe.forgetNames();                // МШ-8 (audit 2026-10-20): the recipes' ingredient names too
        event.registerServerCommand(new com.sc.debug.CommandEnergySC());
        event.registerServerCommand(new com.sc.debug.CommandUpdatesSC());   // /scupdates start | stop: which blocks re-send most (FPS)
        if (event.getServer().isDedicatedServer()) {
            com.sc.util.UpdateCheckSC.start();               // operators hear about a newer version as they log in
        }
        event.registerServerCommand(new com.sc.bridge.CommandBridgeSC());          // [Принять] / [Отклонить] of a bridge consent
        event.registerServerCommand(new com.sc.embassy.CommandEmbassySC());        // Ф6: /scembassy list | where | repair (operators)
        event.registerServerCommand(new com.sc.settle.CommandSquadSC());            // ПД-2: /scsquad accept | decline | leave | list
        if (Boolean.getBoolean("sc.worldtest.farm") && !Boolean.getBoolean("sc.worldtest")) {
            // the farm machines' world tests alone (2026-12-05): quicker than the whole -Dsc.worldtest run
            cpw.mods.fml.common.FMLCommonHandler.instance().bus().register(new com.sc.debug.WorldTestLivestockSC());
            cpw.mods.fml.common.FMLCommonHandler.instance().bus().register(new com.sc.debug.WorldTestAutofarmSC());
        }
        if (Boolean.getBoolean("sc.worldtest.treefarm") && !Boolean.getBoolean("sc.worldtest")) {
            cpw.mods.fml.common.FMLCommonHandler.instance().bus().register(new com.sc.debug.WorldTestTreeFarmSC());   // the Tree Farm alone (2026-12-06)
        }
        if (Boolean.getBoolean("sc.worldtest.chem") && !Boolean.getBoolean("sc.worldtest")) {
            // the Chemical Plant's world test alone, its controller taken off at the end (2026-12-05)
            cpw.mods.fml.common.FMLCommonHandler.instance().bus().register(new com.sc.debug.WorldTestFactoryChemSC());
            cpw.mods.fml.common.FMLCommonHandler.instance().bus().register(new com.sc.debug.WorldTestFactoryAdvSC());   // titanium on the brine's chlorine
        }
        if (Boolean.getBoolean("sc.worldtest.factoryheight")) {
            cpw.mods.fml.common.FMLCommonHandler.instance().bus().register(new com.sc.debug.WorldTestFactoryHeightSC());
        }
        if (Boolean.getBoolean("sc.worldtest") || Boolean.getBoolean("sc.worldtest.singular")) {
            cpw.mods.fml.common.FMLCommonHandler.instance().bus().register(new com.sc.debug.WorldTestSingularSC());
        }
        if (Boolean.getBoolean("sc.worldtest") || Boolean.getBoolean("sc.worldtest.saw")) {
            cpw.mods.fml.common.FMLCommonHandler.instance().bus().register(new com.sc.debug.WorldTestSawSC());   // saws: felling, mowing (2026-12-06)
        }
        if (Boolean.getBoolean("sc.worldtest") || Boolean.getBoolean("sc.worldtest.chemadv")) {
            cpw.mods.fml.common.FMLCommonHandler.instance().bus().register(new com.sc.debug.WorldTestFactoryChemAdvSC());   // the Improved Chemical Plant (2026-12-06)
        }
        if (Boolean.getBoolean("sc.worldtest")) {
            cpw.mods.fml.common.FMLCommonHandler.instance().bus().register(new com.sc.debug.WorldTestWirelessSC());
            cpw.mods.fml.common.FMLCommonHandler.instance().bus().register(new com.sc.debug.WorldTestTokamakSC());

            cpw.mods.fml.common.FMLCommonHandler.instance().bus().register(new com.sc.debug.WorldTestSingStationSC());
            cpw.mods.fml.common.FMLCommonHandler.instance().bus().register(new com.sc.debug.WorldTestSingConvertSC());
            cpw.mods.fml.common.FMLCommonHandler.instance().bus().register(new com.sc.debug.WorldTestBridgeSC());
            cpw.mods.fml.common.FMLCommonHandler.instance().bus().register(new com.sc.debug.WorldTestBridge2SC());
            cpw.mods.fml.common.FMLCommonHandler.instance().bus().register(new com.sc.debug.WorldTestBridge3SC());
            cpw.mods.fml.common.FMLCommonHandler.instance().bus().register(new com.sc.debug.WorldTestBridgeAirSC());
            cpw.mods.fml.common.FMLCommonHandler.instance().bus().register(new com.sc.debug.WorldTestConverterSC());
            cpw.mods.fml.common.FMLCommonHandler.instance().bus().register(new com.sc.debug.WorldTestEmpSC());
            cpw.mods.fml.common.FMLCommonHandler.instance().bus().register(new com.sc.debug.WorldTestSubstrateSC());
            cpw.mods.fml.common.FMLCommonHandler.instance().bus().register(new com.sc.debug.WorldTestSettlementSC());
            cpw.mods.fml.common.FMLCommonHandler.instance().bus().register(new com.sc.debug.WorldTestCombatSC());
            cpw.mods.fml.common.FMLCommonHandler.instance().bus().register(new com.sc.debug.WorldTestArmourerSC());
            cpw.mods.fml.common.FMLCommonHandler.instance().bus().register(new com.sc.debug.WorldTestHazardSC());   // Подложка Ф4 (package D)
            cpw.mods.fml.common.FMLCommonHandler.instance().bus().register(new com.sc.debug.WorldTestWildSC());
            cpw.mods.fml.common.FMLCommonHandler.instance().bus().register(new com.sc.debug.WorldTestFinaleSC());   // Подложка Ф5 (package D)
            cpw.mods.fml.common.FMLCommonHandler.instance().bus().register(new com.sc.debug.WorldTestEmbassySC());  // Подложка Ф6 (package D)
            cpw.mods.fml.common.FMLCommonHandler.instance().bus().register(new com.sc.debug.WorldTestEmbassyFlySC(false));   // a player flying in
            cpw.mods.fml.common.FMLCommonHandler.instance().bus().register(new com.sc.debug.WorldTestAirfieldSC());  // «Лётное поле посольства» (package D)
            com.sc.debug.WorldTestIdeasSC.register();                                // 2026-10-26 (docs/plan-ideas-2026-10-26.md)
        } else if (System.getProperty("sc.flytest") != null) {
            // the embassy fly-through alone along a route of the operator's (the crash of 2026-10-22), then the server stops
            cpw.mods.fml.common.FMLCommonHandler.instance().bus().register(new com.sc.debug.WorldTestEmbassyFlySC(true));
        }
    }
}
