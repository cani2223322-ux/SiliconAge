package com.sc.machine;

import java.util.ArrayList;
import java.util.List;

import com.sc.util.OreEntry;

import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;

/**
 * What the Exo Drilling Rig brings up from the deep: the vanilla ores and the mod's own, each with
 * a weight. A lens of a mod ore in the rig multiplies that ore's weight (x5 for one lens, x9 for
 * two...); the rig's filter can leave ores out altogether.
 */
public final class ExoOreTableSC {

    /** The lens tint of each mod ore (OreEntry order) - the ore texture's own colour. */
    public static final int[] LENS_COLORS = {0xB6B3AF, 0xD2AC37, 0x44352C, 0x93959A, 0x794F27, 0xB15931, 0x868689, 0x492B29,
            0x8C8E93, 0x342539, 0x5B4F2E, 0xA5A6A9, 0xA05A37, 0xBAB1B2, 0xBCBFBC, 0xBBA2D4, 0xD8D4C8};
    public static final int LENS_BOOST = 4;
    /** The share (%) of the hauls all other mods' ores take together, however many there are. */
    public static final int FOREIGN_SHARE = 25;
    /** Glowstone (2026-12-09): as often as lapis; the rig brings it up as glowstone dust (TileEntityQuarrySC.glowDrops). */
    public static final int GLOWSTONE_WEIGHT = 8;
    /** Limestone (flux for the Blast Furnace): as common as iron ore, boostable with its own lens. */
    public static final int LIMESTONE_WEIGHT = 30;
    /** Extra ore-lens metadata for Limestone (right after OreEntry metas 0..N-1). */
    public static final int LENS_LIMESTONE = OreEntry.values().length;
    /**
     * Ore-lens metadata for other mods' ores: one meta, the ore itself kept in the lens' NBT
     * (ItemOreLensSC.TAG_FOREIGN). Worked out only while a Deep Scan module is fitted.
     */
    public static final int LENS_FOREIGN = LENS_LIMESTONE + 1;

    /** The 16 lens tints other mods' ores borrow (their key picks one), so each keeps its own colour. */
    private static final int[] FOREIGN_COLORS = {
            0x62C6FF, 0xE67E45, 0x9C6ADE, 0x58D68D, 0xF4D03F, 0xEC7063, 0x48C9B0, 0xD4AC0D,
            0xAF7AC5, 0x5DADE2, 0xF5B041, 0xEB984E, 0x76D7C4, 0xC39BD3, 0x85C1E9, 0x82E0AA
    };

    /** A foreign ore lens' tint: the same ore always gets the same colour. */
    public static int foreignLensColor(String key) {
        return key == null ? 0xA0B0C0 : FOREIGN_COLORS[(key.hashCode() & 0x7FFFFFFF) % FOREIGN_COLORS.length];
    }

    /** Forgets other mods' ores (a world load / ore dictionary reload works them out afresh). */
    public static void resetForeign() {
        foreign = null;
    }

    public static final class Entry {
        public final ItemStack ore;
        public final int weight;
        /** The OreEntry a lens can boost, or -1 for a vanilla ore. */
        public final int lens;
        /** key(ore) of another mod's ore (its lens lives in NBT), or null for the mod's own and vanilla ores. */
        public final String foreignKey;

        Entry(ItemStack ore, int weight, int lens) {
            this(ore, weight, lens, null);
        }

        Entry(ItemStack ore, int weight, int lens, String foreignKey) {
            this.ore = ore;
            this.weight = weight;
            this.lens = lens;
            this.foreignKey = foreignKey;
        }
    }

    private static List<Entry> entries, foreign, substrate, substrateDeep;
    /** ОМ-1 (docs/plan-ideas-2026-10-26.md): the deep scanner's Monocrystal and druses - this share of the Substrate's table. TODO(balance) */
    public static final int SUBSTRATE_DEEP_SHARE = 10;

    /**
     * ОМ-1: the Substrate's own table - the mod's ores only (no vanilla ore, no other mod's), each by its vein size x 4 x the Substrate's
     * vein multiplier (SubstrateOreTableSC.veinMultiplier: tantalum x2; the rare five x1.5; copper and tin x0.5), a lens the same as at home.
     */
    public static List<Entry> substrateEntries() {
        if (substrate == null) {
            List<Entry> l = new ArrayList<Entry>();
            for (OreEntry o : OreEntry.values()) {
                int w = Math.max(1, Math.round(o.defaultVeinSize * 4 * com.sc.dim.SubstrateOreTableSC.veinMultiplier(o)));
                l.add(new Entry(new ItemStack(com.sc.init.ModBlocks.oreSC, 1, o.meta()), w, o.meta()));
            }
            substrate = l;
        }
        return substrate;
    }

    /**
     * ОМ-1: what the deep scanner adds in the Substrate - Monocrystal (the Substrate's rock, meta MONOCRYSTAL) and a Crystal Druse, together
     * SUBSTRATE_DEEP_SHARE % of the whole table (half each, at least 1); no lens boosts them, no other mod's ore comes.
     */
    public static List<Entry> substrateDeep() {
        if (substrateDeep == null) {
            List<Entry> l = new ArrayList<Entry>();
            if (com.sc.dim.SubstrateBlocksSC.rock != null && com.sc.dim.SubstrateBlocksSC.druse != null) {
                int base = 0;
                for (Entry e : substrateEntries()) {
                    base += e.weight;
                }
                int[] w = deepWeights(base);
                l.add(new Entry(new ItemStack(com.sc.dim.SubstrateBlocksSC.rock, 1, com.sc.dim.SubstrateBlocksSC.MONOCRYSTAL), w[0], -1));
                l.add(new Entry(new ItemStack(com.sc.dim.SubstrateBlocksSC.druse, 1, 0), w[1], -1));
            }
            substrateDeep = l;
        }
        return substrateDeep;
    }

    /** ОМ-1 (pure): the deep pair's weights - together SUBSTRATE_DEEP_SHARE % of (base + theirs), half each, at least 1. */
    public static int[] deepWeights(int base) {
        int total = Math.round(base * (float) SUBSTRATE_DEEP_SHARE / (100 - SUBSTRATE_DEEP_SHARE));
        return new int[]{Math.max(1, total / 2 + total % 2), Math.max(1, total / 2)};
    }

    /**
     * Other mods' ores (the ore dictionary's "ore..." names, one block each) - what the deep scan
     * module adds. Together they weigh FOREIGN_SHARE % of the whole table, split evenly (at least 1
     * each), so a big modpack doesn't crowd out the rest. Empty without such mods. Worked out once,
     * when first asked (in game, after every mod has registered its ores).
     */
    public static List<Entry> foreign() {
        if (foreign == null) {
            List<ItemStack> l = new ArrayList<ItemStack>();
            java.util.Set<String> seen = new java.util.HashSet<String>();
            for (Entry e : entries()) {
                seen.add(key(e.ore));
            }
            for (String name : net.minecraftforge.oredict.OreDictionary.getOreNames()) {
                if (!isOreName(name)) {
                    continue;
                }
                for (ItemStack s : net.minecraftforge.oredict.OreDictionary.getOres(name)) {
                    if (s == null || !isBlock(s.getItem())) {
                        continue;                       // only blocks: no "ore..." items
                    }
                    String id = String.valueOf(net.minecraft.item.Item.itemRegistry.getNameForObject(s.getItem()));
                    if (id.startsWith("minecraft:") || id.startsWith(com.sc.Reference.MODID + ":")) {
                        continue;
                    }
                    int meta = s.getItemDamage() == net.minecraftforge.oredict.OreDictionary.WILDCARD_VALUE ? 0 : s.getItemDamage();
                    ItemStack one = new ItemStack(s.getItem(), 1, meta);
                    if (seen.add(key(one))) {
                        l.add(one);
                    }
                    break;                              // one block per ore name
                }
            }
            int[] w = foreignWeights(baseWeight(), l.size());
            List<Entry> out = new ArrayList<Entry>();
            for (int i = 0; i < l.size(); i++) {
                out.add(new Entry(l.get(i), w[i], -1, key(l.get(i))));
            }
            foreign = out;
        }
        return foreign;
    }

    /** The table's own weight: the vanilla and mod ores together. */
    public static int baseWeight() {
        int t = 0;
        for (Entry e : entries()) {
            t += e.weight;
        }
        return t;
    }

    /**
     * Weights for n foreign ores so they sum to FOREIGN_SHARE % of (base + theirs): the total split
     * evenly, the remainder going one each to the first ones; at least 1 each.
     */
    public static int[] foreignWeights(int base, int n) {
        int[] w = new int[Math.max(0, n)];
        if (n <= 0) {
            return w;
        }
        int total = Math.round(base * (float) FOREIGN_SHARE / (100 - FOREIGN_SHARE));
        for (int i = 0; i < n; i++) {
            w[i] = Math.max(1, total / n + (i < total % n ? 1 : 0));
        }
        return w;
    }

    /** An ore dictionary ore name: "ore" + a capital letter (oreCopper yes; oreberry, ore, oreganoSeed no). */
    public static boolean isOreName(String name) {
        return name != null && name.length() > 3 && name.startsWith("ore") && name.charAt(3) >= 'A' && name.charAt(3) <= 'Z';
    }

    /** The item places a block (an ItemBlock whose block isn't air). */
    static boolean isBlock(net.minecraft.item.Item item) {
        if (!(item instanceof net.minecraft.item.ItemBlock)) {
            return false;
        }
        net.minecraft.block.Block b = net.minecraft.block.Block.getBlockFromItem(item);
        return b != null && b != Blocks.air;
    }

    /** An ore stack's registry name and metadata as one string ("modid:item@meta"). */
    public static String key(ItemStack s) {
        return net.minecraft.item.Item.itemRegistry.getNameForObject(s.getItem()) + "@" + s.getItemDamage();
    }

    /** The ore stack a key() names, or null if that item is gone (mod removed, world changed). */
    public static ItemStack stackFromKey(String key) {
        if (key == null) {
            return null;
        }
        int at = key.lastIndexOf('@');
        if (at <= 0 || at >= key.length() - 1) {
            return null;
        }
        Object obj = net.minecraft.item.Item.itemRegistry.getObject(key.substring(0, at));
        if (!(obj instanceof net.minecraft.item.Item)) {
            return null;
        }
        try {
            return new ItemStack((net.minecraft.item.Item) obj, 1, Integer.parseInt(key.substring(at + 1)));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private ExoOreTableSC() {
    }

    public static List<Entry> entries() {
        if (entries == null) {
            List<Entry> l = new ArrayList<Entry>();
            l.add(new Entry(new ItemStack(Blocks.coal_ore), 40, -1));
            l.add(new Entry(new ItemStack(Blocks.iron_ore), 30, -1));
            l.add(new Entry(new ItemStack(Blocks.gold_ore), 10, -1));
            l.add(new Entry(new ItemStack(Blocks.redstone_ore), 16, -1));
            l.add(new Entry(new ItemStack(Blocks.lapis_ore), 8, -1));
            l.add(new Entry(new ItemStack(Blocks.quartz_ore), 12, -1));
            l.add(new Entry(new ItemStack(Blocks.diamond_ore), 4, -1));
            l.add(new Entry(new ItemStack(Blocks.emerald_ore), 2, -1));
            l.add(new Entry(new ItemStack(Blocks.glowstone), GLOWSTONE_WEIGHT, -1));    // 2026-12-09: comes up as dust
            for (OreEntry o : OreEntry.values()) {
                // the mod's ores by how common they are in the world: vein size
                l.add(new Entry(new ItemStack(com.sc.init.ModBlocks.oreSC, 1, o.meta()), o.defaultVeinSize * 4, o.meta()));
            }
            if (com.sc.init.ModBlocks.limestoneSC != null) {
                l.add(new Entry(new ItemStack(com.sc.init.ModBlocks.limestoneSC), LIMESTONE_WEIGHT, LENS_LIMESTONE));
            }
            entries = l;
        }
        return entries;
    }
}
