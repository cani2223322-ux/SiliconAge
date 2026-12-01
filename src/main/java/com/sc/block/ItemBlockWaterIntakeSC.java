package com.sc.block;

import java.util.List;

import com.sc.manual.Lang;
import com.sc.tileentity.TileEntityMachineSC;
import com.sc.tileentity.TileEntityWaterIntakeSC;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;

/** The water intake as an item: what it gives in one line, the details under Shift, how to set it up under Ctrl. */
public class ItemBlockWaterIntakeSC extends ItemBlock {

    public ItemBlockWaterIntakeSC(Block block) {
        super(block);
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        list.add("§7" + Lang.tr("sc.intake.tooltip", TileEntityWaterIntakeSC.RATE));
        com.sc.util.TooltipSC.more(list, Lang.tr("sc.intake.tooltip.more", TileEntityMachineSC.PUMP_SOURCES, TileEntityWaterIntakeSC.RATE,
                TileEntityWaterIntakeSC.TANK), Lang.tr("sc.intake.tooltip.howto", TileEntityMachineSC.PUMP_SOURCES));
    }
}
