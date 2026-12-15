package com.sc.block;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.FluidContainerRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidHandler;

import com.sc.Reference;
import com.sc.SCMod;
import com.sc.handler.GuiHandlerSC;
import com.sc.init.ModCreativeTab;
import com.sc.init.ModFluids;
import com.sc.tileentity.TileEntityReplicatorSC;
import com.sc.util.FluidHandSC;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Replicator block. Keeps all of its data (energy, matter tank, saved patterns,
 * installed upgrades) on the dropped item stack.
 */
public class BlockReplicatorSC extends Block {

    /** Horizontal facing order matching the vanilla "placer yaw" lookup table. */
    private static final ForgeDirection[] FACINGS = new ForgeDirection[] {
        ForgeDirection.NORTH, ForgeDirection.EAST, ForgeDirection.SOUTH, ForgeDirection.WEST
    };

    @SideOnly(Side.CLIENT)
    private IIcon frontIdle;
    @SideOnly(Side.CLIENT)
    private IIcon frontScan;
    @SideOnly(Side.CLIENT)
    private IIcon frontActive;
    @SideOnly(Side.CLIENT)
    private IIcon side;
    @SideOnly(Side.CLIENT)
    private IIcon top;
    @SideOnly(Side.CLIENT)
    private IIcon bottom;

    public BlockReplicatorSC() {
        super(Material.iron);
        this.setBlockName(Reference.ASSETS + ".replicator");
        this.setCreativeTab(ModCreativeTab.TAB);
        this.setHardness(5.0F);
        this.setResistance(20.0F);
        this.setStepSound(soundTypeMetal);
        this.setHarvestLevel("pickaxe", 2);
    }

    // ------------------------------------------------------------------
    // Mining
    // ------------------------------------------------------------------

    @Override
    public float getPlayerRelativeBlockHardness(EntityPlayer player, World world, int x, int y, int z) {
        return PickaxeOnlySC.hardness(super.getPlayerRelativeBlockHardness(player, world, x, y, z), player);
    }

    @Override
    public boolean hasComparatorInputOverride() {
        return true;
    }

    @Override
    public int getComparatorInputOverride(World world, int x, int y, int z, int side) {
        TileEntity te = world.getTileEntity(x, y, z);
        if (te instanceof TileEntityReplicatorSC) {
            TileEntityReplicatorSC r = (TileEntityReplicatorSC) te;
            return r.getTankCapacity() > 0 ? Math.min(15, r.getMatterAmount() * 15 / r.getTankCapacity()) : 0;
        }
        return 0;
    }

    // ------------------------------------------------------------------
    // Tile entity
    // ------------------------------------------------------------------

    @Override
    public boolean hasTileEntity(int metadata) {
        return true;
    }

    @Override
    public TileEntity createTileEntity(World world, int metadata) {
        return new TileEntityReplicatorSC();
    }

    // ------------------------------------------------------------------
    // Interaction
    // ------------------------------------------------------------------

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player,
            int side, float hitX, float hitY, float hitZ) {
        ItemStack held = player.getCurrentEquippedItem();

        if (held != null && BlockConduitSC.isWrench(held)) {
            if (!world.isRemote) {
                TileEntity te = world.getTileEntity(x, y, z);
                if (te instanceof TileEntityReplicatorSC) {
                    TileEntityReplicatorSC r = (TileEntityReplicatorSC) te;
                    ForgeDirection clicked = ForgeDirection.getOrientation(side);
                    ForgeDirection cur = r.getFacing();
                    ForgeDirection next = player.isSneaking() && clicked.offsetY == 0 ? clicked
                            : (cur == null || cur.offsetY != 0 || cur == ForgeDirection.UNKNOWN
                            ? ForgeDirection.NORTH : cur.getRotation(ForgeDirection.UP));
                    r.setFacing(next);
                    r.markDirty();
                    world.markBlockForUpdate(x, y, z);
                }
            }
            return true;
        }

        if (held != null && FluidHandSC.isContainer(held) && holdsSingularMatter(held)) {
            if (!world.isRemote) {
                TileEntity te = world.getTileEntity(x, y, z);
                IFluidHandler handler = (te instanceof IFluidHandler) ? (IFluidHandler) te : null;
                FluidHandSC.use(world, x, y, z, player, handler, held);
            }
            return true;
        }

        if (!world.isRemote) {
            player.openGui(SCMod.instance, GuiHandlerSC.REPLICATOR_GUI_ID, world, x, y, z);
        }
        return true;
    }

    private static boolean holdsSingularMatter(ItemStack stack) {
        if (stack == null || ModFluids.singularMatter == null) {
            return false;
        }
        FluidStack fluidStack = null;
        if (stack.getItem() instanceof net.minecraftforge.fluids.IFluidContainerItem) {
            fluidStack = ((net.minecraftforge.fluids.IFluidContainerItem) stack.getItem()).getFluid(stack);
        }
        if (fluidStack == null) {
            fluidStack = FluidContainerRegistry.getFluidForFilledItem(stack);
        }
        if (fluidStack == null || fluidStack.amount <= 0 || fluidStack.getFluid() == null) {
            return false;
        }
        if (fluidStack.getFluid() == ModFluids.singularMatter) {
            return true;
        }
        String a = fluidStack.getFluid().getName();
        String b = ModFluids.singularMatter.getName();
        return a != null && a.equals(b);
    }

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        super.onBlockPlacedBy(world, x, y, z, placer, stack);

        TileEntity te = world.getTileEntity(x, y, z);
        if (!(te instanceof TileEntityReplicatorSC)) {
            return;
        }

        TileEntityReplicatorSC replicator = (TileEntityReplicatorSC) te;

        int dir = 0;
        if (placer != null) {
            dir = MathHelper.floor_double((double) (placer.rotationYaw * 4.0F / 360.0F) + 0.5D) & 3;
        }
        replicator.setFacing(FACINGS[dir & 3]);

        if (stack != null && stack.hasTagCompound()) {
            replicator.readFromItem(stack.getTagCompound());
        }

        replicator.setPowerOn(false);
        world.markBlockForUpdate(x, y, z);
    }

    @Override
    public boolean rotateBlock(World world, int x, int y, int z, ForgeDirection axis) {
        TileEntity te = world.getTileEntity(x, y, z);
        if (!(te instanceof TileEntityReplicatorSC)) {
            return false;
        }
        TileEntityReplicatorSC r = (TileEntityReplicatorSC) te;
        ForgeDirection cur = r.getFacing();
        ForgeDirection next = (cur == null || cur.offsetY != 0 || cur == ForgeDirection.UNKNOWN)
                ? ForgeDirection.NORTH : cur.getRotation(ForgeDirection.UP);
        r.setFacing(next);
        r.markDirty();
        world.markBlockForUpdate(x, y, z);
        return true;
    }

    // ------------------------------------------------------------------
    // Light
    // ------------------------------------------------------------------

    @Override
    public int getLightValue(IBlockAccess world, int x, int y, int z) {
        if (world instanceof World && !((World) world).blockExists(x, y, z)) {
            return 0;
        }
        TileEntity te = world.getTileEntity(x, y, z);
        if (te instanceof TileEntityReplicatorSC
                && ((TileEntityReplicatorSC) te).getState() != TileEntityReplicatorSC.STATE_IDLE) {
            return 10;
        }
        return 0;
    }

    // ------------------------------------------------------------------
    // Drops (data preserving)
    // ------------------------------------------------------------------

    @Override
    public boolean removedByPlayer(World world, EntityPlayer player, int x, int y, int z, boolean willHarvest) {
        if (willHarvest) {
            // Delay the actual removal until harvestBlock has dropped the block item.
            return true;
        }
        return super.removedByPlayer(world, player, x, y, z, willHarvest);
    }

    @Override
    public void harvestBlock(World world, EntityPlayer player, int x, int y, int z, int meta) {
        super.harvestBlock(world, player, x, y, z, meta);
        world.setBlockToAir(x, y, z);
    }

    /**
     * Silk touch would otherwise drop a bare ItemStack built by createStackedBlock()
     * (no world access there), losing the tile entity data. Always use getDrops().
     */
    @Override
    public boolean canSilkHarvest(World world, EntityPlayer player, int x, int y, int z, int metadata) {
        return false;
    }

    @Override
    public void dropBlockAsItemWithChance(World world, int x, int y, int z, int meta, float chance, int fortune) {
        if (!world.isRemote) {
            ItemStack stack = buildDropStack(world, x, y, z, meta);
            if (stack != null) {
                this.dropBlockAsItem(world, x, y, z, stack);
            }
        }
    }

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int metadata, int fortune) {
        ArrayList<ItemStack> drops = new ArrayList<ItemStack>();
        ItemStack stack = buildDropStack(world, x, y, z, metadata);
        if (stack != null) {
            drops.add(stack);
        }
        return drops;
    }

    private ItemStack buildDropStack(World world, int x, int y, int z, int meta) {
        ItemStack stack = new ItemStack(this, 1, meta);
        TileEntity te = world.getTileEntity(x, y, z);
        if (te instanceof TileEntityReplicatorSC) {
            NBTTagCompound tag = ((TileEntityReplicatorSC) te).writeToItem();
            if (tag != null) {
                stack.setTagCompound(tag);
            }
        }
        return stack;
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        if (!world.isRemote) {
            TileEntity te = world.getTileEntity(x, y, z);
            if (te instanceof TileEntityReplicatorSC) {
                List<ItemStack> loose = ((TileEntityReplicatorSC) te).takeLooseContents();
                if (loose != null) {
                    for (int i = 0; i < loose.size(); i++) {
                        ItemStack stack = loose.get(i);
                        if (stack != null && stack.stackSize > 0) {
                            this.dropBlockAsItem(world, x, y, z, stack);
                        }
                    }
                }
            }
        }
        super.breakBlock(world, x, y, z, block, meta);
    }

    // ------------------------------------------------------------------
    // Icons
    // ------------------------------------------------------------------

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        this.frontIdle = register.registerIcon(Reference.ASSETS + ":replicatorFront");
        this.frontScan = register.registerIcon(Reference.ASSETS + ":replicatorFrontScan");
        this.frontActive = register.registerIcon(Reference.ASSETS + ":replicatorFrontActive");
        this.side = register.registerIcon(Reference.ASSETS + ":replicatorSide");
        this.top = register.registerIcon(Reference.ASSETS + ":replicatorTop");
        this.bottom = register.registerIcon(Reference.ASSETS + ":replicatorBottom");
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(IBlockAccess world, int x, int y, int z, int face) {
        int state = TileEntityReplicatorSC.STATE_IDLE;
        ForgeDirection facing = ForgeDirection.NORTH;

        TileEntity te = world.getTileEntity(x, y, z);
        if (te instanceof TileEntityReplicatorSC) {
            TileEntityReplicatorSC replicator = (TileEntityReplicatorSC) te;
            state = replicator.getState();
            ForgeDirection stored = replicator.getFacing();
            if (stored != null) {
                facing = stored;
            }
        }

        if (face == facing.ordinal()) {
            if (state == TileEntityReplicatorSC.STATE_SCAN) {
                return this.frontScan;
            }
            if (state == TileEntityReplicatorSC.STATE_REPLICATE) {
                return this.frontActive;
            }
            return this.frontIdle;
        }
        if (face == 1) {
            return this.top;
        }
        if (face == 0) {
            return this.bottom;
        }
        return this.side;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int face, int meta) {
        return face == 3 ? this.frontActive : (face == 1 ? this.top : (face == 0 ? this.bottom : this.side));
    }
}
