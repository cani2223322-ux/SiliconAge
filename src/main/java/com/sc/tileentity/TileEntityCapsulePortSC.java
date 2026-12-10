package com.sc.tileentity;

import com.sc.energy.GeneratorType;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;

/** A write-only automation face for the controller's existing fuel slot. */
public class TileEntityCapsulePortSC extends TileEntity implements ISidedInventory {
    private static final int[] FUEL = {0}, CLOSED = {};
    private TileEntityGeneratorSC controller;

    void bind(TileEntityGeneratorSC reactor) {
        controller = reactor;
    }

    private boolean connected() {
        return controller != null && !isInvalid() && !controller.isInvalid()
                && worldObj.blockExists(controller.xCoord, controller.yCoord, controller.zCoord)
                && worldObj.getTileEntity(controller.xCoord, controller.yCoord, controller.zCoord) == controller
                && controller.getGeneratorType() == GeneratorType.SINGULAR_REACTOR
                && controller.getSingular().acceptsWallCapsules();
    }

    @Override public boolean canUpdate() { return false; }
    @Override public int getSizeInventory() { return 1; }
    @Override public int getInventoryStackLimit() { return 64; }
    @Override public String getInventoryName() { return "tile.siliconage.capsulePort.name"; }
    @Override public boolean hasCustomInventoryName() { return false; }
    @Override public boolean isUseableByPlayer(EntityPlayer player) { return false; }
    @Override public void openInventory() {}
    @Override public void closeInventory() {}
    @Override public ItemStack decrStackSize(int slot, int n) { return null; }
    @Override public ItemStack getStackInSlotOnClosing(int slot) { return null; }
    @Override public boolean canExtractItem(int slot, ItemStack stack, int side) { return false; }

    @Override
    public int[] getAccessibleSlotsFromSide(int side) {
        return connected() ? FUEL : CLOSED;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return slot == 0 && connected() ? controller.getStackInSlot(TileEntityGeneratorSC.SLOT_FUEL) : null;
    }

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack stack) {
        return slot == 0 && SingularReactorSC.isCapsule(stack) && connected();
    }

    @Override
    public boolean canInsertItem(int slot, ItemStack stack, int side) {
        return isItemValidForSlot(slot, stack);
    }

    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        if (isItemValidForSlot(slot, stack)) {
            controller.setInventorySlotContents(TileEntityGeneratorSC.SLOT_FUEL, stack);
        }
    }

    @Override
    public void markDirty() {
        super.markDirty();
        if (connected()) {
            controller.markDirty();
        }
    }
}
