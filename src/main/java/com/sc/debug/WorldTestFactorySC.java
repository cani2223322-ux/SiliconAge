package com.sc.debug;

import com.sc.block.BlockFactorySC;
import com.sc.block.BlockMachineSC;
import com.sc.init.ModBlocks;
import com.sc.machine.MachineType;
import com.sc.tileentity.TileEntityFactoryHatchSC;
import com.sc.tileentity.TileEntityFactorySC;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

/**
 * The Ore Processing Plant (2026-12-03, -Dsc.worldtest=true; the Overworld, X 6800, Y 150, in the air): a 5 x 3 x 5 box with a
 * crusher, a washer, a centrifuge and an electric furnace inside, an item hatch with a chest beside it, a fluid hatch. The box forms
 * (a casing taken away - not formed, the wrong block found; put back - formed); iron ore through the hatch and water through the
 * fluid hatch come out as iron ingots (more than two an ore - the washing / centrifuge bonuses and the plant's), the water is spent;
 * a cobblestone passes through; «Выгрузить всё в люки» fills the chest.
 */
public class WorldTestFactorySC {

    private static final int X = 6800, Y = 150, Z = 0, ORES = 2;
    private int ticks;
    private TileEntityFactorySC c;

    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) {
            return;
        }
        World w = DimensionManager.getWorld(0);
        if (w == null) {
            return;
        }
        ticks++;
        if (ticks == 40) {
            build(w);
        }
        if (ticks == 50) {
            structure(w);
        }
        if (ticks == 60) {
            feed(w);
        }
        if (c != null && ticks > 60 && ticks < 3000) {
            c.fillEnergyForTest();
        }
        if (ticks == 2900) {
            check(w);
        }
    }

    private final java.util.List<net.minecraftforge.common.ForgeChunkManager.Ticket> tickets =
            new java.util.ArrayList<net.minecraftforge.common.ForgeChunkManager.Ticket>();

    /** Keeps the chunks of blocks x0..x1, z0..z1 loaded (a world test has no player near: they would unload and stop ticking). */
    private void hold(World w, int x0, int z0, int x1, int z1) {
        net.minecraftforge.common.ForgeChunkManager.Ticket t = net.minecraftforge.common.ForgeChunkManager.requestTicket(
                com.sc.SCMod.instance, w, net.minecraftforge.common.ForgeChunkManager.Type.NORMAL);
        if (t == null) {
            return;
        }
        tickets.add(t);
        for (int cx = x0 >> 4; cx <= x1 >> 4; cx++) {
            for (int cz = z0 >> 4; cz <= z1 >> 4; cz++) {
                net.minecraftforge.common.ForgeChunkManager.forceChunk(t, new net.minecraft.world.ChunkCoordIntPair(cx, cz));
            }
        }
    }

    private void release() {
        for (net.minecraftforge.common.ForgeChunkManager.Ticket t : tickets) {
            net.minecraftforge.common.ForgeChunkManager.releaseTicket(t);
        }
        tickets.clear();
    }

    private void build(World w) {
        hold(w, X - 3, Z - 3, X + 7, Z + 7);
        for (int x = X - 3; x <= X + 7; x++) {
            for (int z = Z - 3; z <= Z + 7; z++) {
                for (int y = Y - 1; y <= Y + 4; y++) {
                    w.setBlockToAir(x, y, z);
                }
            }
        }
        for (int x = X; x <= X + 4; x++) {
            for (int y = Y; y <= Y + 2; y++) {
                for (int z = Z; z <= Z + 4; z++) {
                    boolean shell = x == X || x == X + 4 || y == Y || y == Y + 2 || z == Z || z == Z + 4;
                    if (shell) {
                        w.setBlock(x, y, z, ModBlocks.factory, BlockFactorySC.CASING, 3);
                    }
                }
            }
        }
        w.setBlock(X + 2, Y + 1, Z, ModBlocks.factory, BlockFactorySC.CONTROLLER, 3);
        w.setBlock(X, Y + 1, Z + 2, ModBlocks.factory, BlockFactorySC.ITEM_HATCH, 3);
        w.setBlock(X + 4, Y + 1, Z + 2, ModBlocks.factory, BlockFactorySC.FLUID_HATCH, 3);
        w.setBlock(X + 2, Y + 2, Z + 2, ModBlocks.factory, BlockFactorySC.VENT, 3);
        machine(w, MachineType.CRUSHER, X + 1, Z + 1);
        machine(w, MachineType.ORE_WASHER, X + 2, Z + 1);
        machine(w, MachineType.CENTRIFUGE, X + 3, Z + 1);
        machine(w, MachineType.ELECTRIC_FURNACE, X + 2, Z + 3);
        w.setBlock(X - 1, Y + 1, Z + 2, Blocks.chest, 0, 3);
        c = (TileEntityFactorySC) w.getTileEntity(X + 2, Y + 1, Z);
        c.setFacing(2);
    }

    private static void machine(World w, MachineType t, int x, int z) {
        w.setBlock(x, Y + 1, z, BlockMachineSC.blockFor(t), BlockMachineSC.metaFor(t), 3);
    }

    /** Formed; a casing taken away - not, the hole found; put back - formed again. */
    private void structure(World w) {
        c.scanForTest();
        boolean formed = c.formed();
        int machines = c.stageCount(0) + c.stageCount(1) + c.stageCount(2) + c.stageCount(3);
        w.setBlockToAir(X + 4, Y, Z + 4);
        c.scanForTest();
        int[] bad = c.badAt();
        boolean broken = !c.formed() && c.badCount() == 1 && bad[0] == X + 4 && bad[1] == Y && bad[2] == Z + 4;
        w.setBlock(X + 4, Y, Z + 4, ModBlocks.factory, BlockFactorySC.CASING, 3);
        c.scanForTest();
        boolean again = c.formed();
        boolean ok = formed && machines == 4 && broken && again && c.hatchCount() == 2 && c.facing() == 2;
        System.out.println("[SC-WORLDTEST] " + (ok ? "PASS" : "FAIL") + " factory structure: formed " + formed + ", machines " + machines
                + ", a casing gone - formed " + !broken + " (bad " + c.badCount() + " at " + bad[0] + " " + bad[1] + " " + bad[2]
                + "), put back - formed " + again + ", hatches " + c.hatchCount() + ", facing " + c.facing());
    }

    /** Iron ore and a cobblestone through the item hatch (a pipe's way: ISidedInventory), water through the fluid hatch. */
    private void feed(World w) {
        TileEntity ih = w.getTileEntity(X, Y + 1, Z + 2), fh = w.getTileEntity(X + 4, Y + 1, Z + 2);
        ItemStack ore = new ItemStack(Blocks.iron_ore, ORES);
        TileEntityFactorySC.putInto((IInventory) ih, ForgeDirection.WEST.ordinal(), ore);
        ItemStack cobble = new ItemStack(Blocks.cobblestone, 1);
        TileEntityFactorySC.putInto((IInventory) ih, ForgeDirection.WEST.ordinal(), cobble);
        int water = ((TileEntityFactoryHatchSC) fh).fill(ForgeDirection.EAST, new FluidStack(FluidRegistry.WATER, 16000), true);
        int lava = ((TileEntityFactoryHatchSC) fh).fill(ForgeDirection.EAST, new FluidStack(FluidRegistry.LAVA, 1000), true);
        boolean ok = ore.stackSize == 0 && cobble.stackSize == 0 && water == 16000 && lava == 0;
        System.out.println("[SC-WORLDTEST] " + (ok ? "PASS" : "FAIL") + " factory hatches: ore left " + ore.stackSize + ", cobble left "
                + cobble.stackSize + ", water in " + water + ", lava in " + lava);
    }

    private void check(World w) {
        int ingots = 0, cobble = 0, other = 0;
        for (int i = TileEntityFactorySC.FIRST_OUT; i < TileEntityFactorySC.FIRST_FILTER; i++) {
            ItemStack s = c.getStackInSlot(i);
            if (s == null) {
                continue;
            }
            if (s.getItem() == Items.iron_ingot) {
                ingots += s.stackSize;
            } else if (s.getItem() == net.minecraft.item.Item.getItemFromBlock(Blocks.cobblestone)) {
                cobble += s.stackSize;
            } else {
                other += s.stackSize;
            }
        }
        int waterLeft = c.inTank().getFluidAmount();
        boolean ok = ingots >= ORES * 2 && cobble == 1 && c.processed() == ORES && waterLeft < 16000 && c.inWork() == 0;
        System.out.println("[SC-WORLDTEST] " + (ok ? "PASS" : "FAIL") + " factory chain: " + ORES + " iron ores -> " + ingots
                + " ingots (+" + other + " other), cobble passed " + cobble + ", processed " + c.processed() + ", water left " + waterLeft
                + ", in work " + c.inWork() + ", status " + c.status() + (ok ? "" : " - " + c.debugState()));
        int moved = c.unloadToHatches();
        IInventory chest = (IInventory) w.getTileEntity(X - 1, Y + 1, Z + 2);
        int inChest = 0;
        for (int i = 0; i < chest.getSizeInventory(); i++) {
            ItemStack s = chest.getStackInSlot(i);
            inChest += s == null ? 0 : s.stackSize;
        }
        boolean ok2 = moved > 0 && inChest == moved;
        System.out.println("[SC-WORLDTEST] " + (ok2 ? "PASS" : "FAIL") + " factory unload: moved " + moved + ", in the chest " + inChest);
        for (int x = X - 3; x <= X + 7; x++) {
            for (int z = Z - 3; z <= Z + 7; z++) {
                for (int y = Y - 1; y <= Y + 4; y++) {
                    w.setBlockToAir(x, y, z);
                }
            }
        }
        c = null;
        release();
    }
}
