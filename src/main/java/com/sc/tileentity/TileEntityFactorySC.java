package com.sc.tileentity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

import com.sc.block.BlockFactorySC;
import com.sc.energy.Tier;
import com.sc.energy.TileEntityEnergyBase;
import com.sc.machine.MachineRecipe;
import com.sc.machine.MachineType;
import com.sc.machine.RecipeRegistry;
import com.sc.machine.UpgradeType;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidHandler;
import net.minecraftforge.oredict.OreDictionary;

/**
 * The Ore Processing Plant's controller (2026-12-03). The plant: a 5 x 3 x 5 box of BlockFactorySC parts, the controller in the middle
 * row of a wall, not on an edge; inside, 3 x 1 x 3 places - air or the ore machines: Crusher, Ore Washer, Centrifuge, Electric /
 * Induction Furnace (one crusher at least). The controller finds the box itself: the four directions inwards and the three places along
 * the wall are tried, the one with the fewest wrong blocks is kept (the screen shows it), the face turns outwards.
 * <p>
 * The work: ores put into its inputs (through an item hatch, or by hand) go down the chain - crushing, washing (with water from the
 * input tank; no water or no washer - skipped), the centrifuge, the furnace (when the result is an ingot) - every stage up to the last one
 * wanted (last(), the rest isn't done) with a machine present, by the machines' own recipes, speed (their overclockers) and EU/t; a stage with no machine is skipped. The
 * crushing gives BONUS more. What can't be processed, and what a filter slot names, goes to the outputs as it is. Several machines of a
 * kind work in parallel (an Induction Furnace - two pieces). The energy: the controller's buffer, filled from the sockets in the
 * walls (TileEntityFactorySocketSC) - nothing else takes a cable. NBT "scFactory".
 * <p>
 * Modules (UPGRADE_SLOTS, isModule): Overclocker - every machine inside (with its own ones, MAX_EFFECTIVE in all), Transformer / Universal
 * Transformer - the voltage the sockets take, Energy Storage, Tank Extension, Ejector / Puller - the inventories and tanks
 * touching the hatches.
 * <p>
 * The Improved Ore Processing Plant is this one with a bigger box and its own work inside - TileEntityFactoryAdvSC; the Electronics
 * Plant - TileEntityFactoryElecSC, the improved one - TileEntityFactoryElecAdvSC.
 */
public class TileEntityFactorySC extends TileEntityEnergyBase implements ISidedInventory, FactoryMeSC {

    public static final String NBT = "scFactory";
    public static final int IN_SLOTS = 9, OUT_SLOTS = 12, FILTER_SLOTS = 9, UPGRADE_SLOTS = 4, FIRST_OUT = IN_SLOTS,
            FIRST_FILTER = IN_SLOTS + OUT_SLOTS, FIRST_UPGRADE = FIRST_FILTER + FILTER_SLOTS, SLOTS = FIRST_UPGRADE + UPGRADE_SLOTS;
    public static final int BUFFER = 40000, TANK = 16000;
    /** Items in the chain at most (between the stages and in the machines) - the inputs wait beyond that. */
    public static final int WORK_LIMIT = 64;
    /** Items taken from the inputs a tick; both grow with the fastest machine's overclockers (chainBoost). */
    private static final int INTAKE = 4;
    /** The crushing's extra yield. */
    public static final float BONUS = 0.10F;
    /** The box: SIDE lateral (a) x SY height (b) x SIDE depth (c); the controller at (lat, 1, 0). */
    public static final int SIDE = 5, SY = 3;

    public static final int ST_CRUSH = 0, ST_WASH = 1, ST_SPIN = 2, ST_SMELT = 3, STAGES = 4;
    public static final int LOOK_OFF = 0, LOOK_ON = 1, LOOK_WARN = 2;
    public static final int S_UNFORMED = 0, S_IDLE = 1, S_WORKING = 2, S_NO_ENERGY = 3, S_OUT_FULL = 4, S_OFF = 5;
    /** The screen's cells: what stands there (BAD - it is wrong). */
    public static final int C_AIR = 0, C_CASING = 1, C_VENT = 2, C_CONTROLLER = 3, C_ITEM_HATCH = 4, C_FLUID_HATCH = 5, C_CRUSHER = 6,
            C_WASHER = 7, C_CENTRIFUGE = 8, C_FURNACE = 9, C_INDUCTION = 10, C_WRONG = 11, C_SOCKET = 12,
            C_KILN = 13, C_CELL = 14, C_REACTOR = 15, C_BLAST = 16, C_DISPOSAL = 17, C_RADIATOR = 18, BAD = 64;
    /** Why it isn't formed (bits). */
    public static final int P_FRAME = 1, P_INSIDE = 2, P_CRUSHER = 4;
    /** The hatches the screen lists at most. */
    public static final int HATCHES_SHOWN = 12;

    /** By-product kinds kept (the rest only in the total) and shown. */
    private static final int BY_KINDS = 32;
    public static final int BY_SHOWN = 6;
    /** A stage with all its machines busy and this many pieces waiting is the slow one. */
    private static final int SLOW_QUEUE = 8;

    private static final int PULL_INTERVAL = 4, PULL_ITEMS = 16, FLUID_MOVE = 1000, EJECT_INTERVAL = 10;
    private static final int SCAN_SAFETY = 600, SCAN_MIN_GAP = 4, SCAN_WAIT = 20;
    private static final Random RAND = new Random();
    /** The machine groups (the stages, then the improved plant's) and their cells' codes. */
    private static final MachineType[] TYPES = {MachineType.CRUSHER, MachineType.ORE_WASHER, MachineType.CENTRIFUGE, MachineType.ELECTRIC_FURNACE,
            MachineType.KILN, MachineType.CHLOR_ALKALI_ELECTROLYZER, MachineType.CHEM_REACTOR, MachineType.BLAST_FURNACE};
    private static final int[] CODES = {C_CRUSHER, C_WASHER, C_CENTRIFUGE, C_FURNACE, C_KILN, C_CELL, C_REACTOR, C_BLAST};
    private static final int[] NO_SLOTS = new int[0], HATCH_SLOTS = new int[IN_SLOTS + OUT_SLOTS];

    static {
        for (int i = 0; i < HATCH_SLOTS.length; i++) {
            HATCH_SLOTS[i] = i;
        }
    }

    private static final java.util.Set<TileEntityFactorySC> LOADED =
            Collections.newSetFromMap(new java.util.WeakHashMap<TileEntityFactorySC, Boolean>());

    /** A plant block at (x, y, z) changed: the controllers whose box could hold it rescan. */
    public static void markNear(World world, int x, int y, int z) {
        if (world == null || world.isRemote || LOADED.isEmpty()) {
            return;
        }
        for (TileEntityFactorySC c : LOADED) {
            if (c.worldObj == world && !c.isInvalid() && Math.abs(c.xCoord - x) <= c.side && Math.abs(c.yCoord - y) <= c.maxHeight() - 1
                    && Math.abs(c.zCoord - z) <= c.side) {
                c.dirty = true;
            }
        }
    }

    // ------------------------------------------------------------------ state

    /** The box's width and depth, how many stages the screen knows. */
    private final int side, stages;
    private int height = SY;
    final ItemStack[] slots;
    final FluidTank inTank = new FluidTank(TANK), outTank = new FluidTank(TANK);
    /** The last stage done to the ore; switched off - nothing moves. */
    private int last = ST_SMELT;
    private boolean off;
    /** The face looking out (2..5) and the controller's place along its wall (1..3). */
    private int facing = 3, lat = 2;
    boolean formed;
    private int problems = P_FRAME, badCount, badX, badY, badZ;
    private final int[] cells;
    final List<Station> stations = new ArrayList<Station>();
    /** Machines of each group (groupOf): here - of each stage. */
    final int[] stageCount;
    private final List<int[]> hatches = new ArrayList<int[]>();      // x, y, z, kind (0 items, 1 fluids)
    private final List<TileEntityFactorySocketSC> sockets = new ArrayList<TileEntityFactorySocketSC>();
    final List<Work> work = new ArrayList<Work>();
    /** Jobs read from NBT, waiting for the first scan to find their machines. */
    final List<Station> loadedJobs = new ArrayList<Station>();
    int status = S_UNFORMED;
    private int look = LOOK_OFF;
    long processed;
    private long byproducts;
    private int euThisSecond, euPerTickShown, inputCursor;
    int oresThisSecond, routeKey = 1;
    private final int[] oresPerSecond = new int[60];
    private int oreHead;
    /** Once a second: the fastest machine's overclockers, two working ticks of every machine, the slow stage (-1), seconds of ore left (-1). */
    int chainBoost, workBuffer;
    /** Once a second, EU/t: what the busy machines ask for, what the sockets bring. */
    int needShown, incomeShown;
    private long needSum, incomeSum;
    int slowStage = -1;
    private int secondsLeft = -1, secondsRunning;
    /** Pieces waiting for each stage (the crushing's - with the ore still in the inputs), once a second. */
    final int[] queued;
    /** What by-products came out: one of each kind, `stackSize` - how many. */
    private final List<ItemStack> byKinds = new ArrayList<ItemStack>();

    private transient boolean dirty = true, waiting, registered;
    private transient long lastScan = Long.MIN_VALUE / 2;
    /** The sound goes on over short pauses between jobs. */
    private transient int soundLeft;

    /** A machine place inside: its job (the piece it works on), progress. An Induction Furnace stands as two (stream 0 and 1). */
    static final class Station {
        int x, y, z, stream, stage, progress, total, eu;
        MachineType type;
        ItemStack job;
        /** The job's recipe (null - smelting, or read from NBT). */
        MachineRecipe recipe;
        /** The improved plant: the job's second ingredient and its node. */
        ItemStack with;
        int node;
        int meLine, meQuota;
        /** The electronics plant: how hot the machine is, its radiators (2 - it doesn't heat), paused to cool down, was paused in this job. */
        int heat, sinks;
        boolean cooling, overheated;
    }

    /** Items between stages: `done` - the last stage they went through (-1: none yet, STAGES: only to the outputs). */
    static final class Work {
        ItemStack stack;
        int done, next = -2, key, form = -1;

        Work(ItemStack s, int done) {
            this.stack = s;
            this.done = done;
        }
    }

    public TileEntityFactorySC() {
        this(Tier.MV, SIDE, STAGES, STAGES, SLOTS);
    }

    TileEntityFactorySC(Tier tier, int side, int stages, int groups, int slotCount) {
        super(tier);
        this.side = side;
        this.stages = stages;
        slots = new ItemStack[slotCount];
        cells = new int[side * maxHeight() * side];
        stageCount = new int[groups];
        queued = new int[stages];
    }

    /** The Improved Ore Processing Plant (TileEntityFactoryAdvSC). */
    public boolean advanced() {
        return false;
    }

    public int side() {
        return side;
    }

    public int maxHeight() {
        return side == TileEntityFactoryAdvSC.SIDE_ADV ? 5 : SY;
    }

    public int height() {
        return height;
    }

    public void setHeightClient(int value) {
        height = Math.max(SY, Math.min(maxHeight(), value));
    }

    public int stages() {
        return stages;
    }

    public int cellCount() {
        return cells.length;
    }

    /** The block its box is made of. */
    public BlockFactorySC wall() {
        return com.sc.init.ModBlocks.factory;
    }

    /** What it sounds like while it works. */
    public com.sc.util.SoundsSC.Loop sound() {
        return com.sc.util.SoundsSC.FACTORY;
    }

    /** An order is done. */
    void orderDone() {
        com.sc.util.SoundsSC.play(worldObj, xCoord + 0.5, yCoord + 0.5, zCoord + 0.5, "machine.done", 0.6F, 1F);
    }

    /** The crushing's extra yield. */
    public float bonus() {
        return BONUS;
    }

    int buffer() {
        return BUFFER;
    }

    /** The slots an item hatch shows, in the order things are put in. */
    int[] hatchSlots() {
        return HATCH_SLOTS;
    }

    /** Kinds of machines the plant's checklist names (0 - its own list), how many of one there are, whether it is needed. */
    public int kinds() {
        return 0;
    }

    public MachineType kind(int kind) {
        return null;
    }

    public int machines(int kind) {
        return 0;
    }

    public boolean required(int kind) {
        return true;
    }

    /** A store of its own: input slots by what they are for (0 - the ordinary store), tools in a row. */
    public int inputs() {
        return 0;
    }

    public int tools() {
        return 0;
    }

    /** A plant's own button of the screen. */
    public void own(int what) {
    }

    /** The same for a row picked on the screen first (ContainerFactorySC: a negative button). */
    public void own(int what, int picked) {
        own(what);
    }

    /** A Disposal Tank may stand inside. */
    boolean takesDisposal() {
        return advanced();
    }

    /** Where the screen shows slot i: x, y (null - the usual place). */
    public int[] slotPlace(int i) {
        return null;
    }

    /** What a fluid hatch gives a pipe; `give` - of the fluid asked for. */
    FluidStack given(TileEntityFactoryHatchSC hatch) {
        return outTank.getFluid();
    }

    FluidStack give(TileEntityFactoryHatchSC hatch, FluidStack want, boolean doDrain) {
        return want.isFluidEqual(outTank.getFluid()) ? outTank.drain(want.amount, doDrain) : null;
    }

    /** What the screen needs besides (TileEntityFactoryAdvSC), by index; the client gets a copy. */
    public int[] extra() {
        return NO_SLOTS;
    }

    /** The energy comes in through the sockets only. */
    @Override
    public boolean isEnergySink() {
        return false;
    }

    @Override
    public boolean canConnectEnergy(ForgeDirection from) {
        return false;
    }

    @Override
    public int getMaxEnergyStored() {
        return Math.max(buffer() + upgradeCount(UpgradeType.ENERGY_STORAGE) * UpgradeType.STORAGE_PER_UPGRADE, workBuffer);
    }

    // ------------------------------------------------------------------ the modules

    public static boolean isModule(ItemStack s) {
        if (s == null || !(s.getItem() instanceof com.sc.item.ItemUpgradeSC)) {
            return false;
        }
        switch (com.sc.item.ItemUpgradeSC.typeOf(s)) {
            case OVERCLOCKER:
            case TRANSFORMER:
            case UNIVERSAL_TRANSFORMER:
            case ENERGY_STORAGE:
            case EJECTOR:
            case PULLER:
            case TANK_EXTENSION:
                return true;
            default:
                return false;
        }
    }

    public int upgradeCount(UpgradeType type) {
        int n = 0;
        for (int i = FIRST_UPGRADE; i < SLOTS; i++) {
            if (slots[i] != null && isModule(slots[i]) && com.sc.item.ItemUpgradeSC.typeOf(slots[i]) == type) {
                n += slots[i].stackSize;
            }
        }
        return Math.min(n, UpgradeType.MAX_EFFECTIVE);
    }

    @Override
    public boolean acceptsAnyVoltage() {
        return upgradeCount(UpgradeType.UNIVERSAL_TRANSFORMER) > 0;
    }

    @Override
    public Tier inputTier() {
        return acceptsAnyVoltage() ? Tier.max()
                : Tier.values()[Math.min(Tier.max().ordinal(), getTier().ordinal() + upgradeCount(UpgradeType.TRANSFORMER))];
    }

    public int tankCapacity() {
        return TANK + Math.min(UpgradeType.MAX_TANK_UPGRADES, upgradeCount(UpgradeType.TANK_EXTENSION)) * UpgradeType.TANK_PER_UPGRADE;
    }

    /** The tanks follow the modules; what is over a smaller tank's size stays in it until used. */
    private void fitTanks() {
        int cap = tankCapacity();
        inTank.setCapacity(Math.max(cap, inTank.getFluidAmount()));
        outTank.setCapacity(Math.max(cap, outTank.getFluidAmount()));
    }

    /** A station's machine (null - it is gone, the scan hasn't seen it yet). */
    TileEntityMachineSC tile(Station s) {
        TileEntity te = worldObj.getTileEntity(s.x, s.y, s.z);
        return te instanceof TileEntityMachineSC ? (TileEntityMachineSC) te : null;
    }

    /** The fastest machine's overclockers, what a full load needs in the buffer. */
    void measureMachines() {
        int extra = upgradeCount(UpgradeType.OVERCLOCKER), boost = 0;
        long eu = 0;
        for (Station s : stations) {
            TileEntityMachineSC m = tile(s);
            if (m != null) {
                boost = Math.max(boost, m.overclockers(extra));
                eu += m.effectiveEuPerTick(extra);
            }
        }
        chainBoost = boost;
        workBuffer = (int) Math.min(Integer.MAX_VALUE / 4, eu * 2);
    }

    /** The machines, the slow stage, how long the ore lasts. */
    void measure() {
        measureMachines();
        int[] total = new int[STAGES], busy = new int[STAGES];
        java.util.Arrays.fill(queued, 0);
        for (Station s : stations) {
            total[s.stage]++;
            busy[s.stage] += s.job != null ? 1 : 0;
        }
        int ores = 0;
        for (Work w : work) {
            int n = next(w);
            if (n >= 0 && n < STAGES) {
                queued[n] += w.stack.stackSize;
            }
            ores += n == ST_CRUSH ? w.stack.stackSize : 0;
        }
        slowStage = -1;
        for (int s = 0; s < STAGES; s++) {
            if (total[s] > 0 && busy[s] == total[s] && queued[s] >= SLOW_QUEUE && (slowStage < 0 || queued[s] > queued[slowStage])) {
                slowStage = s;
            }
        }
        for (int i = 0; i < IN_SLOTS; i++) {
            if (inputFor(i, ST_CRUSH)) {
                ores += slots[i].stackSize;
            }
        }
        queued[ST_CRUSH] = ores;
        int done = oresPerMinute();
        secondsRunning = done == 0 ? 0 : Math.min(oresPerSecond.length, secondsRunning + 1);
        secondsLeft = ores == 0 || done == 0 || status != S_WORKING ? -1
                : (int) Math.min(Integer.MAX_VALUE / 4, (long) ores * secondsRunning / done);
    }

    /** The stage the others wait for (-1: none): another machine there speeds the plant up. */
    public int slowStage() {
        return slowStage;
    }

    public int waiting(int stage) {
        return queued[stage];
    }

    /** What a stage makes of `in` (null - nothing), the main product only: for the screen's picture. */
    public ItemStack resultOf(int st, ItemStack in) {
        ItemStack many = in.copy();
        many.stackSize = 64;
        if (!applies(st, many, 0)) {
            return null;
        }
        if (st == ST_SMELT) {
            return TileEntityMachineSC.smeltResult(in);
        }
        ItemStack[] out = recipe(st, many).outputs;
        return out.length == 0 ? null : out[0];
    }

    /** How many blocks of this code (C_*) the box has. */
    public int count(int code) {
        int n = 0;
        for (int i = 0; i < height * side * side; i++) {
            n += cell(i) == code ? 1 : 0;
        }
        return n;
    }

    /** How long the ore lasts at this pace (-1: unknown). */
    public int secondsLeft() {
        return secondsLeft;
    }

    public int workBuffer() {
        return workBuffer;
    }

    public void setWorkBufferClient(int eu) {
        workBuffer = eu;
    }

    /** By-products come out so far, the most first; `stackSize` - how many. */
    public List<ItemStack> byKinds() {
        return byKinds;
    }

    private void countByproduct(ItemStack b) {
        byproducts += b.stackSize;
        int at = -1;
        for (int i = 0; i < byKinds.size() && at < 0; i++) {
            at = byKinds.get(i).isItemEqual(b) ? i : -1;
        }
        if (at < 0) {
            if (byKinds.size() >= BY_KINDS) {
                return;
            }
            at = byKinds.size();
            byKinds.add(b.copy());
        } else {
            ItemStack k = byKinds.get(at);
            k.stackSize = (int) Math.min(Integer.MAX_VALUE / 2, (long) k.stackSize + b.stackSize);
        }
        while (at > 0 && byKinds.get(at).stackSize > byKinds.get(at - 1).stackSize) {
            Collections.swap(byKinds, at, at - 1);
            at--;
        }
    }

    // ------------------------------------------------------------------ getters (the screen, the hatches, the tests)

    public int facing() {
        return facing;
    }

    public int lat() {
        return lat;
    }

    public int look() {
        return look;
    }

    public boolean formed() {
        return formed;
    }

    public int status() {
        return status;
    }

    public int problems() {
        return problems;
    }

    public int badCount() {
        return badCount;
    }

    public int[] badAt() {
        return new int[]{badX, badY, badZ};
    }

    public int cell(int i) {
        return i >= 0 && i < cells.length ? cells[i] : 0;
    }

    public int last() {
        return last;
    }

    public boolean off() {
        return off;
    }

    public FluidTank inTank() {
        return inTank;
    }

    public FluidTank outTank() {
        return outTank;
    }

    public long processed() {
        return processed;
    }

    public long byproducts() {
        return byproducts;
    }

    public int euPerTickShown() {
        return euPerTickShown;
    }

    public int stageCount(int stage) {
        return stageCount[stage];
    }

    /** The stage of the screen a busy machine works for. */
    int nodeOf(Station s) {
        return s.stage;
    }

    /** Machines of a stage busy now. */
    public int stageBusy(int stage) {
        int n = 0;
        for (Station s : stations) {
            if (s.job != null && nodeOf(s) == stage) {
                n++;
            }
        }
        return n;
    }

    private Station firstBusy(int stage) {
        for (Station s : stations) {
            if (s.job != null && nodeOf(s) == stage) {
                return s;
            }
        }
        return null;
    }

    /** The first busy machine of a stage: its piece (null - idle) and progress 0..100. */
    public ItemStack stageJob(int stage) {
        Station s = firstBusy(stage);
        return s == null ? null : s.job;
    }

    public int stageProgress(int stage) {
        Station s = firstBusy(stage);
        return s == null || s.total <= 0 ? 0 : Math.min(100, s.progress * 100 / s.total);
    }

    /** Ores crushed in the last minute. */
    public int oresPerMinute() {
        return sum(oresPerSecond);
    }

    static int sum(int[] ring) {
        int n = 0;
        for (int v : ring) {
            n += v;
        }
        return n;
    }

    /** Items in the chain now (between the stages and in the machines). */
    public int inWork() {
        int n = 0;
        for (Work w : work) {
            n += w.stack.stackSize;
        }
        for (Station s : stations) {
            if (s.job != null) {
                n += s.job.stackSize;
            }
        }
        return n;
    }

    public int hatchCount() {
        return hatches.size();
    }

    /** Hatch i: x, y, z, kind (0 items, 1 fluids), mode, the fluid chosen. */
    public int[] hatch(int i) {
        int[] h = hatches.get(i);
        TileEntityFactoryHatchSC hatch = hatchTile(h);
        return new int[]{h[0], h[1], h[2], h[3], hatch == null ? 0 : hatch.mode(), hatch == null ? 0 : hatch.fluid()};
    }

    /** The hatch standing at h (x, y, z; null - none). */
    TileEntityFactoryHatchSC hatchTile(int[] h) {
        TileEntity te = worldObj == null ? null : worldObj.getTileEntity(h[0], h[1], h[2]);
        return te instanceof TileEntityFactoryHatchSC ? (TileEntityFactoryHatchSC) te : null;
    }

    public void setHatchMode(int i, int mode) {
        TileEntityFactoryHatchSC hatch = i >= 0 && i < hatches.size() ? hatchTile(hatches.get(i)) : null;
        if (hatch != null) {
            hatch.setMode(mode);
        }
    }

    /** The furnace - the centrifuge - the washer - the crusher - the furnace again. */
    public void cycleLast() {
        last = (last + STAGES - 1) % STAGES;
        routeKey++;
        markDirty();
    }

    public void toggleOff() {
        off = !off;
        com.sc.util.SoundsSC.powerClick(this, !off);
        markDirty();
    }

    /** Gives the player what a stage works on and what waits for it (for the crushing - the ore in the inputs too); no room - it stays. */
    public void take(int stage, EntityPlayer p) {
        for (Station s : stations) {
            if (s.job != null && nodeOf(s) == stage) {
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
        for (java.util.Iterator<Work> it = work.iterator(); it.hasNext(); ) {
            Work w = it.next();
            if (waitsFor(w, stage)) {
                p.inventory.addItemStackToInventory(w.stack);
                if (w.stack.stackSize <= 0) {
                    it.remove();
                }
            }
        }
        for (int i = 0; i < IN_SLOTS; i++) {
            if (inputFor(i, stage)) {
                p.inventory.addItemStackToInventory(slots[i]);
                if (slots[i].stackSize <= 0) {
                    slots[i] = null;
                }
            }
        }
        recount();
        markDirty();
    }

    /** A piece inside waits for a stage. */
    boolean waitsFor(Work w, int stage) {
        return next(w) == stage;
    }

    /** The screen's numbers after a button. */
    void recount() {
        measure();
    }

    /** Input i holds what this stage takes next. */
    boolean inputFor(int i, int stage) {
        return stage == ST_CRUSH && slots[i] != null && !filtered(slots[i]) && route(slots[i], -1) == ST_CRUSH;
    }

    /** The box's block (a, b, c) in the world. */
    public int[] world(int a, int b, int c) {
        ForgeDirection in = ForgeDirection.getOrientation(facing).getOpposite();
        ForgeDirection r = in.getRotation(ForgeDirection.UP);
        return new int[]{xCoord + (a - lat) * r.offsetX + c * in.offsetX, yCoord + b - 1, zCoord + (a - lat) * r.offsetZ + c * in.offsetZ};
    }

    public int cellIndex(int a, int b, int c) {
        return (b * side + c) * side + a;
    }

    /** The world's block as the box's (a, b, c) - the reverse of world(). */
    public int[] local(int x, int y, int z) {
        ForgeDirection in = ForgeDirection.getOrientation(facing).getOpposite();
        ForgeDirection r = in.getRotation(ForgeDirection.UP);
        int dx = x - xCoord, dz = z - zCoord;
        return new int[]{lat + dx * r.offsetX + dz * r.offsetZ, y - yCoord + 1, dx * in.offsetX + dz * in.offsetZ};
    }

    /** (x, y, z) is a block of this controller's box (its walls). */
    public boolean inBox(int x, int y, int z) {
        int[] l = local(x, y, z);
        int a = l[0], b = l[1], c = l[2];
        return a >= 0 && a < side && b >= 0 && b < height && c >= 0 && c < side && shell(a, b, c);
    }

    public boolean owns(int x, int y, int z) {
        return formed && inBox(x, y, z);
    }

    private boolean shell(int a, int b, int c) {
        return a == 0 || a == side - 1 || b == 0 || b == height - 1 || c == 0 || c == side - 1;
    }

    public void setFacing(int f) {
        if (f >= 2 && f <= 5) {
            facing = f;
            dirty = true;
            markDirty();
        }
    }

    // ------------------------------------------------------------------ the tick

    @Override
    public void updateEntity() {
        if (worldObj == null || worldObj.isRemote) {
            return;
        }
        if (!registered) {
            registered = true;
            LOADED.add(this);
        }
        long t = worldObj.getTotalWorldTime();
        long phase = t + (xCoord & 15);
        if (dirty && t - lastScan >= SCAN_MIN_GAP || waiting && phase % SCAN_WAIT == 0 || phase % SCAN_SAFETY == 0) {
            dirty = false;
            lastScan = t;
            waiting = !scan();
        }
        boolean noEnergy = false, outFull = false, worked = false;
        if (formed && !off) {
            if (t % EJECT_INTERVAL == 0 && upgradeCount(UpgradeType.EJECTOR) > 0) {
                unloadToHatches();
                pushFluids();
            }
            if (t % PULL_INTERVAL == 0 && upgradeCount(UpgradeType.PULLER) > 0) {
                pullFromHatches();
            }
            pullEnergy();
            pullInput();
            outFull = flushFinal();
            dispatch();
            int before = getEnergyStored();
            for (Station s : stations) {
                if (s.job == null) {
                    continue;
                }
                needSum += s.eu;
                if (getEnergyStored() < s.eu) {
                    noEnergy = true;
                    continue;
                }
                worked = true;
                if (!runs(s)) {
                    continue;
                }
                removeEnergy(s.eu);
                if (++s.progress >= s.total) {
                    finish(s);
                }
            }
            euThisSecond += Math.max(0, before - getEnergyStored());
        }
        status = !formed ? S_UNFORMED : off ? S_OFF : noEnergy && !worked ? S_NO_ENERGY : outFull && !worked ? S_OUT_FULL : worked ? S_WORKING : S_IDLE;
        soundLeft = worked ? 20 : Math.max(0, soundLeft - 1);
        if (soundLeft > 0 && formed && !off) {
            com.sc.util.SoundsSC.loop(this, sound());
        }
        if (t % 20 == 0) {
            euPerTickShown = euThisSecond / 20;
            euThisSecond = 0;
            needShown = (int) (needSum / 20);
            incomeShown = (int) (incomeSum / 20);
            needSum = incomeSum = 0;
            oreHead = (oreHead + 1) % oresPerSecond.length;
            oresPerSecond[oreHead] = oresThisSecond;
            oresThisSecond = 0;
            fitTanks();
            measure();
        }
        int newLook = !formed || off ? LOOK_OFF : status == S_NO_ENERGY || status == S_OUT_FULL ? LOOK_WARN : LOOK_ON;
        if (newLook != look && t % 10 == 0) {
            look = newLook;
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        }
    }

    /** A busy machine works this tick. */
    boolean runs(Station s) {
        return true;
    }

    /** Every socket's buffer into the controller's. */
    private void pullEnergy() {
        for (TileEntityFactorySocketSC p : sockets) {
            int room = getMaxEnergyStored() - getEnergyStored();
            if (room <= 0) {
                return;
            }
            if (!p.isInvalid() && p.getEnergyStored() > 0) {
                int got = p.drainForFactory(room);
                addEnergy(got);
                incomeSum += got;
            }
        }
    }

    /** Items from the inputs into the chain (filtered ones - straight to the outputs). */
    void pullInput() {
        int taken = 0, room = WORK_LIMIT + 8 * chainBoost - inWork(), most = INTAKE + 2 * chainBoost;
        for (int k = 0; k < IN_SLOTS && taken < most && taken < room; k++) {
            int i = (inputCursor + k) % IN_SLOTS;
            ItemStack s = slots[i];
            if (s == null) {
                continue;
            }
            int n = Math.min(most - taken, s.stackSize);
            ItemStack part = s.splitStack(n);
            if (s.stackSize <= 0) {
                slots[i] = null;
            }
            addWork(part, filtered(part) ? STAGES : -1);
            taken += n;
            inputCursor = (i + 1) % IN_SLOTS;
        }
        if (taken > 0) {
            markDirty();
        }
    }

    boolean filtered(ItemStack s) {
        for (int i = FIRST_FILTER; i < FIRST_UPGRADE; i++) {
            ItemStack f = slots[i];
            if (f != null && f.getItem() == s.getItem() && (f.getItemDamage() == s.getItemDamage()
                    || f.getItemDamage() == OreDictionary.WILDCARD_VALUE)) {
                return true;
            }
        }
        return false;
    }

    void addWork(ItemStack s, int done) {
        if (s == null || s.stackSize <= 0) {
            return;
        }
        for (Work w : work) {
            if (w.done == done && w.stack.getItem() == s.getItem() && w.stack.getItemDamage() == s.getItemDamage()
                    && ItemStack.areItemStackTagsEqual(w.stack, s)) {
                w.stack.stackSize += s.stackSize;
                return;
            }
        }
        work.add(new Work(s.copy(), done));
    }

    /** Items whose chain is over go to the outputs. @return something couldn't fit */
    boolean flushFinal() {
        boolean full = false;
        for (java.util.Iterator<Work> it = work.iterator(); it.hasNext(); ) {
            Work w = it.next();
            if (next(w) != STAGES) {
                continue;
            }
            insertOutput(w.stack);
            if (w.stack.stackSize <= 0) {
                it.remove();
            } else {
                full = true;
            }
        }
        return full;
    }

    /** Merges `s` into the outputs; what didn't fit stays in `s`. */
    void insertOutput(ItemStack s) {
        int most = outputSlotsPerKind();
        for (int i = FIRST_OUT; i < FIRST_FILTER && most < OUT_SLOTS; i++) {
            most -= same(slots[i], s) ? 1 : 0;
        }
        merge(s, FIRST_OUT, FIRST_FILTER, most);
    }

    /** Merges `s` into the slots from..to-1, taking up to `most` empty ones; what didn't fit stays in `s`. */
    void merge(ItemStack s, int from, int to, int most) {
        int before = s.stackSize;
        for (int pass = 0; pass < 2 && s.stackSize > 0; pass++) {
            for (int i = from; i < to && s.stackSize > 0; i++) {
                ItemStack o = slots[i];
                if (pass == 0 && same(o, s)) {
                    int n = Math.min(s.stackSize, Math.min(o.getMaxStackSize(), getInventoryStackLimit()) - o.stackSize);
                    if (n > 0) {
                        o.stackSize += n;
                        s.stackSize -= n;
                    }
                } else if (pass == 1 && o == null && most > 0) {
                    most--;
                    slots[i] = s.splitStack(Math.min(s.stackSize, s.getMaxStackSize()));
                }
            }
        }
        if (s.stackSize != before) {
            markDirty();
        }
    }

    /** How many output slots one kind of item may take. */
    int outputSlotsPerKind() {
        return OUT_SLOTS;
    }

    static boolean same(ItemStack a, ItemStack b) {
        return a != null && b != null && a.isItemEqual(b) && ItemStack.areItemStackTagsEqual(a, b);
    }

    /** Idle machines take the next piece of their stage. */
    void dispatch() {
        for (Station st : stations) {
            if (st.job != null) {
                continue;
            }
            for (java.util.Iterator<Work> it = work.iterator(); it.hasNext(); ) {
                Work w = it.next();
                if (next(w) != st.stage) {
                    continue;
                }
                if (start(st, w)) {
                    if (w.stack.stackSize <= 0) {
                        it.remove();
                    }
                    break;
                }
            }
        }
    }

    private boolean start(Station st, Work w) {
        int need = 1;
        MachineRecipe r = null;
        if (st.stage != ST_SMELT) {
            r = recipe(st.stage, w.stack);
            if (r == null) {
                return false;
            }
            need = Math.max(1, r.inputs[0].stackSize);
            if (w.stack.stackSize < need) {
                return false;
            }
            if (r.fluidInputA != null) {
                FluidStack have = inTank.getFluid();
                if (have == null || !have.isFluidEqual(r.fluidInputA) || have.amount < r.fluidInputA.amount) {
                    return false;
                }
                inTank.drain(r.fluidInputA.amount, true);
            }
        }
        begin(st, r, w.stack.splitStack(need));
        return true;
    }

    /** The machine starts on `job` at its own speed and price (no recipe - it smelts). */
    void begin(Station st, MachineRecipe r, ItemStack job) {
        TileEntityMachineSC m = tile(st);
        int extra = upgradeCount(UpgradeType.OVERCLOCKER);
        st.job = job;
        st.recipe = r;
        st.progress = 0;
        st.total = Math.max(1, r == null ? m != null ? m.smeltTicks(extra) : TileEntityMachineSC.configTicks(TileEntityMachineSC.SMELT_TICKS)
                : m != null ? m.effectiveTicks(r, extra) : TileEntityMachineSC.configTicks(r.ticks));
        st.eu = Math.max(1, m != null ? m.effectiveEuPerTick(extra) : TileEntityMachineSC.configEuPerTick(st.type));
        markDirty();
    }

    void finish(Station st) {
        ItemStack job = st.job;
        st.job = null;
        st.progress = 0;
        if (st.stage == ST_SMELT) {
            ItemStack r = TileEntityMachineSC.smeltResult(job);
            if (r == null) {
                addWork(job, ST_SMELT);
            } else {
                ItemStack out = r.copy();
                out.stackSize *= job.stackSize;
                addWork(out, ST_SMELT);
            }
            markDirty();
            return;
        }
        MachineRecipe r = st.recipe != null ? st.recipe
                : RecipeRegistry.findMatch(st.type, new ItemStack[]{job}, st.stage == ST_WASH ? water(100000) : null, null);
        if (r == null) {
            addWork(job, st.stage);
            return;
        }
        for (ItemStack o : r.outputs) {
            ItemStack out = o.copy();
            if (st.stage == ST_CRUSH) {
                addBonus(out);
            }
            addWork(out, st.stage);
        }
        addByproducts(r, st.stage);
        if (r.fluidOutputA != null) {
            outTank.fill(r.fluidOutputA.copy(), true);
        }
        if (r.fluidOutputB != null) {
            outTank.fill(r.fluidOutputB.copy(), true);
        }
        if (st.stage == ST_CRUSH) {
            processed += job.stackSize;
            oresThisSecond += job.stackSize;
        }
        markDirty();
    }

    void addBonus(ItemStack out) {
        int n = out.stackSize, whole = (int) (n * bonus()), frac = Math.round(n * bonus() * 10) % 10;
        out.stackSize += whole + (RAND.nextInt(10) < frac ? 1 : 0);
    }

    void addByproducts(MachineRecipe r, int done) {
        for (int i = 0; i < r.byproducts.length; i++) {
            if (RAND.nextFloat() < r.byproductChances[i]) {
                ItemStack b = r.byproducts[i].copy();
                countByproduct(b);
                addWork(b, done);
            }
        }
    }

    private static FluidStack water(int mb) {
        return new FluidStack(FluidRegistry.WATER, mb);
    }

    // ------------------------------------------------------------------ the route

    /** The stage a work item goes to next (STAGES - the outputs), cached until the plant changes. */
    int next(Work w) {
        int key = routeKey * 31 + (washWater() ? 1 : 0);
        if (w.next == -2 || w.key != key) {
            w.next = route(w.stack, w.done);
            w.key = key;
        }
        return w.next;
    }

    /** Water enough for one washing. */
    public boolean washWater() {
        FluidStack f = inTank.getFluid();
        return f != null && f.amount >= 1000;
    }

    /** The plant processes it (a Puller takes it). */
    boolean wants(ItemStack s) {
        return route(s, -1) != STAGES;
    }

    private int route(ItemStack s, int done) {
        if (done >= STAGES) {
            return STAGES;
        }
        for (int st = done + 1; st < STAGES; st++) {
            if (stageCount[st] > 0 && applies(st, s, done)) {
                return st;
            }
        }
        return STAGES;
    }

    private boolean applies(int st, ItemStack s, int done) {
        if (st > last) {
            return false;
        }
        if (done < 0 && st != ST_CRUSH && !(st == ST_SMELT && hasOrePrefix(s, "dust")) && !chainItem(s)) {
            return false;                                  // a raw input: an ore, its crushed / purified form, or a dust to smelt
        }
        if (st == ST_SMELT) {
            return smelts(s);
        }
        if (st == ST_CRUSH && !hasOrePrefix(s, "ore")) {
            return false;
        }
        return recipe(st, s) != null;
    }

    /** A furnace makes an ingot of it. */
    static boolean smelts(ItemStack s) {
        ItemStack r = TileEntityMachineSC.smeltResult(s);
        return r != null && hasOrePrefix(r, "ingot");
    }

    /** Crushed / purified crushed ore (any mod's: "crushed*" in the ore dictionary). */
    private static boolean chainItem(ItemStack s) {
        return hasOrePrefix(s, "crushed");
    }

    private MachineRecipe recipe(int st, ItemStack s) {
        ItemStack one = s.copy();
        one.stackSize = Math.max(1, Math.min(64, s.stackSize));
        switch (st) {
            case ST_CRUSH:
                return RecipeRegistry.findMatch(MachineType.CRUSHER, new ItemStack[]{one}, null, null);
            case ST_WASH:
                return RecipeRegistry.findMatch(MachineType.ORE_WASHER, new ItemStack[]{one}, water(100000), null);
            case ST_SPIN:
                return RecipeRegistry.findMatch(MachineType.CENTRIFUGE, new ItemStack[]{one}, null, null);
            default:
                return null;
        }
    }

    public static boolean hasOrePrefix(ItemStack s, String prefix) {
        if (s == null || s.getItem() == null) {
            return false;
        }
        for (int id : OreDictionary.getOreIDs(s)) {
            if (OreDictionary.getOreName(id).startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    /** Registered in the ore dictionary under exactly this name. */
    public static boolean hasOreName(ItemStack s, String name) {
        if (s == null || s.getItem() == null) {
            return false;
        }
        for (int id : OreDictionary.getOreIDs(s)) {
            if (OreDictionary.getOreName(id).equals(name)) {
                return true;
            }
        }
        return false;
    }

    /** The group a machine belongs to (-1: has no place here). */
    int groupOf(MachineType t) {
        for (int k = 0; k < stageCount.length; k++) {
            if (TYPES[k] == t || k == ST_SMELT && t == MachineType.INDUCTION_FURNACE) {
                return k;
            }
        }
        return -1;
    }

    /** What the screen's cell shows for a machine. */
    int machineCode(MachineType t) {
        int k = groupOf(t);
        return k < 0 ? C_WRONG | BAD : t == MachineType.INDUCTION_FURNACE ? C_INDUCTION : CODES[k];
    }

    public static MachineType typeOf(int group) {
        return TYPES[group];
    }

    public static int codeOf(int group) {
        return CODES[group];
    }

    /** The machine a cell's code stands for (null - none). */
    public MachineType machineAt(int code) {
        for (int k = 0; k < CODES.length; k++) {
            if (CODES[k] == code) {
                return TYPES[k];
            }
        }
        return code == C_INDUCTION ? MachineType.INDUCTION_FURNACE : null;
    }

    /** The machines it can't do without stand inside. */
    boolean equipped(int[] count) {
        return count[ST_CRUSH] > 0;
    }

    /** A job whose machine is gone: its piece goes back into the chain. */
    void giveBack(Station s) {
        addWork(s.job, s.stage - 1);
    }

    // ------------------------------------------------------------------ the scan

    /** @return the scan finished (false: a chunk of a try isn't loaded - try again later) */
    private boolean scan() {
        int[] dirs = {facing, 2, 3, 4, 5};
        int bestF = facing, bestLat = lat;
        int[] bestCells = new int[cells.length];
        int savedF = facing, savedLat = lat, savedHeight = height, bestHeight = height;
        int bestBad = evaluate(bestCells, Integer.MAX_VALUE);
        if (bestBad < 0) {
            return false;
        }
        int[] candidate = bestBad > 0 ? new int[cells.length] : null;
        for (int k = 0; k < dirs.length && bestBad > 0; k++) {                 // it fits as it stood - no need to look further
            if (k > 0 && dirs[k] == savedF) {
                continue;
            }
            for (int offset = 0; offset < side - 2 && bestBad > 0; offset++) {
                facing = dirs[k];
                lat = 1 + (savedLat - 1 + offset) % (side - 2);
                for (int h = SY; h <= maxHeight() && bestBad > 0; h++) {
                    if ((facing == savedF && lat == savedLat && h == savedHeight) || yCoord + h - 2 >= worldObj.getHeight()) {
                        continue;
                    }
                    height = h;
                    int bad = evaluate(candidate, bestBad);
                    if (bad < 0) {
                        facing = savedF;
                        lat = savedLat;
                        height = savedHeight;
                        return false;
                    }
                    if (bad < bestBad) {
                        bestBad = bad;
                        bestF = facing;
                        bestLat = lat;
                        bestHeight = h;
                        int[] previous = bestCells;
                        bestCells = candidate;
                        candidate = previous;
                    }
                }
            }
        }
        height = bestHeight;
        boolean turned = bestF != savedF;
        facing = bestF;
        lat = bestLat;
        int used = height * side * side;
        System.arraycopy(bestCells, 0, cells, 0, used);
        java.util.Arrays.fill(cells, used, cells.length, 0);
        badCount = 0;
        problems = 0;
        int[] count = new int[stageCount.length];
        List<Station> found = new ArrayList<Station>();
        hatches.clear();
        sockets.clear();
        boolean firstBad = true;
        for (int b = 0; b < height; b++) {
            for (int c = 0; c < side; c++) {
                for (int a = 0; a < side; a++) {
                    int code = cells[cellIndex(a, b, c)];
                    int[] w = world(a, b, c);
                    if ((code & BAD) != 0) {
                        badCount++;
                        problems |= shell(a, b, c) ? P_FRAME : P_INSIDE;
                        if (firstBad) {
                            firstBad = false;
                            badX = w[0];
                            badY = w[1];
                            badZ = w[2];
                        }
                        continue;
                    }
                    TileEntity te = worldObj.getTileEntity(w[0], w[1], w[2]);
                    if (te instanceof FactoryLinkSC.Part) {
                        ((FactoryLinkSC.Part) te).link().bind(xCoord, yCoord, zCoord);
                        if (te instanceof TileEntityFactorySocketSC) {
                            sockets.add((TileEntityFactorySocketSC) te);
                        } else if (te instanceof TileEntityFactoryHatchSC) {
                            hatches.add(new int[]{w[0], w[1], w[2], code == C_FLUID_HATCH ? 1 : 0});
                        }
                    } else if (te instanceof TileEntityMachineSC && !shell(a, b, c)) {
                        MachineType t = ((TileEntityMachineSC) te).getMachineType();
                        int st = groupOf(t);
                        int streams = t == MachineType.INDUCTION_FURNACE ? 2 : 1;
                        for (int s = 0; s < streams; s++) {
                            Station n = new Station();
                            n.x = w[0];
                            n.y = w[1];
                            n.z = w[2];
                            n.stream = s;
                            n.type = t;
                            n.stage = st;
                            found.add(n);
                        }
                        count[st] += streams;
                    }
                }
            }
        }
        if (!equipped(count)) {
            problems |= P_CRUSHER;
        }
        boolean was = formed;
        formed = problems == 0;
        // the jobs of machines that stay go on; the others' pieces go back into the chain
        List<Station> old = new ArrayList<Station>(stations);
        old.addAll(loadedJobs);
        loadedJobs.clear();
        for (Station o : old) {
            if (o.job == null) {
                continue;
            }
            int at = -1;
            for (int i = 0; i < found.size() && at < 0; i++) {
                Station n = found.get(i);
                at = n.x == o.x && n.y == o.y && n.z == o.z && n.stream == o.stream && n.type == o.type && n.job == null ? i : -1;
            }
            if (at >= 0) {
                o.stage = found.get(at).stage;
                found.set(at, o);
            } else {
                giveBack(o);
            }
        }
        stations.clear();
        stations.addAll(found);
        if (!java.util.Arrays.equals(count, stageCount)) {
            System.arraycopy(count, 0, stageCount, 0, count.length);
            routeKey++;
        }
        if (turned || was != formed) {
            look = formed ? LOOK_ON : LOOK_OFF;
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
            markDirty();
        }
        return true;
    }

    /** One try: the cells of the box at the current facing / lat. @return wrong blocks, -1: a chunk isn't loaded */
    private int evaluate(int[] out, int limit) {
        int bad = 0;
        for (int b = 0; b < height; b++) {
            for (int c = 0; c < side; c++) {
                for (int a = 0; a < side; a++) {
                    int[] w = world(a, b, c);
                    if (!worldObj.blockExists(w[0], w[1], w[2])) {
                        return -1;
                    }
                    int code = code(a, b, c, w);
                    out[cellIndex(a, b, c)] = code;
                    if ((code & BAD) != 0) {
                        if (++bad >= limit) {
                            return bad;
                        }
                    }
                }
            }
        }
        return bad;
    }

    private int code(int a, int b, int c, int[] w) {
        Block block = worldObj.getBlock(w[0], w[1], w[2]);
        boolean air = block.isAir(worldObj, w[0], w[1], w[2]);
        if (shell(a, b, c)) {
            if (a == lat && b == 1 && c == 0) {
                return C_CONTROLLER;
            }
            if (block == wall()) {
                int m = worldObj.getBlockMetadata(w[0], w[1], w[2]);
                switch (m) {
                    case BlockFactorySC.CASING:
                        return C_CASING;
                    case BlockFactorySC.VENT:
                        return C_VENT;
                    case BlockFactorySC.ITEM_HATCH:
                        return C_ITEM_HATCH;
                    case BlockFactorySC.FLUID_HATCH:
                        return C_FLUID_HATCH;
                    case BlockFactorySC.SOCKET:
                        return C_SOCKET;
                    case BlockFactorySC.RADIATOR:
                        return C_RADIATOR;
                    default:
                        return C_CONTROLLER | BAD;           // a second controller in the wall
                }
            }
            return (air ? C_AIR : C_WRONG) | BAD;
        }
        if (air) {
            return C_AIR;
        }
        TileEntity te = worldObj.getTileEntity(w[0], w[1], w[2]);
        if (te instanceof TileEntityMachineSC) {
            return machineCode(((TileEntityMachineSC) te).getMachineType());
        }
        return takesDisposal() && block == com.sc.init.ModBlocks.disposalTank ? C_DISPOSAL : C_WRONG | BAD;
    }

    // ------------------------------------------------------------------ the screen's buttons

    /** «Выгрузить в сундуки» and the Ejector module: the outputs pushed into the inventories next to the item hatches (not in «Только вход»). @return items moved */
    public int unloadToHatches() {
        int moved = 0;
        for (int[] h : hatches) {
            if (h[3] != 0) {
                continue;
            }
            TileEntityFactoryHatchSC hte = hatchTile(h);
            if (hte == null || hte.mode() == TileEntityFactoryHatchSC.MODE_IN) {
                continue;
            }
            for (ForgeDirection d : ForgeDirection.VALID_DIRECTIONS) {
                TileEntity te = outside(h, d);
                if (!(te instanceof IInventory) || te instanceof TileEntityMachineSC) {
                    continue;
                }
                for (int i = FIRST_OUT; i < FIRST_FILTER; i++) {
                    if (slots[i] == null) {
                        continue;
                    }
                    int before = slots[i].stackSize;
                    slots[i].stackSize = com.sc.util.InvUtilSC.insert((IInventory) te, d, slots[i]);
                    moved += before - slots[i].stackSize;
                    if (slots[i].stackSize <= 0) {
                        slots[i] = null;
                    }
                }
            }
        }
        if (moved > 0) {
            markDirty();
        }
        return moved;
    }

    /** A neighbour of hatch `h` (no part of a plant), null - none / not loaded. */
    TileEntity outside(int[] h, ForgeDirection d) {
        int x = h[0] + d.offsetX, y = h[1] + d.offsetY, z = h[2] + d.offsetZ;
        TileEntity te = worldObj.blockExists(x, y, z) ? worldObj.getTileEntity(x, y, z) : null;
        return te instanceof FactoryLinkSC.Part || te instanceof TileEntityFactorySC || inside(x, y, z) ? null : te;
    }

    /** One of the 3 x 1 x 3 machine places. */
    private boolean inside(int x, int y, int z) {
        for (Station s : stations) {
            if (s.x == x && s.y == y && s.z == z) {
                return true;
            }
        }
        return false;
    }

    /** The Puller module: what the plant processes out of the inventories touching the item hatches, water into the fluid hatches. */
    private void pullFromHatches() {
        int budget = PULL_ITEMS + PULL_ITEMS * chainBoost / 2;
        for (int[] h : hatches) {
            TileEntityFactoryHatchSC hte = hatchTile(h);
            if (hte == null || hte.mode() == TileEntityFactoryHatchSC.MODE_OUT) {
                continue;
            }
            for (ForgeDirection d : ForgeDirection.VALID_DIRECTIONS) {
                TileEntity te = outside(h, d);
                if (h[3] != 0) {
                    if (te instanceof IFluidHandler) {
                        pullFluid((IFluidHandler) te, d);
                    }
                    continue;
                }
                if (!(te instanceof IInventory) || te instanceof TileEntityMachineSC) {
                    continue;
                }
                IInventory from = (IInventory) te;
                for (int slot : com.sc.util.InvUtilSC.slots(from, d)) {
                    if (budget <= 0) {
                        return;
                    }
                    ItemStack s = from.getStackInSlot(slot);
                    if (s != null && s.stackSize > 0 && fits(s) && com.sc.util.InvUtilSC.canTake(from, slot, s, d) && !filtered(s)
                            && wants(s)) {
                        budget -= com.sc.util.InvUtilSC.move(from, slot, d, (IInventory) hte, d, Math.min(budget, s.stackSize), worldObj,
                                h[0] + 0.5 + d.offsetX, h[1] + 1.2 + d.offsetY, h[2] + 0.5 + d.offsetZ);
                    }
                }
            }
        }
    }

    /** Some input slot could take it: a quick look before asking what the plant makes of it. */
    private boolean fits(ItemStack s) {
        for (int i : hatchSlots()) {
            if ((i < FIRST_OUT || i >= FIRST_FILTER) && (slots[i] == null || same(slots[i], s) && slots[i].stackSize < slots[i].getMaxStackSize())) {
                return true;
            }
        }
        return false;
    }

    private void pullFluid(IFluidHandler from, ForgeDirection d) {
        FluidTankInfo[] infos = from.getTankInfo(d.getOpposite());
        for (int i = 0; infos != null && i < infos.length; i++) {
            FluidStack there = infos[i] == null ? null : infos[i].fluid;
            if (there == null || there.amount <= 0 || !acceptsFluid(there.getFluid())) {
                continue;
            }
            FluidStack can = from.drain(d.getOpposite(), new FluidStack(there.getFluid(), FLUID_MOVE), false);
            int room = can == null ? 0 : fillInput(can, false);
            FluidStack got = room <= 0 ? null : from.drain(d.getOpposite(), new FluidStack(there.getFluid(), room), true);
            if (got != null && got.amount > 0) {
                int put = fillInput(got, true);
                if (put < got.amount) {                        // a foreign tank gave more than asked
                    from.fill(d.getOpposite(), new FluidStack(got.getFluid(), got.amount - put), true);
                }
            }
        }
    }

    /** The Ejector module: what the fluid hatches give into the tanks and pipes touching them. */
    private void pushFluids() {
        for (int[] h : hatches) {
            TileEntityFactoryHatchSC hte = hatchTile(h);
            if (h[3] == 0 || hte == null || hte.mode() == TileEntityFactoryHatchSC.MODE_IN) {
                continue;
            }
            for (ForgeDirection d : ForgeDirection.VALID_DIRECTIONS) {
                FluidStack held = given(hte);
                TileEntity te = held == null || held.amount <= 0 ? null : outside(h, d);
                if (!(te instanceof IFluidHandler) || !((IFluidHandler) te).canFill(d.getOpposite(), held.getFluid())) {
                    continue;
                }
                FluidStack offer = held.copy();
                offer.amount = Math.min(FLUID_MOVE, held.amount);
                int most = offer.amount, took = Math.min(most, ((IFluidHandler) te).fill(d.getOpposite(), offer, true));
                if (took > 0) {
                    offer.amount = took;
                    give(hte, offer, true);
                    markDirty();
                }
            }
        }
    }

    /** «Сортировать»: the outputs merged and in order (by item, then damage). */
    public void sortOutputs() {
        List<ItemStack> all = new ArrayList<ItemStack>();
        for (int i = FIRST_OUT; i < FIRST_FILTER; i++) {
            if (slots[i] != null) {
                all.add(slots[i]);
                slots[i] = null;
            }
        }
        Collections.sort(all, new Comparator<ItemStack>() {
            @Override
            public int compare(ItemStack x, ItemStack y) {
                int a = Item.getIdFromItem(x.getItem()), b = Item.getIdFromItem(y.getItem());
                return a != b ? a - b : x.getItemDamage() - y.getItemDamage();
            }
        });
        for (ItemStack s : all) {
            insertOutput(s);
        }
        markDirty();
    }

    /** The fluid hatch's filling: water (what the washer takes) into the input tank. */
    public int fillInput(FluidStack f, boolean doFill) {
        if (f == null || !acceptsFluid(f.getFluid())) {
            return 0;
        }
        int n = inTank.fill(f, doFill);
        if (n > 0 && doFill) {
            markDirty();
        }
        return n;
    }

    /** Its tanks for pipes and gauges. */
    public FluidTankInfo[] tankInfo() {
        return new FluidTankInfo[]{inTank.getInfo(), outTank.getInfo()};
    }

    public boolean acceptsFluid(Fluid f) {
        return f != null && (f == FluidRegistry.WATER || RecipeRegistry.isValidFluidInput(MachineType.ORE_WASHER, f));
    }

    /** Everything it holds, for the broken controller's drop (inputs, outputs, filters, the chain, the machines' pieces). */
    public List<ItemStack> dropsOnBreak() {
        List<ItemStack> l = new ArrayList<ItemStack>();
        for (int i = 0; i < slots.length; i++) {
            if (slots[i] != null) {
                l.add(slots[i]);
                slots[i] = null;
            }
        }
        for (Work w : work) {
            l.add(w.stack);
        }
        work.clear();
        for (Station s : stations) {
            if (s.job != null) {
                drops(s, l);
                s.job = null;
            }
        }
        for (Station s : loadedJobs) {
            if (s.job != null) {
                drops(s, l);
            }
        }
        loadedJobs.clear();
        return l;
    }

    /** What a busy machine's job drops. */
    void drops(Station s, List<ItemStack> to) {
        to.add(s.job);
        if (s.with != null) {
            to.add(s.with);
        }
    }

    // ------------------------------------------------------------------ IInventory (the screen and the item hatches)

    // -------------------------------- ME Factory Gateway

    private long meRequests;

    @Override
    public int meLines() {
        return 0;
    }

    @Override
    public ItemStack meLineItem(int line) {
        return null;
    }

    @Override
    public Fluid meLineFluid(int line) {
        return null;
    }

    @Override
    public boolean meLineOn(int line) {
        return !off();
    }

    @Override
    public void meSetLineOn(int line, boolean on) {
        if (off() == on) {
            toggleOff();
        }
    }

    @Override
    public void meRequestLine(int line, boolean requested) {
        long bit = 1L << line;
        meRequests = requested ? meRequests | bit : meRequests & ~bit;
    }

    boolean meRequested(int line) {
        return (meRequests & (1L << line)) != 0;
    }

    @Override
    public int meStock(int line) {
        return meTake(line, Integer.MAX_VALUE, false);
    }

    @Override
    public int meTake(int line, int amount, boolean doTake) {
        return meTakeOutput(meLineItem(line), amount, doTake);
    }

    /** The real output slots, excluding internal ingredients and items still being worked on. */
    public ItemStack[] meOutputs() {
        int end = meOutputEnd();
        ItemStack[] result = new ItemStack[end - FIRST_OUT];
        for (int i = FIRST_OUT; i < end; i++) {
            result[i - FIRST_OUT] = slots[i] == null ? null : slots[i].copy();
        }
        return result;
    }

    public int meTakeOutput(ItemStack product, int amount, boolean doTake) {
        int taken = 0;
        for (int i = FIRST_OUT; i < meOutputEnd() && taken < amount; i++) {
            if (same(slots[i], product)) {
                int n = Math.min(amount - taken, slots[i].stackSize);
                if (doTake) {
                    decrStackSize(i, n);
                }
                taken += n;
            }
        }
        return taken;
    }

    int meOutputEnd() {
        return FIRST_OUT + OUT_SLOTS;
    }

    /** Whether the ordinary ore plant can process this ore with its current stages and filters. */
    public boolean meAcceptsOre(ItemStack sample) {
        return meOreLine() && meCanProcessOre(sample) && wants(sample);
    }

    /** The plant has a line for any ore (the gateway's ore list): the ordinary plant, the Improved one's ores' line (2026-12-10). */
    public boolean meOreLine() {
        return meLines() == 0;
    }

    /** The ore line could process this ore with the machines it has (whatever its switch, inputs and queues now). */
    public boolean meCanProcessOre(ItemStack sample) {
        return meOreLine() && (hasOrePrefix(sample, "ore") || hasOrePrefix(sample, "crushed")) && !filtered(sample) && wants(sample);
    }

    /** The ores' line's own switch (the ordinary plant: the plant's). */
    public boolean meOreLineOn() {
        return !off();
    }

    public void meSetOreLineOn(boolean on) {
        if (off() == on) {
            toggleOff();
        }
    }

    /** The gateway brings this material (meMaterial) now. */
    public boolean meMaterialWanted(int material) {
        return true;
    }

    /** The machine kind an ME line can't work without (-1: it has all); the kinds as in sc.gui.factory.line.kinds.N. */
    public int meLineLacks(int line) {
        return -1;
    }

    @Override
    public int meMaterials() {
        return 0;
    }

    @Override
    public ItemStack meMaterial(int material) {
        return null;
    }

    @Override
    public ItemStack[] meMaterialVariants(int material) {
        return new ItemStack[]{meMaterial(material)};
    }

    @Override
    public int meMaterialStock(int material) {
        return meInputStock(meMaterial(material));
    }

    public int meInputStock(ItemStack sample) {
        int count = 0;
        for (int i : hatchSlots()) {
            if (meInputSlot(i, sample) && same(slots[i], sample)) {
                count += slots[i].stackSize;
            }
        }
        return count;
    }

    boolean meInputSlot(int slot, ItemStack sample) {
        return sample != null && (slot < IN_SLOTS || slot >= SLOTS) && isItemValidForSlot(slot, sample);
    }

    @Override
    public int meInputRoom(ItemStack sample) {
        int room = 0;
        for (int i : hatchSlots()) {
            if (meInputSlot(i, sample) && (slots[i] == null || same(slots[i], sample))) {
                room += Math.max(0, Math.min(sample.getMaxStackSize(), getInventoryStackLimit())
                        - (slots[i] == null ? 0 : slots[i].stackSize));
            }
        }
        return room;
    }

    @Override
    public void meOffer(ItemStack sample) {
        for (int i : hatchSlots()) {
            if (sample.stackSize <= 0) {
                break;
            }
            if (meInputSlot(i, sample)) {
                merge(sample, i, i + 1, 1);
            }
        }
    }

    @Override
    public Fluid[] meFeedFluids() {
        return new Fluid[]{FluidRegistry.WATER};
    }

    @Override
    public boolean meWorking() {
        return formed() && !off();
    }

    @Override
    public int getSizeInventory() {
        return slots.length;
    }

    @Override
    public ItemStack getStackInSlot(int i) {
        return i >= 0 && i < slots.length ? slots[i] : null;
    }

    @Override
    public ItemStack decrStackSize(int i, int n) {
        if (i < 0 || i >= slots.length || slots[i] == null) {
            return null;
        }
        ItemStack r;
        if (slots[i].stackSize <= n) {
            r = slots[i];
            slots[i] = null;
        } else {
            r = slots[i].splitStack(n);
        }
        markDirty();
        return r;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int i) {
        return null;
    }

    @Override
    public void setInventorySlotContents(int i, ItemStack s) {
        if (i >= 0 && i < slots.length) {
            slots[i] = s != null && s.stackSize <= 0 ? null : s;
            markDirty();
        }
    }

    @Override
    public String getInventoryName() {
        return "container.siliconage.factory";
    }

    @Override
    public boolean hasCustomInventoryName() {
        return false;
    }

    @Override
    public int getInventoryStackLimit() {
        return 64;
    }

    @Override
    public boolean isUseableByPlayer(EntityPlayer p) {
        return worldObj.getTileEntity(xCoord, yCoord, zCoord) == this && p.getDistanceSq(xCoord + 0.5, yCoord + 0.5, zCoord + 0.5) <= 64;
    }

    @Override
    public void openInventory() {
    }

    @Override
    public void closeInventory() {
    }

    /** Inputs: anything (what can't be processed passes through); outputs: nothing put in; filters: anything; the modules' own slots. */
    @Override
    public boolean isItemValidForSlot(int i, ItemStack s) {
        if (i >= FIRST_UPGRADE) {
            return isModule(s);
        }
        return i < IN_SLOTS || i >= FIRST_FILTER;
    }

    /** Only through the hatches: the controller's own faces take and give nothing. */
    @Override
    public int[] getAccessibleSlotsFromSide(int side) {
        return NO_SLOTS;
    }

    @Override
    public boolean canInsertItem(int i, ItemStack s, int side) {
        return false;
    }

    @Override
    public boolean canExtractItem(int i, ItemStack s, int side) {
        return false;
    }

    // ------------------------------------------------------------------ NBT and the client's copy (facing, look)

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        NBTTagCompound t = nbt.getCompoundTag(NBT);
        java.util.Arrays.fill(slots, null);
        NBTTagList inv = t.getTagList("inv", 10);
        for (int k = 0; k < inv.tagCount(); k++) {
            NBTTagCompound s = inv.getCompoundTagAt(k);
            int i = s.getByte("i") & 255;
            if (i < slots.length) {
                slots[i] = ItemStack.loadItemStackFromNBT(s);
            }
        }
        inTank.setFluid(null);
        outTank.setFluid(null);
        inTank.readFromNBT(t.getCompoundTag("in"));
        outTank.readFromNBT(t.getCompoundTag("out"));
        last = t.hasKey("last") ? Math.max(0, Math.min(ST_SMELT, t.getInteger("last"))) : t.getBoolean("dust") ? ST_SPIN : ST_SMELT;
        off = t.getBoolean("off");
        facing = t.hasKey("f") ? Math.max(2, Math.min(5, t.getInteger("f"))) : 3;
        setHeightClient(t.getInteger("height"));
        lat = t.hasKey("lat") ? Math.max(1, Math.min(side - 2, t.getInteger("lat"))) : 2;
        processed = t.getLong("done");
        byproducts = t.getLong("by");
        byKinds.clear();
        NBTTagList bl = t.getTagList("byKinds", 10);
        for (int k = 0; k < bl.tagCount(); k++) {
            ItemStack s = ItemStack.loadItemStackFromNBT(bl.getCompoundTagAt(k));
            if (s != null) {
                s.stackSize = bl.getCompoundTagAt(k).getInteger("n");
                byKinds.add(s);
            }
        }
        fitTanks();
        work.clear();
        NBTTagList wl = t.getTagList("work", 10);
        for (int k = 0; k < wl.tagCount(); k++) {
            NBTTagCompound w = wl.getCompoundTagAt(k);
            ItemStack s = ItemStack.loadItemStackFromNBT(w);
            if (s != null) {
                s.stackSize = w.getInteger("n");
                work.add(new Work(s, w.getInteger("d")));
            }
        }
        loadedJobs.clear();
        NBTTagList jl = t.getTagList("jobs", 10);
        for (int k = 0; k < jl.tagCount(); k++) {
            NBTTagCompound j = jl.getCompoundTagAt(k);
            ItemStack s = ItemStack.loadItemStackFromNBT(j);
            int type = j.getInteger("t");
            if (s == null || type < 0 || type >= MachineType.values().length) {
                continue;
            }
            Station st = new Station();
            st.x = j.getInteger("x");
            st.y = j.getInteger("y");
            st.z = j.getInteger("z");
            st.stream = j.getInteger("s");
            st.type = MachineType.values()[type];
            st.stage = groupOf(st.type);
            st.node = j.getInteger("node");
            st.meLine = j.getInteger("meLine");
            st.meQuota = j.getInteger("meQuota");
            st.with = j.hasKey("with") ? ItemStack.loadItemStackFromNBT(j.getCompoundTag("with")) : null;
            if (st.stage < 0) {
                continue;
            }
            st.progress = j.getInteger("p");
            st.total = j.getInteger("tot");
            st.eu = j.getInteger("eu");
            st.job = s;
            loadedJobs.add(st);
        }
        dirty = true;
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        NBTTagCompound t = new NBTTagCompound();
        NBTTagList inv = new NBTTagList();
        for (int i = 0; i < slots.length; i++) {
            if (slots[i] != null) {
                NBTTagCompound s = new NBTTagCompound();
                s.setByte("i", (byte) i);
                slots[i].writeToNBT(s);
                inv.appendTag(s);
            }
        }
        t.setTag("inv", inv);
        t.setTag("in", inTank.writeToNBT(new NBTTagCompound()));
        t.setTag("out", outTank.writeToNBT(new NBTTagCompound()));
        t.setInteger("last", last);
        t.setBoolean("off", off);
        t.setInteger("f", facing);
        t.setInteger("lat", lat);
        t.setInteger("height", height);
        t.setLong("done", processed);
        t.setLong("by", byproducts);
        NBTTagList bl = new NBTTagList();
        for (ItemStack s : byKinds) {
            NBTTagCompound c = new NBTTagCompound();
            s.writeToNBT(c);
            c.setInteger("n", s.stackSize);
            bl.appendTag(c);
        }
        t.setTag("byKinds", bl);
        NBTTagList wl = new NBTTagList();
        for (Work w : work) {
            NBTTagCompound c = new NBTTagCompound();
            w.stack.writeToNBT(c);
            c.setInteger("n", w.stack.stackSize);
            c.setInteger("d", w.done);
            wl.appendTag(c);
        }
        t.setTag("work", wl);
        NBTTagList jl = new NBTTagList();
        List<Station> all = new ArrayList<Station>(stations);
        all.addAll(loadedJobs);
        for (Station st : all) {
            if (st.job == null) {
                continue;
            }
            NBTTagCompound c = new NBTTagCompound();
            st.job.writeToNBT(c);
            c.setInteger("x", st.x);
            c.setInteger("y", st.y);
            c.setInteger("z", st.z);
            c.setInteger("s", st.stream);
            c.setInteger("t", st.type.ordinal());
            c.setInteger("p", st.progress);
            c.setInteger("tot", st.total);
            c.setInteger("eu", st.eu);
            c.setInteger("node", st.node);
            if (st.meQuota > 0) {
                c.setInteger("meLine", st.meLine);
                c.setInteger("meQuota", st.meQuota);
            }
            if (st.with != null) {
                c.setTag("with", st.with.writeToNBT(new NBTTagCompound()));
            }
            jl.appendTag(c);
        }
        t.setTag("jobs", jl);
        nbt.setTag(NBT, t);
    }

    @Override
    public Packet getDescriptionPacket() {
        NBTTagCompound t = new NBTTagCompound();
        t.setInteger("f", facing);
        t.setInteger("l", look);
        return new S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 0, t);
    }

    @Override
    public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity pkt) {
        NBTTagCompound t = pkt.func_148857_g();
        facing = Math.max(2, Math.min(5, t.getInteger("f")));
        look = t.getInteger("l");
        if (worldObj != null) {
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        }
    }

    // ------------------------------------------------------------------ the client's copy for the screen (the container fills it)

    public void setClientState(int facing, int lat, boolean formed, boolean off, int last, int status, int problems, int badCount, int bx, int by,
                               int bz) {
        this.facing = facing >= 2 && facing <= 5 ? facing : 3;
        this.lat = lat >= 1 && lat <= side - 2 ? lat : 2;
        this.formed = formed;
        this.off = off;
        this.last = last;
        this.status = status;
        this.problems = problems;
        this.badCount = badCount;
        this.badX = bx;
        this.badY = by;
        this.badZ = bz;
    }

    public void setCellClient(int i, int code) {
        if (i >= 0 && i < cells.length) {
            cells[i] = code;
        }
    }

    /** For the world test: the machines' jobs and the chain, as text. */
    public String debugState() {
        StringBuilder b = new StringBuilder();
        for (Station st : stations) {
            b.append(st.type).append(':').append(st.job == null ? "-" : st.job.getDisplayName() + "x" + st.job.stackSize).append(' ')
                    .append(st.progress).append('/').append(st.total).append(" eu").append(st.eu)
                    .append(st.cooling ? " cooling; " : "; ");
        }
        b.append("work:");
        for (Work w : work) {
            b.append(' ').append(w.stack.getDisplayName()).append('x').append(w.stack.stackSize).append(" d").append(w.done).append(" n")
                    .append(next(w));
        }
        return b.toString();
    }

    /** For the world test: a scan now. */
    public void scanForTest() {
        dirty = false;
        waiting = !scan();
    }
}
