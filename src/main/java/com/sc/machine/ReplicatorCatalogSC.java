package com.sc.machine;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import com.sc.dim.SubstrateBlocksSC;
import com.sc.init.ModBlocks;
import com.sc.init.ModItems;
import com.sc.tileentity.TileEntityMachineSC;
import com.sc.util.Material;
import com.sc.util.OreEntry;
import com.sc.util.SiliconMaterial;

/**
 * Static catalog of everything the Replicator is allowed to scan / reconstruct.
 *
 * Every entry is keyed by "modid:name@meta" (see {@link #key(ItemStack)}).
 * NBT-carrying stacks are NEVER scannable (see {@link #canScan(ItemStack)}) -
 * that is the anti-dupe barrier: a pattern only ever describes a clean,
 * freshly-created stack.
 *
 * The matter cost stored here is additionally clamped by
 * {@link #minSafeMatterMb(ItemStack)} (10x the raw capsule value), so that a
 * pattern can never be cheaper than the machine's own matter accounting.
 */
public final class ReplicatorCatalogSC {

    private ReplicatorCatalogSC() {
    }

    /** One catalog entry: matter cost (in millibuckets of matter), EU cost and duration. */
    public static final class Cost {
        public final int matterMb;
        public final long eu;
        public final int ticks;

        public Cost(int matterMb, long eu, int ticks) {
            this.matterMb = matterMb;
            this.eu = eu;
            this.ticks = ticks;
        }

        @Override
        public String toString() {
            return "Cost[" + matterMb + "mb, " + eu + "EU, " + ticks + "t]";
        }
    }

    private static Map<String, Cost> CATALOG;

    // ------------------------------------------------------------------
    // Key handling
    // ------------------------------------------------------------------

    /** Stable string key for a stack: "modid:name@meta". Returns null for invalid stacks. */
    public static String key(ItemStack s) {
        if (s == null || s.getItem() == null) {
            return null;
        }
        try {
            String name = Item.itemRegistry.getNameForObject(s.getItem());
            if (name == null) {
                return null;
            }
            return name + "@" + s.getItemDamage();
        } catch (Throwable t) {
            return null;
        }
    }

    /** Inverse of {@link #key(ItemStack)}. Returns null when the key is missing or invalid. */
    public static ItemStack stackFromKey(String key) {
        if (key == null) {
            return null;
        }
        int at = key.lastIndexOf('@');
        if (at <= 0 || at >= key.length() - 1) {
            return null;
        }
        String name = key.substring(0, at);
        String rawMeta = key.substring(at + 1);
        if (name.length() <= 0) {
            return null;
        }
        int meta;
        try {
            meta = Integer.parseInt(rawMeta);
        } catch (NumberFormatException e) {
            return null;
        }
        if (meta < 0) {
            return null;
        }
        try {
            Object obj = Item.itemRegistry.getObject(name);
            if (!(obj instanceof Item)) {
                return null;
            }
            return new ItemStack((Item) obj, 1, meta);
        } catch (Throwable t) {
            return null;
        }
    }

    // ------------------------------------------------------------------
    // Costs / permissions
    // ------------------------------------------------------------------

    /**
     * Anti-dupe floor: the matter a pattern must cost at minimum for this stack.
     * This is 10x the raw matter value of the item (expressed in the machine's
     * matter-millibucket units) and never below 20 mb.
     */
    public static int minSafeMatterMb(ItemStack s) {
        int mass = TileEntityMachineSC.matterMass(s);
        return Math.max(20, (int) Math.ceil(mass * (double) TileEntityMachineSC.SM_PER_CAPSULE
                / TileEntityMachineSC.MATTER_PER_CAPSULE * 10.0));
    }

    /** A stack is scannable only when it is clean (no NBT) and present in the catalog. */
    public static boolean canScan(ItemStack s) {
        return s != null && !s.hasTagCompound() && costOf(s) != null;
    }

    /** Cost of a concrete stack, or null when it cannot be replicated. */
    public static Cost costOf(ItemStack s) {
        if (s == null || s.getItem() == null || s.hasTagCompound()) {
            return null;
        }
        return catalog().get(key(s));
    }

    /** Cost for a stored pattern key. */
    public static Cost costOfKey(String key) {
        return key == null ? null : catalog().get(key);
    }

    /** Unmodifiable view of the whole catalog. */
    public static Map<String, Cost> allEntries() {
        return catalog();
    }

    // ------------------------------------------------------------------
    // Catalog construction
    // ------------------------------------------------------------------

    private static synchronized Map<String, Cost> catalog() {
        if (CATALOG == null) {
            CATALOG = buildCatalog();
        }
        return CATALOG;
    }

    private static void add(Map<String, Cost> map, ItemStack stack, int mb, long eu, int ticks) {
        if (map == null || stack == null || stack.getItem() == null) {
            return;
        }
        String k = key(stack);
        if (k == null) {
            return;
        }
        int safeMb = Math.max(mb, minSafeMatterMb(stack));
        if (map.containsKey(k)) {
            return;
        }
        map.put(k, new Cost(safeMb, eu, ticks));
    }

    /** Auto EU / duration from matter cost (same curve used for ores). */
    private static void addAuto(Map<String, Cost> map, ItemStack stack, int mb) {
        if (stack == null || stack.getItem() == null) {
            return;
        }
        int safeMb = Math.max(mb, minSafeMatterMb(stack));
        long eu = (long) safeMb * 3000L;
        int ticks = Math.min(140, Math.max(40, safeMb / 15));
        add(map, stack, mb, eu, ticks);
    }

    private static void addAutoItem(Map<String, Cost> map, Item item, int mb) {
        if (item == null) {
            return;
        }
        addAuto(map, new ItemStack(item, 1, 0), mb);
    }

    private static void addMaterial(Map<String, Cost> map, ItemStack stack, int mb) {
        if (stack == null || stack.getItem() == null) {
            return;
        }
        addAuto(map, stack, mb);
    }

    private static void addSilicon(Map<String, Cost> map, SiliconMaterial stage, int mb) {
        if (stage == null || ModItems.siliconMaterial == null) {
            return;
        }
        addAuto(map, new ItemStack(ModItems.siliconMaterial, 1, stage.ordinal()), mb);
    }

    private static Map<String, Cost> buildCatalog() {
        Map<String, Cost> map = new LinkedHashMap<String, Cost>();

        // ---------------- Vanilla ----------------
        add(map, new ItemStack(Items.nether_star), 12000, 40000000L, 300);

        add(map, new ItemStack(Items.diamond), 1200, 4000000L, 100);
        add(map, new ItemStack(Blocks.diamond_ore), 2200, 6000000L, 120);

        add(map, new ItemStack(Items.emerald), 1600, 5000000L, 120);
        add(map, new ItemStack(Blocks.emerald_ore), 3000, 8000000L, 140);

        add(map, new ItemStack(Items.ender_pearl), 400, 1500000L, 60);
        add(map, new ItemStack(Items.blaze_rod), 350, 1200000L, 60);
        add(map, new ItemStack(Items.ghast_tear), 800, 2500000L, 80);

        add(map, new ItemStack(Items.gold_ingot), 300, 1000000L, 50);
        add(map, new ItemStack(Blocks.gold_ore), 550, 1600000L, 60);

        add(map, new ItemStack(Items.iron_ingot), 120, 400000L, 40);
        add(map, new ItemStack(Blocks.iron_ore), 220, 700000L, 50);

        add(map, new ItemStack(Items.coal, 1, 0), 60, 200000L, 30);
        add(map, new ItemStack(Items.coal, 1, 1), 60, 200000L, 30);
        add(map, new ItemStack(Blocks.coal_ore), 110, 350000L, 40);

        add(map, new ItemStack(Items.redstone), 80, 250000L, 30);
        add(map, new ItemStack(Blocks.redstone_ore), 320, 1000000L, 50);

        add(map, new ItemStack(Items.dye, 1, 4), 120, 350000L, 40);
        add(map, new ItemStack(Blocks.lapis_ore), 480, 1400000L, 60);

        add(map, new ItemStack(Items.quartz), 100, 300000L, 35);
        add(map, new ItemStack(Blocks.quartz_ore), 200, 600000L, 45);

        add(map, new ItemStack(Items.glowstone_dust), 120, 350000L, 40);
        add(map, new ItemStack(Blocks.glowstone), 480, 1400000L, 60);

        add(map, new ItemStack(Items.slime_ball), 150, 500000L, 40);
        add(map, new ItemStack(Items.gunpowder), 100, 300000L, 35);
        add(map, new ItemStack(Items.bone), 80, 250000L, 30);
        add(map, new ItemStack(Items.string), 60, 200000L, 30);
        add(map, new ItemStack(Items.leather), 100, 300000L, 35);
        add(map, new ItemStack(Items.clay_ball), 60, 200000L, 30);
        add(map, new ItemStack(Items.flint), 60, 200000L, 30);

        add(map, new ItemStack(Blocks.obsidian), 160, 500000L, 50);
        add(map, new ItemStack(Blocks.stone), 30, 100000L, 20);
        add(map, new ItemStack(Blocks.cobblestone), 25, 80000L, 20);
        add(map, new ItemStack(Blocks.sand), 30, 100000L, 20);
        add(map, new ItemStack(Blocks.gravel), 30, 100000L, 20);
        add(map, new ItemStack(Blocks.dirt), 25, 80000L, 20);
        add(map, new ItemStack(Blocks.netherrack), 30, 100000L, 20);
        add(map, new ItemStack(Blocks.soul_sand), 60, 200000L, 30);
        add(map, new ItemStack(Blocks.end_stone), 80, 250000L, 35);

        // ---------------- Silicon Age: blocks ----------------
        if (ModBlocks.limestoneSC != null) {
            add(map, new ItemStack(ModBlocks.limestoneSC), 50, 200000L, 30);
        }

        // ---------------- Silicon Age: ores ----------------
        if (ModBlocks.oreSC != null) {
            OreEntry[] ores = OreEntry.values();
            for (int i = 0; i < ores.length; i++) {
                OreEntry o = ores[i];
                if (o == null) {
                    continue;
                }
                int vein = o.defaultVeinSize;
                int mb = vein >= 10 ? 160 : (vein >= 8 ? 350 : (vein >= 6 ? 900 : 2200));
                long eu = (long) mb * 3000L;
                int ticks = Math.min(140, Math.max(40, mb / 15));
                add(map, new ItemStack(ModBlocks.oreSC, 1, o.meta()), mb, eu, ticks);
            }
        }

        // ---------------- Silicon Age: materials ----------------
        Material[] mats = Material.values();
        for (int i = 0; i < mats.length; i++) {
            Material m = mats[i];
            if (m == null || m == Material.SCRAP || m == Material.ASH) {
                continue;
            }
            int baseMb = baseMatterMb(m);

            if (ModItems.ingot != null) {
                addMaterial(map, ModItems.ingot.stackOf(m), baseMb);
            }
            if (ModItems.dust != null) {
                addMaterial(map, ModItems.dust.stackOf(m), baseMb);
            }
            if (ModItems.dustTiny != null) {
                addMaterial(map, ModItems.dustTiny.stackOf(m), Math.max(30, baseMb / 8));
            }
            if (ModItems.crushedOre != null) {
                addMaterial(map, ModItems.crushedOre.stackOf(m), Math.max(80, baseMb * 3 / 4));
            }
            if (ModItems.purifiedCrushedOre != null) {
                addMaterial(map, ModItems.purifiedCrushedOre.stackOf(m), baseMb);
            }
        }

        // ---------------- Silicon Age: silicon chain (raw / ingot stages ONLY) ----------------
        addSilicon(map, SiliconMaterial.SILICA_SAND, 60);
        addSilicon(map, SiliconMaterial.METALLURGICAL_SI, 180);
        addSilicon(map, SiliconMaterial.ELECTRONIC_GRADE_SI, 420);
        addSilicon(map, SiliconMaterial.SI_INGOT, 650);
        addSilicon(map, SiliconMaterial.GAAS_INGOT, 2200);

        // ---------------- Silicon Age: simple items ----------------
        addAutoItem(map, ModItems.coke, 80);
        addAutoItem(map, ModItems.latex, 70);
        addAutoItem(map, ModItems.rubber, 100);
        addAutoItem(map, ModItems.rubberBlue, 140);
        addAutoItem(map, ModItems.rubberHeatResist, 220);
        addAutoItem(map, ModItems.compound, 160);
        addAutoItem(map, ModItems.alFoil, 120);

        // ---------------- Silicon Age: substrate dimension blocks ----------------
        try {
            if (SubstrateBlocksSC.rock != null) {
                add(map, new ItemStack(SubstrateBlocksSC.rock, 1, SubstrateBlocksSC.MONOCRYSTAL),
                        2400, 7500000L, 120);
            }
            if (SubstrateBlocksSC.druse != null) {
                add(map, new ItemStack(SubstrateBlocksSC.druse, 1, 0),
                        2600, 8000000L, 130);
            }
        } catch (Throwable t) {
            // Substrate dimension unavailable -> simply skip those two entries.
        }

        return Collections.unmodifiableMap(map);
    }

    private static int baseMatterMb(Material m) {
        if (m == null) {
            return 160;
        }
        switch (m) {
            case HAFNIUM:
                return 3600;
            case TANTALUM:
                return 3200;
            case PLATINUM:
                return 2600;
            case PALLADIUM:
                return 2400;
            case ZIRCONIUM:
                return 2200;
            case GALLIUM:
                return 2000;
            case INDIUM:
                return 2000;
            case NIOBIUM:
                return 1800;
            case CERIUM:
                return 1800;
            case LANTHANUM:
                return 1800;
            case GERMANIUM:
                return 1600;
            case NEODYMIUM:
                return 1400;
            case TUNGSTEN:
                return 1200;
            case DIAMOND:
                return 1100;
            case TITANIUM:
                return 900;
            case LITHIUM:
                return 700;
            case SILVER:
                return 450;
            case GOLD:
                return 300;
            case MAGNESIUM:
                return 240;
            case ALUMINIUM:
                return 240;
            case STEEL:
                return 240;
            case ARSENIC:
                return 220;
            case COPPER:
                return 140;
            case TIN:
                return 140;
            case LEAD:
                return 140;
            case ZINC:
                return 140;
            case IRON:
                return 140;
            case CARBON:
                return 80;
            default:
                return 160;
        }
    }
}
