package com.sc.item;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.sc.util.ArmorSuit;
import com.sc.util.SawFeature;
import com.sc.util.SawType;

import net.minecraft.block.Block;
import net.minecraft.block.BlockDeadBush;
import net.minecraft.block.BlockDoublePlant;
import net.minecraft.block.BlockFlower;
import net.minecraft.block.BlockLeaves;
import net.minecraft.block.BlockSapling;
import net.minecraft.block.BlockTallGrass;
import net.minecraft.block.BlockVine;
import net.minecraft.block.material.Material;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraftforge.common.IShearable;
import net.minecraftforge.oredict.OreDictionary;

/**
 * What the saws do, on the server - the drills' rules for wood (DrillLogicSC). The saw pays per block from its own
 * small battery, then from the worn energy armour's chestplate (any suit, above its reserve). Set bonuses (the saw with
 * the full suit of its own tier): Nano - a quarter less EU per block, Quantum - fortune one level higher, Exo - the
 * blocks beyond the first cost half.
 * The saw cuts blocks itself (onBlockStartBreak): a whole tree (its leaves too), every tree of a grove, a mowed cube of
 * grass / flowers / leaves / vines, shears or fortune, charcoal, magnet, the linked chest. Player-placed logs and leaves
 * (PlacedChunksSC, vanilla's no-decay leaves) are never felled with a tree - a log house stays; nor are IC2's rubber
 * trees (their resin). Every extra block keeps the rules: loaded chunks only, spawn protection, a BreakEvent per block
 * (claims, private fields), no tile-entity blocks, nothing unbreakable.
 */
public final class SawLogicSC {

    private static final String LAST_LASER = "scSawLaser";

    private SawLogicSC() {
    }

    public static ItemStack held(EntityPlayer p) {
        ItemStack s = p.getCurrentEquippedItem();
        return ItemSawSC.isSaw(s) ? s : null;
    }

    private static boolean fullSetOf(EntityPlayer p, SawType type) {
        ArmorSuit set = ArmorLogicSC.bonusSet(p);              // none in emergency mode (no helium)
        return set == type.suit || type.suit == ArmorSuit.EXO && set == ArmorSuit.SINGULAR;   // Singular keeps the Exo bonuses
    }

    /** Worn energy armour feeding the saw: the chestplate, any suit - not while it's overheated. */
    private static ItemStack feeder(EntityPlayer p) {
        ItemStack chest = ArmorLogicSC.piece(p, 1);
        return chest == null || ArmorLogicSC.overheated(p) ? null : chest;
    }

    // ------------------------------------------------------------------ energy and heat

    /** EU for one block: economy halves it, the Nano set takes a quarter off (Nano saw). */
    public static int cost(EntityPlayer p, ItemStack saw, int eu) {
        SawType t = ItemSawSC.typeOf(saw);
        float mul = ItemSawSC.isEnabled(saw, SawFeature.ECO) ? 0.5F : 1F;
        if (t == SawType.NANO && fullSetOf(p, t)) {
            mul *= 0.75F;
        }
        return (int) Math.ceil(eu * mul);
    }

    public static boolean canPay(EntityPlayer p, ItemStack saw, int eu) {
        return ItemSawSC.chargeOf(saw) + DrillLogicSC.spare(feeder(p)) >= cost(p, saw, eu);
    }

    /** All or nothing: the saw's own charge first, then the worn chestplate's. */
    public static boolean pay(EntityPlayer p, ItemStack saw, int eu) {
        if (eu <= 0) {
            return true;
        }
        if (!canPay(p, saw, eu)) {
            return false;
        }
        int need = cost(p, saw, eu);
        need -= ItemSawSC.discharge(saw, need);
        if (need > 0) {
            ItemArmorSC.discharge(feeder(p), need);
        }
        return true;
    }

    public static void heat(EntityPlayer p, ItemStack saw, int h) {
        if (h > 0) {
            ItemSawSC.addHeat(saw, h);
        }
    }

    /** Forge BreakSpeed (both sides): out of energy or overheated it cuts like a bare hand; economy, the grove and mowing are slower. */
    public static float breakSpeed(EntityPlayer p, Block block, int meta, float speed) {
        ItemStack saw = held(p);
        if (saw == null || !ItemSawSC.suits(block, meta)) {
            return speed;
        }
        SawType t = ItemSawSC.typeOf(saw);
        if (!p.worldObj.isRemote) {
            DrillLogicSC.markDigging(p);
        }
        if (ItemSawSC.overheated(saw) || !canPay(p, saw, t.euPerBlock)) {
            return Math.min(speed, 0.5F);
        }
        if (ItemSawSC.isEnabled(saw, SawFeature.ECO)) {
            speed /= 2;
        }
        if (!p.isSneaking() && (isLog(block, meta) ? ItemSawSC.isEnabled(saw, SawFeature.GROVE) : mowRadius(saw) > 0 && mowable(block))) {
            speed /= 2;
        }
        return speed;
    }

    public static int fortune(EntityPlayer p, ItemStack saw) {
        SawType t = ItemSawSC.typeOf(saw);
        if (!ItemSawSC.isEnabled(saw, SawFeature.FORTUNE) || ItemSawSC.isEnabled(saw, SawFeature.SHEARS)) {
            return 0;
        }
        return t.fortune + (t == SawType.QUANTUM && fullSetOf(p, t) ? 1 : 0);
    }

    /** Blocks after the first: the Exo set halves them. */
    private static int extraCost(EntityPlayer p, ItemStack saw) {
        SawType t = ItemSawSC.typeOf(saw);
        return t.exoClass() && fullSetOf(p, t) ? (t.euPerBlock + 1) / 2 : t.euPerBlock;
    }

    /** Leaves, grass and the like: a quarter of a block. */
    private static int softCost(EntityPlayer p, ItemStack saw) {
        return Math.max(1, extraCost(p, saw) / 4);
    }

    // ------------------------------------------------------------------ what's what

    /** A log by its material and the ore dictionary ("logWood"), or vanilla's. */
    public static boolean isLog(Block b, int meta) {
        if (b == null || b.getMaterial() != Material.wood) {
            return false;
        }
        if (b instanceof net.minecraft.block.BlockLog) {
            return true;
        }
        Item item = Item.getItemFromBlock(b);
        if (item == null) {
            return false;
        }
        for (int id : OreDictionary.getOreIDs(new ItemStack(item, 1, meta))) {
            if ("logWood".equals(OreDictionary.getOreName(id))) {
                return true;
            }
        }
        return false;
    }

    /** IC2 (and other mods') rubber trees: never felled whole - their resin holes. */
    static boolean rubber(Block b) {
        cpw.mods.fml.common.registry.GameRegistry.UniqueIdentifier id = cpw.mods.fml.common.registry.GameRegistry.findUniqueIdentifierFor(b);
        String n = id == null ? "" : id.name.toLowerCase(java.util.Locale.ROOT);
        return n.contains("rubwood") || n.contains("rubber");
    }

    private static boolean isLeaves(Block b) {
        return b.getMaterial() == Material.leaves;
    }

    /** A tree's own leaves: not placed by a player (vanilla's no-decay bit, or the placed-blocks record). */
    private static boolean naturalLeaves(World w, Block b, int x, int y, int z) {
        if (!isLeaves(b) || PlacedChunksSC.placed(w, x, y, z)) {
            return false;
        }
        return !(b instanceof BlockLeaves) || (w.getBlockMetadata(x, y, z) & 4) == 0;
    }

    /** What mowing takes: leaves, vines, webs, grass, ferns, flowers, dead bushes (no crops, saplings or mushrooms). */
    public static boolean mowable(Block b) {
        Material m = b.getMaterial();
        return m == Material.leaves || m == Material.vine || m == Material.web || b instanceof BlockTallGrass
                || b instanceof BlockFlower || b instanceof BlockDoublePlant || b instanceof BlockDeadBush || b instanceof BlockVine;
    }

    /** The mowed cube's half-size: 2 (5x5), 1 (3x3) or 0. */
    static int mowRadius(ItemStack saw) {
        return ItemSawSC.isEnabled(saw, SawFeature.MOW_5X5) ? 2 : ItemSawSC.isEnabled(saw, SawFeature.MOW_3X3) ? 1 : 0;
    }

    /** One tree's logs are the same block and kind (the low two meta bits are the wood type, the rest the axis). */
    private static boolean sameWood(Block a, int am, Block b, int bm) {
        return a == b && (am & 3) == (bm & 3);
    }

    // ------------------------------------------------------------------ cutting

    /**
     * The block at x, y, z is being broken with the saw (server). @return true when the saw broke it itself; false
     * leaves it to vanilla (a tile-entity block, out of charge, overheated, creative mode).
     */
    public static boolean cut(EntityPlayer player, ItemStack saw, int x, int y, int z) {
        if (!(player instanceof EntityPlayerMP)) {
            return false;
        }
        EntityPlayerMP p = (EntityPlayerMP) player;
        World w = p.worldObj;
        SawType t = ItemSawSC.typeOf(saw);
        if (p.capabilities.isCreativeMode || ItemSawSC.overheated(saw) || !canPay(p, saw, t.euPerBlock) || w.getTileEntity(x, y, z) != null) {
            return false;
        }
        Block center = w.getBlock(x, y, z);
        int meta = w.getBlockMetadata(x, y, z);
        List<int[]> logs = new ArrayList<int[]>(), soft = new ArrayList<int[]>();
        if (!p.isSneaking() && isLog(center, meta) && !rubber(center)
                && (ItemSawSC.isEnabled(saw, SawFeature.FELL) || ItemSawSC.isEnabled(saw, SawFeature.GROVE))) {
            logs = trees(p, saw, x, y, z, center, meta);
            soft = leavesOf(w, logs);
        } else if (!p.isSneaking() && mowable(center) && mowRadius(saw) > 0) {
            soft = mowed(p, x, y, z, mowRadius(saw));
        }
        Harvest h = new Harvest(p, saw);
        if (!h.breakOne(x, y, z, true, t.euPerBlock)) {
            return false;
        }
        for (int[] b : logs) {
            if ((b[0] != x || b[1] != y || b[2] != z) && !h.breakOne(b[0], b[1], b[2], false, extraCost(p, saw))) {
                break;
            }
        }
        for (int[] b : soft) {
            if ((b[0] != x || b[1] != y || b[2] != z) && !h.breakOne(b[0], b[1], b[2], false, softCost(p, saw))) {
                break;
            }
        }
        h.deliver(x + 0.5, y + 0.5, z + 0.5);
        return true;
    }

    /**
     * The logs to fell, the clicked one first: its tree (the same wood, linked through the 26 neighbours, not below the
     * click), or with the grove every natural tree whose trunk stands within GROVE_RADIUS. Player-placed logs never.
     */
    private static List<int[]> trees(EntityPlayer p, ItemStack saw, int x, int y, int z, Block center, int meta) {
        World w = p.worldObj;
        boolean grove = ItemSawSC.isEnabled(saw, SawFeature.GROVE);
        int max = grove ? SawFeature.GROVE_MAX : SawFeature.FELL_MAX;
        int reach = grove ? SawFeature.GROVE_RADIUS + SawFeature.LEAF_REACH : 12;   // how far from the click a crown may spread
        List<int[]> out = new ArrayList<int[]>();
        Set<Long> seen = new LinkedHashSet<Long>();
        List<int[]> queue = new ArrayList<int[]>();
        int[] first = {x, y, z};
        out.add(first);
        queue.add(first);
        seen.add(DrillLogicSC.key(x, y, z));
        if (grove) {                                              // the other trunks around: natural logs near the click's height
            int r = SawFeature.GROVE_RADIUS;
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    for (int dy = -1; dy <= 1; dy++) {
                        int nx = x + dx, ny = y + dy, nz = z + dz;
                        if (dx * dx + dz * dz > r * r || ny < 0 || ny > 255 || !w.blockExists(nx, ny, nz) || !seen.add(DrillLogicSC.key(nx, ny, nz))) {
                            continue;
                        }
                        Block b = w.getBlock(nx, ny, nz);
                        int m = w.getBlockMetadata(nx, ny, nz);
                        if (isLog(b, m) && !rubber(b) && takes(p, nx, ny, nz) && out.size() < max) {
                            int[] c = {nx, ny, nz};
                            out.add(c);
                            queue.add(c);
                        }
                    }
                }
            }
        }
        for (int qi = 0; qi < queue.size() && out.size() < max; qi++) {
            int[] c = queue.get(qi);
            Block cb = w.getBlock(c[0], c[1], c[2]);
            int cm = w.getBlockMetadata(c[0], c[1], c[2]);
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = 0; dy <= 1; dy++) {                 // up and sideways: the stump below the click stays
                    for (int dz = -1; dz <= 1; dz++) {
                        int nx = c[0] + dx, ny = c[1] + dy, nz = c[2] + dz;
                        if (Math.abs(nx - x) > reach || Math.abs(nz - z) > reach || ny > 255 || !w.blockExists(nx, ny, nz)
                                || !seen.add(DrillLogicSC.key(nx, ny, nz))) {
                            continue;
                        }
                        Block b = w.getBlock(nx, ny, nz);
                        int m = w.getBlockMetadata(nx, ny, nz);
                        if (!(grove ? isLog(b, m) && !rubber(b) : sameWood(b, m, cb, cm)) || !takes(p, nx, ny, nz)) {
                            continue;
                        }
                        int[] n = {nx, ny, nz};
                        queue.add(n);
                        if (out.size() < max) {
                            out.add(n);
                        }
                    }
                }
            }
        }
        return out;
    }

    /** The felled trees' own leaves: natural ones linked to their logs, within LEAF_REACH of a log, LEAVES_MAX at most. */
    private static List<int[]> leavesOf(World w, List<int[]> logs) {
        List<int[]> out = new ArrayList<int[]>();
        if (logs.size() < 2) {
            return out;                                           // one log is no tree (a beam, a stump): its leaves stay
        }
        Set<Long> seen = new LinkedHashSet<Long>();
        List<int[]> queue = new ArrayList<int[]>();
        for (int[] l : logs) {
            seen.add(DrillLogicSC.key(l[0], l[1], l[2]));
            queue.add(new int[]{l[0], l[1], l[2], 0});
        }
        int[][] dirs = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        for (int qi = 0; qi < queue.size() && out.size() < SawFeature.LEAVES_MAX; qi++) {
            int[] c = queue.get(qi);
            if (c[3] >= SawFeature.LEAF_REACH) {
                continue;
            }
            for (int[] d : dirs) {
                int nx = c[0] + d[0], ny = c[1] + d[1], nz = c[2] + d[2];
                if (ny < 0 || ny > 255 || !w.blockExists(nx, ny, nz) || !seen.add(DrillLogicSC.key(nx, ny, nz))) {
                    continue;
                }
                Block b = w.getBlock(nx, ny, nz);
                if (naturalLeaves(w, b, nx, ny, nz) && w.getTileEntity(nx, ny, nz) == null) {
                    int[] n = {nx, ny, nz, c[3] + 1};
                    queue.add(n);
                    out.add(n);
                }
            }
        }
        return out;
    }

    /** Mowing: what's mowable in the cube around the clicked block, top down. */
    private static List<int[]> mowed(EntityPlayer p, int x, int y, int z, int r) {
        World w = p.worldObj;
        List<int[]> out = new ArrayList<int[]>();
        for (int by = y + r; by >= y - r; by--) {
            for (int bx = x - r; bx <= x + r; bx++) {
                for (int bz = z - r; bz <= z + r; bz++) {
                    if (by >= 0 && by <= 255 && w.blockExists(bx, by, bz) && mowable(w.getBlock(bx, by, bz)) && takes(p, bx, by, bz)) {
                        out.add(new int[]{bx, by, bz});
                    }
                }
            }
        }
        return out;
    }

    /** What the extra blocks may be: loaded, breakable, no tile entity, not placed by a player, something the saw is for. */
    private static boolean takes(EntityPlayer p, int x, int y, int z) {
        World w = p.worldObj;
        if (y < 0 || y > 255 || !w.blockExists(x, y, z)) {
            return false;
        }
        Block b = w.getBlock(x, y, z);
        int meta = w.getBlockMetadata(x, y, z);
        return !b.isAir(w, x, y, z) && !b.getMaterial().isLiquid() && b.getBlockHardness(w, x, y, z) >= 0
                && w.getTileEntity(x, y, z) == null && ItemSawSC.suits(b, meta) && !PlacedChunksSC.placed(w, x, y, z);
    }

    /** One cut's harvest: breaks blocks one by one, collects the drops and XP, hands them over at the end. */
    private static final class Harvest {
        final EntityPlayerMP p;
        final ItemStack saw;
        final World w;
        final int fortune;
        final boolean shears, charcoal;
        final ItemStack shearTool = new ItemStack(Items.shears);
        final List<ItemStack> drops = new ArrayList<ItemStack>();
        int xp, broken;

        Harvest(EntityPlayerMP p, ItemStack saw) {
            this.p = p;
            this.saw = saw;
            this.w = p.worldObj;
            this.fortune = fortune(p, saw);
            this.shears = ItemSawSC.isEnabled(saw, SawFeature.SHEARS);
            this.charcoal = ItemSawSC.isEnabled(saw, SawFeature.CHARCOAL);
        }

        /** @return false when it couldn't be paid for (the cut stops there) */
        boolean breakOne(int x, int y, int z, boolean first, int eu) {
            Block block = w.getBlock(x, y, z);
            int meta = w.getBlockMetadata(x, y, z);
            if (block.isAir(w, x, y, z) || block.getBlockHardness(w, x, y, z) < 0) {
                return true;
            }
            if (!first) {                                         // the clicked block's event vanilla has fired already
                if (!canPay(p, saw, eu)) {
                    return false;
                }
                if (!w.canMineBlock(p, x, y, z)) {
                    return true;                                  // spawn protection - skip it, go on
                }
                net.minecraftforge.event.world.BlockEvent.BreakEvent ev;
                if (p.playerNetServerHandler != null) {
                    ev = net.minecraftforge.common.ForgeHooks.onBlockBreakEvent(w, p.theItemInWorldManager.getGameType(), p, x, y, z);
                } else {                                          // a FakePlayer (a mod's machine): Forge's hook would send it a packet
                    ev = new net.minecraftforge.event.world.BlockEvent.BreakEvent(x, y, z, w, block, meta, p);
                    net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(ev);
                }
                if (ev.isCanceled()) {
                    return true;                                  // protected (a mod's claim) - skip it, go on
                }
            }
            if (!pay(p, saw, eu)) {
                return false;
            }
            boolean canHarvest = block.canHarvestBlock(p, meta) || block.getMaterial() == Material.leaves || mowable(block);
            ArrayList<ItemStack> got = new ArrayList<ItemStack>();
            boolean sheared = false;
            if (shears && block instanceof IShearable && ((IShearable) block).isShearable(shearTool, w, x, y, z)) {
                got.addAll(((IShearable) block).onSheared(shearTool, w, x, y, z, 0));
                sheared = true;
            } else if (canHarvest) {
                got.addAll(block.getDrops(w, x, y, z, meta, fortune));
            }
            net.minecraftforge.event.ForgeEventFactory.fireBlockHarvesting(got, w, block, x, y, z, meta, sheared ? 0 : fortune, 1F, sheared, p);
            if (!sheared && canHarvest) {
                xp += block.getExpDrop(w, meta, fortune);
            }
            boolean wood = block.getMaterial() == Material.wood;
            block.onBlockHarvested(w, x, y, z, meta, p);
            if (block.removedByPlayer(w, p, x, y, z, canHarvest)) {
                block.onBlockDestroyedByPlayer(w, x, y, z, meta);
            }
            if (broken < 24) {                                    // a giant tree: no hundreds of particle bursts
                w.playAuxSFX(2001, x, y, z, Block.getIdFromBlock(block) + (meta << 12));
            }
            for (ItemStack s : got) {
                if (s != null && s.stackSize > 0) {
                    if (charcoal && wood) {
                        drops.addAll(DrillLogicSC.smelted(s));    // logs -> charcoal
                    } else {
                        drops.add(s);
                    }
                }
            }
            broken++;
            heat(p, saw, SawFeature.BLOCK_HEAT);
            return true;
        }

        /** Drops to the linked chest (link), the inventory (magnet) or the ground at the clicked block; XP to the player. */
        void deliver(double x, double y, double z) {
            DrillLogicSC.LinkTarget link = ItemSawSC.isEnabled(saw, SawFeature.LINK) ? DrillLogicSC.linked(p, saw) : null;
            IInventory chest = link == null || link.cross ? null : link.inv;
            for (ItemStack s : DrillLogicSC.merged(drops)) {
                ItemStack left = s;
                if (chest != null) {
                    left = DrillLogicSC.insert(chest, s);
                }
                if (left != null && ItemSawSC.isEnabled(saw, SawFeature.MAGNET)) {
                    p.inventory.addItemStackToInventory(left);    // takes what fits, shrinking the stack
                }
                if (left != null && left.stackSize > 0) {
                    EntityItem e = new EntityItem(w, x, y, z, left);
                    e.delayBeforeCanPickup = 10;
                    w.spawnEntityInWorld(e);
                }
            }
            if (chest != null) {
                chest.markDirty();
            }
            if (xp > 0) {
                w.spawnEntityInWorld(new EntityXPOrb(w, p.posX, p.posY + 0.5, p.posZ, xp));
            }
            p.inventoryContainer.detectAndSendChanges();
        }
    }

    // ------------------------------------------------------------------ sapling, laser, switches

    /** A sapling (vanilla's or the ore dictionary's "treeSapling") from the inventory. */
    private static boolean isSapling(ItemStack s) {
        if (s == null || !(s.getItem() instanceof ItemBlock)) {
            return false;
        }
        if (Block.getBlockFromItem(s.getItem()) instanceof BlockSapling) {
            return true;
        }
        for (int id : OreDictionary.getOreIDs(s)) {
            if ("treeSapling".equals(OreDictionary.getOreName(id))) {
                return true;
            }
        }
        return false;
    }

    /** Right-click: a sapling from the inventory goes where a sapling in hand would. */
    public static boolean plantSapling(EntityPlayer p, World w, int x, int y, int z, int side, float hx, float hy, float hz) {
        for (int i = 0; i < p.inventory.mainInventory.length; i++) {
            ItemStack s = p.inventory.mainInventory[i];
            if (isSapling(s)) {
                boolean placed = s.tryPlaceItemIntoWorld(p, w, x, y, z, side, hx, hy, hz);
                if (s.stackSize <= 0) {
                    p.inventory.mainInventory[i] = null;
                }
                return placed;
            }
        }
        return false;
    }

    /** A saw key function (SAW_ACTION): the laser (its switch is a safety catch). */
    public static void action(EntityPlayerMP p, SawFeature f) {
        if (f == SawFeature.LASER) {
            laser(p);
        }
    }

    /** Exo, on its key: a beam cuts wood, leaves and plants LASER_RANGE blocks ahead (the blocks' price; stopped by anything else). */
    public static void laser(EntityPlayer player) {
        ItemStack saw = held(player);
        if (!(player instanceof EntityPlayerMP) || saw == null || !ItemSawSC.isEnabled(saw, SawFeature.LASER) || ItemSawSC.overheated(saw)) {
            return;
        }
        EntityPlayerMP p = (EntityPlayerMP) player;
        NBTTagCompound data = p.getEntityData();
        long now = p.worldObj.getTotalWorldTime();
        if (now - data.getLong(LAST_LASER) < SawFeature.LASER_COOLDOWN) {
            return;
        }
        Vec3 eyes = Vec3.createVectorHelper(p.posX, p.posY + p.getEyeHeight(), p.posZ);
        Vec3 look = p.getLookVec();
        Set<Long> seen = new LinkedHashSet<Long>();
        Harvest h = new Harvest(p, saw);
        for (double d = 1; d <= SawFeature.LASER_RANGE; d += 0.25) {
            int x = MathHelper.floor_double(eyes.xCoord + look.xCoord * d);
            int y = MathHelper.floor_double(eyes.yCoord + look.yCoord * d);
            int z = MathHelper.floor_double(eyes.zCoord + look.zCoord * d);
            if (!seen.add(DrillLogicSC.key(x, y, z)) || p.worldObj.isAirBlock(x, y, z)) {
                continue;
            }
            boolean ok = y >= 0 && y <= 255 && p.worldObj.blockExists(x, y, z) && p.worldObj.getTileEntity(x, y, z) == null
                    && ItemSawSC.suits(p.worldObj.getBlock(x, y, z), p.worldObj.getBlockMetadata(x, y, z))
                    && p.worldObj.getBlock(x, y, z).getBlockHardness(p.worldObj, x, y, z) >= 0;
            if (!ok) {
                break;                                            // stopped by something it can't take
            }
            Block b = p.worldObj.getBlock(x, y, z);
            if (!h.breakOne(x, y, z, false, isLog(b, p.worldObj.getBlockMetadata(x, y, z)) ? extraCost(p, saw) : softCost(p, saw))) {
                p.addChatComponentMessage(new ChatComponentTranslation("sc.saw.empty"));
                break;
            }
        }
        h.deliver(p.posX, p.posY + 0.5, p.posZ);
        if (h.broken == 0) {
            return;                                               // nothing cut (no EU / air): no heat, no cooldown, no beam
        }
        data.setLong(LAST_LASER, now);
        heat(p, saw, SawFeature.LASER_HEAT);
        p.worldObj.playSoundAtEntity(p, "mob.ghast.fireball", 0.6F, 2F);
        if (p.worldObj instanceof net.minecraft.world.WorldServer) {
            for (double d = 1; d <= SawFeature.LASER_RANGE; d += 0.5) {
                ((net.minecraft.world.WorldServer) p.worldObj).func_147487_a("happyVillager", eyes.xCoord + look.xCoord * d,
                        eyes.yCoord + look.yCoord * d - 0.2, eyes.zCoord + look.zCoord * d, 1, 0.05, 0.05, 0.05, 0);
            }
        }
    }

    /** A switch from the K screen: a function the saw lacks is refused. */
    public static void toggle(EntityPlayer p, ItemStack saw, SawFeature f, boolean on) {
        SawType t = ItemSawSC.typeOf(saw);
        if (t == null || f == null || !f.availableIn(t)) {
            return;
        }
        ItemSawSC.setEnabled(saw, f, on);
        p.inventoryContainer.detectAndSendChanges();
    }

    /** For the set-bonus line of the armour screen. */
    public static boolean setBonus(EntityPlayer p, ItemStack saw) {
        SawType t = ItemSawSC.typeOf(saw);
        return t != null && fullSetOf(p, t);
    }
}
