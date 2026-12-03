package com.sc.tileentity;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;

/** Which Ore Processing Plant a block of its box belongs to: the controller's scan binds it. NBT "scFactoryPart" {b, cx, cy, cz}. */
public final class FactoryLinkSC {

    /** A block of the box that isn't the controller. */
    public interface Part {
        FactoryLinkSC link();
    }

    private static final String NBT = "scFactoryPart";

    private final TileEntity te;
    private boolean bound;
    private int cx, cy, cz;

    FactoryLinkSC(TileEntity te) {
        this.te = te;
    }

    /** The controller's scan: the part belongs to the plant at (x, y, z). */
    void bind(int x, int y, int z) {
        if (!bound || cx != x || cy != y || cz != z) {
            bound = true;
            cx = x;
            cy = y;
            cz = z;
            te.markDirty();
        }
    }

    /** The controller the last scan bound this part to, if it still stands there. */
    TileEntityFactorySC bound() {
        if (!bound || te.getWorldObj() == null || !te.getWorldObj().blockExists(cx, cy, cz)) {
            return null;
        }
        TileEntity c = te.getWorldObj().getTileEntity(cx, cy, cz);
        return c instanceof TileEntityFactorySC ? (TileEntityFactorySC) c : null;
    }

    /** The controller whose formed plant holds this part (null: none). */
    public TileEntityFactorySC controller() {
        TileEntityFactorySC c = bound();
        return c != null && c.owns(te.xCoord, te.yCoord, te.zCoord) ? c : null;
    }

    /** Where its controller stands, if it still holds this part in a box (formed or not) - the click opens its screen. */
    public int[] controllerAt() {
        TileEntityFactorySC c = bound();
        return c != null && c.inBox(te.xCoord, te.yCoord, te.zCoord) ? new int[]{cx, cy, cz} : null;
    }

    void read(NBTTagCompound nbt) {
        NBTTagCompound t = nbt.getCompoundTag(NBT);
        bound = t.getBoolean("b");
        cx = t.getInteger("cx");
        cy = t.getInteger("cy");
        cz = t.getInteger("cz");
    }

    void write(NBTTagCompound nbt) {
        NBTTagCompound t = new NBTTagCompound();
        t.setBoolean("b", bound);
        t.setInteger("cx", cx);
        t.setInteger("cy", cy);
        t.setInteger("cz", cz);
        nbt.setTag(NBT, t);
    }
}
