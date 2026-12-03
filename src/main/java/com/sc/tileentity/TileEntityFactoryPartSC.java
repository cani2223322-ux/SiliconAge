package com.sc.tileentity;

import com.sc.energy.Tier;
import com.sc.energy.TileEntityEnergyBase;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * A part of the Ore Processing Plant's box (BlockFactorySC: casing, vent, the hatches - TileEntityFactoryHatchSC): an MV energy sink
 * with a small buffer the controller empties every tick, so a cable may come to any block of the plant. A part of no formed plant
 * takes nothing. No tick of its own. NBT "scFactoryPart" {b, cx, cy, cz} - its controller (the controller's scan binds it).
 */
public class TileEntityFactoryPartSC extends TileEntityEnergyBase {

    public static final String NBT = "scFactoryPart";
    /** The buffer: four MV packets - the controller takes it all every tick. */
    public static final int BUFFER = 512;

    private boolean bound;
    private int cx, cy, cz;

    public TileEntityFactoryPartSC() {
        super(Tier.MV);
    }

    @Override
    public boolean canUpdate() {
        return false;
    }

    /** Four packets of what the plant's input takes (a Transformer module lifts it). */
    @Override
    public int getMaxEnergyStored() {
        return Math.max(BUFFER, 4 * inputTier().getVoltage());
    }

    /** The plant's modules count for every block of it - also before its first scan (a line may be live right after loading). */
    @Override
    public Tier inputTier() {
        TileEntityFactorySC c = boundController();
        return c == null ? super.inputTier() : c.inputTier();
    }

    @Override
    public boolean acceptsAnyVoltage() {
        TileEntityFactorySC c = boundController();
        return c != null && c.acceptsAnyVoltage();
    }

    /** The controller's scan: the part belongs to the plant at (x, y, z). */
    public void bind(int x, int y, int z) {
        if (!bound || cx != x || cy != y || cz != z) {
            bound = true;
            cx = x;
            cy = y;
            cz = z;
            markDirty();
        }
    }

    /** The controller the last scan bound this part to, if it still stands there. */
    private TileEntityFactorySC boundController() {
        if (!bound || worldObj == null || !worldObj.blockExists(cx, cy, cz)) {
            return null;
        }
        TileEntity te = worldObj.getTileEntity(cx, cy, cz);
        return te instanceof TileEntityFactorySC ? (TileEntityFactorySC) te : null;
    }

    /** The controller whose formed plant holds this part (null: none). */
    public TileEntityFactorySC controller() {
        TileEntityFactorySC c = boundController();
        return c != null && c.owns(xCoord, yCoord, zCoord) ? c : null;
    }

    /** Where its controller stands, if it still holds this part in a box (formed or not) - the click opens its screen. */
    public int[] controllerAt() {
        TileEntityFactorySC c = boundController();
        return c != null && c.inBox(xCoord, yCoord, zCoord) ? new int[]{cx, cy, cz} : null;
    }

    /** The controller: up to `max` EU out of the buffer. */
    public int drainForFactory(int max) {
        return max <= 0 ? 0 : removeEnergy(Math.min(max, getEnergyStored()));
    }

    @Override
    public int demandedEnergy() {
        return controller() == null ? 0 : super.demandedEnergy();
    }

    @Override
    public int receiveEnergy(ForgeDirection from, int voltage, int amount, boolean simulate) {
        return controller() == null ? 0 : super.receiveEnergy(from, voltage, amount, simulate);
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        NBTTagCompound t = nbt.getCompoundTag(NBT);
        bound = t.getBoolean("b");
        cx = t.getInteger("cx");
        cy = t.getInteger("cy");
        cz = t.getInteger("cz");
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        NBTTagCompound t = new NBTTagCompound();
        t.setBoolean("b", bound);
        t.setInteger("cx", cx);
        t.setInteger("cy", cy);
        t.setInteger("cz", cz);
        nbt.setTag(NBT, t);
    }
}
