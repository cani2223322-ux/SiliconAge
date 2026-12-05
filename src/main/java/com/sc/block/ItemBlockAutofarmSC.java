package com.sc.block;

import java.util.List;

import com.sc.manual.Lang;
import com.sc.tileentity.TileEntityAutofarmSC;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

/** The Autofarm as an item: what it does (Shift), how to use it (Ctrl), the energy, the water and the modules it kept. */
public class ItemBlockAutofarmSC extends ItemBlock {

    public ItemBlockAutofarmSC(Block block) {
        super(block);
    }

    @Override
    @SuppressWarnings("unchecked")
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        list.add("§7" + Lang.tr("sc.autofarm.tooltip"));
        NBTTagCompound nbt = stack.getTagCompound();
        if (nbt != null && nbt.getInteger("EnergySC") > 0) {
            list.add(Lang.tr("sc.machine.tooltip.energy", String.valueOf(nbt.getInteger("EnergySC"))));
        }
        if (nbt != null && nbt.getInteger("WaterSC") > 0) {
            list.add(Lang.tr("sc.autofarm.tooltip.water", nbt.getInteger("WaterSC")));
        }
        if (nbt != null && nbt.hasKey(TileEntityAutofarmSC.ITEM_UPGRADES_KEY)) {
            for (ItemStack up : TileEntityAutofarmSC.upgradesOf(nbt.getCompoundTag(TileEntityAutofarmSC.ITEM_UPGRADES_KEY))) {
                if (up != null) {
                    list.add(Lang.tr("sc.machine.tooltip.upgrade", up.getDisplayName() + (up.stackSize > 1 ? " x" + up.stackSize : "")));
                }
            }
        }
        PickaxeOnlySC.tooltip(list);
        com.sc.util.TooltipSC.more(list,
                Lang.tr("sc.autofarm.details", TileEntityAutofarmSC.BASE_SIZE, TileEntityAutofarmSC.BASE_SIZE, TileEntityAutofarmSC.HOE_EU,
                        TileEntityAutofarmSC.PLANT_EU, TileEntityAutofarmSC.HARVEST_EU, TileEntityAutofarmSC.FERT_EU),
                Lang.tr("sc.autofarm.howto"));
    }
}
