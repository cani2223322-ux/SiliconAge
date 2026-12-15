package com.sc.item;

import java.util.List;

import com.sc.Reference;
import com.sc.init.ModCreativeTab;
import com.sc.machine.ExoOreTableSC;
import com.sc.manual.Lang;
import com.sc.util.OreEntry;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

/**
 * An ore lens for the Exo Drilling Rig, one metadata per mod ore (OreEntry), tinted in the ore's colour.
 * Other mods' ores share one metadata (ExoOreTableSC.LENS_FOREIGN): the ore they belong to is the
 * {@link #TAG_FOREIGN} string in the lens' NBT ("modid:item@meta"), and only a Deep Scan module
 * makes the rig look at them at all.
 */
public class ItemOreLensSC extends Item {

    /** The NBT tag of a foreign ore lens: ExoOreTableSC.key(ore). */
    public static final String TAG_FOREIGN = "ForeignOre";

    public ItemOreLensSC() {
        setHasSubtypes(true);
        setMaxDamage(0);
        setCreativeTab(ModCreativeTab.TAB);
        setUnlocalizedName(Reference.ASSETS + ".oreLens");
        setTextureName(Reference.ASSETS + ":oreLens");
    }

    /** The ore key a foreign lens carries, or null for any other lens (or an empty tag). */
    public static String foreignKey(ItemStack s) {
        if (s == null || !s.hasTagCompound()) {
            return null;
        }
        NBTTagCompound tag = s.getTagCompound();
        if (!tag.hasKey(TAG_FOREIGN)) {
            return null;
        }
        String key = tag.getString(TAG_FOREIGN);
        return key == null || key.length() == 0 ? null : key;
    }

    /** Is this another mod's ore lens (the foreign metadata with an ore key in its NBT)? */
    public static boolean isForeign(ItemStack s) {
        return s != null && s.getItem() instanceof ItemOreLensSC && s.getItemDamage() == ExoOreTableSC.LENS_FOREIGN
                && foreignKey(s) != null;
    }

    /** A lens of another mod's ore: the foreign metadata, the ore itself in its NBT. */
    public static ItemStack ofForeign(ItemStack ore) {
        ItemStack s = new ItemStack(com.sc.init.ModItems.oreLens, 1, ExoOreTableSC.LENS_FOREIGN);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString(TAG_FOREIGN, ExoOreTableSC.key(ore));
        s.setTagCompound(tag);
        return s;
    }

    /** The ore block a lens stands for: its own metadata, a foreign lens' NBT ore, or null. */
    public static ItemStack oreStackOf(ItemStack stack) {
        if (isForeign(stack)) {
            return ExoOreTableSC.stackFromKey(foreignKey(stack));
        }
        int meta = oreOf(stack);
        if (meta == ExoOreTableSC.LENS_LIMESTONE) {
            return new ItemStack(com.sc.init.ModBlocks.limestoneSC);
        }
        return new ItemStack(com.sc.init.ModBlocks.oreSC, 1, meta);
    }

    /** The OreEntry metadata a lens boosts, 0 for a foreign lens (its ore is in the NBT). */
    public static int oreOf(ItemStack s) {
        if (isForeign(s)) {
            return -1;
        }
        return Math.max(0, Math.min(ExoOreTableSC.LENS_LIMESTONE, s.getItemDamage()));
    }

    @Override
    public String getItemStackDisplayName(ItemStack stack) {
        if (isForeign(stack)) {
            ItemStack ore = ExoOreTableSC.stackFromKey(foreignKey(stack));
            String name = ore != null ? ore.getDisplayName() : foreignKey(stack);
            return Lang.tr("item.siliconage.oreLens.name", name);
        }
        int meta = oreOf(stack);
        String ore = meta == ExoOreTableSC.LENS_LIMESTONE
                ? new ItemStack(com.sc.init.ModBlocks.limestoneSC).getDisplayName()
                : new ItemStack(com.sc.init.ModBlocks.oreSC, 1, meta).getDisplayName();
        return Lang.tr("item.siliconage.oreLens.name", ore);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public int getColorFromItemStack(ItemStack stack, int pass) {
        if (isForeign(stack)) {
            return ExoOreTableSC.foreignLensColor(foreignKey(stack));
        }
        return ExoOreTableSC.LENS_COLORS[oreOf(stack)];
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        com.sc.util.TooltipSC.more(list, null, Lang.tr("sc.orelens.tooltip", ExoOreTableSC.LENS_BOOST + 1));
        if (isForeign(stack)) {
            list.add("§e" + Lang.tr("sc.orelens.tooltip.deepscan"));
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void getSubItems(Item item, CreativeTabs tab, List list) {
        for (OreEntry o : OreEntry.values()) {
            list.add(new ItemStack(item, 1, o.meta()));
        }
        list.add(new ItemStack(item, 1, ExoOreTableSC.LENS_LIMESTONE));
        for (ExoOreTableSC.Entry e : ExoOreTableSC.foreign()) {
            if (e.foreignKey != null) {
                list.add(ofForeign(e.ore));
            }
        }
    }
}
