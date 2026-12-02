package com.sc.block;

import java.util.List;

import com.sc.Reference;
import com.sc.init.ModCreativeTab;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.BlockLog;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;

/**
 * Hevea log (2026-12-02, the rubber tree): a log like any other - the axis in its metadata, logWood in the ore dictionary,
 * planks and charcoal from it. Its tapping cuts are a block of their own (BlockHeveaTapSC).
 */
public class BlockHeveaLogSC extends BlockLog {

    @SideOnly(Side.CLIENT)
    private IIcon side, top;

    public BlockHeveaLogSC() {
        super();
        setBlockName(Reference.ASSETS + ".heveaLog");
        setCreativeTab(ModCreativeTab.TAB);
        setHarvestLevel("axe", 0);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        side = register.registerIcon(Reference.ASSETS + ":heveaLog_side");
        top = register.registerIcon(Reference.ASSETS + ":heveaLog_top");
    }

    @Override
    @SideOnly(Side.CLIENT)
    protected IIcon getSideIcon(int meta) {
        return side;
    }

    @Override
    @SideOnly(Side.CLIENT)
    protected IIcon getTopIcon(int meta) {
        return top;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void getSubBlocks(Item item, CreativeTabs tab, List list) {
        list.add(new ItemStack(item, 1, 0));
    }
}
