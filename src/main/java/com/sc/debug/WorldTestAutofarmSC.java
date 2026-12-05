package com.sc.debug;

import com.sc.init.ModBlocks;
import com.sc.tileentity.TileEntityAutofarmSC;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

/**
 * The Autofarm in a world (2026-12-05, -Dsc.worldtest=true or -Dsc.worldtest.farm=true; the Overworld, X 7400.., Y 150, a grass
 * platform in the air): a 9 x 9 wheat field - hoed, the water source under the farm, planted, bone-mealed, harvested, the seeds kept,
 * a stone block and a cobblestone «building» left alone; a 13 x 13 field by shares (wheat : carrots 1 : 1) - four water sources drawn
 * from a tank beside it, wheat in the first rows, carrots in the last, no potatoes; sugar cane - ditches, the cane beside them, cut when grown.
 */
public class WorldTestAutofarmSC {

    private static final int X = 7400, Y = 150, Z = 0, STEP = 40;
    private static final int CHECK_AT = 2100;
    private int ticks, grown;
    private TileEntityAutofarmSC wheat, shares, reeds;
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
            chunks.hold(w, X - 16, Z - 16, X + 2 * STEP + 16, Z + 16);
            wheat = field(w, X);
            wheat.setInventorySlotContents(0, new ItemStack(Items.wheat_seeds, 16));
            wheat.setInventorySlotContents(TileEntityAutofarmSC.FIRST_FERT, new ItemStack(Items.dye, 64, 15));
            for (int k = 0; k < 2; k++) {
                wheat.pourBucket();
            }
            w.setBlock(X + 3, Y - 1, Z + 3, Blocks.stone, 0, 2);            // stone in the field: never dug
            w.setBlock(X - 3, Y, Z - 3, Blocks.cobblestone, 0, 2);          // something built on the grass: left alone
            shares = field(w, X + STEP);
            shares.setInventorySlotContents(TileEntityAutofarmSC.FIRST_UPGRADE_SLOT,
                    new ItemStack(com.sc.init.ModItems.upgrade, 1, com.sc.machine.UpgradeType.FARM_RANGE.ordinal()));
            shares.setMode(TileEntityAutofarmSC.MODE_SHARES);
            shares.changeShare(0, 5 - shares.getShare(0));
            shares.changeShare(1, 5 - shares.getShare(1));
            shares.changeShare(2, -shares.getShare(2));
            shares.setInventorySlotContents(0, new ItemStack(Items.wheat_seeds, 64));
            shares.setInventorySlotContents(1, new ItemStack(Items.wheat_seeds, 64));
            shares.setInventorySlotContents(2, new ItemStack(Items.carrot, 64));
            shares.setInventorySlotContents(3, new ItemStack(Items.carrot, 64));
            w.setBlock(X + STEP, Y, Z - 1, ModBlocks.tankSC, 0, 3);           // the tank beside it, north
            ((net.minecraftforge.fluids.IFluidHandler) w.getTileEntity(X + STEP, Y, Z - 1))
                    .fill(net.minecraftforge.common.util.ForgeDirection.UNKNOWN, new FluidStack(FluidRegistry.WATER, 8000), true);
            reeds = field(w, X + 2 * STEP);
            reeds.cropButton(TileEntityAutofarmSC.CROP_REED);
            reeds.setInventorySlotContents(0, new ItemStack(Items.reeds, 64));
        }
        if (reeds != null && ticks > 50 && ticks < CHECK_AT) {
            reeds.pourBucket();                                            // the ditches take a lot: kept topped up
        }
        if (ticks == CHECK_AT - 300 && reeds != null) {
            for (int dx = -4; dx <= 4; dx++) {                              // the cane "grown": a second block on each
                for (int dz = -4; dz <= 4; dz++) {
                    if (w.getBlock(X + 2 * STEP + dx, Y, Z + dz) == Blocks.reeds) {
                        w.setBlock(X + 2 * STEP + dx, Y + 1, Z + dz, Blocks.reeds, 0, 2);
                        grown++;
                    }
                }
            }
        }
        if (ticks > 50 && ticks < CHECK_AT + 50) {
            for (TileEntityAutofarmSC t : new TileEntityAutofarmSC[]{wheat, shares, reeds}) {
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
    private static TileEntityAutofarmSC field(World w, int x) {
        for (int dx = -10; dx <= 10; dx++) {
            for (int dz = -10; dz <= 10; dz++) {
                for (int y = Y; y < Y + 4; y++) {
                    w.setBlockToAir(x + dx, y, Z + dz);
                }
                w.setBlock(x + dx, Y - 1, Z + dz, Blocks.grass, 0, 2);
                w.setBlock(x + dx, Y - 2, Z + dz, Blocks.dirt, 0, 2);
                w.setBlock(x + dx, Y + 5, Z + dz, Blocks.glass, 0, 2);   // a roof: no snow, no ice in a cold biome
            }
        }
        w.setBlock(x, Y, Z, ModBlocks.autofarm, 0, 3);
        TileEntityAutofarmSC t = (TileEntityAutofarmSC) w.getTileEntity(x, Y, Z);
        t.setPowerOn(true);
        return t;
    }

    private void check(World w) {
        // the wheat field
        int seeds = 0;
        for (int i = 0; i < TileEntityAutofarmSC.SEED_SLOTS; i++) {
            ItemStack s = wheat.getStackInSlot(i);
            seeds += s != null && s.getItem() == Items.wheat_seeds ? s.stackSize : 0;
        }
        int out = 0;
        for (int i = TileEntityAutofarmSC.FIRST_OUT; i < TileEntityAutofarmSC.FIRST_OUT + TileEntityAutofarmSC.OUT_SLOTS; i++) {
            ItemStack s = wheat.getStackInSlot(i);
            out += s != null && s.getItem() == Items.wheat ? s.stackSize : 0;
        }
        boolean left = w.getBlock(X + 3, Y - 1, Z + 3) == Blocks.stone && w.getBlock(X - 3, Y, Z - 3) == Blocks.cobblestone
                && (w.getBlock(X - 3, Y - 1, Z - 3) == Blocks.grass || w.getBlock(X - 3, Y - 1, Z - 3) == Blocks.dirt) && w.getBlock(X + 5, Y - 1, Z) == Blocks.grass;
        boolean water = w.getBlock(X, Y - 1, Z).getMaterial() == net.minecraft.block.material.Material.water && wheat.doneWatered == 1;
        boolean okW = wheat.doneHoed >= 70 && water && wheat.donePlanted >= 16 && wheat.doneFertilised >= 10 && wheat.doneHarvested >= 1
                && out >= 1 && left;
        System.out.println("[SC-WORLDTEST] " + (okW ? "PASS" : "FAIL") + " autofarm wheat: hoed " + wheat.doneHoed + ", watered "
                + wheat.doneWatered + " (under the farm " + (w.getBlock(X, Y - 1, Z) == Blocks.water) + "), planted " + wheat.donePlanted
                + ", fertilised " + wheat.doneFertilised + ", harvested " + wheat.doneHarvested + ", wheat out " + out + ", seeds kept "
                + seeds + ", stone / building left " + left + ", status " + wheat.getStatus());
        // the shares field: 13 x 13, the four water cells, wheat in the north rows, carrots in the south, no potatoes
        int x0 = X + STEP - 6, z0 = Z - 6, wheatN = 0, carrotS = 0, potato = 0, wrong = 0, waterN = 0;
        for (int i = 0; i < 13; i++) {
            for (int j = 0; j < 13; j++) {
                Block a = w.getBlock(x0 + i, Y, z0 + j);
                if (w.getBlock(x0 + i, Y - 1, z0 + j).getMaterial() == net.minecraft.block.material.Material.water) {
                    waterN++;
                }
                if (a == Blocks.potatoes) {
                    potato++;
                } else if (a == Blocks.wheat) {
                    wheatN += j < 6 ? 1 : 0;
                    wrong += j > 6 ? 1 : 0;
                } else if (a == Blocks.carrots) {
                    carrotS += j > 6 ? 1 : 0;
                    wrong += j < 6 ? 1 : 0;
                }
            }
        }
        boolean okS = waterN == 4 && shares.doneWatered == 4 && wheatN >= 40 && carrotS >= 40 && potato == 0 && wrong == 0
                && shares.zoneSize() == 13;
        System.out.println("[SC-WORLDTEST] " + (okS ? "PASS" : "FAIL") + " autofarm shares: water sources " + waterN + " (placed "
                + shares.doneWatered + ", tank " + shares.getWater() + "), wheat in the north rows " + wheatN + ", carrots in the south "
                + carrotS + ", potatoes " + potato + ", out of place " + wrong + ", hoed " + shares.doneHoed + ", planted "
                + shares.donePlanted + ", field " + shares.zoneSize() + ", status " + shares.getStatus());
        map(w, X, 4, wheat);
        map(w, X + STEP, 6, shares);
        // the sugar cane: ditches in columns 1, 4, 7, the cane beside them on grass (no farmland), the grown blocks cut
        int rx = X + 2 * STEP, ditch = 0, cane = 0, farmland = 0, cut = 0;
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                boolean wet = w.getBlock(rx + dx, Y - 1, Z + dz).getMaterial() == net.minecraft.block.material.Material.water;
                ditch += wet && TileEntityAutofarmSC.isReedDitch(dx + 4) ? 1 : 0;
                cane += w.getBlock(rx + dx, Y, Z + dz) == Blocks.reeds ? 1 : 0;
                farmland += w.getBlock(rx + dx, Y - 1, Z + dz) == Blocks.farmland ? 1 : 0;
                cut += w.getBlock(rx + dx, Y + 1, Z + dz) == Blocks.reeds ? 0 : 1;
            }
        }
        int reedOut = 0;
        for (int i = 0; i < TileEntityAutofarmSC.FIRST_UPGRADE_SLOT; i++) {
            ItemStack s = reeds.getStackInSlot(i);
            reedOut += s != null && s.getItem() == Items.reeds ? s.stackSize : 0;
        }
        boolean okR = ditch >= 26 && cane >= 40 && farmland == 0 && grown >= 30 && cut == 81 && reeds.doneHarvested >= grown
                && reedOut >= 64 - cane + grown;
        System.out.println("[SC-WORLDTEST] " + (okR ? "PASS" : "FAIL") + " autofarm sugar cane: ditch water " + ditch + ", cane " + cane
                + ", farmland " + farmland + ", grown by the test " + grown + ", cut " + reeds.doneHarvested + " (none left above " + (cut == 81)
                + "), cane in the farm " + reedOut + ", status " + reeds.getStatus());
        map(w, rx, 4, reeds);
        System.out.println("[SC-WORLDTEST] AUTOFARM DONE");
    }

    /** The field as letters (the ground / the crop): w water, = farmland, g grass, d dirt, s stone; W wheat, C carrot, P potato, # other. */
    private static void map(World w, int cx, int h, TileEntityAutofarmSC t) {
        StringBuilder b = new StringBuilder("[SC-WORLDTEST] autofarm map at " + cx + ", mayTend centre " + t.mayTend(cx, Y - 1, Z) + ":");
        for (int dz = -h; dz <= h; dz++) {
            b.append("\n  ");
            for (int dx = -h; dx <= h; dx++) {
                Block g = w.getBlock(cx + dx, Y - 1, Z + dz), a = w.getBlock(cx + dx, Y, Z + dz);
                char cg = g == Blocks.water ? 'w' : g == Blocks.farmland ? '=' : g == Blocks.grass ? 'g' : g == Blocks.dirt ? 'd' : g == Blocks.stone ? 's' : '?';
                char ca = a == Blocks.wheat ? 'W' : a == Blocks.carrots ? 'C' : a == Blocks.potatoes ? 'P' : a.isAir(w, cx + dx, Y, Z + dz) ? '.' : '#';
                b.append(cg).append(ca).append(' ');
            }
        }
        System.out.println(b);
    }
}
