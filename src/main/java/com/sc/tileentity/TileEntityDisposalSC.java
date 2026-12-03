package com.sc.tileentity;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidHandler;

/** The disposal tank: takes any fluid or gas on any side, as much as comes, and it is gone. Counts how much. */
public class TileEntityDisposalSC extends TileEntity implements IFluidHandler {

    private static final FluidTankInfo[] INFO = {new FluidTankInfo(null, Integer.MAX_VALUE)};
    private long gone;

    public long gone() {
        return gone;
    }

    @Override
    public boolean canUpdate() {
        return false;
    }

    @Override
    public int fill(ForgeDirection from, FluidStack f, boolean doFill) {
        if (f == null || f.amount <= 0) {
            return 0;
        }
        if (doFill) {
            gone += f.amount;
            markDirty();
        }
        return f.amount;
    }

    @Override
    public boolean canFill(ForgeDirection from, Fluid fluid) {
        return true;
    }

    @Override
    public FluidStack drain(ForgeDirection from, FluidStack f, boolean doDrain) {
        return null;
    }

    @Override
    public FluidStack drain(ForgeDirection from, int max, boolean doDrain) {
        return null;
    }

    @Override
    public boolean canDrain(ForgeDirection from, Fluid fluid) {
        return false;
    }

    @Override
    public FluidTankInfo[] getTankInfo(ForgeDirection from) {
        return INFO;
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        gone = nbt.getLong("gone");
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        nbt.setLong("gone", gone);
    }
}
