package com.sc.tileentity;

import com.sc.energy.Tier;
import com.sc.energy.TileEntityEnergyBase;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * The Ore Processing Plant's power socket (BlockFactorySC.SOCKET): the only block of the box that takes energy, any number of them - each
 * with its own line. A small buffer the controller empties every tick; the plant's modules set the voltage. A socket of no formed plant
 * takes nothing. No tick of its own.
 */
public class TileEntityFactorySocketSC extends TileEntityEnergyBase implements FactoryLinkSC.Part {

    private final FactoryLinkSC link = new FactoryLinkSC(this);

    public TileEntityFactorySocketSC() {
        super(Tier.MV);
    }

    @Override
    public FactoryLinkSC link() {
        return link;
    }

    @Override
    public boolean canUpdate() {
        return false;
    }

    /** Four packets of what the plant's input takes (a Transformer module lifts it). */
    @Override
    public int getMaxEnergyStored() {
        return 4 * inputTier().getVoltage();
    }

    /** The plant's modules count also before its first scan (a line may be live right after loading). */
    @Override
    public Tier inputTier() {
        TileEntityFactorySC c = link.bound();
        return c != null ? c.inputTier() : worldObj != null && getBlockType() instanceof com.sc.block.BlockFactorySC
                ? ((com.sc.block.BlockFactorySC) getBlockType()).tier() : super.inputTier();
    }

    @Override
    public boolean acceptsAnyVoltage() {
        TileEntityFactorySC c = link.bound();
        return c != null && c.acceptsAnyVoltage();
    }

    /** The controller: up to `max` EU out of the buffer. */
    int drainForFactory(int max) {
        return max <= 0 ? 0 : removeEnergy(Math.min(max, getEnergyStored()));
    }

    @Override
    public int demandedEnergy() {
        return link.controller() == null ? 0 : super.demandedEnergy();
    }

    @Override
    public int receiveEnergy(ForgeDirection from, int voltage, int amount, boolean simulate) {
        return link.controller() == null ? 0 : super.receiveEnergy(from, voltage, amount, simulate);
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
