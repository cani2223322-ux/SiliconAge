package com.sc.item;

import java.util.List;

import com.sc.Reference;
import com.sc.SCMod;
import com.sc.conduit.FluidFilterSC;
import com.sc.handler.GuiHandlerSC;
import com.sc.init.ModCreativeTab;
import com.sc.manual.Lang;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/**
 * Fluid filter for fluid pipe connectors (2026-12-02): up to 5 fluids or gases, whitelist /
 * blacklist. Right-click in hand to set it up - pick from the list of every fluid in the game
 * (with the mod it comes from) or click a slot with a bucket / cell; it goes into a pipe
 * connector's filter slot.
 */
public class ItemFluidFilterSC extends Item {

    public ItemFluidFilterSC() {
        setMaxStackSize(1);
        setCreativeTab(ModCreativeTab.TAB);
        setUnlocalizedName(Reference.ASSETS + ".fluidFilter");
        setTextureName(Reference.ASSETS + ":fluidFilter");
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (!world.isRemote) {
            // x = the hotbar slot, so the client builds its screen for the same filter as the server
            player.openGui(SCMod.instance, GuiHandlerSC.FLUID_FILTER_GUI_ID, world, player.inventory.currentItem, 0, 0);
        }
        return stack;
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        list.add(Lang.tr(FluidFilterSC.flag(stack, FluidFilterSC.BLACKLIST) ? "sc.filter.blacklist" : "sc.filter.whitelist"));
        int n = 0;
        for (String name : FluidFilterSC.names(stack)) {
            if (name != null) {
                n++;
                list.add("§7- " + FluidFilterSC.displayName(name));
            }
        }
        if (n == 0) {
            list.add("§7" + Lang.tr("sc.filter.empty"));
        }
        com.sc.util.TooltipSC.more(list, Lang.tr("sc.fluidfilter.details"), Lang.tr("sc.fluidfilter.howto"));
    }
}
