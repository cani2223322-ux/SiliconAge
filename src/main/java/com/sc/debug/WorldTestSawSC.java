package com.sc.debug;

import java.util.Arrays;

import com.sc.init.ModItems;
import com.sc.item.ItemSawSC;
import com.sc.item.PlacedChunksSC;
import com.sc.item.SawLogicSC;
import com.sc.util.ArmorGasSC;
import com.sc.util.SawFeature;
import com.sc.util.SawType;
import com.sc.util.ToolLevelSC;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;

/**
 * Saws in a world (2026-12-06, -Dsc.worldtest=true or -Dsc.worldtest.saw=true; the Overworld, X 7600, Y 200, in the air, cleared after):
 * a fake player's Exo saw fells a 5-log oak with its leaves at one hit, a player-placed log touching the trunk stays, the magnet puts
 * the logs into the inventory; mowing 3x3 takes the grass and leaves the wheat.
 */
public class WorldTestSawSC {

    private static final int X = 7600, Y = 200, Z = 0;
    private int ticks;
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
        if (ticks == 20) {
            chunks.hold(w, X - 8, Z - 8, X + 8, Z + 8);
        }
        if (ticks == 40) {
            try {
                run(w);
            } catch (Throwable t) {
                System.out.println("[SC-WORLDTEST] FAIL saw: " + t);
                t.printStackTrace();
            }
            clear(w);
            PlacedChunksSC.forget(w, X + 1, Y + 1, Z);
            chunks.releaseAll();
            System.out.println("[SC-WORLDTEST] SAW DONE");
        }
    }

    private static void run(World w) {
        clear(w);
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                w.setBlock(X + dx, Y - 1, Z + dz, Blocks.dirt, 0, 2);
            }
        }
        for (int dy = 0; dy < 5; dy++) {
            w.setBlock(X, Y + dy, Z, Blocks.log, 0, 2);
        }
        int leaves = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dy = 4; dy <= 5; dy++) {
                    if (w.isAirBlock(X + dx, Y + dy, Z + dz)) {
                        w.setBlock(X + dx, Y + dy, Z + dz, Blocks.leaves, 0, 2);
                        leaves++;
                    }
                }
            }
        }
        w.setBlock(X + 1, Y + 1, Z, Blocks.log, 0, 2);      // a "house" log touching the trunk, placed by a player
        PlacedChunksSC.mark(w, X + 1, Y + 1, Z);
        FakePlayer fp = FakePlayerFactory.getMinecraft((net.minecraft.world.WorldServer) w);
        fp.setPosition(X + 2.5, Y, Z + 2.5);
        Arrays.fill(fp.inventory.mainInventory, null);
        ItemStack saw = new ItemStack(ModItems.SAWS.get(SawType.EXO));
        ItemSawSC.setCharge(saw, SawType.EXO.maxCharge);
        fp.inventory.mainInventory[0] = saw;
        fp.inventory.currentItem = 0;
        boolean cut = SawLogicSC.cut(fp, saw, X, Y, Z);
        int logsLeft = 0, leavesLeft = 0, logsGot = 0;
        for (int dy = 0; dy < 6; dy++) {
            logsLeft += w.getBlock(X, Y + dy, Z) == Blocks.log ? 1 : 0;
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    leavesLeft += w.getBlock(X + dx, Y + dy, Z + dz) == Blocks.leaves ? 1 : 0;
                }
            }
        }
        for (ItemStack s : fp.inventory.mainInventory) {
            logsGot += s != null && s.getItem() == Item.getItemFromBlock(Blocks.log) ? s.stackSize : 0;
        }
        boolean house = w.getBlock(X + 1, Y + 1, Z) == Blocks.log;
        int spent = SawType.EXO.maxCharge - ItemSawSC.chargeOf(saw);
        report(cut && logsLeft == 0 && leavesLeft == 0 && house && logsGot == 5 && spent > 0,
                "saw felling: an oak of 5 logs and " + leaves + " leaves at one hit (left " + logsLeft + " / " + leavesLeft
                        + "), the placed log stays (" + house + "), logs in the inventory " + logsGot + ", " + spent + " EU spent");
        // mowing: grass around, wheat in the corner stays
        w.setBlock(X + 1, Y + 1, Z, Blocks.air, 0, 2);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                w.setBlock(X + dx, Y, Z + dz, Blocks.tallgrass, 1, 2);
            }
        }
        w.setBlock(X + 1, Y - 1, Z + 1, Blocks.farmland, 0, 2);
        w.setBlock(X + 1, Y, Z + 1, Blocks.wheat, 0, 2);
        ItemSawSC.setEnabled(saw, SawFeature.MOW_3X3, true);
        SawLogicSC.cut(fp, saw, X, Y, Z);
        int grass = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                grass += w.getBlock(X + dx, Y, Z + dz) == Blocks.tallgrass ? 1 : 0;
            }
        }
        boolean wheat = w.getBlock(X + 1, Y, Z + 1) == Blocks.wheat;
        report(grass == 0 && wheat, "saw mowing 3x3: grass left " + grass + ", the wheat stays (" + wheat + ")");
        Arrays.fill(fp.inventory.mainInventory, null);
        try {
            singular(w, fp);
        } finally {
            Arrays.fill(fp.inventory.mainInventory, null);
            Arrays.fill(fp.inventory.armorInventory, null);
        }
    }

    /** The Singular saw in the Singular armour (argon, SM in its tanks): gravitational felling, the vortex, the trunk grab. */
    private static void singular(World w, FakePlayer fp) {
        clear(w);
        ground(w);
        for (int t = 0; t < 4; t++) {
            ItemStack piece = new ItemStack(ModItems.ARMOR.get(com.sc.util.ArmorSuit.SINGULAR)[t]);
            ArmorGasSC.setAmount(piece, ArmorGasSC.Gas.ARGON, 1000);
            ArmorGasSC.setAmount(piece, ArmorGasSC.Gas.SINGULAR_MATTER, 1000);
            fp.setCurrentItemOrArmor(4 - t, piece);
        }
        ItemStack saw = new ItemStack(ModItems.SAWS.get(SawType.SINGULAR));
        ItemSawSC.setCharge(saw, SawType.SINGULAR.maxCharge);
        ToolLevelSC.setLevel(saw, 3);
        ItemSawSC.setEnabled(saw, SawFeature.MAGNET, true);
        fp.inventory.mainInventory[0] = saw;
        fp.inventory.currentItem = 0;
        fp.setPosition(X + 0.5, Y, Z - 3.5);
        // gravitational felling: two 3-log trees 4 apart, one cut takes both, argon 1 mB a tree
        ItemSawSC.setEnabled(saw, SawFeature.GRAV_FELL, true);
        for (int dy = 0; dy < 3; dy++) {
            w.setBlock(X - 2, Y + dy, Z, Blocks.log, 0, 2);
            w.setBlock(X + 2, Y + dy, Z, Blocks.log, 0, 2);
        }
        int ar = ArmorGasSC.suitAmount(fp, ArmorGasSC.Gas.ARGON);
        SawLogicSC.cut(fp, saw, X - 2, Y, Z);
        int left = 0;
        for (int dy = 0; dy < 3; dy++) {
            left += (w.getBlock(X - 2, Y + dy, Z) == Blocks.log ? 1 : 0) + (w.getBlock(X + 2, Y + dy, Z) == Blocks.log ? 1 : 0);
        }
        int arUsed = ar - ArmorGasSC.suitAmount(fp, ArmorGasSC.Gas.ARGON);
        report(left == 0 && arUsed == 2, "Singular saw gravitational felling: both trees at one cut (logs left " + left + "), argon " + arUsed + " mB");
        ItemSawSC.setEnabled(saw, SawFeature.GRAV_FELL, false);
        // the vortex 5x5: grass, flowers and a log go, the dirt and a placed log stay
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                w.setBlock(X + dx, Y, Z + dz, dx == 0 && dz == 0 ? Blocks.log : (dx + dz) % 2 == 0 ? Blocks.tallgrass : Blocks.red_flower, 1, 2);
            }
        }
        w.setBlock(X + 1, Y + 1, Z + 1, Blocks.log, 0, 2);
        PlacedChunksSC.mark(w, X + 1, Y + 1, Z + 1);
        ItemSawSC.setVortexSize(saw, 5);
        Arrays.fill(fp.inventory.mainInventory, 1, fp.inventory.mainInventory.length, null);   // the felled logs out
        SawLogicSC.cut(fp, saw, X, Y, Z);
        int plants = 0;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                plants += w.isAirBlock(X + dx, Y, Z + dz) ? 0 : 1;
            }
        }
        boolean dirt = w.getBlock(X, Y - 1, Z) == Blocks.dirt, house = w.getBlock(X + 1, Y + 1, Z + 1) == Blocks.log;
        int got = 0;
        for (ItemStack s : fp.inventory.mainInventory) {
            got += s != null && s != saw ? s.stackSize : 0;
        }
        report(plants == 0 && dirt && house && got == 0, "Singular saw vortex 5x5: plants left " + plants + ", dirt stays (" + dirt
                + "), the placed log stays (" + house + "), no drops (" + got + ")");
        w.setBlock(X + 1, Y + 1, Z + 1, Blocks.air, 0, 2);
        PlacedChunksSC.forget(w, X + 1, Y + 1, Z + 1);
        ItemSawSC.setVortexSize(saw, 0);
        // the trunk grab: a tree 3 blocks ahead, the player looking at it
        for (int dy = 0; dy < 4; dy++) {
            w.setBlock(X, Y + dy, Z, Blocks.log, 0, 2);
        }
        fp.setPositionAndRotation(X + 0.5, Y, Z - 2.5, 0F, 0F);
        int sm = ArmorGasSC.suitAmount(fp, ArmorGasSC.Gas.SINGULAR_MATTER);
        SawLogicSC.trunkGrab(fp);
        int trunk = 0;
        for (int dy = 0; dy < 4; dy++) {
            trunk += w.getBlock(X, Y + dy, Z) == Blocks.log ? 1 : 0;
        }
        int smUsed = sm - ArmorGasSC.suitAmount(fp, ArmorGasSC.Gas.SINGULAR_MATTER);
        report(trunk == 0 && smUsed == SawFeature.TRUNK_GRAB.gasMb(), "Singular saw trunk grab: the tree 3 blocks ahead felled (logs left " + trunk
                + "), SM " + smUsed + " mB");
    }

    private static void ground(World w) {
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                w.setBlock(X + dx, Y - 1, Z + dz, Blocks.dirt, 0, 2);
            }
        }
    }

    private static void report(boolean ok, String what) {
        System.out.println("[SC-WORLDTEST] " + (ok ? "PASS" : "FAIL") + " " + what);
    }

    private static void clear(World w) {
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                for (int dy = -1; dy <= 9; dy++) {
                    w.setBlock(X + dx, Y + dy, Z + dz, Blocks.air, 0, 2);
                }
            }
        }
    }
}
