package com.sc.conduit;

import com.sc.item.ItemFluidFilterSC;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidContainerRegistry;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidContainerItem;

/**
 * Fluid filter settings (2026-12-02), kept in the filter item's NBT like the item filter's: up to
 * SLOTS fluids by their registry name (gases are fluids too) and the blacklist switch. An empty
 * whitelist lets nothing through, an empty blacklist everything; a connector with no filter lets
 * everything through. Fluids are set from the list of every registered fluid or from a bucket /
 * cell / tank holding one.
 */
public final class FluidFilterSC {

    public static final int SLOTS = 5;
    public static final String BLACKLIST = ItemFilterSC.BLACKLIST;
    private static final String LIST = "Fluids", NAME = "Name";

    private FluidFilterSC() {
    }

    public static boolean isFilter(ItemStack stack) {
        return stack != null && stack.getItem() instanceof ItemFluidFilterSC;
    }

    public static boolean flag(ItemStack filter, String key) {
        return ItemFilterSC.flag(filter, key);
    }

    public static void setFlag(ItemStack filter, String key, boolean value) {
        ItemFilterSC.setFlag(filter, key, value);
    }

    /** The filter's fluid names by slot (null = empty); names no longer registered are kept but match nothing new. */
    public static String[] names(ItemStack filter) {
        String[] out = new String[SLOTS];
        if (filter == null || !filter.hasTagCompound()) {
            return out;
        }
        NBTTagList list = filter.getTagCompound().getTagList(LIST, 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound e = list.getCompoundTagAt(i);
            int slot = e.getInteger("Slot");
            String name = e.getString(NAME);
            if (slot >= 0 && slot < SLOTS && !name.isEmpty()) {
                out[slot] = name;
            }
        }
        return out;
    }

    private static void write(ItemStack filter, String[] all) {
        NBTTagList list = new NBTTagList();
        for (int i = 0; i < all.length; i++) {
            if (all[i] != null) {
                NBTTagCompound e = new NBTTagCompound();
                e.setInteger("Slot", i);
                e.setString(NAME, all[i]);
                list.appendTag(e);
            }
        }
        if (!filter.hasTagCompound()) {
            filter.setTagCompound(new NBTTagCompound());
        }
        filter.getTagCompound().setTag(LIST, list);
    }

    /** Puts a registered fluid into a slot (null clears it); a fluid already in another slot moves here. */
    public static void setEntry(ItemStack filter, int slot, String name) {
        if (slot < 0 || slot >= SLOTS || (name != null && !FluidRegistry.isFluidRegistered(name))) {
            return;
        }
        String[] all = names(filter);
        for (int i = 0; i < SLOTS; i++) {
            if (name != null && name.equals(all[i])) {
                all[i] = null;
            }
        }
        all[slot] = name;
        write(filter, all);
    }

    /**
     * The list's click: a fluid already in the filter comes out of it, another goes into the first
     * empty slot. @return false if the filter is full (or the name isn't a registered fluid)
     */
    public static boolean toggle(ItemStack filter, String name) {
        if (name == null || !FluidRegistry.isFluidRegistered(name)) {
            return false;
        }
        String[] all = names(filter);
        for (int i = 0; i < SLOTS; i++) {
            if (name.equals(all[i])) {
                all[i] = null;
                write(filter, all);
                return true;
            }
        }
        for (int i = 0; i < SLOTS; i++) {
            if (all[i] == null) {
                all[i] = name;
                write(filter, all);
                return true;
            }
        }
        return false;
    }

    public static boolean contains(ItemStack filter, String name) {
        for (String n : names(filter)) {
            if (n != null && n.equals(name)) {
                return true;
            }
        }
        return false;
    }

    /** Whether `fluid` gets past this filter (no filter at all, or no fluid: yes). */
    public static boolean passes(ItemStack filter, Fluid fluid) {
        if (!isFilter(filter) || fluid == null) {
            return true;
        }
        boolean black = flag(filter, BLACKLIST);
        return contains(filter, fluid.getName()) != black;
    }

    /** A fluid's name as players see it (the registry name for one no longer registered). */
    public static String displayName(String name) {
        Fluid f = name == null ? null : FluidRegistry.getFluid(name);
        if (f == null) {
            return String.valueOf(name);
        }
        try {
            return new FluidStack(f, FluidContainerRegistry.BUCKET_VOLUME).getLocalizedName();
        } catch (RuntimeException e) {
            return name;
        }
    }

    /** The mod a player looks for a fluid in: ours for every fluid it makes or uses, though another mod may have registered it first. */
    public static String modName(Fluid f) {
        cpw.mods.fml.common.ModContainer own = com.sc.init.ModFluids.isOurs(f)
                ? cpw.mods.fml.common.Loader.instance().getIndexedModList().get(com.sc.Reference.MODID) : null;
        return own == null ? ownerName(f) : own.getName();
    }

    /** The name of the mod that registered a fluid ("Minecraft" for water and lava), or "?". */
    public static String ownerName(Fluid f) {
        String id = null;
        try {
            String full = f == null ? null : FluidRegistry.getDefaultFluidName(f);
            id = full == null || full.indexOf(':') < 0 ? null : full.substring(0, full.indexOf(':'));
            if (id == null) {
                return "?";
            }
            if ("minecraft".equals(id)) {
                return "Minecraft";
            }
            cpw.mods.fml.common.ModContainer mod = cpw.mods.fml.common.Loader.instance().getIndexedModList().get(id);
            return mod == null ? id : mod.getName();
        } catch (RuntimeException e) {
            return id == null ? "?" : id;
        }
    }

    /** The fluid held by a container item - a bucket, a cell, a portable tank - or null. */
    public static Fluid fluidIn(ItemStack container) {
        if (container == null || container.getItem() == null) {
            return null;
        }
        FluidStack f = null;
        try {
            if (container.getItem() instanceof IFluidContainerItem) {
                f = ((IFluidContainerItem) container.getItem()).getFluid(container);
            }
            if (f == null && container.getItem() instanceof com.sc.block.ItemBlockTankSC) {
                f = com.sc.block.ItemBlockTankSC.contents(container);
            }
            if (f == null) {
                f = FluidContainerRegistry.getFluidForFilledItem(container);
            }
        } catch (RuntimeException e) {
            return null;                    // another mod's container that doesn't like being asked
        }
        return f == null || f.amount <= 0 ? null : f.getFluid();
    }
}
