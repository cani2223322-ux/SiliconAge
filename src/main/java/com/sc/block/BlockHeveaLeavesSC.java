package com.sc.block;

import java.util.List;
import java.util.Random;

import com.sc.Reference;
import com.sc.init.ModBlocks;
import com.sc.init.ModCreativeTab;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.BlockLeaves;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/**
 * Hevea leaves (2026-12-02): vanilla leaves' decay (bits 4 / 8 as theirs), a sapling in 20, no apples; their own glossy
 * dark green, not the biome's tint. Fancy or fast as the vanilla leaves are drawn (the game sets only those).
 */
public class BlockHeveaLeavesSC extends BlockLeaves {

    /** A sapling falls from 1 decaying block in this many (vanilla: 20). */
    public static final int SAPLING_ODDS = 20;

    @SideOnly(Side.CLIENT)
    private IIcon fancy, fast;

    public BlockHeveaLeavesSC() {
        super();
        setBlockName(Reference.ASSETS + ".heveaLeaves");
        setCreativeTab(ModCreativeTab.TAB);
        setHardness(0.2F);
        setLightOpacity(1);
        setStepSound(soundTypeGrass);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        fancy = register.registerIcon(Reference.ASSETS + ":heveaLeaves");
        fast = register.registerIcon(Reference.ASSETS + ":heveaLeaves_opaque");
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return Blocks.leaves.isOpaqueCube() ? fast : fancy;
    }

    @Override
    public boolean isOpaqueCube() {
        return Blocks.leaves.isOpaqueCube();
    }

    @Override
    @SideOnly(Side.CLIENT)
    public boolean shouldSideBeRendered(IBlockAccess world, int x, int y, int z, int side) {
        field_150121_P = !Blocks.leaves.isOpaqueCube();
        return super.shouldSideBeRendered(world, x, y, z, side);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public int getBlockColor() {
        return 0xFFFFFF;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public int getRenderColor(int meta) {
        return 0xFFFFFF;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public int colorMultiplier(IBlockAccess world, int x, int y, int z) {
        return 0xFFFFFF;
    }

    @Override
    public Item getItemDropped(int meta, Random rand, int fortune) {
        return Item.getItemFromBlock(ModBlocks.heveaSapling);
    }

    @Override
    protected int func_150123_b(int meta) {
        return SAPLING_ODDS;
    }

    /** No apples. */
    @Override
    protected void func_150124_c(World world, int x, int y, int z, int meta, int chance) {
    }

    @Override
    public int damageDropped(int meta) {
        return 0;
    }

    @Override
    protected ItemStack createStackedBlock(int meta) {
        return new ItemStack(this, 1, 0);
    }

    @Override
    public String[] func_150125_e() {
        return new String[]{"hevea"};
    }

    @Override
    @SuppressWarnings("unchecked")
    public void getSubBlocks(Item item, CreativeTabs tab, List list) {
        list.add(new ItemStack(item, 1, 0));
    }
}
