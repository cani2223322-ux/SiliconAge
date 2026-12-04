package com.sc.tileentity;

import java.util.Iterator;
import java.util.Random;

import com.sc.block.BlockFactorySC;
import com.sc.energy.Tier;
import com.sc.init.ModBlocks;
import com.sc.init.ModFluids;
import com.sc.init.ModItems;
import com.sc.item.ItemToolSC;
import com.sc.machine.MachineRecipe;
import com.sc.machine.MachineType;
import com.sc.machine.RecipeRegistry;
import com.sc.machine.UpgradeType;
import com.sc.util.Material;
import com.sc.util.SCToolType;
import com.sc.util.SiliconMaterial;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTankInfo;

/**
 * The Electronics Plant's controller (2026-12-04): TileEntityFactorySC's box 5 x 3 x 5 (BlockFactorySC "factoryElec"), HV; silicon ingots in,
 * dies out. Nine operations (nodes) by eight kinds of machines, all of them needed, by the machines' own recipes, speed and EU/t: the wire
 * saw - the oxidation furnace - the coater - the stepper - the etching bath - the implanter - the furnace again (annealing) - the sputterer -
 * the dicing saw. A recipe for several wafers is worked out by the wafer.
 * <p>
 * The tools stand in their own slots (one in use, one spare), the fluids and gases in seven tanks; a tank takes one of the three dopants.
 * The plant halves the machines' defect chance. The stepper and the implanter heat up as they do alone: two Radiators in the walls (or the
 * machine's own Heat Sinks) keep one cool; with fewer it pauses and spoils twice as many wafers. NBT "scFactoryElec".
 */
public class TileEntityFactoryElecSC extends TileEntityFactorySC {

    /** The operations, in order; OUT - the outputs. */
    public static final int SAW = 0, OXIDIZE = 1, RESIST = 2, EXPOSE = 3, ETCH = 4, IMPLANT = 5, ANNEAL = 6, SPUTTER = 7, DICE = 8, NODES = 9;
    private static final int OUT = NODES;
    /** The kinds of machines. */
    private static final MachineType[] KIND = {MachineType.WIRE_SAW, MachineType.OXIDATION_FURNACE, MachineType.PHOTORESIST_COATER, MachineType.STEPPER,
            MachineType.ETCHING_BATH, MachineType.ION_IMPLANTER, MachineType.SPUTTERER, MachineType.DICING_SAW};
    public static final int KINDS = 8;
    private static final int[] NODE_KIND = {0, 1, 2, 3, 4, 5, 1, 6, 7};
    /** The cells: a kind's machine, the better stepper. */
    private static final int C_KIND = C_RADIATOR + 1, C_STEPPER_EV = C_KIND + KINDS;

    /** The tools: wire, photomask, target, blade - in use, then the spare ones. */
    public static final int TOOLS = 4, FIRST_TOOL = SLOTS, INGOTS = 6, OUTS = 8;
    private static final int[] NODE_TOOL = {0, -1, -1, 1, -1, -1, -1, 2, 3};

    public static final int WATER = 0, OXYGEN = 1, PHOTORESIST = 2, ARGON = 3, DEVELOPER = 4, HF = 5, DOPANT = 6, TANKS = 7;
    /** Less than this is little: two ingots' worth, or the last of a big tank. */
    private static final int[] LOW = {2400, 150, 800, 1280, 320, 400, 1600};
    /** Less of a dopant than one wafer takes is no use: another one may come in its place. */
    private static final int DREGS = 100;

    /** The screen's ints (info): the tanks, which dopant, the order, dies made of it, wafers spoilt, dies a minute, seconds of ingots left (-1:
     *  unknown), dies an ingot gives, radiators needed, machines without enough of them (bits of kinds). */
    public static final int I_DOPANT = TANKS, I_ORDER = TANKS + 1, I_MADE = TANKS + 2, I_LOST = TANKS + 3, I_RATE = TANKS + 4, I_LEFT = TANKS + 5,
            I_YIELD = TANKS + 6, I_SINKS = TANKS + 7, I_HOT = TANKS + 8, INFOS = TANKS + 9;

    private static final int ENERGY = 400000, SINKS = 2, HEAT_MAX = TileEntityMachineSC.getHeatCapacity(), WAFERS = 8, DIES = 8, WAFERS_MOST = 24,
            WAFERS_AHEAD = 4, JAM = 32, ORDER_MAX = 9984, RATE_SECONDS = 180;
    private static final float DEFECTS = 0.5F;
    private static final Random RAND = new Random();
    private static final int[] HATCH = new int[TOOLS * 2 + INGOTS + OUTS];

    static {
        for (int i = 0; i < HATCH.length; i++) {
            HATCH[i] = i < TOOLS * 2 ? FIRST_TOOL + i : i < TOOLS * 2 + INGOTS ? i - TOOLS * 2 : FIRST_OUT + i - TOOLS * 2 - INGOTS;
        }
    }

    private final int[] info = new int[INFOS];
    private final int[] ring = new int[RATE_SECONDS];
    private int head, second, running, jam;

    public TileEntityFactoryElecSC() {
        super(Tier.HV, SIDE, NODES, KINDS, SLOTS + TOOLS * 2);
    }

    @Override
    public BlockFactorySC wall() {
        return ModBlocks.factoryElec;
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

    // ------------------------------------------------------------------ the machines

    public static MachineType machineOf(int node) {
        return KIND[NODE_KIND[node]];
    }

    @Override
    int groupOf(MachineType t) {
        for (int k = 0; k < KINDS; k++) {
            if (KIND[k] == t || t == MachineType.STEPPER_EV && KIND[k] == MachineType.STEPPER) {
                return k;
            }
        }
        return -1;
    }

    @Override
    int machineCode(MachineType t) {
        int k = groupOf(t);
        return k < 0 ? C_WRONG | BAD : t == MachineType.STEPPER_EV ? C_STEPPER_EV : C_KIND + k;
    }

    @Override
    public MachineType machineAt(int code) {
        return code == C_STEPPER_EV ? MachineType.STEPPER_EV : code >= C_KIND && code < C_STEPPER_EV ? KIND[code - C_KIND] : null;
    }

    /** Machines of a kind in the box (the screen's count). */
    public int machines(int kind) {
        return count(C_KIND + kind) + (KIND[kind] == MachineType.STEPPER ? count(C_STEPPER_EV) : 0);
    }

    public static MachineType kind(int kind) {
        return KIND[kind];
    }

    @Override
    boolean equipped(int[] count) {
        for (int n : count) {
            if (n == 0) {
                return false;
            }
        }
        return true;
    }

    @Override
    public int stageCount(int node) {
        return stageCount[NODE_KIND[node]];
    }

    @Override
    int nodeOf(Station s) {
        return s.node;
    }

    // ------------------------------------------------------------------ the pieces and the recipes

    /** The operation a piece goes to: an ingot, a wafer at any step; OUT - none. */
    private static int nodeOf(ItemStack s) {
        int n = s == null || s.getItem() != ModItems.siliconMaterial ? -1 : s.getItemDamage() - SiliconMaterial.SI_INGOT.ordinal();
        return n >= 0 && n < NODES ? n : OUT;
    }

    private static ItemStack piece(int node) {
        return ModItems.siliconMaterial.stackOf(SiliconMaterial.values()[SiliconMaterial.SI_INGOT.ordinal() + node]);
    }

    @Override
    int next(Work w) {
        return nodeOf(w.stack);
    }

    @Override
    public ItemStack resultOf(int node, ItemStack in) {
        return piece(node + 1);
    }

    /** A machine's recipe for an operation: with the tool and the dopant that are there. */
    private MachineRecipe recipe(MachineType t, int node) {
        ItemStack in = piece(node), out = piece(node + 1), tool = tool(node);
        for (MachineRecipe r : RecipeRegistry.recipesFor(t)) {
            if (r.inputs.length > 0 && r.outputs.length > 0 && r.inputs[0].isItemEqual(in) && r.outputs[0].isItemEqual(out)
                    && (tool == null || r.inputs.length > 1 && r.inputs[1].getItem() == tool.getItem())
                    && (node != IMPLANT || r.fluidInputA != null && same(r.fluidInputA.getFluid(), dopant()))) {
                return r;
            }
        }
        return null;
    }

    /** What one piece of a recipe for several takes (rounded up). */
    private static int share(int n, MachineRecipe r) {
        int of = Math.max(1, r.inputs[0].stackSize);
        return (n + of - 1) / of;
    }

    // ------------------------------------------------------------------ the tools

    /** Which tool an operation needs (-1: none). */
    public static int toolOf(int node) {
        return NODE_TOOL[node];
    }

    public ItemStack tool(int node) {
        return NODE_TOOL[node] < 0 ? null : slots[FIRST_TOOL + NODE_TOOL[node]];
    }

    /** Uses a tool slot still holds. */
    public int uses(int column, boolean spare) {
        ItemStack s = slots[FIRST_TOOL + column + (spare ? TOOLS : 0)];
        return s == null ? 0 : s.getMaxDamage() - s.getItemDamage();
    }

    /** A tool's column (-1: no tool of the plant's). */
    private static int column(ItemStack s) {
        if (s == null || !(s.getItem() instanceof ItemToolSC)) {
            return -1;
        }
        SCToolType t = ((ItemToolSC) s.getItem()).getType();
        switch (t) {
            case DIAMOND_WIRE:
                return 0;
            case PHOTOMASK:
                return 1;
            case SPUTTER_TARGET_COPPER:
            case SPUTTER_TARGET_ALUMINIUM:
            case SPUTTER_TARGET_TUNGSTEN:
                return 2;
            case DIAMOND_BLADE:
                return 3;
            default:
                return -1;
        }
    }

    private void wear(int column) {
        int i = FIRST_TOOL + column;
        int worn = slots[i].getItemDamage() + 1;
        if (worn < slots[i].getMaxDamage()) {
            slots[i].setItemDamage(worn);
        } else {
            slots[i] = null;
            spare(column);
        }
    }

    /** The spare tool takes the empty place. */
    private void spare(int column) {
        int i = FIRST_TOOL + column;
        if (slots[i] == null && slots[i + TOOLS] != null) {
            slots[i] = slots[i + TOOLS];
            slots[i + TOOLS] = null;
            markDirty();
        }
    }

    // ------------------------------------------------------------------ the tanks

    private static Fluid dopant(int i) {
        return i == 1 ? ModFluids.bcl3 : i == 2 ? ModFluids.ash3 : ModFluids.ph3;
    }

    private Fluid dopant() {
        return dopant(info[I_DOPANT]);
    }

    /** What a tank is for. */
    public Fluid fluid(int tank) {
        switch (tank) {
            case WATER:
                return FluidRegistry.WATER;
            case OXYGEN:
                return ModFluids.oxygen;
            case PHOTORESIST:
                return ModFluids.photoresist;
            case ARGON:
                return ModFluids.argon;
            case DEVELOPER:
                return ModFluids.developer;
            case HF:
                return ModFluids.hf;
            default:
                return dopant();
        }
    }

    /** What a tank holds (null - nothing). */
    public FluidStack held(int tank) {
        return info[tank] <= 0 ? null : new FluidStack(fluid(tank), info[tank]);
    }

    public boolean low(int tank) {
        return info[tank] < LOW[tank];
    }

    /** By name: in a world with the same fluid of another mod the stacks hold one object, ModFluids another. */
    private static boolean same(Fluid a, Fluid b) {
        return a != null && b != null && a.getName().equals(b.getName());
    }

    /** The tank of a fluid (-1: none). */
    private int tank(Fluid f) {
        for (int t = 0; t < TANKS; t++) {
            if (same(f, fluid(t))) {
                return t;
            }
        }
        return -1;
    }

    private static int dopantOf(Fluid f) {
        for (int i = 0; i < 3; i++) {
            if (same(f, dopant(i))) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public boolean acceptsFluid(Fluid f) {
        return tank(f) >= 0 || dopantOf(f) >= 0 && info[DOPANT] < DREGS;
    }

    @Override
    public int fillInput(FluidStack f, boolean doFill) {
        if (f == null || !acceptsFluid(f.getFluid())) {
            return 0;
        }
        int t = tank(f.getFluid());
        boolean another = t < 0;
        t = another ? DOPANT : t;
        if (another && info[t] > 0 && f.amount < DREGS) {
            return 0; // a trickle of another dopant doesn't wash out what is there
        }
        int n = Math.max(0, Math.min(f.amount, tankCapacity() - (another ? 0 : info[t])));
        if (n > 0 && doFill) {
            if (another) {
                info[I_DOPANT] = dopantOf(f.getFluid());
                info[DOPANT] = 0;
            }
            info[t] += n;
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

    private boolean enough(FluidStack f, MachineRecipe r) {
        int t = f == null ? -1 : tank(f.getFluid());
        return f == null || t >= 0 && info[t] >= share(f.amount, r);
    }

    private void drain(FluidStack f, MachineRecipe r) {
        if (f != null) {
            int t = tank(f.getFluid()), n = share(f.amount, r);
            info[t] -= n;
            if (t == DOPANT && info[t] < n) {
                info[t] = 0; // not enough for another wafer: the tank is free for any dopant
            }
        }
    }

    /** What an operation stands without: a tank, TANKS + a tool's column, -1 - nothing (both sides). */
    public int lacks(int node) {
        if (NODE_TOOL[node] >= 0 && tool(node) == null) {
            return TANKS + NODE_TOOL[node];
        }
        MachineRecipe r = recipe(machineOf(node), node);
        return r == null ? -1 : !enough(r.fluidInputA, r) ? tank(r.fluidInputA.getFluid()) : !enough(r.fluidInputB, r) ? tank(r.fluidInputB.getFluid()) : -1;
    }

    /** The tanks an operation draws from (both sides). */
    public int[] tanksOf(int node) {
        MachineRecipe r = recipe(machineOf(node), node);
        int a = r == null || r.fluidInputA == null ? -1 : tank(r.fluidInputA.getFluid()), b = r == null || r.fluidInputB == null ? -1 : tank(r.fluidInputB.getFluid());
        return a < 0 ? new int[0] : b < 0 ? new int[]{a} : new int[]{a, b};
    }

    // ------------------------------------------------------------------ in and out

    @Override
    public boolean isItemValidForSlot(int i, ItemStack s) {
        if (i >= FIRST_TOOL) {
            return column(s) == (i - FIRST_TOOL) % TOOLS;
        }
        return i < IN_SLOTS ? i < INGOTS && nodeOf(s) != OUT : i >= FIRST_UPGRADE && super.isItemValidForSlot(i, s);
    }

    @Override
    boolean wants(ItemStack s) {
        return nodeOf(s) != OUT || column(s) >= 0;
    }

    /** The machines take the ingots and wafers out of the slots themselves. */
    @Override
    void pullInput() {
    }

    @Override
    boolean inputFor(int i, int node) {
        return nodeOf(slots[i]) == node;
    }

    @Override
    void insertOutput(ItemStack s) {
        merge(s, FIRST_OUT, FIRST_OUT + OUTS, OUTS);
        markDirty();
    }

    @Override
    boolean flushFinal() {
        jam = 0;
        for (Iterator<Work> it = work.iterator(); it.hasNext(); ) {
            Work w = it.next();
            if (next(w) == OUT) {
                insertOutput(w.stack);
                jam += w.stack.stackSize;
                if (w.stack.stackSize <= 0) {
                    it.remove();
                }
            }
        }
        return jam > 0;
    }

    // ------------------------------------------------------------------ the work

    /** Idle machines take a piece, the last operations first: the furnace anneals before it oxidizes. */
    @Override
    void dispatch() {
        for (int c = 0; c < TOOLS; c++) {
            spare(c);
        }
        for (Station st : stations) {
            if (st.job == null) {
                st.heat = Math.max(0, st.heat - 2);
                st.cooling &= st.heat > TileEntityMachineSC.HEAT_RESUME;
            }
        }
        for (int node = NODES - 1; node >= 0; node--) {
            if (node == DICE && jam >= JAM) {
                continue;
            }
            for (Station st : stations) {
                if (st.job == null && st.stage == NODE_KIND[node] && (node == SAW && !cuts() || !start(st, node))) {
                    break;
                }
            }
        }
    }

    /** Wafers of the operations from..to inside (an ingot being cut - as many as it gives). */
    private int wafers(int from, int to) {
        int n = 0;
        for (Work w : work) {
            n += next(w) >= Math.max(1, from) && next(w) <= to ? w.stack.stackSize : 0;
        }
        for (Station s : stations) {
            n += s.job == null || s.node < from || s.node > to ? 0 : s.node == SAW ? WAFERS : 1;
        }
        return n;
    }

    /** Another ingot is wanted: the order isn't covered, the stepper will soon be out of wafers. */
    private boolean cuts() {
        int all = wafers(SAW, DICE);
        return (info[I_ORDER] == 0 || info[I_MADE] + all * DIES < info[I_ORDER]) && all + WAFERS <= WAFERS_MOST
                && wafers(SAW, EXPOSE) - stageBusy(EXPOSE) < WAFERS_AHEAD * stageCount(EXPOSE);
    }

    /** One piece for an operation: of those inside, then of the slots. */
    private ItemStack piece(int node, boolean take) {
        for (Iterator<Work> it = work.iterator(); it.hasNext(); ) {
            Work w = it.next();
            if (next(w) == node) {
                ItemStack one = take ? w.stack.splitStack(1) : w.stack;
                if (w.stack.stackSize <= 0) {
                    it.remove();
                }
                return one;
            }
        }
        for (int i = 0; i < INGOTS; i++) {
            if (inputFor(i, node)) {
                return take ? decrStackSize(i, 1) : slots[i];
            }
        }
        return null;
    }

    private boolean start(Station st, int node) {
        if (piece(node, false) == null || NODE_TOOL[node] >= 0 && tool(node) == null) {
            return false;
        }
        MachineRecipe r = recipe(st.type, node);
        if (r == null || !enough(r.fluidInputA, r) || !enough(r.fluidInputB, r)) {
            return false;
        }
        drain(r.fluidInputA, r);
        drain(r.fluidInputB, r);
        if (NODE_TOOL[node] >= 0) {
            wear(NODE_TOOL[node]);
        }
        begin(st, r, piece(node, true));
        st.node = node;
        st.total = Math.max(1, share(st.total, r));
        st.overheated = st.cooling;
        return true;
    }

    /** The stepper and the implanter heat up like the machines alone (TileEntityMachineSC): with both radiators - not at all. */
    @Override
    boolean runs(Station s) {
        if (!s.type.heatCapable || s.sinks >= SINKS) {
            s.heat = 0;
            s.cooling = false;
            return true;
        }
        if (s.heat >= HEAT_MAX || s.cooling && s.heat > TileEntityMachineSC.HEAT_RESUME) {
            s.cooling = s.overheated = true;
            s.heat -= 2;
            return false;
        }
        s.cooling = false;
        s.heat += s.sinks == 0 || worldObj.getTotalWorldTime() % 3 == 0 ? 1 : 0;
        return true;
    }

    private float defect(Station s, MachineRecipe r, boolean overheated) {
        net.minecraft.tileentity.TileEntity te = worldObj.getTileEntity(s.x, s.y, s.z);
        int quality = te instanceof TileEntityMachineSC ? ((TileEntityMachineSC) te).upgradeCount(UpgradeType.QUALITY) : 0;
        return Math.min(1F, r.defectChance * (overheated ? 2 : 1)) * DEFECTS * (float) Math.pow(0.5, quality);
    }

    @Override
    void finish(Station st) {
        ItemStack job = st.job;
        MachineRecipe r = st.recipe != null ? st.recipe : recipe(st.type, st.node);
        st.job = null;
        st.progress = 0;
        markDirty();
        if (r == null) {
            addWork(job, -1);
        } else if (RAND.nextFloat() < defect(st, r, st.overheated)) {
            info[I_LOST] += st.node == SAW ? WAFERS : 1;
            addWork(ModItems.dust.stackOf(Material.SCRAP), -1);
        } else {
            ItemStack out = r.outputs[0].copy();
            out.stackSize = Math.max(1, out.stackSize / Math.max(1, r.inputs[0].stackSize));
            if (st.node == DICE) {
                second += out.stackSize;
                processed += out.stackSize;
                info[I_MADE] += info[I_ORDER] > 0 ? out.stackSize : 0;
            }
            addWork(out, -1);
        }
    }

    // ------------------------------------------------------------------ the numbers, once a second

    @Override
    void measure() {
        measureMachines();
        int radiators = count(C_RADIATOR), need = 0, hot = 0;
        for (Station s : stations) {
            if (s.type.heatCapable) {
                net.minecraft.tileentity.TileEntity te = worldObj.getTileEntity(s.x, s.y, s.z);
                int own = te instanceof TileEntityMachineSC ? Math.min(SINKS, ((TileEntityMachineSC) te).upgradeCount(UpgradeType.HEAT_SINK)) : 0;
                int given = Math.min(SINKS - own, radiators);
                radiators -= given;
                need += SINKS - own;
                s.sinks = own + given;
                hot |= s.sinks < SINKS ? 1 << s.stage : 0;
            }
        }
        info[I_SINKS] = need;
        info[I_HOT] = hot;
        head = (head + 1) % RATE_SECONDS;
        ring[head] = second;
        second = 0;
        int made = sum(ring);
        running = made == 0 ? 0 : Math.min(RATE_SECONDS, running + 1);
        info[I_RATE] = made == 0 ? 0 : Math.max(1, made * 60 / Math.max(60, running));
        recount();
    }

    /** The queues, what an ingot gives, how long the ingots last. */
    @Override
    void recount() {
        java.util.Arrays.fill(queued, 0);
        for (Work w : work) {
            queue(next(w), w.stack);
        }
        for (int i = 0; i < INGOTS; i++) {
            queue(nodeOf(slots[i]), slots[i]);
        }
        double yield = WAFERS * DIES;
        int slowest = 0;
        slowStage = -1;
        for (int node = 0; node < NODES && formed; node++) {
            for (Station s : stations) {
                if (s.stage == NODE_KIND[node]) {
                    MachineRecipe r = recipe(s.type, node);
                    if (r != null) {
                        net.minecraft.tileentity.TileEntity te = worldObj.getTileEntity(s.x, s.y, s.z);
                        int ticks = te instanceof TileEntityMachineSC ? share(((TileEntityMachineSC) te).effectiveTicks(r, upgradeCount(UpgradeType.OVERCLOCKER)), r) : 0;
                        yield *= 1 - defect(s, r, s.type.heatCapable && s.sinks < SINKS);
                        ticks = ticks * (node == SAW ? 1 : WAFERS) / stageCount(node);
                        slowStage = ticks > slowest ? node : slowStage;
                        slowest = Math.max(slowest, ticks);
                    }
                    break;
                }
            }
        }
        info[I_YIELD] = formed ? (int) Math.round(yield) : 0;
        info[I_LEFT] = !formed || off() || queued[SAW] == 0 ? -1 : (int) Math.min(Integer.MAX_VALUE / 4, (long) queued[SAW] * slowest / 20);
    }

    private void queue(int node, ItemStack s) {
        if (node < NODES) {
            queued[node] += s.stackSize;
        }
    }

    /** The order grows or shrinks by `by`; none left - dies without end. */
    public void changeOrder(int by) {
        info[I_ORDER] = Math.max(0, Math.min(ORDER_MAX, info[I_ORDER] + by));
        info[I_MADE] = info[I_ORDER] == 0 ? 0 : info[I_MADE];
        markDirty();
    }

    /** An operation's machine has too few radiators (both sides). */
    public boolean heats(int node) {
        return (info[I_HOT] >> NODE_KIND[node] & 1) != 0;
    }

    /** It has an order and the order is done (both sides). */
    public boolean ordered() {
        return info[I_ORDER] > 0 && info[I_MADE] >= info[I_ORDER];
    }

    // ------------------------------------------------------------------ NBT

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        NBTTagCompound t = nbt.getCompoundTag("scFactoryElec");
        int[] mb = t.getIntArray("mb");
        for (int i = 0; i < TANKS; i++) {
            info[i] = i < mb.length ? Math.max(0, mb[i]) : 0;
        }
        info[I_DOPANT] = Math.max(0, Math.min(2, t.getInteger("dopant")));
        info[I_ORDER] = Math.max(0, Math.min(ORDER_MAX, t.getInteger("order")));
        info[I_MADE] = t.getInteger("made");
        info[I_LOST] = t.getInteger("lost");
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        NBTTagCompound t = new NBTTagCompound();
        t.setIntArray("mb", java.util.Arrays.copyOf(info, TANKS));
        t.setInteger("dopant", info[I_DOPANT]);
        t.setInteger("order", info[I_ORDER]);
        t.setInteger("made", info[I_MADE]);
        t.setInteger("lost", info[I_LOST]);
        nbt.setTag("scFactoryElec", t);
    }
}
