package com.sc.compat;

import java.lang.reflect.Method;

import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;

/**
 * Applied Energistics 2's chargeable items (appeng.api.implementations.items.IAEItemPowerStorage: the
 * wireless terminal, the portable cell, the entropy manipulator, the charged staff, the matter cannon, the
 * colour applicator and addons' items on the same interface), reached by reflection - the mod does not
 * depend on AE2. Energy cells (item blocks) are left out: the armour is not a charger for AE's storage.
 * The rate is AE2's own for IC2: 1 EU = 2 AE.
 */
public final class Ae2PowerSC {

    /** AE units per EU (AE2's default IC2 rate). */
    public static final double AE_PER_EU = 2.0;

    private static boolean looked;
    private static Class<?> iface;
    private static Method inject;
    private static Method current;
    private static Method max;
    private static Method flow;

    private Ae2PowerSC() {
    }

    private static boolean api() {
        if (!looked) {
            looked = true;
            try {
                Class<?> c = Class.forName("appeng.api.implementations.items.IAEItemPowerStorage");
                inject = c.getMethod("injectAEPower", ItemStack.class, double.class);
                current = c.getMethod("getAECurrentPower", ItemStack.class);
                max = c.getMethod("getAEMaxPower", ItemStack.class);
                flow = c.getMethod("getPowerFlow", ItemStack.class);
                iface = c;
            } catch (Throwable t) {
                iface = null;                                    // no AE2 (or another API): nothing to charge
            }
        }
        return iface != null;
    }

    /** An AE2 chargeable tool (not an energy cell) that takes power. */
    public static boolean isItem(ItemStack s) {
        if (s == null || !api()) {
            return false;
        }
        Item it = s.getItem();
        if (!iface.isInstance(it) || it instanceof ItemBlock) {
            return false;
        }
        try {
            Object f = flow.invoke(it, s);
            return f != null && f.toString().contains("WRITE");  // WRITE / READ_WRITE
        } catch (Throwable t) {
            return false;
        }
    }

    /** EU the item still lacks (rounded up). */
    public static int needEu(ItemStack s) {
        if (!isItem(s)) {
            return 0;
        }
        try {
            double lack = (Double) max.invoke(s.getItem(), s) - (Double) current.invoke(s.getItem(), s);
            return lack <= 0 ? 0 : (int) Math.min(Integer.MAX_VALUE, Math.ceil(lack / AE_PER_EU));
        } catch (Throwable t) {
            return 0;
        }
    }

    /** Charges the item with up to `eu` EU. @return EU taken (whole EU; a part EU is given free) */
    public static int charge(ItemStack s, int eu) {
        int give = Math.min(eu, needEu(s));
        if (give <= 0) {
            return 0;
        }
        try {
            double left = (Double) inject.invoke(s.getItem(), s, give * AE_PER_EU);
            int took = (int) Math.ceil(give - Math.max(0, left) / AE_PER_EU);
            return Math.max(0, Math.min(give, took));
        } catch (Throwable t) {
            return 0;
        }
    }
}
