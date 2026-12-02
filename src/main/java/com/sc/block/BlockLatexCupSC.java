package com.sc.block;

import java.util.ArrayList;

import com.sc.Reference;
import com.sc.init.ModBlocks;
import com.sc.init.ModCreativeTab;
import com.sc.init.ModItems;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * The latex cup (2026-12-02): hangs on a hevea trunk under a tapping cut (placed on the cut's face) and fills by itself
 * when the cut runs - up to MAX latex; a right click empties it into the hand. Only on a hevea log or a cut.
 * <p>
 * Metadata: bits 0-1 the face of the trunk it hangs on (2 + n), bits 2-3 the latex in it.
 */
public class BlockLatexCupSC extends Block {

    public static final int MAX = 3;
    private static final float W0 = 5F / 16F, W1 = 11F / 16F, Y0 = 2F / 16F, Y1 = 8F / 16F, D = 6F / 16F;

    @SideOnly(Side.CLIENT)
    private IIcon side, empty, full;

    public BlockLatexCupSC() {
        super(Material.clay);
        setBlockName(Reference.ASSETS + ".latexCup");
        setCreativeTab(ModCreativeTab.TAB);
        setHardness(0.4F);
        setStepSound(soundTypeStone);
    }

    /** The trunk's face it hangs on (2..5): the trunk is the other way. */
    public static int face(int meta) {
        return 2 + (meta & 3);
    }

    public static int level(int meta) {
        return meta >> 2 & 3;
    }

    /** Pours up to n latex in: how many went. */
    public static int add(World world, int x, int y, int z, int n) {
        int meta = world.getBlockMetadata(x, y, z);
        int put = Math.min(n, MAX - level(meta));
        if (put > 0) {
            world.setBlockMetadataWithNotify(x, y, z, (meta & 3) | (level(meta) + put) << 2, 3);
        }
        return Math.max(0, put);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        side = register.registerIcon(Reference.ASSETS + ":latexCup_side");
        empty = register.registerIcon(Reference.ASSETS + ":latexCup_empty");
        full = register.registerIcon(Reference.ASSETS + ":latexCup_full");
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int s, int meta) {
        return s == 1 ? (level(meta) > 0 ? full : empty) : side;
    }

    @Override
    public boolean isOpaqueCube() {
        return false;
    }

    @Override
    public boolean renderAsNormalBlock() {
        return false;
    }

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        bounds(world.getBlockMetadata(x, y, z));
    }

    @Override
    public void setBlockBoundsForItemRender() {
        setBlockBounds(W0, 0F, W0, W1, Y1 - Y0, W1);
    }

    private void bounds(int meta) {
        switch (face(meta)) {
            case 2: setBlockBounds(W0, Y0, 1F - D, W1, Y1, 1F); break;   // north of the trunk: its own south side against it
            case 3: setBlockBounds(W0, Y0, 0F, W1, Y1, D); break;
            case 4: setBlockBounds(1F - D, Y0, W0, 1F, Y1, W1); break;
            default: setBlockBounds(0F, Y0, W0, D, Y1, W1); break;
        }
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        bounds(world.getBlockMetadata(x, y, z));
        return super.getCollisionBoundingBoxFromPool(world, x, y, z);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
        bounds(world.getBlockMetadata(x, y, z));
        return super.getSelectedBoundingBoxFromPool(world, x, y, z);
    }

    private static boolean trunk(Block b) {
        return b == ModBlocks.heveaLog || b == ModBlocks.heveaTap;
    }

    @Override
    public boolean canPlaceBlockOnSide(World world, int x, int y, int z, int s) {
        if (s < 2 || s > 5) {
            return false;
        }
        ForgeDirection d = ForgeDirection.getOrientation(s);
        return world.isAirBlock(x, y, z) && trunk(world.getBlock(x - d.offsetX, y, z - d.offsetZ));
    }

    @Override
    public boolean canPlaceBlockAt(World world, int x, int y, int z) {
        for (int s = 2; s <= 5; s++) {
            if (canPlaceBlockOnSide(world, x, y, z, s)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public int onBlockPlaced(World world, int x, int y, int z, int s, float hx, float hy, float hz, int meta) {
        return s >= 2 && s <= 5 ? s - 2 : 0;
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbour) {
        ForgeDirection d = ForgeDirection.getOrientation(face(world.getBlockMetadata(x, y, z)));
        if (!trunk(world.getBlock(x - d.offsetX, y, z - d.offsetZ))) {
            dropBlockAsItem(world, x, y, z, world.getBlockMetadata(x, y, z), 0);
            world.setBlockToAir(x, y, z);
        }
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int s, float hx, float hy, float hz) {
        int meta = world.getBlockMetadata(x, y, z);
        int n = level(meta);
        if (n <= 0) {
            return false;
        }
        if (!world.isRemote) {
            ItemStack latex = new ItemStack(ModItems.latex, n);
            if (!player.inventory.addItemStackToInventory(latex)) {
                dropBlockAsItem(world, x, y, z, latex);
            }
            world.setBlockMetadataWithNotify(x, y, z, meta & 3, 3);
            player.inventoryContainer.detectAndSendChanges();
        }
        return true;
    }

    /** The cup and the latex in it. */
    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
        ArrayList<ItemStack> out = new ArrayList<ItemStack>();
        out.add(new ItemStack(this));
        if (level(meta) > 0) {
            out.add(new ItemStack(ModItems.latex, level(meta)));
        }
        return out;
    }

    @Override
    public int damageDropped(int meta) {
        return 0;
    }
}
