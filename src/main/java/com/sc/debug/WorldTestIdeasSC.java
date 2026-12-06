package com.sc.debug;

import cpw.mods.fml.common.FMLCommonHandler;

/**
 * The world tests of the proposal of 2026-10-26 (docs/plan-ideas-2026-10-26.md), -Dsc.worldtest=true: SCMod.serverStarting calls
 * register() after the others (the coordinator's). Each item that has a world test registers its own class here - one line an item, in
 * its slot below - and keeps to its own place in the world (docs/plan-ideas-2026-10-26.md, «Проверки»: the X band of each item).
 */
public final class WorldTestIdeasSC {

    private WorldTestIdeasSC() {
    }

    public static void register() {
        cpw.mods.fml.common.eventhandler.EventBus bus = FMLCommonHandler.instance().bus();
        bus.register(new WorldTestContractsSC());          // ПД-1 (ИГ-2 А, audit 2026-11-04)
        bus.register(new WorldTestSquadSC());              // ПД-2 (ИГ-2 А)
        // ПД-3: bus.register(new WorldTestAlarmSC());
        // ПД-4: bus.register(new WorldTestWantedSC());
        // ПД-5: bus.register(new WorldTestGatherersSC());
        // ПД-6: bus.register(new WorldTestProtocolsSC());
        bus.register(new WorldTestRelaySC());              // ПД-7 (ИГ-2 А)
        // ПД-8: bus.register(new WorldTestTunnelsSC());
        // ОМ-1: bus.register(new WorldTestRigSubstrateSC());
        bus.register(new WorldTestComparatorSC());         // ОМ-5
        bus.register(new WorldTestSalvageSC());            // ОМ-6
        bus.register(new WorldTestEnergyBankSC());         // ОМ-7
        bus.register(new WorldTestPumpsSC());              // water intake and Electric Water Pump (2026-12-01)
        bus.register(new WorldTestFluidFilterSC());        // the fluid filter on a pipe (2026-12-02)
        bus.register(new WorldTestIc2LossSC());            // our copper on IC2 / IndustrialUpgrade's net (2026-12-02)
        bus.register(new WorldTestQuarryChunksSC());       // the quarry's Chunk Loader window and switch (2026-12-02)
        bus.register(new WorldTestIc2ReloadSC());          // our tiles stay in IC2's net through chunk reloads (2026-12-02)
        bus.register(new WorldTestHeveaSC());              // the hevea, its cuts, the cup, the Plantation Controller (2026-12-02)
        bus.register(new WorldTestFactoryAdvSC());
        bus.register(new WorldTestFactoryElecSC());
        bus.register(new WorldTestFactoryElecAdvSC());
        bus.register(new WorldTestFactoryChemSC());
        bus.register(new WorldTestFactorySC());            // the Ore Processing Plant (2026-12-03)
        bus.register(new WorldTestLivestockSC());          // the Livestock Controller (2026-12-05)
        bus.register(new WorldTestAutofarmSC());           // the Autofarm (2026-12-05)
        bus.register(new WorldTestTreeFarmSC());           // the Tree Farm (2026-12-06)
    }
}
