package com.sc.debug;

import static com.sc.tileentity.FactoryLinesSC.*;
import static com.sc.tileentity.TileEntityFactoryChemAdvSC.*;

import com.sc.block.BlockFactorySC;
import com.sc.block.BlockMachineSC;
import com.sc.init.ModBlocks;
import com.sc.init.ModFluids;
import com.sc.machine.MachineType;
import com.sc.machine.UpgradeType;
import com.sc.tileentity.TileEntityFactoryChemAdvSC;
import com.sc.tileentity.TileEntityFactoryHatchSC;
import com.sc.tileentity.TileEntityFactorySC;
import com.sc.util.InvUtilSC;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidHandler;

/**
 * The Improved Chemical Plant (2026-12-06, -Dsc.worldtest=true or -Dsc.worldtest.chemadv=true; X 7900, Y 150, Z 130): without the refinery it
 * doesn't form; the store takes the eleven materials, the hatch water; every one of the 22 substances is made; «Всё, что примут» fills the
 * tank already holding oxygen and leaves the empty one; a pipe gets only what is spare (the chains inside keep theirs), «Себе» - nothing; a
 * full argon tank makes the air wait, «Сливать» with the Disposal Tank inside lets it go; a saved plant is the same.
 */
public class WorldTestFactoryChemAdvSC {

    private static final int X = 7900, Y = 150, Z = 130, S = TileEntityFactoryChemAdvSC.SIDE_ADV - 1;
    /** The machines inside: four reactors, three electrolyzers, a separator, two refineries (the last ones), the Disposal Tank. */
    private static final MachineType[] INSIDE = {MachineType.CHEM_REACTOR, MachineType.CHEM_REACTOR, MachineType.CHEM_REACTOR, MachineType.CHEM_REACTOR,
            MachineType.CHLOR_ALKALI_ELECTROLYZER, MachineType.CHLOR_ALKALI_ELECTROLYZER, MachineType.CHLOR_ALKALI_ELECTROLYZER,
            MachineType.AIR_SEPARATOR, MachineType.REFINERY, MachineType.REFINERY};
    private final WorldTestChunksSC chunks = new WorldTestChunksSC();
    private final boolean[] seen = new boolean[LINES];
    private int ticks;
    private boolean waited;
    private String stood;
    private TileEntityFactoryChemAdvSC c;

    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent ev) {
        World w = DimensionManager.getWorld(0);
        if (ev.phase != TickEvent.Phase.END || w == null) {
            return;
        }
        ticks++;
        if (ticks == 40) {
            chunks.hold(w, X - 1, Z - 1, X + S + 1, Z + S + 2);
            build(w);
        }
        if (ticks == 50) {
            structure(w);
        }
        if (c == null || ticks <= 50 || ticks > 3400) {
            return;
        }
        c.setEnergyStoredClient(c.getMaxEnergyStored());
        if (ticks % 40 == 0) {
            hatch(w, X + 2).fill(ForgeDirection.SOUTH, new FluidStack(FluidRegistry.WATER, 16000), true);
        }
        for (int l = 0; l < LINES && ticks % 10 == 0; l++) {
            seen[l] |= c.info(l + 1) > 0 || c.info(l, INFO_RATE) > 0;
        }
        if (ticks == 2400) {
            work(w);
        } else if (ticks == 2500 || ticks == 2600) {                       // what was in the separator is done by now
            c.extra()[ARGON] = c.tankCapacity();
        } else if (ticks == 2700) {
            waited = (c.info(OXYGEN - 1, INFO_STATE) & 255) == L_WAIT && c.info(OXYGEN - 1, INFO_STATE) >> 8 == ARGON;
            stood = Integer.toHexString(c.info(OXYGEN - 1, INFO_STATE));
            c.own(OWN_MODE, ARGON - 1);
            c.own(OWN_MODE, ARGON - 1);                                     // «Выдавать» - «Себе» - «Сливать»
        } else if (ticks == 3400) {
            check();
            System.out.println("[SC-WORLDTEST] CHEMADV DONE");
        }
    }

    private static void print(boolean ok, String s) {
        System.out.println("[SC-WORLDTEST] " + (ok ? "PASS" : "FAIL") + " " + s);
    }

    /** The box without the refineries; the hatches on the back wall: water and the pipe (x+2), «Всё» (x+3, x+4) with a tank behind each. */
    private void build(World w) {
        Block b = ModBlocks.factoryChemAdv;
        for (int x = X; x <= X + S; x++) {
            for (int z = Z; z <= Z + S; z++) {
                for (int y = Y; y <= Y + 2; y++) {
                    boolean shell = x == X || x == X + S || z == Z || z == Z + S || y == Y || y == Y + 2;
                    w.setBlock(x, y, z, shell ? b : Blocks.air, shell ? BlockFactorySC.CASING : 0, 3);
                }
            }
        }
        w.setBlock(X + 2, Y + 1, Z, b, BlockFactorySC.CONTROLLER, 3);
        w.setBlock(X + 1, Y + 1, Z + S, b, BlockFactorySC.ITEM_HATCH, 3);
        for (int k = 2; k <= 4; k++) {
            w.setBlock(X + k, Y + 1, Z + S, b, BlockFactorySC.FLUID_HATCH, 3);
        }
        for (int k = 3; k <= 4; k++) {
            w.setBlock(X + k, Y + 1, Z + S + 1, ModBlocks.tankSC, 0, 3);
        }
        ((IFluidHandler) w.getTileEntity(X + 3, Y + 1, Z + S + 1)).fill(ForgeDirection.NORTH, new FluidStack(ModFluids.oxygen, 1000), true);
        for (int k = 1; k <= 3; k++) {
            w.setBlock(X + k, Y, Z, b, BlockFactorySC.SOCKET, 3);
        }
        for (int k = 0; k < INSIDE.length - 2; k++) {
            machine(w, INSIDE[k], k);
        }
        w.setBlock(X + 5, Y + 1, Z + 5, ModBlocks.disposalTank, 0, 3);
        c = (TileEntityFactoryChemAdvSC) w.getTileEntity(X + 2, Y + 1, Z);
        c.setFacing(2);
    }

    private static void machine(World w, MachineType t, int k) {
        w.setBlock(X + 1 + k % 5, Y + 1, Z + 1 + k / 5, BlockMachineSC.blockFor(t), BlockMachineSC.metaFor(t), 3);
    }

    private static TileEntityFactoryHatchSC hatch(World w, int x) {
        return (TileEntityFactoryHatchSC) w.getTileEntity(x, Y + 1, Z + S);
    }

    private void structure(World w) {
        c.scanForTest();
        boolean without = c.formed();
        for (int k = INSIDE.length - 2; k < INSIDE.length; k++) {
            machine(w, INSIDE[k], k);
        }
        c.scanForTest();
        print(!without && c.formed() && c.hatchCount() == 4 && c.spills() && c.getTier() == com.sc.energy.Tier.EV,
                "improved chemical factory structure: without the refineries " + without + ", formed " + c.formed() + " (bad " + c.badCount()
                        + "), hatches " + c.hatchCount() + ", disposal " + c.spills() + ", tier " + c.getTier());
        c.setInventorySlotContents(TileEntityFactorySC.FIRST_UPGRADE, new ItemStack(com.sc.init.ModItems.upgrade, 4, UpgradeType.OVERCLOCKER.ordinal()));
        IInventory in = (IInventory) w.getTileEntity(X + 1, Y + 1, Z + S);
        int left = 0;
        for (int m = 0; m < MATERIALS; m++) {
            for (int k = 0; k < 2; k++) {
                ItemStack s = sample(m);
                s.stackSize = 64;
                left += InvUtilSC.insert(in, ForgeDirection.SOUTH, s);
            }
        }
        int alien = InvUtilSC.insert(in, ForgeDirection.SOUTH, new ItemStack(Blocks.iron_ore, 4)),
                water = hatch(w, X + 2).fill(ForgeDirection.SOUTH, new FluidStack(FluidRegistry.WATER, 20000), true),
                lava = hatch(w, X + 2).fill(ForgeDirection.SOUTH, new FluidStack(FluidRegistry.LAVA, 1000), true);
        print(left == 0 && alien == 4 && water == 20000 && lava == 0 && c.stock(M_TITANIUM) == 128 && c.tankCapacity() == TANK_BASE,
                "improved chemical factory hatches: left " + left + ", iron ore left " + alien + " of 4, water " + water + ", lava " + lava
                        + ", titanium " + c.stock(M_TITANIUM) + ", tanks " + c.tankCapacity());
    }

    private static int held(World w, int x, int f) {
        FluidTankInfo[] t = ((IFluidHandler) w.getTileEntity(x, Y + 1, Z + S + 1)).getTankInfo(ForgeDirection.NORTH);
        int n = 0;
        for (int i = 0; t != null && i < t.length; i++) {
            n += t[i] != null && t[i].fluid != null && index(t[i].fluid) == f ? t[i].fluid.amount : 0;
        }
        return n;
    }

    private void work(World w) {
        StringBuilder made = new StringBuilder();
        boolean all = true;
        for (int l = 0; l < LINES; l++) {
            all &= seen[l];
            made.append(' ').append(l + 1).append(seen[l] ? ":" : ":NO ").append(c.info(l + 1));
        }
        print(all, "improved chemical factory work: made" + made + ", needs " + c.info(P_NEED) + " EU/t" + (all ? "" : " | " + c.debugState()));
        int oxygen = held(w, X + 3, OXYGEN), empty = held(w, X + 4, OXYGEN) + held(w, X + 4, HYDROGEN) + held(w, X + 4, DIESEL);
        print(oxygen > 1000 && empty == 0, "improved chemical factory «all they take»: the oxygen tank " + oxygen + ", the empty one " + empty);

        TileEntityFactoryHatchSC h = hatch(w, X + 2);
        c.toggleOff();                                                       // nothing moves while the pipe is tried
        c.extra()[DIESEL] = 3000;
        c.extra()[HYDROGEN] = 2500;
        FluidStack any = h.drain(ForgeDirection.SOUTH, 500, false);
        h.setFluid(DIESEL);
        FluidStack diesel = h.drain(ForgeDirection.SOUTH, 500, true);
        h.setFluid(HYDROGEN);
        FluidStack hydrogen = h.drain(ForgeDirection.SOUTH, 2000, true);
        c.own(OWN_MODE, DIESEL - 1);                                         // «Себе»
        h.setFluid(DIESEL);
        FluidStack own = h.drain(ForgeDirection.SOUTH, 500, false);
        c.own(OWN_MODE, DIESEL - 1);
        c.own(OWN_MODE, DIESEL - 1);                                         // back to «Выдавать»
        print(any == null && amount(diesel) == 500 && c.info(DIESEL) == 2500 && amount(hydrogen) == 500 && own == null,
                "improved chemical factory pipe: nothing chosen " + amount(any) + ", diesel " + amount(diesel) + ", hydrogen over the reserve "
                        + amount(hydrogen) + " of 2500, «own» " + amount(own));
        c.toggleOff();
        c.extra()[OXYGEN] = 0;
        c.extra()[ARGON] = c.tankCapacity();
    }

    private static int amount(FluidStack f) {
        return f == null ? 0 : f.amount;
    }

    private void check() {
        int keep = c.info(ARGON - 1, INFO_ORDER) * 1000;
        boolean poured = c.info(ARGON) < keep + 2000 && c.info(ARGON - 1, INFO_MODE) == MODE_SPILL;          // the last run may have come since
        print(waited && poured, "improved chemical factory full argon: the air waits " + waited + " (state " + stood + "), poured off to "
                + c.info(ARGON) + " of the stock " + keep + ", oxygen " + c.info(OXYGEN));
        NBTTagCompound t = new NBTTagCompound();
        c.writeToNBT(t);
        TileEntityFactoryChemAdvSC copy = new TileEntityFactoryChemAdvSC();
        copy.readFromNBT(t);
        copy.recountForTest();
        boolean saved = copy.info(OXYGEN) == c.info(OXYGEN) && copy.info(ARGON - 1, INFO_MODE) == MODE_SPILL && copy.info(I_CATALYST) == c.info(I_CATALYST);
        boolean bucket = false;
        for (ItemStack s : copy.dropsOnBreak()) {
            bucket |= s.getItem() == net.minecraft.init.Items.bucket;
        }
        print(saved && !bucket, "improved chemical factory saved: " + saved + ", a bucket drops " + bucket);
        boolean me = TileEntityFactoryChemAdvSC.isMeClass("extracells.tileentity.TileEntityFluidInterface")
                && TileEntityFactoryChemAdvSC.isMeClass("appeng.tile.networking.TileCableBus");
        boolean notMe = !TileEntityFactoryChemAdvSC.isMeClass(c.getClass().getName())
                && !TileEntityFactoryChemAdvSC.isMeClass("com.sc.tileentity.TileEntityTankSC");
        print(me && notMe, "improved chemical factory «All» hatch: ME fluid entries (Extra Cells, AE2) take any fluid " + me
                + ", the mod's own blocks are not ME " + notMe);
    }
}
