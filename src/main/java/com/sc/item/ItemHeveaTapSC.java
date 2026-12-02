package com.sc.item;

import java.util.List;

import com.sc.Reference;
import com.sc.init.ModCreativeTab;
import com.sc.manual.Lang;

import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * The tap (2026-12-02): a right click on a hevea's fresh tapping cut takes its latex (BlockHeveaTapSC.onBlockActivated);
 * wears 1 a cut.
 */
public class ItemHeveaTapSC extends Item {

    public static final int USES = 128;

    public ItemHeveaTapSC() {
        setUnlocalizedName(Reference.ASSETS + ".heveaTap");
        setTextureName(Reference.ASSETS + ":heveaTap");
        setCreativeTab(ModCreativeTab.TAB);
        setMaxStackSize(1);
        setMaxDamage(USES - 1);
    }

    @Override
    public void registerIcons(IIconRegister register) {
        itemIcon = register.registerIcon(Reference.ASSETS + ":heveaTap");
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        list.add("§7" + Lang.tr("sc.hevea.tap.tooltip"));
        com.sc.util.TooltipSC.more(list, Lang.tr("sc.hevea.tap.more", USES), Lang.tr("sc.hevea.tap.howto"));
    }
}
