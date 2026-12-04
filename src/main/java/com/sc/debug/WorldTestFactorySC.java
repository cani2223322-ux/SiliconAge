package com.sc.debug;

import com.sc.block.BlockFactorySC;
import com.sc.block.BlockMachineSC;
import com.sc.init.ModBlocks;
import com.sc.init.ModItems;
import com.sc.machine.MachineType;
import com.sc.machine.UpgradeType;
import com.sc.tileentity.TileEntityFactoryHatchSC;
import com.sc.tileentity.TileEntityFactorySC;
import com.sc.tileentity.TileEntityFactorySocketSC;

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
 * a cobblestone passes through; «Выгрузить в сундуки» fills the chest. Then the modules: HV into a socket with a Transformer (accepted,
 * nothing blows up; without one it isn't offered), the Puller takes iron ore (not the cobblestone) out of the chest, the Ejector gives the
 * ingots back, overclockers shorten the jobs, the Tank Extension and the Energy Storage add room. At the end the switch, the last stage
 * and «Забрать».
 */
public class WorldTestFactorySC {

    private static final int X = 6800, Y = 150, Z = 0, ORES = 2, MORE = 8;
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
        if (ticks == 2) {
            listen(w);
        }
        if (ticks == 40) {
            build(w);
        }
        if (ticks == 50) {
            structure(w);
        }
        if (ticks == 51) {
            socketsFeed(w);
        }
        if (ticks == 55) {
            socketsCheck();
        }
        if (ticks == 60) {
            feed(w);
        }
        if (c != null && ticks > 60 && ticks < 5300) {
            c.setEnergyStoredClient(c.getMaxEnergyStored());
        }
        if (ticks == 2900) {
            check(w);
        }
        if (c != null && ticks == 5200) {
            checkModules(w);
        }
    }

    /** The plants' sounds the world played, how many times each. */
    private final java.util.Map<String, Integer> heard = new java.util.TreeMap<String, Integer>();

    /** By the arguments, not by names: those are obfuscated in the game. */
    private void listen(World w) {
        w.addWorldAccess((net.minecraft.world.IWorldAccess) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{net.minecraft.world.IWorldAccess.class}, new java.lang.reflect.InvocationHandler() {
                    @Override
                    public Object invoke(Object p, java.lang.reflect.Method m, Object[] a) {
                        if (a != null && a.length > 0 && a[0] instanceof String && (((String) a[0]).contains(":machine.factory")
                                || ((String) a[0]).endsWith(":machine.done"))) {
                            String s = ((String) a[0]).substring(((String) a[0]).indexOf(':') + 1);
                            heard.put(s, heard.containsKey(s) ? heard.get(s) + 1 : 1);
                        }
                        return m.getReturnType() == boolean.class ? Boolean.FALSE : null;
                    }
                }));
    }

    private int fed;

    /** Two sockets, a line each; the casing and the controller take nothing. */
    private void socketsFeed(World w) {
        c.setEnergyStoredClient(0);
        fed = socket(w, 0).receiveEnergy(ForgeDirection.DOWN, 128, 100, false) + socket(w, 4).receiveEnergy(ForgeDirection.DOWN, 32, 30, false);
    }

    private void socketsCheck() {
        boolean ok = fed == 130 && c.getEnergyStored() == 130 && !c.isEnergySink()
                && !(c.getWorldObj().getTileEntity(X + 1, Y, Z) instanceof com.sc.energy.TileEntityEnergyBase);
        System.out.println("[SC-WORLDTEST] " + (ok ? "PASS" : "FAIL") + " factory sockets: two lines gave " + fed + ", the plant has "
                + c.getEnergyStored());
    }

    private static TileEntityFactorySocketSC socket(World w, int dx) {
        return (TileEntityFactorySocketSC) w.getTileEntity(X + dx, Y, Z);
    }

    private final WorldTestChunksSC chunks = new WorldTestChunksSC();

    private void build(World w) {
        chunks.hold(w, X - 3, Z - 3, X + 7, Z + 7);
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
        w.setBlock(X, Y, Z, ModBlocks.factory, BlockFactorySC.SOCKET, 3);
        w.setBlock(X + 4, Y, Z, ModBlocks.factory, BlockFactorySC.SOCKET, 3);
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
        ore.stackSize = com.sc.util.InvUtilSC.insert((IInventory) ih, ForgeDirection.EAST, ore);
        ItemStack cobble = new ItemStack(Blocks.cobblestone, 1);
        cobble.stackSize = com.sc.util.InvUtilSC.insert((IInventory) ih, ForgeDirection.EAST, cobble);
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
        for (int i = 0; i < chest.getSizeInventory(); i++) {
            chest.setInventorySlotContents(i, null);
        }
        modules(w, chest);
    }

    private void run(int n) {
        for (int i = 0; i < n; i++) {
            c.setEnergyStoredClient(c.getMaxEnergyStored());
            c.updateEntity();
        }
    }

    /** Switched off - the ore lies; «До дроблёной руды» - crushed ore comes out; «Забрать» - the ore worked on and waiting is the player's. */
    private void controls(World w) {
        for (int i = 0; i < TileEntityFactorySC.SLOTS; i++) {
            c.setInventorySlotContents(i, null);
        }
        c.toggleOff();
        c.setInventorySlotContents(0, new ItemStack(Blocks.iron_ore, 4));
        run(40);
        boolean off = c.status() == TileEntityFactorySC.S_OFF && c.inWork() == 0 && c.getStackInSlot(0).stackSize == 4;
        c.toggleOff();
        while (c.last() != TileEntityFactorySC.ST_CRUSH) {
            c.cycleLast();
        }
        run(4000);
        int crushed = 0, other = 0;
        for (int i = TileEntityFactorySC.FIRST_OUT; i < TileEntityFactorySC.FIRST_FILTER; i++) {
            ItemStack s = c.getStackInSlot(i);
            if (s != null && TileEntityFactorySC.hasOrePrefix(s, "crushed")) {
                crushed += s.stackSize;
            } else if (s != null) {
                other += s.stackSize;
            }
        }
        net.minecraft.entity.player.EntityPlayer p = net.minecraftforge.common.util.FakePlayerFactory.getMinecraft((net.minecraft.world.WorldServer) w);
        java.util.Arrays.fill(p.inventory.mainInventory, null);
        c.setInventorySlotContents(0, new ItemStack(Blocks.iron_ore, 20));
        run(3);
        int working = c.inWork();
        c.take(TileEntityFactorySC.ST_CRUSH, p);
        int got = 0;
        for (ItemStack s : p.inventory.mainInventory) {
            got += s == null ? 0 : s.stackSize;
        }
        System.out.println("[SC-WORLDTEST] " + (heard.size() == 6 ? "PASS" : "FAIL") + " factory sounds: " + heard);
        boolean ok = off && crushed >= 8 && working > 0 && got == 20 && c.inWork() == 0;
        System.out.println("[SC-WORLDTEST] " + (ok ? "PASS" : "FAIL") + " factory controls: off - lies " + off + ", 4 ores to crushed only -> "
                + crushed + " (+" + other + " other), taken " + got + " of 20 (" + working + " were in work, left " + c.inWork() + ")");
    }

    private static ItemStack module(UpgradeType t, int n) {
        return new ItemStack(ModItems.upgrade, n, t.ordinal());
    }

    private void modules(World w, IInventory chest) {
        TileEntityFactorySocketSC part = socket(w, 0);
        int before = part.receiveEnergy(ForgeDirection.DOWN, 512, 512, true), buffer = c.getMaxEnergyStored();
        c.setInventorySlotContents(TileEntityFactorySC.FIRST_UPGRADE, module(UpgradeType.TRANSFORMER, 1));
        int after = part.receiveEnergy(ForgeDirection.DOWN, 512, 512, false);
        boolean stands = w.getTileEntity(X, Y, Z) == part;
        c.setInventorySlotContents(TileEntityFactorySC.FIRST_UPGRADE, module(UpgradeType.ENERGY_STORAGE, 2));
        int more = c.getMaxEnergyStored() - buffer;
        c.setInventorySlotContents(TileEntityFactorySC.FIRST_UPGRADE, module(UpgradeType.TANK_EXTENSION, 1));
        int tank = c.tankCapacity();
        boolean refuses = !c.isItemValidForSlot(TileEntityFactorySC.FIRST_UPGRADE, module(UpgradeType.OVERDRIVE, 1))
                && !c.isItemValidForSlot(TileEntityFactorySC.FIRST_UPGRADE, new ItemStack(Blocks.iron_ore));
        boolean ok = before == 0 && after == 512 && stands && more == 20000 && tank == 24000 && refuses;
        System.out.println("[SC-WORLDTEST] " + (ok ? "PASS" : "FAIL") + " factory modules: HV taken without / with a Transformer " + before
                + " / " + after + ", the block stands " + stands + ", +" + more + " EU, tank " + tank + ", others refused " + refuses);
        c.setInventorySlotContents(TileEntityFactorySC.FIRST_UPGRADE, module(UpgradeType.OVERCLOCKER, 4));
        c.setInventorySlotContents(TileEntityFactorySC.FIRST_UPGRADE + 1, module(UpgradeType.PULLER, 1));
        c.setInventorySlotContents(TileEntityFactorySC.FIRST_UPGRADE + 2, module(UpgradeType.EJECTOR, 1));
        chest.setInventorySlotContents(0, new ItemStack(Blocks.iron_ore, MORE));
        chest.setInventorySlotContents(1, new ItemStack(Blocks.cobblestone, 5));
    }

    /** With four overclockers (time x0.24) the chest's ore is through by now - at the machines' own pace it isn't. */
    private void checkModules(World w) {
        IInventory chest = (IInventory) w.getTileEntity(X - 1, Y + 1, Z + 2);
        int ingots = 0, ore = 0, cobble = 0;
        for (int i = 0; i < chest.getSizeInventory(); i++) {
            ItemStack s = chest.getStackInSlot(i);
            if (s != null) {
                ingots += s.getItem() == Items.iron_ingot ? s.stackSize : 0;
                ore += s.getItem() == net.minecraft.item.Item.getItemFromBlock(Blocks.iron_ore) ? s.stackSize : 0;
                cobble += s.getItem() == net.minecraft.item.Item.getItemFromBlock(Blocks.cobblestone) ? s.stackSize : 0;
            }
        }
        boolean ok = ingots >= MORE * 2 && ore == 0 && cobble == 5 && c.processed() == ORES + MORE && c.inWork() == 0;
        System.out.println("[SC-WORLDTEST] " + (ok ? "PASS" : "FAIL") + " factory puller and ejector: " + MORE + " ores in the chest -> "
                + ingots + " ingots, ore left " + ore + ", cobble left alone " + cobble + ", processed " + c.processed() + ", kinds of by-products "
                + c.byKinds().size() + " of " + c.byproducts() + (ok ? "" : " - " + c.debugState()));
        controls(w);
        for (int x = X - 3; x <= X + 7; x++) {
            for (int z = Z - 3; z <= Z + 7; z++) {
                for (int y = Y - 1; y <= Y + 4; y++) {
                    w.setBlockToAir(x, y, z);
                }
            }
        }
        c = null;
        chunks.releaseAll();
    }
}
