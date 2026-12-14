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
 * <p>
 * The Improved Electronics Plant (TileEntityFactoryElecAdvSC) goes on from the dies: the kinds of machines, the operations and the tools are
 * each plant's own (the constructor).
 */
public class TileEntityFactoryElecSC extends TileEntityFactoryNodesSC {

    /** The operations, in order; OUT - the outputs. */
    public static final int SAW = 0, OXIDIZE = 1, RESIST = 2, EXPOSE = 3, ETCH = 4, IMPLANT = 5, ANNEAL = 6, SPUTTER = 7, DICE = 8, NODES = 9;
    static final int OUT = NODES;
    /** The kinds of machines. */
    public static final MachineType[] MACHINES = {MachineType.WIRE_SAW, MachineType.OXIDATION_FURNACE, MachineType.PHOTORESIST_COATER, MachineType.STEPPER,
            MachineType.ETCHING_BATH, MachineType.ION_IMPLANTER, MachineType.SPUTTERER, MachineType.DICING_SAW};
    public static final int KINDS = MACHINES.length;
    private static final int[] NODE_KIND = {0, 1, 2, 3, 4, 5, 1, 6, 7};

    /** The tools: wire, photomask, target, blade - in use, then the spare ones. */
    public static final int TOOLS = 4, FIRST_TOOL = SLOTS, INGOTS = 6, OUTS = 8;
    private static final int[] NODE_TOOL = {0, -1, -1, 1, -1, -1, -1, 2, 3}, HATCH = hatch(TOOLS, INGOTS);

    public static final int WATER = 0, OXYGEN = 1, PHOTORESIST = 2, ARGON = 3, DEVELOPER = 4, HF = 5, DOPANT = 6, TANKS = 7;
    /** Less than this is little: two ingots' worth, or the last of a big tank. */
    private static final int[] LOW = {2400, 150, 800, 1280, 320, 400, 1600};
    /** Less of a dopant than one wafer takes is no use: another one may come in its place. */
    private static final int DREGS = 100;

    /** The screen's ints (info): the tanks, which dopant, the order, dies made of it, wafers spoilt, dies a minute, seconds of ingots left (-1:
     *  unknown), dies an ingot gives, radiators needed, machines without enough of them (bits of kinds). */
    public static final int I_DOPANT = TANKS, I_ORDER = TANKS + 1, I_MADE = TANKS + 2, I_LOST = TANKS + 3, I_RATE = TANKS + 4, I_LEFT = TANKS + 5,
            I_YIELD = TANKS + 6, I_SINKS = TANKS + 7, I_HOT = TANKS + 8, INFOS = TANKS + 9;

    private static final int ENERGY = 400000, SINKS = 2, HEAT_MAX = TileEntityMachineSC.getHeatCapacity(), WAFERS_MOST = 24,
            WAFERS_AHEAD = 4, JAM = 32;
    static final int WAFERS = 8, DIES = 8, ORDER_MAX = 9984, RATE_SECONDS = 180;
    private static final float DEFECTS = 0.5F;
    private static final Random RAND = new Random();

    /** What each piece is, by operation (shared: not to be changed). */
    private static ItemStack[] pieces;

    /** The tool of each operation; how many tools and input slots it has. */
    private final int[] nodeTool;
    private final int tools, ins;
    final int[] info;
    private final int[] ring = new int[RATE_SECONDS];
    private int head, second, running, jam;

    public TileEntityFactoryElecSC() {
        this(SIDE, MACHINES, NODE_KIND, NODE_TOOL, TOOLS, INGOTS, INFOS);
    }

    TileEntityFactoryElecSC(int side, MachineType[] kinds, int[] nodeKind, int[] nodeTool, int tools, int ins, int infos) {
        super(Tier.HV, side, kinds, nodeKind, SLOTS + tools * 2);
        this.nodeTool = nodeTool;
        this.tools = tools;
        this.ins = ins;
        info = new int[infos];
    }

    /** A hatch's slots: the tools, the inputs, the outputs. */
    static int[] hatch(int tools, int ins) {
        int[] all = new int[tools * 2 + ins + OUTS];
        for (int i = 0; i < all.length; i++) {
            all[i] = i < tools * 2 ? FIRST_TOOL + i : i < tools * 2 + ins ? i - tools * 2 : FIRST_OUT + i - tools * 2 - ins;
        }
        return all;
    }

    /** How many tools and input slots it has. */
    public int tools() {
        return tools;
    }

    public int inputs() {
        return ins;
    }

    @Override
    public BlockFactorySC wall() {
        return ModBlocks.factoryElec;
    }

    @Override
    public com.sc.util.SoundsSC.Loop sound() {
        return com.sc.util.SoundsSC.FACTORY_ELEC;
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

    public int kindOf(int node) {
        return nodeKind[node];
    }

    /** The better stepper is a stepper too; its cell's code comes after the last kind's. */
    @Override
    int groupOf(MachineType t) {
        return super.groupOf(t == MachineType.STEPPER_EV ? MachineType.STEPPER : t);
    }

    @Override
    int machineCode(MachineType t) {
        return t == MachineType.STEPPER_EV ? C_KIND + kinds.length : super.machineCode(t);
    }

    @Override
    public MachineType machineAt(int code) {
        return code == C_KIND + kinds.length ? MachineType.STEPPER_EV : super.machineAt(code);
    }

    @Override
    public int machines(int kind) {
        return super.machines(kind) + (kinds[kind] == MachineType.STEPPER ? count(C_KIND + kinds.length) : 0);
    }

    // ------------------------------------------------------------------ the pieces and the recipes

    /** The operation a piece goes to: an ingot, a wafer at any step; OUT - none. */
    static int nodeOf(ItemStack s) {
        int n = s == null || s.getItem() != ModItems.siliconMaterial ? -1 : s.getItemDamage() - SiliconMaterial.SI_INGOT.ordinal();
        return n >= 0 && n < NODES ? n : OUT;
    }

    private static ItemStack piece(int node) {
        if (pieces == null) {
            ItemStack[] all = new ItemStack[NODES + 1];
            for (int i = 0; i < all.length; i++) {
                all[i] = ModItems.siliconMaterial.stackOf(SiliconMaterial.values()[SiliconMaterial.SI_INGOT.ordinal() + i]);
            }
            pieces = all;
        }
        return pieces[node];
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
    MachineRecipe recipe(MachineType t, int node) {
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
    public int toolOf(int node) {
        return nodeTool[node];
    }

    public ItemStack tool(int node) {
        return nodeTool[node] < 0 ? null : slots[FIRST_TOOL + nodeTool[node]];
    }

    /** Uses a tool slot still holds. */
    public int uses(int column, boolean spare) {
        ItemStack s = slots[FIRST_TOOL + column + (spare ? tools : 0)];
        return s == null ? 0 : s.getMaxDamage() - s.getItemDamage();
    }

    /** A tool's column (-1: no tool of the plant's). */
    int column(ItemStack s) {
        int c = s == null || !(s.getItem() instanceof ItemToolSC) ? -1 : column(((ItemToolSC) s.getItem()).getType());
        return c < tools ? c : -1;
    }

    private static int column(SCToolType t) {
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
            case MOLD_LEAD_FRAME_3:
                return 4;
            case MOLD_LEAD_FRAME_16:
                return 5;
            case MOLD_LEAD_FRAME_40:
                return 6;
            case EUV_MASK:
                return 7;
            default:
                return -1;
        }
    }

    void wear(int column) {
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
        if (slots[i] == null && slots[i + tools] != null) {
            slots[i] = slots[i + tools];
            slots[i + tools] = null;
            markDirty();
        }
    }

    /** Bitmask of tool columns (0..tools-1) required to produce line `line`. */
    public int meToolMask(int line) {
        return line == 0 ? 0x0F : 0;
    }

    /** Whether the active (`spare=false`) or spare (`spare=true`) slot for `column` holds a tool. */
    public boolean meHasTool(int column, boolean spare) {
        if (column < 0 || column >= tools) {
            return false;
        }
        return slots[FIRST_TOOL + column + (spare ? tools : 0)] != null;
    }

    /** Places one fresh tool into the empty active or spare slot for `column`; returns true if placed. */
    public boolean meInsertTool(int column, boolean spare, ItemStack stack) {
        if (column < 0 || column >= tools || stack == null || stack.stackSize <= 0 || column(stack) != column) {
            return false;
        }
        int slot = FIRST_TOOL + column + (spare ? tools : 0);
        if (slots[slot] != null) {
            return false;
        }
        ItemStack one = stack.copy();
        one.stackSize = 1;
        slots[slot] = one;
        stack.stackSize--;
        if (!spare) {
            // already in active slot
        } else {
            spare(column);
        }
        markDirty();
        return true;
    }

    /** Sample fresh tool item for column 0..6 (`sputterVariant`: 0=Cu, 1=Al, 2=W for column 2). */
    public static ItemStack meToolSample(int column, int sputterVariant) {
        SCToolType type;
        switch (column) {
            case 0:
                type = SCToolType.DIAMOND_WIRE;
                break;
            case 1:
                type = SCToolType.PHOTOMASK;
                break;
            case 2:
                type = sputterVariant == 1 ? SCToolType.SPUTTER_TARGET_ALUMINIUM
                        : sputterVariant == 2 ? SCToolType.SPUTTER_TARGET_TUNGSTEN : SCToolType.SPUTTER_TARGET_COPPER;
                break;
            case 3:
                type = SCToolType.DIAMOND_BLADE;
                break;
            case 4:
                type = SCToolType.MOLD_LEAD_FRAME_3;
                break;
            case 5:
                type = SCToolType.MOLD_LEAD_FRAME_16;
                break;
            case 6:
                type = SCToolType.MOLD_LEAD_FRAME_40;
                break;
            case 7:
                type = SCToolType.EUV_MASK;
                break;
            default:
                return null;
        }
        ItemToolSC item = ModItems.TOOLS.get(type);
        return item == null ? null : new ItemStack(item, 1, 0);
    }

    @Override
    int groupState(int line) {
        if (!formed() || off()) {
            return TileEntityFactoryAdvSC.L_STOPPED;
        }
        if (status == S_NO_ENERGY) {
            return TileEntityFactoryAdvSC.L_NO_ENERGY;
        }
        if (jam > 0) {
            return TileEntityFactoryAdvSC.L_FULL;
        }
        if (groupJobs.needs(line + 1)) {
            return TileEntityFactoryAdvSC.L_WORK;
        }
        return TileEntityFactoryAdvSC.L_OFF;
    }

    @Override
    int groupLack(int line) {
        for (int node = 0; node < NODES; node++) {
            int l = lacks(node);
            if (l >= 0) {
                return l;
            }
        }
        if (queued[SAW] == 0 && wafers(SAW, DICE) == 0) {
            return TileEntityFactoryElecAdvSC.LACK_MATERIAL + TileEntityFactoryElecAdvSC.M_INGOT;
        }
        return -1;
    }

    @Override
    public int meLines() {
        return 1;
    }

    @Override
    public ItemStack meLineItem(int line) {
        return line == 0 ? piece(OUT).copy() : null;
    }

    @Override
    public int meMaterials() {
        return 1;
    }

    @Override
    public ItemStack meMaterial(int material) {
        return material == 0 ? piece(SAW).copy() : null;
    }

    @Override
    int meOutputEnd() {
        return FIRST_OUT + OUTS;
    }

    @Override
    public Fluid[] meFeedFluids() {
        Fluid[] fluids = new Fluid[TANKS + 2];
        for (int tank = 0; tank < TANKS; tank++) {
            fluids[tank] = fluid(tank);
        }
        int next = TANKS;
        for (int i = 0; i < 3; i++) {
            if (i != info[I_DOPANT]) {
                fluids[next++] = dopant(i);
            }
        }
        return fluids;
    }

    // ------------------------------------------------------------------ the tanks

    /** How many fluid/gas tanks this plant has (ordinary: 7, improved: 8 with krypton). */
    public int tanks() {
        return TANKS;
    }

    /** Index in `info[]` holding tank `tank`'s current mB. */
    int tankInfoIndex(int tank) {
        return tank;
    }

    /** Current mB stored in `tank`. */
    public int tankMb(int tank) {
        return info[tankInfoIndex(tank)];
    }

    /** Lack code returned by `lacks(node)` when `tank` is dry. */
    int lackTank(int tank) {
        return tank;
    }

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
        int mb = tankMb(tank);
        Fluid f = fluid(tank);
        return mb <= 0 || f == null ? null : new FluidStack(f, mb);
    }

    public boolean low(int tank) {
        return tank < LOW.length && tankMb(tank) < LOW[tank];
    }

    /** By name: in a world with the same fluid of another mod the stacks hold one object, ModFluids another. */
    private static boolean same(Fluid a, Fluid b) {
        return a != null && b != null && a.getName().equals(b.getName());
    }

    /** The tank of a fluid (-1: none). */
    int tank(Fluid f) {
        int n = tanks();
        for (int t = 0; t < n; t++) {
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
        int idx = tankInfoIndex(t);
        int n = Math.max(0, Math.min(f.amount, tankCapacity() - (another ? 0 : info[idx])));
        if (n > 0 && doFill) {
            if (another) {
                info[I_DOPANT] = dopantOf(f.getFluid());
                info[idx] = 0;
            }
            info[idx] += n;
            markDirty();
        }
        return n;
    }

    @Override
    public FluidTankInfo[] tankInfo() {
        int count = tanks();
        FluidTankInfo[] all = new FluidTankInfo[count];
        for (int t = 0; t < count; t++) {
            all[t] = new FluidTankInfo(held(t), tankCapacity());
        }
        return all;
    }

    boolean enough(FluidStack f, MachineRecipe r) {
        int t = f == null ? -1 : tank(f.getFluid());
        return f == null || t >= 0 && tankMb(t) >= share(f.amount, r);
    }

    void drain(FluidStack f, MachineRecipe r) {
        if (f != null) {
            int t = tank(f.getFluid()), idx = tankInfoIndex(t), n = share(f.amount, r);
            info[idx] -= n;
            if (t == DOPANT && info[idx] < n) {
                info[idx] = 0; // not enough for another wafer: the tank is free for any dopant
            }
        }
    }

    /** What an operation stands without: a tank, TANKS + a tool's column, -1 - nothing (both sides). */
    public int lacks(int node) {
        if (nodeTool[node] >= 0 && tool(node) == null) {
            return TANKS + nodeTool[node];
        }
        MachineRecipe r = recipe(machineOf(node), node);
        return r == null ? -1 : !enough(r.fluidInputA, r) ? lackTank(tank(r.fluidInputA.getFluid()))
                : !enough(r.fluidInputB, r) ? lackTank(tank(r.fluidInputB.getFluid())) : -1;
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
            return column(s) == (i - FIRST_TOOL) % tools;
        }
        return i < IN_SLOTS ? i < ins && nodeOf(s) != OUT : i >= FIRST_UPGRADE && super.isItemValidForSlot(i, s);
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
        return node < NODES && nodeOf(slots[i]) == node;
    }

    @Override
    void insertOutput(ItemStack s) {
        merge(s, FIRST_OUT, FIRST_OUT + OUTS, OUTS);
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
        for (int c = 0; c < tools; c++) {
            spare(c);
        }
        for (Station st : stations) {
            if (st.job == null) {
                st.heat = Math.max(0, st.heat - 2);
                st.cooling &= st.heat > TileEntityMachineSC.HEAT_RESUME;
            }
        }
        for (int node = nodeKind.length - 1; node >= 0; node--) {
            for (Station st : stations) {
                if (st.job == null && st.stage == nodeKind[node] && !(may(node) && start(st, node))) {
                    break;
                }
            }
        }
    }

    /** An operation may take one more piece now. */
    boolean may(int node) {
        return node == SAW ? cuts() : node != DICE || jam < JAM;
    }

    /** Wafers of the operations from..to inside (an ingot being cut - as many as it gives). */
    int wafers(int from, int to) {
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
        return (meRequested(0) || info[I_ORDER] == 0 || info[I_MADE] + all * DIES < info[I_ORDER]) && roomFor(all, WAFERS_MOST);
    }

    /** With `all` wafers inside another ingot's ones aren't too many (`most` - the limit). */
    boolean roomFor(int all, int most) {
        return all + WAFERS <= most && wafers(SAW, EXPOSE) - stageBusy(EXPOSE) < WAFERS_AHEAD * stageCount(EXPOSE);
    }

    /** One piece for an operation: of those inside, then of the slots. */
    ItemStack piece(int node, boolean take) {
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
        for (int i = 0; i < ins; i++) {
            if (inputFor(i, node)) {
                return take ? decrStackSize(i, 1) : slots[i];
            }
        }
        return null;
    }

    boolean start(Station st, int node) {
        if (piece(node, false) == null || nodeTool[node] >= 0 && tool(node) == null) {
            return false;
        }
        MachineRecipe r = recipe(st.type, node);
        if (r == null || !enough(r.fluidInputA, r) || !enough(r.fluidInputB, r)) {
            return false;
        }
        drain(r.fluidInputA, r);
        drain(r.fluidInputB, r);
        if (nodeTool[node] >= 0) {
            wear(nodeTool[node]);
        }
        begin(st, r, piece(node, true));
        groupJobs.assign(st,node == DICE ? 0 : -1,dies());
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

    @Override
    float defect(Station s, MachineRecipe r, boolean overheated) {
        return super.defect(s, r, overheated) * DEFECTS;
    }

    @Override
    void finish(Station st) {
        MachineRecipe r = st.recipe != null ? st.recipe : recipe(st.type, st.node);
        if (r == null) {
            giveBack(st);
        } else if (RAND.nextFloat() < defect(st, r, st.overheated)) {
            info[I_LOST] += st.node == SAW ? WAFERS : 1;
            addWork(ModItems.dust.stackOf(Material.SCRAP), -1);
        } else {
            ItemStack out = r.outputs[0].copy();
            out.stackSize = Math.max(1, out.stackSize / Math.max(1, r.inputs[0].stackSize));
            if (st.node == DICE) out.stackSize = dies();
            if (st.meQuota > 0) out.stackSize = groupJobs.collect(st,st.meLine,out.stackSize);
            if (out.stackSize > 0) made(st.node, out);
        }
        st.job = null;
        st.with = null;
        st.meQuota = 0;
        st.progress = 0;
        markDirty();
    }

    /** An operation's product. */
    void made(int node, ItemStack out) {
        if (node == DICE) {
            second += out.stackSize;
            processed += out.stackSize;
            if (info[I_ORDER] > 0) {
                boolean was = ordered();
                info[I_MADE] += out.stackSize;
                if (!was && ordered()) {
                    orderDone();
                }
            }
        }
        addWork(out, -1);
    }

    @Override
    void giveBack(Station s) {
        addWork(s.job, -1);
    }

    // ------------------------------------------------------------------ the numbers, once a second

    @Override
    void measure() {
        measureMachines();
        int radiators = count(C_RADIATOR), need = 0, hot = 0;
        for (Station s : stations) {
            if (s.type.heatCapable) {
                TileEntityMachineSC m = tile(s);
                int own = m == null ? 0 : Math.min(SINKS, m.upgradeCount(UpgradeType.HEAT_SINK));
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
        for (int i = 0; i < ins; i++) {
            queue(nodeOf(slots[i]), slots[i]);
        }
        double yield = WAFERS * dies();
        int slowest = 0;
        slowStage = -1;
        for (int node = 0; node < NODES && formed; node++) {
            Station s = machine(node);
            MachineRecipe r = s == null ? null : recipe(s.type, node);
            if (r != null) {
                int ticks = ticks(node) * (node == SAW ? 1 : WAFERS) / stageCount(node);
                yield *= 1 - defect(s, r, s.type.heatCapable && s.sinks < SINKS);
                slowStage = ticks > slowest ? node : slowStage;
                slowest = Math.max(slowest, ticks);
            }
        }
        info[I_YIELD] = formed ? (int) Math.round(yield) : 0;
        info[I_LEFT] = !formed || off() || queued[SAW] == 0 ? -1 : (int) Math.min(Integer.MAX_VALUE / 4, (long) queued[SAW] * slowest / 20);
    }

    /** The dies a wafer gives. */
    int dies() {
        return DIES;
    }

    /** An operation's first machine (null - none). */
    private Station machine(int node) {
        for (Station s : stations) {
            if (s.stage == nodeKind[node]) {
                return s;
            }
        }
        return null;
    }

    /** How long one of its machines works on a piece. */
    int ticks(int node) {
        Station s = machine(node);
        MachineRecipe r = s == null ? null : recipe(s.type, node);
        TileEntityMachineSC m = r == null ? null : tile(s);
        return m == null ? 0 : share(m.effectiveTicks(r, upgradeCount(UpgradeType.OVERCLOCKER)), r);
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
        return (info[I_HOT] >> nodeKind[node] & 1) != 0;
    }

    /** It has an order and the order is done (both sides). */
    public boolean ordered() {
        return !meRequested(0) && info[I_ORDER] > 0 && info[I_MADE] >= info[I_ORDER];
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
