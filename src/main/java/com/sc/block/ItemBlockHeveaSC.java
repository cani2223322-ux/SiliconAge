package com.sc.block;

import java.util.List;

import com.sc.manual.Lang;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;

/**
 * The hevea's blocks as items (2026-12-02): "sc.hevea.<key>.tooltip" in one line, ".more" under Shift, ".howto" under Ctrl.
 * Leaves a player places don't decay (bit 4, as vanilla's).
 */
public class ItemBlockHeveaSC extends ItemBlock {

    public ItemBlockHeveaSC(Block block) {
        super(block);
    }

    private String key() {
        String n = field_150939_a.getUnlocalizedName();
        return n.substring(n.lastIndexOf('.') + 1);
    }

    @Override
    public int getMetadata(int damage) {
        return field_150939_a instanceof BlockHeveaLeavesSC ? damage | 4 : damage;
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        String k = "sc.hevea." + key();
        list.add("§7" + Lang.tr(k + ".tooltip"));
        com.sc.util.TooltipSC.more(list, Lang.tr(k + ".more"), Lang.tr(k + ".howto"));
    }
}
