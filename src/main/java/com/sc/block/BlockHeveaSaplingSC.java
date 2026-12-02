package com.sc.block;

import java.util.List;
import java.util.Random;

import com.sc.Reference;
import com.sc.init.ModCreativeTab;
import com.sc.worldgen.WorldGenHeveaSC;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.BlockBush;
import net.minecraft.block.IGrowable;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;

/**
 * Hevea sapling (2026-12-02): grows as a vanilla sapling (light 9+, two steps - metadata bit 3 is the first), bone meal
 * speeds it up. One alone grows a hevea; four in a square grow a big one (2 x 2 trunk), as the jungle's.
 */
public class BlockHeveaSaplingSC extends BlockBush implements IGrowable {

    @SideOnly(Side.CLIENT)
    private IIcon icon;

    public BlockHeveaSaplingSC() {
        super();
        setBlockName(Reference.ASSETS + ".heveaSapling");
        setCreativeTab(ModCreativeTab.TAB);
        setHardness(0F);
        setStepSound(soundTypeGrass);
        float f = 0.4F;
        setBlockBounds(0.5F - f, 0F, 0.5F - f, 0.5F + f, f * 2F, 0.5F + f);
        setTickRandomly(true);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        icon = register.registerIcon(Reference.ASSETS + ":heveaSapling");
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return icon;
    }

    @Override
    public void updateTick(World world, int x, int y, int z, Random rand) {
        if (world.isRemote) {
            return;
        }
        super.updateTick(world, x, y, z, rand);
        if (world.getBlock(x, y, z) == this && world.getBlockLightValue(x, y + 1, z) >= 9 && rand.nextInt(7) == 0) {
            grow(world, x, y, z, rand);
        }
    }

    /** One step: the first marks it, the second grows the tree (if there's room). */
    public void grow(World world, int x, int y, int z, Random rand) {
        int meta = world.getBlockMetadata(x, y, z);
        if ((meta & 8) == 0) {
            world.setBlockMetadataWithNotify(x, y, z, meta | 8, 4);
            return;
        }
        // four saplings in a square: a big tree from its north-west corner
        for (int dx = 0; dx >= -1; dx--) {
            for (int dz = 0; dz >= -1; dz--) {
                if (square(world, x + dx, z + dz, y)) {
                    int bx = x + dx, bz = z + dz;
                    clear(world, bx, y, bz, true);
                    if (!WorldGenHeveaSC.big(true).generate(world, rand, bx, y, bz)) {
                        restore(world, bx, y, bz, true);
                    }
                    return;
                }
            }
        }
        clear(world, x, y, z, false);
        if (!WorldGenHeveaSC.small(true).generate(world, rand, x, y, z)) {
            restore(world, x, y, z, false);
        }
    }

    private boolean square(World world, int x, int z, int y) {
        return world.getBlock(x, y, z) == this && world.getBlock(x + 1, y, z) == this && world.getBlock(x, y, z + 1) == this
                && world.getBlock(x + 1, y, z + 1) == this;
    }

    private static void clear(World world, int x, int y, int z, boolean square) {
        for (int dx = 0; dx <= (square ? 1 : 0); dx++) {
            for (int dz = 0; dz <= (square ? 1 : 0); dz++) {
                world.setBlock(x + dx, y, z + dz, net.minecraft.init.Blocks.air, 0, 4);
            }
        }
    }

    private void restore(World world, int x, int y, int z, boolean square) {
        for (int dx = 0; dx <= (square ? 1 : 0); dx++) {
            for (int dz = 0; dz <= (square ? 1 : 0); dz++) {
                world.setBlock(x + dx, y, z + dz, this, 8, 4);
            }
        }
    }

    /** Bone meal works on it. */
    @Override
    public boolean func_149851_a(World world, int x, int y, int z, boolean client) {
        return true;
    }

    @Override
    public boolean func_149852_a(World world, Random rand, int x, int y, int z) {
        return world.rand.nextFloat() < 0.45F;
    }

    @Override
    public void func_149853_b(World world, Random rand, int x, int y, int z) {
        grow(world, x, y, z, rand);
    }

    @Override
    public int damageDropped(int meta) {
        return 0;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void getSubBlocks(Item item, CreativeTabs tab, List list) {
        list.add(new ItemStack(item, 1, 0));
    }
}
