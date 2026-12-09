package com.sc.tileentity;

import java.util.Iterator;
import java.util.List;
import java.util.Random;

import com.sc.block.BlockFactorySC;
import com.sc.energy.Tier;
import com.sc.init.ModBlocks;
import com.sc.init.ModFluids;
import com.sc.init.ModItems;
import com.sc.machine.MachineRecipe;
import com.sc.machine.MachineType;
import com.sc.machine.RecipeRegistry;
import com.sc.util.Material;
import com.sc.util.OreEntry;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTankInfo;

/**
 * The Chemical Plant's controller (2026-12-04): TileEntityFactorySC's box 5 x 3 x 5 (BlockFactorySC "factoryChem"), HV; the fluids and gases
 * the Electronics Plants take. Seven lines (FactoryLinesSC), a fluid each, with a switch and a stock to keep. Four kinds of machines work by
 * their own recipes, speed and EU/t; what one makes for another stays inside. A machine goes to the line whose stock is the emptiest.
 * <p>
 * Some recipes give two things at once. Each by-product has a switch: its full tank lets the rest out, or the machine waits until the player
 * empties it (the plates - their output slots). One platinum dust is enough for CATALYST runs of the refinery.
 * <p>
 * A fluid hatch against another plant's one gives it all it takes, water too; for a pipe one fluid is chosen (TileEntityFactoryHatchSC.fluid).
 * NBT "scFactoryChem".
 */
public class TileEntityFactoryChemSC extends TileEntityFactoryNodesSC implements FactoryLinesSC, FactoryMeSC {

    /** The fluids: water, the lines' products (line + 1), the by-products; after TANKS - what only the machines inside use. */
    public static final int WATER = 0, OXYGEN = 1, ARGON = 2, RESIST = 3, DEVELOPER = 4, HF = 5, BCL3 = 6, HCL = 7, LYE = 8, CHLORINE = 9, TANKS = 10,
            HYDROGEN = 10, FLUORINE = 11, OIL = 12, FLUIDS = 13, LINES = 7;
    /** The operations. */
    public static final int AIR = 0, BRINE = 1, SALT = 2, LITHIUM = 3, DEVELOP = 4, ACID = 5, DOPE = 6, BURN = 7, COAL = 8, REFINE = 9, NODES = 10;
    /** The materials, a column of the input slots each. */
    public static final int M_HALITE = 0, M_COAL = 1, M_LITHIUM = 2, M_PLATINUM = 3, MATERIALS = 4, INPUTS = 8, OUTS = 8;
    public static final MachineType[] MACHINES = {MachineType.CHEM_REACTOR, MachineType.CHLOR_ALKALI_ELECTROLYZER, MachineType.AIR_SEPARATOR,
            MachineType.REFINERY};
    private static final int[] NODE_KIND = {2, 1, 1, 1, 0, 0, 0, 0, 0, 3}, NODE_MATERIAL = {-1, M_HALITE, M_HALITE, M_LITHIUM, -1, -1, M_HALITE, -1, M_COAL, M_PLATINUM},
            NODE_FLUID = {OXYGEN, LYE, HYDROGEN, FLUORINE, DEVELOPER, HF, BCL3, HCL, OIL, RESIST};
    /** What makes a fluid (both by-products of the brine - one operation). */
    private static final int[] MAKER = {-1, AIR, AIR, REFINE, DEVELOP, ACID, DOPE, BURN, BRINE, BRINE, SALT, LITHIUM, COAL};

    /** The by-products with a switch: these tanks, then the plates. */
    private static final int[] SPILLS = {OXYGEN, ARGON, LYE, CHLORINE};
    public static final int PLATES = SPILLS.length, SWITCHES = PLATES + 1;
    /** own(): the switches, then the hatches' fluids. */
    public static final int OWN_HATCH = SWITCHES;

    /** The screen's ints: the fluids, which by-products wait (bits), runs left of the platinum, the energy, the lines. */
    public static final int I_WAIT = FLUIDS, I_CATALYST = FLUIDS + 1, P_NEED = FLUIDS + 2, P_INCOME = FLUIDS + 3, FIRST_LINE = FLUIDS + 4,
            INFOS = FIRST_LINE + LINES * LINE_INFOS;
    /** A line's state; the bits from the 8th - what of. */
    public static final int L_OFF = 0, L_FULL = 1, L_STOPPED = 2, L_NOENERGY = 3, L_PLATES = 4, L_WAIT = 5, L_LACKS = 6, L_QUEUE = 7, L_WORK = 8;

    private static final int ENERGY = 400000, BUCKET = 1000, CATALYST = 4, RATE_SECONDS = 120, GIVE_INTERVAL = 10, GIVE = 1000;
    /** Made ahead of what stays inside; water the plant keeps for itself. */
    private static final int AHEAD = 2000, OWN_WATER = 4000;
    private static final int[] TARGETS = {16, 16, 8, 8, 8, 16, 8}, HATCH = new int[INPUTS + OUTS];
    private static final Random RAND = new Random();

    static {
        for (int i = 0; i < HATCH.length; i++) {
            HATCH[i] = i < INPUTS ? i : FIRST_OUT + i - INPUTS;
        }
    }

    private final int[] info = new int[INFOS];
    private final boolean[] on = {true, true, true, true, true, true, false};
    private final int[] target = TARGETS.clone();
    private final MachineRecipe[] recipes = new MachineRecipe[NODES];
    /** Each recipe's fluids: in A, in B, out A, out B (-1 - none of the plant's). */
    private final int[][] flows = new int[NODES][];
    /** The fluids with what the machines are making now. */
    private final int[] soon = new int[FLUIDS];
    private final int[][] ring = new int[LINES][RATE_SECONDS];
    private final int[] second = new int[LINES], running = new int[LINES];
    /** When each operation began last: of equally wanted ones the longest idle goes first. */
    private final int[] began = new int[NODES], wanted = new int[NODES];
    /** How empty each line's stock is in quarters, 0..3 (4 - it needs nothing). */
    private final int[] empty = new int[LINES];
    private final java.util.Map<Integer, Integer> known = new java.util.HashMap<Integer, Integer>();
    private static ItemStack[][] samples;
    private int head, begun, capacity;
    private boolean jam;

    public TileEntityFactoryChemSC() {
        super(Tier.HV, SIDE, MACHINES, NODE_KIND, SLOTS);
        info[I_WAIT] = 1 << PLATES;
    }

    @Override
    public BlockFactorySC wall() {
        return ModBlocks.factoryChem;
    }

    @Override
    public com.sc.util.SoundsSC.Loop sound() {
        return com.sc.util.SoundsSC.FACTORY_CHEM;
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
    public int[] extra() {
        return info;
    }

    public int info(int what) {
        return info[what];
    }

    @Override
    public int info(int line, int what) {
        return info[FIRST_LINE + line * LINE_INFOS + what];
    }

    // ------------------------------------------------------------------ the fluids and the materials

    public static Fluid fluid(int f) {
        switch (f) {
            case WATER:
                return FluidRegistry.WATER;
            case OXYGEN:
                return ModFluids.oxygen;
            case ARGON:
                return ModFluids.argon;
            case RESIST:
                return ModFluids.photoresist;
            case DEVELOPER:
                return ModFluids.developer;
            case HF:
                return ModFluids.hf;
            case BCL3:
                return ModFluids.bcl3;
            case HCL:
                return ModFluids.hcl;
            case LYE:
                return ModFluids.naoh;
            case CHLORINE:
                return ModFluids.chlorine;
            case HYDROGEN:
                return ModFluids.hydrogen;
            case FLUORINE:
                return ModFluids.fluorine;
            default:
                return ModFluids.crudeOil;
        }
    }

    /** By name: in a world with the same fluid of another mod the stacks hold one object, ModFluids another. @return -1: none of the plant's */
    public static int index(FluidStack f) {
        for (int i = 0; i < FLUIDS && f != null; i++) {
            if (f.getFluid() != null && f.getFluid().getName().equals(fluid(i).getName())) {
                return i;
            }
        }
        return -1;
    }

    /** What a tank holds (null - nothing). */
    public FluidStack held(int f) {
        return info[f] <= 0 ? null : new FluidStack(fluid(f), info[f]);
    }

    /**
     * A material's items, the first its picture and the main one. 2026-12-09 (the user's word): lithium dust (an ingot through the
     * Crusher does too) is the main lithium, the crushed ore still goes in.
     */
    public static ItemStack[] samples(int material) {
        if (samples == null) {
            samples = new ItemStack[][]{{new ItemStack(ModBlocks.oreSC, 1, OreEntry.HALITE.meta())}, {new ItemStack(Items.coal)},
                    {ModItems.dust.stackOf(Material.LITHIUM), ModItems.crushedOre.stackOf(Material.LITHIUM)},
                    {ModItems.dust.stackOf(Material.PLATINUM)}};
        }
        return samples[material];
    }

    public static ItemStack sample(int material) {
        return samples(material)[0].copy();
    }

    /** The material's name with what else goes in for it: «Пыль лития / Дроблёная литиевая руда». */
    public static String materialName(int material) {
        StringBuilder b = new StringBuilder();
        for (ItemStack s : samples(material)) {
            b.append(b.length() == 0 ? "" : " / ").append(s.getDisplayName());
        }
        return b.toString();
    }

    /** -1: no material of the plant's. */
    private int material(ItemStack s) {
        if (s == null) {
            return -1;
        }
        int key = net.minecraft.item.Item.getIdFromItem(s.getItem()) << 16 | s.getItemDamage() & 0xFFFF;
        Integer m = known.get(key);
        if (m == null) {
            m = -1;
            for (int i = 0; i < MATERIALS && m < 0; i++) {
                for (ItemStack k : samples(i)) {
                    m = m < 0 && MachineRecipe.isSameIngredient(s, k) ? i : m;
                }
            }
            known.put(key, m);
        }
        return m;
    }

    public int stock(int material) {
        int n = 0;
        for (int i = material; i < INPUTS; i += MATERIALS) {
            n += slots[i] == null ? 0 : slots[i].stackSize;
        }
        return n;
    }

    /** The material an operation takes (-1: none). */
    public static int materialOf(int node) {
        return NODE_MATERIAL[node];
    }

    /** What an operation is for. */
    public static int fluidOf(int node) {
        return NODE_FLUID[node];
    }

    /** An operation's recipe of its machine (both sides; null - taken away by another mod). */
    public MachineRecipe recipe(int node) {
        for (MachineRecipe r : recipes[node] != null ? java.util.Collections.<MachineRecipe>emptyList() : RecipeRegistry.recipesFor(machineOf(node))) {
            int m = NODE_MATERIAL[node];
            if ((index(r.fluidOutputA) == NODE_FLUID[node] || index(r.fluidOutputB) == NODE_FLUID[node])
                    && (m < 0 ? r.inputs.length == 0 && (node != AIR || r.fluidInputA == null) : r.inputs.length == 1 && material(r.inputs[0]) == m)) {
                recipes[node] = r;
                flows[node] = new int[]{index(r.fluidInputA), index(r.fluidInputB), index(r.fluidOutputA), index(r.fluidOutputB)};
                break;
            }
        }
        return recipes[node];
    }

    @Override
    public boolean acceptsFluid(Fluid f) {
        return f == FluidRegistry.WATER;
    }

    @Override
    public int fillInput(FluidStack f, boolean doFill) {
        int n = f == null || !acceptsFluid(f.getFluid()) ? 0 : Math.max(0, Math.min(f.amount, tankCapacity() - info[WATER]));
        if (n > 0 && doFill) {
            info[WATER] += n;
            markDirty();
        }
        return n;
    }

    @Override
    public FluidTankInfo[] tankInfo() {
        FluidTankInfo[] all = new FluidTankInfo[TANKS];
        for (int t = 0; t < TANKS; t++) {
            all[t] = new FluidTankInfo(held(t), tankCapacity());
        }
        return all;
    }

    /** For a pipe that takes whatever there is - the fluid chosen for the hatch only. */
    @Override
    FluidStack given(TileEntityFactoryHatchSC hatch) {
        return hatch.fluid() <= WATER || hatch.fluid() >= TANKS ? null : held(hatch.fluid());
    }

    @Override
    FluidStack give(TileEntityFactoryHatchSC hatch, FluidStack want, boolean doDrain) {
        int f = index(want), n = f <= WATER || f >= TANKS || hatch.fluid() != 0 && hatch.fluid() != f ? 0 : Math.min(want.amount, info[f]);
        if (n <= 0) {
            return null;
        }
        if (doDrain) {
            info[f] -= n;
            markDirty();
        }
        return new FluidStack(want, n);
    }

    @Override
    public void updateEntity() {
        super.updateEntity();
        if (worldObj != null && !worldObj.isRemote && formed && worldObj.getTotalWorldTime() % GIVE_INTERVAL == 0) {
            giveNeighbours();
        }
    }

    /** Hatch to hatch: another plant's fluid hatch touching ours gets what it takes. */
    private void giveNeighbours() {
        for (int i = 0; i < hatchCount(); i++) {
            int[] h = hatch(i);
            TileEntityFactoryHatchSC mine = h[3] == 0 || h[4] == TileEntityFactoryHatchSC.MODE_IN ? null : hatchTile(h);
            if (mine == null) {
                continue;
            }
            for (ForgeDirection d : ForgeDirection.VALID_DIRECTIONS) {
                int x = h[0] + d.offsetX, y = h[1] + d.offsetY, z = h[2] + d.offsetZ;
                TileEntity te = worldObj.blockExists(x, y, z) ? worldObj.getTileEntity(x, y, z) : null;
                if (!(te instanceof TileEntityFactoryHatchSC)) {
                    continue;
                }
                TileEntityFactorySC other = ((TileEntityFactoryHatchSC) te).link().controller();
                int only = mine.fluid();
                for (int f = 0; f < TANKS && other != null && !(other instanceof TileEntityFactoryChemSC); f++) {
                    int n = Math.min(GIVE, info[f] - (f == WATER ? OWN_WATER : 0));
                    if (n > 0 && (only == 0 || only == f)) {
                        info[f] -= ((TileEntityFactoryHatchSC) te).fill(d.getOpposite(), new FluidStack(fluid(f), n), true);
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ the screen's buttons

    @Override
    public void toggleLine(int line) {
        if (line >= 0 && line < LINES) {
            on[line] = !on[line];
            recount();
            markDirty();
        }
    }

    /** The stock grows or shrinks by a bucket, with Shift by four. */
    @Override
    public void changeOrder(int line, int by) {
        if (line >= 0 && line < LINES) {
            target[line] = Math.max(1, Math.min(tankCapacity() / BUCKET, target[line] + by / 16));
            recount();
            markDirty();
        }
    }

    /** A by-product's switch (both sides): its machine waits for room - or the rest is let out. */
    public boolean waits(int spill) {
        return (info[I_WAIT] >> spill & 1) != 0;
    }

    @Override
    public void own(int what) {
        if (what >= 0 && what < SWITCHES) {
            info[I_WAIT] ^= 1 << what;
            markDirty();
        } else if (what >= OWN_HATCH && what - OWN_HATCH < hatchCount()) {
            int[] h = hatch(what - OWN_HATCH);
            TileEntityFactoryHatchSC hatch = hatchTile(h);
            if (h[3] != 0 && hatch != null) {
                hatch.setFluid((hatch.fluid() + 1) % TANKS);
            }
        }
    }

    // ------------------------------------------------------------------ the ME network (FactoryMeSC)

    @Override
    public int meLines() {
        return LINES;
    }

    @Override
    public Fluid meLineFluid(int line) {
        return fluid(line + 1);
    }

    @Override
    public boolean meLineOn(int line) {
        return line >= 0 && line < LINES && on[line];
    }

    @Override
    public void meSetLineOn(int line, boolean v) {
        if (line >= 0 && line < LINES && on[line] != v) {
            toggleLine(line);
        }
    }

    @Override
    public int meStock(int line) {
        return line >= 0 && line < LINES ? info[line + 1] : 0;
    }

    @Override
    public int meTake(int line, int mb, boolean doTake) {
        int n = line >= 0 && line < LINES ? Math.max(0, Math.min(mb, info[line + 1])) : 0;
        if (n > 0 && doTake) {
            info[line + 1] -= n;
            markDirty();
        }
        return n;
    }

    @Override
    public int meMaterials() {
        return MATERIALS;
    }

    @Override
    public ItemStack meMaterial(int m) {
        return sample(m);
    }

    @Override
    public ItemStack[] meMaterialVariants(int m) {
        return copies(samples(m));
    }

    static ItemStack[] copies(ItemStack[] a) {
        ItemStack[] c = new ItemStack[a.length];
        for (int i = 0; i < a.length; i++) {
            c[i] = a[i].copy();
        }
        return c;
    }

    @Override
    public int meMaterialStock(int m) {
        return stock(m);
    }

    @Override
    public void meOffer(ItemStack s) {
        int m = material(s);
        if (m >= 0) {
            merge(s, m, m + 1, 1);
            merge(s, m + MATERIALS, m + MATERIALS + 1, 1);
        }
    }

    @Override
    public boolean meWorking() {
        return formed && !off();
    }

    // ------------------------------------------------------------------ in and out

    @Override
    public int inputs() {
        return INPUTS;
    }

    @Override
    public boolean isItemValidForSlot(int i, ItemStack s) {
        return i < IN_SLOTS ? i < INPUTS && material(s) == i % MATERIALS : i >= FIRST_UPGRADE && super.isItemValidForSlot(i, s);
    }

    @Override
    boolean wants(ItemStack s) {
        return material(s) >= 0;
    }

    @Override
    void pullInput() {
    }

    @Override
    int next(Work w) {
        return NODES;
    }

    @Override
    void insertOutput(ItemStack s) {
        merge(s, FIRST_OUT, FIRST_OUT + OUTS, OUTS);
    }

    /** The plates go out; no room - they wait, or are thrown away. */
    @Override
    boolean flushFinal() {
        jam = false;
        for (Iterator<Work> it = work.iterator(); it.hasNext(); ) {
            Work w = it.next();
            insertOutput(w.stack);
            if (w.stack.stackSize <= 0 || !waits(PLATES) && material(w.stack) < 0) {
                it.remove();
            } else {
                jam = true;
            }
        }
        return jam;
    }

    /** Nothing to take out of the machines: what they hold is fluids. */
    @Override
    public void take(int stage, EntityPlayer p) {
    }

    /** A job has its material in it (the platinum stays in the refinery). */
    private static boolean carries(int node) {
        return NODE_MATERIAL[node] >= 0 && NODE_MATERIAL[node] != M_PLATINUM;
    }

    @Override
    void drops(Station s, List<ItemStack> to) {
        if (carries(s.node)) {
            super.drops(s, to);
        }
    }

    /** A machine is gone: what it took comes back. */
    @Override
    void giveBack(Station s) {
        MachineRecipe r = recipe(s.node);
        if (r != null) {
            store(r.fluidInputA);
            store(r.fluidInputB);
        }
        info[I_CATALYST] += s.node == REFINE ? 1 : 0;
        if (carries(s.node)) {
            int m = NODE_MATERIAL[s.node];
            merge(s.job, m, m + 1, 1);
            merge(s.job, m + MATERIALS, m + MATERIALS + 1, 1);
            addWork(s.job, -1);
        }
    }

    private void store(FluidStack f) {
        int i = index(f);
        if (i >= 0) {                                              // the trace of deuterium goes off with the air
            info[i] = Math.max(info[i], Math.min(tankCapacity(), info[i] + f.amount));
        }
    }

    // ------------------------------------------------------------------ the work

    private void foresee() {
        capacity = tankCapacity();
        System.arraycopy(info, 0, soon, 0, FLUIDS);
        for (Station s : stations) {
            if (s.job != null) {
                expect(s.node);
            }
        }
    }

    private void expect(int node) {
        for (int k = 2; k < 4 && recipe(node) != null; k++) {
            if (flows[node][k] >= 0) {
                soon[flows[node][k]] += flow(node, k).amount;
            }
        }
    }

    /** A recipe's fluid, by its place in `flows`. */
    private FluidStack flow(int node, int k) {
        MachineRecipe r = recipes[node];
        return k == 0 ? r.fluidInputA : k == 1 ? r.fluidInputB : k == 2 ? r.fluidOutputA : r.fluidOutputB;
    }

    /** An operation's next portion of fluid f fits into its tank. */
    private boolean room(int node, int f) {
        int k = flows[node][2] == f ? 2 : 3;
        return flows[node][k] != f || soon[f] + flow(node, k).amount <= capacity;
    }

    /** The line's stock isn't full and what comes next fits. */
    private boolean needs(int line) {
        int node = MAKER[line + 1];
        return on[line] && recipe(node) != null && soon[line + 1] < target[line] * BUCKET && room(node, line + 1);
    }

    /** How badly an operation is wanted: the emptiest stock it works for in quarters, 0..3 (4 - not wanted). */
    private int want(int node) {
        int best = 4;
        for (int l = 0; l < LINES; l++) {
            if (empty[l] < best && serves(node, MAKER[l + 1])) {
                best = empty[l];
            }
        }
        return best;
    }

    /** `node` is `last` or makes what it, or what makes for it, is short of. */
    private boolean serves(int node, int last) {
        for (int k = 0; k < 2 && node != last && recipe(last) != null; k++) {
            int i = flows[last][k];
            if (i > WATER && soon[i] < AHEAD && serves(node, MAKER[i])) {
                return true;
            }
        }
        return node == last;
    }

    /** What an operation can't start without: a line's state with what of (-1: it can). The fluids the machines inside make - not counted. */
    private int lacks(int node) {
        MachineRecipe r = recipe(node);
        if (r == null) {
            return L_STOPPED;
        }
        int m = NODE_MATERIAL[node];
        if (m >= 0 && (m != M_PLATINUM || info[I_CATALYST] == 0) && stock(m) < r.inputs[0].stackSize) {
            return L_LACKS | m << 8;
        }
        if (!enough(node, true)) {
            return L_LACKS | MATERIALS << 8;
        }
        if (node == REFINE && jam && waits(PLATES)) {
            return L_PLATES;
        }
        for (int s = 0; s < PLATES; s++) {
            if (waits(s) && !room(node, SPILLS[s])) {
                return L_WAIT | SPILLS[s] << 8;
            }
        }
        return -1;
    }

    /** There are enough of its fluids; `water` - only water is looked at. */
    private boolean enough(int node, boolean water) {
        for (int k = 0; k < 2; k++) {
            if (flows[node][k] >= 0 && (flows[node][k] == WATER || !water) && !enough(node, k)) {
                return false;
            }
        }
        return true;
    }

    private boolean enough(int node, int k) {
        return info[flows[node][k]] >= flow(node, k).amount;
    }

    /** The fluids an operation would take are being saved up for one that waits longer (it takes two, and the others would snatch one). */
    private boolean saved(int node) {
        for (int o = 0; o < NODES; o++) {
            if (wanted[o] <= wanted[node] && began[o] < began[node] && recipe(o) != null && rivals(node, o) && !enough(o, false)
                    && (state(o) & 255) >= L_QUEUE) {
                return true;
            }
        }
        return false;
    }

    /** They take the same fluid, and after `node` there is too little of it for `o`. */
    private boolean rivals(int node, int o) {
        for (int k = 0; k < 4; k++) {
            int f = flows[node][k / 2];
            if (f > WATER && f == flows[o][k % 2] && info[f] - flow(node, k / 2).amount < flow(o, k % 2).amount) {
                return true;
            }
        }
        return false;
    }

    private void lookAhead() {
        foresee();
        for (int l = 0; l < LINES; l++) {
            empty[l] = needs(l) ? soon[l + 1] * 4 / (target[l] * BUCKET) : 4;
        }
        for (int node = 0; node < NODES; node++) {
            wanted[node] = want(node);
        }
    }

    @Override
    void dispatch() {
        boolean looked = false;
        for (Station st : stations) {
            if (st.job != null) {
                continue;
            }
            if (!looked) {
                looked = true;
                lookAhead();
            }
            int best = -1, most = 4;
            for (int node = 0; node < NODES; node++) {
                int w = NODE_KIND[node] == st.stage ? wanted[node] : 4;
                if (w < 4 && (w < most || w == most && began[node] < began[best]) && lacks(node) < 0 && enough(node, false) && !saved(node)) {
                    best = node;
                    most = w;
                }
            }
            if (best >= 0) {
                start(st, best);
                looked = false;
            }
        }
    }

    private void start(Station st, int node) {
        MachineRecipe r = recipe(node);
        began[node] = ++begun;
        for (int k = 0; k < 2; k++) {
            if (flows[node][k] >= 0) {
                info[flows[node][k]] -= flow(node, k).amount;
            }
        }
        int m = NODE_MATERIAL[node];
        ItemStack job = m < 0 ? null : new ItemStack(sample(m).getItem(), 0, sample(m).getItemDamage());
        if (m == M_PLATINUM && info[I_CATALYST] > 0) {
            info[I_CATALYST]--;
        } else if (m >= 0) {
            for (int i = m; i < INPUTS && job.stackSize < r.inputs[0].stackSize; i += MATERIALS) {
                ItemStack part = decrStackSize(i, r.inputs[0].stackSize - job.stackSize);
                job.stackSize += part == null ? 0 : part.stackSize;
            }
            info[I_CATALYST] += m == M_PLATINUM ? CATALYST - 1 : 0;
        }
        begin(st, r, carries(node) ? job : new ItemStack(Items.bucket));      // a fluid has no piece of its own: the job is only a mark
        st.node = node;
    }

    @Override
    void finish(Station st) {
        MachineRecipe r = recipe(st.node);
        st.job = null;
        st.progress = 0;
        if (r != null && RAND.nextFloat() >= defect(st, r, false)) {
            store(r.fluidOutputA);
            store(r.fluidOutputB);
            for (ItemStack o : r.outputs) {
                addWork(o, -1);
            }
            for (int k = 0; k < 2; k++) {
                FluidStack f = k == 0 ? r.fluidOutputA : r.fluidOutputB;
                int l = index(f) - 1;
                if (l >= 0 && l < LINES) {
                    second[l] += f.amount;
                    processed += f.amount;
                }
            }
        }
        markDirty();
    }

    // ------------------------------------------------------------------ the numbers, once a second

    @Override
    void measure() {
        measureMachines();
        head = (head + 1) % RATE_SECONDS;
        for (int l = 0; l < LINES; l++) {
            ring[l][head] = second[l];
            second[l] = 0;
            int made = sum(ring[l]);
            running[l] = made == 0 ? 0 : Math.min(RATE_SECONDS, running[l] + 1);
            info[FIRST_LINE + l * LINE_INFOS + INFO_RATE] = made == 0 ? 0 : (int) ((long) made * 60 / Math.max(60, running[l]));
        }
        recount();
    }

    @Override
    void recount() {
        foresee();
        info[P_NEED] = needShown;
        info[P_INCOME] = incomeShown;
        for (int l = 0; l < LINES; l++) {
            int at = FIRST_LINE + l * LINE_INFOS;
            info[at + INFO_ON] = on[l] ? 1 : 0;
            info[at + INFO_ORDER] = Math.min(target[l], tankCapacity() / BUCKET);
            info[at + INFO_MADE] = Math.min(info[at + INFO_ORDER], (info[l + 1] + BUCKET / 2) / BUCKET);
            boolean full = info[l + 1] >= target[l] * BUCKET || !needs(l) && stageBusy(MAKER[l + 1]) == 0;
            int s = !on[l] ? L_OFF : !formed || off() ? L_STOPPED : full ? L_FULL : state(MAKER[l + 1]);
            info[at + INFO_STATE] = s == L_WORK && status == S_NO_ENERGY ? L_NOENERGY : s;
        }
    }

    /** What holds an operation: itself, then what makes the fluids it is short of. */
    private int state(int node) {
        if (stageBusy(node) > 0) {
            return L_WORK;
        }
        int s = lacks(node);
        if (s >= 0) {
            return s;
        }
        s = L_QUEUE | NODE_KIND[node] << 8;
        for (int k = 0; k < 2; k++) {
            if (flows[node][k] > WATER && !enough(node, k)) {
                int of = state(MAKER[flows[node][k]]);
                s = (of & 255) < L_QUEUE || (s & 255) == L_QUEUE ? of : s;       // what stops it counts more than what works
            }
        }
        return s;
    }

    // ------------------------------------------------------------------ NBT

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        if (!nbt.hasKey("scFactoryChem")) {
            return;
        }
        NBTTagCompound t = nbt.getCompoundTag("scFactoryChem");
        int[] mb = t.getIntArray("mb"), keep = t.getIntArray("keep");
        for (int f = 0; f < FLUIDS; f++) {
            info[f] = f < mb.length ? Math.max(0, mb[f]) : 0;
        }
        for (int l = 0; l < LINES; l++) {
            on[l] = (t.getInteger("on") >> l & 1) != 0;
            target[l] = l < keep.length ? Math.max(1, keep[l]) : TARGETS[l];
        }
        info[I_WAIT] = t.getInteger("wait");
        info[I_CATALYST] = Math.max(0, t.getInteger("catalyst"));
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        NBTTagCompound t = new NBTTagCompound();
        int bits = 0;
        for (int l = 0; l < LINES; l++) {
            bits |= on[l] ? 1 << l : 0;
        }
        t.setIntArray("mb", java.util.Arrays.copyOf(info, FLUIDS));
        t.setIntArray("keep", target.clone());
        t.setInteger("on", bits);
        t.setInteger("wait", info[I_WAIT]);
        t.setInteger("catalyst", info[I_CATALYST]);
        nbt.setTag("scFactoryChem", t);
    }
}
