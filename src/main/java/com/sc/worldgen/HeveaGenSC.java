package com.sc.worldgen;

import java.util.Random;

import com.sc.util.ConfigSC;

import cpw.mods.fml.common.IWorldGenerator;
import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraftforge.common.BiomeDictionary;
import net.minecraftforge.common.BiomeDictionary.Type;

/**
 * Wild heveas (2026-12-02): everywhere trees grow except deserts, savannas and mountains (and the sea, rivers, beaches,
 * mushroom isles, the Nether and the End) - most in jungles and swamps, fewer in forests, a few on plains. A big one
 * (2 x 2) is one tree in three in a jungle, one in six elsewhere. Section "worldgen.hevea": on / off, how often, where.
 * Placed inside the chunks being populated (the +8 offset), so no neighbour gets loaded.
 */
public class HeveaGenSC implements IWorldGenerator {

    private static final Type[] BANNED = {Type.DESERT, Type.SAVANNA, Type.MOUNTAIN, Type.OCEAN, Type.RIVER, Type.BEACH,
            Type.MUSHROOM, Type.NETHER, Type.END};

    @Override
    public void generate(Random rand, int chunkX, int chunkZ, World world, IChunkProvider generator, IChunkProvider provider) {
        if (!ConfigSC.heveaTrees || !dimensionAllowed(world.provider.dimensionId)) {
            return;
        }
        int x = chunkX * 16 + 8 + rand.nextInt(16), z = chunkZ * 16 + 8 + rand.nextInt(16);
        BiomeGenBase biome = world.getBiomeGenForCoords(x, z);
        double chance = chance(biome) * ConfigSC.heveaFrequency;
        if (chance <= 0 || rand.nextDouble() >= chance) {
            return;
        }
        boolean jungle = BiomeDictionary.isBiomeOfType(biome, Type.JUNGLE);
        int y = world.getTopSolidOrLiquidBlock(x, z);
        if (rand.nextInt(jungle ? 3 : 6) == 0 && clearBase(world, x, y, z, 2) && WorldGenHeveaSC.big(false).generate(world, rand, x, y, z)) {
            return;
        }
        if (clearBase(world, x, y, z, 1)) {
            WorldGenHeveaSC.small(false).generate(world, rand, x, y, z);
        }
    }

    /** A tree in how many chunks of this biome: 0 where none grow. */
    public static double chance(BiomeGenBase biome) {
        if (biome == null) {
            return 0;
        }
        for (Type t : BANNED) {
            if (BiomeDictionary.isBiomeOfType(biome, t)) {
                return 0;
            }
        }
        if (BiomeDictionary.isBiomeOfType(biome, Type.JUNGLE) || BiomeDictionary.isBiomeOfType(biome, Type.SWAMP)) {
            return 1.0 / 3;
        }
        if (BiomeDictionary.isBiomeOfType(biome, Type.FOREST) || BiomeDictionary.isBiomeOfType(biome, Type.CONIFEROUS)
                || BiomeDictionary.isBiomeOfType(biome, Type.DENSE)) {
            return 1.0 / 6;
        }
        return 1.0 / 14;
    }

    private static boolean dimensionAllowed(int dim) {
        for (int d : ConfigSC.heveaDimensions) {
            if (d == dim) {
                return true;
            }
        }
        return false;
    }

    /** The trunk's base (n x n) on grass or dirt; tall grass and flowers there are cleared away. */
    private static boolean clearBase(World world, int x, int y, int z, int n) {
        for (int dx = 0; dx < n; dx++) {
            for (int dz = 0; dz < n; dz++) {
                Block ground = world.getBlock(x + dx, y - 1, z + dz);
                if (ground != Blocks.grass && ground != Blocks.dirt) {
                    return false;
                }
                Block b = world.getBlock(x + dx, y, z + dz);
                if (!b.isAir(world, x + dx, y, z + dz) && !b.isReplaceable(world, x + dx, y, z + dz)) {
                    return false;
                }
            }
        }
        for (int dx = 0; dx < n; dx++) {
            for (int dz = 0; dz < n; dz++) {
                if (!world.isAirBlock(x + dx, y, z + dz)) {
                    world.setBlock(x + dx, y, z + dz, Blocks.air, 0, 2);
                }
                if (world.getBlock(x + dx, y + 1, z + dz) == Blocks.double_plant) {   // the top half of a tall plant
                    world.setBlock(x + dx, y + 1, z + dz, Blocks.air, 0, 2);
                }
            }
        }
        return true;
    }
}
