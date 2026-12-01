package com.sc.block;

import com.sc.Reference;
import com.sc.init.ModCreativeTab;
import com.sc.tileentity.TileEntityMachineSC;
import com.sc.tileentity.TileEntityWaterIntakeSC;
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
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;

/**
 * The water intake: put it in the water (two sources or more beside it) next to a boiler - no
 * energy, no screen. A right click tells how many sources it touches and what its tank holds; an
 * empty bucket takes water out of it.
 */
public class BlockWaterIntakeSC extends Block {

    @SideOnly(Side.CLIENT)
    private IIcon top, side, bottom;

    public BlockWaterIntakeSC() {
        super(Material.iron);
        setBlockName(Reference.ASSETS + ".waterIntake");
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
        return new TileEntityWaterIntakeSC();
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int s, float hx, float hy, float hz) {
        TileEntity te = world.getTileEntity(x, y, z);
        if (!(te instanceof TileEntityWaterIntakeSC)) {
            return false;
        }
        ItemStack held = player.getCurrentEquippedItem();
        if (FluidHandSC.isContainer(held)) {
            if (!world.isRemote) {
                FluidHandSC.use(world, x, y, z, player, (TileEntityWaterIntakeSC) te, held);
            }
            return true;
        }
        if (!world.isRemote) {
            TileEntityWaterIntakeSC intake = (TileEntityWaterIntakeSC) te;
            int sources = intake.getSources();
            boolean works = sources >= TileEntityMachineSC.PUMP_SOURCES;
            ChatComponentTranslation msg = new ChatComponentTranslation(works ? "sc.intake.msg.ok" : "sc.intake.msg.dry",
                    sources, TileEntityMachineSC.PUMP_SOURCES, intake.getWater(), TileEntityWaterIntakeSC.TANK, TileEntityWaterIntakeSC.RATE);
            msg.getChatStyle().setColor(works ? EnumChatFormatting.AQUA : EnumChatFormatting.GOLD);
            player.addChatComponentMessage(msg);
        }
        return true;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        top = register.registerIcon(Reference.ASSETS + ":waterIntakeTop");
        side = register.registerIcon(Reference.ASSETS + ":waterIntakeSide");
        bottom = register.registerIcon(Reference.ASSETS + ":waterIntakeBottom");
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int face, int meta) {
        return face == 1 ? top : face == 0 ? bottom : side;
    }
}
