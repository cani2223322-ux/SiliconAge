package com.sc.item;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.util.EnumChatFormatting;

import com.sc.Reference;
import com.sc.init.ModCreativeTab;
import com.sc.machine.ReplicatorCatalogSC;
import com.sc.manual.Lang;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * The Replicator Chip: carries up to {@link #MAX_PATTERNS} replication pattern
 * keys ("modid:name@meta") in its NBT and can be merged with a machine or with
 * another chip (bidirectional union, see {@link #merge(List, ItemStack)}).
 */
public class ItemReplicatorChipSC extends Item {

    public static final int MAX_PATTERNS = 32;
    public static final String TAG_PATTERNS = "Patterns";

    public ItemReplicatorChipSC() {
        super();
        setUnlocalizedName(Reference.ASSETS + ".replicatorChip");
        setTextureName(Reference.ASSETS + ":replicatorChip");
        setCreativeTab(ModCreativeTab.TAB);
        setMaxStackSize(1);
    }

    // ------------------------------------------------------------------
    // NBT pattern storage
    // ------------------------------------------------------------------

    /** All pattern keys stored on the given chip (never null, max {@link #MAX_PATTERNS}). */
    public static List<String> getPatterns(ItemStack stack) {
        List<String> out = new ArrayList<String>();
        if (stack == null || stack.getItem() == null || !stack.hasTagCompound()) {
            return out;
        }
        NBTTagCompound tag = stack.getTagCompound();
        if (tag == null || !tag.hasKey(TAG_PATTERNS)) {
            return out;
        }
        // TAG_PATTERNS holds a TAG_List (type 9) whose elements are TAG_String (type 8).
        NBTTagList list;
        try {
            list = tag.getTagList(TAG_PATTERNS, 8);
        } catch (Throwable t) {
            return out;
        }
        if (list == null) {
            return out;
        }
        int count = list.tagCount();
        for (int i = 0; i < count; i++) {
            if (out.size() >= MAX_PATTERNS) {
                break;
            }
            String s;
            try {
                s = list.getStringTagAt(i);
            } catch (Throwable t) {
                continue;
            }
            if (s == null || s.length() <= 0) {
                continue;
            }
            if (!out.contains(s)) {
                out.add(s);
            }
        }
        return out;
    }

    /** Overwrites the pattern list of the chip (truncated to {@link #MAX_PATTERNS}). */
    public static void setPatterns(ItemStack stack, List<String> patterns) {
        if (stack == null || stack.getItem() == null) {
            return;
        }
        NBTTagCompound tag = stack.getTagCompound();
        if (tag == null) {
            tag = new NBTTagCompound();
            stack.setTagCompound(tag);
        }
        if (patterns == null || patterns.isEmpty()) {
            tag.removeTag(TAG_PATTERNS);
            return;
        }
        NBTTagList list = new NBTTagList();
        List<String> seen = new ArrayList<String>();
        for (int i = 0; i < patterns.size(); i++) {
            String s = patterns.get(i);
            if (s == null || s.length() <= 0) {
                continue;
            }
            if (seen.contains(s)) {
                continue;
            }
            seen.add(s);
            list.appendTag(new NBTTagString(s));
            if (seen.size() >= MAX_PATTERNS) {
                break;
            }
        }
        if (list.tagCount() <= 0) {
            tag.removeTag(TAG_PATTERNS);
            return;
        }
        tag.setTag(TAG_PATTERNS, list);
    }

    /**
     * Bidirectional union between an arbitrary pattern list (e.g. a machine's)
     * and a chip. Both sides learn from each other, both are capped at
     * {@link #MAX_PATTERNS}. The chip's NBT is rewritten only when it changed.
     *
     * @return the number of newly added entries across both sides.
     */
    public static int merge(List<String> target, ItemStack chip) {
        if (target == null || chip == null || chip.getItem() == null) {
            return 0;
        }
        List<String> chipList = getPatterns(chip);
        int added = 0;

        // chip -> target
        for (int i = 0; i < chipList.size(); i++) {
            String s = chipList.get(i);
            if (s == null || s.length() <= 0) {
                continue;
            }
            if (target.contains(s)) {
                continue;
            }
            if (target.size() >= MAX_PATTERNS) {
                continue;
            }
            target.add(s);
            added++;
        }

        // target -> chip
        List<String> newChip = new ArrayList<String>(chipList);
        int chipAdded = 0;
        for (int i = 0; i < target.size(); i++) {
            String s = target.get(i);
            if (s == null || s.length() <= 0) {
                continue;
            }
            if (newChip.contains(s)) {
                continue;
            }
            if (newChip.size() >= MAX_PATTERNS) {
                continue;
            }
            newChip.add(s);
            chipAdded++;
        }
        if (chipAdded > 0) {
            setPatterns(chip, newChip);
        }

        return added + chipAdded;
    }

    // ------------------------------------------------------------------
    // Tooltip
    // ------------------------------------------------------------------

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        if (list == null) {
            return;
        }
        List<String> patterns = getPatterns(stack);
        list.add(Lang.tr("sc.repchip.count", Integer.valueOf(patterns.size()), Integer.valueOf(MAX_PATTERNS)));

        int shown = 0;
        for (int i = 0; i < patterns.size() && shown < 4; i++) {
            String k = patterns.get(i);
            String name = k;
            ItemStack proto = ReplicatorCatalogSC.stackFromKey(k);
            if (proto != null && proto.getItem() != null) {
                try {
                    name = proto.getDisplayName();
                } catch (Throwable t) {
                    name = k;
                }
            }
            list.add(EnumChatFormatting.GRAY + " - " + name);
            shown++;
        }
        if (patterns.size() > shown) {
            list.add(EnumChatFormatting.DARK_GRAY + " - +" + (patterns.size() - shown));
        }

        list.add(Lang.tr("sc.repchip.tip"));
    }
}
