package com.sc.item;

import java.util.List;
import java.util.Set;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Multimap;
import com.sc.Reference;
import com.sc.energy.TileEntityEnergyBase;
import com.sc.init.ModCreativeTab;
import com.sc.manual.Lang;
import com.sc.util.SawFeature;
import com.sc.util.SawType;

import cpw.mods.fml.common.Optional;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;

/**
 * Electric saws (Nano / Quantum / Exo), the drills' twins for wood: axe + shears work, EU per block, no
 * durability, a small battery - worn energy armour feeds it and its weapon charger tops it up. Functions
 * (SawFeature: felling, mowing, the grove, shears, charcoal, laser, link...) are switched and bound in the
 * armour screen (K, "Saw" tab); the cutting itself is SawLogicSC. Right-click plants a sapling; sneak +
 * right-click charges from a machine or links a chest. Its heat is its own. Hits like an axe (EU a hit).
 * The NBT keys are the drills' (charge, switches, heat, link): the shared code reads them the same way.
 */
@Optional.Interface(iface = "ic2.api.item.ISpecialElectricItem", modid = Reference.IC2_MODID)
public class ItemSawSC extends Item implements ic2.api.item.ISpecialElectricItem {

    private static final String CHARGE = "ChargeSC", TOGGLED = "FnToggled", HEAT = "HeatSC", OVERHEAT = "OverheatSC";
    private static final Set<String> TOOLS = ImmutableSet.of("axe");

    private final SawType type;
    private IIcon icon;
    private Object ic2Manager;

    public ItemSawSC(SawType type) {
        this.type = type;
        setMaxStackSize(1);
        setMaxDamage(0);
        setFull3D();
        setCreativeTab(ModCreativeTab.TAB);
        setUnlocalizedName(Reference.ASSETS + ".saw." + type.key());
    }

    public SawType getType() {
        return type;
    }

    public static SawType typeOf(ItemStack stack) {
        return stack != null && stack.getItem() instanceof ItemSawSC ? ((ItemSawSC) stack.getItem()).type : null;
    }

    public static boolean isSaw(ItemStack stack) {
        return typeOf(stack) != null;
    }

    // ---- NBT: charge, switches, heat (the link is ItemDrillSC.link / unlink - the same keys) ----

    private static NBTTagCompound tag(ItemStack stack) {
        if (!stack.hasTagCompound()) {
            stack.setTagCompound(new NBTTagCompound());
        }
        return stack.getTagCompound();
    }

    public static int chargeOf(ItemStack stack) {
        return stack != null && stack.hasTagCompound() ? stack.getTagCompound().getInteger(CHARGE) : 0;
    }

    public static int capacityOf(ItemStack stack) {
        SawType t = typeOf(stack);
        return t == null ? 0 : t.maxCharge;
    }

    public static void setCharge(ItemStack stack, int charge) {
        tag(stack).setInteger(CHARGE, Math.max(0, Math.min(capacityOf(stack), charge)));
    }

    /** Charges up to `max` EU. @return EU actually taken. */
    public static int charge(ItemStack stack, int max) {
        int taken = Math.max(0, Math.min(capacityOf(stack) - chargeOf(stack), max));
        if (taken > 0) {
            setCharge(stack, chargeOf(stack) + taken);
        }
        return taken;
    }

    /** Spends up to `amount` EU. @return EU actually spent. */
    public static int discharge(ItemStack stack, int amount) {
        int spent = Math.max(0, Math.min(chargeOf(stack), amount));
        if (spent > 0) {
            setCharge(stack, chargeOf(stack) - spent);
        }
        return spent;
    }

    /** Whether this saw has the function and it is switched on (a fresh saw: its default). */
    public static boolean isEnabled(ItemStack stack, SawFeature f) {
        SawType t = typeOf(stack);
        if (t == null || f == null || !f.availableIn(t)) {
            return false;
        }
        boolean toggled = stack.hasTagCompound() && (stack.getTagCompound().getInteger(TOGGLED) & (1 << f.ordinal())) != 0;
        return f.onByDefault != toggled;
    }

    public static void setEnabled(ItemStack stack, SawFeature f, boolean on) {
        int bits = tag(stack).getInteger(TOGGLED);
        bits = on != f.onByDefault ? bits | (1 << f.ordinal()) : bits & ~(1 << f.ordinal());
        stack.getTagCompound().setInteger(TOGGLED, bits);
    }

    public static int heatOf(ItemStack stack) {
        return stack != null && stack.hasTagCompound() ? stack.getTagCompound().getInteger(HEAT) : 0;
    }

    public static boolean overheated(ItemStack stack) {
        return stack != null && stack.hasTagCompound() && stack.getTagCompound().getBoolean(OVERHEAT);
    }

    public static int heatPercent(ItemStack stack) {
        SawType t = typeOf(stack);
        return t == null ? 0 : heatOf(stack) * 100 / t.heatCapacity;
    }

    /** Heat up (or cool, negative): at 100% the saw stops until it is back to half. */
    public static void addHeat(ItemStack stack, int heat) {
        SawType t = typeOf(stack);
        if (t == null || heat == 0) {
            return;
        }
        int h = Math.max(0, Math.min(t.heatCapacity, heatOf(stack) + heat));
        NBTTagCompound nbt = tag(stack);
        nbt.setInteger(HEAT, h);
        if (h >= t.heatCapacity) {
            nbt.setBoolean(OVERHEAT, true);
        } else if (h * 2 <= t.heatCapacity) {
            nbt.removeTag(OVERHEAT);
        }
    }

    // ---- look ----

    @Override
    public void registerIcons(IIconRegister register) {
        icon = register.registerIcon(Reference.ASSETS + ":saw" + Character.toUpperCase(type.key().charAt(0)) + type.key().substring(1));
    }

    @Override
    public IIcon getIconFromDamage(int damage) {
        return icon;
    }

    @Override
    public boolean showDurabilityBar(ItemStack stack) {
        return true;
    }

    @Override
    public double getDurabilityForDisplay(ItemStack stack) {
        return 1.0 - (double) chargeOf(stack) / type.maxCharge;
    }

    @Override
    public int getItemEnchantability() {
        return 0;
    }

    /** Creative tab: an empty and a fully charged saw, like IC2. */
    @Override
    public void getSubItems(Item item, CreativeTabs tab, List list) {
        list.add(new ItemStack(item));
        ItemStack full = new ItemStack(item);
        setCharge(full, type.maxCharge);
        list.add(full);
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        list.add(Lang.tr("sc.tooltip.armor.charge", chargeOf(stack), type.maxCharge));
        String mode = isEnabled(stack, SawFeature.GROVE) ? Lang.tr("sc.sawfn.grove")
                : isEnabled(stack, SawFeature.FELL) ? Lang.tr("sc.sawfn.fell") : Lang.tr("sc.tooltip.saw.one");
        int mow = isEnabled(stack, SawFeature.MOW_5X5) ? 5 : isEnabled(stack, SawFeature.MOW_3X3) ? 3 : 0;
        if (mow > 0) {
            mode += ", " + Lang.tr("sc.tooltip.saw.mow", mow, mow);
        }
        if (isEnabled(stack, SawFeature.SHEARS)) {
            mode += ", " + Lang.tr("sc.sawfn.shears");
        } else if (isEnabled(stack, SawFeature.FORTUNE) && type.fortune > 0) {
            mode += ", " + Lang.tr("sc.sawfn.fortune") + " " + Lang.tr("enchantment.level." + type.fortune);
        }
        list.add(Lang.tr(overheated(stack) ? "sc.tooltip.drill.statehot" : "sc.tooltip.drill.state", mode, heatPercent(stack)));
        int[] link = SawFeature.LINK.availableIn(type) ? ItemDrillSC.link(stack) : null;
        if (link != null) {                                 // where the cut blocks go (grey while the link is switched off)
            list.add((isEnabled(stack, SawFeature.LINK) ? "§7" : "§8") + Lang.tr("sc.tooltip.drill.link", link[0], link[1], link[2],
                    Lang.trOr("sc.wl.dim." + link[3], Lang.tr("sc.wl.dim.other", link[3]))));
        }
        boolean s = com.sc.util.TooltipSC.shift(), c = com.sc.util.TooltipSC.ctrl();
        list.add("§7" + Lang.tr("sc.tooltip.saw.summary"));
        if (s) {
            java.util.List<String> names = new java.util.ArrayList<String>();
            java.util.List<Boolean> on = new java.util.ArrayList<Boolean>();
            int lit = 0;
            for (SawFeature f : SawFeature.values()) {
                if (!f.availableIn(type)) {
                    continue;
                }
                boolean fnOn = isEnabled(stack, f);
                names.add(Lang.tr("sc.sawfn." + f.key()));
                on.add(fnOn);
                lit += fnOn ? 1 : 0;
            }
            list.add(Lang.tr("sc.tooltip.functions", lit, names.size()));
            com.sc.util.TooltipSC.pairs(list, names, on);
            list.add("§7" + Lang.tr("sc.tooltip.saw.stats", type.euPerBlock, type.harvestLevel, Math.round(type.damage / 2)));
        }
        if (c) {
            com.sc.util.TooltipSC.wrap(list, Lang.tr("sc.tooltip.saw.howto", type.chargeTier.name()), "§7");
        }
        if (!s) {
            com.sc.util.TooltipSC.hintShift(list);
        }
        if (!c) {
            com.sc.util.TooltipSC.hintCtrl(list);
        }
    }

    // ---- cutting: what and how fast (the energy check is SawLogicSC.breakSpeed) ----

    /** What the saw is made for: axe blocks, and wood, leaves, plants, vines, pumpkins / melons, cactus, webs. */
    public static boolean suits(Block block, int meta) {
        if (block.isToolEffective("axe", meta)) {
            return true;
        }
        Material m = block.getMaterial();
        return m == Material.wood || m == Material.leaves || m == Material.plants || m == Material.vine || m == Material.gourd
                || m == Material.cactus || m == Material.web;
    }

    @Override
    public float getDigSpeed(ItemStack stack, Block block, int meta) {
        return suits(block, meta) ? type.speed : 1F;
    }

    @Override
    public Set<String> getToolClasses(ItemStack stack) {
        return TOOLS;
    }

    @Override
    public int getHarvestLevel(ItemStack stack, String toolClass) {
        return TOOLS.contains(toolClass) ? type.harvestLevel : -1;
    }

    /** Webs drop string (like a sword / shears); the rest by the axe's level. */
    @Override
    public boolean canHarvestBlock(Block block, ItemStack stack) {
        return block == Blocks.web || suits(block, 0) && block.getHarvestLevel(0) <= type.harvestLevel;
    }

    /** The saw cuts the block (and the tree / grove / mowed cube) itself. */
    @Override
    public boolean onBlockStartBreak(ItemStack stack, int x, int y, int z, EntityPlayer player) {
        return !player.worldObj.isRemote && SawLogicSC.cut(player, stack, x, y, z);
    }

    /** Only reached when the vanilla harvest ran (a block with a tile entity, or out of charge): pay for it. */
    @Override
    public boolean onBlockDestroyed(ItemStack stack, World world, Block block, int x, int y, int z, EntityLivingBase entity) {
        if (!world.isRemote && entity instanceof EntityPlayer && block.getBlockHardness(world, x, y, z) != 0
                && !overheated(stack) && !((EntityPlayer) entity).capabilities.isCreativeMode) {
            SawLogicSC.pay((EntityPlayer) entity, stack, type.euPerBlock);
        }
        return true;
    }

    // ---- hitting: an axe's blow while it has the charge for it ----

    @Override
    public Multimap getItemAttributeModifiers() {
        Multimap map = HashMultimap.create();
        map.put(SharedMonsterAttributes.attackDamage.getAttributeUnlocalizedName(),
                new AttributeModifier(field_111210_e, "Saw modifier", type.damage, 0));
        return map;
    }

    @Override
    public boolean hitEntity(ItemStack stack, EntityLivingBase target, EntityLivingBase attacker) {
        if (attacker instanceof EntityPlayer && !attacker.worldObj.isRemote && !((EntityPlayer) attacker).capabilities.isCreativeMode) {
            SawLogicSC.pay((EntityPlayer) attacker, stack, type.euPerBlock);
            SawLogicSC.heat((EntityPlayer) attacker, stack, SawFeature.BLOCK_HEAT);
        }
        return true;
    }

    // ---- right-click: a sapling; sneak: charge from a machine / link a chest / unlink on any other block ----

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
                             float hitX, float hitY, float hitZ) {
        TileEntity te = world.getTileEntity(x, y, z);
        if (player.isSneaking()) {
            if (te instanceof TileEntityEnergyBase) {
                if (!world.isRemote) {
                    if (!((TileEntityEnergyBase) te).canItemCharge(player)) {
                        return true;
                    }
                    int moved = ((TileEntityEnergyBase) te).extractForItemCharging(type.maxCharge - chargeOf(stack));
                    charge(stack, moved);
                    player.addChatComponentMessage(new ChatComponentTranslation("sc.chat.weapon.charged", moved, chargeOf(stack), type.maxCharge));
                }
                return true;
            }
            if (te instanceof IInventory && SawFeature.LINK.availableIn(type)) {
                if (!world.isRemote) {
                    NBTTagCompound n = tag(stack);
                    n.setInteger("LinkX", x);
                    n.setInteger("LinkY", y);
                    n.setInteger("LinkZ", z);
                    n.setInteger("LinkDim", world.provider.dimensionId);
                    int d = world.provider.dimensionId;
                    player.addChatComponentMessage(new ChatComponentTranslation("sc.saw.linked", x, y, z,
                            d >= -1 && d <= 1 ? new ChatComponentTranslation("sc.wl.dim." + d) : new ChatComponentTranslation("sc.wl.dim.other", d)));
                }
                return true;
            }
            if (ItemDrillSC.link(stack) != null && !(te instanceof IInventory)) {  // a block with no inventory: the link is dropped
                if (!world.isRemote) {
                    ItemDrillSC.unlink(stack);
                    player.addChatComponentMessage(new ChatComponentTranslation("sc.saw.unlinked"));
                }
                return true;
            }
            return false;
        }
        return isEnabled(stack, SawFeature.SAPLING) && SawLogicSC.plantSapling(player, world, x, y, z, side, hitX, hitY, hitZ);
    }

    // ---- once a second: cooling ----

    @Override
    public void onUpdate(ItemStack stack, World world, Entity entity, int slot, boolean held) {
        if (!world.isRemote && com.sc.util.TickClock.mod(entity, 20) == 0 && heatOf(stack) > 0
                && !(entity instanceof EntityPlayer && DrillLogicSC.digging((EntityPlayer) entity, stack))) {
            addHeat(stack, -type.heatDissipation);
        }
    }

    // ---- IC2: charged by batboxes / MFE / MFSU through the suits' manager ----

    @Override
    public boolean canProvideEnergy(ItemStack stack) {
        return false;
    }

    @Override
    public Item getChargedItem(ItemStack stack) {
        return this;
    }

    @Override
    public Item getEmptyItem(ItemStack stack) {
        return this;
    }

    @Override
    public double getMaxCharge(ItemStack stack) {
        return type.maxCharge;
    }

    @Override
    public int getTier(ItemStack stack) {
        return type.chargeTier.toIc2Tier();
    }

    @Override
    public double getTransferLimit(ItemStack stack) {
        return type.chargeTier.getVoltage();
    }

    @Override
    @Optional.Method(modid = Reference.IC2_MODID)
    public ic2.api.item.IElectricItemManager getManager(ItemStack stack) {
        if (ic2Manager == null) {
            ic2Manager = new ArmorElectricManagerSC();
        }
        return (ic2.api.item.IElectricItemManager) ic2Manager;
    }
}
