package com.sc.debug;

import static com.sc.tileentity.FactoryLinesSC.*;
import static com.sc.tileentity.TileEntityFactoryChemSC.*;

import com.sc.block.BlockFactorySC;
import com.sc.block.BlockMachineSC;
import com.sc.init.ModBlocks;
import com.sc.init.ModFluids;
import com.sc.machine.MachineType;
import com.sc.machine.UpgradeType;
import com.sc.tileentity.TileEntityFactoryChemSC;
import com.sc.tileentity.TileEntityFactoryElecSC;
import com.sc.tileentity.TileEntityFactoryHatchSC;
import com.sc.tileentity.TileEntityFactorySC;
import com.sc.util.InvUtilSC;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

/**
 * The Chemical Plant (2026-12-04, -Dsc.worldtest=true; X 7000, Y 150, Z 130): without the refinery it doesn't form; the hatches take the
 * materials and water; all seven fluids are made; the Electronics Plant against it gets them hatch to hatch; a full argon tank, a full output
 * stop the work or not, as their switches say; a pipe gets the fluid chosen; a saved plant is the same.
 */
public class WorldTestFactoryChemSC {

    private static final int X = 7000, Y = 150, Z = 130, S = TileEntityFactorySC.SIDE - 1, EX = X + S + 1;
    private final WorldTestChunksSC chunks = new WorldTestChunksSC();
    private int ticks, oxygen, resist;
    private boolean waited, plates;
    private final int[] most = new int[LINES];
    private String stood;
    private TileEntityFactoryChemSC c;
    private TileEntityFactoryElecSC e;

    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent ev) {
        World w = DimensionManager.getWorld(0);
        if (ev.phase != TickEvent.Phase.END || w == null) {
            return;
        }
        ticks++;
        if (ticks == 40) {
            chunks.hold(w, X - 1, Z - 1, EX + S + 1, Z + S + 1);
            c = (TileEntityFactoryChemSC) build(w, X, ModBlocks.factoryChem, MACHINES, MACHINES.length - 1);
            e = (TileEntityFactoryElecSC) build(w, EX, ModBlocks.factoryElec, TileEntityFactoryElecSC.MACHINES, TileEntityFactoryElecSC.KINDS);
        }
        if (ticks == 50) {
            structure(w);
        }
        if (c == null || ticks <= 50 || ticks > 3800) {
            return;
        }
        c.setEnergyStoredClient(c.getMaxEnergyStored());
        for (int l = 0; l < LINES; l++) {
            most[l] += ticks % 20 == 0 && ticks <= 2400 ? c.info(l, INFO_RATE) / 60 : 0;
        }
        if (ticks % 40 == 0) {
            hatch(w, X + 2, Z + S).fill(ForgeDirection.SOUTH, new FluidStack(FluidRegistry.WATER, 16000), true);
        }
        if (ticks == 2400) {
            work(w);
        } else if (ticks == 2650 || ticks == 2850 || ticks == 3100) {                         // what was in the machines is done by now
            c.extra()[OXYGEN] = c.extra()[RESIST] = 0;
            c.extra()[ARGON] = c.tankCapacity();
        } else if (ticks == 3000) {
            oxygen = c.info(OXYGEN);
            resist = c.info(RESIST);
            waited = c.info(0, INFO_STATE) == (L_WAIT | ARGON << 8);
            plates = c.info(2, INFO_STATE) == L_PLATES;
            stood = c.info(0, INFO_STATE) + " and " + c.info(2, INFO_STATE);
            c.own(1);
            c.own(PLATES);
        } else if (ticks == 3800) {
            check();
            dismantle(w);
        }
    }

    /**
     * A plant's controller taken off (2026-12-05, a player lost one on the server): the plain wrench in Dismantle mode puts it into the
     * inventory, a full inventory drops it at the player's feet, a pickaxe drops it where it stood - always the controller (meta 2).
     */
    private void dismantle(World w) {
        net.minecraftforge.common.util.FakePlayer p = net.minecraftforge.common.util.FakePlayerFactory.getMinecraft((net.minecraft.world.WorldServer) w);
        p.setPosition(X + 2.5, Y + 3, Z + 2.5);                              // on the roof (a loaded chunk)
        p.capabilities.isCreativeMode = false;
        java.util.Arrays.fill(p.inventory.mainInventory, null);
        ItemStack wrench = new ItemStack(com.sc.init.ModItems.WRENCHES.get(0));
        wrench.setTagCompound(new NBTTagCompound());
        wrench.getTagCompound().setInteger("WrenchMode", com.sc.item.ItemWrenchSC.MODE_DISMANTLE);
        p.inventory.mainInventory[0] = wrench;
        p.inventory.currentItem = 0;
        // the wrench, room in the inventory
        wrench.getItem().onItemUseFirst(wrench, p, w, X + 2, Y + 1, Z, 2, 0.5F, 0.5F, 0.5F);
        int got = 0;
        for (ItemStack s : p.inventory.mainInventory) {
            got += s != null && s.getItem() == Item.getItemFromBlock(ModBlocks.factoryChem) && s.getItemDamage() == BlockFactorySC.CONTROLLER ? s.stackSize : 0;
        }
        boolean gone = w.isAirBlock(X + 2, Y + 1, Z);
        print(gone && got == 1, "chemical factory controller, the wrench: block gone " + gone + ", controllers in the inventory " + got);
        // the wrench, a full inventory: at the player's feet
        for (int i = 1; i < p.inventory.mainInventory.length; i++) {
            p.inventory.mainInventory[i] = new ItemStack(Blocks.dirt, 64);
        }
        wrench.getItem().onItemUseFirst(wrench, p, w, EX + 2, Y + 1, Z, 2, 0.5F, 0.5F, 0.5F);
        boolean goneE = w.isAirBlock(EX + 2, Y + 1, Z);
        int dropped = controllersAround(w, ModBlocks.factoryElec);
        print(goneE && dropped == 1, "electronics factory controller, the wrench, a full inventory: block gone " + goneE + ", controllers on the ground " + dropped);
        // a pickaxe, the real breaking
        w.setBlock(X + 2, Y + 1, Z, ModBlocks.factoryChem, BlockFactorySC.CONTROLLER, 3);
        java.util.Arrays.fill(p.inventory.mainInventory, null);
        p.inventory.mainInventory[0] = new ItemStack(Items.diamond_pickaxe);
        p.theItemInWorldManager.tryHarvestBlock(X + 2, Y + 1, Z);
        boolean goneP = w.isAirBlock(X + 2, Y + 1, Z);
        int picked = controllersAround(w, ModBlocks.factoryChem);
        print(goneP && picked == 1, "chemical factory controller, a pickaxe: block gone " + goneP + ", controllers on the ground " + picked);
        java.util.Arrays.fill(p.inventory.mainInventory, null);
        p.capabilities.isCreativeMode = true;
    }

    private static int controllersAround(World w, Block b) {
        int n = 0;
        net.minecraft.util.AxisAlignedBB box = net.minecraft.util.AxisAlignedBB.getBoundingBox(X - 8, Y - 4, Z - 8, EX + S + 8, Y + 6, Z + 8);
        for (Object o : w.getEntitiesWithinAABB(net.minecraft.entity.item.EntityItem.class, box)) {
            ItemStack s = ((net.minecraft.entity.item.EntityItem) o).getEntityItem();
            if (s != null && s.getItem() == Item.getItemFromBlock(b) && s.getItemDamage() == BlockFactorySC.CONTROLLER) {
                n += s.stackSize;
                ((net.minecraft.entity.item.EntityItem) o).setDead();
            }
        }
        return n;
    }

    private static void print(boolean ok, String s) {
        System.out.println("[SC-WORLDTEST] " + (ok ? "PASS" : "FAIL") + " " + s);
    }

    /** A plant with its first n machines; the fluid hatches: the back wall's and those of the two plants against each other. */
    private static TileEntityFactorySC build(World w, int x0, BlockFactorySC b, MachineType[] machines, int n) {
        for (int x = x0; x <= x0 + S; x++) {
            for (int z = Z; z <= Z + S; z++) {
                for (int y = Y; y <= Y + 2; y++) {
                    boolean shell = x == x0 || x == x0 + S || z == Z || z == Z + S || y == Y || y == Y + 2;
                    w.setBlock(x, y, z, shell ? b : Blocks.air, shell ? BlockFactorySC.CASING : 0, 3);
                }
            }
        }
        w.setBlock(x0 + 2, Y + 1, Z, b, BlockFactorySC.CONTROLLER, 3);
        w.setBlock(x0 + 1, Y + 1, Z + S, b, BlockFactorySC.ITEM_HATCH, 3);
        w.setBlock(x0 + 2, Y + 1, Z + S, b, BlockFactorySC.FLUID_HATCH, 3);
        w.setBlock(x0 == X ? X + S : EX, Y + 1, Z + 2, b, BlockFactorySC.FLUID_HATCH, 3);
        w.setBlock(x0 + 1, Y, Z, b, BlockFactorySC.SOCKET, 3);
        for (int k = 0; k < n; k++) {
            machine(w, x0, machines[k], k);
        }
        TileEntityFactorySC te = (TileEntityFactorySC) w.getTileEntity(x0 + 2, Y + 1, Z);
        te.setFacing(2);
        return te;
    }

    private static void machine(World w, int x0, MachineType t, int k) {
        Block b = BlockMachineSC.blockFor(t);
        w.setBlock(x0 + 1 + k % 3, Y + 1, Z + 1 + k / 3, b, BlockMachineSC.metaFor(t), 3);
    }

    private static TileEntityFactoryHatchSC hatch(World w, int x, int z) {
        return (TileEntityFactoryHatchSC) w.getTileEntity(x, Y + 1, z);
    }

    private void structure(World w) {
        c.scanForTest();
        boolean without = c.formed();
        machine(w, X, MACHINES[MACHINES.length - 1], MACHINES.length - 1);
        c.scanForTest();
        e.scanForTest();
        print(!without && c.formed() && e.formed() && c.hatchCount() == 3, "chemical factory structure: without the refinery " + without + ", formed "
                + c.formed() + " (bad " + c.badCount() + "), the electronics one " + e.formed() + ", hatches " + c.hatchCount());
        c.setInventorySlotContents(TileEntityFactorySC.FIRST_UPGRADE, new ItemStack(com.sc.init.ModItems.upgrade, 4, UpgradeType.OVERCLOCKER.ordinal()));
        IInventory in = (IInventory) w.getTileEntity(X + 1, Y + 1, Z + S);
        int left = 0;
        for (int m = 0; m < MATERIALS; m++) {
            ItemStack s = sample(m);
            s.stackSize = 64;
            left += InvUtilSC.insert(in, ForgeDirection.SOUTH, s);
            s = sample(m);
            s.stackSize = 64;
            left += InvUtilSC.insert(in, ForgeDirection.SOUTH, s);
        }
        int alien = InvUtilSC.insert(in, ForgeDirection.SOUTH, new ItemStack(Blocks.iron_ore, 4)),
                water = hatch(w, X + 2, Z + S).fill(ForgeDirection.SOUTH, new FluidStack(FluidRegistry.WATER, 20000), true),
                lava = hatch(w, X + 2, Z + S).fill(ForgeDirection.SOUTH, new FluidStack(FluidRegistry.LAVA, 1000), true);
        print(left == 0 && alien == 4 && water == 16000 && lava == 0, "chemical factory hatches: left " + left + ", iron ore left " + alien + " of 4, water "
                + water + ", lava " + lava);
        c.toggleLine(LINES - 1);
    }

    private void work(World w) {
        StringBuilder made = new StringBuilder();
        boolean all = true, gave = true;
        for (int l = 0; l < LINES; l++) {
            all &= most[l] >= 400;
            made.append(' ').append(most[l]).append(" (").append(c.info(l, INFO_RATE)).append("/min)");
        }
        int[] tanks = new int[7];
        for (int t = 0; t < 7; t++) {
            tanks[t] = e.info(t);
            gave &= tanks[t] >= 400;
        }
        print(all, "chemical factory work: made" + made + ", needs " + c.info(P_NEED) + " EU/t, left halite " + c.stock(M_HALITE) + ", coal " + c.stock(M_COAL)
                + ", lithium " + c.stock(M_LITHIUM) + ", platinum " + c.stock(M_PLATINUM) + (all ? "" : " | " + c.debugState()));
        print(gave, "chemical factory hatch to hatch: the electronics one has " + java.util.Arrays.toString(tanks));

        w.setBlock(EX, Y + 1, Z + 2, ModBlocks.factoryElec, BlockFactorySC.CASING, 3);            // from now on nothing is taken
        TileEntityFactoryHatchSC h = hatch(w, X + 2, Z + S);
        c.extra()[CHLORINE] = 2000;
        FluidStack any = h.drain(ForgeDirection.SOUTH, 500, false), argon = new FluidStack(ModFluids.argon, 500);
        int asked = amount(h.drain(ForgeDirection.SOUTH, argon, false));
        h.setFluid(CHLORINE);
        FluidStack chosen = h.drain(ForgeDirection.SOUTH, 500, true);
        int other = amount(h.drain(ForgeDirection.SOUTH, argon, false));
        print(any == null && asked == 500 && index(chosen) == CHLORINE && chosen.amount == 500 && c.info(CHLORINE) == 1500 && other == 0,
                "chemical factory pipe: with nothing chosen " + any + ", asked for argon " + asked + ", chlorine chosen " + amount(chosen) + ", then argon " + other);

        c.own(1);                                                            // the argon waits; the plates do so from the start
        for (int i = 0; i < OUTS; i++) {
            c.setInventorySlotContents(TileEntityFactorySC.FIRST_OUT + i, new ItemStack(Blocks.cobblestone, 64));
        }
    }

    private static int amount(FluidStack f) {
        return f == null ? 0 : f.amount;
    }

    private void check() {
        boolean vents = c.info(OXYGEN) >= 1000 && c.info(ARGON) == c.tankCapacity(), thrown = c.info(RESIST) >= 500;
        print(waited && oxygen == 0 && plates && resist == 0 && vents && thrown, "chemical factory switches: the argon's full tank waits " + waited
                + " (oxygen " + oxygen + "), the plates wait " + plates + " (resist " + resist + "), states " + stood + "; vented: oxygen " + c.info(OXYGEN)
                + ", argon " + c.info(ARGON) + "; thrown away: resist " + c.info(RESIST));
        NBTTagCompound t = new NBTTagCompound();
        c.writeToNBT(t);
        TileEntityFactoryChemSC copy = new TileEntityFactoryChemSC();
        copy.readFromNBT(t);
        boolean saved = copy.info(OXYGEN) == c.info(OXYGEN) && copy.info(I_WAIT) == c.info(I_WAIT) && copy.info(I_CATALYST) == c.info(I_CATALYST);
        boolean bucket = false;
        for (ItemStack s : copy.dropsOnBreak()) {
            bucket |= s.getItem() == Items.bucket;
        }
        c.take(0, null);
        print(saved && !bucket, "chemical factory saved: " + saved + ", a bucket drops " + bucket);
    }
}
