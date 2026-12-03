package com.sc.tileentity;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;

/** A plain part of the Ore Processing Plant's box (BlockFactorySC: casing, vent, the hatches - TileEntityFactoryHatchSC). No tick of its own. */
public class TileEntityFactoryPartSC extends TileEntity implements FactoryLinkSC.Part {

    private final FactoryLinkSC link = new FactoryLinkSC(this);

    @Override
    public FactoryLinkSC link() {
        return link;
    }

    @Override
    public boolean canUpdate() {
        return false;
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        link.read(nbt);
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        link.write(nbt);
    }
}
