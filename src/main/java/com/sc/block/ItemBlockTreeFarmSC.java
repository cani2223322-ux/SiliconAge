package com.sc.block;

import java.util.List;

import com.sc.manual.Lang;
import com.sc.tileentity.TileEntityTreeFarmSC;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

/** The Tree Farm as an item: what it does (Shift), how to use it (Ctrl), the energy and the modules it kept. */
public class ItemBlockTreeFarmSC extends ItemBlock {

    public ItemBlockTreeFarmSC(Block block) {
        super(block);
    }

    @Override
    @SuppressWarnings("unchecked")
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        list.add("§7" + Lang.tr("sc.treefarm.tooltip"));
        NBTTagCompound nbt = stack.getTagCompound();
        if (nbt != null && nbt.getInteger("EnergySC") > 0) {
            list.add(Lang.tr("sc.machine.tooltip.energy", String.valueOf(nbt.getInteger("EnergySC"))));
        }
        if (nbt != null && nbt.hasKey(TileEntityTreeFarmSC.ITEM_UPGRADES_KEY)) {
            for (ItemStack up : TileEntityTreeFarmSC.upgradesOf(nbt.getCompoundTag(TileEntityTreeFarmSC.ITEM_UPGRADES_KEY))) {
                if (up != null) {
                    list.add(Lang.tr("sc.machine.tooltip.upgrade", up.getDisplayName() + (up.stackSize > 1 ? " x" + up.stackSize : "")));
                }
            }
        }
        PickaxeOnlySC.tooltip(list);
        com.sc.util.TooltipSC.more(list,
                Lang.tr("sc.treefarm.details", TileEntityTreeFarmSC.BASE_SIZE, TileEntityTreeFarmSC.BASE_SIZE, TileEntityTreeFarmSC.HEIGHT,
                        TileEntityTreeFarmSC.PLANT_EU, TileEntityTreeFarmSC.LOG_EU, TileEntityTreeFarmSC.LEAF_EU, TileEntityTreeFarmSC.FERT_EU),
                Lang.tr("sc.treefarm.howto"));
    }
}