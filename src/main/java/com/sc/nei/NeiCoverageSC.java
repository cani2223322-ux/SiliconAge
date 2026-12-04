package com.sc.nei;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import codechicken.nei.recipe.GuiCraftingRecipe;
import codechicken.nei.recipe.ICraftingHandler;
import cpw.mods.fml.common.registry.GameRegistry;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;

/**
 * Developer check (PackCheckSC, -Dsc.packcheck): every item of this mod as the creative tabs list it, and how many
 * recipes NEI's own handlers show for it ("item" lookups, as the R key asks). Items with none are listed, with any
 * crafting-table recipe NEI doesn't draw (a custom IRecipe class); those hidden in NEI on purpose (the technical
 * blocks, the settlements' core, showcases (Ф3: both blocks), dock, trim and brick; Ф4's vents, the camp's safe and the
 * puncture pillar's core - NEISiliconAgeConfig.hideWildBlocks) are listed apart - not a gap. Ф3's ruin blocks (no tab; Ф4's
 * metas 4..6 among them) are taken meta by meta as NEI lists them; Ф4's wild and camp blocks (no tab either) come through their
 * getSubBlocks for a null tab, every meta - each shown one has its «Как получить» page. Ф5's arena blocks (no tab, every meta
 * taken) are hidden on purpose, with pages all the same; its items (the relics 3..4, the Coordinator, the journals, the schemes, the
 * Module, the Record), the Burnt Coil, the ПЭ-1М trophy and the boss's egg each have a page (ObtainHandlerSC.finalePage and the
 * older branches) or a recipe - none is a gap. Ф6's Great Ring core (embassyRingSC, no tab: its one stack comes through
 * getSubBlocks) is hidden on purpose with its page, the showcase metas 7..9 with the rest of showcase2SC; the Embassy Direction
 * Finder has its recipe and a page (ObtainHandlerSC.embassyPage) - none is a gap. «Лётное поле посольства» (docs/plan-embassy-airfield-
 * core.md §2.4): the airfield's surface (embassyAirfieldSC, no tab) and the showcase metas 10..13 are taken meta by meta
 * (NEISiliconAgeConfig.airfieldStacks) - hidden on purpose, each with its page. Client only, NEI loaded.
 */
public final class NeiCoverageSC {

    private NeiCoverageSC() {
    }

    public static int handlers() {
        return GuiCraftingRecipe.craftinghandlers.size();
    }

    public static List<String> run() {
        List<ItemStack> stacks = new ArrayList<ItemStack>();
        Set<String> seen = new HashSet<String>();
        for (Object o : Item.itemRegistry) {
            Item item = (Item) o;
            GameRegistry.UniqueIdentifier id = GameRegistry.findUniqueIdentifierFor(item);
            if (id == null || !"SiliconAge".equals(id.modId)) {
                continue;
            }
            List<ItemStack> subs = new ArrayList<ItemStack>();
            CreativeTabs[] tabs = item.getCreativeTabs();
            for (CreativeTabs t : tabs == null ? new CreativeTabs[]{null} : tabs) {
                try {
                    item.getSubItems(item, t, subs);
                } catch (Throwable e) {
                    // listed below as it is
                }
            }
            if (subs.isEmpty()) {
                subs.add(new ItemStack(item));
            }
            if (com.sc.ruin.RuinBlocksSC.ruin != null && item == Item.getItemFromBlock(com.sc.ruin.RuinBlocksSC.ruin)) {
                subs.addAll(NEISiliconAgeConfig.ruinStacks());      // Ф3: in no tab, every meta listed in NEI (and checked here)
            }
            for (net.minecraft.block.Block b : NEISiliconAgeConfig.wildBlocks()) {
                if (item == Item.getItemFromBlock(b)) {
                    subs.addAll(NEISiliconAgeConfig.wildStacks(b)); // Ф4: the same for the wild and camp blocks
                }
            }
            if (com.sc.arena.ArenaBlocksSC.arena != null && item == Item.getItemFromBlock(com.sc.arena.ArenaBlocksSC.arena)) {
                subs.addAll(NEISiliconAgeConfig.arenaStacks());     // Ф5: in no tab, every meta (hidden, each with its page)
            }
            for (ItemStack a : NEISiliconAgeConfig.airfieldStacks()) {
                if (a.getItem() == item) {
                    subs.add(a);                                    // «Лётное поле»: every surface meta and the showcase's 10..13 (hidden, pages)
                }
            }
            for (ItemStack s : subs) {
                if (s != null && s.getItem() != null && seen.add(Item.itemRegistry.getNameForObject(s.getItem()) + ":" + s.getItemDamage())) {
                    stacks.add(s);
                }
            }
        }
        List<String> out = new ArrayList<String>();
        List<String> missing = new ArrayList<String>(), hiddenOnes = new ArrayList<String>();
        for (ItemStack s : stacks) {
            int n = 0;
            for (ICraftingHandler h : new ArrayList<ICraftingHandler>(GuiCraftingRecipe.craftinghandlers)) {
                try {
                    ICraftingHandler hh = h.getRecipeHandler("item", s);
                    n += hh == null ? 0 : hh.numRecipes();
                } catch (Throwable e) {
                    // a handler that can't take it
                }
            }
            if (n == 0) {
                // hidden on purpose (technical blocks, the settlements' own - the core, showcases, dock, trim, brick): listed apart, not as a gap
                (codechicken.nei.api.ItemInfo.isHidden(s) ? hiddenOnes : missing).add(line(s) + hiddenRecipes(s));
            }
        }
        out.add("# items " + stacks.size() + ", NEI handlers " + GuiCraftingRecipe.craftinghandlers.size() + ", without a recipe in NEI " + missing.size());
        out.addAll(missing);
        out.add("# hidden in NEI on purpose, no page needed: " + hiddenOnes.size());
        for (String h : hiddenOnes) {
            out.add("(hidden in NEI) " + h);
        }
        int pages = 0;
        for (ItemStack s : stacks) {
            int over = ObtainHandlerSC.overflow(s);
            if (over != -999) {
                pages++;
                if (over > 0) {
                    out.add("PAGE TEXT TOO LONG by " + over + " px: " + line(s));
                }
            }
        }
        out.add("# «How to get» pages: " + pages);
        return out;
    }

    /** Every fluid a machine makes or takes: a click on its tank must find the machines that make it. */
    public static List<String> fluids() {
        Set<String> made = new java.util.TreeSet<String>(), all = new java.util.TreeSet<String>();
        for (com.sc.machine.MachineType t : com.sc.machine.MachineType.values()) {
            for (com.sc.machine.MachineRecipe r : com.sc.machine.RecipeRegistry.recipesFor(t)) {
                net.minecraftforge.fluids.FluidStack[] f = {r.fluidOutputA, r.fluidOutputB, r.fluidInputA, r.fluidInputB};
                for (int i = 0; i < 4; i++) {
                    if (f[i] != null) {
                        all.add(f[i].getFluid().getName());
                        if (i < 2) {
                            made.add(f[i].getFluid().getName());
                        }
                    }
                }
            }
        }
        List<String> out = new ArrayList<String>();
        out.add("# fluids " + all.size() + ", drops " + com.sc.item.ItemFluidDropSC.names().size());
        for (String n : all) {
            ItemStack s = com.sc.item.ItemFluidDropSC.stackOf(net.minecraftforge.fluids.FluidRegistry.getFluid(n));
            String pages = "";
            int found = 0;
            for (ICraftingHandler h : new ArrayList<ICraftingHandler>(GuiCraftingRecipe.craftinghandlers)) {
                try {
                    ICraftingHandler hh = s == null ? null : h.getRecipeHandler("item", s);
                    if (hh != null && hh.numRecipes() > 0) {
                        found += hh.numRecipes();
                        pages += " " + hh.getRecipeName() + " " + hh.numRecipes();
                    }
                } catch (Throwable e) {
                    pages += " " + h.getClass().getSimpleName() + ": " + e;
                }
            }
            out.add((s == null ? "NO DROP " : found == 0 && made.contains(n) ? "NO RECIPE " : "") + n + (made.contains(n) ? " (made)" : "") + pages);
        }
        out.add("# a titanium ingot ground to SiliconAge:dustSC:5 would make titanium out of nothing (it gives two ingots; other dusts don't "
                + "fit the Chem Reactor - OreRecipes.CONCENTRATE)");
        for (ItemStack dust : net.minecraftforge.oredict.OreDictionary.getOres("dustTitanium")) {
            for (ICraftingHandler h : new ArrayList<ICraftingHandler>(GuiCraftingRecipe.craftinghandlers)) {
                try {
                    ICraftingHandler hh = h.getRecipeHandler("item", dust);
                    for (int i = 0; hh != null && i < hh.numRecipes(); i++) {
                        String in = "";
                        for (codechicken.nei.PositionedStack ps : hh.getIngredientStacks(i)) {
                            in += " " + line(ps.items[0]) + " x" + ps.items[0].stackSize;
                        }
                        out.add(line(dust) + ": " + hh.getRecipeName() + " -" + in);
                    }
                } catch (Throwable e) {
                    out.add(line(dust) + ": " + h.getClass().getName() + " " + e);
                }
            }
        }
        out.add("# every registered fluid, as the Fluid Filter names it");
        for (net.minecraftforge.fluids.Fluid f : net.minecraftforge.fluids.FluidRegistry.getRegisteredFluids().values()) {
            out.add(f.getName() + " | " + com.sc.conduit.FluidFilterSC.displayName(f.getName()) + " | " + com.sc.conduit.FluidFilterSC.modName(f)
                    + " | " + f.getUnlocalizedName() + " | " + f.getClass().getName());
        }
        return out;
    }

    private static String line(ItemStack s) {
        String name;
        try {
            name = s.getDisplayName();
        } catch (Throwable e) {
            name = "?";
        }
        return name + " {" + Item.itemRegistry.getNameForObject(s.getItem()) + ":" + s.getItemDamage() + "}";
    }

    /** Crafting-table recipes for it that NEI's handlers don't show (their classes). */
    private static String hiddenRecipes(ItemStack s) {
        Set<String> classes = new HashSet<String>();
        for (Object o : CraftingManager.getInstance().getRecipeList()) {
            IRecipe r = (IRecipe) o;
            ItemStack out = r.getRecipeOutput();
            if (out != null && out.getItem() == s.getItem() && (out.getItemDamage() == s.getItemDamage() || !s.getHasSubtypes())) {
                classes.add(r.getClass().getName());
            }
        }
        return classes.isEmpty() ? "" : "  - crafting recipe(s) NEI doesn't draw: " + classes;
    }
}
