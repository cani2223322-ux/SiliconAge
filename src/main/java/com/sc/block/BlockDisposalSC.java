package com.sc.block;

import com.sc.Reference;
import com.sc.init.ModCreativeTab;
import com.sc.tileentity.TileEntityDisposalSC;
import com.sc.util.FluidHandSC;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;

/** The disposal tank (2026-12-03): the waste poured or piped into it is gone for good. No energy, no screen; a right click tells how much went. */
public class BlockDisposalSC extends Block {

    @SideOnly(Side.CLIENT)
    private IIcon top, side;

    public BlockDisposalSC() {
        super(Material.iron);
        setBlockName(Reference.ASSETS + ".disposalTank");
        setCreativeTab(ModCreativeTab.TAB);
        setHardness(2.5F);
        setResistance(10.0F);
        setStepSound(soundTypeMetal);
        setHarvestLevel("pickaxe", 0);
    }

    @Override
    public boolean hasTileEntity(int meta) {
        return true;
    }

    @Override
    public TileEntity createTileEntity(World world, int meta) {
        return new TileEntityDisposalSC();
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int s, float hx, float hy, float hz) {
        TileEntity te = world.getTileEntity(x, y, z);
        ItemStack held = player.getCurrentEquippedItem();
        if (!(te instanceof TileEntityDisposalSC) || player.isSneaking() && held != null) {
            return false;
        }
        boolean pours = FluidHandSC.isContainer(held) && FluidHandSC.canExchange((TileEntityDisposalSC) te, held);
        if (held != null && !pours && !FluidHandSC.isContainer(held)) {
            return false;                                                   // a pipe or a block in the hand is placed
        }
        if (!world.isRemote) {
            if (pours) {
                FluidHandSC.use(world, x, y, z, player, (TileEntityDisposalSC) te, held);
            } else {
                player.addChatComponentMessage(new ChatComponentTranslation("sc.disposal.msg",
                        com.sc.bridge.BridgeMathSC.group(((TileEntityDisposalSC) te).gone())));
            }
        }
        return true;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        top = register.registerIcon(Reference.ASSETS + ":disposalTankTop");
        side = register.registerIcon(Reference.ASSETS + ":disposalTankSide");
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int face, int meta) {
        return face < 2 ? top : side;
    }
}
