package com.sc.compat;

import com.sc.init.ModItems;
import com.sc.machine.MachineRecipe;
import com.sc.machine.MachineType;
import com.sc.machine.RecipeRegistry;
import com.sc.util.SiliconMaterial;

import cpw.mods.fml.common.FMLLog;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.registry.GameRegistry;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;

/**
 * Applied Energistics 2 (rv3, 2026-12-02): our machines take its quartz. The Crusher grinds certus quartz (plain, charged,
 * purified) to certus dust, nether quartz (and AE2's purified one) to nether quartz dust, fluix (and purified) to fluix
 * dust - what AE2's grindstone does - and two nether quartz dusts to a silica sand (the old "2 nether quartz -> 1 silica
 * sand" is not registered with AE2: with a stack of quartz it always outranked the dust). And sand -> silicon, as Ender
 * IO's SAG mill (sand -> its silicon, 50 %): 2 sand -> 1 silicon, the same on average but steady - AE2's silicon, else the
 * first itemSilicon of another mod (Ender IO's); AE2's inscriber takes any itemSilicon for its silicon print. AE2's material
 * item by name (AE2 rv3: "item.ItemMultiMaterial", MaterialType's metas); the inputs match their ore names too
 * (crystalCertusQuartz...). From SCMod.postInit - every mod's items are there.
 */
public final class Ae2CompatSC {

    public static final String MODID = "appliedenergistics2";
    private static final String MATERIAL = "item.ItemMultiMaterial";
    /** AE2 rv3's MaterialType metas. */
    static final int CERTUS = 0, CERTUS_CHARGED = 1, CERTUS_DUST = 2, NETHER_DUST = 3, SILICON = 5, FLUIX = 7, FLUIX_DUST = 8,
            PURE_CERTUS = 10, PURE_NETHER = 11, PURE_FLUIX = 12;
    private static final int CRUSHER_TICKS = 200;
    /** Sand a silicon (Ender IO's SAG mill: one sand, 50 %). */
    public static final int SAND_PER_SILICON = 2;

    private static int added;

    private Ae2CompatSC() {
    }

    public static boolean present() {
        return Loader.isModLoaded(MODID);
    }

    /**
     * AE2's material of that meta, or null: no AE2, another build names it otherwise, or this material is off in the pack
     * (AE2 sets up only the materials it uses - its silicon, for one, may be left to another mod's itemSilicon: then it is
     * "This Item Is Disabled.").
     */
    public static ItemStack material(int meta, int count) {
        Item item = GameRegistry.findItem(MODID, MATERIAL);
        if (item == null) {
            return null;
        }
        ItemStack s = new ItemStack(item, count, meta);
        return s.getUnlocalizedName().endsWith(".InvalidType") ? null : s;
    }

    /** How many recipes postInit added (the self-test's). */
    public static int added() {
        return added;
    }

    /**
     * The silicon the Crusher makes of sand: an itemSilicon of the ore dictionary - AE2's if it has one there, else the first
     * (Ender IO's: in the players' pack AE2 leaves its own silicon off); null - none in the pack.
     */
    public static ItemStack silicon() {
        ItemStack ae2 = present() ? material(SILICON, 1) : null;
        for (ItemStack s : OreDictionary.getOres("itemSilicon")) {
            if (ae2 != null && s != null && s.getItem() == ae2.getItem() && s.getItemDamage() == SILICON) {
                return ae2;
            }
        }
        for (ItemStack s : OreDictionary.getOres("itemSilicon")) {
            if (s != null && s.getItem() != null) {
                ItemStack one = s.copy();
                one.stackSize = 1;
                if (one.getItemDamage() == OreDictionary.WILDCARD_VALUE) {
                    one.setItemDamage(0);
                }
                return one;
            }
        }
        return null;
    }

    public static void postInit() {
        ItemStack silicon = silicon();
        if (silicon != null) {
            crush(new ItemStack(Blocks.sand, SAND_PER_SILICON, OreDictionary.WILDCARD_VALUE), silicon);
        }
        if (!present()) {
            if (silicon != null) {
                FMLLog.info("[Silicon Age] sand -> %s in the Crusher", silicon.getDisplayName());
            }
            return;
        }
        if (material(CERTUS, 1) == null) {
            FMLLog.warning("[Silicon Age] AE2 is here but its %s:%s is not - no AE2 recipes", MODID, MATERIAL);
            return;
        }
        crush(material(CERTUS, 1), material(CERTUS_DUST, 1));
        crush(material(CERTUS_CHARGED, 1), material(CERTUS_DUST, 1));
        crush(material(PURE_CERTUS, 1), material(CERTUS_DUST, 1));
        if (material(NETHER_DUST, 1) != null) {
            crush(new ItemStack(Items.quartz), material(NETHER_DUST, 1));
        } else {                                        // AE2 without its nether quartz dust: the old way to the sand
            crush(new ItemStack(Items.quartz, 2), ModItems.siliconMaterial.stackOf(SiliconMaterial.SILICA_SAND));
        }
        crush(material(PURE_NETHER, 1), material(NETHER_DUST, 1));
        crush(material(FLUIX, 1), material(FLUIX_DUST, 1));
        crush(material(PURE_FLUIX, 1), material(FLUIX_DUST, 1));
        // SiO2 all the same: two nether quartz dusts make a silica sand, as two nether quartz did before
        crush(material(NETHER_DUST, 2), ModItems.siliconMaterial.stackOf(SiliconMaterial.SILICA_SAND));
        FMLLog.info("[Silicon Age] Applied Energistics 2: %d Crusher recipes - quartz, fluix, sand -> silicon", added);
    }

    /** One Crusher recipe - none when AE2 left either side off in this pack. */
    private static void crush(ItemStack in, ItemStack out) {
        if (in == null || out == null) {
            return;
        }
        RecipeRegistry.register(new MachineRecipe(MachineType.CRUSHER, new ItemStack[]{in}, null, null,
                new ItemStack[]{out}, null, null, CRUSHER_TICKS, 0f));
        added++;
    }
}
