package com.sc.tileentity;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import com.sc.energy.Tier;
import com.sc.init.ModBlocks;
import com.sc.init.ModFluids;
import com.sc.init.ModItems;
import com.sc.machine.MachineRecipe;
import com.sc.machine.RecipeRegistry;
import com.sc.util.Material;
import com.sc.util.OreEntry;

import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

/**
 * The Improved Ore Processing Plant's controller (2026-12-03): TileEntityFactorySC's box 7 x 3 x 7 (BlockFactorySC "factoryAdv"), 25 places
 * inside, HV, and instead of one chain - five lines, each with a switch and an order («сделать 64»):
 * ores (as the ordinary plant, to ingots), magnesium (magnesite - kiln - electrolyser), aluminium (bauxite - centrifuge - electrolyser),
 * steel (iron + coal - blast furnace), titanium (ilmenite dust + carbon + chlorine of halite - TiCl4; with magnesium - the blast furnace).
 * A line is a row of nodes (NODE_*); the machines of a kind (K_*) serve every line that needs them, in turn. What a line off doesn't take
 * goes the ores' way, to dust. Titanium takes the magnesium it needs, also with the magnesium line off.
 * <p>
 * Every piece inside is a Work, its `done` - the line it came of; route() finds its node. Reagents (iron, magnesium, carbon, halite) are
 * kept up to KEEP, the rest leaves. A full output stops only the line whose product doesn't fit. The blast furnace needs no heating
 * here and makes no defects. A Disposal Tank inside destroys the lye that doesn't fit the output tank. NBT "scFactoryAdv".
 */
public class TileEntityFactoryAdvSC extends TileEntityFactorySC implements FactoryLinesSC {

    public static final int SIDE_ADV = 7;
    public static final float BONUS_ADV = 0.20F;
    /** Coal, halite and magnesium have slots of their own, after the ordinary plant's. */
    public static final int REAGENTS = 6, COAL_SLOTS = 2, FIRST_REAGENT = SLOTS;
    public static final int FIRST_MAGNESIUM = FIRST_REAGENT + 4;

    public static final int ORES = 0, MAGNESIUM = 1, ALUMINIUM = 2, STEEL = 3, TITANIUM = 4, LINES = 5;

    /** The machine kinds (groups of stations). */
    public static final int K_CRUSHER = 0, K_WASHER = 1, K_CENTRIFUGE = 2, K_FURNACE = 3, K_KILN = 4, K_CELL = 5, K_REACTOR = 6, K_BLAST = 7, KINDS = 8;
    /** The nodes: one job of one line. */
    public static final int ORE_CRUSH = 0, ORE_WASH = 1, ORE_SPIN = 2, ORE_SMELT = 3, MG_CRUSH = 4, MG_BAKE = 5, MG_CELL = 6, AL_CRUSH = 7, AL_SPIN = 8,
            AL_CELL = 9, ST_COAL = 10, ST_BLAST = 11, TI_CRUSH = 12, TI_SPIN = 13, TI_REACT = 14, TI_BLAST = 15, TI_SALT = 16, NODES = 17;
    private static final int OUT = NODES;
    private static final int[] NODE_LINE = {ORES, ORES, ORES, ORES, MAGNESIUM, MAGNESIUM, MAGNESIUM, ALUMINIUM, ALUMINIUM, ALUMINIUM, STEEL, STEEL,
            TITANIUM, TITANIUM, TITANIUM, TITANIUM, TITANIUM};
    private static final int[] NODE_KIND = {K_CRUSHER, K_WASHER, K_CENTRIFUGE, K_FURNACE, K_CRUSHER, K_KILN, K_CELL, K_CRUSHER, K_CENTRIFUGE, K_CELL,
            K_CRUSHER, K_BLAST, K_CRUSHER, K_CENTRIFUGE, K_REACTOR, K_BLAST, K_CELL};
    /** Where a line's ore, crushed ore and dust go (the ores' line has its own way after the crushing). */
    private static final int[] ORE_AT = {ORE_CRUSH, MG_CRUSH, AL_CRUSH, OUT, TI_CRUSH}, CRUSHED_AT = {OUT, MG_BAKE, AL_SPIN, OUT, TI_SPIN},
            DUST_AT = {OUT, MG_CELL, AL_CELL, OUT, TI_REACT};
    /** What a line can't do without. */
    private static final int[][] NEEDS = {{K_CRUSHER}, {K_CRUSHER, K_KILN, K_CELL}, {K_CRUSHER, K_CENTRIFUGE, K_CELL}, {K_CRUSHER, K_BLAST},
            {K_CRUSHER, K_CENTRIFUGE, K_CELL, K_REACTOR, K_BLAST}};    // 2026-12-09: no kiln - magnesium ingots may come ready (the kiln is the magnesite's)

    /** What an item is here. */
    private static final int F_OTHER = 0, F_ORE = 1, F_CRUSHED = 2, F_DUST = 3, F_COAL = 4, F_CARBON = 5, F_HALITE = 6, F_IRON = 7, F_MG = 8, FORMS = 9;
    /** The most of a reagent the plant holds (0 - no limit), and the line it is counted to. */
    private static final int[] KEEP = {0, 0, 0, 0, 16, 16, 16, 64, 32}, HOME = {0, 0, 0, 0, STEEL, STEEL, TITANIUM, ORES, MAGNESIUM};

    /** A line's state: what the screen says about it; SLOW and NO_MACHINE carry the kind in the next byte. */
    public static final int L_OFF = 0, L_DONE = 1, L_NO_MACHINE = 2, L_STOPPED = 3, L_NO_ENERGY = 4, L_FULL = 5, L_NO_COAL = 6, L_NO_HALITE = 7,
            L_NO_WATER = 8, L_NO_MAGNESIUM = 9, L_NO_IRON = 10, L_LYE = 11, L_SLOW = 12, L_WORK = 13, L_IDLE = 14, L_FOR_TITANIUM = 15;
    public static final int
            P_NEED = LINES * LINE_INFOS, P_INCOME = P_NEED + 1, P_CHLORINE = P_NEED + 2, P_TICL4 = P_NEED + 3, P_SLOW = P_NEED + 4, EXTRA = P_NEED + 5;
    /** What runs out first (INFO_LEFT_OF). */
    public static final int LEFT_ORE = 0, LEFT_HALITE = 1, LEFT_COAL = 2, LEFT_MAGNESITE = 3;

    private static final int ENERGY = 400000, GAS = 2000, TICL4_RUN = 500, QUEUE = 16, BACKLOG = 64, SLOW_QUEUE = 8, STUCK = 32, SLOTS_PER_KIND = 3;
    private static final int[] HATCH = new int[REAGENTS + IN_SLOTS + OUT_SLOTS];

    static {
        for (int i = 0; i < HATCH.length; i++) {
            HATCH[i] = i < REAGENTS ? FIRST_REAGENT + i : i - REAGENTS;
        }
    }

    // ------------------------------------------------------------------ state

    final FactoryMEJobsSC meJobs = new FactoryMEJobsSC(this);
    private final LineOrdersSC orders = new LineOrdersSC(true, true, true, false, true);
    private final boolean[] on = orders.on;
    private final int[] order = orders.order, made = orders.made;
    private int chlorine, ticl4;

    /** Every second: the line works now (asked for - or titanium needs it - and equipped). */
    private final boolean[] active = new boolean[LINES];
    /** Every tick: pieces waiting for a node, in a line, of a form; products of a line that didn't fit the outputs. */
    private final int[] waiting = new int[NODES + 1], backlog = new int[LINES], have = new int[FORMS], stuck = new int[LINES];
    private boolean passStuck;
    private final int[] cursor = new int[KINDS];
    private final int[][] ring = new int[LINES][60];
    private final int[] second = new int[LINES], running = new int[LINES];
    private int head;
    private final Map<Integer, Integer> forms = new HashMap<Integer, Integer>();
    /** The screen's ints: the server works them out every second, the client gets them (INFO_*, P_*). */
    private final int[] info = new int[EXTRA];

    public TileEntityFactoryAdvSC() {
        super(Tier.HV, SIDE_ADV, NODES, KINDS, SLOTS + REAGENTS);
    }

    @Override
    public boolean advanced() {
        return true;
    }

    @Override
    public com.sc.block.BlockFactorySC wall() {
        return ModBlocks.factoryAdv;
    }

    @Override
    public com.sc.util.SoundsSC.Loop sound() {
        return com.sc.util.SoundsSC.FACTORY_ADV;
    }

    @Override
    public float bonus() {
        return BONUS_ADV;
    }

    @Override
    int buffer() {
        return ENERGY;
    }

    @Override
    int[] hatchSlots() {
        return HATCH;
    }

    @Override
    int outputSlotsPerKind() {
        return SLOTS_PER_KIND;
    }

    public static int kindOf(int node) {
        return NODE_KIND[node];
    }

    /** A value of a line for the screen (INFO_*). */
    @Override
    public int info(int line, int what) {
        return info[line * LINE_INFOS + what];
    }

    /** A value of the plant for the screen (P_*). */
    public int info(int what) {
        return info[what];
    }

    // ------------------------------------------------------------------ what an item is, and where it goes

    private static ItemStack dust(Material m) {
        return ModItems.dust.stackOf(m);
    }

    private static ItemStack halite() {
        return new ItemStack(ModBlocks.oreSC, 1, OreEntry.HALITE.meta());
    }

    /** F_* | the line its metal belongs to << 4. */
    private int form(ItemStack s) {
        int key = Item.getIdFromItem(s.getItem()) << 16 | s.getItemDamage() & 0xFFFF;
        Integer f = forms.get(key);
        if (f == null) {
            f = classify(s);
            forms.put(key, f);
        }
        return f;
    }

    private static int classify(ItemStack s) {
        if (s.getItem() == Items.coal) {
            return F_COAL;
        }
        if (is(s, halite())) {
            return F_HALITE;
        }
        if (is(s, dust(Material.CARBON))) {
            return F_CARBON;
        }
        if (is(s, new ItemStack(Items.iron_ingot))) {
            return F_IRON;
        }
        if (is(s, ModItems.ingot.stackOf(Material.MAGNESIUM)) || hasOreName(s, "ingotMagnesium")) {
            return F_MG;                                         // any mod's magnesium ingot (Industrial Upgrade's too)
        }
        if (hasOrePrefix(s, "ore")) {
            MachineRecipe r = recipe(ORE_CRUSH, s);
            return r == null || r.outputs.length == 0 ? F_OTHER : F_ORE | metal(r.outputs[0], false) << 4;
        }
        if (hasOrePrefix(s, "crushed")) {
            int l = metal(s, false);
            return F_CRUSHED | (l == ORES || recipe(CRUSHED_AT[l], s) == null ? ORES : l) << 4;
        }
        return hasOrePrefix(s, "dust") ? F_DUST | metal(s, true) << 4 : F_OTHER;
    }

    /** The line a crushed ore / a dust belongs to. */
    private static int metal(ItemStack s, boolean dust) {
        com.sc.item.ItemMaterialSC kind = dust ? ModItems.dust : ModItems.crushedOre;
        return is(s, kind.stackOf(Material.MAGNESIUM)) ? MAGNESIUM : is(s, kind.stackOf(Material.ALUMINIUM)) ? ALUMINIUM
                : is(s, kind.stackOf(Material.TITANIUM)) ? TITANIUM : ORES;
    }

    private static boolean is(ItemStack s, ItemStack what) {
        return MachineRecipe.isSameIngredient(s, what);
    }

    private boolean needCarbon() {
        return active[STEEL] || active[TITANIUM];
    }

    /** The node a piece goes to now (OUT - the outputs). */
    private int route(ItemStack s, int form) {
        int l = active[form >> 4] ? form >> 4 : ORES;
        switch (form & 15) {
            case F_ORE:
                return active[l] ? ORE_AT[l] : OUT;
            case F_CRUSHED:
                if (l != ORES) {
                    return CRUSHED_AT[l];
                }
                if (!active[ORES]) {
                    return OUT;
                }
                if (stageCount[K_WASHER] > 0 && recipe(ORE_WASH, s) != null) {
                    return ORE_WASH;
                }
                if (stageCount[K_CENTRIFUGE] > 0 && recipe(ORE_SPIN, s) != null) {
                    return ORE_SPIN;
                }
                return smeltsHere(s) ? ORE_SMELT : OUT;
            case F_DUST:
                return l != ORES ? DUST_AT[l] : active[ORES] && smeltsHere(s) ? ORE_SMELT : OUT;
            case F_COAL:
                return needCarbon() ? ST_COAL : OUT;
            case F_CARBON:
                return active[TITANIUM] ? TI_REACT : active[STEEL] ? ST_BLAST : OUT;
            case F_HALITE:
                return active[TITANIUM] ? TI_SALT : OUT;
            case F_IRON:
                return active[STEEL] ? ST_BLAST : OUT;
            case F_MG:
                return active[TITANIUM] ? TI_BLAST : OUT;
            default:
                return OUT;
        }
    }

    private boolean smeltsHere(ItemStack s) {
        return stageCount[K_FURNACE] > 0 && smelts(s);
    }

    @Override
    int next(Work w) {
        int key = routeKey * 64 + (washWater() ? 32 : 0);
        for (int l = 0; l < LINES; l++) {
            key += active[l] ? 1 << l : 0;
        }
        if (w.form < 0) {
            w.form = form(w.stack);
        }
        if (w.next == -2 || w.key != key) {
            w.next = route(w.stack, w.form);
            w.key = key;
        }
        return w.next;
    }

    /** The machine's recipe of a node for this piece, its other ingredients at hand (null - none; the furnace has its own way). */
    private static MachineRecipe recipe(int node, ItemStack s) {
        if (node == ORE_SMELT) {
            return null;
        }
        ItemStack carbon = node == TI_REACT || node == ST_BLAST ? dust(Material.CARBON) : null;
        Fluid f = node == TI_REACT ? ModFluids.chlorine : node == TI_BLAST ? ModFluids.ticl4 : node == TI_SALT || node == ORE_WASH ? FluidRegistry.WATER : null;
        ItemStack in = s.copy();
        in.stackSize = Math.max(1, Math.min(64, s.stackSize));
        return RecipeRegistry.findMatch(typeOf(NODE_KIND[node]), carbon == null ? new ItemStack[]{in} : new ItemStack[]{in, carbon},
                f == null ? null : new FluidStack(f, 100000), null);
    }

    @Override
    public ItemStack resultOf(int node, ItemStack in) {
        if (node == ORE_SMELT) {
            return TileEntityMachineSC.smeltResult(in);
        }
        ItemStack many = in.copy();
        many.stackSize = 64;
        MachineRecipe r = recipe(node, many);
        return r == null || r.outputs.length == 0 ? null : r.outputs[0];
    }

    // ------------------------------------------------------------------ the pieces inside

    /** A piece comes into the plant: a reagent always to the same heap. */
    private void put(ItemStack s, int line) {
        if (s != null && s.stackSize > 0) {
            int f = form(s) & 15;
            addWork(s, KEEP[f] > 0 ? HOME[f] : line);
        }
    }

    @Override
    void giveBack(Station s) {
        put(s.job, NODE_LINE[s.node]);
        put(s.with, NODE_LINE[s.node]);
    }

    private void survey() {
        java.util.Arrays.fill(waiting, 0);
        java.util.Arrays.fill(backlog, 0);
        java.util.Arrays.fill(have, 0);
        for (Work w : work) {
            int n = next(w), f = w.form & 15;
            have[f] += w.stack.stackSize;
            if (f != F_CARBON) {
                waiting[n] += w.stack.stackSize;
            }
            if (n != OUT && KEEP[f] == 0) {
                backlog[NODE_LINE[n]] += w.stack.stackSize;
            }
        }
    }

    @Override
    public int meLines() {
        return LINES - 1;    // the general ore line has no single product
    }

    @Override
    public ItemStack meLineItem(int line) {
        switch (line + 1) {
            case MAGNESIUM: return ModItems.ingot.stackOf(Material.MAGNESIUM);
            case ALUMINIUM: return ModItems.ingot.stackOf(Material.ALUMINIUM);
            case STEEL: return ModItems.ingot.stackOf(Material.STEEL);
            case TITANIUM: return ModItems.ingot.stackOf(Material.TITANIUM);
            default: return null;
        }
    }

    @Override
    public boolean meLineOn(int line) {
        return on[line + 1];
    }

    @Override
    public void meSetLineOn(int line, boolean enabled) {
        if (meLineOn(line) != enabled) {
            toggleLine(line + 1);
        }
    }

    @Override
    public int meMaterials() {
        return 7;
    }

    @Override
    public ItemStack meMaterial(int material) {
        switch (material) {
            case 0: return new ItemStack(ModBlocks.oreSC, 1, OreEntry.MAGNESITE.meta());
            case 1: return new ItemStack(ModBlocks.oreSC, 1, OreEntry.BAUXITE.meta());
            case 2: return new ItemStack(ModBlocks.oreSC, 1, OreEntry.ILMENITE.meta());
            case 3: return new ItemStack(Items.iron_ingot);
            case 4: return new ItemStack(Items.coal);
            case 5: return new ItemStack(ModBlocks.oreSC, 1, OreEntry.HALITE.meta());
            case 6: return ModItems.ingot.stackOf(Material.MAGNESIUM);
            default: return null;
        }
    }

    @Override
    public boolean meOreLine() {
        return true;
    }

    /** An ore the crusher takes and the ores' line has its machines (its switch aside); a line's own ore (bauxite...) too. */
    @Override
    public boolean meCanProcessOre(ItemStack sample) {
        if (sample == null || filtered(sample)) {
            return false;
        }
        if (hasOrePrefix(sample, "ore") && (form(sample) & 15) == F_ORE && lacks(ORES) < 0) {
            return true;
        }
        return hasOrePrefix(sample, "crushed") && (form(sample) & 15) == F_CRUSHED
                && (stageCount[K_WASHER] > 0 && recipe(ORE_WASH, sample) != null
                    || stageCount[K_CENTRIFUGE] > 0 && recipe(ORE_SPIN, sample) != null
                    || smeltsHere(sample));
    }

    @Override
    public boolean meOreLineOn() {
        return on[ORES];
    }

    @Override
    public void meSetOreLineOn(boolean enabled) {
        if (on[ORES] != enabled) {
            toggleLine(ORES);
        }
    }

    /** A material is brought only for a line that works now (bauxite with the aluminium line off would go the ores' way, to dust). */
    @Override
    public boolean meMaterialWanted(int material) {
        switch (material) {
            case 0: return active[MAGNESIUM];
            case 1: return active[ALUMINIUM];
            case 2: case 5: case 6: return active[TITANIUM];
            case 3: return active[STEEL];
            case 4: return needCarbon();
            default: return true;
        }
    }

    @Override
    public int meLineLacks(int line) {
        return line >= 0 && line < LINES - 1 ? lacks(line + 1) : -1;
    }

    @Override
    boolean meInputSlot(int slot, ItemStack sample) {
        int form = form(sample) & 15;
        if (isStoredReagent(form)) {
            return slot >= slotsOf(form) && slot < endOf(form) && super.meInputSlot(slot, sample);
        }
        return slot < IN_SLOTS && wants(sample) && super.meInputSlot(slot, sample);
    }

    /** The line rests: its product doesn't fit, or only titanium needs it and has enough. */
    private boolean resting(int line) {
        return stuck[line] >= STUCK || line == MAGNESIUM && !asked(MAGNESIUM) && have[F_MG] >= KEEP[F_MG];
    }

    /** Switched on and its order isn't done. */
    private boolean asked(int line) {
        return meJobs.needs(line) || manuallyAsked(line);
    }
    private boolean manuallyAsked(int line) {
        return on[line] && (!ordered(line) || line != ORES && meRequested(line - 1));
    }

    /** It has an order and the order is done. */
    private boolean ordered(int line) {
        return orders.done(line);
    }

    /** The kind a line lacks (-1: none). */
    int lacks(int line) {
        for (int k : NEEDS[line]) {
            if (stageCount[k] == 0) {
                return k;
            }
        }
        return -1;
    }

    private void refreshLines() {
        for (int l = LINES - 1; l >= 0; l--) {                   // titanium first: the magnesium line follows it
            active[l] = (asked(l) || l == MAGNESIUM && active[TITANIUM]) && lacks(l) < 0;
        }
    }

    // ------------------------------------------------------------------ in and out

    @Override
    void pullInput() {
        survey();
        int most = 4 + 2 * chainBoost;
        if (needCarbon() && have[F_CARBON] + have[F_COAL] < 8) {
            reagent(F_COAL, 8);
        }
        if (active[TITANIUM] && have[F_HALITE] < 4) {
            reagent(F_HALITE, 4);
        }
        if (active[TITANIUM] && have[F_MG] < KEEP[F_MG]) {
            reagent(F_MG, Math.min(most, KEEP[F_MG] - have[F_MG]));
        }
        passStuck = false;
        for (int i = 0; i < IN_SLOTS; i++) {
            ItemStack s = slots[i];
            if (s == null) {
                continue;
            }
            int form = form(s), f = form & 15, node = filtered(s) ? OUT : route(s, form);
            if (node != OUT && (f == F_COAL || f == F_CARBON || f == F_HALITE)) {
                merge(s, slotsOf(f), endOf(f), REAGENTS);
                markDirty();
                node = OUT;                                      // what their slots can't take goes on
            }
            if (node == OUT) {
                insertOutput(s);
                passStuck |= s.stackSize > 0;
            } else {
                int line = NODE_LINE[node];
                // a reagent (magnesium ingots) has its own cap, KEEP: the line's backlog - the ilmenite waiting for it - mustn't keep it out
                if (most > 0 && !resting(line) && waiting[node] < (KEEP[f] > 0 ? KEEP[f] : QUEUE + 4 * chainBoost)
                        && (KEEP[f] > 0 || backlog[line] < BACKLOG + 8 * chainBoost)) {
                    int n = Math.min(most, s.stackSize);
                    most -= n;
                    waiting[node] += n;
                    put(s.splitStack(n), line);
                    markDirty();
                }
            }
            if (s.stackSize <= 0) {
                slots[i] = null;
            }
        }
    }

    /** Up to n pieces out of the coal / halite slots into the plant. */
    private void reagent(int kind, int n) {
        for (int i = slotsOf(kind); i < endOf(kind); i++) {
            ItemStack s = slots[i];
            if (s != null) {
                ItemStack part = s.splitStack(Math.min(n, s.stackSize));
                int f = form(part) & 15;
                have[f] += part.stackSize;
                waiting[route(part, f)] += f == F_CARBON ? 0 : part.stackSize;
                put(part, STEEL);
                if (s.stackSize <= 0) {
                    slots[i] = null;
                }
                markDirty();
                return;
            }
        }
    }

    /** The slots of a reagent (F_*): from here to endOf(f) - 1. */
    private static int slotsOf(int f) {
        return f == F_MG ? FIRST_MAGNESIUM : FIRST_REAGENT + (f == F_HALITE ? COAL_SLOTS : 0);
    }

    private static int endOf(int f) {
        return slotsOf(f) + 2;
    }

    private static boolean isStoredReagent(int f) {
        return f == F_COAL || f == F_CARBON || f == F_HALITE || f == F_MG;
    }

    /** Count every accepted magnesium ingot variant in the two supply slots. */
    @Override
    public int meMaterialStock(int material) {
        return material == 6 ? inReagents(F_MG) : super.meMaterialStock(material);
    }

    /** Room in the dedicated reagent slots. */
    private boolean reagentRoom(ItemStack s, int f) {
        for (int i = slotsOf(f); i < endOf(f); i++) {
            ItemStack h = slots[i];
            if (h == null || same(h, s) && h.stackSize < h.getMaxStackSize()) {
                return true;
            }
        }
        return false;
    }

    @Override
    boolean wants(ItemStack s) {
        int form = form(s), f = form & 15;
        if (route(s, form) == OUT) {
            return false;
        }
        if (isStoredReagent(f)) {
            return reagentRoom(s, f);
        }
        int there = 0;
        for (int i = 0; i < IN_SLOTS; i++) {
            there += same(slots[i], s) ? slots[i].stackSize : 0;
        }
        return there < s.getMaxStackSize();
    }

    /** One kind of ore may not take all the inputs: a line that waits would stop the others. */
    @Override
    public boolean isItemValidForSlot(int i, ItemStack s) {
        if (i >= FIRST_REAGENT) {
            int f = s == null ? F_OTHER : form(s) & 15;
            return isStoredReagent(f) && i >= slotsOf(f) && i < endOf(f);
        }
        if (i >= 0 && i < IN_SLOTS && s != null && (form(s) & 15) == F_MG) {
            return false;
        }
        if (i < IN_SLOTS && s != null && slots[i] == null) {
            int n = 0;
            for (int k = 0; k < IN_SLOTS; k++) {
                n += same(slots[k], s) ? 1 : 0;
            }
            return n < SLOTS_PER_KIND;
        }
        return super.isItemValidForSlot(i, s);
    }

    /** Products - and reagents over KEEP - go to the outputs. @return something couldn't fit */
    @Override
    boolean flushFinal() {
        java.util.Arrays.fill(stuck, 0);
        boolean full = passStuck;
        for (Iterator<Work> it = work.iterator(); it.hasNext(); ) {
            Work w = it.next();
            int keep = next(w) == OUT ? 0 : KEEP[w.form & 15] == 0 ? Integer.MAX_VALUE : KEEP[w.form & 15];
            int extra = w.stack.stackSize - keep;
            if (extra <= 0) {
                continue;
            }
            ItemStack part = w.stack.copy();
            part.stackSize = extra;
            insertOutput(part);
            w.stack.stackSize -= extra - part.stackSize;
            if (part.stackSize > 0) {
                full = true;
                stuck[w.done >= 0 && w.done < LINES ? w.done : ORES] += part.stackSize;
            }
            if (w.stack.stackSize <= 0) {
                it.remove();
            }
        }
        return full;
    }

    // ------------------------------------------------------------------ the machines

    @Override
    void dispatch() {
        boolean[] tried = new boolean[NODES];
        for (Station st : stations) {
            int first = cursor[st.stage];
            for (int k = 0; k < NODES && st.job == null; k++) {
                int node = (first + k) % NODES;
                if (NODE_KIND[node] != st.stage || tried[node] || waiting[node] <= 0) {
                    continue;
                }
                if ((node == ST_COAL || !resting(NODE_LINE[node])) && start(st, node)) {
                    cursor[st.stage] = (node + 1) % NODES;
                } else {
                    tried[node] = true;
                }
            }
        }
    }

    /** A heap for a node (its main ingredient), or of carbon. */
    private Work find(int node, boolean carbon) {
        for (Work w : work) {
            if (w.stack.stackSize > 0 && (w.form & 15) == F_CARBON == carbon && (carbon || next(w) == node)) {
                return w;
            }
        }
        return null;
    }

    private void use(Work w) {
        if (w != null && w.stack.stackSize <= 0) {
            work.remove(w);
        }
    }

    /** What the node makes has room inside. */
    private boolean roomFor(int node) {
        switch (node) {
            case ST_COAL:
                return have[F_CARBON] < KEEP[F_CARBON];
            case TI_REACT:
                return ticl4 < GAS;
            case TI_SALT:
                return chlorine < GAS && !lyeFull();
            default:
                return true;
        }
    }

    private boolean lyeFull() {
        FluidStack f = outTank.getFluid();
        return f != null && f.amount + com.sc.init.ModRecipesComponents.BRINE_OUT > tankCapacity() && count(C_DISPOSAL) == 0;
    }

    private int held(Fluid f) {
        return f == ModFluids.chlorine ? chlorine : f == ModFluids.ticl4 ? ticl4
                : inTank.getFluid() != null && inTank.getFluid().getFluid() == f ? inTank.getFluidAmount() : 0;
    }

    private void drain(FluidStack f) {
        if (f.getFluid() == ModFluids.chlorine) {
            chlorine -= f.amount;
        } else if (f.getFluid() == ModFluids.ticl4) {
            ticl4 -= f.amount;
        } else {
            inTank.drain(f.amount, true);
        }
    }

    private boolean start(Station st, int node) {
        Work w = roomFor(node) ? find(node, false) : null;
        if (w == null) {
            return false;
        }
        int need = 1;
        Work side = null;
        MachineRecipe r = null;
        if (node != ORE_SMELT) {
            r = recipe(node, w.stack);
            if (r == null || r.fluidInputB != null || r.fluidInputA != null && held(r.fluidInputA.getFluid()) < r.fluidInputA.amount) {
                return false;
            }
            need = r.inputs.length == 0 ? 1 : r.inputs[0].stackSize;
            if (w.stack.stackSize < need) {
                return false;
            }
            if (r.inputs.length > 1) {
                side = find(node, true);
                if (side == null) {
                    return false;
                }
            }

        }
        st.meQuota = 0;
        if (node == MG_CELL || node == AL_CELL || node == ST_BLAST || node == TI_BLAST) {
            int line = NODE_LINE[node] - 1;
            for (ItemStack product : r.outputs) {
                if (product.isItemEqual(meLineItem(line))) {
                    st.meLine = line;
                    st.meQuota = meJobs.quota(line, product.stackSize);
                    if (st.meQuota == 0 && meJobs.needs(line+1) && !manuallyAsked(line+1)
                            && !(line+1 == MAGNESIUM && active[TITANIUM])) return false;
                    break;
                }
            }
        }
        if (r != null && r.fluidInputA != null) drain(r.fluidInputA);
        st.node = node;
        begin(st, r, w.stack.splitStack(need));
        st.with = side == null ? null : side.stack.splitStack(1);
        waiting[node] -= need;
        use(w);
        use(side);
        return true;
    }

    @Override
    void finish(Station st) {
        ItemStack job = st.job;
        int node = st.node, line = NODE_LINE[node];
        MachineRecipe r = st.recipe != null ? st.recipe : recipe(node, job);
        ItemStack smelted = node == ORE_SMELT ? TileEntityMachineSC.smeltResult(job) : null;
        if (smelted != null) {
            ItemStack out = smelted.copy();
            out.stackSize *= job.stackSize;
            put(out, line);
        } else if (r == null) {
            giveBack(st);
        } else {
            boolean crush = NODE_KIND[node] == K_CRUSHER && node != ST_COAL;
            for (ItemStack o : r.outputs) {
                ItemStack out = o.copy();
                if (crush) {
                    addBonus(out);
                }
                if (node == MG_CELL || node == AL_CELL || node == ST_BLAST || node == TI_BLAST) {
                    if (st.meQuota > 0 && out.isItemEqual(meLineItem(st.meLine))) {
                        int n = Math.min(out.stackSize, st.meQuota);
                        meJobs.finish(st.meLine, n);
                        second[line] += n;
                        out.stackSize -= n;
                        st.meQuota -= n;
                    }
                    if (out.stackSize > 0) made(line, out.stackSize);
                }
                put(out, line);
            }
            addByproducts(r, line);
            gas(r.fluidOutputA);
            gas(r.fluidOutputB);
            if (crush) {
                processed += job.stackSize;
                oresThisSecond += job.stackSize;
                if (line == ORES) {
                    made(ORES, job.stackSize);
                }
            }
        }
        st.job = null;
        st.with = null;
        st.progress = 0;
        markDirty();
    }

    private void made(int line, int n) {
        second[line] += n;
        if (orders.add(line, n)) {
            orderDone();
        }
        if (ordered(line)) {
            refreshLines();
        }
    }

    /** A recipe's fluid: the gases stay inside, the rest to the output tank (what doesn't fit - only with a Disposal Tank, roomFor). */
    private void gas(FluidStack f) {
        if (f == null) {
            return;
        }
        if (f.getFluid() == ModFluids.chlorine) {
            chlorine += f.amount;
        } else if (f.getFluid() == ModFluids.ticl4) {
            ticl4 += f.amount;
        } else {
            outTank.fill(f.copy(), true);
        }
    }

    // ------------------------------------------------------------------ the buttons

    @Override
    public void toggleLine(int line) {
        if (orders.toggle(line)) {
            changed();
        }
    }

    @Override
    public void changeOrder(int line, int by) {
        if (orders.change(line, by)) {
            changed();
        }
    }

    private void changed() {
        refreshLines();
        tally();
        markDirty();
    }

    @Override
    boolean inputFor(int i, int node) {
        return slots[i] != null && !filtered(slots[i]) && route(slots[i], form(slots[i])) == node;
    }

    @Override
    void recount() {
        tally();
    }

    // ------------------------------------------------------------------ the numbers, once a second

    @Override
    public int stageCount(int node) {
        return stageCount[NODE_KIND[node]];
    }

    @Override
    int nodeOf(Station s) {
        return s.node;
    }

    @Override
    void measure() {
        measureMachines();
        refreshLines();
        head = (head + 1) % 60;
        for (int l = 0; l < LINES; l++) {
            ring[l][head] = second[l];
            second[l] = 0;
            running[l] = rate(l) == 0 ? 0 : Math.min(60, running[l] + 1);
        }
        tally();
    }

    private int rate(int line) {
        return sum(ring[line]);
    }

    /** The queues, the slow kinds, every line's state. */
    private void tally() {
        survey();
        System.arraycopy(waiting, 0, queued, 0, NODES);
        for (int i = 0; i < IN_SLOTS; i++) {
            int n = slots[i] == null || filtered(slots[i]) ? OUT : route(slots[i], form(slots[i]));
            if (n != OUT) {
                queued[n] += slots[i].stackSize;
            }
        }
        int slow = 0;
        for (int k = 0; k < KINDS; k++) {
            int q = 0, busy = 0;
            for (int n = 0; n < NODES; n++) {
                q += NODE_KIND[n] == k && n != ST_COAL ? queued[n] : 0;
            }
            for (Station s : stations) {
                busy += s.stage == k && s.job != null ? 1 : 0;
            }
            slow |= busy > 0 && busy == stageCount[k] && q >= SLOW_QUEUE ? 1 << k : 0;
        }
        info[P_SLOW] = slow;
        for (int l = 0; l < LINES; l++) {
            int at = l * LINE_INFOS, busy = 0;
            for (Station s : stations) {
                busy += s.job != null && NODE_LINE[s.node] == l ? 1 : 0;
            }
            info[at + INFO_ON] = on[l] ? 1 : 0;
            info[at + INFO_STATE] = state(l, busy);
            info[at + INFO_RATE] = rate(l);
            info[at + INFO_ORDER] = order[l];
            info[at + INFO_MADE] = made[l];
            left(l, at);
        }
        info[P_NEED] = needShown;
        info[P_INCOME] = incomeShown;
        info[P_CHLORINE] = chlorine;
        info[P_TICL4] = ticl4;
    }

    private int inReagents(int f) {
        int n = 0;
        for (int i = slotsOf(f); i < endOf(f); i++) {
            n += slots[i] == null ? 0 : slots[i].stackSize;
        }
        return n;
    }

    private int coal() {
        return inReagents(F_COAL) + have[F_COAL] + have[F_CARBON];
    }

    /** How long the line's materials last at this pace, and which runs out first. */
    private void left(int l, int at) {
        int none = Integer.MAX_VALUE, gas = ticl4 / TICL4_RUN;
        int[] amount = {none, none, none, none};
        if (l == TITANIUM) {
            amount[LEFT_ORE] = queued[TI_CRUSH] * 2 + queued[TI_SPIN] + queued[TI_REACT] + gas;
            amount[LEFT_HALITE] = inReagents(F_HALITE) + have[F_HALITE] + chlorine / com.sc.init.ModRecipesComponents.BRINE_OUT + gas;
            amount[LEFT_COAL] = coal() + gas;
            amount[LEFT_MAGNESITE] = queued[MG_CRUSH] * 2 + queued[MG_BAKE] + queued[MG_CELL] + have[F_MG] + inReagents(F_MG);
            for (int i = 0; i < amount.length; i++) {
                amount[i] *= 2;                                  // a run gives two ingots
            }
        } else if (l == STEEL) {
            amount[LEFT_ORE] = have[F_IRON];
            amount[LEFT_COAL] = coal();
        } else {
            amount[LEFT_ORE] = l == ORES ? queued[ORE_CRUSH] : l == MAGNESIUM ? queued[MG_CRUSH] * 2 + queued[MG_BAKE] + queued[MG_CELL]
                    : queued[AL_CRUSH] * 2 + queued[AL_SPIN] + queued[AL_CELL];
        }
        int first = 0, rate = rate(l);
        for (int i = 1; i < amount.length; i++) {
            first = amount[i] < amount[first] ? i : first;
        }
        info[at + INFO_LEFT] = rate == 0 ? -1 : (int) Math.min(Integer.MAX_VALUE / 4, (long) amount[first] * running[l] / rate);
        info[at + INFO_LEFT_OF] = first;
    }

    private int state(int l, int busy) {
        boolean forTitanium = l == MAGNESIUM && !asked(l) && active[TITANIUM];
        if (!forTitanium && !asked(l)) {
            return on[l] ? L_DONE : L_OFF;
        }
        return equipmentAndSupplyState(l,busy,forTitanium);
    }

    int stateForME(int line) {
        int l = line + 1;
        int busy = 0;
        for (int n = 0; n < NODES; n++) if (NODE_LINE[n] == l) busy += stageBusy(n);
        return equipmentAndSupplyState(l,busy,false) & 255;
    }

    private int equipmentAndSupplyState(int l,int busy,boolean forTitanium) {
        if (lacks(l) >= 0) {
            return L_NO_MACHINE | lacks(l) << 8;
        }
        if (!formed || off()) {
            return L_STOPPED;
        }
        if (status == S_NO_ENERGY) {
            return L_NO_ENERGY;
        }
        if (stuck[l] >= STUCK) {
            return L_FULL;
        }
        if (l == STEEL && busy == 0) {
            return have[F_IRON] == 0 ? L_NO_IRON : coal() == 0 ? L_NO_COAL : L_WORK;
        }
        int lack = l == TITANIUM ? titaniumLacks()
                : l == ORES && queued[ORE_WASH] > 0 && !washWater() && stageBusy(ORE_WASH) == 0 ? L_NO_WATER : 0;
        if (lack > 0) {
            return lack;
        }
        for (int n = 0; n < NODES; n++) {
            if (NODE_LINE[n] == l && (info[P_SLOW] >> NODE_KIND[n] & 1) != 0 && queued[n] >= SLOW_QUEUE) {
                return L_SLOW | NODE_KIND[n] << 8;
            }
        }
        return busy == 0 ? L_IDLE : forTitanium ? L_FOR_TITANIUM : L_WORK;
    }

    /** The reagent the titanium line stands without (0 - none). */
    private int titaniumLacks() {
        if (queued[TI_REACT] > 0 && ticl4 < TICL4_RUN && stageBusy(TI_REACT) == 0) {
            if (coal() == 0) {
                return L_NO_COAL;
            }
            if (chlorine < 500 && stageBusy(TI_SALT) == 0) {
                return have[F_HALITE] + inReagents(F_HALITE) == 0 ? L_NO_HALITE : held(FluidRegistry.WATER) < com.sc.init.ModRecipesComponents.BRINE_WATER ? L_NO_WATER : lyeFull() ? L_LYE : 0;
            }
        }
        boolean coming = queued[MG_CRUSH] + queued[MG_BAKE] + queued[MG_CELL] + stageBusy(MG_CRUSH) + stageBusy(MG_BAKE) + stageBusy(MG_CELL) > 0;
        return ticl4 >= TICL4_RUN && have[F_MG] == 0 && inReagents(F_MG) == 0 && stageBusy(TI_BLAST) == 0 && !coming ? L_NO_MAGNESIUM : 0;
    }

    @Override
    public int[] extra() {
        return info;
    }

    // ------------------------------------------------------------------ NBT

    @Override
    public java.util.List<ItemStack> dropsOnBreak() {
        java.util.List<ItemStack> drops = super.dropsOnBreak();
        for (int l = 0; l < meLines(); l++) {
            int n = meJobs.produced(l) - meJobs.delivered(l);
            if (n > 0) {
                ItemStack stack = meLineItem(l).copy();
                stack.stackSize = n;
                drops.add(stack);
                meJobs.acknowledge(l, meJobs.ticket(l), meJobs.produced(l));
            }
        }
        return drops;
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        if (!nbt.hasKey("scFactoryAdv")) {
            return;
        }
        NBTTagCompound t = nbt.getCompoundTag("scFactoryAdv");
        orders.read(t);
        meJobs.read(t);
        chlorine = Math.max(0, t.getInteger("cl"));
        ticl4 = Math.max(0, t.getInteger("ti"));
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        NBTTagCompound t = new NBTTagCompound();
        orders.write(t);
        meJobs.write(t);
        t.setInteger("cl", chlorine);
        t.setInteger("ti", ticl4);
        nbt.setTag("scFactoryAdv", t);
    }
}
