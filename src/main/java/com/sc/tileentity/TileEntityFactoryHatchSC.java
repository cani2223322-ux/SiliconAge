package com.sc.tileentity;

import com.sc.block.BlockFactorySC;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidHandler;

/**
 * A hatch of the Ore Processing Plant (BlockFactorySC.ITEM_HATCH / FLUID_HATCH): no store of its own - a window into its controller.
 * The item hatch: what is put in goes to the plant's inputs (slots 0-8), what is taken comes from its outputs (9-20) - a pipe's own mode
 * (put in / pull out) decides; the fluid hatch: filling goes to the input tank (only what the machines inside use), draining takes the
 * output tank. Its mode (MODE_AUTO both ways, MODE_IN put only, MODE_OUT take only) is set on the controller's «Люки» tab; the face shows it.
 * The Chemical Plant has many tanks to drain: `fluid` - the one this hatch gives (0 - all, to another plant's hatch). NBT "scFactoryHatch" {m, f}.
 */
public class TileEntityFactoryHatchSC extends TileEntityFactoryPartSC implements ISidedInventory, IFluidHandler {

    public static final int MODE_AUTO = 0, MODE_IN = 1, MODE_OUT = 2;
    private static final int[] NONE = new int[0];
    private static final FluidTankInfo[] NO_TANKS = new FluidTankInfo[0];

    private int mode, fluid;

    public int mode() {
        return mode;
    }

    public void setMode(int m) {
        int v = m < 0 || m > 2 ? MODE_AUTO : m;
        if (v != mode) {
            mode = v;
            markDirty();
            if (worldObj != null && !worldObj.isRemote) {
                worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
            }
        }
    }

    public int fluid() {
        return fluid;
    }

    public void setFluid(int f) {
        fluid = f;
        markDirty();
    }

    public boolean isItemHatch() {
        return worldObj == null || getBlockMetadata() == BlockFactorySC.ITEM_HATCH;
    }

    private boolean canIn() {
        return mode != MODE_OUT;
    }

    private boolean canOut() {
        return mode != MODE_IN;
    }

    // ------------------------------------------------------------------ items: a window into the controller's slots

    private TileEntityFactorySC itemController() {
        return isItemHatch() ? link().controller() : null;
    }

    /** The hatch's slot as the controller's (-1: none). */
    private static int at(TileEntityFactorySC c, int slot) {
        return c == null || slot < 0 || slot >= c.hatchSlots().length ? -1 : c.hatchSlots()[slot];
    }

    @Override
    public int getSizeInventory() {
        TileEntityFactorySC c = itemController();
        return c == null ? isItemHatch() ? TileEntityFactorySC.IN_SLOTS + TileEntityFactorySC.OUT_SLOTS : 0 : c.hatchSlots().length;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        TileEntityFactorySC c = itemController();
        int i = at(c, slot);
        return i < 0 ? null : c.getStackInSlot(i);
    }

    @Override
    public ItemStack decrStackSize(int slot, int n) {
        TileEntityFactorySC c = itemController();
        int i = at(c, slot);
        return i < 0 ? null : c.decrStackSize(i, n);
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int slot) {
        return null;
    }

    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        TileEntityFactorySC c = itemController();
        int i = at(c, slot);
        if (i >= 0) {
            c.setInventorySlotContents(i, stack);
        }
    }

    @Override
    public String getInventoryName() {
        return "container.siliconage.factoryHatch";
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
    public boolean isUseableByPlayer(EntityPlayer player) {
        return false;
    }

    @Override
    public void openInventory() {
    }

    @Override
    public void closeInventory() {
    }

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack stack) {
        TileEntityFactorySC c = itemController();
        int i = at(c, slot);
        return i >= 0 && canIn() && (i < TileEntityFactorySC.IN_SLOTS || i >= TileEntityFactorySC.SLOTS) && c.isItemValidForSlot(i, stack);
    }

    @Override
    public int[] getAccessibleSlotsFromSide(int side) {
        TileEntityFactorySC c = itemController();
        if (c == null) {
            return NONE;
        }
        int[] all = new int[c.hatchSlots().length];
        for (int i = 0; i < all.length; i++) {
            all[i] = i;
        }
        return all;
    }

    @Override
    public boolean canInsertItem(int slot, ItemStack stack, int side) {
        return isItemValidForSlot(slot, stack);
    }

    @Override
    public boolean canExtractItem(int slot, ItemStack stack, int side) {
        int i = at(itemController(), slot);
        return canOut() && i >= TileEntityFactorySC.FIRST_OUT && i < TileEntityFactorySC.FIRST_FILTER;
    }

    // ------------------------------------------------------------------ fluids: the controller's two tanks

    private TileEntityFactorySC fluidController() {
        return worldObj != null && getBlockMetadata() == BlockFactorySC.FLUID_HATCH ? link().controller() : null;
    }

    @Override
    public int fill(ForgeDirection from, FluidStack resource, boolean doFill) {
        TileEntityFactorySC c = fluidController();
        return c == null || !canIn() ? 0 : c.fillInput(resource, doFill);
    }

    @Override
    public FluidStack drain(ForgeDirection from, FluidStack resource, boolean doDrain) {
        TileEntityFactorySC c = fluidController();
        return c == null || !canOut() || resource == null ? null : c.give(this, resource, doDrain);
    }

    @Override
    public FluidStack drain(ForgeDirection from, int maxDrain, boolean doDrain) {
        TileEntityFactorySC c = fluidController();
        FluidStack has = c == null || !canOut() ? null : c.given(this);
        return has == null ? null : c.give(this, new FluidStack(has, maxDrain), doDrain);
    }

    @Override
    public boolean canFill(ForgeDirection from, Fluid fluid) {
        TileEntityFactorySC c = fluidController();
        return c != null && canIn() && c.acceptsFluid(fluid);
    }

    @Override
    public boolean canDrain(ForgeDirection from, Fluid fluid) {
        return fluidController() != null && canOut();
    }

    @Override
    public FluidTankInfo[] getTankInfo(ForgeDirection from) {
        TileEntityFactorySC c = fluidController();
        return c == null ? NO_TANKS : c.tankInfo();
    }

    // ------------------------------------------------------------------ the mode: saved, and sent to the client for the face

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        mode = Math.max(0, Math.min(2, nbt.getCompoundTag("scFactoryHatch").getInteger("m")));
        fluid = Math.max(0, nbt.getCompoundTag("scFactoryHatch").getInteger("f"));
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        NBTTagCompound t = new NBTTagCompound();
        t.setInteger("m", mode);
        t.setInteger("f", fluid);
        nbt.setTag("scFactoryHatch", t);
    }

    @Override
    public Packet getDescriptionPacket() {
        NBTTagCompound t = new NBTTagCompound();
        t.setInteger("m", mode);
        return new S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 0, t);
    }

    @Override
    public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity pkt) {
        mode = Math.max(0, Math.min(2, pkt.func_148857_g().getInteger("m")));
        if (worldObj != null) {
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        }
    }
}
