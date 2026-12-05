package com.sc.block;

import com.sc.Reference;
import com.sc.SCMod;
import com.sc.handler.GuiHandlerSC;
import com.sc.init.ModCreativeTab;
import com.sc.tileentity.TileEntityAutofarmSC;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * The Autofarm (LV, 2026-12-05): hoes, waters, plants and harvests a field round it (TileEntityAutofarmSC). The front (a field with
 * rows of crops, autofarmFront.png) turns to the placer, the rest is the LV casing. A water bucket used on it pours into its tank.
 * Broken only with a pickaxe; the item keeps the energy, the water, the settings and the modules, the rest drops.
 */
public class BlockAutofarmSC extends Block {

    @SideOnly(Side.CLIENT)
    private IIcon front, casing;

    public BlockAutofarmSC() {
        super(Material.iron);
        setBlockName(Reference.ASSETS + ".autofarm");
        setCreativeTab(ModCreativeTab.TAB);
        setHardness(3.5F);
        setResistance(10.0F);
        setStepSound(soundTypeMetal);
        setHarvestLevel("pickaxe", 0);
    }

    @Override
    public float getPlayerRelativeBlockHardness(EntityPlayer player, World world, int x, int y, int z) {
        return PickaxeOnlySC.hardness(super.getPlayerRelativeBlockHardness(player, world, x, y, z), player);
    }

    @Override
    public boolean hasTileEntity(int meta) {
        return true;
    }

    @Override
    public TileEntity createTileEntity(World world, int meta) {
        return new TileEntityAutofarmSC();
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int s, float hx, float hy, float hz) {
        if (!(world.getTileEntity(x, y, z) instanceof TileEntityAutofarmSC)) {
            return false;
        }
        ItemStack held = player.getCurrentEquippedItem();
        if (held != null && held.getItem() == net.minecraft.init.Items.water_bucket) {
            if (!world.isRemote && ((TileEntityAutofarmSC) world.getTileEntity(x, y, z)).pourBucket() && !player.capabilities.isCreativeMode) {
                player.inventory.setInventorySlotContents(player.inventory.currentItem, new ItemStack(net.minecraft.init.Items.bucket));
            }
            return true;
        }
        if (!world.isRemote) {
            player.openGui(SCMod.instance, GuiHandlerSC.AUTOFARM_GUI_ID, world, x, y, z);
        }
        return true;
    }

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        TileEntity te = world.getTileEntity(x, y, z);
        if (!(te instanceof TileEntityAutofarmSC)) {
            return;
        }
        TileEntityAutofarmSC st = (TileEntityAutofarmSC) te;
        int quarter = net.minecraft.util.MathHelper.floor_double(placer.rotationYaw * 4.0F / 360.0F + 0.5D) & 3;
        ForgeDirection[] toPlacer = {ForgeDirection.NORTH, ForgeDirection.EAST, ForgeDirection.SOUTH, ForgeDirection.WEST};
        st.setFacing(toPlacer[quarter]);
        if (!world.isRemote && placer instanceof EntityPlayer) {
            st.setOwner((EntityPlayer) placer);           // whose fields it may work in
        }
        if (!world.isRemote && stack.hasTagCompound()) {
            st.readFromItem(stack.getTagCompound());
        }
        st.setPowerOn(false);                             // placed off, as a machine: on once the line's checked
        world.markBlockForUpdate(x, y, z);
    }

    // ---- the item keeps the energy, the settings and the modules: drop while the tile entity still exists ----

    @Override
    public boolean removedByPlayer(World world, EntityPlayer player, int x, int y, int z, boolean willHarvest) {
        if (willHarvest) {
            return true;
        }
        return super.removedByPlayer(world, player, x, y, z, willHarvest);
    }

    @Override
    public void harvestBlock(World world, EntityPlayer player, int x, int y, int z, int meta) {
        super.harvestBlock(world, player, x, y, z, meta);
        world.setBlockToAir(x, y, z);
    }

    @Override
    public void dropBlockAsItemWithChance(World world, int x, int y, int z, int meta, float chance, int fortune) {
        super.dropBlockAsItemWithChance(world, x, y, z, meta, 1.0F, fortune);
    }

    @Override
    public java.util.ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
        java.util.ArrayList<ItemStack> drops = new java.util.ArrayList<ItemStack>();
        ItemStack stack = new ItemStack(this);
        TileEntity te = world.getTileEntity(x, y, z);
        if (te instanceof TileEntityAutofarmSC) {
            NBTTagCompound nbt = ((TileEntityAutofarmSC) te).writeToItem();
            if (!nbt.hasNoTags()) {
                stack.setTagCompound(nbt);
            }
        }
        drops.add(stack);
        return drops;
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        TileEntity te = world.getTileEntity(x, y, z);
        if (te instanceof TileEntityAutofarmSC) {
            for (ItemStack in : ((TileEntityAutofarmSC) te).takeLooseContents()) {
                world.spawnEntityInWorld(new EntityItem(world, x + 0.5, y + 0.5, z + 0.5, in));
            }
        }
        super.breakBlock(world, x, y, z, block, meta);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        front = register.registerIcon(Reference.ASSETS + ":autofarmFront");
        casing = register.registerIcon(Reference.ASSETS + ":machineCasingLV");
    }

    /** The item: the front faces south (3), the way a machine's item shows it. */
    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int face, int meta) {
        return face == 3 ? front : casing;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(IBlockAccess world, int x, int y, int z, int face) {
        TileEntity te = world.getTileEntity(x, y, z);
        if (!(te instanceof TileEntityAutofarmSC)) {
            return getIcon(face, 0);
        }
        return face == ((TileEntityAutofarmSC) te).getFacing().ordinal() ? front : casing;
    }
}
