package com.sc.worldgen;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import com.sc.block.BlockHeveaTapSC;
import com.sc.init.ModBlocks;

import net.minecraft.block.Block;
import net.minecraft.block.BlockSapling;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;
import net.minecraft.world.gen.feature.WorldGenAbstractTree;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * The hevea (2026-12-02), two shapes:
 * <ul>
 * <li>small - a 1 x 1 trunk 9-12 high, a narrow tall crown, 1-3 tapping cuts low on the trunk;</li>
 * <li>big - a 2 x 2 trunk 14-18 high on buttress roots, branches, a wide crown with vines, 4-8 cuts.</li>
 * </ul>
 * (x, y, z) is the trunk's base (its north-west column for the big one); the ground under it must hold a sapling. Leaves
 * go only where nothing solid is and only within 4 steps of a log (vanilla decay would eat the rest); the cuts are fresh.
 */
public class WorldGenHeveaSC extends WorldGenAbstractTree {

    private final boolean big;
    /** Why the last generate() refused (the world test's). */
    public static String lastRefusal = "";

    private WorldGenHeveaSC(boolean notify, boolean big) {
        super(notify);
        this.big = big;
    }

    public static WorldGenHeveaSC small(boolean notify) {
        return new WorldGenHeveaSC(notify, false);
    }

    public static WorldGenHeveaSC big(boolean notify) {
        return new WorldGenHeveaSC(notify, true);
    }

    @Override
    public boolean generate(World world, Random rand, int x, int y, int z) {
        int n = big ? 2 : 1;
        int h = big ? 14 + rand.nextInt(5) : 9 + rand.nextInt(4);
        if (y < 2 || y + h + 3 >= 256) {
            lastRefusal = "height " + y;
            return false;
        }
        for (int dx = 0; dx < n; dx++) {
            for (int dz = 0; dz < n; dz++) {
                Block ground = world.getBlock(x + dx, y - 1, z + dz);
                if (!ground.canSustainPlant(world, x + dx, y - 1, z + dz, ForgeDirection.UP, (BlockSapling) Blocks.sapling)) {
                    lastRefusal = "ground " + ground.getUnlocalizedName() + " at " + (x + dx) + " " + (y - 1) + " " + (z + dz);
                    return false;
                }
                for (int dy = 0; dy < h; dy++) {
                    if (!isReplaceable(world, x + dx, y + dy, z + dz)) {
                        lastRefusal = "trunk " + world.getBlock(x + dx, y + dy, z + dz).getUnlocalizedName() + " at " + (x + dx) + " "
                                + (y + dy) + " " + (z + dz);
                        return false;
                    }
                }
            }
        }
        List<int[]> logs = new ArrayList<int[]>();
        for (int dx = 0; dx < n; dx++) {
            for (int dz = 0; dz < n; dz++) {
                world.getBlock(x + dx, y - 1, z + dz).onPlantGrow(world, x + dx, y - 1, z + dz, x, y, z);
                for (int dy = 0; dy < h; dy++) {
                    setBlockAndNotifyAdequately(world, x + dx, y + dy, z + dz, ModBlocks.heveaLog, 0);
                    logs.add(new int[]{x + dx, y + dy, z + dz});
                }
            }
        }
        if (big) {
            roots(world, rand, x, y, z);
            branches(world, rand, x, y + h - 4, z, logs);
            branches(world, rand, x, y + h - 2, z, logs);
            crown(world, rand, x + 1, z + 1, y + h, true, logs);   // the centre between the four columns: x + 1, z + 1 edges
            cuts(world, rand, x, y, z, 4 + rand.nextInt(5), true);
        } else {
            crown(world, rand, x, z, y + h, false, logs);
            cuts(world, rand, x, y, z, 1 + rand.nextInt(3), false);
        }
        return true;
    }

    /** Buttress roots: on each side a log against the trunk (two high on one column) and one more further out. */
    private void roots(World world, Random rand, int x, int y, int z) {
        for (int s = 2; s <= 5; s++) {
            ForgeDirection d = ForgeDirection.getOrientation(s);
            int meta = d.offsetX != 0 ? 4 : 8;                          // lying along its own direction
            for (int c = 0; c < 2; c++) {
                // the two trunk columns facing this side
                int bx = d.offsetX > 0 ? x + 1 : d.offsetX < 0 ? x : x + c;
                int bz = d.offsetZ > 0 ? z + 1 : d.offsetZ < 0 ? z : z + c;
                put(world, bx + d.offsetX, y, bz + d.offsetZ, ModBlocks.heveaLog, meta);
                if (c == (s & 1)) {
                    put(world, bx + d.offsetX, y + 1, bz + d.offsetZ, ModBlocks.heveaLog, meta);
                    if (rand.nextBoolean()) {
                        put(world, bx + d.offsetX * 2, y, bz + d.offsetZ * 2, ModBlocks.heveaLog, meta);
                    }
                }
            }
        }
    }

    /** Branches out of the top of the trunk: the four sides and the four corners, 2-3 long. */
    private void branches(World world, Random rand, int x, int y, int z, List<int[]> logs) {
        int[][] dirs = {{0, -1}, {0, 1}, {-1, 0}, {1, 0}, {-1, -1}, {1, -1}, {-1, 1}, {1, 1}};
        for (int[] dir : dirs) {
            if (rand.nextInt(3) == 0) {
                continue;
            }
            int sx = dir[0] > 0 ? x + 1 : dir[0] < 0 ? x : x + rand.nextInt(2);
            int sz = dir[1] > 0 ? z + 1 : dir[1] < 0 ? z : z + rand.nextInt(2);
            int len = 2 + rand.nextInt(2);
            int meta = dir[0] != 0 && dir[1] == 0 ? 4 : dir[1] != 0 && dir[0] == 0 ? 8 : 12;   // 12: bark all round
            for (int i = 1; i <= len; i++) {
                int bx = sx + dir[0] * i, by = y + (i == len ? 1 : 0), bz = sz + dir[1] * i;
                if (put(world, bx, by, bz, ModBlocks.heveaLog, meta)) {
                    logs.add(new int[]{bx, by, bz});
                }
            }
        }
    }

    /**
     * The crown round (cx, cz) - for the big one the corner between its four columns. Layers from the top down: their
     * radius; a leaf only within 4 steps of some log.
     */
    private void crown(World world, Random rand, int cx, int cz, int top, boolean big, List<int[]> logs) {
        double ox = big ? 0 : 0.5, oz = big ? 0 : 0.5;              // the centre: a block's middle, or the big trunk's middle
        double[] radii = big ? new double[]{2, 3.5, 4.5, 5.2, 5.4, 5.2, 4.5, 3.2} : new double[]{0.5, 1.2, 2.3, 2.5, 2.3, 1.5, 1.2};
        List<int[]> bottomEdge = new ArrayList<int[]>();
        for (int i = 0; i < radii.length; i++) {
            int ly = top + 1 - i;
            double r = radii[i];
            int ri = (int) Math.ceil(r);
            for (int dx = -ri - 1; dx <= ri; dx++) {
                for (int dz = -ri - 1; dz <= ri; dz++) {
                    int px = cx + dx, pz = cz + dz;
                    double fx = px + 0.5 - (cx + ox), fz = pz + 0.5 - (cz + oz);
                    double d2 = fx * fx + fz * fz;
                    if (d2 > r * r || (d2 > (r - 0.8) * (r - 0.8) && rand.nextInt(4) == 0)) {
                        continue;                                    // a ragged edge
                    }
                    if (!near(logs, px, ly, pz)) {
                        continue;
                    }
                    Block b = world.getBlock(px, ly, pz);
                    if (b.isAir(world, px, ly, pz) || b.canBeReplacedByLeaves(world, px, ly, pz)) {
                        setBlockAndNotifyAdequately(world, px, ly, pz, ModBlocks.heveaLeaves, 0);
                        if (big && i == radii.length - 1 && d2 > (r - 1.2) * (r - 1.2)) {
                            bottomEdge.add(new int[]{px, ly, pz});
                        }
                    }
                }
            }
        }
        if (big) {
            for (int[] p : bottomEdge) {                             // vines down from the lowest ring
                if (rand.nextInt(3) == 0) {
                    vine(world, rand, p[0], p[1], p[2], cx, cz);
                }
            }
        }
    }

    /** Within 4 steps of a log (the leaves' decay reach). */
    private static boolean near(List<int[]> logs, int x, int y, int z) {
        for (int[] l : logs) {
            if (Math.abs(l[0] - x) + Math.abs(l[1] - y) + Math.abs(l[2] - z) <= 4) {
                return true;
            }
        }
        return false;
    }

    private void vine(World world, Random rand, int lx, int ly, int lz, int cx, int cz) {
        int ddx = Integer.signum(lx - cx), ddz = Integer.signum(lz - cz);
        int vx = lx, vz = lz, meta;
        if (Math.abs(lx - cx) >= Math.abs(lz - cz) && ddx != 0) {
            vx += ddx;
            meta = ddx > 0 ? 2 : 8;                                  // the leaf to its west / east
        } else if (ddz != 0) {
            vz += ddz;
            meta = ddz > 0 ? 4 : 1;                                  // the leaf to its north / south
        } else {
            return;
        }
        int len = 2 + rand.nextInt(3);
        for (int i = 0; i < len; i++) {
            int vy = ly - i;
            if (!world.isAirBlock(vx, vy, vz)) {
                return;
            }
            setBlockAndNotifyAdequately(world, vx, vy, vz, Blocks.vine, meta);
        }
    }

    /** Tapping cuts on the trunk's outer faces, at different heights, fresh. */
    private void cuts(World world, Random rand, int x, int y, int z, int count, boolean big) {
        List<int[]> spots = new ArrayList<int[]>();                // x, y, z, face
        int lo = big ? 2 : 1, hi = big ? 7 : 5;
        for (int dy = lo; dy <= hi; dy++) {
            if (big) {
                spots.add(new int[]{x, y + dy, z, rand.nextBoolean() ? 2 : 4});
                spots.add(new int[]{x + 1, y + dy, z, rand.nextBoolean() ? 2 : 5});
                spots.add(new int[]{x, y + dy, z + 1, rand.nextBoolean() ? 3 : 4});
                spots.add(new int[]{x + 1, y + dy, z + 1, rand.nextBoolean() ? 3 : 5});
            } else {
                spots.add(new int[]{x, y + dy, z, 2 + rand.nextInt(4)});
            }
        }
        java.util.Collections.shuffle(spots, rand);
        int made = 0;
        for (int[] s : spots) {
            if (made >= count) {
                break;
            }
            if (world.getBlock(s[0], s[1], s[2]) != ModBlocks.heveaLog) {
                continue;
            }
            ForgeDirection d = ForgeDirection.getOrientation(s[3]);
            if (world.getBlock(s[0] + d.offsetX, s[1], s[2] + d.offsetZ).isOpaqueCube()) {
                continue;                                            // a root in front: no cut there
            }
            setBlockAndNotifyAdequately(world, s[0], s[1], s[2], ModBlocks.heveaTap, BlockHeveaTapSC.meta(s[3], true, big));
            made++;
        }
    }

    /** A block only where nothing solid is. */
    private boolean put(World world, int x, int y, int z, Block block, int meta) {
        Block b = world.getBlock(x, y, z);
        if (b.isAir(world, x, y, z) || b.isLeaves(world, x, y, z) || b.isReplaceable(world, x, y, z)) {
            setBlockAndNotifyAdequately(world, x, y, z, block, meta);
            return true;
        }
        return false;
    }
}
