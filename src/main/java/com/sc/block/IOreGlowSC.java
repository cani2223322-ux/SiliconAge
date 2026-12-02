package com.sc.block;

import net.minecraft.util.IIcon;

/** A block drawn by OreGlowRendererSC: its crystals glow over the cube (2026-12-02). */
public interface IOreGlowSC {

    /** Assigned by ClientProxy; 0 (a plain cube) until then and on a server. */
    class Render {
        public static int id;

        private Render() {
        }
    }

    /** The crystals alone on a transparent ground, null: no glow. */
    IIcon getGlowIcon(int meta);
}
