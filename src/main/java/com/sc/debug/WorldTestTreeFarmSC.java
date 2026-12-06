package com.sc.debug;

import com.sc.init.ModBlocks;
import com.sc.tileentity.TileEntityTreeFarmSC;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.block.Block;
import net.minecraft.block.BlockSapling;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;

/**
 * The Tree Farm in a world (2026-12-06, -Dsc.worldtest=true or -Dsc.worldtest.treefarm=true; the Overworld, X 7600.., Y 150, grass
 * platforms in the air): an oak forest - planted, bone-mealed, grown by the test, felled whole (logs and leaves, nothing left hanging),
 * planted again, a log pillar placed by a player and a cobblestone block left alone; birch with the Shears module - the leaves come as
 * blocks; dark oak - 2 x 2 squares on every other spot, felled; IC2 rubber with the Tapping module (when IC2 is there) - never felled, resin.
 */
public class WorldTestTreeFarmSC {

    private static final int X = 7600, Y = 150, Z = 0, STEP = 40;
    private static final int GROW_AT = 700, CHECK_AT = 1700;
    private int ticks, grownOak, grownBirch, grownDark, grownRubber, fertBefore;
    private TileEntityTreeFarmSC oak, birch, dark, rubber;
    private final WorldTestChunksSC chunks = new WorldTestChunksSC();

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
        if (ticks == 50) {
            chunks.hold(w, X - 16, Z - 16, X + 3 * STEP + 16, Z + 16);
            oak = field(w, X);
            oak.setInventorySlotContents(0, new ItemStack(Blocks.sapling, 32, 0));
            oak.setInventorySlotContents(TileEntityTreeFarmSC.FIRST_FERT, new ItemStack(Items.dye, 64, 15));
            for (int y = Y; y < Y + 3; y++) {                               // a player's log pillar on a spot: never felled
                w.setBlock(X + 2, y, Z - 4, Blocks.log, 0, 2);
                com.sc.item.PlacedChunksSC.mark(w, X + 2, y, Z - 4);
            }
            w.setBlock(X + 3, Y, Z + 3, Blocks.cobblestone, 0, 2);         // something built between the spots
            w.setBlock(X + 1, Y, Z, Blocks.chest, 0, 3);                   // the output pushed into it: big oaks fill 9 slots
            birch = field(w, X + STEP);
            birch.treeButton(TileEntityTreeFarmSC.T_BIRCH);
            birch.setInventorySlotContents(0, new ItemStack(Blocks.sapling, 4, 2));
            birch.setInventorySlotContents(TileEntityTreeFarmSC.FIRST_UPGRADE_SLOT,
                    new ItemStack(com.sc.init.ModItems.upgrade, 1, com.sc.machine.UpgradeType.TREE_SHEARS.ordinal()));
            dark = field(w, X + 2 * STEP);
            dark.treeButton(TileEntityTreeFarmSC.T_DARK_OAK);
            dark.setInventorySlotContents(0, new ItemStack(Blocks.sapling, 64, 5));
            if (TileEntityTreeFarmSC.hasRubber()) {
                rubber = field(w, X + 3 * STEP);
                rubber.treeButton(TileEntityTreeFarmSC.T_RUBBER);
                ItemStack rs = ic2.api.item.IC2Items.getItem("rubberSapling").copy();
                rs.stackSize = 8;
                rubber.setInventorySlotContents(0, rs);
                rubber.setInventorySlotContents(TileEntityTreeFarmSC.FIRST_UPGRADE_SLOT,
                        new ItemStack(com.sc.init.ModItems.upgrade, 1, com.sc.machine.UpgradeType.TREE_TAP.ordinal()));
            }
        }
        if (ticks == GROW_AT) {
            fertBefore = oak.doneFertilised;
            oak.setInventorySlotContents(TileEntityTreeFarmSC.FIRST_FERT, null);    // no more bone meal: the regrowth stays saplings
            grownOak = grow(w, X);
            grownBirch = grow(w, X + STEP);
            grownDark = grow(w, X + 2 * STEP);
            if (rubber != null) {
                grownRubber = grow(w, X + 3 * STEP);
            }
        }
        if (ticks > 50 && ticks < CHECK_AT + 50) {
            for (TileEntityTreeFarmSC t : new TileEntityTreeFarmSC[]{oak, birch, dark, rubber}) {
                if (t != null) {
                    t.setEnergyStoredClient(t.getMaxEnergyStored());
                }
            }
        }
        if (ticks == CHECK_AT) {
            check(w);
        }
    }

    /** The farm at (x, Y, Z) on a 21 x 21 grass platform, air above it, switched on. */
    private static TileEntityTreeFarmSC field(World w, int x) {
        for (int dx = -10; dx <= 10; dx++) {
            for (int dz = -10; dz <= 10; dz++) {
                for (int y = Y; y < Y + 36; y++) {
                    w.setBlockToAir(x + dx, y, Z + dz);
                }
                w.setBlock(x + dx, Y - 1, Z + dz, Blocks.grass, 0, 2);
                w.setBlock(x + dx, Y - 2, Z + dz, Blocks.dirt, 0, 2);
            }
        }
        w.setBlock(x, Y, Z, ModBlocks.treeFarm, 0, 3);
        TileEntityTreeFarmSC t = (TileEntityTreeFarmSC) w.getTileEntity(x, Y, Z);
        t.setPowerOn(true);
        return t;
    }

    /** Every sapling of the field grown into a tree (a few tries each: the generator may refuse); the trees counted. */
    private static int grow(World w, int cx) {
        for (int k = 0; k < 4; k++) {
            for (int dx = -4; dx <= 4; dx++) {
                for (int dz = -4; dz <= 4; dz++) {
                    Block b = w.getBlock(cx + dx, Y, Z + dz);
                    if (b instanceof BlockSapling) {
                        ((BlockSapling) b).func_149878_d(w, cx + dx, Y, Z + dz, w.rand);
                    }
                }
            }
        }
        int n = 0;
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                Block b = w.getBlock(cx + dx, Y, Z + dz), up = w.getBlock(cx + dx, Y + 1, Z + dz);
                if ((com.sc.item.SawLogicSC.isLog(b, w.getBlockMetadata(cx + dx, Y, Z + dz)) || com.sc.item.SawLogicSC.rubber(b))
                        && (com.sc.item.SawLogicSC.isLog(up, w.getBlockMetadata(cx + dx, Y + 1, Z + dz)) || com.sc.item.SawLogicSC.rubber(up))
                        && !com.sc.item.PlacedChunksSC.placed(w, cx + dx, Y, Z + dz)) {
                    n++;
                }
            }
        }
        return n;
    }

    /** Natural logs and leaves still standing over the field (and round it, where crowns reach). */
    private static int[] left(World w, int cx) {
        int logs = 0, leaves = 0;
        for (int dx = -8; dx <= 8; dx++) {
            for (int dz = -8; dz <= 8; dz++) {
                for (int y = Y; y < Y + 35; y++) {
                    Block b = w.getBlock(cx + dx, y, Z + dz);
                    if (com.sc.item.SawLogicSC.isLog(b, w.getBlockMetadata(cx + dx, y, Z + dz))
                            && !com.sc.item.PlacedChunksSC.placed(w, cx + dx, y, Z + dz)) {
                        logs++;
                    } else if (b.getMaterial() == net.minecraft.block.material.Material.leaves) {
                        leaves++;
                    }
                }
            }
        }
        return new int[]{logs, leaves};
    }

    private static int count(TileEntityTreeFarmSC t, Item it, int from, int to) {
        int n = 0;
        for (int i = from; i < to; i++) {
            ItemStack s = t.getStackInSlot(i);
            n += s != null && s.getItem() == it ? s.stackSize : 0;
        }
        return n;
    }

    /** What the chest beside the oak farm got. */
    private static int chestCount(World w, Item it) {
        net.minecraft.inventory.IInventory c = (net.minecraft.inventory.IInventory) w.getTileEntity(X + 1, Y, Z);
        int n = 0;
        for (int i = 0; i < c.getSizeInventory(); i++) {
            ItemStack s = c.getStackInSlot(i);
            n += s != null && s.getItem() == it ? s.stackSize : 0;
        }
        return n;
    }

    private void check(World w) {
        int out0 = TileEntityTreeFarmSC.FIRST_OUT, out1 = TileEntityTreeFarmSC.FIRST_OUT + TileEntityTreeFarmSC.OUT_SLOTS;
        Item log = Item.getItemFromBlock(Blocks.log), log2 = Item.getItemFromBlock(Blocks.log2), sap = Item.getItemFromBlock(Blocks.sapling);
        Item leaves = Item.getItemFromBlock(Blocks.leaves), leaves2 = Item.getItemFromBlock(Blocks.leaves2);
        // the oaks
        int[] lo = left(w, X);
        int logsOut = count(oak, log, out0, out1) + chestCount(w, log), saplingsKept = count(oak, sap, 0, TileEntityTreeFarmSC.SAPLING_SLOTS);
        boolean pillar = true;
        for (int y = Y; y < Y + 3; y++) {
            pillar &= w.getBlock(X + 2, y, Z - 4) == Blocks.log;
        }
        boolean kept = pillar && w.getBlock(X + 3, Y, Z + 3) == Blocks.cobblestone;
        int saplingsNow = 0;
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                saplingsNow += w.getBlock(X + dx, Y, Z + dz) == Blocks.sapling ? 1 : 0;
            }
        }
        boolean okO = fertBefore >= 5 && grownOak >= 10 && oak.doneTrees >= grownOak * 2 / 3 && oak.doneLogs >= 4 * grownOak
                && oak.doneLeaves >= 10 * grownOak && logsOut >= oak.doneLogs - 3 && lo[0] == 0 && lo[1] <= grownOak && kept
                && saplingsNow >= 20 && oak.donePlanted >= 23 + grownOak - 2;
        System.out.println("[SC-WORLDTEST] " + (okO ? "PASS" : "FAIL") + " treefarm oak: fertilised " + fertBefore + ", grown by the test "
                + grownOak + ", felled " + oak.doneTrees + " (logs " + oak.doneLogs + ", leaves " + oak.doneLeaves + "), logs out " + logsOut
                + ", left standing logs " + lo[0] + " leaves " + lo[1] + ", pillar / cobblestone kept " + kept + ", planted "
                + oak.donePlanted + ", saplings in the field " + saplingsNow + ", kept " + saplingsKept + ", status " + oak.getStatus());
        // the birches with the Shears
        int[] lb = left(w, X + STEP);
        int leafBlocks = count(birch, leaves, out0, out1) + count(birch, leaves2, out0, out1);
        boolean okB = grownBirch >= 2 && birch.doneTrees >= 1 && leafBlocks >= 15 * grownBirch && lb[0] == 0 && lb[1] <= grownBirch
                && count(birch, log, out0, out1) >= 4 * grownBirch;
        System.out.println("[SC-WORLDTEST] " + (okB ? "PASS" : "FAIL") + " treefarm birch + shears: grown " + grownBirch + ", felled "
                + birch.doneTrees + ", leaf blocks out " + leafBlocks + ", birch logs out " + count(birch, log, out0, out1)
                + ", left logs " + lb[0] + " leaves " + lb[1] + ", status " + birch.getStatus());
        // dark oak: squares on (-4, -4), (-4, 0), (0, -4) only (the farm's own spot skipped)
        int squares = 0, stray = 0;
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                if (w.getBlock(X + 2 * STEP + dx, Y, Z + dz) == Blocks.sapling) {
                    boolean inSquare = (dx == -4 || dx == -3 || dx == 0 || dx == 1) && (dz == -4 || dz == -3 || dz == 0 || dz == 1)
                            && !(dx >= 0 && dz >= 0);
                    squares += inSquare ? 1 : 0;
                    stray += inSquare ? 0 : 1;
                }
            }
        }
        int[] ld = left(w, X + 2 * STEP);
        boolean okD = grownDark >= 2 && dark.doneTrees >= 1 && count(dark, log2, out0, out1) >= 2 * grownDark && ld[0] == 0
                && ld[1] <= grownDark && squares == 12 && stray == 0;
        System.out.println("[SC-WORLDTEST] " + (okD ? "PASS" : "FAIL") + " treefarm dark oak: grown " + grownDark + ", felled "
                + dark.doneTrees + " (logs " + dark.doneLogs + "), dark oak logs out " + count(dark, log2, out0, out1) + ", left logs "
                + ld[0] + " leaves " + ld[1] + ", saplings in squares " + squares + " / 12, stray " + stray + ", status " + dark.getStatus());
        // IC2 rubber with the Tapping module
        if (rubber == null) {
            System.out.println("[SC-WORLDTEST] SKIP treefarm rubber: no IC2");
        } else {
            Block wood = Block.getBlockFromItem(ic2.api.item.IC2Items.getItem("rubberWood").getItem());
            int standing = 0;
            for (int dx = -4; dx <= 4; dx++) {
                for (int dz = -4; dz <= 4; dz++) {
                    standing += w.getBlock(X + 3 * STEP + dx, Y, Z + dz) == wood ? 1 : 0;
                }
            }
            int resin = count(rubber, ic2.api.item.IC2Items.getItem("resin").getItem(), out0, out1);
            boolean okR = grownRubber >= 3 && standing >= grownRubber && rubber.doneTrees == 0 && rubber.doneTapped >= 1 && resin >= 1;
            System.out.println("[SC-WORLDTEST] " + (okR ? "PASS" : "FAIL") + " treefarm rubber + tapping: grown " + grownRubber
                    + ", standing " + standing + ", felled " + rubber.doneTrees + ", tapped " + rubber.doneTapped + ", resin out " + resin
                    + ", status " + rubber.getStatus());
        }
        for (int f = 0; f < 3; f++) {                                   // where the logs still stand, if any
            StringBuilder b = new StringBuilder();
            int cx = X + f * STEP, n = 0;
            for (int dx = -8; dx <= 8 && n < 12; dx++) {
                for (int dz = -8; dz <= 8 && n < 12; dz++) {
                    for (int y = Y; y < Y + 35 && n < 12; y++) {
                        if (com.sc.item.SawLogicSC.isLog(w.getBlock(cx + dx, y, Z + dz), w.getBlockMetadata(cx + dx, y, Z + dz))
                                && !com.sc.item.PlacedChunksSC.placed(w, cx + dx, y, Z + dz)) {
                            b.append(" (").append(dx).append(',').append(y - Y).append(',').append(dz).append(')');
                            n++;
                        }
                    }
                }
            }
            if (n > 0) {
                System.out.println("[SC-WORLDTEST] treefarm field " + f + " logs left at" + b);
            }
        }
        System.out.println("[SC-WORLDTEST] TREEFARM DONE");
    }
}
