package com.sc.block;

import java.util.List;

import com.sc.manual.Lang;
import com.sc.util.TooltipSC;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;

/**
 * The Ore Processing Plant's blocks as items (tile.siliconage.factory.<name>.name); the tooltip sc.tooltip.factory.<name> (the improved plant's - factoryAdv), Shift - the
 * plant (sc.tooltip.factory.details), Ctrl - how to build it (sc.tooltip.factory.howto) - TooltipSC.
 */
public class ItemBlockFactorySC extends ItemBlock {

    private final String tip;
    /** The plant's extra yield, percent. */
    private final int bonus;

    public ItemBlockFactorySC(Block block) {
        super(block);
        bonus = Math.round((((BlockFactorySC) block).kind == BlockFactorySC.ORES_ADV ? com.sc.tileentity.TileEntityFactoryAdvSC.BONUS_ADV
                : com.sc.tileentity.TileEntityFactorySC.BONUS) * 100);
        tip = "sc.tooltip." + ((BlockFactorySC) block).key + ".";
        setHasSubtypes(true);
        setMaxDamage(0);
    }

    @Override
    public int getMetadata(int damage) {
        return damage >= 0 && damage < ((BlockFactorySC) field_150939_a).metas() ? damage : 0;
    }

    @Override
    public String getUnlocalizedName(ItemStack stack) {
        return super.getUnlocalizedName() + "." + BlockFactorySC.nameOf(stack.getItemDamage());
    }

    @Override
    @SuppressWarnings({"rawtypes"})
    @cpw.mods.fml.relauncher.SideOnly(cpw.mods.fml.relauncher.Side.CLIENT)
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        TooltipSC.wrap(list, Lang.tr(tip + BlockFactorySC.nameOf(stack.getItemDamage())), "§7");
        TooltipSC.more(list, Lang.tr(tip + "details", bonus), Lang.tr(tip + "howto"));
    }
}
