package com.sc.block;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import com.sc.manual.Lang;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Item form of the Replicator. Carries energy, stored singular matter, saved
 * patterns and installed upgrades inside its NBT tag.
 */
public class ItemBlockReplicatorSC extends ItemBlock {

    private static final int MAX_PATTERNS = 32;

    public ItemBlockReplicatorSC(Block block) {
        super(block);
        this.setMaxStackSize(1);
    }

    @Override
    @SideOnly(Side.CLIENT)
    @SuppressWarnings("unchecked")
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        list.add(Lang.tr("sc.replicator.tooltip.tier"));
        list.add(Lang.tr("sc.replicator.tooltip.desc"));
        PickaxeOnlySC.tooltip(list);

        NBTTagCompound tag = stack.getTagCompound();
        if (tag == null) {
            return;
        }

        int energy = tag.getInteger("Energy");
        list.add(Lang.tr("sc.replicator.tooltip.energy", energy));

        int matter = tag.getInteger("TankAmount");
        if (matter > 0) {
            list.add(Lang.tr("sc.replicator.tooltip.matter", matter));
        }

        int patterns = 0;
        if (tag.hasKey("Patterns")) {
            NBTTagList patternList = tag.getTagList("Patterns", 10);
            if (patternList != null) {
                patterns = patternList.tagCount();
            }
        }
        list.add(Lang.tr("sc.replicator.tooltip.patterns", patterns, MAX_PATTERNS));
    }
}
