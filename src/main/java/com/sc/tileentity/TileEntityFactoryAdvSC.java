package com.sc.tileentity;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import com.sc.energy.Tier;
import com.sc.init.ModBlocks;
import com.sc.init.ModFluids;
import com.sc.init.ModItems;
import com.sc.machine.MachineRecipe;
import com.sc.machine.MachineType;
import com.sc.machine.RecipeRegistry;
import com.sc.machine.UpgradeType;
import com.sc.util.Material;
import com.sc.util.OreEntry;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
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
public class TileEntityFactoryAdvSC extends TileEntityFactorySC {

    public static final int SIDE_ADV = 7;
    public static final float BONUS_ADV = 0.20F;
    /** Coal and halite have slots of their own, after the ordinary plant's. */
    public static final int REAGENTS = 4, COAL_SLOTS = 2, FIRST_REAGENT = SLOTS;

    public static final int ORES = 0, MAGNESIUM = 1, ALUMINIUM = 2, STEEL = 3, TITANIUM = 4, LINES = 5;

    /** The machine kinds (groups of stations). */
    public static final int K_CRUSHER = 0, K_WASHER = 1, K_CENTRIFUGE = 2, K_FURNACE = 3, K_KILN = 4, K_CELL = 5, K_REACTOR = 6, K_BLAST = 7, KINDS = 8;
    private static final MachineType[] TYPES = {MachineType.CRUSHER, MachineType.ORE_WASHER, MachineType.CENTRIFUGE, MachineType.ELECTRIC_FURNACE,
            MachineType.KILN, MachineType.CHLOR_ALKALI_ELECTROLYZER, MachineType.CHEM_REACTOR, MachineType.BLAST_FURNACE};
    private static final int[] CODES = {C_CRUSHER, C_WASHER, C_CENTRIFUGE, C_FURNACE, C_KILN, C_CELL, C_REACTOR, C_BLAST};

    /** The nodes: one job of one line. */
    public static final int ORE_CRUSH = 0, ORE_WASH = 1, ORE_SPIN = 2, ORE_SMELT = 3, MG_CRUSH = 4, MG_BAKE = 5, MG_CELL = 6, AL_CRUSH = 7, AL_SPIN = 8,
            AL_CELL = 9, ST_COAL = 10, ST_BLAST = 11, TI_CRUSH = 12, TI_SPIN = 13, TI_REACT = 14, TI_BLAST = 15, TI_SALT = 16, NODES = 17;
    private static final int OUT = NODES;
    private static final int[] NODE_LINE = {ORES, ORES, ORES, ORES, MAGNESIUM, MAGNESIUM, MAGNESIUM, ALUMINIUM, ALUMINIUM, ALUMINIUM, STEEL, STEEL,
            TITANIUM, TITANIUM, TITANIUM, TITANIUM, TITANIUM};
    private static final int[] NODE_KIND = {K_CRUSHER, K_WASHER, K_CENTRIFUGE, K_FURNACE, K_CRUSHER, K_KILN, K_CELL, K_CRUSHER, K_CENTRIFUGE, K_CELL,
            K_CRUSHER, K_BLAST, K_CRUSHER, K_CENTRIFUGE, K_REACTOR, K_BLAST, K_CELL};
    /** What a line can't do without. */
    private static final int[][] NEEDS = {{K_CRUSHER}, {K_CRUSHER, K_KILN, K_CELL}, {K_CRUSHER, K_CENTRIFUGE, K_CELL}, {K_CRUSHER, K_BLAST},
            {K_CRUSHER, K_CENTRIFUGE, K_KILN, K_CELL, K_REACTOR, K_BLAST}};

    /** What an item is here. */
    private static final int F_OTHER = 0, F_ORE = 1, F_CRUSHED = 2, F_DUST = 3, F_COAL = 4, F_CARBON = 5, F_HALITE = 6, F_IRON = 7, F_MG = 8, FORMS = 9;
    /** The most of a reagent the plant holds (0 - no limit), and the line it is counted to. */
    private static final int[] KEEP = {0, 0, 0, 0, 16, 16, 16, 64, 32}, HOME = {0, 0, 0, 0, STEEL, STEEL, TITANIUM, ORES, MAGNESIUM};

    /** A line's state: what the screen says about it; SLOW and NO_MACHINE carry the kind in the next byte. */
    public static final int L_OFF = 0, L_DONE = 1, L_NO_MACHINE = 2, L_STOPPED = 3, L_NO_ENERGY = 4, L_FULL = 5, L_NO_COAL = 6, L_NO_HALITE = 7,
            L_NO_WATER = 8, L_NO_MAGNESIUM = 9, L_NO_IRON = 10, L_LYE = 11, L_SLOW = 12, L_WORK = 13, L_IDLE = 14, L_FOR_TITANIUM = 15;
    public static final int INFO_ON = 0, INFO_STATE = 1, INFO_RATE = 2, INFO_ORDER = 3, INFO_MADE = 4, INFO_LEFT = 5, INFO_LEFT_OF = 6, INFOS = 7,
            P_NEED = LINES * INFOS, P_INCOME = P_NEED + 1, P_CHLORINE = P_NEED + 2, P_TICL4 = P_NEED + 3, P_SLOW = P_NEED + 4, EXTRA = P_NEED + 5;
    /** What runs out first (INFO_LEFT_OF). */
    public static final int LEFT_ORE = 0, LEFT_HALITE = 1, LEFT_COAL = 2, LEFT_MAGNESITE = 3;

    private static final int ENERGY = 400000, GAS = 2000, TICL4_INGOT = 500, QUEUE = 16, BACKLOG = 64, SLOW_QUEUE = 8, STUCK = 32, SLOTS_PER_KIND = 3,
            ORDER_MAX = 9984;
    private static final int[] HATCH = new int[REAGENTS + IN_SLOTS + OUT_SLOTS];

    static {
        for (int i = 0; i < HATCH.length; i++) {
            HATCH[i] = i < REAGENTS ? FIRST_REAGENT + i : i - REAGENTS;
        }
    }

    // ------------------------------------------------------------------ state

    private final boolean[] on = {true, true, true, false, true};
    private final int[] order = new int[LINES], made = new int[LINES];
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
    private int formsKey = -1;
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

    @Override
    int groupOf(MachineType t) {
        if (t == MachineType.INDUCTION_FURNACE) {
            return K_FURNACE;
        }
        for (int k = 0; k < KINDS; k++) {
            if (TYPES[k] == t) {
                return k;
            }
        }
        return -1;
    }

    @Override
    int machineCode(MachineType t) {
        int k = groupOf(t);
        return t == MachineType.INDUCTION_FURNACE ? C_INDUCTION : k < 0 ? C_WRONG | BAD : CODES[k];
    }

    public static int lineOf(int node) {
        return NODE_LINE[node];
    }

    public static int kindOf(int node) {
        return NODE_KIND[node];
    }

    public static MachineType typeOf(int kind) {
        return TYPES[kind];
    }

    public static int codeOf(int kind) {
        return CODES[kind];
    }

    /** A value of a line for the screen (INFO_*). */
    public int info(int line, int what) {
        return info[line * INFOS + what];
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
        if (formsKey != routeKey) {
            formsKey = routeKey;
            forms.clear();
        }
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
        if (is(s, ModItems.ingot.stackOf(Material.MAGNESIUM))) {
            return F_MG;
        }
        if (hasOrePrefix(s, "ore")) {
            MachineRecipe r = recipe(ORE_CRUSH, s);
            return r == null || r.outputs.length == 0 ? F_OTHER : F_ORE | metal(r.outputs[0], false) << 4;
        }
        if (hasOrePrefix(s, "crushed")) {
            int l = metal(s, false);
            return F_CRUSHED | (l == ORES || recipe(l == MAGNESIUM ? MG_BAKE : l == ALUMINIUM ? AL_SPIN : TI_SPIN, s) == null ? ORES : l) << 4;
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
                return !active[l] ? OUT : l == MAGNESIUM ? MG_CRUSH : l == ALUMINIUM ? AL_CRUSH : l == TITANIUM ? TI_CRUSH : ORE_CRUSH;
            case F_CRUSHED:
                if (l != ORES) {
                    return l == MAGNESIUM ? MG_BAKE : l == ALUMINIUM ? AL_SPIN : TI_SPIN;
                }
                if (!active[ORES]) {
                    return OUT;
                }
                if (stageCount[K_WASHER] > 0 && washWater() && recipe(ORE_WASH, s) != null) {
                    return ORE_WASH;
                }
                if (stageCount[K_CENTRIFUGE] > 0 && recipe(ORE_SPIN, s) != null) {
                    return ORE_SPIN;
                }
                return smelts(s) ? ORE_SMELT : OUT;
            case F_DUST:
                return l == MAGNESIUM ? MG_CELL : l == ALUMINIUM ? AL_CELL : l == TITANIUM ? TI_REACT : active[ORES] && smelts(s) ? ORE_SMELT : OUT;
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

    private boolean smelts(ItemStack s) {
        ItemStack r = stageCount[K_FURNACE] > 0 ? TileEntityMachineSC.smeltResult(s) : null;
        return r != null && hasOrePrefix(r, "ingot");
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
        return RecipeRegistry.findMatch(TYPES[NODE_KIND[node]], carbon == null ? new ItemStack[]{in} : new ItemStack[]{in, carbon},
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

    /** The line rests: its product doesn't fit, or only titanium needs it and has enough. */
    private boolean resting(int line) {
        return stuck[line] >= STUCK || line == MAGNESIUM && !asked(MAGNESIUM) && have[F_MG] >= KEEP[F_MG];
    }

    /** Switched on and its order isn't done. */
    private boolean asked(int line) {
        return on[line] && !ordered(line);
    }

    /** It has an order and the order is done. */
    private boolean ordered(int line) {
        return order[line] > 0 && made[line] >= order[line];
    }

    /** The kind a line lacks (-1: none). */
    private int lacks(int line) {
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
            reagent(0, COAL_SLOTS, 8);
        }
        if (active[TITANIUM] && have[F_HALITE] < 4) {
            reagent(COAL_SLOTS, REAGENTS, 4);
        }
        passStuck = false;
        for (int i = 0; i < IN_SLOTS; i++) {
            ItemStack s = slots[i];
            if (s == null) {
                continue;
            }
            int form = form(s), f = form & 15, node = filtered(s) ? OUT : route(s, form);
            if (node != OUT && (f == F_COAL || f == F_CARBON || f == F_HALITE)) {
                toReagents(s, f);
                node = OUT;                                      // what their slots can't take goes on
            }
            if (node == OUT) {
                insertOutput(s);
                passStuck |= s.stackSize > 0;
            } else {
                int line = NODE_LINE[node];
                if (most > 0 && !resting(line) && waiting[node] < (KEEP[f] > 0 ? KEEP[f] : QUEUE + 4 * chainBoost)
                        && backlog[line] < BACKLOG + 8 * chainBoost) {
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
    private void reagent(int from, int to, int n) {
        for (int i = FIRST_REAGENT + from; i < FIRST_REAGENT + to; i++) {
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

    /** As much as fits into the coal / halite slots; the rest stays in `s`. */
    private void toReagents(ItemStack s, int f) {
        int from = FIRST_REAGENT + (f == F_HALITE ? COAL_SLOTS : 0), to = FIRST_REAGENT + (f == F_HALITE ? REAGENTS : COAL_SLOTS);
        for (int pass = 0; pass < 2; pass++) {
            for (int i = from; i < to && s.stackSize > 0; i++) {
                if (pass == 0 && same(slots[i], s)) {
                    int n = Math.min(s.stackSize, s.getMaxStackSize() - slots[i].stackSize);
                    slots[i].stackSize += n;
                    s.stackSize -= n;
                } else if (pass == 1 && slots[i] == null) {
                    slots[i] = s.splitStack(Math.min(s.stackSize, s.getMaxStackSize()));
                }
            }
        }
        markDirty();
    }

    /** Room in the coal / halite slots. */
    private boolean reagentRoom(ItemStack s, int f) {
        for (int i = f == F_HALITE ? COAL_SLOTS : 0; i < (f == F_HALITE ? REAGENTS : COAL_SLOTS); i++) {
            ItemStack h = slots[FIRST_REAGENT + i];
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
        if (f == F_COAL || f == F_CARBON || f == F_HALITE) {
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
            return i < FIRST_REAGENT + COAL_SLOTS ? f == F_COAL || f == F_CARBON : f == F_HALITE;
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
        return f != null && f.amount + 500 > tankCapacity() && count(C_DISPOSAL) == 0;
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
        TileEntity te = worldObj.getTileEntity(st.x, st.y, st.z);
        TileEntityMachineSC m = te instanceof TileEntityMachineSC ? (TileEntityMachineSC) te : null;
        int need = 1, ticks, extra = upgradeCount(UpgradeType.OVERCLOCKER);
        Work side = null;
        if (node == ORE_SMELT) {
            ticks = m != null ? m.smeltTicks(extra) : TileEntityMachineSC.configTicks(TileEntityMachineSC.SMELT_TICKS);
        } else {
            MachineRecipe r = recipe(node, w.stack);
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
            if (r.fluidInputA != null) {
                drain(r.fluidInputA);
            }
            ticks = m != null ? m.effectiveTicks(r, extra) : TileEntityMachineSC.configTicks(r.ticks);
        }
        st.node = node;
        st.job = w.stack.splitStack(need);
        st.with = side == null ? null : side.stack.splitStack(1);
        waiting[node] -= need;
        use(w);
        use(side);
        st.progress = 0;
        st.total = Math.max(1, ticks);
        st.eu = Math.max(1, m != null ? m.effectiveEuPerTick(extra) : TileEntityMachineSC.configEuPerTick(st.type));
        markDirty();
        return true;
    }

    @Override
    void finish(Station st) {
        ItemStack job = st.job;
        int node = st.node, line = NODE_LINE[node];
        MachineRecipe r = recipe(node, job);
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
                    made(line, out.stackSize);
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
        made[line] += order[line] > 0 ? n : 0;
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

    public void toggleLine(int line) {
        if (line < 0 || line >= LINES) {
            return;
        }
        if (ordered(line)) {                                     // a done order is taken off with the switch
            order[line] = 0;
            made[line] = 0;
        }
        on[line] = !on[line];
        changed();
    }

    /** The order grows or shrinks by `by`; none left - made without end. */
    public void changeOrder(int line, int by) {
        if (line < 0 || line >= LINES) {
            return;
        }
        order[line] = Math.max(0, Math.min(ORDER_MAX, order[line] + by));
        made[line] = order[line] == 0 ? 0 : made[line];
        changed();
    }

    private void changed() {
        refreshLines();
        tally();
        markDirty();
    }

    @Override
    public void take(int node, EntityPlayer p) {
        for (Station s : stations) {
            if (s.job != null && s.node == node) {
                p.inventory.addItemStackToInventory(s.job);
                if (s.with != null) {
                    p.inventory.addItemStackToInventory(s.with);
                }
                giveBack(s);
                s.job = null;
                s.with = null;
                s.progress = 0;
            }
        }
        for (Iterator<Work> it = work.iterator(); it.hasNext(); ) {
            Work w = it.next();
            if (next(w) == node) {
                p.inventory.addItemStackToInventory(w.stack);
                if (w.stack.stackSize <= 0) {
                    it.remove();
                }
            }
        }
        for (int i = 0; i < IN_SLOTS; i++) {
            if (slots[i] != null && !filtered(slots[i]) && route(slots[i], form(slots[i])) == node) {
                p.inventory.addItemStackToInventory(slots[i]);
                if (slots[i].stackSize <= 0) {
                    slots[i] = null;
                }
            }
        }
        tally();
        markDirty();
    }

    // ------------------------------------------------------------------ the numbers, once a second

    @Override
    public int stageCount(int node) {
        return stageCount[NODE_KIND[node]];
    }

    @Override
    public int stageBusy(int node) {
        int n = 0;
        for (Station s : stations) {
            n += s.job != null && s.node == node ? 1 : 0;
        }
        return n;
    }

    @Override
    Station firstBusy(int node) {
        for (Station s : stations) {
            if (s.job != null && s.node == node) {
                return s;
            }
        }
        return null;
    }

    @Override
    void measure() {
        int extra = upgradeCount(UpgradeType.OVERCLOCKER), boost = 0;
        long eu = 0;
        for (Station s : stations) {
            TileEntity te = worldObj.getTileEntity(s.x, s.y, s.z);
            if (te instanceof TileEntityMachineSC) {
                boost = Math.max(boost, ((TileEntityMachineSC) te).overclockers(extra));
                eu += ((TileEntityMachineSC) te).effectiveEuPerTick(extra);
            }
        }
        chainBoost = boost;
        workBuffer = (int) Math.min(Integer.MAX_VALUE / 4, eu * 2);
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
        int n = 0;
        for (int v : ring[line]) {
            n += v;
        }
        return n;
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
            int at = l * INFOS, busy = 0;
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

    private int inReagents(int from, int to) {
        int n = 0;
        for (int i = FIRST_REAGENT + from; i < FIRST_REAGENT + to; i++) {
            n += slots[i] == null ? 0 : slots[i].stackSize;
        }
        return n;
    }

    private int coal() {
        return inReagents(0, COAL_SLOTS) + have[F_COAL] + have[F_CARBON];
    }

    /** How long the line's materials last at this pace, and which runs out first. */
    private void left(int l, int at) {
        int none = Integer.MAX_VALUE, gas = ticl4 / TICL4_INGOT;
        int[] amount = {none, none, none, none};
        if (l == TITANIUM) {
            amount[LEFT_ORE] = queued[TI_CRUSH] * 2 + queued[TI_SPIN] + queued[TI_REACT] + gas;
            amount[LEFT_HALITE] = inReagents(COAL_SLOTS, REAGENTS) + have[F_HALITE] + chlorine / 500 + gas;
            amount[LEFT_COAL] = coal() + gas;
            amount[LEFT_MAGNESITE] = queued[MG_CRUSH] + (queued[MG_BAKE] + queued[MG_CELL] + have[F_MG]) / 2;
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
        int lack = l == TITANIUM ? titaniumLacks() : 0;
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
        if (queued[TI_REACT] > 0 && ticl4 < TICL4_INGOT && stageBusy(TI_REACT) == 0) {
            if (coal() == 0) {
                return L_NO_COAL;
            }
            if (chlorine < 500 && stageBusy(TI_SALT) == 0) {
                return have[F_HALITE] + inReagents(COAL_SLOTS, REAGENTS) == 0 ? L_NO_HALITE : !washWater() ? L_NO_WATER : lyeFull() ? L_LYE : 0;
            }
        }
        boolean coming = queued[MG_CRUSH] + queued[MG_BAKE] + queued[MG_CELL] + stageBusy(MG_CRUSH) + stageBusy(MG_BAKE) + stageBusy(MG_CELL) > 0;
        return ticl4 >= TICL4_INGOT && have[F_MG] < 2 && stageBusy(TI_BLAST) == 0 && !coming ? L_NO_MAGNESIUM : 0;
    }

    @Override
    public int extraInts() {
        return EXTRA;
    }

    @Override
    public void writeExtra(int[] to, int at) {
        System.arraycopy(info, 0, to, at, EXTRA);
    }

    @Override
    public void readExtra(int i, int value) {
        info[i] = value;
    }

    // ------------------------------------------------------------------ NBT

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        if (!nbt.hasKey("scFactoryAdv")) {
            return;
        }
        NBTTagCompound t = nbt.getCompoundTag("scFactoryAdv");
        int[] o = t.getIntArray("order"), m = t.getIntArray("made");
        for (int l = 0; l < LINES; l++) {
            on[l] = (t.getInteger("on") >> l & 1) != 0;
            order[l] = l < o.length ? Math.max(0, Math.min(ORDER_MAX, o[l])) : 0;
            made[l] = l < m.length ? m[l] : 0;
        }
        chlorine = Math.max(0, t.getInteger("cl"));
        ticl4 = Math.max(0, t.getInteger("ti"));
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        NBTTagCompound t = new NBTTagCompound();
        int bits = 0;
        for (int l = 0; l < LINES; l++) {
            bits |= on[l] ? 1 << l : 0;
        }
        t.setInteger("on", bits);
        t.setIntArray("order", order.clone());
        t.setIntArray("made", made.clone());
        t.setInteger("cl", chlorine);
        t.setInteger("ti", ticl4);
        nbt.setTag("scFactoryAdv", t);
    }
}
