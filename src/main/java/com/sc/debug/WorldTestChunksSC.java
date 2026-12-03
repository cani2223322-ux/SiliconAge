package com.sc.debug;

import java.util.ArrayList;
import java.util.List;

import com.sc.SCMod;

import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraftforge.common.ForgeChunkManager;

/**
 * Keeps a world test's area loaded: a test has no player near, its chunks would unload and stop ticking. Tickets are tagged
 * "worldtest" (ChunkLoaderSC releases leftovers on a later load) and a new one is taken when a ticket's chunk depth is full.
 */
public final class WorldTestChunksSC {

    private final List<ForgeChunkManager.Ticket> tickets = new ArrayList<ForgeChunkManager.Ticket>();

    /** Forces the chunks of blocks x0..x1, z0..z1. */
    public void hold(World w, int x0, int z0, int x1, int z1) {
        ForgeChunkManager.Ticket t = null;
        for (int cx = x0 >> 4; cx <= x1 >> 4; cx++) {
            for (int cz = z0 >> 4; cz <= z1 >> 4; cz++) {
                if (t == null || t.getChunkList().size() >= t.getChunkListDepth()) {
                    t = ForgeChunkManager.requestTicket(SCMod.instance, w, ForgeChunkManager.Type.NORMAL);
                    if (t == null) {
                        return;
                    }
                    t.getModData().setString("Kind", "worldtest");
                    tickets.add(t);
                }
                ForgeChunkManager.forceChunk(t, new ChunkCoordIntPair(cx, cz));
            }
        }
    }

    public void releaseAll() {
        for (ForgeChunkManager.Ticket t : tickets) {
            ForgeChunkManager.releaseTicket(t);
        }
        tickets.clear();
    }
}
