package com.sc.energy;

import java.util.ArrayList;
import java.util.List;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

/**
 * Energy tiles join IC2's net on the server tick after they load, not from validate(): a net
 * (Industrial Upgrade's above all) looks the new tile's neighbours up at once, and during a chunk
 * load that made Minecraft build a second, orphan instance of the neighbour - the net then fed
 * those ghosts while the real machines, the ones ticking and on screen, got nothing.
 * IC2's own documentation says the same: post EnergyTileLoadEvent once the tile is in the world.
 * <p>
 * 2026-12-02: and they stay in it. On the players' server (IndustrialUpgrade's net, which keeps its tiles by position) a full
 * HV bank, its generator, cables and machines had dropped out of the net after a while away - the bank offered 512 EU/t and
 * nothing took it, for good: nothing ever put them back. Every HEAL_TICKS each of our tiles that joined is checked against
 * what the net holds at its place and joins again if it isn't there (a stale copy of it there is let go first); a tile
 * leaving posts its unload only while the net holds it, not a newer copy of it at the same place (Ic2Net).
 */
public final class Ic2LoadQueueSC {

    /** A tile that joins the net when the queue says so. */
    public interface Deferred {
        void joinEnergyNetNow();
    }

    private static final java.util.Set<TileEntity> PENDING = new java.util.LinkedHashSet<TileEntity>();
    /** Our tiles in IC2's net now (weak: a tile that goes without leaving doesn't stay in memory). */
    private static final java.util.Set<TileEntity> JOINED =
            java.util.Collections.newSetFromMap(new java.util.WeakHashMap<TileEntity, Boolean>());
    /** How often the joined tiles are checked against the net, ticks. */
    public static final int HEAL_TICKS = 100;
    private static int tick;
    /** Tiles put back so far (the self-test's, the log's). */
    private static int healed;

    /** The tile posted its load: it is in IC2's net now. */
    public static void joined(TileEntity te) {
        JOINED.add(te);
    }

    /** The tile left IC2's net (posted its unload). */
    public static void left(TileEntity te) {
        JOINED.remove(te);
    }

    public static int healed() {
        return healed;
    }

    public static void queue(TileEntity te) {
        PENDING.add(te);
    }

    /** Server stopped: drop tiles of the old world (they would keep it in memory until the next server ticks). */
    public static void clear() {
        PENDING.clear();
        JOINED.clear();
    }

    public static void cancel(TileEntity te) {
        PENDING.remove(te);
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (++tick % HEAL_TICKS == 0 && !JOINED.isEmpty()
                && cpw.mods.fml.common.Loader.isModLoaded(com.sc.Reference.IC2_MODID)) {
            heal();
        }
        if (PENDING.isEmpty()) {
            return;
        }
        List<TileEntity> now = new ArrayList<TileEntity>(PENDING);
        PENDING.clear();
        for (TileEntity te : now) {
            World w = te.getWorldObj();
            if (te.isInvalid() || w == null || net.minecraftforge.common.DimensionManager.getWorld(w.provider.dimensionId) != w
                    || !w.blockExists(te.xCoord, te.yCoord, te.zCoord)
                    || w.getTileEntity(te.xCoord, te.yCoord, te.zCoord) != te) {
                continue;                                     // gone again, or not the tile its block holds
            }
            ((Deferred) te).joinEnergyNetNow();
        }
    }

    /** Puts back each joined tile the net doesn't hold at its place now. @return how many */
    public static int heal() {
        int n = 0;
        TileEntity first = null;
        for (TileEntity te : new ArrayList<TileEntity>(JOINED)) {
            World w = te.getWorldObj();
            if (te.isInvalid() || w == null || w.isRemote || net.minecraftforge.common.DimensionManager.getWorld(w.provider.dimensionId) != w
                    || !w.blockExists(te.xCoord, te.yCoord, te.zCoord) || w.getTileEntity(te.xCoord, te.yCoord, te.zCoord) != te) {
                JOINED.remove(te);                            // gone, unloaded, or not the tile its block holds
                continue;
            }
            if (Ic2Net.rejoin(te)) {
                n++;
                first = first == null ? te : first;
            }
        }
        if (n > 0) {
            healed += n;
            cpw.mods.fml.common.FMLLog.info("[Silicon Age] IC2 energy net: %d of our energy tiles were out of the net - put back (%d %d %d first)",
                    n, first.xCoord, first.yCoord, first.zCoord);
        }
        return n;
    }

    /** IC2's side, kept apart so its API is loaded only with IC2. */
    public static final class Ic2Net {
        private Ic2Net() {
        }

        /** The tile joins the net. */
        public static void join(TileEntity te) {
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new ic2.api.energy.event.EnergyTileLoadEvent((ic2.api.energy.tile.IEnergyTile) te));
            joined(te);
        }

        /** The tile leaves the net - unless a newer copy of it holds its place there. */
        public static void leave(TileEntity te) {
            left(te);
            if (!holdsOther(te)) {
                net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new ic2.api.energy.event.EnergyTileUnloadEvent((ic2.api.energy.tile.IEnergyTile) te));
            }
        }

        /** What the net holds at the tile's place (null: nothing). */
        static TileEntity held(TileEntity te) {
            return ic2.api.energy.EnergyNet.instance == null ? null
                    : ic2.api.energy.EnergyNet.instance.getTileEntity(te.getWorldObj(), te.xCoord, te.yCoord, te.zCoord);
        }

        /** The net holds another tile at this one's place - a newer copy of it: leaving must not take that one out. */
        public static boolean holdsOther(TileEntity te) {
            TileEntity h = held(te);
            return h != null && h != te;
        }

        /** Joins again when the net doesn't hold it (a stale copy at its place is let go first). @return whether it was out */
        static boolean rejoin(TileEntity te) {
            TileEntity h = held(te);
            if (h == te || ic2.api.energy.EnergyNet.instance == null) {
                return false;
            }
            if (h instanceof ic2.api.energy.tile.IEnergyTile) {
                net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new ic2.api.energy.event.EnergyTileUnloadEvent((ic2.api.energy.tile.IEnergyTile) h));
            }
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new ic2.api.energy.event.EnergyTileLoadEvent((ic2.api.energy.tile.IEnergyTile) te));
            return true;
        }
    }
}
