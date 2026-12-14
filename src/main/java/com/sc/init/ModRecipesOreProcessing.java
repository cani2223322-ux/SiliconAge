package com.sc.init;

import com.sc.machine.MachineRecipe;
import com.sc.machine.MachineType;
import com.sc.machine.RecipeRegistry;
import com.sc.util.Material;
import com.sc.util.OreEntry;

import cpw.mods.fml.common.registry.GameRegistry;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

/**
 * The generic ore pipeline from §4 / §11.1-§11.4, which nothing had ever registered: the mod
 * generated 16 ores in the world and had crushedOre/purifiedCrushedOre/dust/dustTiny/ingot items
 * for them, but not one recipe connecting any of it. Every metal ingot in the mod was therefore
 * unobtainable, which in turn blocked practically every component, machine and cable recipe -
 * Ore Washer and Centrifuge existed purely as empty blocks for the same reason.
 *
 * Ore -> Crusher -> crushedOre x2 -> [Ore Washer + water -> purifiedCrushedOre (+ a chanced extra
 * dust)] -> Centrifuge -> dust (+ §11.2's chanced by-product, + a chanced second dust) -> Furnace -> ingot.
 *
 * TODO(§4): several metals are specified with much longer real-chemistry routes - Ti via
 * TiCl4/Kroll, W via WO3 + H2 reduction, Ge via a Zone Refiner, Al via Chem Reactor + Calciner.
 * Those intermediate machines don't exist in the mod (no Calciner, no Zone Refiner, no
 * H2-Reduction Chamber), so each of them is collapsed onto the generic pipeline here. §11.2
 * explicitly notes that these paths are "сложный многостадийный путь (§4), но без развилки
 * продукта" - the product is never ambiguous, only the number of steps, so collapsing them
 * costs flavour rather than correctness.
 */
public final class ModRecipesOreProcessing {

    private static final int CRUSHER_TICKS = 200;
    private static final int WASHER_TICKS = 150;
    private static final int CENTRIFUGE_TICKS = 250;
    private static final int WASH_WATER_MB = 1000;
    /**
     * РЦ-5, IC2-style: the washer's chance of a whole extra dust of the main metal (the main metals
     * have no tiny dust form), and the centrifuge's of a second one. A block through the whole chain
     * then gives ~2.5 ingots (2.2 where there is no washing step) instead of the crusher's flat 2.
     */
    private static final float WASH_BONUS = 0.15f;
    private static final float CENTRIFUGE_BONUS = 0.10f;

    private ModRecipesOreProcessing() {
    }

    /**
     * §11.2's table: which metal an ore yields, and what trace comes out with it. Halite,
     * Magnesite and Quartzite are deliberately absent - §11.2 calls them exceptions that go
     * straight to a specific machine instead of through this pipeline (registerMagnesium).
     */
    private enum OreYield {
        CHALCOPYRITE(OreEntry.CHALCOPYRITE, Material.COPPER),
        CASSITERITE(OreEntry.CASSITERITE, Material.TIN),
        GALENA(OreEntry.GALENA, Material.LEAD, Material.SILVER, 0.33f),
        // 2026-12-14 (the user's word): gallium and indium as whole dusts, 35% and 30% a centrifuge run (was tiny piles at 6% and 4%)
        SPHALERITE(OreEntry.SPHALERITE, Material.ZINC, Material.GALLIUM, 0.35f, Material.INDIUM, 0.30f),
        BAUXITE(OreEntry.BAUXITE, Material.ALUMINIUM),
        ILMENITE(OreEntry.ILMENITE, Material.TITANIUM),
        WOLFRAMITE(OreEntry.WOLFRAMITE, Material.TUNGSTEN),
        ARGYRODITE(OreEntry.ARGYRODITE, Material.GERMANIUM),
        // 2026-12-02: niobium as a whole dust, 90% a centrifuge run (was a tiny pile at 15% - some 30 ores an ingot); tantalite
        // is its only ore, and Nb3Sn coils and NbTi cables take a lot of it
        TANTALITE(OreEntry.TANTALITE, Material.TANTALUM, Material.NIOBIUM, 0.90f),
        // 2026-12-05 (the user's word): hafnium as a whole dust, 85% a centrifuge run (was a tiny pile at 2% - some 450 ores an ingot)
        BADDELEYITE(OreEntry.BADDELEYITE, Material.ZIRCONIUM, Material.HAFNIUM, 0.85f),
        // Sperrylite is PtAs2 - arsenic is its majority element, so it comes out every time. This
        // is the mod's only arsenic entry point: §18.1's AsH3 -> As decomposition and the AsH3
        // synthesis in ModRecipesComponents otherwise just feed each other in a closed loop.
        SPERRYLITE(OreEntry.SPERRYLITE, Material.PLATINUM, Material.PALLADIUM, 0.50f, Material.ARSENIC, 1.0f),
        MONAZITE(OreEntry.MONAZITE, Material.NEODYMIUM, Material.CERIUM, 0.70f, Material.LANTHANUM, 0.50f),
        SPODUMENE(OreEntry.SPODUMENE, Material.LITHIUM);

        /**
         * The trace that comes out as a whole dust here, though it has a tiny one (niobium out of tantalite, hafnium out of
         * baddeleyite, 2026-12-14 both gallium and indium out of sphalerite).
         */
        static boolean wholeTrace(OreYield yield, Material trace) {
            return yield == TANTALITE && trace == Material.NIOBIUM || yield == BADDELEYITE && trace == Material.HAFNIUM
                    || yield == SPHALERITE && (trace == Material.GALLIUM || trace == Material.INDIUM);
        }

        /**
         * The chance of the first trace in the Ore Washer. 2026-12-14: sphalerite's gallium comes out of the washer at a flat
         * 15% (the user's number) - its 35% centrifuge chance halved would be nearly a fifth; every other ore keeps the
         * old "half of its centrifuge chance" rule.
         */
        static float washTraceChance(OreYield yield) {
            if (yield == SPHALERITE) {
                return 0.15f;
            }
            return yield.chances[0] / 2f;
        }

        final OreEntry ore;
        final Material main;
        final Material[] traces;
        final float[] chances;

        OreYield(OreEntry ore, Material main) {
            this(ore, main, new Material[0], new float[0]);
        }

        OreYield(OreEntry ore, Material main, Material trace, float chance) {
            this(ore, main, new Material[]{trace}, new float[]{chance});
        }

        OreYield(OreEntry ore, Material main, Material t1, float c1, Material t2, float c2) {
            this(ore, main, new Material[]{t1, t2}, new float[]{c1, c2});
        }

        OreYield(OreEntry ore, Material main, Material[] traces, float[] chances) {
            this.ore = ore;
            this.main = main;
            this.traces = traces;
            this.chances = chances;
        }
    }

    public static void init() {
        for (OreYield yield : OreYield.values()) {
            registerOreChain(yield);
        }
        registerTinyDustCompacting();
        registerBootstrapSmelting();
        registerDustSmelting();
        registerIngotCrushing();
        registerCarbonAndCoke();
        registerSteel();
        registerAluminium();
        registerMagnesium();
        registerTitanium();
        registerVanillaOres();
        registerByproductUses();
    }

    /**
     * РЦ-1: consumers for the chain's by-products that nothing else used. Germanium: IR optics (two
     * lenses from one ingot) and an IR detector (a sensor without the focus lens' diamond). Indium:
     * the ITO coat of a GaAs panel (one wafer less). Zinc: galvanised steel pipe (6 pipes instead of 4).
     * Palladium: the refinery's polymer catalyst, as platinum. Cerium / lanthanum: a cracking
     * catalyst - more diesel from the same crude.
     */
    private static void registerByproductUses() {
        ItemStack ge = ModItems.ingot.stackOf(Material.GERMANIUM);
        ItemStack lens = new ItemStack(ModItems.component("lens"));
        OreRecipes.shapeless(new ItemStack(ModItems.component("lens"), 2), Blocks.glass, Blocks.glass, ge);
        OreRecipes.shapeless(new ItemStack(ModItems.component("sensor")),
                ModItems.siliconMaterial.stackOf(com.sc.util.SiliconMaterial.DIE), lens, ge);
        ItemStack wafer = ModItems.siliconMaterial.stackOf(com.sc.util.SiliconMaterial.GAAS_WAFER);
        OreRecipes.shapeless(ModBlocks.generatorStack(com.sc.energy.GeneratorType.SOLAR_GAAS, 1),
                wafer, wafer, wafer, ModItems.ingot.stackOf(Material.INDIUM), new ItemStack(ModItems.component("tiFrame")),
                new ItemStack(ModBlocks.cableSC, 1, com.sc.energy.CableType.TUNGSTEN.ordinal()));
        ItemStack steel = ModItems.ingot.stackOf(Material.STEEL);
        OreRecipes.shaped(new ItemStack(ModBlocks.pipeSC, ModRecipesCrafting.GALVANISED_PIPES, com.sc.util.PipeType.STEEL.ordinal()), " X ", "XZX", " X ",
                'X', steel, 'Z', ModItems.ingot.stackOf(Material.ZINC));
        RecipeRegistry.register(new MachineRecipe(MachineType.REFINERY,
                new ItemStack[]{ModItems.dust.stackOf(Material.PALLADIUM)}, new FluidStack(ModFluids.crudeOil, 1000), null,
                new ItemStack[]{new ItemStack(ModItems.component("polymerPlate"), 2), new ItemStack(ModItems.component("ptfeSheet"), 2)},
                new FluidStack(ModFluids.photoresist, 500), null,
                500, 0f));
        for (Material m : new Material[]{Material.CERIUM, Material.LANTHANUM}) {
            RecipeRegistry.register(new MachineRecipe(MachineType.REFINERY,
                    new ItemStack[]{ModItems.dust.stackOf(m)}, new FluidStack(ModFluids.crudeOil, 1000), null,
                    new ItemStack[]{new ItemStack(ModItems.rubber, 3)}, new FluidStack(ModFluids.diesel, 800), null,
                    500, 0f));
        }
    }

    /**
     * Vanilla ores in the mod's machines. Iron and gold take the full pipeline (2 ingots per ore
     * instead of the furnace's 1; gold carries a little silver); the gem ores are crushed straight
     * to their drop with a bonus roll. The quarry's crushing/washing/centrifuge modules pick these
     * up on their own, since they just run the machines' recipes.
     */
    private static void registerVanillaOres() {
        Object[][] metals = {
                {new ItemStack(Blocks.iron_ore), Material.IRON, new ItemStack(Items.iron_ingot), null, 0f},
                {new ItemStack(Blocks.gold_ore), Material.GOLD, new ItemStack(Items.gold_ingot), Material.SILVER, 0.10f},
        };
        for (Object[] m : metals) {
            Material metal = (Material) m[1];
            ItemStack ingot = (ItemStack) m[2];
            ItemStack[] traces = m[3] == null ? new ItemStack[0] : new ItemStack[]{ModItems.dustTiny.stackOf((Material) m[3])};
            float[] chances = m[3] == null ? new float[0] : new float[]{(Float) m[4]};
            RecipeRegistry.register(new MachineRecipe(MachineType.CRUSHER,
                    new ItemStack[]{(ItemStack) m[0]}, null, null,
                    new ItemStack[]{stack(ModItems.crushedOre, metal, 2)}, null, null,
                    CRUSHER_TICKS, 0f));
            RecipeRegistry.register(new MachineRecipe(MachineType.ORE_WASHER,
                    new ItemStack[]{stack(ModItems.crushedOre, metal, 1)},
                    new FluidStack(FluidRegistry.WATER, WASH_WATER_MB), null,
                    new ItemStack[]{stack(ModItems.purifiedCrushedOre, metal, 1)}, null, null,
                    WASHER_TICKS, 0f, new ItemStack[]{ModItems.dust.stackOf(metal)}, new float[]{WASH_BONUS}));
            RecipeRegistry.register(new MachineRecipe(MachineType.CENTRIFUGE,
                    new ItemStack[]{stack(ModItems.purifiedCrushedOre, metal, 1)}, null, null,
                    new ItemStack[]{ModItems.dust.stackOf(metal)}, null, null,
                    CENTRIFUGE_TICKS, 0f, withBonus(traces, ModItems.dust.stackOf(metal)), withBonus(chances, CENTRIFUGE_BONUS)));
            GameRegistry.addSmelting(ModItems.crushedOre.stackOf(metal), ingot.copy(), 0.3F);
            GameRegistry.addSmelting(ModItems.purifiedCrushedOre.stackOf(metal), ingot.copy(), 0.3F);
            GameRegistry.addSmelting(ModItems.dust.stackOf(metal), ingot.copy(), 0.3F);
        }

        // Gem ores: the ore's own drop, a little more than a pickaxe gets without Fortune.
        gemOre(new ItemStack(Blocks.coal_ore), new ItemStack(Items.coal, 2), ModItems.dust.stackOf(Material.CARBON), 0.15f);
        gemOre(new ItemStack(Blocks.redstone_ore), new ItemStack(Items.redstone, 6), new ItemStack(Items.redstone, 2), 0.25f);
        gemOre(new ItemStack(Blocks.lapis_ore), new ItemStack(Items.dye, 8, 4), new ItemStack(Items.dye, 2, 4), 0.25f);
        gemOre(new ItemStack(Blocks.quartz_ore), new ItemStack(Items.quartz, 2), new ItemStack(Items.quartz, 1), 0.25f);
        gemOre(new ItemStack(Blocks.diamond_ore), new ItemStack(Items.diamond, 1), new ItemStack(Items.diamond, 1), 0.25f);
        gemOre(new ItemStack(Blocks.emerald_ore), new ItemStack(Items.emerald, 1), new ItemStack(Items.emerald, 1), 0.25f);

        // Nether quartz is SiO2 too: a second, poorer way into the silicon chain (quartzite ore gives 2 sand).
        // With AE2 the Crusher grinds a quartz to AE2's nether quartz dust and two dusts to the sand (compat.Ae2CompatSC).
        if (!com.sc.compat.Ae2CompatSC.present()) {
            RecipeRegistry.register(new MachineRecipe(MachineType.CRUSHER,
                    new ItemStack[]{new ItemStack(Items.quartz, 2)}, null, null,
                    new ItemStack[]{ModItems.siliconMaterial.stackOf(com.sc.util.SiliconMaterial.SILICA_SAND)}, null, null,
                    CRUSHER_TICKS, 0f));
        }
        // Diamond grit for the diamond wire and blade (ModRecipesMachineBlocks).
        RecipeRegistry.register(new MachineRecipe(MachineType.CRUSHER,
                new ItemStack[]{new ItemStack(Items.diamond)}, null, null,
                new ItemStack[]{ModItems.dust.stackOf(Material.DIAMOND)}, null, null,
                CRUSHER_TICKS, 0f));
        // Steel straight from iron dust, skipping the ingot.
        RecipeRegistry.register(new MachineRecipe(MachineType.BLAST_FURNACE,
                new ItemStack[]{ModItems.dust.stackOf(Material.IRON), ModItems.dust.stackOf(Material.CARBON)}, null, null,
                new ItemStack[]{ModItems.ingot.stackOf(Material.STEEL)}, null, null,
                200, 0.02f));
    }

    private static void gemOre(ItemStack ore, ItemStack drop, ItemStack bonus, float chance) {
        RecipeRegistry.register(new MachineRecipe(MachineType.CRUSHER,
                new ItemStack[]{ore}, null, null,
                new ItemStack[]{drop}, null, null,
                CRUSHER_TICKS, 0f, new ItemStack[]{bonus}, new float[]{chance}));
    }

    /**
     * §11.1's IC2-style convention: 9 tiny dusts make one full dust. Without it every metal that
     * only ever arrives as a Centrifuge trace - Ag, Ga, In, Nb, Hf - is a dead end, since the
     * smelting step works on full dusts. Those five are exactly the metals the Silver Cable,
     * GaAs wafers and Nb3Sn superconductor recipes need.
     */
    private static void registerTinyDustCompacting() {
        for (Material material : Material.values()) {
            if (!material.hasTinyDust || !material.hasDust) {
                continue;
            }
            ItemStack tiny = ModItems.dustTiny.stackOf(material);
            Object[] nine = new Object[9];
            for (int i = 0; i < nine.length; i++) {
                nine[i] = tiny.copy();
            }
            OreRecipes.shapeless(ModItems.dust.stackOf(material), nine);
            // and back: our dust (e.g. from another mod's ore in the crusher) splits into 9 tiny ones for the blue
            // rubber and the like. The exact item, not "dustSilver": one shared ore name alone would be other mods' grid.
            ItemStack nineTiny = tiny.copy();
            nineTiny.stackSize = 9;
            GameRegistry.addShapelessRecipe(nineTiny, ModItems.dust.stackOf(material));
        }
    }

    private static void registerOreChain(OreYield yield) {
        ItemStack oreBlock = new ItemStack(ModBlocks.oreSC, 1, yield.ore.meta());
        ItemStack crushed = stack(ModItems.crushedOre, yield.main, 2);

        RecipeRegistry.register(new MachineRecipe(MachineType.CRUSHER,
                new ItemStack[]{oreBlock}, null, null,
                new ItemStack[]{crushed}, null, null,
                CRUSHER_TICKS, 0f));

        // §4 only names an Ore Washer step for some metals; Material.hasPurifiedCrushedOre
        // already encodes exactly that list, so it decides whether the chain has three stages.
        ItemStack centrifugeInput = stack(ModItems.crushedOre, yield.main, 1);
        if (yield.main.hasPurifiedCrushedOre) {
            ItemStack purified = stack(ModItems.purifiedCrushedOre, yield.main, 1);
            // РЦ-5: a chance of an extra main dust, and now and then the first trace (at half its centrifuge chance,
            // see OreYield.washTraceChance - sphalerite's gallium is the fixed 15% exception)
            ItemStack[] wash = {ModItems.dust.stackOf(yield.main)};
            float[] washChance = {WASH_BONUS};
            if (yield.traces.length > 0) {
                Material trace = yield.traces[0];
                wash = withBonus(wash, stack(trace.hasTinyDust && !OreYield.wholeTrace(yield, trace) ? ModItems.dustTiny : ModItems.dust, trace, 1));
                washChance = withBonus(washChance, OreYield.washTraceChance(yield));
            }
            RecipeRegistry.register(new MachineRecipe(MachineType.ORE_WASHER,
                    new ItemStack[]{stack(ModItems.crushedOre, yield.main, 1)},
                    new FluidStack(FluidRegistry.WATER, WASH_WATER_MB), null,
                    new ItemStack[]{purified}, null, null,
                    WASHER_TICKS, 0f, wash, washChance));
            centrifugeInput = stack(ModItems.purifiedCrushedOre, yield.main, 1);
        }

        ItemStack[] traces = new ItemStack[yield.traces.length];
        for (int i = 0; i < traces.length; i++) {
            Material trace = yield.traces[i];
            // §11.2: Ag comes out as a tiny dust, Pd/Ce/La (and As) at full size - exactly what Material.hasTinyDust
            // encodes; Ga/In/Nb/Hf are promoted to whole dusts by OreYield.wholeTrace (2026-12-14 for Ga and In).
            traces[i] = stack(trace.hasTinyDust && !OreYield.wholeTrace(yield, trace) ? ModItems.dustTiny : ModItems.dust, trace, 1);
        }

        RecipeRegistry.register(new MachineRecipe(MachineType.CENTRIFUGE,
                new ItemStack[]{centrifugeInput}, null, null,
                new ItemStack[]{stack(ModItems.dust, yield.main, 1)}, null, null,
                CENTRIFUGE_TICKS, 0f, withBonus(traces, stack(ModItems.dust, yield.main, 1)), withBonus(yield.chances, CENTRIFUGE_BONUS)));
    }

    private static ItemStack[] withBonus(ItemStack[] in, ItemStack extra) {
        ItemStack[] out = new ItemStack[in.length + 1];
        System.arraycopy(in, 0, out, 0, in.length);
        out[in.length] = extra;
        return out;
    }

    private static float[] withBonus(float[] in, float extra) {
        float[] out = new float[in.length + 1];
        System.arraycopy(in, 0, out, 0, in.length);
        out[in.length] = extra;
        return out;
    }

    /**
     * The mod's way in without IC2. Every generator needs copper cable, copper needs the Crusher,
     * and the Crusher needs power - so without a furnace route for a couple of simple ores a new
     * world could never build its first machine. Copper, tin and lead (the three §11.2 lists as
     * single-component ores) smelt straight from the ore block 1:1, IC2-style; crushing first
     * then smelting the crushed or washed ore gives 2:1, which is the Crusher's reward. Every
     * other metal still needs the full pipeline.
     */
    private static void registerBootstrapSmelting() {
        Object[][] simple = {
                {OreEntry.CHALCOPYRITE, Material.COPPER},
                {OreEntry.CASSITERITE, Material.TIN},
                {OreEntry.GALENA, Material.LEAD},
        };
        for (Object[] pair : simple) {
            OreEntry ore = (OreEntry) pair[0];
            Material metal = (Material) pair[1];
            ItemStack ingot = ModItems.ingot.stackOf(metal);
            GameRegistry.addSmelting(new ItemStack(ModBlocks.oreSC, 1, ore.meta()), ingot.copy(), 0.7F);
            GameRegistry.addSmelting(ModItems.crushedOre.stackOf(metal), ingot.copy(), 0.3F);
            if (metal.hasPurifiedCrushedOre) {
                GameRegistry.addSmelting(ModItems.purifiedCrushedOre.stackOf(metal), ingot.copy(), 0.3F);
            }
        }
    }

    /** §11.1's last stage: a metal dust smelts to its ingot in a plain furnace. */
    private static void registerDustSmelting() {
        for (Material material : Material.values()) {
            if (!material.hasIngot || !material.hasDust) {
                continue;
            }
            // Aluminium's "dust" is Al2O3 (§11.5), Magnesium's is MgO, Steel is an alloy (§11.3),
            // and Titanium only comes out of the Kroll process (§4) - all below.
            if (material == Material.ALUMINIUM || material == Material.STEEL
                    || material == Material.MAGNESIUM || material == Material.TITANIUM) {
                continue;
            }
            GameRegistry.addSmelting(ModItems.dust.stackOf(material), ModItems.ingot.stackOf(material), 0.3F);
        }
    }

    /**
     * 2026-12-01: an ingot back to its dust in the Crusher, 1 to 1 - the dust smelts back to the same ingot, so nothing
     * multiplies. Any mod's ingot fits (machine recipes match the shared ore name, ingotSilver...): another mod's silver
     * ingot becomes our dust and then our tiny piles. Not for the metals whose dust is no metal powder or doesn't smelt
     * back (aluminium - Al2O3, magnesium - MgO, steel, titanium), as registerDustSmelting.
     */
    private static void registerIngotCrushing() {
        for (Material material : Material.values()) {
            if (!material.hasIngot || !material.hasDust || material == Material.ALUMINIUM || material == Material.STEEL
                    || material == Material.MAGNESIUM || material == Material.TITANIUM) {
                continue;
            }
            ItemStack ingot = ModItems.ingot.stackOf(material);
            if (ingot == null) {
                continue;
            }
            ingotToDust(ingot, ModItems.dust.stackOf(material));
        }
        ingotToDust(new ItemStack(Items.iron_ingot), ModItems.dust.stackOf(Material.IRON));
        ingotToDust(new ItemStack(Items.gold_ingot), ModItems.dust.stackOf(Material.GOLD));
    }

    private static void ingotToDust(ItemStack ingot, ItemStack dust) {
        if (dust == null || RecipeRegistry.findMatch(MachineType.CRUSHER, new ItemStack[]{ingot}, null, null) != null) {
            return;
        }
        RecipeRegistry.register(new MachineRecipe(MachineType.CRUSHER, new ItemStack[]{ingot}, null, null,
                new ItemStack[]{dust}, null, null, CRUSHER_TICKS, 0f));
    }

    /** §11.4: vanilla Coal/Charcoal -> Crusher -> dustCarbon + 10% dustTinyAsh. §17: Coal -> Kiln -> Coke. */
    private static void registerCarbonAndCoke() {
        ItemStack[] ash = {ModItems.dustTiny.stackOf(Material.ASH)};
        float[] ashChance = {0.10f};
        for (ItemStack fuel : new ItemStack[]{new ItemStack(Items.coal, 1, 0), new ItemStack(Items.coal, 1, 1)}) {
            RecipeRegistry.register(new MachineRecipe(MachineType.CRUSHER,
                    new ItemStack[]{fuel}, null, null,
                    new ItemStack[]{ModItems.dust.stackOf(Material.CARBON)}, null, null,
                    CRUSHER_TICKS, 0f, ash, ashChance));
        }
        RecipeRegistry.register(new MachineRecipe(MachineType.KILN,
                new ItemStack[]{new ItemStack(Items.coal, 1, 0)}, null, null,
                new ItemStack[]{new ItemStack(ModItems.coke)}, null, null,
                150, 0f));
    }

    /** §11.3: ingotIron + dustCarbon -> Blast Furnace -> ingotSteel, 200 ticks, 2% defect. */
    private static void registerSteel() {
        RecipeRegistry.register(new MachineRecipe(MachineType.BLAST_FURNACE,
                new ItemStack[]{new ItemStack(Items.iron_ingot), ModItems.dust.stackOf(Material.CARBON)}, null, null,
                new ItemStack[]{ModItems.ingot.stackOf(Material.STEEL)}, null, null,
                200, 0.02f));
    }

    /**
     * §11.5: Al2O3 powder is reduced to aluminium in an electrolyzer, not a furnace. The doc
     * doesn't say WHICH electrolyzer and the mod only has the Chlor-Alkali one, so that block
     * does double duty here (and for §4's MgO -> Mg, see registerMagnesium).
     */
    private static void registerAluminium() {
        RecipeRegistry.register(new MachineRecipe(MachineType.CHLOR_ALKALI_ELECTROLYZER,
                new ItemStack[]{ModItems.dust.stackOf(Material.ALUMINIUM)}, null, null,
                new ItemStack[]{ModItems.ingot.stackOf(Material.ALUMINIUM)}, null, null,
                300, 0f));
        // 2026-12-09: an aluminium ingot (any mod's - ingotAluminum) burnt in the Kiln to Al2O3 powder, 1 to 1 - the electrolyzer
        // makes the one ingot back, so nothing multiplies; the powder for ceramics with no bauxite around
        RecipeRegistry.register(new MachineRecipe(MachineType.KILN,
                new ItemStack[]{ModItems.ingot.stackOf(Material.ALUMINIUM)}, null, null,
                new ItemStack[]{ModItems.dust.stackOf(Material.ALUMINIUM)}, null, null,
                200, 0f));
    }

    /**
     * §4: Magnesite (MgCO3) -> Crusher -> Kiln, calcined to MgO (CO2 driven off) -> electrolysis
     * of the melt -> Mg (the oxygen is vented: collecting it in the cell's shared output tank A
     * blocked its brine/halite recipes). The electrolysis runs in the Chlor-Alkali cell, like
     * aluminium's (the mod has one electrolyser). The magnesite ore used to have no recipe at all.
     */
    private static void registerMagnesium() {
        ItemStack magnesite = new ItemStack(ModBlocks.oreSC, 1, com.sc.util.OreEntry.MAGNESITE.meta());
        RecipeRegistry.register(new MachineRecipe(MachineType.CRUSHER,
                new ItemStack[]{magnesite}, null, null,
                new ItemStack[]{stack(ModItems.crushedOre, Material.MAGNESIUM, 2)}, null, null,
                CRUSHER_TICKS, 0f));
        RecipeRegistry.register(new MachineRecipe(MachineType.KILN,
                new ItemStack[]{stack(ModItems.crushedOre, Material.MAGNESIUM, 1)}, null, null,
                new ItemStack[]{ModItems.dust.stackOf(Material.MAGNESIUM)}, null, null,
                200, 0f));
        RecipeRegistry.register(new MachineRecipe(MachineType.CHLOR_ALKALI_ELECTROLYZER,
                new ItemStack[]{ModItems.dust.stackOf(Material.MAGNESIUM)}, null, null,
                new ItemStack[]{ModItems.ingot.stackOf(Material.MAGNESIUM)}, null, null,
                300, 0f));
    }

    /**
     * §4's Kroll route: Ilmenite concentrate (the Centrifuge's titanium dust) + carbon, chlorinated
     * in the Chem Reactor -> TiCl4; TiCl4 reduced by molten magnesium in the Blast Furnace ->
     * titanium (the MgCl2 by-product isn't modelled - returning its chlorine as a fluid filled
     * the furnace's output tank and stalled it after 16 ingots). Titanium dust used to smelt
     * straight to ingots in a plain furnace, skipping all of this.
     */
    private static void registerTitanium() {
        RecipeRegistry.register(new MachineRecipe(MachineType.CHEM_REACTOR,
                new ItemStack[]{ModItems.dust.stackOf(Material.TITANIUM), ModItems.dust.stackOf(Material.CARBON)},
                new FluidStack(ModFluids.chlorine, 500), null,
                new ItemStack[0], new FluidStack(ModFluids.ticl4, 500), null,
                200, 0f));
        RecipeRegistry.register(new MachineRecipe(MachineType.BLAST_FURNACE,
                new ItemStack[]{ModItems.ingot.stackOf(Material.MAGNESIUM)},     // 2026-12-04, easier: was 2 magnesium -> 1 titanium
                new FluidStack(ModFluids.ticl4, 500), null,
                new ItemStack[]{stack(ModItems.ingot, Material.TITANIUM, 2)}, null, null,
                300, 0.02f));
    }

    /**
     * МШ-7 (audit 2026-10-20): other mods' ores from the ore dictionary - "ore" + the material's name (oreCopper, oreTin, oreLead,
     * oreZinc, oreTitanium, oreTungsten, orePlatinum, oreLithium...; for aluminium also oreAluminum and oreBauxite) of every
     * material the mod has crushed ore for - crush into 2 crushed ores, no by-products; oreSilver into 2 silver dusts. This mod's own ores (named after their
     * minerals) and stacks the crusher already knows (vanilla iron / gold, a name registered twice) are left alone. From
     * SCMod.postInit: every mod has registered its ores by then.
     * @return how many recipes were added
     */
    public static int registerForeignOres() {
        int added = 0;
        for (Material m : Material.values()) {
            if (!m.hasCrushedOre) {
                continue;
            }
            java.util.List<String> names = new java.util.ArrayList<String>();
            names.add("ore" + m.oreDictName);
            if (m == Material.ALUMINIUM) {
                names.add("oreAluminum");
                names.add("oreBauxite");
            }
            for (String name : names) {
                for (ItemStack ore : net.minecraftforge.oredict.OreDictionary.getOres(name)) {
                    if (ore == null || ore.getItem() == null || isOwn(ore)) {
                        continue;
                    }
                    ItemStack one = ore.copy();
                    one.stackSize = 1;
                    if (RecipeRegistry.findMatch(MachineType.CRUSHER, new ItemStack[]{one}, null, null) != null) {
                        continue;                       // vanilla iron / gold, or the same block under a second name
                    }
                    RecipeRegistry.register(new MachineRecipe(MachineType.CRUSHER, new ItemStack[]{one}, null, null,
                            new ItemStack[]{stack(ModItems.crushedOre, m, 2)}, null, null, CRUSHER_TICKS, 0f));
                    added++;
                }
            }
        }
        // Silver has no crushed ore here (galena's by-product), so another mod's oreSilver goes straight to 2 dusts.
        for (ItemStack ore : net.minecraftforge.oredict.OreDictionary.getOres("oreSilver")) {
            if (ore == null || ore.getItem() == null || isOwn(ore)) {
                continue;
            }
            ItemStack one = ore.copy();
            one.stackSize = 1;
            if (RecipeRegistry.findMatch(MachineType.CRUSHER, new ItemStack[]{one}, null, null) != null) {
                continue;
            }
            RecipeRegistry.register(new MachineRecipe(MachineType.CRUSHER, new ItemStack[]{one}, null, null,
                    new ItemStack[]{stack(ModItems.dust, Material.SILVER, 2)}, null, null, CRUSHER_TICKS, 0f));
            added++;
        }
        return added;
    }

    /** МШ-7: a block or item of this mod (its ores have their own recipes). */
    private static boolean isOwn(ItemStack s) {
        if (net.minecraft.block.Block.getBlockFromItem(s.getItem()) == ModBlocks.oreSC) {
            return true;
        }
        cpw.mods.fml.common.registry.GameRegistry.UniqueIdentifier id;
        try {
            id = GameRegistry.findUniqueIdentifierFor(s.getItem());
        } catch (RuntimeException e) {
            return false;
        }
        return id != null && com.sc.Reference.MODID.equals(id.modId);
    }

    private static ItemStack stack(com.sc.item.ItemMaterialSC item, Material material, int count) {
        ItemStack stack = item.stackOf(material);
        stack.stackSize = count;
        return stack;
    }
}
