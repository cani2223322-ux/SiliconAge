package com.sc.block;

import java.util.Random;

import com.sc.Reference;
import com.sc.init.ModBlocks;
import com.sc.init.ModItems;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * A hevea log with a tapping cut on one face (2026-12-02): only trees make them, a player can't. Fresh, the cut gives latex
 * - to the tap (BlockHeveaTapSC.harvest), to a latex cup under it, to the Plantation Controller - and dries; a dried cut
 * runs again by itself in 5-10 minutes (random ticks), so a tree is never cut down for its latex. A big tree's cuts give
 * more. Breaks into a plain hevea log, holds leaves, burns as wood.
 * <p>
 * Metadata: bits 0-1 the cut's face (2 + n: north, south, west, east), bit 2 fresh, bit 3 of a big tree.
 */
public class BlockHeveaTapSC extends Block {

    /** A dried cut runs again on 1 random tick in this many (a block gets one every ~68 s: about 7.5 minutes). */
    public static final int REGROW_ODDS = 7;
    public static final int FRESH = 4, BIG = 8;

    @SideOnly(Side.CLIENT)
    private IIcon side, top, fresh, dry;

    public BlockHeveaTapSC() {
        super(Material.wood);
        setBlockName(Reference.ASSETS + ".heveaCut");
        setHardness(2.0F);
        setStepSound(soundTypeWood);
        setHarvestLevel("axe", 0);
        setTickRandomly(true);
    }

    public static int meta(int face, boolean fresh, boolean big) {
        return (face - 2 & 3) | (fresh ? FRESH : 0) | (big ? BIG : 0);
    }

    /** The face the cut is on (2..5). */
    public static int face(int meta) {
        return 2 + (meta & 3);
    }

    public static boolean isFresh(int meta) {
        return (meta & FRESH) != 0;
    }

    /** Latex one fresh cut gives: 1-3, a big tree's 2-4. */
    public static int yield(int meta, Random rand) {
        return ((meta & BIG) != 0 ? 2 : 1) + rand.nextInt(3);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        side = register.registerIcon(Reference.ASSETS + ":heveaLog_side");
        top = register.registerIcon(Reference.ASSETS + ":heveaLog_top");
        fresh = register.registerIcon(Reference.ASSETS + ":heveaTap_fresh");
        dry = register.registerIcon(Reference.ASSETS + ":heveaTap_dry");
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int s, int meta) {
        if (s < 2) {
            return top;
        }
        return s == face(meta) ? (isFresh(meta) ? fresh : dry) : side;
    }

    @Override
    public Item getItemDropped(int meta, Random rand, int fortune) {
        return Item.getItemFromBlock(ModBlocks.heveaLog);
    }

    @Override
    public int damageDropped(int meta) {
        return 0;
    }

    @Override
    protected ItemStack createStackedBlock(int meta) {
        return new ItemStack(ModBlocks.heveaLog);
    }

    @Override
    public boolean canSustainLeaves(IBlockAccess world, int x, int y, int z) {
        return true;
    }

    @Override
    public boolean isWood(IBlockAccess world, int x, int y, int z) {
        return true;
    }

    /** As a log: the leaves round it start to decay. */
    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        int r = 4;
        if (world.checkChunksExist(x - r - 1, y - r - 1, z - r - 1, x + r + 1, y + r + 1, z + r + 1)) {
            for (int i = -r; i <= r; i++) {
                for (int j = -r; j <= r; j++) {
                    for (int k = -r; k <= r; k++) {
                        Block b = world.getBlock(x + i, y + j, z + k);
                        if (b.isLeaves(world, x + i, y + j, z + k)) {
                            b.beginLeavesDecay(world, x + i, y + j, z + k);
                        }
                    }
                }
            }
        }
        super.breakBlock(world, x, y, z, block, meta);
    }

    @Override
    public void updateTick(World world, int x, int y, int z, Random rand) {
        int meta = world.getBlockMetadata(x, y, z);
        if (!isFresh(meta)) {
            if (rand.nextInt(REGROW_ODDS) == 0) {
                world.setBlockMetadataWithNotify(x, y, z, meta | FRESH, 2);
            }
            return;
        }
        ForgeDirection d = ForgeDirection.getOrientation(face(meta));         // a cup under the cut fills by itself
        int cx = x + d.offsetX, cz = z + d.offsetZ;
        if (world.getBlock(cx, y, cz) == ModBlocks.latexCup && BlockLatexCupSC.face(world.getBlockMetadata(cx, y, cz)) == face(meta)
                && BlockLatexCupSC.add(world, cx, y, cz, yield(meta, rand)) > 0) {
            world.setBlockMetadataWithNotify(x, y, z, meta & ~FRESH, 2);
        }
    }

    /**
     * Takes the latex of a fresh cut at x y z: how many, 0 if it's dry or no cut (the cut dries). The tap, the controller.
     */
    public static int harvest(World world, int x, int y, int z, Random rand) {
        if (world.getBlock(x, y, z) != ModBlocks.heveaTap) {
            return 0;
        }
        int meta = world.getBlockMetadata(x, y, z);
        if (!isFresh(meta)) {
            return 0;
        }
        world.setBlockMetadataWithNotify(x, y, z, meta & ~FRESH, 2);
        return yield(meta, rand);
    }

    /** The tap on the cut's face: the latex falls out in front of it, the tap wears a little. */
    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int s, float hx, float hy, float hz) {
        ItemStack held = player.getCurrentEquippedItem();
        if (held == null || held.getItem() != ModItems.heveaTap) {
            return false;
        }
        int meta = world.getBlockMetadata(x, y, z);
        if (s != face(meta)) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        int n = harvest(world, x, y, z, world.rand);
        if (n <= 0) {
            ChatComponentTranslation msg = new ChatComponentTranslation("sc.hevea.msg.dry");
            msg.getChatStyle().setColor(EnumChatFormatting.GRAY);
            player.addChatComponentMessage(msg);
            return true;
        }
        ForgeDirection d = ForgeDirection.getOrientation(s);
        EntityItem drop = new EntityItem(world, x + 0.5 + d.offsetX * 0.7, y + 0.4, z + 0.5 + d.offsetZ * 0.7,
                new ItemStack(ModItems.latex, n));
        drop.motionX = d.offsetX * 0.1;
        drop.motionY = 0.1;
        drop.motionZ = d.offsetZ * 0.1;
        world.spawnEntityInWorld(drop);
        world.playSoundEffect(x + 0.5, y + 0.5, z + 0.5, "dig.wood", 0.6F, 1.4F);
        held.damageItem(1, player);
        return true;
    }

    /** White drops at a fresh cut. */
    @Override
    @SideOnly(Side.CLIENT)
    public void randomDisplayTick(World world, int x, int y, int z, Random rand) {
        int meta = world.getBlockMetadata(x, y, z);
        if (!isFresh(meta) || rand.nextInt(4) != 0) {
            return;
        }
        ForgeDirection d = ForgeDirection.getOrientation(face(meta));
        world.spawnParticle("snowballpoof", x + 0.5 + d.offsetX * 0.52 + (d.offsetZ != 0 ? 0.2 : 0), y + 0.35,
                z + 0.5 + d.offsetZ * 0.52 + (d.offsetX != 0 ? 0.2 : 0), 0, -0.02, 0);
    }
}
