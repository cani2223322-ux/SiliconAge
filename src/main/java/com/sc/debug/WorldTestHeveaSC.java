package com.sc.debug;

import java.util.Random;

import com.sc.block.BlockHeveaTapSC;
import com.sc.block.BlockLatexCupSC;
import com.sc.block.BlockMachineSC;
import com.sc.init.ModBlocks;
import com.sc.init.ModItems;
import com.sc.machine.MachineType;
import com.sc.machine.UpgradeType;
import com.sc.tileentity.TileEntityMachineSC;
import com.sc.worldgen.WorldGenHeveaSC;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * The hevea and its plantation (2026-12-02, -Dsc.worldtest=true; the Overworld, X 6600.., Y 150, a grass platform in the
 * air): a small and a big tree grown by the generator (trunk, cuts, leaves within decay reach), a cut tapped (latex once,
 * then dry), a cup filling from a cut; then a Plantation Controller with a grown tree, saplings and bone meal - it takes
 * the latex, plants and feeds; with the felling module it fells the tree into its outputs.
 */
public class WorldTestHeveaSC {

    private static final int X = 6600, Y = 150, Z = 0, PX = X + 40;
    private int ticks;
    private TileEntityMachineSC m;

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
            trees(w);
        }
        if (ticks == 60) {
            plantationStart(w);
            protection(w);
        }
        if (m != null && ticks > 60 && ticks < 1200) {
            m.setEnergyStoredClient(m.getMaxEnergyStored());
        }
        if (ticks == 700) {
            plantationCheck(w);
            m.setInventorySlotContents(TileEntityMachineSC.FIRST_UPGRADE_SLOT, ModItems.upgrade.stackOf(UpgradeType.FARM_FELLING));
        }
        if (ticks == 1150) {
            fellingCheck(w);
        }
    }

    private static void platform(World w, int x0, int z0, int size) {
        for (int x = x0; x < x0 + size; x++) {
            for (int z = z0; z < z0 + size; z++) {
                for (int y = Y; y < Y + 24; y++) {
                    w.setBlockToAir(x, y, z);
                }
                w.setBlock(x, Y - 1, z, Blocks.grass, 0, 2);
            }
        }
    }

    private final WorldTestChunksSC chunks = new WorldTestChunksSC();

    private void trees(World w) {
        chunks.hold(w, X - 6, Z - 6, X + 30, Z + 30);
        chunks.hold(w, PX - 7, Z - 7, PX + 7, Z + 7);
        platform(w, X - 4, Z - 4, 30);
        Random rand = new Random(7);
        boolean small = WorldGenHeveaSC.small(true).generate(w, rand, X, Y, Z);
        boolean big = WorldGenHeveaSC.big(true).generate(w, rand, X + 14, Y, Z + 14);
        String why = big ? "" : " - refused: " + WorldGenHeveaSC.lastRefusal;
        int[] s = count(w, X - 4, Z - 4, 13), b = count(w, X + 8, Z + 8, 16);
        boolean ok = small && big && s[0] >= 8 && s[1] >= 1 && s[1] <= 3 && s[2] >= 15 && b[0] >= 4 * 13 && b[1] >= 3 && b[1] <= 8
                && b[2] >= 60;
        System.out.println("[SC-WORLDTEST] " + (ok ? "PASS" : "FAIL") + " hevea trees: small grown " + small + " (logs " + s[0] + ", cuts "
                + s[1] + ", leaves " + s[2] + "), big grown " + big + " (logs " + b[0] + ", cuts " + b[1] + ", leaves " + b[2] + ")" + why);
        dump(w, X - 5, Z - 5, 32);
        // a cut of the small tree: the tap's harvest - latex once, then dry
        int[] cut = findCut(w, X, Z);
        if (cut == null) {
            System.out.println("[SC-WORLDTEST] FAIL hevea tap: no cut on the small tree");
            return;
        }
        int first = BlockHeveaTapSC.harvest(w, cut[0], cut[1], cut[2], rand);
        int second = BlockHeveaTapSC.harvest(w, cut[0], cut[1], cut[2], rand);
        System.out.println("[SC-WORLDTEST] " + (first >= 1 && first <= 3 && second == 0 ? "PASS" : "FAIL") + " hevea tap: the fresh cut gave "
                + first + " latex, at once again " + second);
        // a cup on that cut: fresh again, a random tick pours it into the cup
        int meta = w.getBlockMetadata(cut[0], cut[1], cut[2]);
        int face = BlockHeveaTapSC.face(meta);
        ForgeDirection d = ForgeDirection.getOrientation(face);
        int cx = cut[0] + d.offsetX, cz = cut[2] + d.offsetZ;
        w.setBlock(cx, cut[1], cz, ModBlocks.latexCup, face - 2, 3);
        w.setBlockMetadataWithNotify(cut[0], cut[1], cut[2], meta | BlockHeveaTapSC.FRESH, 3);
        ModBlocks.heveaTap.updateTick(w, cut[0], cut[1], cut[2], rand);
        int level = w.getBlock(cx, cut[1], cz) == ModBlocks.latexCup ? BlockLatexCupSC.level(w.getBlockMetadata(cx, cut[1], cz)) : -1;
        boolean dry = !BlockHeveaTapSC.isFresh(w.getBlockMetadata(cut[0], cut[1], cut[2]));
        System.out.println("[SC-WORLDTEST] " + (level >= 1 && dry ? "PASS" : "FAIL") + " hevea cup: the cup holds " + level
                + " latex, the cut dried " + dry);
    }

    /** The trees' blocks into hevea_dump.txt beside the server (x y z kind meta) - a picture of them can be drawn from it. */
    private static void dump(World w, int x0, int z0, int size) {
        try {
            java.io.PrintWriter out = new java.io.PrintWriter("hevea_dump.txt", "UTF-8");
            for (int x = x0; x < x0 + size; x++) {
                for (int z = z0; z < z0 + size; z++) {
                    for (int y = Y - 1; y < Y + 24; y++) {
                        Block b = w.getBlock(x, y, z);
                        String k = b == ModBlocks.heveaLog ? "log" : b == ModBlocks.heveaTap ? "cut" : b == ModBlocks.heveaLeaves ? "leaf"
                                : b == Blocks.vine ? "vine" : b == Blocks.grass ? "grass" : null;
                        if (k != null) {
                            out.println((x - x0) + " " + (y - Y) + " " + (z - z0) + " " + k + " " + w.getBlockMetadata(x, y, z));
                        }
                    }
                }
            }
            out.close();
        } catch (java.io.IOException e) {
            System.out.println("[SC-WORLDTEST] hevea dump: " + e);
        }
    }

    /** Logs (with cuts), cuts, leaves in a square from (x0, z0). */
    private static int[] count(World w, int x0, int z0, int size) {
        int[] n = new int[3];
        for (int x = x0; x < x0 + size; x++) {
            for (int z = z0; z < z0 + size; z++) {
                for (int y = Y; y < Y + 24; y++) {
                    Block b = w.getBlock(x, y, z);
                    if (b == ModBlocks.heveaLog || b == ModBlocks.heveaTap) {
                        n[0]++;
                    }
                    if (b == ModBlocks.heveaTap) {
                        n[1]++;
                    }
                    if (b == ModBlocks.heveaLeaves) {
                        n[2]++;
                    }
                }
            }
        }
        return n;
    }

    private static int[] findCut(World w, int x, int z) {
        for (int y = Y; y < Y + 8; y++) {
            if (w.getBlock(x, y, z) == ModBlocks.heveaTap) {
                return new int[]{x, y, z};
            }
        }
        return null;
    }

    private void plantationStart(World w) {
        platform(w, PX - 6, Z - 6, 13);
        WorldGenHeveaSC.small(true).generate(w, new Random(3), PX + 3, Y, Z + 3);   // a grown one on its grid
        w.setBlock(PX, Y, Z, BlockMachineSC.blockFor(MachineType.PLANTATION), BlockMachineSC.metaFor(MachineType.PLANTATION), 3);
        m = (TileEntityMachineSC) w.getTileEntity(PX, Y, Z);
        m.setInventorySlotContents(0, new ItemStack(ModBlocks.heveaSapling, 8));
        m.setInventorySlotContents(1, new ItemStack(Items.dye, 32, 15));
        m.setEnergyStoredClient(m.getMaxEnergyStored());
    }

    /** Another player's private field and another mod's claim keep a controller out; one without an owner works inside its own field only. */
    private static void protection(World w) {
        int px = PX + 60;
        w.setBlock(px, Y, Z, BlockMachineSC.blockFor(MachineType.PLANTATION), BlockMachineSC.metaFor(MachineType.PLANTATION), 3);
        TileEntityMachineSC c = (TileEntityMachineSC) w.getTileEntity(px, Y, Z);
        w.setBlock(px + 4, Y, Z, ModBlocks.fieldGeneratorSC);
        com.sc.tileentity.TileEntityFieldGeneratorSC f = (com.sc.tileentity.TileEntityFieldGeneratorSC) w.getTileEntity(px + 4, Y, Z);
        String said;
        boolean ok = false;
        try {
            f.setOwner("Neighbour");
            set(f, "active", Boolean.TRUE);
            set(f, "master", Boolean.TRUE);
            set(f, "flags", Integer.valueOf(com.sc.tileentity.TileEntityFieldGeneratorSC.F_PRIVATE));
            java.lang.reflect.Field all = com.sc.tileentity.TileEntityFieldGeneratorSC.class.getDeclaredField("ACTIVE");
            all.setAccessible(true);
            @SuppressWarnings("unchecked")
            java.util.Set<Object> active = (java.util.Set<Object>) all.get(null);
            active.add(f);
            int far = px + 4;
            while (f.fieldContains(far + 0.5, Y + 0.5, Z + 0.5)) {
                far++;
            }
            boolean inside = f.fieldContains(px + 0.5, Y + 0.5, Z + 0.5), noOwner = c.mayTend(px + 4, Y, Z);
            owner(c, "Stranger");
            boolean stranger = c.mayTend(px + 4, Y, Z), outside = c.mayTend(far + 1, Y, Z);
            owner(c, "neighbour");
            boolean own = c.mayTend(px + 4, Y, Z);
            active.remove(f);
            Claim claim = new Claim();
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(claim);
            owner(c, "Stranger");
            boolean claimed = c.mayTend(px + 4, Y, Z);
            owner(c, "Friend");
            boolean friend = c.mayTend(px + 4, Y, Z);
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(claim);
            ok = noOwner == inside && !stranger && outside && own && !claimed && friend;
            said = "without an owner " + noOwner + " (it stands in the field: " + inside + "), a stranger's " + stranger + ", outside the field " + outside
                    + ", the field owner's " + own + "; in another mod's claim a stranger's " + claimed + ", a friend's " + friend;
        } catch (Exception e) {
            said = e.toString();
        }
        w.setBlockToAir(px, Y, Z);
        w.setBlockToAir(px + 4, Y, Z);
        System.out.println("[SC-WORLDTEST] " + (ok ? "PASS" : "FAIL") + " plantation protection: " + said);
    }

    private static void set(Object o, String field, Object v) throws Exception {
        java.lang.reflect.Field f = com.sc.tileentity.TileEntityFieldGeneratorSC.class.getDeclaredField(field);
        f.setAccessible(true);
        f.set(o, v);
    }

    private static void owner(TileEntityMachineSC c, String name) {
        net.minecraft.nbt.NBTTagCompound t = new net.minecraft.nbt.NBTTagCompound();
        c.writeToNBT(t);
        t.setString("PlantOwner", name);
        c.readFromNBT(t);
    }

    /** Another mod's claim: a stranger may break nothing. */
    public static class Claim {
        @SubscribeEvent
        public void onBreak(net.minecraftforge.event.world.BlockEvent.BreakEvent e) {
            if ("Stranger".equals(e.getPlayer().getCommandSenderName())) {
                e.setCanceled(true);
            }
        }
    }

    private void plantationCheck(World w) {
        int saplings = 0;
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                Block b = w.getBlock(PX + dx, Y, Z + dz);
                if (b == ModBlocks.heveaSapling || (b == ModBlocks.heveaLog || b == ModBlocks.heveaTap) && (dx != 3 || dz != 3)) {
                    saplings++;                                    // planted (some may have grown already)
                }
            }
        }
        boolean ok = m.plantLatex > 0 && m.plantPlanted >= 6 && saplings >= 6 && m.plantFed > 0;
        System.out.println("[SC-WORLDTEST] " + (ok ? "PASS" : "FAIL") + " plantation: latex taken " + m.plantLatex + ", planted "
                + m.plantPlanted + " (standing " + saplings + "), fed " + m.plantFed + ", status " + m.getStatus() + ", area "
                + (m.plantRadius() * 2 + 1));
    }

    private void fellingCheck(World w) {
        int logsOut = 0;
        for (int i = 0; i < TileEntityMachineSC.OUTPUT_SLOTS; i++) {
            ItemStack s = m.getStackInSlot(TileEntityMachineSC.INPUT_SLOTS + i);
            if (s != null && s.getItem() == net.minecraft.item.Item.getItemFromBlock(ModBlocks.heveaLog)) {
                logsOut += s.stackSize;
            }
        }
        Block base = w.getBlock(PX + 3, Y, Z + 3);
        boolean ok = m.plantFelled >= 8 && logsOut >= 8;
        System.out.println("[SC-WORLDTEST] " + (ok ? "PASS" : "FAIL") + " plantation felling: felled " + m.plantFelled + " logs, "
                + logsOut + " in its outputs, at the old tree now " + base.getUnlocalizedName());
        for (int dx = -6; dx <= 6; dx++) {
            for (int dz = -6; dz <= 6; dz++) {
                for (int y = Y - 1; y < Y + 24; y++) {
                    w.setBlockToAir(PX + dx, y, Z + dz);
                }
            }
        }
        chunks.releaseAll();
    }
}
