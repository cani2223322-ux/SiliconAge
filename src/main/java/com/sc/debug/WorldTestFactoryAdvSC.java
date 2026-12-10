package com.sc.debug;

import static com.sc.tileentity.TileEntityFactoryAdvSC.*;

import com.sc.block.BlockFactorySC;
import com.sc.block.BlockMachineSC;
import com.sc.energy.Tier;
import com.sc.init.ModBlocks;
import com.sc.init.ModItems;
import com.sc.machine.MachineType;
import com.sc.machine.UpgradeType;
import com.sc.tileentity.TileEntityFactoryAdvSC;
import com.sc.tileentity.TileEntityFactoryHatchSC;
import com.sc.tileentity.TileEntityFactorySC;
import com.sc.tileentity.TileEntityFactorySocketSC;
import com.sc.util.Material;
import com.sc.util.OreEntry;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.init.Items;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

/**
 * The Improved Ore Processing Plant (2026-12-03, -Dsc.worldtest=true; X 6800, Y 150, Z 60): a 7 x 3 x 7 box with every machine inside and a
 * Disposal Tank. It forms; the socket takes HV; ilmenite, magnesite, halite, coal and water make titanium until the order is done; iron
 * and coal - steel; bauxite with its line off - aluminium dust, no ingots. Prints before the ordinary plant's last test.
 */
public class WorldTestFactoryAdvSC {

    private static final int X = 6800, Y = 150, Z = 60, S = SIDE_ADV - 1;
    private final WorldTestChunksSC chunks = new WorldTestChunksSC();
    private int ticks, done;
    private TileEntityFactoryAdvSC c;
    /** 2026-12-09: a second plant, no kiln, magnesium ingots instead of magnesite (X2: 20 blocks east). */
    private static final int X2 = X + 20;
    private TileEntityFactoryAdvSC c2;

    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent e) {
        World w = DimensionManager.getWorld(0);
        if (e.phase != TickEvent.Phase.END || w == null) {
            return;
        }
        ticks++;
        if (ticks == 40) {
            build(w);
            c2 = build(w, X2, true);                          // no kiln: titanium mustn't need one
        }
        if (ticks == 50) {
            structure(w);
            feed(w);
            feedIngots(w);
        }
        if (c2 != null && ticks == 2500) {
            feedMagnesium(w);                                // after the ilmenite has filled the line (the 2026-12-09 deadlock)
        }
        if (c2 != null && ticks > 50 && ticks < 5200) {
            c2.setEnergyStoredClient(c2.getMaxEnergyStored());
        }
        if (c2 != null && ticks == 5100) {
            checkIngots();
        }
        if (c != null && ticks > 50 && ticks < 5200) {
            c.setEnergyStoredClient(c.getMaxEnergyStored());
            if (done == 0 && (c.info(TITANIUM, INFO_STATE) & 255) == L_DONE) {
                done = ticks;
            }
        }
        if (c != null && ticks == 5100) {
            check();
        }
    }

    private void build(World w) {
        c = build(w, X, false);
    }

    private TileEntityFactoryAdvSC build(World w, int X, boolean noKiln) {
        chunks.hold(w, X - 1, Z - 1, X + S + 1, Z + S + 1);
        for (int x = X - 1; x <= X + S + 1; x++) {
            for (int z = Z - 1; z <= Z + S + 1; z++) {
                for (int y = Y - 1; y <= Y + 3; y++) {
                    boolean out = x < X || x > X + S || z < Z || z > Z + S || y < Y || y > Y + 2;
                    boolean shell = x == X || x == X + S || z == Z || z == Z + S || y == Y || y == Y + 2;
                    if (out || !shell) {
                        w.setBlockToAir(x, y, z);
                    } else {
                        w.setBlock(x, y, z, ModBlocks.factoryAdv, BlockFactorySC.CASING, 3);
                    }
                }
            }
        }
        w.setBlock(X + 3, Y + 1, Z, ModBlocks.factoryAdv, BlockFactorySC.CONTROLLER, 3);
        w.setBlock(X, Y + 1, Z + 3, ModBlocks.factoryAdv, BlockFactorySC.ITEM_HATCH, 3);
        w.setBlock(X + S, Y + 1, Z + 3, ModBlocks.factoryAdv, BlockFactorySC.FLUID_HATCH, 3);
        w.setBlock(X, Y, Z, ModBlocks.factoryAdv, BlockFactorySC.SOCKET, 3);
        for (int k = 0; k < KINDS * 2; k++) {
            if (noKiln && k % KINDS == K_KILN) {
                continue;
            }
            MachineType t = typeOf(k % KINDS);
            w.setBlock(X + 1 + k % 5, Y + 1, Z + 1 + k / 5, BlockMachineSC.blockFor(t), BlockMachineSC.metaFor(t), 3);
        }
        w.setBlock(X + 5, Y + 1, Z + 5, ModBlocks.disposalTank, 0, 3);
        TileEntityFactoryAdvSC made = (TileEntityFactoryAdvSC) w.getTileEntity(X + 3, Y + 1, Z);
        made.setFacing(2);
        return made;
    }

    /** No kiln, no magnesite: ilmenite, our and the dictionary's magnesium ingots, halite, coal, water - titanium all the same. */
    private void feedIngots(World w) {
        c2.scanForTest();
        c2.setInventorySlotContents(TileEntityFactorySC.FIRST_UPGRADE, new ItemStack(ModItems.upgrade, 8, UpgradeType.OVERCLOCKER.ordinal()));
        c2.changeOrder(TITANIUM, 8);
        ((TileEntityFactoryHatchSC) w.getTileEntity(X2 + S, Y + 1, Z + 3)).fill(ForgeDirection.EAST, new FluidStack(FluidRegistry.WATER, 16000), true);
        IInventory hatch = (IInventory) w.getTileEntity(X2, Y + 1, Z + 3);
        ItemStack[] in = {ore(OreEntry.ILMENITE, 64), ore(OreEntry.ILMENITE, 64), ore(OreEntry.ILMENITE, 64), ore(OreEntry.HALITE, 32), new ItemStack(Items.coal, 64)};
        int left = 0;
        for (ItemStack s : in) {
            left += com.sc.util.InvUtilSC.insert(hatch, ForgeDirection.EAST, s);
        }
        System.out.println("[SC-WORLDTEST] " + (left == 0 && c2.formed() ? "PASS" : "FAIL") + " improved factory without a kiln: formed "
                + c2.formed() + ", hatch left " + left + ", the titanium line " + c2.info(TITANIUM, INFO_STATE));
    }

    /** The magnesium comes when the titanium line is already full of ilmenite waiting for it. */
    private void feedMagnesium(World w) {
        IInventory hatch = (IInventory) w.getTileEntity(X2, Y + 1, Z + 3);
        ItemStack mg = ModItems.ingot.stackOf(Material.MAGNESIUM);
        int first = TileEntityFactoryAdvSC.FIRST_MAGNESIUM;
        mg.stackSize = 64;
        int left = com.sc.util.InvUtilSC.insert(hatch, ForgeDirection.EAST, mg.copy());
        boolean hatchOk = left == 0 && c2.getStackInSlot(first) != null && c2.getStackInSlot(first).stackSize == 64;
        ItemStack offer = mg.copy();
        boolean gatewayOk = c2.meInputRoom(offer) == 64;
        c2.meOffer(offer);
        gatewayOk &= offer.stackSize == 0 && c2.meMaterialStock(6) == 128 && c2.meInputRoom(mg) == 0;
        offer = mg.copy();
        c2.meOffer(offer);
        gatewayOk &= offer.stackSize == 64 && !c2.isItemValidForSlot(first, new ItemStack(Items.coal))
                && !c2.isItemValidForSlot(0, mg);
        net.minecraft.nbt.NBTTagCompound saved = new net.minecraft.nbt.NBTTagCompound();
        c2.writeToNBT(saved);
        TileEntityFactoryAdvSC restored = new TileEntityFactoryAdvSC();
        restored.readFromNBT(saved);
        System.out.println("[SC-WORLDTEST] " + (hatchOk && gatewayOk && restored.meMaterialStock(6) == 128 ? "PASS" : "FAIL")
                + " magnesium reserve: hatch, ME offer, capacity, slot filter and NBT");
        // Leave one ingot in the first slot. Finishing the order requires the second slot as well.
        c2.decrStackSize(first, 63);
    }

    private void checkIngots() {
        int ti = 0;
        for (int i = TileEntityFactorySC.FIRST_OUT; i < TileEntityFactorySC.FIRST_FILTER; i++) {
            ItemStack s = c2.getStackInSlot(i);
            ti += s != null && s.isItemEqual(ModItems.ingot.stackOf(Material.TITANIUM)) ? s.stackSize : 0;
        }
        boolean ok = ti >= 8 && c2.getStackInSlot(TileEntityFactoryAdvSC.FIRST_MAGNESIUM) == null && c2.meMaterialStock(6) < 64;
        System.out.println("[SC-WORLDTEST] " + (ok ? "PASS" : "FAIL") + " improved factory, magnesium ingots and no kiln: titanium " + ti
                + ", states " + c2.info(TITANIUM, INFO_STATE) + " " + c2.info(MAGNESIUM, INFO_STATE) + (ok ? "" : " - " + c2.debugState()));
    }

    private void structure(World w) {
        c.scanForTest();
        TileEntityFactorySocketSC socket = (TileEntityFactorySocketSC) w.getTileEntity(X, Y, Z);
        c.setEnergyStoredClient(0);
        int took = socket.receiveEnergy(ForgeDirection.DOWN, 512, 512, false);
        boolean ok = c.formed() && c.stageCount(TI_BLAST) == 2 && c.hatchCount() == 2 && took == 512 && c.getTier() == Tier.HV;
        System.out.println("[SC-WORLDTEST] " + (ok ? "PASS" : "FAIL") + " improved factory structure: formed " + c.formed() + " (bad " + c.badCount()
                + "), blast furnaces " + c.stageCount(TI_BLAST) + ", hatches " + c.hatchCount() + ", HV taken " + took);
    }

    private static ItemStack ore(OreEntry e, int n) {
        return new ItemStack(ModBlocks.oreSC, n, e.meta());
    }

    private void feed(World w) {
        c.setInventorySlotContents(TileEntityFactorySC.FIRST_UPGRADE, new ItemStack(ModItems.upgrade, 8, UpgradeType.OVERCLOCKER.ordinal()));
        c.toggleLine(STEEL);
        c.toggleLine(ALUMINIUM);
        c.changeOrder(TITANIUM, 16);
        ((TileEntityFactoryHatchSC) w.getTileEntity(X + S, Y + 1, Z + 3)).fill(ForgeDirection.EAST, new FluidStack(FluidRegistry.WATER, 16000), true);
        IInventory hatch = (IInventory) w.getTileEntity(X, Y + 1, Z + 3);
        ItemStack[] in = {ore(OreEntry.ILMENITE, 12), ore(OreEntry.MAGNESITE, 32), ore(OreEntry.HALITE, 24), new ItemStack(Items.coal, 48),
                ore(OreEntry.BAUXITE, 4), new ItemStack(Items.iron_ingot, 8)};
        int left = 0;
        for (ItemStack s : in) {
            left += com.sc.util.InvUtilSC.insert(hatch, ForgeDirection.EAST, s);
        }
        System.out.println("[SC-WORLDTEST] " + (left == 0 ? "PASS" : "FAIL") + " improved factory hatch: left " + left);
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
        int ti = out(ModItems.ingot.stackOf(Material.TITANIUM)), steel = out(ModItems.ingot.stackOf(Material.STEEL)),
                dust = out(ModItems.dust.stackOf(Material.ALUMINIUM)), al = out(ModItems.ingot.stackOf(Material.ALUMINIUM));
        boolean ok = ti >= 16 && done > 0 && steel == 8 && dust >= 4 && al == 0;
        StringBuilder all = new StringBuilder();
        for (int i = TileEntityFactorySC.FIRST_OUT; i < TileEntityFactorySC.FIRST_FILTER; i++) {
            ItemStack s = c.getStackInSlot(i);
            all.append(s == null ? "" : s.stackSize + " " + s.getUnlocalizedName() + "; ");
        }
        System.out.println("[SC-WORLDTEST] " + (ok ? "PASS" : "FAIL") + " improved factory lines: titanium " + ti + " (the order done at tick " + done
                + "), steel " + steel + " of 8 iron, bauxite with its line off - dust " + dust + ", ingots " + al + ", in work " + c.inWork()
                + ", states " + (c.info(TITANIUM, INFO_STATE)) + " " + c.info(STEEL, INFO_STATE) + " " + c.info(MAGNESIUM, INFO_STATE)
                + ", lye " + c.outTank().getFluidAmount() + (ok ? "" : " | " + all + " - " + c.debugState()));
    }
}
