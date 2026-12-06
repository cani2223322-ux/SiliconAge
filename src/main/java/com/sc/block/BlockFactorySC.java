package com.sc.block;

import java.util.List;

import com.sc.Reference;
import com.sc.SCMod;
import com.sc.energy.Tier;
import com.sc.handler.GuiHandlerSC;
import com.sc.init.ModCreativeTab;
import com.sc.tileentity.FactoryLinkSC;
import com.sc.tileentity.TileEntityFactoryHatchSC;
import com.sc.tileentity.TileEntityFactoryPartSC;
import com.sc.tileentity.TileEntityFactorySC;
import com.sc.tileentity.TileEntityFactorySocketSC;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/**
 * The Ore Processing Plant (2026-12-03): its blocks on one id "factory". Metas (append only): CASING «Корпус завода», VENT «Корпус
 * завода с вентиляцией» (the same, another look), CONTROLLER «Контроллер завода» (TileEntityFactorySC - the plant's brain and screen),
 * ITEM_HATCH «Люк предметов», FLUID_HATCH «Люк жидкостей» (TileEntityFactoryHatchSC - windows into the controller's slots / tanks).
 * SOCKET «Розетка завода» (TileEntityFactorySocketSC) - the energy comes in there only. Every part opens the controller's screen on a click. A 5 x 3 x 5 box of parts, the
 * controller in the middle row of a wall; inside, 3 x 1 x 3 places for the ore machines (TileEntityFactorySC.scan).
 * "factoryAdv" - the same parts of the Improved Ore Processing Plant, 7 x 3 x 7 (TileEntityFactoryAdvSC); "factoryElec" - the Electronics
 * Plant's (TileEntityFactoryElecSC): VENT is its casing with a window, and it has one part more - RADIATOR «Радиатор чистой комнаты»;
 * "factoryElecAdv" - the same parts of the Improved Electronics Plant, 7 x 3 x 7 (TileEntityFactoryElecAdvSC);
 * "factoryChem" - the Chemical Plant's, 5 x 3 x 5 (TileEntityFactoryChemSC), without the radiator; "factoryChemAdv" - the Improved
 * Chemical Plant's, 7 x 3 x 7, EV (TileEntityFactoryChemAdvSC).
 */
public class BlockFactorySC extends Block {

    public static final int CASING = 0, VENT = 1, CONTROLLER = 2, ITEM_HATCH = 3, FLUID_HATCH = 4, SOCKET = 5, RADIATOR = 6;
    public static final String[] NAMES = {"casing", "vent", "controller", "itemHatch", "fluidHatch", "socket", "radiator"};
    /** The plants (kind). */
    public static final int ORES = 0, ORES_ADV = 1, ELECTRONICS = 2, ELECTRONICS_ADV = 3, CHEMISTRY = 4, CHEMISTRY_ADV = 5;
    private static final String[] KEYS = {"factory", "factoryAdv", "factoryElec", "factoryElecAdv", "factoryChem", "factoryChemAdv"};

    @SideOnly(Side.CLIENT)
    private IIcon casing, vent, socket, radiator, ctlOff, ctlOn, ctlWarn;
    @SideOnly(Side.CLIENT)
    private IIcon[] itemHatch, fluidHatch;

    public final int kind;
    /** The registry name; the textures', names' and tooltips' key. */
    public final String key;

    public BlockFactorySC(int kind) {
        super(Material.iron);
        this.kind = kind;
        key = KEYS[kind];
        setBlockName(Reference.ASSETS + "." + key);
        setBlockTextureName(Reference.ASSETS + ":" + key);
        setCreativeTab(ModCreativeTab.TAB);
        setHardness(4.0F);
        setResistance(12.0F);
        setStepSound(soundTypeMetal);
        setHarvestLevel("pickaxe", 1);
    }

    public static String nameOf(int meta) {
        return NAMES[meta >= 0 && meta < NAMES.length ? meta : 0];
    }

    /** How many parts it has. */
    public int metas() {
        return kind == ELECTRONICS || kind == ELECTRONICS_ADV ? RADIATOR + 1 : SOCKET + 1;
    }

    /** What its sockets take. */
    public Tier tier() {
        return kind == ORES ? Tier.MV : kind == CHEMISTRY_ADV ? Tier.EV : Tier.HV;
    }

    public static boolean isHatch(int meta) {
        return meta == ITEM_HATCH || meta == FLUID_HATCH;
    }

    @Override
    public boolean hasTileEntity(int meta) {
        return true;
    }

    @Override
    public TileEntity createTileEntity(World world, int meta) {
        if (meta == CONTROLLER) {
            return kind == CHEMISTRY_ADV ? new com.sc.tileentity.TileEntityFactoryChemAdvSC() : kind == CHEMISTRY ? new com.sc.tileentity.TileEntityFactoryChemSC()
                    : kind == ELECTRONICS_ADV ? new com.sc.tileentity.TileEntityFactoryElecAdvSC() : kind == ELECTRONICS ? new com.sc.tileentity.TileEntityFactoryElecSC()
                    : kind == ORES_ADV ? new com.sc.tileentity.TileEntityFactoryAdvSC() : new TileEntityFactorySC();
        }
        if (meta == SOCKET) {
            return new TileEntityFactorySocketSC();
        }
        return isHatch(meta) ? new TileEntityFactoryHatchSC() : new TileEntityFactoryPartSC();
    }

    @Override
    public int damageDropped(int meta) {
        return meta >= 0 && meta < metas() ? meta : 0;
    }

    @Override
    @SideOnly(Side.CLIENT)
    @SuppressWarnings({"rawtypes", "unchecked"})
    public void getSubBlocks(Item item, CreativeTabs tab, List list) {
        for (int m = 0; m < metas(); m++) {
            list.add(new ItemStack(item, 1, m));
        }
    }

    // ------------------------------------------------------------------ the looks

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister r) {
        String p = Reference.ASSETS + ":" + key + "_";
        casing = r.registerIcon(p + "casing");
        vent = r.registerIcon(p + "vent");
        socket = r.registerIcon(p + "socket");
        radiator = metas() > RADIATOR ? r.registerIcon(p + "radiator") : casing;
        ctlOff = r.registerIcon(p + "controller_off");
        ctlOn = r.registerIcon(p + "controller_on");
        ctlWarn = r.registerIcon(p + "controller_warn");
        String[] modes = {"auto", "in", "out"};
        itemHatch = new IIcon[3];
        fluidHatch = new IIcon[3];
        for (int i = 0; i < 3; i++) {
            itemHatch[i] = r.registerIcon(p + "itemHatch_" + modes[i]);
            fluidHatch[i] = r.registerIcon(p + "fluidHatch_" + modes[i]);
        }
        blockIcon = casing;
    }

    /** The item / an unknown place: the controller's face on the south (3), the hatches' on every face. */
    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        switch (meta) {
            case VENT:
                return vent;
            case CONTROLLER:
                return side == 3 ? ctlOff : casing;
            case ITEM_HATCH:
                return itemHatch[0];
            case FLUID_HATCH:
                return fluidHatch[0];
            case SOCKET:
                return socket;
            case RADIATOR:
                return radiator;
            default:
                return casing;
        }
    }

    /** In the world: the controller's face looks out (its state's colour), a hatch shows its mode. */
    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(IBlockAccess world, int x, int y, int z, int side) {
        int meta = world.getBlockMetadata(x, y, z);
        TileEntity te = world.getTileEntity(x, y, z);
        if (meta == CONTROLLER && te instanceof TileEntityFactorySC) {
            TileEntityFactorySC c = (TileEntityFactorySC) te;
            if (side != c.facing()) {
                return casing;
            }
            int look = c.look();
            return look == TileEntityFactorySC.LOOK_ON ? ctlOn : look == TileEntityFactorySC.LOOK_WARN ? ctlWarn : ctlOff;
        }
        if (isHatch(meta) && te instanceof TileEntityFactoryHatchSC) {
            int mode = ((TileEntityFactoryHatchSC) te).mode();
            return (meta == ITEM_HATCH ? itemHatch : fluidHatch)[mode >= 0 && mode < 3 ? mode : 0];
        }
        return getIcon(side, meta);
    }

    // ------------------------------------------------------------------ the clicks and the structure's events

    /** Any part opens the controller's screen (a part of no plant: nothing); sneaking - the vanilla use (placing a block on it). */
    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX, float hitY, float hitZ) {
        if (player.isSneaking() || BlockConduitSC.isWrench(player.getCurrentEquippedItem())) {
            return false;
        }
        TileEntity te = world.getTileEntity(x, y, z);
        int[] at = null;
        if (te instanceof TileEntityFactorySC) {
            at = new int[]{x, y, z};
        } else if (te instanceof FactoryLinkSC.Part) {
            at = ((FactoryLinkSC.Part) te).link().controllerAt();
        }
        if (at == null) {
            if (!world.isRemote) {
                player.addChatComponentMessage(new net.minecraft.util.ChatComponentTranslation("sc.factory.noController"));
            }
            return true;
        }
        if (!world.isRemote) {
            player.openGui(SCMod.instance, GuiHandlerSC.FACTORY_GUI_ID, world, at[0], at[1], at[2]);
        }
        return true;
    }

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        TileEntity te = world.getTileEntity(x, y, z);
        if (te instanceof TileEntityFactorySC && placer != null) {
            int q = MathHelper.floor_double(placer.rotationYaw * 4.0F / 360.0F + 0.5D) & 3;
            int[] toward = {2, 5, 3, 4};                       // the face looking back at the placer
            ((TileEntityFactorySC) te).setFacing(toward[q]);         // onBlockAdded already told the plants near
        }
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbour) {
        if (!world.isRemote) {
            TileEntityFactorySC.markNear(world, x, y, z);
        }
    }

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        super.onBlockAdded(world, x, y, z);
        if (!world.isRemote) {
            TileEntityFactorySC.markNear(world, x, y, z);
        }
    }

    /** The controller drops what it holds (inputs, outputs, filters, the ore in its machines); every plant near rescans. */
    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        if (!world.isRemote) {
            TileEntity te = world.getTileEntity(x, y, z);
            if (te instanceof TileEntityFactorySC) {
                for (ItemStack s : ((TileEntityFactorySC) te).dropsOnBreak()) {
                    spill(world, x, y, z, s);
                }
            }
            TileEntityFactorySC.markNear(world, x, y, z);
        }
        super.breakBlock(world, x, y, z, block, meta);
    }

    private static void spill(World world, int x, int y, int z, ItemStack s) {
        if (s == null || s.stackSize <= 0) {
            return;
        }
        while (s.stackSize > 0) {                                // a saved stack's size is a byte
            EntityItem e = new EntityItem(world, x + 0.5, y + 0.5, z + 0.5, s.splitStack(Math.min(s.stackSize, s.getMaxStackSize())));
            e.motionX = world.rand.nextGaussian() * 0.05;
            e.motionY = 0.2;
            e.motionZ = world.rand.nextGaussian() * 0.05;
            world.spawnEntityInWorld(e);
        }
    }
}
