package com.sc.tileentity;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidHandler;

/**
 * The water intake (2026-12-01): no energy, no screen. Next to at least two water sources it takes
 * RATE mB of water a tick into a small tank and pushes it into its neighbours by itself - an LV
 * boiler beside it runs on it (50 mB/t), and pipes can draw from it as well.
 */
public class TileEntityWaterIntakeSC extends TileEntity implements IFluidHandler {

    /** mB a tick: exactly what one LV boiler burns (2500 mB in 50 ticks). */
    public static final int RATE = 50;
    public static final int TANK = 1000;
    /** mB a tick into one neighbour, at most. */
    private static final int PUSH = 100;

    private final FluidTank tank = new FluidTank(TANK);
    /** Water sources at the last check (once a second). */
    private int sources;

    @Override
    public void updateEntity() {
        if (worldObj == null || worldObj.isRemote) {
            return;
        }
        if (worldObj.getTotalWorldTime() % 20 == (xCoord + zCoord & 15)) {
            sources = TileEntityMachineSC.waterSources(worldObj, xCoord, yCoord, zCoord);
        }
        boolean changed = false;
        if (sources >= TileEntityMachineSC.PUMP_SOURCES && tank.getFluidAmount() < TANK) {
            tank.fill(new FluidStack(FluidRegistry.WATER, RATE), true);
            changed = true;
        }
        for (ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
            if (tank.getFluidAmount() <= 0) {
                break;
            }
            int x = xCoord + dir.offsetX, y = yCoord + dir.offsetY, z = zCoord + dir.offsetZ;
            TileEntity te = worldObj.blockExists(x, y, z) ? worldObj.getTileEntity(x, y, z) : null;
            if (!(te instanceof IFluidHandler) || te instanceof TileEntityWaterIntakeSC
                    || !((IFluidHandler) te).canFill(dir.getOpposite(), FluidRegistry.WATER)) {
                continue;
            }
            FluidStack offer = new FluidStack(FluidRegistry.WATER, Math.min(PUSH, tank.getFluidAmount()));
            int took = Math.min(offer.amount, ((IFluidHandler) te).fill(dir.getOpposite(), offer, true));
            if (took > 0) {
                tank.drain(took, true);
                changed = true;
            }
        }
        if (changed) {
            worldObj.markTileEntityChunkModified(xCoord, yCoord, zCoord, this);
        }
    }

    public int getSources() {
        return worldObj == null ? 0 : TileEntityMachineSC.waterSources(worldObj, xCoord, yCoord, zCoord);
    }

    public int getWater() {
        return tank.getFluidAmount();
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        tank.setFluid(null);
        tank.readFromNBT(tag.getCompoundTag("Tank"));
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setTag("Tank", tank.writeToNBT(new NBTTagCompound()));
    }

    // ---- IFluidHandler: water only goes out ----

    @Override
    public int fill(ForgeDirection from, FluidStack resource, boolean doFill) {
        return 0;
    }

    @Override
    public FluidStack drain(ForgeDirection from, FluidStack resource, boolean doDrain) {
        if (resource == null || resource.getFluid() != FluidRegistry.WATER) {
            return null;
        }
        return drain(from, resource.amount, doDrain);
    }

    @Override
    public FluidStack drain(ForgeDirection from, int maxDrain, boolean doDrain) {
        FluidStack out = tank.drain(maxDrain, doDrain);
        if (doDrain && out != null && out.amount > 0 && worldObj != null) {
            worldObj.markTileEntityChunkModified(xCoord, yCoord, zCoord, this);
        }
        return out;
    }

    @Override
    public boolean canFill(ForgeDirection from, Fluid fluid) {
        return false;
    }

    @Override
    public boolean canDrain(ForgeDirection from, Fluid fluid) {
        return fluid == null || fluid == FluidRegistry.WATER;
    }

    @Override
    public FluidTankInfo[] getTankInfo(ForgeDirection from) {
        return new FluidTankInfo[]{tank.getInfo()};
    }
}
