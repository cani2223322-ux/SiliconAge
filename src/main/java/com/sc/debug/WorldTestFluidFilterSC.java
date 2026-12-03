package com.sc.debug;

import com.sc.conduit.ConduitKind;
import com.sc.conduit.ConduitMode;
import com.sc.conduit.ConnectorInventorySC;
import com.sc.conduit.FluidFilterSC;
import com.sc.init.ModBlocks;
import com.sc.init.ModItems;
import com.sc.tileentity.TileEntityConduitBundleSC;
import com.sc.tileentity.TileEntityTankSC;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

/**
 * The fluid filter on a pipe (2026-12-02, -Dsc.worldtest=true; the Overworld, X 6100..6102, Y 200, Z 0 / 4 / 8 / 12):
 * a steel tank of water, a pipe extracting from it, an empty steel tank on the pipe's other side. A: extract filter
 * "lava only" - nothing moves; B: extract filter "water only" - water moves; C: insert filter blacklisting water -
 * nothing moves; D: extract filter blacklisting lava - water moves. Removed afterwards.
 * E: no filter, the disposal tank instead of the empty one - all the water is gone.
 */
public class WorldTestFluidFilterSC {

    private static final int X = 6100, Y = 200;
    private static final int[] Z = {0, 4, 8, 12, 16};
    private int ticks;

    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) {
            return;
        }
        ticks++;
        World w = DimensionManager.getWorld(0);
        if (w == null || ModItems.fluidFilter == null) {
            return;
        }
        if (ticks == 60) {
            line(w, Z[0], ConnectorInventorySC.FLUID_OUT, filter("lava", false));
            line(w, Z[1], ConnectorInventorySC.FLUID_OUT, filter("water", false));
            line(w, Z[2], ConnectorInventorySC.FLUID_IN, filter("water", true));
            line(w, Z[3], ConnectorInventorySC.FLUID_OUT, filter("lava", true));
            line(w, Z[4], ConnectorInventorySC.FLUID_OUT, null);
            w.setBlock(X + 2, Y, Z[4], ModBlocks.disposalTank, 0, 3);
        }
        if (ticks == 160) {
            int a = got(w, Z[0]), b = got(w, Z[1]), c = got(w, Z[2]), d = got(w, Z[3]);
            report(a == 0, "fluid filter: extract whitelist of lava keeps water in its tank (" + a + " mB moved)");
            report(b > 0, "fluid filter: extract whitelist of water lets it through (" + b + " mB moved)");
            report(c == 0, "fluid filter: insert blacklist of water keeps it out of the tank (" + c + " mB moved)");
            report(d > 0, "fluid filter: extract blacklist of lava lets water through (" + d + " mB moved)");
            long gone = ((com.sc.tileentity.TileEntityDisposalSC) w.getTileEntity(X + 2, Y, Z[4])).gone();
            report(gone == 4000, "disposal tank: the pipe brought 4000 mB of water, gone " + gone);
            for (int z : Z) {
                for (int dx = 0; dx <= 2; dx++) {
                    w.setBlockToAir(X + dx, Y, z);
                }
            }
        }
    }

    private static void report(boolean ok, String what) {
        System.out.println("[SC-WORLDTEST] " + (ok ? "PASS" : "FAIL") + " " + what);
    }

    private static ItemStack filter(String fluid, boolean black) {
        ItemStack f = new ItemStack(ModItems.fluidFilter);
        FluidFilterSC.setEntry(f, 0, fluid);
        FluidFilterSC.setFlag(f, FluidFilterSC.BLACKLIST, black);
        return f;
    }

    /** Tank of water - pipe (extracting west, inserting east) - empty tank; the filter in the given slot of the pipe. */
    private static void line(World w, int z, int which, ItemStack filter) {
        for (int dx = 0; dx <= 2; dx++) {
            w.setBlockToAir(X + dx, Y, z);             // whatever an interrupted run left: fresh tiles
        }
        w.setBlock(X, Y, z, ModBlocks.tankSC, 0, 3);
        ((TileEntityTankSC) w.getTileEntity(X, Y, z)).setContents(new FluidStack(FluidRegistry.WATER, 4000));
        w.setBlock(X + 2, Y, z, ModBlocks.tankSC, 0, 3);
        w.setBlock(X + 1, Y, z, ModBlocks.conduitBundle, 0, 3);
        TileEntityConduitBundleSC b = (TileEntityConduitBundleSC) w.getTileEntity(X + 1, Y, z);
        b.addPart(ConduitKind.PIPE, 0);
        b.setMode(ConduitKind.PIPE, ForgeDirection.WEST, ConduitMode.EXTRACT);
        ForgeDirection side = which == ConnectorInventorySC.FLUID_OUT ? ForgeDirection.WEST : ForgeDirection.EAST;
        b.getConnectorItems().setInventorySlotContents(ConnectorInventorySC.index(side, which), filter);
    }

    /** Fluid in the far tank. */
    private static int got(World w, int z) {
        TileEntity te = w.getTileEntity(X + 2, Y, z);
        if (!(te instanceof TileEntityTankSC)) {
            return -1;
        }
        FluidStack f = ((TileEntityTankSC) te).drain(ForgeDirection.UP, Integer.MAX_VALUE, false);
        return f == null ? 0 : f.amount;
    }
}
