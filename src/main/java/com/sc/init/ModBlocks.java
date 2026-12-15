package com.sc.init;

import net.minecraft.block.Block;
import com.sc.block.BlockCableSC;
import com.sc.block.BlockFieldGeneratorSC;
import com.sc.block.BlockGeneratorSC;
import com.sc.block.BlockItemTubeSC;
import com.sc.block.BlockLimestoneSC;
import com.sc.block.BlockMachineSC;
import com.sc.block.BlockOreSC;
import com.sc.block.BlockPipeSC;
import com.sc.block.ItemBlockCableSC;
import com.sc.block.ItemBlockGeneratorSC;
import com.sc.block.ItemBlockMachineSC;
import com.sc.block.ItemBlockOreSC;
import com.sc.block.ItemBlockPipeSC;
import com.sc.energy.CableType;
import com.sc.tileentity.TileEntityCableSC;
import com.sc.tileentity.TileEntityFieldGeneratorSC;
import com.sc.tileentity.TileEntityGeneratorSC;
import com.sc.tileentity.TileEntityItemTubeSC;
import com.sc.tileentity.TileEntityMachineSC;
import com.sc.tileentity.TileEntityPipeSC;
import com.sc.util.OreEntry;
import com.sc.util.PipeType;

import cpw.mods.fml.common.registry.GameRegistry;
import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;

public final class ModBlocks {

    public static BlockOreSC oreSC;
    public static BlockLimestoneSC limestoneSC;
    public static BlockCableSC cableSC;
    public static BlockPipeSC pipeSC;
    public static BlockItemTubeSC tubeItemPneumatic;
    public static com.sc.block.BlockConduitSC conduitBundle;
    public static BlockMachineSC machineSC;
    public static BlockMachineSC machineSC2;
    /** ОМ-4 (2026-10-26): the third machine block - MachineType ordinals 32-47 (the EUV Lithograph). */
    public static BlockMachineSC machineSC3;
    public static BlockGeneratorSC generatorSC;
    public static BlockGeneratorSC generatorSC2;
    public static Block tokamakCoil;
    /** The Singular Reactor's gravity coils (16 in its 7x7x5 build). */
    public static Block gravityCoil;
    public static Block capsulePort;
    /** Radiation: the lead block and lead glass (shielding), the decontamination shower. */
    public static com.sc.block.BlockLeadSC.Solid leadBlock;
    public static com.sc.block.BlockLeadSC.Glass leadGlass;
    public static com.sc.block.BlockShowerSC shower;
    /** The water intake (2026-12-01): water from two sources beside it into a neighbouring boiler, no energy. */
    public static com.sc.block.BlockWaterIntakeSC waterIntake;
    public static com.sc.block.BlockDisposalSC disposalTank;
    /** 2026-12-02: the hevea (rubber tree) - its log, the log with a tapping cut, leaves, sapling; the latex cup. */
    public static com.sc.block.BlockHeveaLogSC heveaLog;
    /** 2026-12-03: the Ore Processing Plant - casing, vent casing, controller, item and fluid hatches, socket (BlockFactorySC metas). */
    public static com.sc.block.BlockFactorySC factory;
    /** 2026-12-03: the same parts of the Improved Ore Processing Plant. */
    public static com.sc.block.BlockFactorySC factoryAdv;
    /** 2026-12-04: the Electronics Plant's parts, with a radiator. */
    public static com.sc.block.BlockFactorySC factoryElec;
    /** 2026-12-04: the Improved Electronics Plant. */
    public static com.sc.block.BlockFactorySC factoryElecAdv;
    /** The Chemical Plant's. */
    public static com.sc.block.BlockFactorySC factoryChem;
    public static com.sc.block.BlockFactorySC factoryChemAdv;
    public static com.sc.block.BlockHeveaTapSC heveaTap;
    public static com.sc.block.BlockHeveaLeavesSC heveaLeaves;
    public static com.sc.block.BlockHeveaSaplingSC heveaSapling;
    public static com.sc.block.BlockLatexCupSC latexCup;
    /** Blocks of the mod's metals (BlockMetalSC.METALS over two blocks). */
    public static com.sc.block.BlockMetalSC metalBlock, metalBlock2;
    public static com.sc.block.BlockQuarrySC quarrySC;

    /** The item of a generator type (the block and metadata it lives on). */
    public static net.minecraft.item.ItemStack generatorStack(com.sc.energy.GeneratorType type, int count) {
        BlockGeneratorSC block = type.ordinal() < 16 ? generatorSC : generatorSC2;
        return new net.minecraft.item.ItemStack(block, count, type.ordinal() - block.getTypeOffset());
    }

    /** The generator type of a generator item, or null. */
    public static com.sc.energy.GeneratorType generatorTypeOf(net.minecraft.item.ItemStack stack) {
        if (stack == null) {
            return null;
        }
        Block b = Block.getBlockFromItem(stack.getItem());
        return b instanceof BlockGeneratorSC ? ((BlockGeneratorSC) b).typeFor(stack.getItemDamage()) : null;
    }
    public static BlockFieldGeneratorSC fieldGeneratorSC;
    public static com.sc.block.BlockEnergyStorageSC energyStorageSC;
    /** Wireless energy: transmitter / receiver LV..XV, the quantum translator (XV). */
    public static com.sc.block.BlockWirelessSC wirelessTx, wirelessRx, quantumTranslator;
    public static com.sc.block.BlockTransformerSC transformerSC;
    public static com.sc.block.BlockTankSC tankSC;
    public static com.sc.block.BlockChargePadSC chargePadSC;
    /** The Armour Service Station (MV): gases and EU for the energy suits. */
    public static com.sc.block.BlockArmorStationSC armorStation;
    /** The Livestock Controller (LV, 2026-12-05): sheep, cows, pigs in a zone round it. */
    public static com.sc.block.BlockLivestockSC livestock;
    /** The Autofarm (LV, 2026-12-05): hoes, waters, plants and harvests wheat, carrots, potatoes in a field round it. */
    public static com.sc.block.BlockAutofarmSC autofarm;
    /** The Tree Farm (LV, 2026-12-06): plants, fells and fertilises trees (vanilla's and IC2's rubber) in a field round it. */
    public static com.sc.block.BlockTreeFarmSC treeFarm;
    /** The Singular Service Station (SV) and its Gravitational Stabiliser. */
    public static com.sc.block.BlockSingularStationSC singularStation;
    public static com.sc.block.BlockGravStabiliserSC gravStabiliser;
    /** The Ground / Space Bridge: its parts (metadata, BlockBridgeSC) and the vortex of an open portal. */
    public static com.sc.block.BlockBridgeSC bridge;
    /** The Replicator (XV): scans items into pattern memory and replicates them from liquid singular matter. */
    public static com.sc.block.BlockReplicatorSC replicator;
    public static com.sc.block.BlockBridgeVortexSC bridgeVortex;
    /** The krypton searchlight's moving light (ArmorLogicSC.searchlight). */
    public static com.sc.block.BlockLightSC lightSC;
    /** The Energy Converter: EU <-> RF / Mekanism J / Galacticraft gJ. */
    public static com.sc.block.BlockEnergyConverterSC energyConverter;

    private ModBlocks() {
    }

    public static void init() {
        oreSC = new BlockOreSC();
        GameRegistry.registerBlock(oreSC, ItemBlockOreSC.class, "oreSC");

        limestoneSC = new BlockLimestoneSC();
        GameRegistry.registerBlock(limestoneSC, com.sc.block.ItemBlockLimestoneSC.class, "limestoneSC");

        cableSC = new BlockCableSC();
        GameRegistry.registerBlock(cableSC, ItemBlockCableSC.class, "cableSC");

        pipeSC = new BlockPipeSC();
        GameRegistry.registerBlock(pipeSC, ItemBlockPipeSC.class, "pipeSC");

        tubeItemPneumatic = new BlockItemTubeSC();
        GameRegistry.registerBlock(tubeItemPneumatic, com.sc.block.ItemBlockTubeSC.class, "tubeItemPneumatic");

        // Ender IO style conduit bundle: where the cable / pipe / tube items actually go.
        conduitBundle = new com.sc.block.BlockConduitSC();
        GameRegistry.registerBlock(conduitBundle, "conduitBundle");

        // 29 MachineType values > 16 metadata slots (same wall as BlockOreSC hit for 16 ores,
        // §10) - split across two blocks, ordinals 0-15 and 16-28.
        machineSC = new BlockMachineSC(0);
        GameRegistry.registerBlock(machineSC, ItemBlockMachineSC.class, "machineSC");
        machineSC2 = new BlockMachineSC(16);
        GameRegistry.registerBlock(machineSC2, ItemBlockMachineSC.class, "machineSC2");
        // ОМ-4 (docs/plan-ideas-2026-10-26.md): ordinals 32-47 - the EUV Lithograph first
        machineSC3 = new BlockMachineSC(32);
        GameRegistry.registerBlock(machineSC3, ItemBlockMachineSC.class, "machineSC3");

        generatorSC = new BlockGeneratorSC(0);
        GameRegistry.registerBlock(generatorSC, ItemBlockGeneratorSC.class, "generatorSC");
        // more generators than 16 metadata values: the rest on a second block (like machines)
        generatorSC2 = new BlockGeneratorSC(16);
        GameRegistry.registerBlock(generatorSC2, ItemBlockGeneratorSC.class, "generatorSC2");
        quarrySC = new com.sc.block.BlockQuarrySC();
        GameRegistry.registerBlock(quarrySC, com.sc.block.ItemBlockQuarrySC.class, "quarrySC");
        tokamakCoil = new com.sc.block.BlockTokamakCoilSC();
        GameRegistry.registerBlock(tokamakCoil, com.sc.block.ItemBlockTokamakCoilSC.class, "tokamakCoil");
        capsulePort = new com.sc.block.BlockCapsulePortSC();
        GameRegistry.registerBlock(capsulePort, "capsulePort");
        GameRegistry.registerTileEntity(com.sc.tileentity.TileEntityCapsulePortSC.class, "SiliconAge.capsulePort");
        gravityCoil = new com.sc.block.BlockGravityCoilSC();
        GameRegistry.registerBlock(gravityCoil, com.sc.block.ItemBlockGravityCoilSC.class, "gravityCoil");
        leadBlock = new com.sc.block.BlockLeadSC.Solid();
        GameRegistry.registerBlock(leadBlock, com.sc.block.ItemBlockLeadSC.class, "leadBlock");
        net.minecraftforge.oredict.OreDictionary.registerOre("blockLead", leadBlock);
        leadGlass = new com.sc.block.BlockLeadSC.Glass();
        GameRegistry.registerBlock(leadGlass, com.sc.block.ItemBlockLeadSC.class, "leadGlass");
        metalBlock = new com.sc.block.BlockMetalSC(0);
        GameRegistry.registerBlock(metalBlock, com.sc.block.BlockMetalSC.ItemMetalBlock.class, "metalBlock");
        metalBlock2 = new com.sc.block.BlockMetalSC(16);
        GameRegistry.registerBlock(metalBlock2, com.sc.block.BlockMetalSC.ItemMetalBlock.class, "metalBlock2");
        for (com.sc.util.Material m : com.sc.block.BlockMetalSC.METALS) {
            net.minecraftforge.oredict.OreDictionary.registerOre("block" + m.oreDictName, com.sc.block.BlockMetalSC.stackOf(m, 1));
            if (m == com.sc.util.Material.ALUMINIUM) {
                net.minecraftforge.oredict.OreDictionary.registerOre("blockAluminum", com.sc.block.BlockMetalSC.stackOf(m, 1));
            }
        }
        shower = new com.sc.block.BlockShowerSC();
        GameRegistry.registerBlock(shower, com.sc.block.ItemBlockShowerSC.class, "shower");
        GameRegistry.registerTileEntity(com.sc.tileentity.TileEntityShowerSC.class, "SiliconAge.shower");
        waterIntake = new com.sc.block.BlockWaterIntakeSC();
        GameRegistry.registerBlock(waterIntake, com.sc.block.ItemBlockWaterIntakeSC.class, "waterIntake");
        GameRegistry.registerTileEntity(com.sc.tileentity.TileEntityWaterIntakeSC.class, "SiliconAge.waterIntake");
        disposalTank = new com.sc.block.BlockDisposalSC();
        GameRegistry.registerBlock(disposalTank, com.sc.block.ItemBlockDisposalSC.class, "disposalTank");
        GameRegistry.registerTileEntity(com.sc.tileentity.TileEntityDisposalSC.class, "SiliconAge.disposalTank");
        heveaLog = new com.sc.block.BlockHeveaLogSC();
        GameRegistry.registerBlock(heveaLog, com.sc.block.ItemBlockHeveaSC.class, "heveaLog");
        heveaTap = new com.sc.block.BlockHeveaTapSC();
        GameRegistry.registerBlock(heveaTap, com.sc.block.ItemBlockHeveaSC.class, "heveaCut");
        heveaLeaves = new com.sc.block.BlockHeveaLeavesSC();
        GameRegistry.registerBlock(heveaLeaves, com.sc.block.ItemBlockHeveaSC.class, "heveaLeaves");
        heveaSapling = new com.sc.block.BlockHeveaSaplingSC();
        GameRegistry.registerBlock(heveaSapling, com.sc.block.ItemBlockHeveaSC.class, "heveaSapling");
        latexCup = new com.sc.block.BlockLatexCupSC();
        GameRegistry.registerBlock(latexCup, com.sc.block.ItemBlockHeveaSC.class, "latexCup");
        OreDictionary.registerOre("logWood", new ItemStack(heveaLog, 1, OreDictionary.WILDCARD_VALUE));
        OreDictionary.registerOre("treeLeaves", new ItemStack(heveaLeaves, 1, OreDictionary.WILDCARD_VALUE));
        OreDictionary.registerOre("treeSapling", new ItemStack(heveaSapling));
        net.minecraft.init.Blocks.fire.setFireInfo(heveaLog, 5, 5);
        net.minecraft.init.Blocks.fire.setFireInfo(heveaTap, 5, 5);
        net.minecraft.init.Blocks.fire.setFireInfo(heveaLeaves, 30, 60);
        factory = new com.sc.block.BlockFactorySC(com.sc.block.BlockFactorySC.ORES);
        GameRegistry.registerBlock(factory, com.sc.block.ItemBlockFactorySC.class, "factory");
        factoryAdv = new com.sc.block.BlockFactorySC(com.sc.block.BlockFactorySC.ORES_ADV);
        GameRegistry.registerBlock(factoryAdv, com.sc.block.ItemBlockFactorySC.class, "factoryAdv");
        factoryElec = new com.sc.block.BlockFactorySC(com.sc.block.BlockFactorySC.ELECTRONICS);
        GameRegistry.registerBlock(factoryElec, com.sc.block.ItemBlockFactorySC.class, "factoryElec");
        GameRegistry.registerTileEntity(com.sc.tileentity.TileEntityFactoryElecSC.class, "SiliconAge.factoryElec");
        factoryElecAdv = new com.sc.block.BlockFactorySC(com.sc.block.BlockFactorySC.ELECTRONICS_ADV);
        GameRegistry.registerBlock(factoryElecAdv, com.sc.block.ItemBlockFactorySC.class, "factoryElecAdv");
        GameRegistry.registerTileEntity(com.sc.tileentity.TileEntityFactoryElecAdvSC.class, "SiliconAge.factoryElecAdv");
        factoryChem = new com.sc.block.BlockFactorySC(com.sc.block.BlockFactorySC.CHEMISTRY);
        GameRegistry.registerBlock(factoryChem, com.sc.block.ItemBlockFactorySC.class, "factoryChem");
        GameRegistry.registerTileEntity(com.sc.tileentity.TileEntityFactoryChemSC.class, "SiliconAge.factoryChem");
        factoryChemAdv = new com.sc.block.BlockFactorySC(com.sc.block.BlockFactorySC.CHEMISTRY_ADV);
        GameRegistry.registerBlock(factoryChemAdv, com.sc.block.ItemBlockFactorySC.class, "factoryChemAdv");
        GameRegistry.registerTileEntity(com.sc.tileentity.TileEntityFactoryChemAdvSC.class, "SiliconAge.factoryChemAdv");
        GameRegistry.registerTileEntity(com.sc.tileentity.TileEntityFactorySC.class, "SiliconAge.factory");
        GameRegistry.registerTileEntity(com.sc.tileentity.TileEntityFactoryAdvSC.class, "SiliconAge.factoryAdv");
        GameRegistry.registerTileEntity(com.sc.tileentity.TileEntityFactoryPartSC.class, "SiliconAge.factoryPart");
        GameRegistry.registerTileEntity(com.sc.tileentity.TileEntityFactoryHatchSC.class, "SiliconAge.factoryHatch");
        GameRegistry.registerTileEntity(com.sc.tileentity.TileEntityFactorySocketSC.class, "SiliconAge.factorySocket");

        fieldGeneratorSC = new BlockFieldGeneratorSC();
        GameRegistry.registerBlock(fieldGeneratorSC, com.sc.block.ItemBlockFieldGeneratorSC.class, "fieldGeneratorSC");

        energyStorageSC = new com.sc.block.BlockEnergyStorageSC();
        GameRegistry.registerBlock(energyStorageSC, com.sc.block.ItemBlockEnergyStorageSC.class, "energyStorageSC");
        transformerSC = new com.sc.block.BlockTransformerSC();
        GameRegistry.registerBlock(transformerSC, com.sc.block.ItemBlockTransformerSC.class, "transformerSC");
        tankSC = new com.sc.block.BlockTankSC();
        GameRegistry.registerBlock(tankSC, com.sc.block.ItemBlockTankSC.class, "tankSC");
        // IC2-style charge pads: an energy storage with a pad on top
        chargePadSC = new com.sc.block.BlockChargePadSC();
        GameRegistry.registerBlock(chargePadSC, com.sc.block.ItemBlockEnergyStorageSC.class, "chargePadSC");
        armorStation = new com.sc.block.BlockArmorStationSC();
        GameRegistry.registerBlock(armorStation, com.sc.block.ItemBlockArmorStationSC.class, "armorStation");
        GameRegistry.registerTileEntity(com.sc.tileentity.TileEntityArmorStationSC.class, "SiliconAge.armorStation");
        livestock = new com.sc.block.BlockLivestockSC();
        GameRegistry.registerBlock(livestock, com.sc.block.ItemBlockLivestockSC.class, "livestock");
        GameRegistry.registerTileEntity(com.sc.tileentity.TileEntityLivestockSC.class, "SiliconAge.livestock");
        autofarm = new com.sc.block.BlockAutofarmSC();
        GameRegistry.registerBlock(autofarm, com.sc.block.ItemBlockAutofarmSC.class, "autofarm");
        GameRegistry.registerTileEntity(com.sc.tileentity.TileEntityAutofarmSC.class, "SiliconAge.autofarm");
        treeFarm = new com.sc.block.BlockTreeFarmSC();
        GameRegistry.registerBlock(treeFarm, com.sc.block.ItemBlockTreeFarmSC.class, "treefarm");
        GameRegistry.registerTileEntity(com.sc.tileentity.TileEntityTreeFarmSC.class, "SiliconAge.treefarm");
        // the helmet's krypton searchlight: an invisible light that goes out by itself (no item in any tab)
        lightSC = new com.sc.block.BlockLightSC();
        GameRegistry.registerBlock(lightSC, "lightSC");
        singularStation = new com.sc.block.BlockSingularStationSC();
        GameRegistry.registerBlock(singularStation, com.sc.block.ItemBlockSingularStationSC.class, "singularStation");
        GameRegistry.registerTileEntity(com.sc.tileentity.TileEntitySingularStationSC.class, "SiliconAge.singularStation");
        gravStabiliser = new com.sc.block.BlockGravStabiliserSC();
        GameRegistry.registerBlock(gravStabiliser, com.sc.block.ItemBlockGravStabiliserSC.class, "gravStabiliser");
        GameRegistry.registerTileEntity(com.sc.tileentity.TileEntityGravStabiliserSC.class, "SiliconAge.gravStabiliser");   // with its item: a world that knew the item refuses to load without it ("dangling"); hidden from creative

        bridge = new com.sc.block.BlockBridgeSC();
        GameRegistry.registerBlock(bridge, com.sc.block.ItemBlockBridgeSC.class, "bridge");
        bridgeVortex = new com.sc.block.BlockBridgeVortexSC();
        GameRegistry.registerBlock(bridgeVortex, "bridgeVortex");       // no item in any tab
        GameRegistry.registerTileEntity(com.sc.tileentity.TileEntityBridgeControllerSC.class, "SiliconAge.bridgeController");
        GameRegistry.registerTileEntity(com.sc.tileentity.TileEntityBridgeCapacitorSC.class, "SiliconAge.bridgeCapacitor");
        GameRegistry.registerTileEntity(com.sc.tileentity.TileEntityBridgeEnergyPortSC.class, "SiliconAge.bridgeEnergyPort");
        GameRegistry.registerTileEntity(com.sc.tileentity.TileEntityBridgeGasPortSC.class, "SiliconAge.bridgeGasPort");
        GameRegistry.registerTileEntity(com.sc.tileentity.TileEntityBridgeVortexSC.class, "SiliconAge.bridgeVortex");

        GameRegistry.registerTileEntity(TileEntityCableSC.class, "SiliconAge.cable");
        GameRegistry.registerTileEntity(TileEntityPipeSC.class, "SiliconAge.pipe");
        GameRegistry.registerTileEntity(TileEntityItemTubeSC.class, "SiliconAge.itemTube");
        GameRegistry.registerTileEntity(com.sc.tileentity.TileEntityConduitBundleSC.class, "SiliconAge.conduitBundle");
        GameRegistry.registerTileEntity(TileEntityMachineSC.class, "SiliconAge.machine");
        GameRegistry.registerTileEntity(TileEntityGeneratorSC.class, "SiliconAge.generator");
        GameRegistry.registerTileEntity(TileEntityFieldGeneratorSC.class, "SiliconAge.fieldGenerator");
        wirelessTx = new com.sc.block.BlockWirelessSC(com.sc.tileentity.TileEntityWirelessSC.TRANSMITTER);
        GameRegistry.registerBlock(wirelessTx, com.sc.block.ItemBlockWirelessSC.class, "wirelessTx");
        wirelessRx = new com.sc.block.BlockWirelessSC(com.sc.tileentity.TileEntityWirelessSC.RECEIVER);
        GameRegistry.registerBlock(wirelessRx, com.sc.block.ItemBlockWirelessSC.class, "wirelessRx");
        quantumTranslator = new com.sc.block.BlockWirelessSC(com.sc.tileentity.TileEntityWirelessSC.QUANTUM);
        GameRegistry.registerBlock(quantumTranslator, com.sc.block.ItemBlockWirelessSC.class, "quantumTranslator");
        GameRegistry.registerTileEntity(com.sc.tileentity.TileEntityWirelessSC.class, "SiliconAge.wireless");
        GameRegistry.registerTileEntity(com.sc.tileentity.TileEntityEnergyStorageSC.class, "SiliconAge.energyStorage");
        GameRegistry.registerTileEntity(com.sc.tileentity.TileEntityTransformerSC.class, "SiliconAge.transformer");
        GameRegistry.registerTileEntity(com.sc.tileentity.TileEntityTankSC.class, "SiliconAge.tank");
        GameRegistry.registerTileEntity(com.sc.tileentity.TileEntityChargePadSC.class, "SiliconAge.chargePad");
        GameRegistry.registerTileEntity(com.sc.tileentity.TileEntityQuarrySC.class, "SiliconAge.quarry");
        // the Energy Converter (appended): always registered; its tile class speaks RF only when the RF API is there,
        // under one tile id either way (a world keeps its converters with or without the API)
        energyConverter = new com.sc.block.BlockEnergyConverterSC();
        GameRegistry.registerBlock(energyConverter, com.sc.block.ItemBlockEnergyConverterSC.class, "energyConverter");
        GameRegistry.registerTileEntity(com.sc.tileentity.TileEntityEnergyConverterSC.tileClass(),
                com.sc.tileentity.TileEntityEnergyConverterSC.TILE_ID);
        // Подложка (Si-14): its rock, ores and druses (appended; package W, docs/plan-substrate-tech.md §3.4)
        com.sc.dim.SubstrateBlocksSC.init();
        // Подложка Ф2: the settlement core, the showcase machines, the dock (appended; docs/plan-substrate-tech-f2.md §2.2)
        com.sc.settle.SettlementBlocksSC.init();
        // Подложка Ф3: the ruins' blocks (appended; docs/plan-substrate-tech-f3.md §2.2)
        com.sc.ruin.RuinBlocksSC.init();
        // Подложка Ф4: the new biomes' glass, flora and vents (package W), the camps' blocks (package C) - appended, docs/plan-substrate-tech-f4.md §2.2
        com.sc.dim.SubstrateWildBlocksSC.init();
        com.sc.ruin.CampBlocksSC.init();
        com.sc.arena.ArenaBlocksSC.init();              // Подложка Ф5: the Breakdown Epicentre's blocks and its Console
        com.sc.embassy.EmbassyBlocksSC.init();          // Подложка Ф6: the Great Ring's core (its tile)
        IdeaBlocksSC.init();                            // 2026-10-26 (docs/plan-ideas-2026-10-26.md): the Relay, the Data Port, the Energy Bank
        replicator = new com.sc.block.BlockReplicatorSC();
        GameRegistry.registerBlock(replicator, com.sc.block.ItemBlockReplicatorSC.class, "replicator");
        GameRegistry.registerTileEntity(com.sc.tileentity.TileEntityReplicatorSC.class, "SiliconAge.replicator");

        registerOreDict();
    }

    // Step 3 (§11): OreDict entries for the raw ore blocks themselves - under their minerals' names
    // ("oreChalcopyrite", "oreCassiterite"...), not "oreCopper": a copper ore of the mod is chalcopyrite,
    // with its own by-products. Other mods' "oreCopper", "oreTin"... are crushed by
    // ModRecipesOreProcessing.registerForeignOres (МШ-7, audit 2026-10-20). Independent of whether that
    // ore also has a generic crushedOre/dust/ingot chain - Halite/Magnesite/Quartzite are chain-exceptions
    // (§11.2) but are still ores, so they're registered here too.
    // Step 4 (§12.5): wireX/pipeX/tubeItemPneumatic OreDict entries for cables and pipes.
    private static void registerOreDict() {
        for (OreEntry ore : OreEntry.values()) {
            ItemStack stack = new ItemStack(oreSC, 1, ore.meta());
            OreDictionary.registerOre("ore" + capitalize(ore.oreName), stack);
        }
        for (CableType type : CableType.values()) {
            OreDictionary.registerOre(type.oreDictName, new ItemStack(cableSC, 1, type.ordinal()));
        }
        for (PipeType type : PipeType.values()) {
            OreDictionary.registerOre(type.textureName, new ItemStack(pipeSC, 1, type.ordinal()));
        }
        OreDictionary.registerOre("tubeItemPneumatic", new ItemStack(tubeItemPneumatic));
    }

    private static String capitalize(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
