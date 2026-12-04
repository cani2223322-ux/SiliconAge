package com.sc.debug;

import static com.sc.tileentity.TileEntityFactoryElecSC.*;

import com.sc.block.BlockFactorySC;
import com.sc.block.BlockMachineSC;
import com.sc.init.ModBlocks;
import com.sc.init.ModFluids;
import com.sc.init.ModItems;
import com.sc.machine.MachineType;
import com.sc.machine.UpgradeType;
import com.sc.tileentity.TileEntityFactoryElecSC;
import com.sc.tileentity.TileEntityFactoryHatchSC;
import com.sc.tileentity.TileEntityFactorySC;
import com.sc.tileentity.TileEntityFactorySocketSC;
import com.sc.util.SCToolType;
import com.sc.util.SiliconMaterial;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

/**
 * The Electronics Plant (2026-12-04, -Dsc.worldtest=true; X 7000, Y 150, Z 60): without the dicing saw it doesn't form, with it - does; the
 * socket takes HV; the hatches take ingots, tools and every fluid, a second dopant - not; with two radiators of four the machines heat up,
 * with four - not; an order of 64 dies is made and the plant stops. Prints before the ordinary plant's last test.
 */
public class WorldTestFactoryElecSC {

    private static final int X = 7000, Y = 150, Z = 60, S = TileEntityFactorySC.SIDE - 1;
    private final WorldTestChunksSC chunks = new WorldTestChunksSC();
    private int ticks, done, hotSeen, pauses;
    private TileEntityFactoryElecSC c;

    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent e) {
        World w = DimensionManager.getWorld(0);
        if (e.phase != TickEvent.Phase.END || w == null) {
            return;
        }
        ticks++;
        if (ticks == 40) {
            build(w);
        }
        if (ticks == 50) {
            structure(w);
            feed(w);
        }
        if (c == null || ticks <= 50 || ticks > 5100) {
            return;
        }
        c.setEnergyStoredClient(c.getMaxEnergyStored());
        hotSeen = Math.max(hotSeen, c.info(I_HOT));
        done = done == 0 && c.ordered() ? ticks : done;
        pauses += c.debugState().contains("cooling") ? 1 : 0;
        if (ticks == 2400) {
            c.fillInput(new FluidStack(FluidRegistry.WATER, 7000), true);        // two ingots with spoilt wafers take more than a tank
            radiator(w, 3);
            radiator(w, 4);
            c.scanForTest();
        }
        if (ticks == 5100) {
            check();
        }
    }

    private static void radiator(World w, int i) {
        w.setBlock(X + (i % 2 == 0 ? 1 : 3), Y + 2, Z + (i > 2 ? 1 : 3), ModBlocks.factoryElec, BlockFactorySC.RADIATOR, 3);
    }

    private void build(World w) {
        chunks.hold(w, X - 1, Z - 1, X + S + 1, Z + S + 1);
        for (int x = X - 1; x <= X + S + 1; x++) {
            for (int z = Z - 1; z <= Z + S + 1; z++) {
                for (int y = Y - 1; y <= Y + 3; y++) {
                    boolean out = x < X || x > X + S || z < Z || z > Z + S || y < Y || y > Y + 2;
                    boolean shell = x == X || x == X + S || z == Z || z == Z + S || y == Y || y == Y + 2;
                    if (out || !shell) {
                        w.setBlockToAir(x, y, z);
                    } else {
                        w.setBlock(x, y, z, ModBlocks.factoryElec, BlockFactorySC.CASING, 3);
                    }
                }
            }
        }
        w.setBlock(X + 2, Y + 1, Z, ModBlocks.factoryElec, BlockFactorySC.CONTROLLER, 3);
        w.setBlock(X, Y + 1, Z + 2, ModBlocks.factoryElec, BlockFactorySC.ITEM_HATCH, 3);
        w.setBlock(X + S, Y + 1, Z + 2, ModBlocks.factoryElec, BlockFactorySC.FLUID_HATCH, 3);
        w.setBlock(X, Y, Z, ModBlocks.factoryElec, BlockFactorySC.SOCKET, 3);
        radiator(w, 1);
        radiator(w, 2);
        for (int k = 0; k < KINDS - 1; k++) {
            machine(w, k);
        }
        c = (TileEntityFactoryElecSC) w.getTileEntity(X + 2, Y + 1, Z);
        c.setFacing(2);
    }

    private static void machine(World w, int k) {
        MachineType t = MACHINES[k];
        w.setBlock(X + 1 + k % 3, Y + 1, Z + 1 + k / 3, BlockMachineSC.blockFor(t), BlockMachineSC.metaFor(t), 3);
    }

    private static void print(boolean ok, String s) {
        System.out.println("[SC-WORLDTEST] " + (ok ? "PASS" : "FAIL") + " " + s);
    }

    private void structure(World w) {
        c.scanForTest();
        boolean without = c.formed();
        machine(w, KINDS - 1);
        c.scanForTest();
        TileEntityFactorySocketSC socket = (TileEntityFactorySocketSC) w.getTileEntity(X, Y, Z);
        c.setEnergyStoredClient(0);
        int took = socket.receiveEnergy(ForgeDirection.DOWN, 512, 512, false);
        print(!without && c.formed() && c.hatchCount() == 2 && took == 512, "electronics factory structure: without the dicing saw " + without
                + ", formed " + c.formed() + " (bad " + c.badCount() + "), hatches " + c.hatchCount() + ", HV taken " + took);
    }

    private static ItemStack tool(SCToolType t) {
        return new ItemStack(ModItems.TOOLS.get(t));
    }

    private void feed(World w) {
        c.setInventorySlotContents(TileEntityFactorySC.FIRST_UPGRADE, new ItemStack(ModItems.upgrade, 2, UpgradeType.OVERCLOCKER.ordinal()));
        c.changeOrder(64);
        TileEntityFactoryHatchSC fluids = (TileEntityFactoryHatchSC) w.getTileEntity(X + S, Y + 1, Z + 2);
        Fluid[] all = {FluidRegistry.WATER, ModFluids.oxygen, ModFluids.photoresist, ModFluids.argon, ModFluids.developer, ModFluids.hf, ModFluids.bcl3};
        boolean filled = true;
        for (Fluid f : all) {
            filled &= fluids.fill(ForgeDirection.EAST, new FluidStack(f, 20000), true) == 16000;
        }
        int second = fluids.fill(ForgeDirection.EAST, new FluidStack(ModFluids.ph3, 1000), true),
                lava = fluids.fill(ForgeDirection.EAST, new FluidStack(FluidRegistry.LAVA, 1000), true);
        print(filled && second == 0 && lava == 0 && fluids.getTankInfo(ForgeDirection.EAST).length == TANKS, "electronics factory tanks: filled " + filled
                + ", another dopant " + second + ", lava " + lava);
        IInventory hatch = (IInventory) w.getTileEntity(X, Y + 1, Z + 2);
        ItemStack[] in = {ModItems.siliconMaterial.stackOf(SiliconMaterial.SI_INGOT), tool(SCToolType.DIAMOND_WIRE), tool(SCToolType.PHOTOMASK),
                tool(SCToolType.PHOTOMASK), tool(SCToolType.SPUTTER_TARGET_TUNGSTEN), tool(SCToolType.DIAMOND_BLADE)};
        in[0].stackSize = 6;
        int left = 0;
        for (ItemStack s : in) {
            left += com.sc.util.InvUtilSC.insert(hatch, ForgeDirection.EAST, s);
        }
        int alien = com.sc.util.InvUtilSC.insert(hatch, ForgeDirection.EAST, new ItemStack(net.minecraft.init.Blocks.iron_ore, 4)),
                more = com.sc.util.InvUtilSC.insert(hatch, ForgeDirection.EAST, tool(SCToolType.PHOTOMASK));
        print(left == 0 && alien == 4 && more == 1, "electronics factory hatch: left " + left + ", iron ore left " + alien + " of 4, a third photomask left " + more);
    }

    private int out(ItemStack what) {
        int n = 0;
        for (int i = TileEntityFactorySC.FIRST_OUT; i < TileEntityFactorySC.FIRST_FILTER; i++) {
            ItemStack s = c.getStackInSlot(i);
            n += s != null && s.isItemEqual(what) ? s.stackSize : 0;
        }
        return n;
    }

    private void check() {
        int dies = out(ModItems.siliconMaterial.stackOf(SiliconMaterial.DIE)), ingots = 0;
        for (int i = 0; i < INGOTS; i++) {
            ingots += c.getStackInSlot(i) == null ? 0 : c.getStackInSlot(i).stackSize;
        }
        NBTTagCompound t = new NBTTagCompound();
        c.writeToNBT(t);
        TileEntityFactoryElecSC copy = new TileEntityFactoryElecSC();
        copy.readFromNBT(t);
        boolean saved = copy.info(WATER) == c.info(WATER) && copy.info(I_DOPANT) == 1 && copy.info(I_ORDER) == 64;
        boolean heat = hotSeen != 0 && pauses > 0 && c.info(I_HOT) == 0 && c.info(I_SINKS) == 4;
        boolean ok = done > 0 && dies >= 64 && dies == c.info(I_MADE) && ingots > 0 && c.inWork() == 0 && saved && c.info(WATER) < 16000
                && c.info(I_YIELD) >= 45;
        print(ok, "electronics factory work: dies " + dies + " (the order of 64 done at tick " + done + "), ingots left " + ingots + " of 6, in work "
                + c.inWork() + ", wafers spoilt " + c.info(I_LOST) + ", an ingot gives " + c.info(I_YIELD) + ", water " + c.info(WATER) + ", oxygen "
                + c.info(OXYGEN) + ", argon " + c.info(ARGON) + ", photomask " + c.uses(1, false) + ", saved " + saved + (ok ? "" : " | " + c.debugState()));
        print(heat, "electronics factory heat: machines without radiators " + hotSeen + ", ticks cooling " + pauses + ", with four radiators " + c.info(I_HOT)
                + ", needed " + c.info(I_SINKS));
    }
}
