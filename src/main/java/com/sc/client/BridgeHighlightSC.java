package com.sc.client;

/**
 * The bridge's «Проверить»: the first problem block outlined in red in the world for a few seconds
 * (seen through walls), so one finds the missing coil without counting. Drawn by FactoryHighlightSC.
 */
public final class BridgeHighlightSC {

    private BridgeHighlightSC() {
    }

    public static void set(int[] p, int ticks) {
        if (p != null && p.length == 3) {
            FactoryHighlightSC.set(new int[][]{p.clone()}, 0xFFFF3030, ticks);
        }
    }
}
