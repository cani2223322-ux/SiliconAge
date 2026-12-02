package com.sc.debug;

import com.sc.Reference;
import com.sc.conduit.ConduitKind;
import com.sc.energy.CableType;
import com.sc.init.ModBlocks;
import com.sc.tileentity.TileEntityConduitBundleSC;
import com.sc.tileentity.TileEntityEnergyStorageSC;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * Our copper cable on IC2's energy net (2026-12-02, -Dsc.worldtest=true with IC2; the Overworld, X 6200..6203, Y 200, Z 0):
 * a full LV storage facing east into three bare copper cables in a row, an empty LV storage on top of each - 1, 2 and 3
 * cables from the source. IC2's net (and IndustrialUpgrade's, which replaces it) splits a packet by 1 / path loss and takes
 * the path's whole loss off each share, so with the loss of 1 EU a block the far storage got 2 EU of a 32 EU packet - a
 * 4 EU/t machine there starved behind a full HV bank (the players' server). The far one must get at least 4 EU/t, and the bare
 * copper must still be there (IndustrialUpgrade's net burnt it on the first packet while it said its insulation broke at 0).
 */
public class WorldTestIc2LossSC {

    private static final int X = 6200, Y = 200, Z = 0;
    private int ticks;
    private final int[] start = new int[3];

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
            if (!Loader.isModLoaded(Reference.IC2_MODID)) {
                System.out.println("[SC-WORLDTEST] SKIP ic2 cable loss: no IC2");
                return;
            }
            for (int dx = 0; dx <= 3; dx++) {
                w.setBlockToAir(X + dx, Y, Z);
                w.setBlockToAir(X + dx, Y + 1, Z);
            }
            w.setBlock(X, Y, Z, ModBlocks.energyStorageSC, 0, 3);
            TileEntityEnergyStorageSC src = (TileEntityEnergyStorageSC) w.getTileEntity(X, Y, Z);
            src.setFacing(ForgeDirection.EAST);
            src.setStoredFromItem(src.getMaxEnergyStored());
            for (int i = 1; i <= 3; i++) {
                w.setBlock(X + i, Y, Z, ModBlocks.conduitBundle, 0, 3);
                ((TileEntityConduitBundleSC) w.getTileEntity(X + i, Y, Z)).addPart(ConduitKind.CABLE, CableType.COPPER_BARE.ordinal());
                w.setBlock(X + i, Y + 1, Z, ModBlocks.energyStorageSC, 0, 3);
                ((TileEntityEnergyStorageSC) w.getTileEntity(X + i, Y + 1, Z)).setFacing(ForgeDirection.UP);
            }
        }
        if (!Loader.isModLoaded(Reference.IC2_MODID)) {
            return;
        }
        if (ticks == 160) {
            for (int i = 0; i < 3; i++) {
                start[i] = stored(w, i + 1);
            }
        }
        if (ticks == 260) {
            double[] rate = new double[3];
            for (int i = 0; i < 3; i++) {
                rate[i] = (stored(w, i + 1) - start[i]) / 100D;
            }
            boolean cables = w.getTileEntity(X + 1, Y, Z) instanceof TileEntityConduitBundleSC
                    && w.getTileEntity(X + 3, Y, Z) instanceof TileEntityConduitBundleSC;
            boolean ok = rate[2] >= 4D && cables;
            System.out.println("[SC-WORLDTEST] " + (ok ? "PASS" : "FAIL") + " ic2 cable loss: LV storages 1 / 2 / 3 copper cables from a"
                    + " 32 EU/t source get " + rate[0] + " / " + rate[1] + " / " + rate[2] + " EU/t (the far one needs 4+), cables there " + cables + ", net "
                    + EnetProbeSC.netName() + "; source " + stored(w, 0) + ", stored " + start[0] + "/" + start[1] + "/" + start[2]
                    + " -> " + stored(w, 1) + "/" + stored(w, 2) + "/" + stored(w, 3));
            for (int dx = 0; dx <= 3 && !ok; dx++) {             // what is there, when it fails
                for (int dy = 0; dy <= 1; dy++) {
                    TileEntity te = w.getTileEntity(X + dx, Y + dy, Z);
                    System.out.println("[SC-WORLDTEST] ic2 cable loss: block " + (X + dx) + " " + (Y + dy) + " = "
                            + w.getBlock(X + dx, Y + dy, Z).getUnlocalizedName() + " te " + te);
                    if (te != null) {
                        for (String line : CommandEnergySC.describe(te)) {
                            System.out.println("[SC-WORLDTEST] ic2 cable loss: " + line);
                        }
                    }
                }
            }
            for (int dx = 0; dx <= 3; dx++) {
                w.setBlockToAir(X + dx, Y + 1, Z);
                w.setBlockToAir(X + dx, Y, Z);
            }
        }
    }

    /** Energy of the storage over cable i (1..3), or of the source (0). */
    private static int stored(World w, int i) {
        TileEntity te = w.getTileEntity(X + i, i == 0 ? Y : Y + 1, Z);
        return te instanceof TileEntityEnergyStorageSC ? ((TileEntityEnergyStorageSC) te).getEnergyStored() : -1;
    }
}
