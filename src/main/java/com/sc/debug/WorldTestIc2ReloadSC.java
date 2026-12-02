package com.sc.debug;

import com.sc.Reference;
import com.sc.conduit.ConduitKind;
import com.sc.energy.CableType;
import com.sc.init.ModBlocks;
import com.sc.tileentity.TileEntityEnergyStorageSC;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * Our energy tiles stay in IC2's net through chunk unloads and reloads (2026-12-02, -Dsc.worldtest=true with IC2; the
 * Overworld, X 6400..6402, Y 200, Z 0): a full LV storage, a copper cable, an empty LV storage - the chunk unloaded and
 * loaded again 20 times, now at once, now a few ticks later. On the players' server (IndustrialUpgrade's net) the
 * storage, its cables and the machines dropped out of the net for good after they had been away: a full bank, no flow.
 * Then the drop itself: all three are taken out of the net behind their backs (their unload posted) - they must be back within
 * Ic2LoadQueueSC.HEAL_TICKS and the far storage charging again.
 */
public class WorldTestIc2ReloadSC {

    private static final int X = 6400, Y = 200, Z = 0, CYCLES = 20;
    private int ticks, cycle, missing, phase;
    private boolean dropped;
    private long startEnergy;

    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent e) {
        World w = DimensionManager.getWorld(0);
        if (w == null || !Loader.isModLoaded(Reference.IC2_MODID)) {
            return;
        }
        if (e.phase == TickEvent.Phase.START) {
            if (phase == 2) {                                 // reload before the world's tick
                w.getChunkFromChunkCoords(X >> 4, Z >> 4);
                phase = 0;
            }
            return;
        }
        ticks++;
        if (ticks == 40) {
            for (int dx = 0; dx <= 2; dx++) {
                w.setBlockToAir(X + dx, Y, Z);
            }
            w.setBlock(X, Y, Z, ModBlocks.energyStorageSC, 0, 3);
            TileEntityEnergyStorageSC src = (TileEntityEnergyStorageSC) w.getTileEntity(X, Y, Z);
            src.setFacing(ForgeDirection.EAST);
            src.setStoredFromItem(src.getMaxEnergyStored());
            w.setBlock(X + 1, Y, Z, ModBlocks.conduitBundle, 0, 3);
            ((com.sc.tileentity.TileEntityConduitBundleSC) w.getTileEntity(X + 1, Y, Z)).addPart(ConduitKind.CABLE,
                    CableType.COPPER_INSULATED.ordinal());
            w.setBlock(X + 2, Y, Z, ModBlocks.energyStorageSC, 0, 3);
            ((TileEntityEnergyStorageSC) w.getTileEntity(X + 2, Y, Z)).setFacing(ForgeDirection.UP);
        }
        int end = 80 + CYCLES * 12 + 100;
        if (ticks < 80 || cycle >= CYCLES) {
            if (ticks == end) {
                finish(w);
            } else if (ticks == end + 20) {
                for (int dx = 0; dx <= 2; dx++) {               // dropped behind their backs, as on the players' server
                    net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new ic2.api.energy.event.EnergyTileUnloadEvent(
                            (ic2.api.energy.tile.IEnergyTile) w.getTileEntity(X + dx, Y, Z)));
                }
                dropped = !inNet(w);
                TileEntity far = w.getTileEntity(X + 2, Y, Z);
                startEnergy = ((TileEntityEnergyStorageSC) far).getEnergyStored();
            } else if (ticks == end + 20 + com.sc.energy.Ic2LoadQueueSC.HEAL_TICKS + 40) {
                boolean in = inNet(w);
                long got = ((TileEntityEnergyStorageSC) w.getTileEntity(X + 2, Y, Z)).getEnergyStored() - startEnergy;
                boolean ok = dropped && in && got > 0;
                System.out.println("[SC-WORLDTEST] " + (ok ? "PASS" : "FAIL") + " ic2 heal: taken out of the net " + dropped
                        + ", back in it " + in + " (put back so far " + com.sc.energy.Ic2LoadQueueSC.healed() + "), the far storage got "
                        + got + " EU since");
                for (int dx = 0; dx <= 2; dx++) {
                    w.setBlockToAir(X + dx, Y, Z);
                }
            }
            return;
        }
        int t = (ticks - 80) % 12;
        if (t == 0) {
            if (!inNet(w) && missing == 0) {
                for (int dx = 0; dx <= 2; dx++) {
                    System.out.println("[SC-WORLDTEST] ic2 reload debug: " + dx + " block " + w.getBlock(X + dx, Y, Z).getUnlocalizedName() + " te "
                            + w.getTileEntity(X + dx, Y, Z) + " net " + ic2.api.energy.EnergyNet.instance.getTileEntity(w, X + dx, Y, Z));
                }
            }
            missing += inNet(w) ? 0 : 1;                      // before each cycle: all three in the net?
            ((WorldServer) w).theChunkProviderServer.unloadChunksIfNotNearSpawn(X >> 4, Z >> 4);
        } else if (t == 1) {
            // the provider unloads in the world's tick: now load it again - at once (END), or before the next world tick
            if (cycle % 2 == 0) {
                w.getChunkFromChunkCoords(X >> 4, Z >> 4);
            } else {
                phase = 2;
            }
            cycle++;
        }
    }

    private void finish(World w) {
        boolean in = inNet(w);
        TileEntity far = w.getTileEntity(X + 2, Y, Z);
        int got = far instanceof TileEntityEnergyStorageSC ? ((TileEntityEnergyStorageSC) far).getEnergyStored() : -1;
        boolean ok = in && missing == 0 && got > 0;
        System.out.println("[SC-WORLDTEST] " + (ok ? "PASS" : "FAIL") + " ic2 reload: " + CYCLES + " chunk unloads / reloads - out of the"
                + " net before " + missing + " of them, in the net at the end " + in + ", the far storage got " + got + " EU, net "
                + EnetProbeSC.netName());
    }

    /** The storage, the cable and the far storage are what IC2's net holds at their places. */
    private static boolean inNet(World w) {
        for (int dx = 0; dx <= 2; dx++) {
            TileEntity te = w.getTileEntity(X + dx, Y, Z);
            if (te == null || ic2.api.energy.EnergyNet.instance.getTileEntity(w, X + dx, Y, Z) != te) {
                return false;
            }
        }
        return true;
    }
}
