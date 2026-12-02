package com.sc.debug;

import com.sc.init.ModBlocks;
import com.sc.init.ModItems;
import com.sc.item.ItemDrillHeadSC;
import com.sc.item.ItemQuarryModuleSC;
import com.sc.tileentity.TileEntityQuarrySC;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;

/**
 * The quarry's Chunk Loader (2026-12-02, -Dsc.worldtest=true; the Overworld, X 6300, Z 300 - far from everything): an HV
 * quarry with a head, the module and full energy, its 8 x 8 area across a chunk border, started. It must hold its own chunk
 * and the dig window (2 by default: the chunk it digs in and the next on its way); its switch off - none.
 */
public class WorldTestQuarryChunksSC {

    private static final int X = 6300, Z = 300;
    private int ticks, y;

    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) {
            return;
        }
        ticks++;
        World w = DimensionManager.getWorld(0);
        if (w == null) {
            return;
        }
        if (ticks == 60) {
            y = w.getTopSolidOrLiquidBlock(X, Z) + 1;
            w.setBlockToAir(X, y, Z);
            w.setBlock(X, y, Z, ModBlocks.quarrySC, 2, 3);
            TileEntityQuarrySC q = quarry(w);
            if (q == null) {
                System.out.println("[SC-WORLDTEST] FAIL quarry chunks: no quarry placed");
                return;
            }
            q.setInventorySlotContents(TileEntityQuarrySC.SLOT_HEAD,
                    new ItemStack(ModItems.DRILL_HEADS.get(ItemDrillHeadSC.Kind.TUNGSTEN.ordinal())));
            q.setInventorySlotContents(TileEntityQuarrySC.FIRST_UPGRADE, ModItems.quarryModule.stackOf(ItemQuarryModuleSC.Kind.CHUNK_LOADER));
            q.setEnergyStoredClient(q.getMaxEnergyStored());
            q.action(null, TileEntityQuarrySC.A_RUN, 0);
        }
        TileEntityQuarrySC q = ticks > 60 ? quarry(w) : null;
        if (q == null) {
            return;
        }
        if (ticks > 60 && ticks < 300) {
            q.setEnergyStoredClient(q.getMaxEnergyStored());   // no cable here: keep it fed
        }
        if (ticks == 160) {
            int held = q.getChunksHeld();
            boolean ok = q.isRunning() && held >= 2 && held <= 2 + 2 + com.sc.util.ConfigSC.quarryChunkWindow;
            System.out.println("[SC-WORLDTEST] " + (ok ? "PASS" : "FAIL") + " quarry chunks: running " + q.isRunning() + ", status "
                    + q.getStatus() + ", holds " + held + " chunks (its own, the ones beside, the dig window of "
                    + com.sc.util.ConfigSC.quarryChunkWindow + ")");
            q.action(null, TileEntityQuarrySC.A_FLAG, 28);       // the switch off
        }
        if (ticks == 220) {
            boolean ok = (q.getFlags() & TileEntityQuarrySC.F_CHUNKS) == 0 && q.getChunksHeld() == 0;
            System.out.println("[SC-WORLDTEST] " + (ok ? "PASS" : "FAIL") + " quarry chunks: the switch off - holds " + q.getChunksHeld()
                    + " chunks, still running " + q.isRunning());
            w.setBlockToAir(X, y, Z);
        }
    }

    private TileEntityQuarrySC quarry(World w) {
        TileEntity te = w.getTileEntity(X, y, Z);
        return te instanceof TileEntityQuarrySC ? (TileEntityQuarrySC) te : null;
    }
}
