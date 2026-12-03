package com.sc.debug;

import com.sc.compat.Ae2CompatSC;
import com.sc.init.ModItems;
import com.sc.machine.MachineRecipe;
import com.sc.machine.MachineType;
import com.sc.machine.RecipeRegistry;
import com.sc.util.SiliconMaterial;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

/**
 * The AE2 / silicon recipes of compat.Ae2CompatSC (2026-12-02), from SCMod.postInit with -Dsc.selftest - SelfTestSC runs in
 * preInit, before another mod's items may be there. Prints [SC-TEST] lines and its own "AE2 SUMMARY".
 */
public final class SelfTestAe2SC {

    private SelfTestAe2SC() {
    }

    private static int passed, failed;

    private static void check(boolean ok, String what) {
        System.out.println("[SC-TEST] " + (ok ? "PASS " : "FAIL ") + what);
        if (ok) {
            passed++;
        } else {
            failed++;
        }
    }

    private static boolean gives(ItemStack in, ItemStack want) {
        MachineRecipe r = RecipeRegistry.findMatch(MachineType.CRUSHER, new ItemStack[]{in}, null, null);
        return r != null && want != null && r.outputs.length > 0 && r.outputs[0].isItemEqual(want) && r.outputs[0].stackSize == want.stackSize;
    }

    /** Every mod loaded: the sand's silicon is a real item by now (AE2 sets its materials up after our postInit). */
    public static void loadComplete() {
        ItemStack silicon = Ae2CompatSC.silicon();
        if (silicon == null) {
            return;
        }
        MachineRecipe r = RecipeRegistry.findMatch(MachineType.CRUSHER, new ItemStack[]{new ItemStack(Blocks.sand, 2)}, null, null);
        String name = r == null ? "none" : r.outputs[0].getUnlocalizedName();
        boolean ok = r != null && !name.contains("InvalidType") && net.minecraftforge.oredict.OreDictionary.getOreIDs(r.outputs[0]).length > 0;
        System.out.println("[SC-TEST] " + (ok ? "PASS" : "FAIL") + " silicon at load complete: the Crusher's sand gives " + name
                + " (" + (r == null ? "" : r.outputs[0].getDisplayName()) + "), in the ore dictionary");
        com.sc.settle.trade.TradeOfferSC certus = com.sc.settle.trade.TradeTableSC.byKey("qmCrystalCertusQuartz");
        boolean trade = certus != null && certus == com.sc.settle.trade.TradeTableSC.byKey("qmCrystalCertusQuartz")
                && com.sc.settle.trade.TradeTableSC.byKey("qmCrystalFluix") != null && com.sc.settle.trade.TradeTableSC.byKey("qmIngotThaumium") == null;
        System.out.println("[SC-TEST] " + (trade ? "PASS" : "FAIL") + " the Quartermaster buys AE2's crystals at load complete (and no thaumium), the table kept");
        ok &= trade;
        System.out.println("[SC-TEST] AE2 LOADCOMPLETE " + (ok ? "ok" : "fail"));
    }

    public static void run() {
        ItemStack silicon = Ae2CompatSC.silicon();
        if (silicon != null) {
            check(gives(new ItemStack(Blocks.sand, 2), silicon) && gives(new ItemStack(Blocks.sand, 64, 1), silicon)
                            && RecipeRegistry.findMatch(MachineType.CRUSHER, new ItemStack[]{new ItemStack(Blocks.sand, 1)}, null, null) == null,
                    "silicon: 2 sand (red too) -> 1 " + silicon.getDisplayName() + " in the Crusher, 1 sand - nothing");
        } else {
            check(RecipeRegistry.findMatch(MachineType.CRUSHER, new ItemStack[]{new ItemStack(Blocks.sand, 2)}, null, null) == null,
                    "silicon: no itemSilicon in the pack - sand isn't crushed");
        }
        if (Ae2CompatSC.present()) {
            ItemStack certusDust = Ae2CompatSC.material(2, 1), netherDust = Ae2CompatSC.material(3, 1), fluixDust = Ae2CompatSC.material(8, 1);
            check(gives(Ae2CompatSC.material(0, 1), certusDust) && gives(Ae2CompatSC.material(1, 1), certusDust)
                            && gives(Ae2CompatSC.material(10, 1), certusDust),
                    "AE2: certus quartz (plain, charged, purified) -> certus quartz dust");
            check(gives(new ItemStack(Items.quartz, 1), netherDust) && gives(new ItemStack(Items.quartz, 64), netherDust)
                            && gives(Ae2CompatSC.material(11, 1), netherDust),
                    "AE2: nether quartz (a stack too, no silica sand straight away) -> nether quartz dust");
            check(gives(Ae2CompatSC.material(7, 1), fluixDust) && gives(Ae2CompatSC.material(12, 1), fluixDust),
                    "AE2: fluix -> fluix dust");
            check(gives(Ae2CompatSC.material(3, 2), ModItems.siliconMaterial.stackOf(SiliconMaterial.SILICA_SAND)),
                    "AE2: 2 nether quartz dusts -> silica sand");
            boolean inDict = false;
            for (ItemStack o : net.minecraftforge.oredict.OreDictionary.getOres("itemSilicon")) {
                inDict |= silicon != null && o.getItem() == silicon.getItem() && o.getItemDamage() == silicon.getItemDamage();
            }
            check(inDict, "AE2: the sand's silicon is an itemSilicon (what the inscriber's silicon print takes)");
        }
        System.out.println("[SC-TEST] AE2 SUMMARY passed=" + passed + " failed=" + failed + " (" + Ae2CompatSC.added() + " recipes)");
    }
}
