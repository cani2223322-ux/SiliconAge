package com.sc.item;

import com.sc.energy.Tier;

import net.minecraft.item.ItemStack;

/**
 * Charging any electric item from a source of a given tier - what a portable battery's modes
 * use: the mod's suits, blades, drills, weapons and wrenches (only up to the source's tier, as
 * a storage would), and with IC2 its electric items (IC2 checks the tier itself).
 */
public final class ItemChargeSC {

    private ItemChargeSC() {
    }

    /** @return EU taken, at most `max` */
    public static int charge(ItemStack s, int max, Tier tier) {
        if (s == null || max <= 0) {
            return 0;
        }
        if (s.getItem() instanceof ItemArmorSC) {
            return ((ItemArmorSC) s.getItem()).getSuit().chargeTier.ordinal() <= tier.ordinal() ? ItemArmorSC.charge(s, max) : 0;
        }
        if (s.getItem() instanceof ItemBladeSC) {
            return ItemBladeSC.typeOf(s).chargeTier.ordinal() <= tier.ordinal() ? ItemBladeSC.charge(s, max) : 0;
        }
        if (s.getItem() instanceof ItemDrillSC) {
            return ItemDrillSC.typeOf(s).chargeTier.ordinal() <= tier.ordinal() ? ItemDrillSC.charge(s, max) : 0;
        }
        if (s.getItem() instanceof ItemSawSC) {
            return ItemSawSC.typeOf(s).chargeTier.ordinal() <= tier.ordinal() ? ItemSawSC.charge(s, max) : 0;
        }
        if (s.getItem() instanceof ItemWeaponSC) {
            ItemWeaponSC w = (ItemWeaponSC) s.getItem();
            return w.getType().tier.ordinal() <= tier.ordinal() ? ItemWeaponSC.charge(s, w.getType(), max) : 0;
        }
        if (com.sc.emp.ItemEmpGunSC.isGun(s)) {
            return com.sc.emp.EmpMathSC.CHARGE_TIER.ordinal() <= tier.ordinal() ? com.sc.emp.ItemEmpGunSC.charge(s, max) : 0;
        }
        if (ItemWrenchSC.isElectric(s)) {
            return ItemWrenchSC.tierOf(s).chargeTier.ordinal() <= tier.ordinal() ? ItemWrenchSC.charge(s, max) : 0;
        }
        if (ItemBridgeRemoteSC.isRemote(s)) {
            return ItemBridgeRemoteSC.tierOf(s).ordinal() <= tier.ordinal() ? ItemBridgeRemoteSC.charge(s, max) : 0;
        }
        if (cpw.mods.fml.common.Loader.isModLoaded(com.sc.Reference.IC2_MODID)) {
            return Ic2.charge(s, max, tier.toIc2Tier());
        }
        return 0;
    }

    /**
     * ЭН-9 (audit 2026-10-20): the lowest source tier that charges `s` - what charge() checks: a suit's / blade's / drill's
     * charge tier, a weapon's tier, the ПЭ-1's, a wrench's, a bridge remote's; with IC2 its electric item's tier. Null - not
     * something charge() knows.
     */
    public static Tier requiredTier(ItemStack s) {
        if (s == null || s.getItem() == null) {
            return null;
        }
        if (s.getItem() instanceof ItemArmorSC) {
            return ((ItemArmorSC) s.getItem()).getSuit().chargeTier;
        }
        if (s.getItem() instanceof ItemBladeSC) {
            return ItemBladeSC.typeOf(s).chargeTier;
        }
        if (s.getItem() instanceof ItemDrillSC) {
            return ItemDrillSC.typeOf(s).chargeTier;
        }
        if (s.getItem() instanceof ItemSawSC) {
            return ItemSawSC.typeOf(s).chargeTier;
        }
        if (s.getItem() instanceof ItemWeaponSC) {
            return ((ItemWeaponSC) s.getItem()).getType().tier;
        }
        if (com.sc.emp.ItemEmpGunSC.isGun(s)) {
            return com.sc.emp.EmpMathSC.CHARGE_TIER;
        }
        if (ItemWrenchSC.isElectric(s)) {
            return ItemWrenchSC.tierOf(s).chargeTier;
        }
        if (ItemBridgeRemoteSC.isRemote(s)) {
            return ItemBridgeRemoteSC.tierOf(s);
        }
        if (cpw.mods.fml.common.Loader.isModLoaded(com.sc.Reference.IC2_MODID)) {
            return Ic2.tier(s);
        }
        return null;
    }

    /** Something that gives energy away: our battery, or (with IC2) its batteries and crystals. */
    public static boolean isBattery(ItemStack s) {
        if (ItemBatterySC.isBattery(s)) {
            return true;
        }
        return s != null && cpw.mods.fml.common.Loader.isModLoaded(com.sc.Reference.IC2_MODID) && Ic2.isBattery(s);
    }

    /** Kept apart so IC2's API is only loaded when IC2 is. */
    private static final class Ic2 {
        static int charge(ItemStack s, int max, int tier) {
            if (!(s.getItem() instanceof ic2.api.item.IElectricItem) || ic2.api.item.ElectricItem.manager == null) {
                return 0;
            }
            return (int) ic2.api.item.ElectricItem.manager.charge(s, max, tier, false, false);
        }

        static Tier tier(ItemStack s) {
            if (!(s.getItem() instanceof ic2.api.item.IElectricItem)) {
                return null;
            }
            try {
                return Tier.fromIc2Tier(((ic2.api.item.IElectricItem) s.getItem()).getTier(s));
            } catch (RuntimeException e) {
                return null;                                // a foreign item misbehaving
            }
        }

        static boolean isBattery(ItemStack s) {
            return s.getItem() instanceof ic2.api.item.IElectricItem && ((ic2.api.item.IElectricItem) s.getItem()).canProvideEnergy(s);
        }
    }
}
