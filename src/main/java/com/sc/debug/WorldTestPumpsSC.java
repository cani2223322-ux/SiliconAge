package com.sc.debug;

import com.sc.block.BlockMachineSC;
import com.sc.init.ModBlocks;
import com.sc.machine.MachineStatus;
import com.sc.machine.MachineType;
import com.sc.tileentity.TileEntityMachineSC;
import com.sc.tileentity.TileEntityWaterIntakeSC;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;

/**
 * The water intake and the Electric Water Pump (2026-12-01, -Dsc.worldtest=true; the Overworld, X 6000, Y 200, Z 0 / 10 / 20):
 * each in a glass basin with two water sources beside it and an LV boiler on its other side. A: the intake fills the boiler by
 * itself; B: the powered pump fills its boiler and works; C: a pump with one source only says «no water». Removed afterwards.
 */
public class WorldTestPumpsSC {

    private static final int X = 6000, Y = 200, ZA = 0, ZB = 10, ZC = 20;
    private int ticks;

    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) {
            return;
        }
        ticks++;
        World w = DimensionManager.getWorld(0);
        if (w == null || ModBlocks.waterIntake == null) {
            return;
        }
        if (ticks == 60) {
            basin(w, ZA, true);
            w.setBlock(X, Y, ZA, ModBlocks.waterIntake, 0, 3);
            boiler(w, ZA);
            basin(w, ZB, true);
            pump(w, ZB);
            boiler(w, ZB);
            basin(w, ZC, false);
            pump(w, ZC);
            boiler(w, ZC);
        }
        if (ticks == 160) {
            TileEntity intake = w.getTileEntity(X, Y, ZA);
            int a = water(w, ZA), b = water(w, ZB), c = water(w, ZC);
            TileEntityMachineSC pb = (TileEntityMachineSC) w.getTileEntity(X, Y, ZB), pc = (TileEntityMachineSC) w.getTileEntity(X, Y, ZC);
            boolean okA = intake instanceof TileEntityWaterIntakeSC && ((TileEntityWaterIntakeSC) intake).getSources() == 2 && a >= 2000;
            System.out.println("[SC-WORLDTEST] " + (okA ? "PASS" : "FAIL") + " water intake: 2 sources, the LV boiler beside it got " + a + " mB");
            // the boiler full, the pump keeps filling its own tank and stops when that is full too (OUTPUT_FULL)
            boolean okB = (pb.getStatus() == MachineStatus.PROCESSING || pb.getStatus() == MachineStatus.OUTPUT_FULL) && b >= 4000 - 1
                    && pb.getTank(2).getFluidAmount() > 0;
            System.out.println("[SC-WORLDTEST] " + (okB ? "PASS" : "FAIL") + " water pump: status " + pb.getStatus() + ", the boiler got " + b
                    + " mB, its own tank " + pb.getTank(2).getFluidAmount() + " mB, " + pb.pumpSources + " sources");
            boolean okC = pc.getStatus() == MachineStatus.NO_WATER && c == 0;
            System.out.println("[SC-WORLDTEST] " + (okC ? "PASS" : "FAIL") + " water pump with one source: status " + pc.getStatus()
                    + ", the boiler got " + c + " mB");
            for (int z : new int[]{ZA, ZB, ZC}) {
                clear(w, z);
            }
        }
    }

    /** A 5 x 4 glass slab and layer at Y round (X, Y, z); water sources west and north of (X, z) - or only west. */
    private static void basin(World w, int z, boolean two) {
        for (int x = X - 2; x <= X + 2; x++) {
            for (int dz = -2; dz <= 1; dz++) {
                w.setBlock(x, Y - 1, z + dz, Blocks.glass);
                w.setBlock(x, Y, z + dz, Blocks.glass);
            }
        }
        w.setBlock(X, Y, z, Blocks.air);
        w.setBlock(X + 1, Y, z, Blocks.air);
        w.setBlock(X - 1, Y, z, Blocks.water, 0, 3);
        if (two) {
            w.setBlock(X, Y, z - 1, Blocks.water, 0, 3);
        }
    }

    private static void pump(World w, int z) {
        w.setBlock(X, Y, z, BlockMachineSC.blockFor(MachineType.WATER_PUMP), BlockMachineSC.metaFor(MachineType.WATER_PUMP), 3);
        TileEntityMachineSC m = (TileEntityMachineSC) w.getTileEntity(X, Y, z);
        m.setEnergyStoredClient(m.getMaxEnergyStored());
    }

    private static void boiler(World w, int z) {
        w.setBlock(X + 1, Y, z, BlockMachineSC.blockFor(MachineType.BOILER_LV), BlockMachineSC.metaFor(MachineType.BOILER_LV), 3);
    }

    /** Water in the boiler at (X + 1, Y, z). */
    private static int water(World w, int z) {
        TileEntity te = w.getTileEntity(X + 1, Y, z);
        return te instanceof TileEntityMachineSC ? ((TileEntityMachineSC) te).getTank(0).getFluidAmount() : -1;
    }

    private static void clear(World w, int z) {
        for (int x = X - 2; x <= X + 2; x++) {
            for (int dz = -2; dz <= 1; dz++) {
                w.setBlockToAir(x, Y, z + dz);
                w.setBlockToAir(x, Y - 1, z + dz);
            }
        }
    }
}
