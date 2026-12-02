package com.sc.inventory;

import com.sc.conduit.FluidFilterSC;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;

/**
 * Setting up the fluid filter in the player's hand (2026-12-02): 5 fluid slots - a click with a
 * bucket / cell / tank puts its fluid in (nothing is used up), a click with an empty hand clears
 * it - the blacklist switch (the vanilla GUI-button packet) and the list of every fluid in the
 * game on the screen (its clicks come through FilterNetSC, as fluid names don't fit a byte).
 * Everything is written straight into the filter's NBT. The filter can't be moved while the
 * screen is open.
 */
public class ContainerFluidFilterSC extends Container {

    public static final int BTN_BLACKLIST = 0;
    public static final int GHOST_X = 8, GHOST_Y = 20, INV_X = 8, INV_Y = 142;

    private final EntityPlayer player;
    private final int heldSlot;
    private final InventoryBasic view = new InventoryBasic("fluidFilter", false, FluidFilterSC.SLOTS);

    public ContainerFluidFilterSC(EntityPlayer player, int heldSlot) {
        this.player = player;
        this.heldSlot = heldSlot;
        for (int i = 0; i < FluidFilterSC.SLOTS; i++) {
            addSlotToContainer(new SlotFluid(view, i, GHOST_X + i * 18, GHOST_Y));
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlotToContainer(new Slot(player.inventory, col + row * 9 + 9, INV_X + col * 18, INV_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlotToContainer(new Slot(player.inventory, col, INV_X + col * 18, INV_Y + 58));
        }
    }

    /** The filter being edited: whatever is in the slot that was selected when the screen opened. */
    public ItemStack filter() {
        ItemStack s = player.inventory.getStackInSlot(heldSlot);
        return FluidFilterSC.isFilter(s) ? s : null;
    }

    /** The list's click (from FilterNetSC): the fluid goes in, or out if it's there already. */
    public void toggle(String fluidName) {
        ItemStack filter = filter();
        if (filter != null) {
            FluidFilterSC.toggle(filter, fluidName);
            detectAndSendChanges();
        }
    }

    private void setFluid(int slot, Fluid fluid) {
        ItemStack filter = filter();
        if (filter != null) {
            FluidFilterSC.setEntry(filter, slot, fluid == null ? null : fluid.getName());
        }
    }

    @Override
    public ItemStack slotClick(int slotId, int button, int mode, EntityPlayer player) {
        if (slotId >= 0 && slotId < FluidFilterSC.SLOTS) {
            ItemStack cursor = player.inventory.getItemStack();
            Fluid fluid = FluidFilterSC.fluidIn(cursor);
            if (cursor == null || fluid != null) {
                setFluid(slotId, fluid);      // the container's fluid, or cleared by an empty hand
            }
            return null;
        }
        // the filter stays where it is: not picked up, not swapped with a number key
        if (slotId >= FluidFilterSC.SLOTS && slotId < inventorySlots.size()) {
            Slot slot = (Slot) inventorySlots.get(slotId);
            if (slot.inventory == player.inventory && slot.getSlotIndex() == heldSlot) {
                return null;
            }
        }
        if (mode == 2 && button == heldSlot) {
            return null;
        }
        return super.slotClick(slotId, button, mode, player);
    }

    /** Shift-click: a fluid slot is cleared; a container in the inventory puts its fluid into the first empty slot. */
    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        if (index < FluidFilterSC.SLOTS) {
            setFluid(index, null);
            return null;
        }
        Slot slot = (Slot) inventorySlots.get(index);
        Fluid fluid = slot == null ? null : FluidFilterSC.fluidIn(slot.getStack());
        ItemStack filter = filter();
        if (fluid != null && filter != null && !FluidFilterSC.contains(filter, fluid.getName())) {
            FluidFilterSC.toggle(filter, fluid.getName());
        }
        return null;
    }

    @Override
    public boolean enchantItem(EntityPlayer player, int id) {
        ItemStack filter = filter();
        if (filter == null || id != BTN_BLACKLIST) {
            return false;
        }
        FluidFilterSC.setFlag(filter, FluidFilterSC.BLACKLIST, !FluidFilterSC.flag(filter, FluidFilterSC.BLACKLIST));
        return true;
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return filter() != null;
    }

    /** A fluid slot: holds no item, the screen draws the fluid. */
    private static class SlotFluid extends Slot {
        SlotFluid(InventoryBasic inv, int index, int x, int y) {
            super(inv, index, x, y);
        }

        @Override
        public boolean isItemValid(ItemStack stack) {
            return false;
        }

        @Override
        public boolean canTakeStack(EntityPlayer player) {
            return false;
        }
    }
}
