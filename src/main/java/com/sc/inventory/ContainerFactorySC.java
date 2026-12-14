package com.sc.inventory;

import com.sc.tileentity.FactoryLinesSC;
import com.sc.tileentity.TileEntityFactoryElecSC;
import com.sc.tileentity.TileEntityFactorySC;
import com.sc.tileentity.TileEntityFactoryAdvSC;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

/**
 * The Ore Processing Plant controller's screen, server side: its inputs (3 x 3), outputs (4 x 3), filter (9) and module (4) slots and the player's
 * inventory; the tabs move the plant's slots off the window where a tab doesn't show them (client only - setTab). Everything else goes
 * by IntSyncSC (see the V_* indexes). Buttons (sendEnchantPacket - a byte): BTN_MODE, BTN_UNLOAD, BTN_SORT, BTN_POWER,
 * BTN_TAKE + stage, BTN_OWN + what (the Chemical Plant's), BTN_HATCH + i x 3 + mode, BTN_LINE + line x LINE_BTNS + what (the improved plant's lines).
 * <p>
 * The improved plant (TileEntityFactoryAdvSC) has the same screen: its coal and halite slots stand in the filters' row; the Electronics
 * Plants (TileEntityFactoryElecSC) - their own store.
 */
public class ContainerFactorySC extends Container {

    public static final int W = 360, H = 262;
    public static final int SCREEN_X = 8, SCREEN_Y = 38, SCREEN_W = 304, SCREEN_H = 120;
    public static final int IN_X = 16, IN_Y = 56, OUT_X = SCREEN_X + SCREEN_W - 8 - 4 * 18, OUT_Y = 56;
    public static final int FILTER_X = 132, FILTER_Y = 118, REAGENT_X = 16, MODULE_X = 20, MODULE_Y = 58;
    public static final int INV_X = (W - 162) / 2 + 1, INV_Y = 178, HOTBAR_Y = 236;
    public static final int TAB_CHAIN = 0, TAB_STORE = 1, TAB_HATCHES = 2, TAB_MODULES = 3, TAB_BUILD = 4, TABS = 5,
            TAB_TANKS = 5;   // the Improved Chemical Plant's sixth tab, «Баки» (2026-12-06): its tanks big

    public static final int BTN_MODE = 0, BTN_UNLOAD = 1, BTN_SORT = 2, BTN_POWER = 3, BTN_TAKE = 4, BTN_OWN = 24, BTN_HATCH = 40, BTN_LINE = 80, LINE_BTNS = 5;
    /** A line's buttons: the switch, then the order's changes. */
    private static final int[] ORDER_BY = {0, -16, 16, -64, 64};

    private static final int V_ENERGY = 0, V_EUT = 1, V_STATUS = 2, V_FLAGS = 3, V_FACING = 4, V_LAT = 5, V_PROBLEMS = 6, V_BAD = 7, V_BADX = 8,
            V_IN_ID = 11, V_IN_MB = 12, V_OUT_ID = 13, V_OUT_MB = 14, V_PERF = 15, V_WORK = 16, V_DONE = 17, V_BY = 18,
            V_HATCHES = 19, V_BUFFER = 20, V_SLOW = 21, V_LEFT = 22, V_KINDS = 23, V_HATCH0 = V_KINDS + TileEntityFactorySC.BY_SHOWN * 2, HATCH_INTS = 4,
            V_HEIGHT = V_HATCH0 + TileEntityFactorySC.HATCHES_SHOWN * HATCH_INTS, V_STAGE = V_HEIGHT + 1, STAGE_INTS = 6, CELLS_PER_INT = 4;

    private final TileEntityFactorySC te;
    /** Where the cells and the plant's own ints begin. */
    private final int cells, extra;
    private final IntSyncSC sync;
    /** detectAndSendChanges' values, reused every tick. */
    private final int[] values;
    private int tab;
    /** The row picked by a negative button (-1: none): a button id is a byte, too few for many rows (the Improved Chemical Plant). */
    private int picked = -1;

    // ---- the client's copy
    public int euPerTick, perMinute, inWork, processed, byproducts, hatchCount;
    /** The slow stage (-1: none), seconds the ore lasts (-1: unknown). */
    public int slowStage = -1, secondsLeft = -1;
    /** The by-products most come out, `stackSize` - how many (null - none). */
    public final ItemStack[] byKinds = new ItemStack[TileEntityFactorySC.BY_SHOWN];
    public final int[] stageCount, stageBusy, stageProgress, stageWait;
    public final ItemStack[] stageJob;
    public final int[][] hatches = new int[TileEntityFactorySC.HATCHES_SHOWN][6];

    public ContainerFactorySC(InventoryPlayer playerInv, TileEntityFactorySC te) {
        this.te = te;
        int stages = te.stages();
        stageCount = new int[stages];
        stageBusy = new int[stages];
        stageProgress = new int[stages];
        stageWait = new int[stages];
        stageJob = new ItemStack[stages];
        cells = V_STAGE + stages * STAGE_INTS;
        extra = cells + (te.cellCount() + CELLS_PER_INT - 1) / CELLS_PER_INT;
        sync = new IntSyncSC(extra + te.extra().length);
        values = new int[extra + te.extra().length];
        for (int i = 0; i < TileEntityFactorySC.IN_SLOTS; i++) {
            addSlotToContainer(te.inputs() > 0 || te instanceof TileEntityFactoryAdvSC ? new SlotModule(te, i, slotX(i), slotY(i))
                    : new Slot(te, i, slotX(i), slotY(i)));
        }
        for (int i = 0; i < TileEntityFactorySC.OUT_SLOTS; i++) {
            int k = TileEntityFactorySC.FIRST_OUT + i;
            addSlotToContainer(new SlotOut(te, k, slotX(k), slotY(k)));
        }
        for (int i = 0; i < TileEntityFactorySC.FILTER_SLOTS; i++) {
            int k = TileEntityFactorySC.FIRST_FILTER + i;
            addSlotToContainer(new SlotFilter(te, k, slotX(k), slotY(k)));
        }
        for (int i = 0; i < TileEntityFactorySC.UPGRADE_SLOTS; i++) {
            int k = TileEntityFactorySC.FIRST_UPGRADE + i;
            addSlotToContainer(new SlotModule(te, k, slotX(k), slotY(k)));
        }
        for (int k = TileEntityFactorySC.SLOTS; k < te.getSizeInventory(); k++) {
            addSlotToContainer(new SlotModule(te, k, slotX(k), slotY(k)));
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlotToContainer(new Slot(playerInv, col + row * 9 + 9, INV_X + col * 18, INV_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlotToContainer(new Slot(playerInv, col, INV_X + col * 18, HOTBAR_Y));
        }
        setTab(TAB_CHAIN);
    }

    /** A plant with a store of its own: inputs 3 x 2 or 4 x 2, tools in two rows, outputs 4 x 2; the other slots aren't used. */
    private static final int ELEC_Y = 52, TOOL_X = 84, ELEC_OUT_X = 234, OFF = -5000;

    private int elecX(int i) {
        int across = te.inputs() / 2;
        if (te.tools() >= 8) {
            return i < te.inputs() ? 12 + i % across * 18
                    : i >= TileEntityFactorySC.FIRST_OUT && i < TileEntityFactorySC.FIRST_OUT + TileEntityFactoryElecSC.OUTS
                    ? 236 + (i - TileEntityFactorySC.FIRST_OUT) % 4 * 18
                    : i >= TileEntityFactoryElecSC.FIRST_TOOL
                    ? 88 + (i - TileEntityFactoryElecSC.FIRST_TOOL) % te.tools() * 18 : OFF;
        }
        return i < te.inputs() ? IN_X + (3 - across) * 2 + i % across * 18
                : i >= TileEntityFactorySC.FIRST_OUT && i < TileEntityFactorySC.FIRST_OUT + TileEntityFactoryElecSC.OUTS
                ? ELEC_OUT_X + (i - TileEntityFactorySC.FIRST_OUT) % 4 * 18
                : i >= TileEntityFactoryElecSC.FIRST_TOOL
                ? TOOL_X + (across - 3) * 9 + (i - TileEntityFactoryElecSC.FIRST_TOOL) % te.tools() * 18 : OFF;
    }

    private int elecY(int i) {
        return ELEC_Y + 18 * (i < TileEntityFactorySC.IN_SLOTS ? i / (te.inputs() / 2) : i < TileEntityFactorySC.FIRST_FILTER ? (i - TileEntityFactorySC.FIRST_OUT) / 4
                : (i - TileEntityFactoryElecSC.FIRST_TOOL) / Math.max(1, te.tools()));
    }

    /** Where the plant's slot i sits on the window (inputs 3 x 3, outputs 4 x 3, filters in a row, modules 2 x 2). */
    public int slotX(int i) {
        if (te.slotPlace(i) != null) {
            return te.slotPlace(i)[0];
        }
        if (te.inputs() > 0 && !module(i)) {
            return elecX(i);
        }
        if (i < TileEntityFactorySC.IN_SLOTS) {
            return IN_X + (i % 3) * 18;
        }
        if (i < TileEntityFactorySC.FIRST_FILTER) {
            return OUT_X + ((i - TileEntityFactorySC.FIRST_OUT) % 4) * 18;
        }
        if (i >= TileEntityFactorySC.SLOTS) {
            return REAGENT_X + (i - TileEntityFactorySC.SLOTS) * 18;
        }
        if (i >= TileEntityFactorySC.FIRST_UPGRADE) {
            return MODULE_X + ((i - TileEntityFactorySC.FIRST_UPGRADE) % 2) * 18;
        }
        return FILTER_X + (i - TileEntityFactorySC.FIRST_FILTER) * 18;
    }

    public int slotY(int i) {
        if (te.slotPlace(i) != null) {
            return te.slotPlace(i)[1];
        }
        if (te.inputs() > 0 && !module(i)) {
            return elecY(i);
        }
        if (i < TileEntityFactorySC.IN_SLOTS) {
            return IN_Y + (i / 3) * 18;
        }
        if (i < TileEntityFactorySC.FIRST_FILTER) {
            return OUT_Y + ((i - TileEntityFactorySC.FIRST_OUT) / 4) * 18;
        }
        return module(i) ? MODULE_Y + ((i - TileEntityFactorySC.FIRST_UPGRADE) / 2) * 18 : FILTER_Y;
    }

    private static boolean module(int i) {
        return i >= TileEntityFactorySC.FIRST_UPGRADE && i < TileEntityFactorySC.SLOTS;
    }

    public TileEntityFactorySC factory() {
        return te;
    }

    public int tab() {
        return tab;
    }

    /** The client's tab: the modules shown on theirs, the other plant slots on «Склад», off the window elsewhere. */
    public void setTab(int t) {
        tab = t;
        for (int i = 0; i < te.getSizeInventory(); i++) {
            Slot s = (Slot) inventorySlots.get(i);
            boolean shown = t == (module(i) ? TAB_MODULES : TAB_STORE);
            s.xDisplayPosition = shown ? slotX(i) : -5000;
            s.yDisplayPosition = shown ? slotY(i) : -5000;
        }
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return te != null && !te.isInvalid() && te.isUseableByPlayer(player);
    }

    @Override
    public boolean enchantItem(EntityPlayer player, int id) {
        if (id == BTN_MODE) {
            te.cycleLast();
        } else if (id == BTN_UNLOAD) {
            te.unloadToHatches();
        } else if (id == BTN_SORT) {
            te.sortOutputs();
        } else if (id == BTN_POWER) {
            te.toggleOff();
        } else if (id >= BTN_TAKE && id < BTN_TAKE + te.stages()) {
            te.take(id - BTN_TAKE, player);
        } else if (id < 0) {
            picked = -1 - id;
        } else if (id >= BTN_OWN && id < BTN_HATCH) {
            te.own(id - BTN_OWN, picked);
        } else if (id >= BTN_HATCH && id < BTN_HATCH + TileEntityFactorySC.HATCHES_SHOWN * 3) {
            te.setHatchMode((id - BTN_HATCH) / 3, (id - BTN_HATCH) % 3);
        } else if (id >= BTN_LINE && te instanceof FactoryLinesSC) {
            int line = (id - BTN_LINE) / LINE_BTNS + Math.max(0, picked), what = (id - BTN_LINE) % LINE_BTNS;
            if (what == 0) {
                ((FactoryLinesSC) te).toggleLine(line);
            } else {
                ((FactoryLinesSC) te).changeOrder(line, ORDER_BY[what]);
            }
        } else if (id > BTN_LINE && id < BTN_LINE + LINE_BTNS && te instanceof TileEntityFactoryElecSC) {
            ((TileEntityFactoryElecSC) te).changeOrder(ORDER_BY[id - BTN_LINE]);
        } else {
            return false;
        }
        return true;
    }

    /** Shift-click: from the player into the inputs (a module - into the module slots); from the plant's slots into the player. */
    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        Slot slot = (Slot) inventorySlots.get(index);
        if (slot == null || !slot.getHasStack()) {
            return null;
        }
        ItemStack s = slot.getStack(), copy = s.copy();
        int plant = te.getSizeInventory(), end = inventorySlots.size();
        if (index < plant) {
            if (!mergeItemStack(s, plant, end, true)) {
                return null;
            }
        } else if (te instanceof TileEntityFactoryAdvSC && te.isItemValidForSlot(TileEntityFactoryAdvSC.FIRST_MAGNESIUM, s)) {
            if (!into(s, TileEntityFactoryAdvSC.FIRST_MAGNESIUM, plant)) {
                return null;
            }
        } else if (TileEntityFactorySC.isModule(s)) {
            if (!mergeItemStack(s, TileEntityFactorySC.FIRST_UPGRADE, TileEntityFactorySC.SLOTS, false)) {
                return null;
            }
        } else if (!into(s, TileEntityFactorySC.SLOTS, plant) & !(te.inputs() > 0 ? into(s, 0, TileEntityFactorySC.IN_SLOTS)
                : mergeItemStack(s, 0, TileEntityFactorySC.IN_SLOTS, false))) {
            return null;
        }
        if (s.stackSize == 0) {
            slot.putStack(null);
        } else {
            slot.onSlotChanged();
        }
        if (s.stackSize == copy.stackSize) {
            return null;
        }
        slot.onPickupFromSlot(player, s);
        return copy;
    }

    /** Into the slots from..end-1 that take it (coal, halite and tools have their own). @return something went there */
    private boolean into(ItemStack s, int from, int end) {
        boolean moved = false;
        for (int i = from; i < end && s.stackSize > 0; i++) {
            moved |= te.isItemValidForSlot(i, s) && mergeItemStack(s, i, i + 1, false);
        }
        return moved;
    }

    @Override
    public void detectAndSendChanges() {
        super.detectAndSendChanges();
        int[] v = values;
        v[V_ENERGY] = te.getEnergyStored();
        v[V_EUT] = te.euPerTickShown();
        v[V_STATUS] = te.status();
        v[V_FLAGS] = (te.formed() ? 1 : 0) | (te.off() ? 2 : 0) | te.last() << 2;
        v[V_FACING] = te.facing();
        int[] at = te.badAt();
        v[V_PROBLEMS] = te.problems();
        v[V_BAD] = te.badCount();
        v[V_BADX] = at[0];
        v[V_BADX + 1] = at[1];
        v[V_BADX + 2] = at[2];
        v[V_LAT] = te.lat();
        v[V_HEIGHT] = te.height();
        FluidStack in = te.inTank().getFluid(), out = te.outTank().getFluid();
        v[V_IN_ID] = in == null ? 0 : in.getFluidID();
        v[V_IN_MB] = in == null ? 0 : in.amount;
        v[V_OUT_ID] = out == null ? 0 : out.getFluidID();
        v[V_OUT_MB] = out == null ? 0 : out.amount;
        v[V_PERF] = te.oresPerMinute();
        v[V_WORK] = te.inWork();
        v[V_DONE] = (int) Math.min(Integer.MAX_VALUE, te.processed());
        v[V_BY] = (int) Math.min(Integer.MAX_VALUE, te.byproducts());
        v[V_HATCHES] = te.hatchCount();
        for (int s = 0; s < te.stages(); s++) {
            int b = V_STAGE + s * STAGE_INTS;
            v[b] = te.stageCount(s);
            v[b + 1] = te.stageBusy(s);
            v[b + 2] = te.stageProgress(s);
            ItemStack j = te.stageJob(s);
            v[b + 3] = j == null ? 0 : Item.getIdFromItem(j.getItem());
            v[b + 4] = j == null ? 0 : j.getItemDamage();
            v[b + 5] = te.waiting(s);
        }
        for (int i = 0; i < Math.min(te.hatchCount(), TileEntityFactorySC.HATCHES_SHOWN); i++) {
            int[] h = te.hatch(i);
            int b = V_HATCH0 + i * HATCH_INTS;
            v[b] = h[0];
            v[b + 1] = h[1];
            v[b + 2] = h[2];
            v[b + 3] = h[3] | h[4] << 1 | h[5] << 3;
        }
        for (int k = 0; k < extra - cells; k++) {
            int packed = 0;
            for (int j = 0; j < CELLS_PER_INT; j++) {
                int i = k * CELLS_PER_INT + j;
                if (i < te.cellCount()) {
                    packed |= (te.cell(i) & 127) << (j * 7);
                }
            }
            v[cells + k] = packed;
        }
        v[V_BUFFER] = te.workBuffer();
        v[V_SLOW] = te.slowStage();
        v[V_LEFT] = te.secondsLeft();
        for (int i = 0; i < TileEntityFactorySC.BY_SHOWN; i++) {
            ItemStack k = i < te.byKinds().size() ? te.byKinds().get(i) : null;
            v[V_KINDS + i * 2] = k == null ? 0 : Item.getIdFromItem(k.getItem()) | k.getItemDamage() << 16;
            v[V_KINDS + i * 2 + 1] = k == null ? 0 : k.stackSize;
        }
        System.arraycopy(te.extra(), 0, v, extra, te.extra().length);
        sync.send(this, crafters, v);
    }

    @Override
    public void updateProgressBar(int property, int half) {
        int id = sync.receive(property, half);
        if (id < 0) {
            return;
        }
        int val = sync.value(id);
        if (id == V_ENERGY) {
            te.setEnergyStoredClient(val);
        } else if (id == V_EUT) {
            euPerTick = val;
        } else if (id <= V_BADX + 2) {
            int flags = sync.value(V_FLAGS);
            te.setClientState(sync.value(V_FACING), sync.value(V_LAT), (flags & 1) != 0, (flags & 2) != 0, flags >> 2, sync.value(V_STATUS),
                    sync.value(V_PROBLEMS), sync.value(V_BAD), sync.value(V_BADX), sync.value(V_BADX + 1), sync.value(V_BADX + 2));
        } else if (id <= V_OUT_MB) {
            te.inTank().setFluid(fluid(sync.value(V_IN_ID), sync.value(V_IN_MB)));
            te.outTank().setFluid(fluid(sync.value(V_OUT_ID), sync.value(V_OUT_MB)));
        } else if (id == V_PERF) {
            perMinute = val;
        } else if (id == V_WORK) {
            inWork = val;
        } else if (id == V_DONE) {
            processed = val;
        } else if (id == V_BY) {
            byproducts = val;
        } else if (id == V_HATCHES) {
            hatchCount = val;
        } else if (id == V_BUFFER) {
            te.setWorkBufferClient(val);
        } else if (id == V_SLOW) {
            slowStage = val;
        } else if (id == V_LEFT) {
            secondsLeft = val;
        } else if (id < V_HATCH0) {
            int i = (id - V_KINDS) / 2, what = sync.value(V_KINDS + i * 2), n = sync.value(V_KINDS + i * 2 + 1);
            Item item = Item.getItemById(what & 0xFFFF);
            byKinds[i] = n <= 0 || item == null ? null : new ItemStack(item, n, what >>> 16);
        } else if (id == V_HEIGHT) {
            te.setHeightClient(val);
        } else if (id < V_HEIGHT) {
            int i = (id - V_HATCH0) / HATCH_INTS, b = V_HATCH0 + i * HATCH_INTS;
            hatches[i][0] = sync.value(b);
            hatches[i][1] = sync.value(b + 1);
            hatches[i][2] = sync.value(b + 2);
            hatches[i][3] = sync.value(b + 3) & 1;
            hatches[i][4] = sync.value(b + 3) >> 1 & 3;
            hatches[i][5] = sync.value(b + 3) >> 3;
        } else if (id < cells) {
            int s = (id - V_STAGE) / STAGE_INTS, b = V_STAGE + s * STAGE_INTS;
            stageCount[s] = sync.value(b);
            stageBusy[s] = sync.value(b + 1);
            stageProgress[s] = sync.value(b + 2);
            Item item = Item.getItemById(sync.value(b + 3));
            stageJob[s] = sync.value(b + 3) == 0 || item == null ? null : new ItemStack(item, 1, sync.value(b + 4));
            stageWait[s] = sync.value(b + 5);
        } else if (id < extra) {
            for (int j = 0; j < CELLS_PER_INT; j++) {
                te.setCellClient((id - cells) * CELLS_PER_INT + j, (val >> (j * 7)) & 127);
            }
        } else {
            te.extra()[id - extra] = val;
        }
    }

    private static FluidStack fluid(int id, int mb) {
        Fluid f = mb <= 0 ? null : FluidRegistry.getFluid(id);
        return f == null ? null : new FluidStack(f, mb);
    }

    /** An output slot: taken from only. */
    private static class SlotOut extends Slot {
        SlotOut(IInventory inv, int i, int x, int y) {
            super(inv, i, x, y);
        }

        @Override
        public boolean isItemValid(ItemStack s) {
            return false;
        }
    }

    /** A module slot (or a coal / halite one): only what the plant uses. */
    private static class SlotModule extends Slot {
        SlotModule(IInventory inv, int i, int x, int y) {
            super(inv, i, x, y);
        }

        @Override
        public boolean isItemValid(ItemStack s) {
            return inventory.isItemValidForSlot(getSlotIndex(), s);
        }
    }

    /** A filter slot: one item, what the plant passes through untouched. */
    private static class SlotFilter extends Slot {
        SlotFilter(IInventory inv, int i, int x, int y) {
            super(inv, i, x, y);
        }

        @Override
        public int getSlotStackLimit() {
            return 1;
        }
    }
}
