package com.sc.block;

import java.util.List;

import com.sc.manual.Lang;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;

/** The disposal tank as an item: what it does in one line, the details under Shift, how to connect it under Ctrl. */
public class ItemBlockDisposalSC extends ItemBlock {

    public ItemBlockDisposalSC(Block block) {
        super(block);
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        list.add("§7" + Lang.tr("sc.disposal.tooltip"));
        com.sc.util.TooltipSC.more(list, Lang.tr("sc.disposal.tooltip.more"), Lang.tr("sc.disposal.tooltip.howto"));
    }
}
