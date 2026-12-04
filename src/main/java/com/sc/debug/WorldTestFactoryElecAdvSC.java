package com.sc.debug;

import static com.sc.tileentity.TileEntityFactoryElecAdvSC.*;

import com.sc.block.BlockFactorySC;
import com.sc.block.BlockMachineSC;
import com.sc.init.ModBlocks;
import com.sc.init.ModFluids;
import com.sc.init.ModItems;
import com.sc.machine.MachineType;
import com.sc.machine.UpgradeType;
import com.sc.tileentity.TileEntityFactoryElecAdvSC;
import com.sc.tileentity.TileEntityFactorySC;
import com.sc.util.InvUtilSC;
import com.sc.util.SCToolType;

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
 * The Improved Electronics Plant (2026-12-04, -Dsc.worldtest=true; X 7000, Y 150, Z 90): without a packager it doesn't form, without a kiln -
 * does; every line makes its order exactly, a compound is enough for four chips; then the transistors' place is full - the memory chips go
 * on. Prints before the ordinary plant's last test.
 */
public class WorldTestFactoryElecAdvSC {

    private static final int X = 7000, Y = 150, Z = 90, S = 6;
    /** The machines, place by place (kinds in hex; b - the kiln), and the orders. */
    private static final String PLAN = "0112233344556789ab8";
    private static final int[] ORDER = {10, 5, 4, 4, 2, 2};
    private final WorldTestChunksSC chunks = new WorldTestChunksSC();
    private int ticks, done;
    private boolean first;
    private TileEntityFactoryElecAdvSC c;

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
        if (done == 0 && c.ordered()) {
            done = ticks;
            orders();
            full();
        }
        if (ticks == 5100) {
            check();
        }
    }

    private void build(World w) {
        chunks.hold(w, X - S, Z - S, X + 2 * S, Z + 2 * S);               // the scan tries the box to every side
        for (int x = X - 1; x <= X + S + 1; x++) {
            for (int z = Z - 1; z <= Z + S + 1; z++) {
                for (int y = Y - 1; y <= Y + 3; y++) {
                    boolean out = x < X || x > X + S || z < Z || z > Z + S || y < Y || y > Y + 2;
                    boolean shell = x == X || x == X + S || z == Z || z == Z + S || y == Y || y == Y + 2;
                    if (out || !shell) {
                        w.setBlockToAir(x, y, z);
                    } else {
                        boolean radiator = y == Y && x > X && x < X + S && z > Z && z < Z + 4;
                        w.setBlock(x, y, z, ModBlocks.factoryElecAdv, radiator ? BlockFactorySC.RADIATOR : BlockFactorySC.CASING, 3);
                    }
                }
            }
        }
        w.setBlock(X + 3, Y + 1, Z, ModBlocks.factoryElecAdv, BlockFactorySC.CONTROLLER, 3);
        w.setBlock(X, Y + 1, Z + 2, ModBlocks.factoryElecAdv, BlockFactorySC.ITEM_HATCH, 3);
        w.setBlock(X + S, Y + 1, Z + 2, ModBlocks.factoryElecAdv, BlockFactorySC.FLUID_HATCH, 3);
        w.setBlock(X, Y + 1, Z, ModBlocks.factoryElecAdv, BlockFactorySC.SOCKET, 3);
        machines(w, "ab");
        c = (TileEntityFactoryElecAdvSC) w.getTileEntity(X + 3, Y + 1, Z);
        c.setFacing(2);
    }

    /** All of the plan but the kinds of `without`. */
    private static void machines(World w, String without) {
        for (int i = 0; i < PLAN.length(); i++) {
            if (without.indexOf(PLAN.charAt(i)) < 0) {
                MachineType t = MACHINES_ADV[Character.digit(PLAN.charAt(i), 16)];
                w.setBlock(X + 1 + i % 5, Y + 1, Z + 1 + i / 5, BlockMachineSC.blockFor(t), BlockMachineSC.metaFor(t), 3);
            }
        }
    }

    private static void print(boolean ok, String s) {
        System.out.println("[SC-WORLDTEST] " + (ok ? "PASS" : "FAIL") + " " + s);
    }

    private void structure(World w) {
        c.scanForTest();
        boolean without = c.formed();
        machines(w, "b");
        c.scanForTest();
        boolean noKiln = c.formed();
        machines(w, "");
        c.scanForTest();
        print(!without && noKiln && c.formed() && c.hatchCount() == 2, "chip factory structure: without a packager " + without + ", without a kiln " + noKiln
                + ", formed " + c.formed() + " (bad " + c.badCount() + "), hatches " + c.hatchCount());
    }

    private void feed(World w) {
        c.setInventorySlotContents(TileEntityFactorySC.FIRST_UPGRADE, new ItemStack(ModItems.upgrade, 4, UpgradeType.OVERCLOCKER.ordinal()));
        for (int l = 0; l < LINES; l++) {
            c.changeOrder(l, ORDER[l]);
            if (c.info(l, INFO_ON) == 0) {
                c.toggleLine(l);
            }
        }
        Fluid[] all = {FluidRegistry.WATER, ModFluids.oxygen, ModFluids.photoresist, ModFluids.argon, ModFluids.developer, ModFluids.hf, ModFluids.ash3};
        for (Fluid f : all) {
            c.fillInput(new FluidStack(f, 16000), true);
        }
        IInventory hatch = (IInventory) w.getTileEntity(X, Y + 1, Z + 2);
        int left = 0;
        int[] materials = {M_INGOT, M_COPPER, M_POLYMER, M_ALUMINA, M_HAFNIUM, M_WAFER};
        for (int m : materials) {
            ItemStack s = c.sample(m).copy();
            s.stackSize = m == M_INGOT ? 6 : m == M_WAFER ? 3 : 40;
            left += InvUtilSC.insert(hatch, ForgeDirection.EAST, s);
        }
        SCToolType[] tools = {SCToolType.DIAMOND_WIRE, SCToolType.PHOTOMASK, SCToolType.SPUTTER_TARGET_COPPER, SCToolType.DIAMOND_BLADE,
                SCToolType.MOLD_LEAD_FRAME_3, SCToolType.MOLD_LEAD_FRAME_16, SCToolType.MOLD_LEAD_FRAME_40, SCToolType.PHOTOMASK};
        for (SCToolType t : tools) {
            left += InvUtilSC.insert(hatch, ForgeDirection.EAST, new ItemStack(ModItems.TOOLS.get(t)));
        }
        int alien = InvUtilSC.insert(hatch, ForgeDirection.EAST, new ItemStack(net.minecraft.init.Blocks.iron_ore, 4));
        boolean placed = c.getStackInSlot(M_COPPER) != null && c.getStackInSlot(M_COPPER).stackSize == 40 && c.getStackInSlot(M_WAFER) != null;
        print(left == 0 && alien == 4 && placed, "chip factory hatch: left " + left + ", iron ore left " + alien + " of 4, in their slots " + placed);
    }

    private int out(int line) {
        int n = 0;
        for (int i = TileEntityFactorySC.FIRST_OUT; i < TileEntityFactorySC.FIRST_OUT + OUTS; i++) {
            ItemStack s = c.getStackInSlot(i);
            n += s != null && s.isItemEqual(c.product(line)) ? s.stackSize : 0;
        }
        return n;
    }

    private int there(int material) {
        ItemStack s = c.getStackInSlot(material);
        return s == null ? 0 : s.stackSize;
    }

    private void orders() {
        String s = "";
        first = true;
        for (int l = 0; l < LINES; l++) {
            s += (l > 0 ? ", " : "") + out(l) + " of " + ORDER[l];
            first &= out(l) == ORDER[l];
        }
        int polymer = 40 - there(M_POLYMER), copper = 40 - there(M_COPPER);
        first &= polymer >= 4 && polymer <= 7 && copper >= 37 - 8;
        print(first, "chip factory orders: " + s + " at tick " + done + ", polymer taken " + polymer + " (13 chips), copper " + copper + ", spoilt " + c.info(I_LOST)
                + (first ? "" : " | " + c.debugState()));
    }

    /** No place for transistors: their slots are full, the others are taken. */
    private void full() {
        int[] what = {TRANSISTOR, TRANSISTOR, TRANSISTOR, MEMORY, CONTROLLER, HFO2, PROCESSORS, DIES_LINE};
        for (int i = 0; i < what.length; i++) {
            ItemStack s = c.product(what[i]).copy();
            s.stackSize = what[i] == TRANSISTOR ? 64 : 1;
            c.setInventorySlotContents(TileEntityFactorySC.FIRST_OUT + i, s);
        }
        c.setInventorySlotContents(M_COPPER, new ItemStack(c.sample(M_COPPER).getItem(), 40, c.sample(M_COPPER).getItemDamage()));
        c.changeOrder(TRANSISTOR, 4);
        c.changeOrder(MEMORY, 2);
    }

    private void check() {
        int state = c.info(TRANSISTOR, INFO_STATE) & 255;
        NBTTagCompound t = new NBTTagCompound();
        c.writeToNBT(t);
        TileEntityFactoryElecAdvSC copy = new TileEntityFactoryElecAdvSC();
        copy.readFromNBT(t);
        NBTTagCompound again = new NBTTagCompound();
        copy.writeToNBT(again);
        boolean saved = again.getCompoundTag("scFactoryElecAdv").equals(t.getCompoundTag("scFactoryElecAdv"))
                && again.getCompoundTag("scFactoryElec").equals(t.getCompoundTag("scFactoryElec"));
        boolean ok = done > 0 && state == L_FULL && out(MEMORY) == 3 && out(TRANSISTOR) == 192 && saved;
        print(ok, "chip factory full output: transistors' state " + state + ", " + out(TRANSISTOR) + " there, memory chips made " + (out(MEMORY) - 1) + " of 2, saved " + saved
                + (ok ? "" : " | " + c.debugState()));
        take();
    }

    /** «Забрать» of every operation: only what it works on and what waits for it, the materials stay. */
    private void take() {
        net.minecraftforge.common.util.FakePlayer p = net.minecraftforge.common.util.FakePlayerFactory.getMinecraft((net.minecraft.world.WorldServer) c.getWorldObj());
        c.setInventorySlotContents(M_INGOT, c.sample(M_INGOT).copy());
        int copper = there(M_COPPER), polymer = there(M_POLYMER);
        String failed = "";
        for (int node = ALL - 1; node >= 0; node--) {
            try {
                c.take(node, p);
            } catch (RuntimeException e) {
                failed += " " + node + ": " + e;
            }
        }
        print(failed.length() == 0 && there(M_COPPER) == copper && there(M_POLYMER) == polymer && there(M_INGOT) == 0,
                "chip factory take: copper " + there(M_COPPER) + " of " + copper + ", polymer " + there(M_POLYMER) + " of " + polymer + ", ingots left " + there(M_INGOT) + failed);
    }
}
