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
import com.sc.machine.UpgradeType;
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
import net.minecraftforge.fluids.IFluidHandler;

/**
 * The Improved Chemical Plant's controller (2026-12-06): TileEntityFactorySC's box 7 x 3 x 7 (BlockFactorySC "factoryChemAdv"), EV; 22
 * substances in six groups, a line each (FactoryLinesSC): a switch «Делать», a stock to keep, an output mode - «Выдавать» (the hatches give
 * it), «Себе» (only the machines inside use it), «Сливать» (given too, and what is over the stock goes into a Disposal Tank inside - none: as
 * «Выдавать»). Some fluids have two makers (hydrogen, diesel): the free one goes. What the chains inside take is made first and kept
 * (AHEAD); a by-product with no room makes its machine wait, unless it is poured off.
 * <p>
 * The tanks: 64 000 mB, a Tank Extension module +32 000 (four at most). The store - 27 slots of any of the eleven materials; the rubber and
 * the plates come out into eight output slots. Fluid hatches: one substance for a pipe, or «Всё, что примут» - the plant itself pushes each
 * substance only into a tank already holding it, a machine or another plant taking it by its recipes (never into an empty foreign tank).
 * NBT "scFactoryChemAdv".
 */
public class TileEntityFactoryChemAdvSC extends TileEntityFactoryNodesSC implements FactoryLinesSC, FactoryMeSC {

    public static final int SIDE_ADV = 7;
    /** The fluids: water, then the 22 substances (line + 1), group by group. */
    public static final int WATER = 0, OXYGEN = 1, ARGON = 2, HELIUM = 3, KRYPTON = 4, HYDROGEN = 5, LYE = 6, CHLORINE = 7, HEAVY_WATER = 8,
            DEUTERIUM = 9, FLUORINE = 10, HCL = 11, HF = 12, DEVELOPER = 13, OIL = 14, DIESEL = 15, RESIST = 16, PH3 = 17, BCL3 = 18, ASH3 = 19,
            TICL4 = 20, ZRCL4 = 21, SIHCL3 = 22, FLUIDS = 23, LINES = 22;
    /** The groups' first fluids, then the end: air, water and salt, acids, oil, doping, metallurgy. */
    public static final int[] GROUPS = {OXYGEN, HYDROGEN, HCL, OIL, PH3, TICL4, FLUIDS};
    /** The materials. */
    public static final int M_HALITE = 0, M_COAL = 1, M_LITHIUM = 2, M_NEODYMIUM = 3, M_PLATINUM = 4, M_ARSENIC = 5, M_TITANIUM = 6, M_CARBON = 7,
            M_ZIRCONIUM = 8, M_SILICON = 9, M_RARE = 10, MATERIALS = 11;
    /** The operations. */
    public static final int AIR = 0, HELIUM_OP = 1, BRINE = 2, SALT = 3, SPLIT = 4, HEAVY = 5, LITHIUM = 6, ACID = 7, HF_OP = 8, DEVELOP = 9,
            ENRICH = 10, COAL = 11, PHOSPHINE = 12, BORON = 13, ARSINE = 14, TITANIUM = 15, ZIRCONIUM = 16, SILANE = 17, CRACK = 18, CRACK_RARE = 19,
            REFINE = 20, NODES = 21;
    public static final MachineType[] MACHINES = {MachineType.CHEM_REACTOR, MachineType.CHLOR_ALKALI_ELECTROLYZER, MachineType.AIR_SEPARATOR,
            MachineType.REFINERY};
    static final int[] NODE_KIND = {2, 2, 1, 1, 1, 1, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 3, 3, 3};
    /** What an operation is for (its recipe is found by it), what it takes of the store. */
    private static final int[] NODE_FLUID = {OXYGEN, HELIUM, LYE, HYDROGEN, HYDROGEN, DEUTERIUM, FLUORINE, HCL, HF, DEVELOPER, HEAVY_WATER, OIL, PH3,
            BCL3, ASH3, TICL4, ZRCL4, SIHCL3, DIESEL, DIESEL, RESIST};
    private static final int[][] NODE_MATERIALS = {{}, {}, {M_HALITE}, {M_HALITE}, {}, {}, {M_LITHIUM}, {}, {}, {}, {}, {M_COAL}, {M_NEODYMIUM},
            {M_HALITE}, {M_ARSENIC}, {M_TITANIUM, M_CARBON}, {M_ZIRCONIUM}, {M_SILICON}, {}, {M_RARE}, {M_PLATINUM}};
    /** What makes each fluid (the by-products that count too). */
    private static final int[][] MAKERS = {{}, {AIR}, {AIR}, {HELIUM_OP}, {HELIUM_OP}, {SALT, SPLIT}, {BRINE}, {BRINE}, {ENRICH}, {HEAVY},
            {LITHIUM}, {ACID}, {HF_OP}, {DEVELOP}, {COAL}, {CRACK_RARE, CRACK}, {REFINE}, {PHOSPHINE}, {BORON}, {ARSINE}, {TITANIUM}, {ZIRCONIUM},
            {SILANE}};

    /** A line's output mode (INFO_MODE). */
    public static final int MODE_GIVE = 0, MODE_OWN = 1, MODE_SPILL = 2, MODES = 3, INFO_MODE = INFO_LEFT;
    /** own(what, picked): the picked line's mode, the picked hatch's fluid on or back. */
    public static final int OWN_MODE = 0, OWN_HATCH_NEXT = 1, OWN_HATCH_BACK = 2;
    /** The screen's ints: the fluids, runs left of the platinum, the energy, the lines. */
    public static final int I_CATALYST = FLUIDS, P_NEED = FLUIDS + 1, P_INCOME = FLUIDS + 2, FIRST_LINE = FLUIDS + 3,
            INFOS = FIRST_LINE + LINES * LINE_INFOS;
    /** A line's state; the bits from the 8th - what of. */
    public static final int L_OFF = 0, L_FULL = 1, L_STOPPED = 2, L_NOENERGY = 3, L_PLATES = 4, L_WAIT = 5, L_LACKS = 6, L_QUEUE = 7, L_WORK = 8;

    /** The store: the input slots 0..8 and EXTRA more after the modules'; the outputs. */
    public static final int EXTRA = 18, STORE = TileEntityFactorySC.IN_SLOTS + EXTRA, OUTS = 8;
    public static final int TANK_BASE = 64000, TANK_STEP = 32000;
    private static final int ENERGY = 1600000, BUCKET = 1000, CATALYST = 4, RATE_SECONDS = 120, GIVE_INTERVAL = 10, GIVE = 1000;
    /** Made ahead of what the machines inside take; the stock to keep at first. */
    private static final int AHEAD = 2000, KEEP = 16;
    private static final int[] HATCH = new int[STORE + OUTS];
    private static final Random RAND = new Random();
    /** The machine places on the «Склад» tab: the store 9 x 3, the outputs 4 x 2. */
    private static final int STORE_X = 16, STORE_Y = 50, OUT_X = 234;
    private static final int[] OFF = {-5000, -5000};

    static {
        for (int i = 0; i < HATCH.length; i++) {
            HATCH[i] = i < IN_SLOTS ? i : i < STORE ? SLOTS + i - IN_SLOTS : FIRST_OUT + i - STORE;
        }
    }

    private final int[] info = new int[INFOS];
    private final boolean[] on = new boolean[LINES];
    private final int[] target = new int[LINES], mode = new int[LINES];
    private final MachineRecipe[] recipes = new MachineRecipe[NODES];
    /** Each recipe's fluids: in A, in B, out A, out B (-1 - none of the plant's). */
    private final int[][] flows = new int[NODES][];
    /** The fluids with what the machines are making now; kept for the chains inside. */
    private final int[] soon = new int[FLUIDS], reserve = new int[FLUIDS];
    private final int[][] ring = new int[LINES][RATE_SECONDS];
    private final int[] second = new int[LINES], running = new int[LINES];
    /** When each operation began last: of equally wanted ones the longest idle goes first. */
    private final int[] began = new int[NODES], wanted = new int[NODES];
    /** How empty each line's stock is in quarters, 0..3 (4 - it needs nothing). */
    private final int[] empty = new int[LINES];
    private final java.util.Map<Integer, Integer> known = new java.util.HashMap<Integer, Integer>();
    private static ItemStack[][] samples;
    private int head, begun, capacity, idle;
    private boolean jam, spills;

    public TileEntityFactoryChemAdvSC() {
        super(Tier.EV, SIDE_ADV, MACHINES, NODE_KIND, SLOTS + EXTRA);
        java.util.Arrays.fill(on, true);
        java.util.Arrays.fill(target, KEEP);
    }

    @Override
    public BlockFactorySC wall() {
        return ModBlocks.factoryChemAdv;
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
    boolean takesDisposal() {
        return true;
    }

    @Override
    public int tankCapacity() {
        return TANK_BASE + Math.min(UpgradeType.MAX_TANK_UPGRADES, upgradeCount(UpgradeType.TANK_EXTENSION)) * TANK_STEP;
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

    /** A Disposal Tank stands inside: «Сливать» pours off. */
    public boolean spills() {
        return count(C_DISPOSAL) > 0;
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
            case HELIUM:
                return ModFluids.liquidHelium;
            case KRYPTON:
                return ModFluids.krypton;
            case HYDROGEN:
                return ModFluids.hydrogen;
            case LYE:
                return ModFluids.naoh;
            case CHLORINE:
                return ModFluids.chlorine;
            case HEAVY_WATER:
                return ModFluids.heavyWater;
            case DEUTERIUM:
                return ModFluids.deuterium;
            case FLUORINE:
                return ModFluids.fluorine;
            case HCL:
                return ModFluids.hcl;
            case HF:
                return ModFluids.hf;
            case DEVELOPER:
                return ModFluids.developer;
            case OIL:
                return ModFluids.crudeOil;
            case DIESEL:
                return ModFluids.diesel;
            case RESIST:
                return ModFluids.photoresist;
            case PH3:
                return ModFluids.ph3;
            case BCL3:
                return ModFluids.bcl3;
            case ASH3:
                return ModFluids.ash3;
            case TICL4:
                return ModFluids.ticl4;
            case ZRCL4:
                return ModFluids.zrcl4;
            default:
                return ModFluids.sihcl3;
        }
    }

    /** By name: in a world with the same fluid of another mod the stacks hold one object, ModFluids another. @return -1: none of the plant's */
    public static int index(FluidStack f) {
        return f == null ? -1 : index(f.getFluid());
    }

    public static int index(Fluid f) {
        for (int i = 0; i < FLUIDS && f != null; i++) {
            if (f.getName().equals(fluid(i).getName())) {
                return i;
            }
        }
        return -1;
    }

    /** The group a fluid is in (0..5). */
    public static int groupOf(int f) {
        int g = 0;
        while (g < GROUPS.length - 2 && f >= GROUPS[g + 1]) {
            g++;
        }
        return g;
    }

    /** What a tank holds (null - nothing). */
    public FluidStack held(int f) {
        return info[f] <= 0 ? null : new FluidStack(fluid(f), info[f]);
    }

    /** A material's items (the first - its picture). */
    public static ItemStack[] samples(int material) {
        if (samples == null) {
            samples = new ItemStack[][]{{new ItemStack(ModBlocks.oreSC, 1, OreEntry.HALITE.meta())}, {new ItemStack(Items.coal)},
                    {ModItems.dust.stackOf(Material.LITHIUM), crushed(11)}, {ModItems.dust.stackOf(Material.NEODYMIUM), crushed(10)},
                    {dust(9), dust(18)}, {dust(22)}, {dust(5)}, {dust(21)}, {dust(8)},
                    {new ItemStack(ModItems.siliconMaterial, 1, 1)}, {dust(19), dust(20)}};
        }
        return samples[material];
    }

    public static ItemStack sample(int material) {
        return samples(material)[0].copy();
    }

    /** The material's name with what else goes in for it (2026-12-09: lithium and neodymium dust first, the crushed ore still goes in). */
    public static String materialName(int material) {
        StringBuilder b = new StringBuilder();
        for (ItemStack s : samples(material)) {
            b.append(b.length() == 0 ? "" : " / ").append(s.getDisplayName());
        }
        return b.toString();
    }

    private static ItemStack dust(int meta) {
        return new ItemStack(ModItems.dust, 1, meta);
    }

    private static ItemStack crushed(int meta) {
        return new ItemStack(ModItems.crushedOre, 1, meta);
    }

    /** -1: no material of the plant's. */
    public int material(ItemStack s) {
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

    /** The store's slots: 0..8, then after the modules. */
    private static int storeSlot(int k) {
        return k < IN_SLOTS ? k : SLOTS + k - IN_SLOTS;
    }

    public int stock(int material) {
        int n = 0;
        for (int k = 0; k < STORE; k++) {
            ItemStack s = slots[storeSlot(k)];
            n += s != null && material(s) == material ? s.stackSize : 0;
        }
        return n;
    }

    /** What an operation takes of the store; what it is for. */
    public static int[] materialsOf(int node) {
        return NODE_MATERIALS[node];
    }

    public static int fluidOf(int node) {
        return NODE_FLUID[node];
    }

    public static int[] makers(int f) {
        return MAKERS[f];
    }

    /** An operation's recipe of its machine (both sides; null - taken away by another mod). */
    public MachineRecipe recipe(int node) {
        for (MachineRecipe r : recipes[node] != null ? java.util.Collections.<MachineRecipe>emptyList() : RecipeRegistry.recipesFor(machineOf(node))) {
            if ((index(r.fluidOutputA) == NODE_FLUID[node] || index(r.fluidOutputB) == NODE_FLUID[node]) && takes(r, NODE_MATERIALS[node])
                    && (node != AIR || r.fluidInputA == null)) {
                recipes[node] = r;
                flows[node] = new int[]{index(r.fluidInputA), index(r.fluidInputB), index(r.fluidOutputA), index(r.fluidOutputB)};
                break;
            }
        }
        return recipes[node];
    }

    /** The recipe's items are these materials, in any order. */
    private boolean takes(MachineRecipe r, int[] mats) {
        if (r.inputs.length != mats.length) {
            return false;
        }
        int seen = 0;
        for (ItemStack in : r.inputs) {
            int m = material(in), at = -1;
            for (int i = 0; i < mats.length && at < 0; i++) {
                at = mats[i] == m && (seen >> i & 1) == 0 ? i : -1;
            }
            if (at < 0) {
                return false;
            }
            seen |= 1 << at;
        }
        return true;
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
        FluidTankInfo[] all = new FluidTankInfo[FLUIDS];
        for (int t = 0; t < FLUIDS; t++) {
            all[t] = new FluidTankInfo(held(t), tankCapacity());
        }
        return all;
    }

    /** The hatches give it (not «Себе»). */
    public boolean gives(int f) {
        return f > WATER && f < FLUIDS && mode[f - 1] != MODE_OWN;
    }

    /** What may go out: the chains inside keep theirs. */
    public int spare(int f) {
        return gives(f) ? Math.max(0, info[f] - reserve[f]) : 0;
    }

    /** For a pipe that takes whatever there is - the fluid chosen for the hatch only («Всё» pushes by itself, see push). */
    @Override
    FluidStack given(TileEntityFactoryHatchSC hatch) {
        int f = hatch.fluid();
        return f <= WATER || f >= FLUIDS || spare(f) <= 0 ? null : new FluidStack(fluid(f), spare(f));
    }

    @Override
    FluidStack give(TileEntityFactoryHatchSC hatch, FluidStack want, boolean doDrain) {
        int f = index(want), n = f <= WATER || hatch.fluid() != 0 && hatch.fluid() != f ? 0 : Math.min(want.amount, spare(f));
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
        if (worldObj != null && !worldObj.isRemote && formed && !off() && worldObj.getTotalWorldTime() % GIVE_INTERVAL == 0) {
            push();
        }
    }

    /** The plant itself gives out through its fluid hatches (not «Только вход»): the chosen fluid into whatever takes it, «Всё» - see accepts. */
    private void push() {
        for (int i = 0; i < hatchCount(); i++) {
            int[] h = hatch(i);
            TileEntityFactoryHatchSC mine = h[3] == 0 || h[4] == TileEntityFactoryHatchSC.MODE_IN ? null : hatchTile(h);
            for (ForgeDirection d : ForgeDirection.VALID_DIRECTIONS) {
                IFluidHandler to = mine == null ? null : target(h, d);
                for (int f = OXYGEN; f < FLUIDS && to != null; f++) {
                    int n = Math.min(GIVE, spare(f));
                    if (n > 0 && (mine.fluid() == f || mine.fluid() == 0 && accepts(to, d, f)) && to.canFill(d.getOpposite(), fluid(f))) {
                        int took = to.fill(d.getOpposite(), new FluidStack(fluid(f), n), true);
                        info[f] -= Math.max(0, Math.min(n, took));
                    }
                }
            }
        }
    }

    /** What touches hatch h on side d: another plant's hatch, or a tank, pipe or machine outside (null - none). */
    private IFluidHandler target(int[] h, ForgeDirection d) {
        int x = h[0] + d.offsetX, y = h[1] + d.offsetY, z = h[2] + d.offsetZ;
        TileEntity te = worldObj.blockExists(x, y, z) ? worldObj.getTileEntity(x, y, z) : null;
        if (te instanceof TileEntityFactoryHatchSC) {
            TileEntityFactorySC other = ((TileEntityFactoryHatchSC) te).link().controller();
            return other == null || other == this ? null : (IFluidHandler) te;
        }
        te = outside(h, d);
        return te instanceof IFluidHandler ? (IFluidHandler) te : null;
    }

    /** «Всё, что примут»: a plant, a machine or an ME network takes what it will; any other tank - only a fluid it already holds. */
    static boolean accepts(IFluidHandler to, ForgeDirection d, int f) {
        if (to instanceof TileEntityFactoryHatchSC || to instanceof TileEntityMachineSC || isMeNetwork(to)) {
            return true;
        }
        FluidTankInfo[] tanks = to.getTankInfo(d.getOpposite());
        for (int i = 0; tanks != null && i < tanks.length; i++) {
            FluidStack there = tanks[i] == null ? null : tanks[i].fluid;
            if (there != null && there.amount > 0 && index(there) == f) {
                return true;
            }
        }
        return false;
    }

    /**
     * An ME network's fluid entry (Extra Cells' ME Fluid Interface, a part on an AE2 cable): its tank always looks
     * empty, yet it stores every fluid it is offered - canFill and fill decide, as for a plant.
     */
    static boolean isMeNetwork(Object to) {
        return to != null && isMeClass(to.getClass().getName());
    }

    /** A class of AE2 or Extra Cells (the self-test checks the names). */
    public static boolean isMeClass(String name) {
        return name.startsWith("extracells.") || name.startsWith("appeng.");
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

    @Override
    public void own(int what, int picked) {
        if (what == OWN_MODE && picked >= 0 && picked < LINES) {
            mode[picked] = (mode[picked] + 1) % MODES;
            recount();
            markDirty();
        } else if ((what == OWN_HATCH_NEXT || what == OWN_HATCH_BACK) && picked >= 0 && picked < hatchCount()) {
            int[] h = hatch(picked);
            TileEntityFactoryHatchSC hatch = hatchTile(h);
            if (h[3] != 0 && hatch != null) {
                hatch.setFluid((hatch.fluid() + (what == OWN_HATCH_NEXT ? 1 : FLUIDS - 1)) % FLUIDS);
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

    /** Not past what the chains inside keep (a «Себе» line too: the gateway takes only what is over their reserve). */
    @Override
    public int meTake(int line, int mb, boolean doTake) {
        int f = line + 1;
        int n = line >= 0 && line < LINES ? Math.max(0, Math.min(mb, info[f] - reserve[f])) : 0;
        if (n > 0 && doTake) {
            info[f] -= n;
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
        return TileEntityFactoryChemSC.copies(samples(m));
    }

    @Override
    public int meMaterialStock(int m) {
        return stock(m);
    }

    @Override
    public void meOffer(ItemStack s) {
        if (material(s) >= 0) {
            putBack(s);
        }
    }

    @Override
    public boolean meWorking() {
        return formed && !off();
    }

    // ------------------------------------------------------------------ in and out

    @Override
    public int inputs() {
        return IN_SLOTS;
    }

    /** The store 9 x 3 at the top left, the outputs 4 x 2 at the right; the filters aren't used. */
    @Override
    public int[] slotPlace(int i) {
        if (i >= FIRST_UPGRADE && i < SLOTS) {
            return null;
        }
        int k = i < IN_SLOTS ? i : i >= SLOTS ? i - SLOTS + IN_SLOTS : -1;
        if (k >= 0) {
            return new int[]{STORE_X + k % 9 * 18, STORE_Y + k / 9 * 18};
        }
        k = i - FIRST_OUT;
        return k >= 0 && k < OUTS ? new int[]{OUT_X + k % 4 * 18, STORE_Y + k / 4 * 18} : OFF;
    }

    private static boolean store(int i) {
        return i < IN_SLOTS || i >= SLOTS;
    }

    @Override
    public boolean isItemValidForSlot(int i, ItemStack s) {
        return store(i) ? material(s) >= 0 : i >= FIRST_UPGRADE && i < SLOTS && super.isItemValidForSlot(i, s);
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

    /** The rubber and the plates go out; no room - they wait. */
    @Override
    boolean flushFinal() {
        jam = false;
        for (Iterator<Work> it = work.iterator(); it.hasNext(); ) {
            Work w = it.next();
            if (material(w.stack) >= 0) {
                putBack(w.stack);
            } else {
                insertOutput(w.stack);
            }
            if (w.stack.stackSize <= 0) {
                it.remove();
            } else {
                jam = true;
            }
        }
        return jam;
    }

    /** Into the store; no room - stays as it is. */
    private void putBack(ItemStack s) {
        merge(s, 0, IN_SLOTS, IN_SLOTS);
        if (s.stackSize > 0) {
            merge(s, SLOTS, SLOTS + EXTRA, EXTRA);
        }
    }

    /** Nothing to take out of the machines: what they hold is fluids. */
    @Override
    public void take(int stage, EntityPlayer p) {
    }

    /** A job has its materials in it (the platinum stays in the refinery). */
    private static boolean carries(int node) {
        return NODE_MATERIALS[node].length > 0 && NODE_MATERIALS[node][0] != M_PLATINUM;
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
            addWork(s.job, -1);
            addWork(s.with, -1);
        }
    }

    private void storeProduct(Station st, FluidStack f) {
        int i=index(f);
        if (i<=WATER || st.meQuota==0 || st.meLine!=i-1) { store(f); return; }
        int keep=Math.min(f.amount, Math.max(0,reserve[i]-info[i]));
        FluidStack excess=f.copy();
        excess.amount=keep+groupJobs.collect(st,i-1,f.amount-keep);
        store(excess);
    }

    private void store(FluidStack f) {
        int i = index(f);
        if (i >= 0) {
            info[i] = Math.max(info[i], Math.min(capacity(), info[i] + f.amount));
        }
    }

    private int capacity() {
        return capacity > 0 ? capacity : tankCapacity();
    }

    // ------------------------------------------------------------------ the work

    private void foresee() {
        capacity = tankCapacity();
        spills = spills();
        System.arraycopy(info, 0, soon, 0, FLUIDS);
        for (Station s : stations) {
            if (s.job != null && recipe(s.node) != null) {
                for (int k = 2; k < 4; k++) {
                    if (flows[s.node][k] >= 0) {
                        soon[flows[s.node][k]] += flow(s.node, k).amount;
                    }
                }
            }
        }
    }

    /** A recipe's fluid, by its place in `flows`. */
    private FluidStack flow(int node, int k) {
        MachineRecipe r = recipes[node];
        return k == 0 ? r.fluidInputA : k == 1 ? r.fluidInputB : k == 2 ? r.fluidOutputA : r.fluidOutputB;
    }

    /** What is over the stock goes off (into the Disposal Tank). */
    private boolean pours(int f) {
        return f > WATER && spills && mode[f - 1] == MODE_SPILL;
    }

    /** The fluids an operation makes fit (-1), or the one that doesn't. */
    private int room(int node) {
        for (int k = 2; k < 4; k++) {
            int f = flows[node][k];
            if (f >= 0 && !pours(f) && soon[f] + flow(node, k).amount > capacity) {
                return f;
            }
        }
        return -1;
    }

    /** The line's stock isn't full and some maker's next portion of it fits (a full by-product holds the machine, not the line). */
    private boolean needs(int line) {
        int f = line + 1;
        if (!groupJobs.needs(f) && (!on[line] || soon[f] >= target[line] * BUCKET)) {
            return false;
        }
        for (int m : MAKERS[f]) {
            for (int k = 2; k < 4 && recipe(m) != null; k++) {
                if (flows[m][k] == f && (pours(f) || soon[f] + flow(m, k).amount <= capacity)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** The screen's numbers now (the tests: a plant read from NBT). */
    public void recountForTest() {
        recount();
    }

    /** How badly an operation is wanted: the emptiest stock it works for in quarters, 0..3 (4 - not wanted). */
    private int want(int node) {
        int best = 4;
        for (int l = 0; l < LINES; l++) {
            for (int m : MAKERS[l + 1]) {
                if (empty[l] < best && serves(node, m, 0)) {
                    best = empty[l];
                }
            }
        }
        return best;
    }

    /** `node` is `last` or makes what it, or what makes for it, is short of. */
    private boolean serves(int node, int last, int depth) {
        if (node == last) {
            return true;
        }
        for (int k = 0; k < 2 && depth < 4 && recipe(last) != null; k++) {
            int i = flows[last][k];
            if (i > WATER && soon[i] < AHEAD + flow(last, k).amount) {
                for (int m : MAKERS[i]) {
                    if (serves(node, m, depth + 1)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** What an operation can't start without: a line's state with what of (-1: it can). The fluids the machines inside make - not counted. */
    private int lacks(int node) {
        MachineRecipe r = recipe(node);
        if (r == null) {
            return L_STOPPED;
        }
        for (ItemStack in : r.inputs) {
            int m = material(in);
            if ((m != M_PLATINUM || info[I_CATALYST] == 0) && stock(m) < in.stackSize) {
                return L_LACKS | m << 8;
            }
        }
        if (!enough(node, true)) {
            return L_LACKS | MATERIALS << 8;
        }
        if (r.outputs.length > 0 && jam) {
            return L_PLATES;
        }
        int f = room(node);
        return f >= 0 ? L_WAIT | f << 8 : -1;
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
            empty[l] = needs(l) ? (groupJobs.needs(l+1) ? 0 : soon[l+1]*4/(target[l]*BUCKET)) : 4;
        }
        for (int node = 0; node < NODES; node++) {
            wanted[node] = recipe(node) == null ? 4 : want(node);
        }
    }

    @Override
    void dispatch() {
        if (idle > 0) {                                                   // nothing could start lately: a look every few ticks is enough
            idle--;
            return;
        }
        boolean looked = false, free = false;
        for (Station st : stations) {
            if (st.job != null) {
                continue;
            }
            free = true;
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
                free = false;
            }
        }
        idle = free ? 4 : 0;
    }

    private void start(Station st, int node) {
        MachineRecipe r = recipe(node);
        began[node] = ++begun;
        for (int k = 0; k < 2; k++) {
            if (flows[node][k] >= 0) {
                info[flows[node][k]] -= flow(node, k).amount;
            }
        }
        ItemStack[] got = new ItemStack[r.inputs.length];
        for (int j = 0; j < r.inputs.length; j++) {
            int m = material(r.inputs[j]);
            if (m == M_PLATINUM && info[I_CATALYST] > 0) {
                info[I_CATALYST]--;
                continue;
            }
            got[j] = take(m, r.inputs[j].stackSize);
            info[I_CATALYST] += m == M_PLATINUM ? CATALYST - 1 : 0;
        }
        boolean carries = carries(node);
        begin(st, r, carries && got[0] != null ? got[0] : new ItemStack(Items.bucket));   // a fluid has no piece of its own: the job is only a mark
        st.with = carries && got.length > 1 ? got[1] : null;
        st.node = node;
        st.meQuota = 0;
        for (int k=2; k<4 && st.meQuota==0; k++) {
            int f=flows[node][k];
            if (f>WATER && groupJobs.needs(f)) groupJobs.assign(st,f-1,flow(node,k).amount);
        }
    }

    /** `n` of a material out of the store. */
    private ItemStack take(int m, int n) {
        ItemStack got = null;
        for (int k = 0; k < STORE && (got == null || got.stackSize < n); k++) {
            int i = storeSlot(k);
            if (slots[i] != null && material(slots[i]) == m) {
                ItemStack part = decrStackSize(i, n - (got == null ? 0 : got.stackSize));
                if (got == null) {
                    got = part;
                } else if (part != null) {
                    got.stackSize += part.stackSize;
                }
            }
        }
        return got;
    }

    @Override
    void finish(Station st) {
        MachineRecipe r = recipe(st.node);
        st.job = null;
        st.with = null;
        st.progress = 0;
        if (r != null && RAND.nextFloat() >= defect(st, r, false)) {
            storeProduct(st,r.fluidOutputA);
            storeProduct(st,r.fluidOutputB);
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
        pourOff();
    }

    /** «Сливать» with a Disposal Tank inside: what is over the stock (and over what the chains inside keep) goes. */
    private void pourOff() {
        for (int f = OXYGEN; f < FLUIDS; f++) {
            int keep = Math.max(target[f - 1] * BUCKET, reserve[f]);
            if (pours(f) && info[f] > keep) {
                info[f] = keep;
                markDirty();
            }
        }
    }

    @Override
    void recount() {
        foresee();
        java.util.Arrays.fill(reserve, 0);
        for (int node = 0; node < NODES; node++) {
            for (int k = 0; k < 2 && recipe(node) != null; k++) {
                int f = flows[node][k];
                if (f > WATER && (on[NODE_FLUID[node] - 1] || groupJobs.needs(NODE_FLUID[node]))) {
                    reserve[f] = AHEAD;
                }
            }
        }
        info[P_NEED] = needShown;
        info[P_INCOME] = incomeShown;
        for (int l = 0; l < LINES; l++) {
            int at = FIRST_LINE + l * LINE_INFOS;
            info[at + INFO_ON] = on[l] ? 1 : 0;
            info[at + INFO_ORDER] = Math.min(target[l], tankCapacity() / BUCKET);
            info[at + INFO_MADE] = Math.min(info[at + INFO_ORDER], (info[l + 1] + BUCKET / 2) / BUCKET);
            info[at + INFO_MODE] = mode[l];
            boolean busy = false;
            for (int m : MAKERS[l + 1]) {
                busy |= stageBusy(m) > 0;
            }
            boolean full = info[l + 1] >= target[l] * BUCKET || !needs(l) && !busy;
            int s = !on[l] ? L_OFF : !formed || off() ? L_STOPPED : full ? L_FULL : lineState(l);
            info[at + INFO_STATE] = s == L_WORK && status == S_NO_ENERGY ? L_NOENERGY : s;
        }
    }

    /** The best of its makers' states. */
    private int lineState(int l) {
        int best = -1;
        for (int m : MAKERS[l + 1]) {
            int s = state(m, 0);
            best = best < 0 || (s & 255) > (best & 255) ? s : best;
        }
        return best < 0 ? L_STOPPED : best;
    }

    /** What holds an operation: itself, then what makes the fluids it is short of. */
    private int state(int node) {
        return state(node, 0);
    }

    private int state(int node, int depth) {
        if (stageBusy(node) > 0) {
            return L_WORK;
        }
        int s = lacks(node);
        if (s >= 0) {
            return s;
        }
        s = L_QUEUE | NODE_KIND[node] << 8;
        for (int k = 0; k < 2 && depth < 4; k++) {
            if (flows[node][k] > WATER && !enough(node, k)) {
                int of = -1;
                for (int m : MAKERS[flows[node][k]]) {
                    int t = state(m, depth + 1);
                    of = of < 0 || (t & 255) > (of & 255) ? t : of;
                }
                if (of >= 0) {
                    s = (of & 255) < L_QUEUE || (s & 255) == L_QUEUE ? of : s;       // what stops it counts more than what works
                }
            }
        }
        return s;
    }

    // ------------------------------------------------------------------ NBT

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        if (!nbt.hasKey("scFactoryChemAdv")) {
            return;
        }
        NBTTagCompound t = nbt.getCompoundTag("scFactoryChemAdv");
        int[] mb = t.getIntArray("mb"), keep = t.getIntArray("keep"), modes = t.getIntArray("mode");
        for (int f = 0; f < FLUIDS; f++) {
            info[f] = f < mb.length ? Math.max(0, mb[f]) : 0;
        }
        for (int l = 0; l < LINES; l++) {
            on[l] = (t.getInteger("on") >> l & 1) != 0;
            target[l] = l < keep.length ? Math.max(1, keep[l]) : KEEP;
            mode[l] = l < modes.length ? Math.max(0, Math.min(MODES - 1, modes[l])) : MODE_GIVE;
        }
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
        t.setIntArray("mode", mode.clone());
        t.setInteger("on", bits);
        t.setInteger("catalyst", info[I_CATALYST]);
        nbt.setTag("scFactoryChemAdv", t);
    }
}
