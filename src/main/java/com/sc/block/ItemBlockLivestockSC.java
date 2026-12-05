package com.sc.block;

import java.util.List;

import com.sc.manual.Lang;
import com.sc.tileentity.TileEntityLivestockSC;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

/** The Livestock Controller as an item: what it does (Shift), how to use it (Ctrl), the energy and the modules it kept. */
public class ItemBlockLivestockSC extends ItemBlock {

    public ItemBlockLivestockSC(Block block) {
        super(block);
    }

    @Override
    @SuppressWarnings("unchecked")
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        list.add("§7" + Lang.tr("sc.livestock.tooltip"));
        NBTTagCompound nbt = stack.getTagCompound();
        if (nbt != null && nbt.getInteger("EnergySC") > 0) {
            list.add(Lang.tr("sc.machine.tooltip.energy", String.valueOf(nbt.getInteger("EnergySC"))));
        }
        if (nbt != null && nbt.hasKey(TileEntityLivestockSC.ITEM_UPGRADES_KEY)) {
            for (ItemStack up : TileEntityLivestockSC.upgradesOf(nbt.getCompoundTag(TileEntityLivestockSC.ITEM_UPGRADES_KEY))) {
                if (up != null) {
                    list.add(Lang.tr("sc.machine.tooltip.upgrade", up.getDisplayName() + (up.stackSize > 1 ? " x" + up.stackSize : "")));
                }
            }
        }
        PickaxeOnlySC.tooltip(list);
        com.sc.util.TooltipSC.more(list,
                Lang.tr("sc.livestock.details", TileEntityLivestockSC.BASE_SIZE, TileEntityLivestockSC.BASE_SIZE, TileEntityLivestockSC.MIN_LIMIT, TileEntityLivestockSC.MAX_LIMIT,
                        TileEntityLivestockSC.SHEAR_EU, TileEntityLivestockSC.BREED_EU, TileEntityLivestockSC.SLAUGHTER_EU),
                Lang.tr("sc.livestock.howto"));
    }
}
