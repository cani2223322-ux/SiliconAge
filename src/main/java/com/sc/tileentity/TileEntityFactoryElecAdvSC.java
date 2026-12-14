package com.sc.tileentity;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import com.sc.block.BlockFactorySC;
import com.sc.init.ModBlocks;
import com.sc.init.ModFluids;
import com.sc.init.ModItems;
import com.sc.machine.MachineRecipe;
import com.sc.machine.MachineType;
import com.sc.machine.RecipeRegistry;
import com.sc.util.Material;
import com.sc.util.SiliconMaterial;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;

/**
 * The Improved Electronics Plant's controller (2026-12-04): the Electronics Plant's chain (TileEntityFactoryElecSC) in a box 7 x 3 x 7
 * (BlockFactorySC "factoryElecAdv"), 25 places, going on to the chips. Six lines (FactoryLinesSC), each with a switch and an order: dies,
 * transistors, memory chips, controllers, HfO2 dies, processors (packed only - their wafers come from outside).
 * <p>
 * A wafer gives 10 dies, one compound packs 4 chips. The chips take the dies in turn; what they leave goes out while the dies' line is on (with
 * an order - every other wafer). The frames, the compound and the ceramic packages are made as they are needed. A full output stops only its
 * own line: every line keeps a slot. Without a kiln there are no processors, the other eleven kinds are needed. NBT "scFactoryElecAdv".
 */
public class TileEntityFactoryElecAdvSC extends TileEntityFactoryElecSC implements FactoryLinesSC {

    /** The operations after the chain's: three frames, the compound, three chips, the HfO2 die, the ceramic package, the processor, and EUV processor wafers. */
    public static final int FRAME = NODES, COMPOUND = NODES + 3, PACK = NODES + 4, OXIDE = NODES + 7, CERAMIC = NODES + 8, PROCESSOR = NODES + 9,
            LITHO = NODES + 10, ALL = NODES + 11;
    public static final int DIES_LINE = 0, TRANSISTOR = 1, MEMORY = 2, CONTROLLER = 3, HFO2 = 4, PROCESSORS = 5, LINES = 6;
    private static final int[] LINE_NODE = {DICE, PACK, PACK + 1, PACK + 2, OXIDE, PROCESSOR};

    public static final MachineType[] MACHINES_ADV = {MachineType.WIRE_SAW, MachineType.OXIDATION_FURNACE, MachineType.PHOTORESIST_COATER, MachineType.STEPPER,
            MachineType.ETCHING_BATH, MachineType.ION_IMPLANTER, MachineType.SPUTTERER, MachineType.DICING_SAW, MachineType.ROLLING_MACHINE,
            MachineType.CHEM_REACTOR, MachineType.PACKAGER, MachineType.KILN, MachineType.EUV_LITHOGRAPH};
    private static final int PRESSES = 8, REACTORS = 9, PACKAGERS = 10, KILN = 11, EUV = 12;
    private static final int[] NODE_KIND = {0, 1, 2, 3, 4, 5, 1, 6, 7, PRESSES, PRESSES, PRESSES, REACTORS, PACKAGERS, PACKAGERS, PACKAGERS, 1, KILN, PACKAGERS, EUV},
            NODE_TOOL = {0, -1, -1, 1, -1, -1, -1, 2, 3, 4, 5, 6, -1, -1, -1, -1, -1, -1, -1, 7};
    public static final int TOOLS_ADV = 8, INPUTS = 8, KRYPTON = TANKS, TANKS_ADV = TANKS + 1;

    /** The materials: the first ones have an input slot each (the last slot, SPARE, takes any of them), the rest are made inside. */
    public static final int M_INGOT = 0, M_COPPER = 1, M_POLYMER = 2, M_ALUMINA = 3, M_HAFNIUM = 4, M_DIE = 5, M_WAFER = 6, M_FRAME = 7, M_COMPOUND = 10,
            M_PACKAGE = 11, MATERIALS = 12, SPARE = INPUTS - 1;
    /** What an operation stands without (lacks): a tank (0..6), then a tool (7..14), then a material (15..21), then krypton (22). */
    public static final int LACK_MATERIAL = TANKS + TOOLS_ADV, LACK_KRYPTON = LACK_MATERIAL + M_WAFER + 1;

    /** A line's state; NO_MACHINE, LACKS and SLOW say of what in the next byte. */
    public static final int L_OFF = 0, L_DONE = 1, L_NO_MACHINE = 2, L_STOPPED = 3, L_NO_ENERGY = 4, L_FULL = 5, L_LACKS = 6, L_SLOW = 7, L_WORK = 8, L_IDLE = 9;
    /** The screen's ints after the chain's: the lines, the materials there are, chips the opened compound is enough for, the power, the slow kind, krypton mB. */
    private static final int LINE0 = INFOS;
    public static final int P_STOCK = LINE0 + LINES * LINE_INFOS, P_OPEN = P_STOCK + MATERIALS, P_NEED = P_OPEN + 1, P_INCOME = P_OPEN + 2, P_SLOW = P_OPEN + 3,
            P_KRYPTON = P_SLOW + 1;

    private static final int DIES_ADV = 10, PER_COMPOUND = 4, WAFERS_MOST = 48, DIES_AHEAD = 64, DIES_KEPT = 16, PRODUCT = 99, INSIDE = ALL + 1, JAM = 32;
    /** Dies and copper a line's piece takes. */
    private static final int[] DIES_FOR = {1, 1, 2, 4, 1, 0}, COPPER_FOR = {0, 1, 2, 3, 0, 3};
    private static final int[] HATCH = hatch(TOOLS_ADV, INPUTS);

    private final LineOrdersSC orders = new LineOrdersSC(true, true, true, true, false, false);
    private final boolean[] on = orders.on;
    private final int[] order = orders.order, made = orders.made;
    private final int[] stuck = new int[LINES], second = new int[LINES], running = new int[LINES];
    private final int[][] ring = new int[LINES][RATE_SECONDS];
    private final MachineRecipe[] recipes = new MachineRecipe[ALL];
    private final Map<Integer, Integer> known = new HashMap<Integer, Integer>();
    private ItemStack[] samples, products;
    private int head, turn, scrap;
    /** What the chain to the dies stands without (-1: nothing), once a second. */
    private int chainLack = -1, chainLackNoDice = -1;
    private boolean diesOut, sorting;

    public TileEntityFactoryElecAdvSC() {
        super(7, MACHINES_ADV, NODE_KIND, NODE_TOOL, TOOLS_ADV, INPUTS, P_KRYPTON + 1);
    }

    @Override
    public BlockFactorySC wall() {
        return ModBlocks.factoryElecAdv;
    }

    @Override
    public com.sc.util.SoundsSC.Loop sound() {
        return com.sc.util.SoundsSC.FACTORY_ELEC_ADV;
    }

    @Override
    int[] hatchSlots() {
        return HATCH;
    }

    @Override
    public boolean required(int kind) {
        return kind != KILN && kind != EUV;
    }

    /** True when at least one EUV Lithograph is installed inside so the plant can make processor wafers itself. */
    public boolean canMakeProcessorWafers() {
        return stageCount[EUV] > 0;
    }

    @Override
    public int tanks() {
        return TANKS_ADV;
    }

    @Override
    int tankInfoIndex(int tank) {
        return tank == KRYPTON ? P_KRYPTON : tank;
    }

    @Override
    int lackTank(int tank) {
        return tank == KRYPTON ? LACK_KRYPTON : tank;
    }

    @Override
    public Fluid fluid(int tank) {
        return tank == KRYPTON ? ModFluids.krypton : super.fluid(tank);
    }

    @Override
    public boolean low(int tank) {
        return tank == KRYPTON ? canMakeProcessorWafers() && tankMb(KRYPTON) < 500 : super.low(tank);
    }

    @Override
    public Fluid[] meFeedFluids() {
        Fluid[] base = super.meFeedFluids();
        if (!canMakeProcessorWafers() || ModFluids.krypton == null) {
            return base;
        }
        // Keep the 2 alternate dopants at the end so ME gateways auto-craft krypton (index TANKS) while skipping alternate dopants.
        Fluid[] out = new Fluid[base.length + 1];
        System.arraycopy(base, 0, out, 0, TANKS);
        out[TANKS] = ModFluids.krypton;
        System.arraycopy(base, TANKS, out, TANKS + 1, base.length - TANKS);
        return out;
    }

    @Override
    int dies() {
        return DIES_ADV;
    }

    @Override
    public int info(int line, int what) {
        return info[LINE0 + line * LINE_INFOS + what];
    }

    // ------------------------------------------------------------------ the materials and the products

    private static ItemStack si(SiliconMaterial m) {
        return ModItems.siliconMaterial.stackOf(m);
    }

    /** A material's item. */
    public ItemStack sample(int m) {
        if (samples == null) {
            samples = new ItemStack[]{si(SiliconMaterial.SI_INGOT), ModItems.ingot.stackOf(Material.COPPER), new ItemStack(ModItems.component("polymerPlate")),
                    ModItems.dust.stackOf(Material.ALUMINIUM), ModItems.dust.stackOf(Material.HAFNIUM), si(SiliconMaterial.DIE),
                    si(SiliconMaterial.PROCESSOR_WAFER), new ItemStack(ModItems.leadFrame3), new ItemStack(ModItems.leadFrame16),
                    new ItemStack(ModItems.leadFrame40), new ItemStack(ModItems.compound), new ItemStack(ModItems.component("ceramicPackage"))};
        }
        return samples[m];
    }

    /** What a line makes. */
    public ItemStack product(int line) {
        if (products == null) {
            products = new ItemStack[]{si(SiliconMaterial.DIE), si(SiliconMaterial.TRANSISTOR), si(SiliconMaterial.MEMORY_CHIP), si(SiliconMaterial.CONTROLLER),
                    new ItemStack(ModItems.component("hfo2Die")), si(SiliconMaterial.PROCESSOR)};
        }
        return products[line];
    }

    /** Which material it is (-1: none); another mod's copper is copper too. */
    private int material(ItemStack s) {
        if (s == null) {
            return -1;
        }
        int key = Item.getIdFromItem(s.getItem()) << 16 | s.getItemDamage() & 0xFFFF;
        Integer m = known.get(key);
        if (m == null) {
            m = -1;
            for (int i = 0; i < MATERIALS && m < 0; i++) {
                m = MachineRecipe.isSameIngredient(s, sample(i)) ? i : -1;
            }
            known.put(key, m);
        }
        return m;
    }

    @Override
    public int meLines() {
        return LINES;
    }

    @Override
    public ItemStack meLineItem(int line) {
        return line >= 0 && line < LINES ? product(line).copy() : null;
    }

    @Override
    public boolean meLineOn(int line) {
        return on[line];
    }

    @Override
    public void meSetLineOn(int line, boolean enabled) {
        if (meLineOn(line) != enabled) {
            toggleLine(line);
        }
    }

    @Override
    public int meMaterials() {
        return 6;
    }

    @Override
    public ItemStack meMaterial(int material) {
        // The die itself is a product as well as an intermediate. Don't feed it back from ME.
        return sample(material == M_DIE ? M_WAFER : material).copy();
    }

    @Override
    public int meMaterialStock(int material) {
        return stock(material == M_DIE ? M_WAFER : material);
    }

    private int lineOf(ItemStack s) {
        for (int l = 0; l < LINES; l++) {
            if (same(product(l), s)) {
                return l;
            }
        }
        return -1;
    }

    /** How much of a material there is, inside and in the inputs (both sides). */
    public int stock(int m) {
        return info[P_STOCK + m];
    }

    private void survey() {
        java.util.Arrays.fill(info, P_STOCK, P_STOCK + MATERIALS, 0);
        for (Work w : work) {
            count(w.done == PRODUCT ? null : w.stack);
        }
        for (int i = 0; i < INPUTS; i++) {
            count(slots[i]);
        }
    }

    private void count(ItemStack s) {
        int m = material(s);
        if (m >= 0) {
            info[P_STOCK + m] += s.stackSize;
        }
    }

    /** Pieces of a material: of those inside, then of the inputs. */
    private ItemStack take(int m, int n) {
        ItemStack got = sample(m).copy();
        int left = n;
        for (Iterator<Work> it = work.iterator(); it.hasNext() && left > 0; ) {
            Work w = it.next();
            if (w.done != PRODUCT && material(w.stack) == m) {
                got = w.stack.copy();
                left -= w.stack.splitStack(Math.min(left, w.stack.stackSize)).stackSize;
                if (w.stack.stackSize <= 0) {
                    it.remove();
                }
            }
        }
        for (int i = 0; i < INPUTS && left > 0; i++) {
            if (material(slots[i]) == m) {
                ItemStack part = decrStackSize(i, left);
                left -= part.stackSize;
                got = part;
            }
        }
        got.stackSize = n - left;
        info[P_STOCK + m] -= got.stackSize;
        return got;
    }

    /** Dies and processor wafers wait for the machines that pack them; the other materials stay inside. */
    private boolean packed(ItemStack s, int node) {
        int m = material(s);
        return m == M_DIE ? node >= PACK && node <= OXIDE : m == M_WAFER && node == PROCESSOR;
    }

    @Override
    int next(Work w) {
        int node = nodeOf(w.stack);
        return node != OUT ? node : w.done == PRODUCT || material(w.stack) < 0 ? ALL : INSIDE;
    }

    @Override
    boolean waitsFor(Work w, int stage) {
        return next(w) == stage || w.done != PRODUCT && packed(w.stack, stage) || stage == LITHO && next(w) == DICE;
    }

    @Override
    public ItemStack resultOf(int node, ItemStack in) {
        return node < NODES ? super.resultOf(node, in) : makes(node);
    }

    /** What an operation after the chain makes. */
    private ItemStack makes(int node) {
        return node < COMPOUND ? sample(M_FRAME + node - FRAME) : node == COMPOUND ? sample(M_COMPOUND) : node < OXIDE ? product(TRANSISTOR + node - PACK)
                : node == OXIDE ? product(HFO2) : node == CERAMIC ? sample(M_PACKAGE) : node == LITHO ? sample(M_WAFER) : product(PROCESSORS);
    }

    @Override
    MachineRecipe recipe(MachineType t, int node) {
        if (node < NODES) {
            return super.recipe(t, node);
        }
        if (recipes[node] == null) {
            for (MachineRecipe r : RecipeRegistry.recipesFor(t)) {
                if (recipes[node] == null && r.outputs.length > 0 && same(r.outputs[0], makes(node)) && ours(r)) {
                    recipes[node] = r;
                }
            }
        }
        return recipes[node];
    }

    private boolean ours(MachineRecipe r) {
        for (ItemStack in : r.inputs) {
            if (material(in) < 0 && column(in) < 0 && nodeOf(in) != DICE) {
                return false;
            }
        }
        return r.inputs.length > 0;
    }

    @Override
    public int lacks(int node) {
        if (node < NODES || toolOf(node) >= 0 && tool(node) == null) {
            return super.lacks(node);
        }
        MachineRecipe r = recipe(machineOf(node), node);
        if (r == null) {
            return -1;
        }
        for (ItemStack in : r.inputs) {
            int m = material(in);
            if (m >= 0 && stock(m) < in.stackSize && !(m == M_COMPOUND && info[P_OPEN] > 0)) {
                return LACK_MATERIAL + m;
            }
        }
        return super.lacks(node);
    }

    // ------------------------------------------------------------------ in and out

    @Override
    public boolean isItemValidForSlot(int i, ItemStack s) {
        return i < IN_SLOTS ? i == SPARE ? material(s) >= 0 || nodeOf(s) != OUT : i < SPARE && material(s) == i : super.isItemValidForSlot(i, s);
    }

    /** The Puller doesn't bring back the dies the Ejector takes out. */
    @Override
    boolean wants(ItemStack s) {
        int m = material(s);
        return m == M_DIE ? !on[DIES_LINE] : m >= 0 || super.wants(s);
    }

    @Override
    boolean inputFor(int i, int node) {
        return super.inputFor(i, node) || packed(slots[i], node);
    }

    /** Each line that is on - and the scrap - keeps an empty slot. */
    @Override
    void insertOutput(ItemStack s) {
        boolean waste = lineOf(s) < 0, has = has(waste ? null : s);
        int free = 0, kept = waste || has(null) ? 0 : 1;
        for (int i = FIRST_OUT; i < FIRST_OUT + OUTS; i++) {
            free += slots[i] == null ? 1 : 0;
        }
        for (int l = 0; l < LINES; l++) {
            kept += on[l] && !same(product(l), s) && !has(product(l)) ? 1 : 0;
        }
        merge(s, FIRST_OUT, FIRST_OUT + OUTS, sorting ? OUTS : Math.max(has ? 0 : 1, free - kept));
    }

    /** The outputs hold it (null - the scrap). */
    private boolean has(ItemStack s) {
        for (int i = FIRST_OUT; i < FIRST_OUT + OUTS; i++) {
            if (slots[i] != null && (s == null ? lineOf(slots[i]) < 0 : same(slots[i], s))) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void sortOutputs() {
        sorting = true;
        super.sortOutputs();
        sorting = false;
    }

    @Override
    boolean flushFinal() {
        survey();
        spareDies();
        java.util.Arrays.fill(stuck, 0);
        scrap = 0;
        boolean full = false;
        for (Iterator<Work> it = work.iterator(); it.hasNext(); ) {
            Work w = it.next();
            if (next(w) != ALL) {
                continue;
            }
            insertOutput(w.stack);
            if (w.stack.stackSize <= 0) {
                it.remove();
                continue;
            }
            int l = lineOf(w.stack);
            full = true;
            if (l < 0) {
                scrap += w.stack.stackSize;
            } else {
                stuck[l] += w.stack.stackSize;
            }
        }
        return full;
    }

    /** The dies the chips leave go out. */
    private void spareDies() {
        if (!wanted(DIES_LINE)) {
            return;
        }
        int n = chipsWanted() ? -DIES_KEPT : 0;
        for (Work w : work) {
            n += w.done != PRODUCT && material(w.stack) == M_DIE ? w.stack.stackSize : 0;
        }
        n = order[DIES_LINE] > 0 && !meRequested(DIES_LINE) ? Math.min(n, order[DIES_LINE] - made[DIES_LINE]) : n;
        if (n > 0) {
            out(DIES_LINE, take(M_DIE, n));
        }
    }

    private void out(int line, ItemStack s) {
        second[line] += s.stackSize;
        if (orders.add(line, s.stackSize)) {
            orderDone();
        }
        addWork(s, PRODUCT);
    }

    // ------------------------------------------------------------------ the lines

    /** It has an order and the order is done. */
    private boolean ordered(int l) {
        return !meRequested(l) && orders.done(l);
    }

    /** One more piece of a line is wanted. */
    private boolean wanted(int l) {
        return (on[l] || groupJobs.needsMore(l + 1)) && stuck[l] == 0 && (meRequested(l) || order[l] == 0 || made[l] + (l == DIES_LINE ? 0 : stageBusy(LINE_NODE[l])) < order[l]);
    }

    private boolean chipsWanted() {
        return wanted(TRANSISTOR) || wanted(MEMORY) || wanted(CONTROLLER) || wanted(HFO2);
    }

    /** Every order is done or off: nothing to make (both sides). */
    @Override
    public boolean ordered() {
        boolean any = false;
        for (int l = 0; l < LINES; l++) {
            int s = info(l, INFO_STATE) & 255;
            if (s != L_OFF && s != L_DONE) {
                return false;
            }
            any |= s == L_DONE;
        }
        return any;
    }

    @Override
    public void toggleLine(int l) {
        if (orders.toggle(l)) {
            changed();
        }
    }

    @Override
    public void changeOrder(int l, int by) {
        if (orders.change(l, by)) {
            changed();
        }
    }

    private void changed() {
        recount();
        markDirty();
    }

    // ------------------------------------------------------------------ the work

    @Override
    boolean may(int node) {
        switch (node) {
            case SAW:
                return cuts();
            case DICE: {
                boolean diesNeed = wanted(DIES_LINE) || chipsWanted();
                if (!diesNeed) {
                    return false;
                }
                int procNeed = needProcessorWafers();
                return procNeed == 0 || wafers(DICE, DICE) > Math.min(procNeed, Math.max(1, stageCount(LITHO)));
            }
            case COMPOUND:
                return (wanted(TRANSISTOR) || wanted(MEMORY) || wanted(CONTROLLER)) && stock(M_COMPOUND) + stageBusy(COMPOUND) < 2;
            case OXIDE:
                // the wafers need the furnaces too: one of several is enough, the only one works while no wafer waits for it
                return wanted(HFO2) && (wafers(SAW, DICE) == 0 || stageBusy(OXIDE) == 0 && (stageCount(OXIDE) > 1 || chainLack >= 0
                        || wafers(OXIDIZE, OXIDIZE) + wafers(ANNEAL, ANNEAL) == 0));
            case CERAMIC:
                return wanted(PROCESSORS) && stock(M_PACKAGE) + stageBusy(CERAMIC) < 2;
            case PROCESSOR:
                return wanted(PROCESSORS);
            case LITHO:
                return needProcessorWafers() > 0 && stock(M_WAFER) + stageBusy(LITHO) < 2 + stageCount(LITHO);
            default:
                break;
        }
        if (node < NODES) {
            return true;
        }
        if (node >= PACK) {
            return packs(TRANSISTOR + node - PACK);
        }
        int f = node - FRAME;
        return (wanted(TRANSISTOR + f) || f == 2 && wanted(PROCESSORS)) && stock(M_FRAME + f) + stageBusy(node) < 1 + stageCount(PACK);
    }

    /** How many processor wafers still need to be made by internal EUV lithographs. */
    private int needProcessorWafers() {
        if (!wanted(PROCESSORS) || !canMakeProcessorWafers() || lacks(LITHO) >= 0) {
            return 0;
        }
        int wantTotal;
        if (groupJobs.needs(PROCESSORS + 1)) {
            wantTotal = groupJobs.quota(PROCESSORS, ORDER_MAX);
            if (on[PROCESSORS] && order[PROCESSORS] == 0) {
                wantTotal = Math.max(wantTotal, 2 + stageCount(LITHO));
            }
        } else if (meRequested(PROCESSORS) || order[PROCESSORS] == 0) {
            wantTotal = 2 + stageCount(LITHO);
        } else {
            wantTotal = Math.max(0, order[PROCESSORS] - made[PROCESSORS] - stageBusy(PROCESSOR));
        }
        int have = stock(M_WAFER) + stageBusy(LITHO);
        return Math.max(0, wantTotal - have);
    }

    /** Another ingot is wanted: for the dies' line, for the chips' orders, or for internal EUV processor wafers. */
    private boolean cuts() {
        int all = wafers(SAW, DICE), have = stock(M_DIE) + all * DIES_ADV;
        if (scrap >= JAM || !roomFor(all, WAFERS_MOST)) {
            return false;
        }
        boolean dies = wanted(DIES_LINE), endless = dies && (meRequested(DIES_LINE) || order[DIES_LINE] == 0);
        int need = dies ? order[DIES_LINE] - made[DIES_LINE] : 0, chips = 0;
        for (int l = TRANSISTOR; l <= HFO2; l++) {
            if (wanted(l)) {
                chips += meRequested(l) || order[l] == 0 ? ORDER_MAX : (order[l] - made[l] - stageBusy(LINE_NODE[l])) * DIES_FOR[l];
            }
        }
        chips = Math.min(chips, DIES_AHEAD * (1 + stageCount(EXPOSE)));
        if (endless || have < need + (dies && chips > 0 ? Math.max(DIES_KEPT, chips) : chips)) {
            return true;
        }
        int procNeed = needProcessorWafers();
        return procNeed > 0 && all < Math.min(procNeed, 2 + stageCount(LITHO) + WAFERS);
    }

    /** It is this chip's turn; one that only waits for its dies doesn't let the others take them. */
    private boolean packs(int line) {
        for (int k = 0; k < 3; k++) {
            int l = TRANSISTOR + (turn + k) % 3;
            if (wanted(l) && stock(M_FRAME + l - TRANSISTOR) > 0 && info[P_OPEN] + stock(M_COMPOUND) > 0
                    && (stock(M_DIE) >= DIES_FOR[l] || chainLack < 0 && wafers(SAW, DICE) > 0)) {
                return l == line;
            }
        }
        return false;
    }

    @Override
    boolean start(Station st, int node) {
        if (node < NODES) {
            return super.start(st, node);
        }
        if (node == LITHO) {
            if (piece(DICE, false) == null || lacks(LITHO) >= 0) {
                return false;
            }
            MachineRecipe r = recipe(st.type, LITHO);
            if (r == null) {
                return false;
            }
            drain(r.fluidInputA, r);
            if (toolOf(LITHO) >= 0) {
                wear(toolOf(LITHO));
            }
            begin(st, r, piece(DICE, true));
            st.node = LITHO;
            st.overheated = false;
            return true;
        }
        MachineRecipe r = recipe(st.type, node);
        if (r == null || lacks(node) >= 0) {
            return false;
        }
        int line = node >= PACK && node < OXIDE ? TRANSISTOR + node - PACK : node == OXIDE ? HFO2 : node == PROCESSOR ? PROCESSORS : -1;
        if (line >= 0 && !on[line] && groupJobs.quota(line, r.outputs[0].stackSize) <= 0) {
            return false;
        }
        ItemStack first = null, with = null;
        for (ItemStack in : r.inputs) {
            int m = material(in);
            if (m == M_COMPOUND) {
                if (info[P_OPEN] == 0) {
                    take(m, 1);
                    info[P_OPEN] = PER_COMPOUND;
                }
                info[P_OPEN]--;
            } else if (m >= 0) {
                ItemStack got = take(m, in.stackSize);
                with = first != null && with == null ? got : with;
                first = first == null ? got : first;             // a processor's third piece, its package - giveBack
            }
        }
        drain(r.fluidInputA, r);
        if (toolOf(node) >= 0) {
            wear(toolOf(node));
        }
        begin(st, r, first);
        groupJobs.assign(st, line, r.outputs[0].stackSize);
        st.with = with;
        st.node = node;
        st.overheated = false;
        if (node >= PACK && node < OXIDE) {
            turn = (node - PACK + 1) % 3;
        }
        return true;
    }

    @Override
    void made(int node, ItemStack out) {
        if (node == DICE) {
            // The finishing station already reserved the dies belonging to its ME lot.
            processed += out.stackSize;
            diesOut = !diesOut && order[DIES_LINE] > 0 && !meRequested(DIES_LINE) && wanted(DIES_LINE);
            if (diesOut) {
                out(DIES_LINE, out.splitStack(Math.min(out.stackSize, order[DIES_LINE] - made[DIES_LINE])));
            }
        } else if (node >= PACK && node != CERAMIC && node != LITHO) {
            out(node < OXIDE ? TRANSISTOR + node - PACK : node == OXIDE ? HFO2 : PROCESSORS, out);
            return;
        }
        addWork(out, -1);
    }

    @Override
    void giveBack(Station s) {
        super.giveBack(s);
        addWork(s.with, -1);
        if (s.node == PROCESSOR) {
            addWork(sample(M_PACKAGE), -1);
        } else if (s.node >= PACK && s.node < OXIDE && ++info[P_OPEN] > PER_COMPOUND) {
            info[P_OPEN] -= PER_COMPOUND;
            addWork(sample(M_COMPOUND), -1);
        }
    }

    @Override
    void drops(Station s, List<ItemStack> to) {
        super.drops(s, to);
        if (s.node == PROCESSOR) {
            to.add(sample(M_PACKAGE).copy());
        }
    }

    /** The chips' recipes are worked out whole, whatever number of dies they take. */
    @Override
    int ticks(int node) {
        MachineRecipe r = node < NODES ? null : recipe(machineOf(node), node);
        return super.ticks(node) * (r == null ? 1 : r.inputs[0].stackSize);
    }

    // ------------------------------------------------------------------ the numbers, once a second

    @Override
    void measure() {
        head = (head + 1) % RATE_SECONDS;
        for (int l = 0; l < LINES; l++) {
            ring[l][head] = second[l];
            second[l] = 0;
            running[l] = sum(ring[l]) == 0 ? 0 : Math.min(RATE_SECONDS, running[l] + 1);
        }
        super.measure();
    }

    /** Pieces a minute. */
    private double rate(int l) {
        return sum(ring[l]) * 60.0 / Math.max(60, running[l]);
    }

    @Override
    void recount() {
        super.recount();
        survey();
        for (int node = PACK; node <= OXIDE; node++) {
            queued[node] = stock(M_DIE);
        }
        queued[PROCESSOR] = stock(M_WAFER);
        queued[LITHO] = queued[DICE];
        info[P_NEED] = needShown;
        info[P_INCOME] = incomeShown;
        info[P_SLOW] = formed ? slowKind() : -1;
        chainLack = -1;
        chainLackNoDice = -1;
        for (int node = 0; node < NODES; node++) {
            int l = lacks(node);
            if (l >= 0) {
                if (chainLack < 0) {
                    chainLack = l;
                }
                if (node < DICE && chainLackNoDice < 0) {
                    chainLackNoDice = l;
                }
            }
        }
        for (int l = 0; l < LINES; l++) {
            int at = LINE0 + l * LINE_INFOS;
            info[at + INFO_ON] = on[l] ? 1 : 0;
            info[at + INFO_STATE] = state(l);
            info[at + INFO_RATE] = rate(l) == 0 ? 0 : Math.max(1, (int) Math.round(rate(l)));
            info[at + INFO_ORDER] = order[l];
            info[at + INFO_MADE] = made[l];
            left(l, at);
        }
    }

    /** The kind that holds the chips: the longest at work on a wafer and the chips it gives (-1: no chips are made, no free place). */
    private int slowKind() {
        int kinds = 0, dies = 0, slow = -1;
        for (int l = TRANSISTOR; l <= CONTROLLER; l++) {
            kinds += on[l] && !ordered(l) ? 1 : 0;
            dies += on[l] && !ordered(l) ? DIES_FOR[l] : 0;
        }
        if (kinds == 0 || count(C_AIR) == 0) {
            return -1;
        }
        double[] load = new double[MACHINES_ADV.length];
        double each = 0.8 * DIES_ADV / dies;                     // of each chip out of a wafer, the defects counted
        for (int node = 0; node < OXIDE; node++) {
            int l = node < COMPOUND ? TRANSISTOR + node - FRAME : TRANSISTOR + node - PACK;
            double n = node == SAW ? 1.0 / WAFERS : node < NODES ? 1 : node == COMPOUND ? each * kinds / PER_COMPOUND : on[l] && !ordered(l) ? each : 0;
            load[NODE_KIND[node]] += n * ticks(node) / Math.max(1, stageCount(node));
        }
        for (int k = 0; k < load.length; k++) {
            slow = slow < 0 || load[k] > load[slow] ? k : slow;
        }
        return slow;
    }

    @Override int groupMissing(int line) {
        int base = super.groupMissing(line);
        return base < 0 && line == PROCESSORS && stageCount[KILN] == 0 && stock(M_PACKAGE) == 0 ? KILN : base;
    }

    @Override
    public int meToolMask(int line) {
        switch (line) {
            case DIES_LINE:
            case HFO2:
                return 0x0F;         // wire, photomask, sputter target, dicing blade
            case TRANSISTOR:
                return 0x0F | (1 << 4);
            case MEMORY:
                return 0x0F | (1 << 5);
            case CONTROLLER:
                return 0x0F | (1 << 6);
            case PROCESSORS:
                return canMakeProcessorWafers() ? (0x07 | (1 << 6) | (1 << 7)) : (1 << 6);
            default:
                return 0;
        }
    }

    @Override
    int groupState(int line) {
        if (!formed || off()) {
            return TileEntityFactoryAdvSC.L_STOPPED;
        }
        if (status == S_NO_ENERGY) {
            return TileEntityFactoryAdvSC.L_NO_ENERGY;
        }
        if (line >= 0 && line < LINES && stuck[line] > 0) {
            return TileEntityFactoryAdvSC.L_FULL;
        }
        if (groupJobs.needs(line + 1)) {
            return TileEntityFactoryAdvSC.L_WORK;
        }
        return TileEntityFactoryAdvSC.L_OFF;
    }

    @Override
    int groupLack(int line) {
        if (line < 0 || line >= LINES) {
            return -1;
        }
        return lackOf(line);
    }

    private int state(int l) {
        if ((!on[l] && !groupJobs.needs(l+1)) || ordered(l)) {
            return on[l] ? L_DONE : L_OFF;
        }
        if (l == PROCESSORS && stageCount[KILN] == 0 && stock(M_PACKAGE) == 0) {
            return L_NO_MACHINE | KILN << 8;
        }
        if (!formed || off()) {
            return L_STOPPED;
        }
        if (status == S_NO_ENERGY) {
            return L_NO_ENERGY;
        }
        if (stuck[l] > 0) {
            return L_FULL;
        }
        int lack = lackOf(l);
        if (lack >= 0) {
            return L_LACKS | lack << 8;
        }
        boolean coming = l != PROCESSORS ? wafers(SAW, DICE) > 0 : canMakeProcessorWafers() && (wafers(SAW, DICE) > 0 || stageBusy(LITHO) > 0);
        return !coming && stageBusy(LINE_NODE[l]) == 0 ? L_IDLE : coming && l >= TRANSISTOR && l <= CONTROLLER && info[P_SLOW] >= 0 ? L_SLOW | info[P_SLOW] << 8 : L_WORK;
    }

    /** What a line stands without (-1: nothing). */
    private int lackOf(int l) {
        if (l == PROCESSORS) {
            if (stock(M_WAFER) + stageBusy(PROCESSOR) == 0) {
                if (!canMakeProcessorWafers()) {
                    return LACK_MATERIAL + M_WAFER;
                }
                if (stageBusy(LITHO) == 0) {
                    int lithoLack = lacks(LITHO);
                    if (lithoLack >= 0) {
                        return lithoLack;
                    }
                    if (wafers(DICE, DICE) == 0) {
                        if (chainLackNoDice >= 0) {
                            return chainLackNoDice;
                        }
                        if (stock(M_INGOT) + wafers(SAW, SPUTTER) == 0) {
                            return LACK_MATERIAL + M_INGOT;
                        }
                    }
                }
            }
            return stock(M_PACKAGE) + stageBusy(CERAMIC) == 0 && lacks(CERAMIC) >= 0 ? lacks(CERAMIC) : frames(2);
        }
        int lack = l == DIES_LINE ? -1 : l == HFO2 ? lacks(OXIDE) : frames(l - TRANSISTOR);
        if (lack >= 0 && lack != LACK_MATERIAL + M_DIE && stageBusy(LINE_NODE[l]) == 0) {
            return lack;
        }
        if (l != DIES_LINE && l != HFO2 && info[P_OPEN] + stock(M_COMPOUND) + stageBusy(COMPOUND) == 0 && lacks(COMPOUND) >= 0) {
            return lacks(COMPOUND);
        }
        return chainLack >= 0 ? chainLack : stock(M_INGOT) + wafers(SAW, DICE) == 0 && (l == DIES_LINE || stock(M_DIE) < DIES_FOR[l]) && stageBusy(LINE_NODE[l]) == 0 ? LACK_MATERIAL + M_INGOT : -1;
    }

    private int frames(int f) {
        return stock(M_FRAME + f) + stageBusy(FRAME + f) == 0 ? lacks(FRAME + f) : -1;
    }

    /** How long a line's materials last at this pace, all the lines counted, and which runs out first. */
    private void left(int l, int at) {
        double dies = 0, copper = 0, chips = rate(TRANSISTOR) + rate(MEMORY) + rate(CONTROLLER);
        for (int k = 0; k < LINES; k++) {
            dies += rate(k) * DIES_FOR[k];
            copper += rate(k) * COPPER_FOR[k];
        }
        int there = info[P_OPEN] + PER_COMPOUND * stock(M_COMPOUND);
        double[] left = new double[M_WAFER + 1];
        java.util.Arrays.fill(left, Double.MAX_VALUE);
        if (l != PROCESSORS) {
            left[M_INGOT] = (stock(M_DIE) + wafers(SAW, DICE) * DIES_ADV + stock(M_INGOT) * info[I_YIELD]) / dies;
        } else if (canMakeProcessorWafers()) {
            double waferSupply = stock(M_WAFER) + wafers(SAW, DICE) + (double) stock(M_INGOT) * WAFERS;
            left[stock(M_WAFER) > 0 ? M_WAFER : M_INGOT] = waferSupply / rate(l);
        } else {
            left[M_WAFER] = stock(M_WAFER) / rate(l);
        }
        if (COPPER_FOR[l] > 0) {
            left[M_COPPER] = (stock(M_COPPER) + stock(M_FRAME) + 2 * stock(M_FRAME + 1) + 3 * stock(M_FRAME + 2)) / copper;
        }
        if (l >= TRANSISTOR && l <= CONTROLLER) {
            left[M_POLYMER] = (there + PER_COMPOUND * stock(M_POLYMER)) / chips;
            left[M_ALUMINA] = (there + PER_COMPOUND * stock(M_ALUMINA)) / chips;
        }
        if (l == HFO2) {
            left[M_HAFNIUM] = stock(M_HAFNIUM) / rate(l);
        }
        int first = l == PROCESSORS ? M_WAFER : M_INGOT;
        for (int m = 0; m < left.length; m++) {
            first = left[m] < left[first] ? m : first;
        }
        info[at + INFO_LEFT] = rate(l) == 0 ? -1 : (int) Math.min(Integer.MAX_VALUE / 4, left[first] * 60);
        info[at + INFO_LEFT_OF] = first;
    }

    // ------------------------------------------------------------------ NBT

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        if (!nbt.hasKey("scFactoryElecAdv")) {
            return;
        }
        NBTTagCompound t = nbt.getCompoundTag("scFactoryElecAdv");
        orders.read(t);
        info[P_OPEN] = Math.max(0, Math.min(PER_COMPOUND, t.getInteger("open")));
        info[P_KRYPTON] = Math.max(0, t.getInteger("krypton"));
        int tv = t.getInteger("toolsV");
        int oldTools = tv == 0 ? 7 : tv;
        if (oldTools > 0 && oldTools < TOOLS_ADV) {
            for (int c = oldTools - 1; c >= 0; c--) {
                slots[FIRST_TOOL + TOOLS_ADV + c] = slots[FIRST_TOOL + oldTools + c];
                slots[FIRST_TOOL + oldTools + c] = null;
            }
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        NBTTagCompound t = new NBTTagCompound();
        orders.write(t);
        t.setInteger("open", info[P_OPEN]);
        t.setInteger("krypton", info[P_KRYPTON]);
        t.setInteger("toolsV", TOOLS_ADV);
        nbt.setTag("scFactoryElecAdv", t);
    }
}
