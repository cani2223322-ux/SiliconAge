package com.sc.item;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.sc.util.ArmorSuit;
import com.sc.util.SawFeature;
import com.sc.util.SawType;
import com.sc.util.ToolGasSC;
import com.sc.util.ToolLevelSC;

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
 * The Singular saw (its level opens its own functions, ToolLevelSC): gravitational felling of a whole zone (argon a tree), the
 * cross-dimension link, replanting, putting out fire, the trunk grab at range and the vortex mode (plants into singularity crumbs).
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

    /** The saw heats up - the Singular saw with the full Singular suit puts it into the suit (its helium cools it). */
    public static void heat(EntityPlayer p, ItemStack saw, int h) {
        if (h <= 0) {
            return;
        }
        if (dumpsHeat(p, saw)) {
            ArmorLogicSC.addHeat(p, h);
        } else {
            ItemSawSC.addHeat(saw, h);
        }
    }

    /** The Singular saw with the working full Singular suit: its heat goes into the suit. */
    public static boolean dumpsHeat(EntityPlayer p, ItemStack saw) {
        return p != null && ToolLevelSC.isSaw(saw) && ArmorLogicSC.bonusSet(p) == ArmorSuit.SINGULAR;
    }

    // ------------------------------------------------------------------ Singular: levels, modes (client-safe: NBT + creative)

    /** The function works at this saw's level (older functions: whenever the saw has them). Client-safe. */
    public static boolean unlocked(EntityPlayer p, ItemStack saw, SawFeature f) {
        SawType t = ItemSawSC.typeOf(saw);
        if (t == null || f == null || !f.availableIn(t)) {
            return false;
        }
        if (!f.singular()) {
            return true;
        }
        return ToolLevelSC.effectiveLevel(p, saw) >= f.singLevel()
                && (f.branch() == ToolLevelSC.BRANCH_NONE || ToolLevelSC.hasBranch(p, saw, f.branch(), f.singLevel()));
    }

    /** Switched on and open at the saw's level. Client-safe. */
    public static boolean on(EntityPlayer p, ItemStack saw, SawFeature f) {
        return ItemSawSC.isEnabled(saw, f) && unlocked(p, saw, f);
    }

    /** The gravitational felling's half-size (0: off / locked): 4, from level 4 - 6, Lumberjack level 5 - 8. Client-safe. */
    public static int gravRadius(EntityPlayer p, ItemStack saw) {
        if (!on(p, saw, SawFeature.GRAV_FELL)) {
            return 0;
        }
        if (ToolLevelSC.hasBranch(p, saw, ToolLevelSC.SAW_LUMBERJACK, ToolLevelSC.BRANCH_PERK_LEVEL)) {
            return SawFeature.GRAV_RADIUS_LUMBER;
        }
        return ToolLevelSC.effectiveLevel(p, saw) >= 4 ? SawFeature.GRAV_RADIUS_4 : SawFeature.GRAV_RADIUS;
    }

    /** The vortex's zone as it works now (0: off / not the Singular saw), gated by the level like the black hole. Client-safe. */
    public static int vortexSize(EntityPlayer p, ItemStack saw) {
        if (!ToolLevelSC.isSaw(saw)) {
            return 0;
        }
        return com.sc.util.DrillZoneSC.effectiveHole(ItemSawSC.vortexSize(saw), ToolLevelSC.effectiveLevel(p, saw));
    }

    /** The trunk grab's reach (Gardener level 3: farther). */
    public static int grabRange(EntityPlayer p, ItemStack saw) {
        return ToolLevelSC.hasBranch(p, saw, ToolLevelSC.SAW_GARDENER, ToolLevelSC.BRANCH_LEVEL)
                ? SawFeature.GRAB_RANGE_GARDENER : SawFeature.GRAB_RANGE;
    }

    /** One tree's logs at most (Gardener level 5: bigger). */
    public static int fellMax(EntityPlayer p, ItemStack saw) {
        return ToolLevelSC.hasBranch(p, saw, ToolLevelSC.SAW_GARDENER, ToolLevelSC.BRANCH_PERK_LEVEL)
                ? SawFeature.FELL_MAX_GARDENER : SawFeature.FELL_MAX;
    }

    /** The fortune level the switch gives (Quantum set +1, Gardener level 5 +1). Client-safe. */
    public static int fortuneLevel(EntityPlayer p, ItemStack saw) {
        SawType t = ItemSawSC.typeOf(saw);
        if (t == null) {
            return 0;
        }
        return t.fortune + (t == SawType.QUANTUM && p != null && fullSetOf(p, t) ? 1 : 0)
                + (ToolLevelSC.hasBranch(p, saw, ToolLevelSC.SAW_GARDENER, ToolLevelSC.BRANCH_PERK_LEVEL) ? 1 : 0);
    }

    /** The vortex's base cooldown for this size (12x12 only), before the set's -25%. */
    public static int vortexCooldown(int size) {
        return size < 12 ? 0 : SawFeature.VORTEX.cooldownTicks();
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
        boolean grove = ItemSawSC.isEnabled(saw, SawFeature.GROVE) && gravRadius(p, saw) == 0;   // the gravitational felling: full speed
        if (!p.isSneaking() && (isLog(block, meta) ? grove : mowRadius(saw) > 0 && mowable(block))) {
            speed /= 2;
        }
        if (ToolLevelSC.hasBranch(p, saw, ToolLevelSC.SAW_LUMBERJACK, ToolLevelSC.BRANCH_LEVEL)) {
            speed *= SawFeature.LUMBER_SPEED;
        }
        return speed;
    }

    public static int fortune(EntityPlayer p, ItemStack saw) {
        if (!ItemSawSC.isEnabled(saw, SawFeature.FORTUNE) || ItemSawSC.isEnabled(saw, SawFeature.SHEARS)) {
            return 0;
        }
        return fortuneLevel(p, saw);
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
    public static boolean rubber(Block b) {
        cpw.mods.fml.common.registry.GameRegistry.UniqueIdentifier id = cpw.mods.fml.common.registry.GameRegistry.findUniqueIdentifierFor(b);
        String n = id == null ? "" : id.name.toLowerCase(java.util.Locale.ROOT);
        return n.contains("rubwood") || n.contains("rubber");
    }

    private static boolean isLeaves(Block b) {
        return b.getMaterial() == Material.leaves;
    }

    /** A tree's own leaves: not placed by a player (vanilla's no-decay bit, or the placed-blocks record). */
    public static boolean naturalLeaves(World w, Block b, int x, int y, int z) {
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
        int vortex = p.isSneaking() ? 0 : vortexSize(p, saw);
        if (vortex > 0) {
            Boolean r = vortex(p, saw, x, y, z, vortex);
            if (r != null) {
                return r;                                         // null: no singular matter - cut as usual
            }
        }
        List<int[]> logs = new ArrayList<int[]>(), soft = new ArrayList<int[]>();
        int argon = 0;
        if (!p.isSneaking() && isLog(center, meta) && !rubber(center)) {
            int grav = gravRadius(p, saw);
            if (grav > 0) {                                       // the whole zone - if the suit has the argon for all its trees
                logs = trees(p, saw, x, y, z, center, meta, grav, true, SawFeature.GRAV_MAX);
                argon = trunks(w, logs).size() * SawFeature.GRAV_FELL.gasMb();
                if (!ToolGasSC.has(p, SawFeature.GRAV_FELL.gas(), argon)) {
                    ToolGasSC.noGasMessage(p, SawFeature.GRAV_FELL.gas(), argon);
                    logs = new ArrayList<int[]>();
                    argon = 0;
                }
            }
            if (logs.isEmpty() && ItemSawSC.isEnabled(saw, SawFeature.GROVE)) {
                logs = trees(p, saw, x, y, z, center, meta, SawFeature.GROVE_RADIUS, false, SawFeature.GROVE_MAX);
            } else if (logs.isEmpty() && ItemSawSC.isEnabled(saw, SawFeature.FELL)) {
                logs = trees(p, saw, x, y, z, center, meta, 0, false, fellMax(p, saw));
            }
            soft = leavesOf(w, logs, argon > 0 ? SawFeature.GRAV_LEAVES_MAX : SawFeature.LEAVES_MAX);
        } else if (!p.isSneaking() && mowable(center) && mowRadius(saw) > 0) {
            soft = mowed(p, x, y, z, mowRadius(saw));
        }
        List<int[]> bases = on(p, saw, SawFeature.REPLANT) ? trunks(w, logs) : null;
        Harvest h = new Harvest(p, saw, DrillEventsSC.wasPlaced(p, x, y, z));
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
        if (argon > 0) {
            ToolGasSC.drainExact(p, SawFeature.GRAV_FELL.gas(), argon);
            if (w instanceof net.minecraft.world.WorldServer) {
                ((net.minecraft.world.WorldServer) w).func_147487_a("portal", x + 0.5, y + 1, z + 0.5, 60, 2, 2, 2, 0.5);
            }
        }
        if (bases != null) {
            replant(p, bases);
        }
        if (on(p, saw, SawFeature.EXTINGUISH)) {
            extinguish(p, h.box);
        }
        h.deliver(x + 0.5, y + 0.5, z + 0.5);
        return true;
    }

    /** The trees' bottom logs (on soil): one per trunk column (a 2x2 trunk has four) - argon per tree, where saplings go back. */
    private static List<int[]> trunks(World w, List<int[]> logs) {
        List<int[]> out = new ArrayList<int[]>();
        for (int[] l : logs) {
            if (l[1] <= 0) {
                continue;
            }
            Block below = w.getBlock(l[0], l[1] - 1, l[2]);
            if (!isLog(below, w.getBlockMetadata(l[0], l[1] - 1, l[2]))
                    && below.canSustainPlant(w, l[0], l[1] - 1, l[2], net.minecraftforge.common.util.ForgeDirection.UP, (net.minecraftforge.common.IPlantable) net.minecraft.init.Blocks.sapling)) {
                out.add(new int[]{l[0], l[1], l[2], Block.getIdFromBlock(w.getBlock(l[0], l[1], l[2])), w.getBlockMetadata(l[0], l[1], l[2])});
            }
        }
        return out;
    }

    /** Replanting: a sapling from the inventory (of the felled wood's kind when there is one) on each trunk's spot now empty. */
    private static void replant(EntityPlayerMP p, List<int[]> bases) {
        World w = p.worldObj;
        for (int[] b : bases) {
            if (!w.isAirBlock(b[0], b[1], b[2])) {
                continue;
            }
            int slot = saplingSlot(p, Block.getBlockById(b[3]), b[4]);
            if (slot < 0) {
                return;                                           // none left
            }
            ItemStack s = p.inventory.mainInventory[slot];
            Block sap = Block.getBlockFromItem(s.getItem());
            if (!sap.canPlaceBlockAt(w, b[0], b[1], b[2]) || !w.canMineBlock(p, b[0], b[1], b[2])) {
                continue;
            }
            w.setBlock(b[0], b[1], b[2], sap, s.getItem().getMetadata(s.getItemDamage()), 3);
            if (--s.stackSize <= 0) {
                p.inventory.mainInventory[slot] = null;
            }
        }
        p.inventoryContainer.detectAndSendChanges();
    }

    /** A sapling slot: vanilla's own kind for vanilla logs (log 0-3 -> sapling 0-3, log2 0-1 -> sapling 4-5), else the first one. */
    private static int saplingSlot(EntityPlayer p, Block log, int logMeta) {
        int want = log == net.minecraft.init.Blocks.log ? (logMeta & 3) : log == net.minecraft.init.Blocks.log2 ? 4 + (logMeta & 1) : -1;
        int any = -1;
        for (int i = 0; i < p.inventory.mainInventory.length; i++) {
            ItemStack s = p.inventory.mainInventory[i];
            if (!isSapling(s)) {
                continue;
            }
            if (want >= 0 && Block.getBlockFromItem(s.getItem()) == net.minecraft.init.Blocks.sapling && (s.getItemDamage() & 7) == want) {
                return i;
            }
            if (any < 0) {
                any = i;
            }
        }
        return any;
    }

    /** Putting out fire in and right around the cut's box {minX, minY, minZ, maxX, maxY, maxZ} (EXTINGUISH_MAX blocks at most). */
    private static void extinguish(EntityPlayerMP p, int[] box) {
        if (box == null) {
            return;
        }
        World w = p.worldObj;
        int n = 0;
        for (int bx = box[0] - 1; bx <= box[3] + 1; bx++) {
            for (int by = Math.max(0, box[1] - 1); by <= Math.min(255, box[4] + 1); by++) {
                for (int bz = box[2] - 1; bz <= box[5] + 1 && n < SawFeature.EXTINGUISH_MAX; bz++) {
                    if (w.blockExists(bx, by, bz) && w.getBlock(bx, by, bz) == net.minecraft.init.Blocks.fire && w.canMineBlock(p, bx, by, bz)) {
                        w.setBlockToAir(bx, by, bz);
                        n++;
                    }
                }
            }
        }
        if (n > 0) {
            w.playSoundEffect(box[0], box[1], box[2], "random.fizz", 0.5F, 2.6F);
        }
    }

    /**
     * The logs to fell, the clicked one first: its tree (the same wood, linked through the 26 neighbours, not below the
     * click), or with a `radius` (the grove, the gravitational felling) every natural tree whose trunk stands within it -
     * near the click's height (the gravitational felling: 3 blocks up or down). Player-placed logs never. `max` logs at most.
     */
    private static List<int[]> trees(EntityPlayer p, ItemStack saw, int x, int y, int z, Block center, int meta, int radius, boolean grav, int max) {
        World w = p.worldObj;
        boolean grove = radius > 0;
        int reach = grove ? radius + SawFeature.LEAF_REACH : 12;  // how far from the click a crown may spread
        List<int[]> out = new ArrayList<int[]>();
        Set<Long> seen = new LinkedHashSet<Long>();
        List<int[]> queue = new ArrayList<int[]>();
        int[] first = {x, y, z};
        out.add(first);
        queue.add(first);
        seen.add(DrillLogicSC.key(x, y, z));
        if (grove) {                                              // the other trunks around: natural logs near the click's height
            int r = radius, h = grav ? 3 : 1;
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    for (int dy = -h; dy <= h; dy++) {
                        int nx = x + dx, ny = y + dy, nz = z + dz;
                        if (!grav && dx * dx + dz * dz > r * r || ny < 0 || ny > 255 || !w.blockExists(nx, ny, nz) || !seen.add(DrillLogicSC.key(nx, ny, nz))) {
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

    /** The felled trees' own leaves: natural ones linked to their logs, within LEAF_REACH of a log, max at most. */
    private static List<int[]> leavesOf(World w, List<int[]> logs, int max) {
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
        for (int qi = 0; qi < queue.size() && out.size() < max; qi++) {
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
        /** Whether the clicked block (its BreakEvent fired before the saw) was player-placed. */
        final boolean firstPlaced;
        int xp, broken, natural;
        /** What was cut, {minX, minY, minZ, maxX, maxY, maxZ} (null: nothing yet). */
        int[] box;

        Harvest(EntityPlayerMP p, ItemStack saw, boolean firstPlaced) {
            this.p = p;
            this.saw = saw;
            this.firstPlaced = firstPlaced;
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
            if (!(first ? firstPlaced : PlacedChunksSC.placed(w, x, y, z))) {
                natural++;                                        // level points: natural blocks only
            }
            box = box == null ? new int[]{x, y, z, x, y, z}
                    : new int[]{Math.min(box[0], x), Math.min(box[1], y), Math.min(box[2], z), Math.max(box[3], x), Math.max(box[4], y), Math.max(box[5], z)};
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
            DrillLogicSC.LinkTarget link = ItemSawSC.isEnabled(saw, SawFeature.LINK) ? DrillLogicSC.linked(p, saw) : null;   // CROSS_LINK widens it
            IInventory chest = link == null ? null : link.inv;
            int smMb = SawFeature.CROSS_LINK.gasMb();
            boolean warned = false;
            for (ItemStack s : DrillLogicSC.merged(drops)) {
                ItemStack left = s;
                if (chest != null) {
                    if (!link.cross) {
                        left = DrillLogicSC.insert(chest, s);
                    } else if (ToolGasSC.has(p, SawFeature.CROSS_LINK.gas(), smMb)) {
                        left = DrillLogicSC.insert(chest, s);     // another dimension: SM a stack delivered
                        if (left == null || left.stackSize < s.stackSize) {
                            ToolGasSC.drainExact(p, SawFeature.CROSS_LINK.gas(), smMb);
                        }
                    } else if (!warned) {
                        ToolGasSC.noGasMessage(p, SawFeature.CROSS_LINK.gas(), smMb);
                        warned = true;
                    }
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
            DrillLogicSC.addDug(p, saw, natural);                 // the Singular saw's level points (placed blocks give none)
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

    /** A saw key function (SAW_ACTION): the laser, the trunk grab (their switches are safety catches); locked ones do nothing. */
    public static void action(EntityPlayerMP p, SawFeature f) {
        ItemStack saw = held(p);
        if (f == null || saw == null || !unlocked(p, saw, f)) {
            return;
        }
        if (f == SawFeature.LASER) {
            laser(p);
        } else if (f == SawFeature.TRUNK_GRAB) {
            trunkGrab(p);
        }
    }

    // ------------------------------------------------------------------ Singular: the vortex, the trunk grab, the mode wheel

    /** What the vortex takes: everything that grows - logs, leaves, plants, vines, gourds, cactus, cane, webs, mushrooms. */
    public static boolean vortexTakes(Block b, int meta) {
        Material m = b.getMaterial();
        return isLog(b, meta) || m == Material.leaves || m == Material.plants || m == Material.vine || m == Material.gourd
                || m == Material.cactus || m == Material.web || mowable(b);
    }

    /**
     * The vortex (the mode, Shift + wheel): every natural plant block in a size x size zone around the clicked block, from
     * one below it up to size + 2 high, is gone at once - no drops, no XP; singularity crumbs instead (a log a unit, leaves
     * and plants an eighth, ItemSingularCrumbSC.STONE_DIV). Player-placed blocks, tile entities, two-block things stay;
     * spawn protection and a BreakEvent per block (claims). SM 1 mB per VORTEX_BLOCKS_PER_MB blocks, needed for the whole
     * zone before it starts; 12x12 then waits its cooldown.
     * @return true: handled (or still cooling down); false: no EU; null: no singular matter - cut as usual
     */
    private static Boolean vortex(EntityPlayerMP p, ItemStack saw, int x, int y, int z, int size) {
        World w = p.worldObj;
        SawFeature f = SawFeature.VORTEX;
        boolean firstPlaced = DrillEventsSC.wasPlaced(p, x, y, z);
        if (ToolLevelSC.cooldownLeft(saw, f.key(), w) > 0) {
            if (firstPlaced) {
                PlacedChunksSC.mark(w, x, y, z);
            }
            return Boolean.TRUE;
        }
        int lo = size / 2;
        int[] box = {x - lo, Math.max(0, y - 1), z - lo, x - lo + size - 1, Math.min(255, y + size + 2), z - lo + size - 1};
        int smNeed = Math.max(f.gasMb(), com.sc.util.DrillZoneSC.holeGasNeed(com.sc.util.DrillZoneSC.volume(box), SawFeature.VORTEX_BLOCKS_PER_MB));
        if (!ToolGasSC.has(p, f.gas(), smNeed)) {
            ToolGasSC.noGasMessage(p, f.gas(), smNeed);
            return null;
        }
        SawType t = ItemSawSC.typeOf(saw);
        int eu = com.sc.util.DrillZoneSC.holeEu(t.euPerBlock, SawFeature.VORTEX_EU_MUL);
        if (!p.capabilities.isCreativeMode && !canPay(p, saw, eu)) {
            return Boolean.FALSE;
        }
        int removed = 0, logs = 0, soft = 0;
        boolean empty = false;
        List<int[]> gone = new ArrayList<int[]>();
        for (int by = box[4]; by >= box[1] && !empty; by--) {     // top down
            for (int bx = box[0]; bx <= box[3] && !empty; bx++) {
                for (int bz = box[2]; bz <= box[5]; bz++) {
                    if (!w.blockExists(bx, by, bz)) {
                        continue;
                    }
                    Block b = w.getBlock(bx, by, bz);
                    int meta = w.getBlockMetadata(bx, by, bz);
                    boolean first = bx == x && by == y && bz == z;
                    if (b.isAir(w, bx, by, bz) || b.getBlockHardness(w, bx, by, bz) < 0 || !vortexTakes(b, meta)
                            || b.hasTileEntity(meta) || w.getTileEntity(bx, by, bz) != null || !w.canMineBlock(p, bx, by, bz)
                            || DrillLogicSC.twoPart(b) || (first ? firstPlaced : PlacedChunksSC.placed(w, bx, by, bz))) {
                        continue;                                 // placed ones stay: a log house, a garden
                    }
                    if (!p.capabilities.isCreativeMode && !canPay(p, saw, eu)) {
                        empty = true;
                        break;
                    }
                    if (!first && breakDenied(p, w, b, meta, bx, by, bz)) {
                        continue;                                 // claims, private fields
                    }
                    if (!p.capabilities.isCreativeMode && !pay(p, saw, eu)) {
                        empty = true;
                        break;
                    }
                    w.setBlock(bx, by, bz, net.minecraft.init.Blocks.air, 0, 2);
                    removed++;
                    if (isLog(b, meta)) {
                        logs++;
                    } else {
                        soft++;
                    }
                    gone.add(new int[]{bx, by, bz});
                }
            }
        }
        for (int[] g : gone) {                                    // the neighbours learn (cocoa falls, snow layers settle)
            w.notifyBlocksOfNeighborChange(g[0], g[1], g[2], net.minecraft.init.Blocks.air);
        }
        if (empty) {
            p.addChatComponentMessage(new ChatComponentTranslation("sc.saw.empty"));
        }
        if (removed == 0) {
            return Boolean.TRUE;
        }
        ToolGasSC.drainFraction(p, saw, f.gas(), com.sc.util.DrillZoneSC.holeGas(removed, SawFeature.VORTEX_BLOCKS_PER_MB));
        heat(p, saw, com.sc.util.DrillZoneSC.holeHeat(removed, SawFeature.VORTEX_HEAT_PER_BLOCK));
        int cd = vortexCooldown(size);
        if (cd > 0) {
            ToolLevelSC.setCooldown(saw, f.key(), w, ToolLevelSC.cooldownTicks(p, cd));
        }
        if (on(p, saw, SawFeature.EXTINGUISH)) {
            extinguish(p, box);
        }
        DrillLogicSC.addDug(p, saw, removed);
        DrillLogicSC.addCrumbs(p, saw, logs + DrillLogicSC.stoneUnits(saw, soft));
        double cx = x + 0.5, cy = y + size / 2.0, cz = z + 0.5;
        w.playSoundEffect(cx, cy, cz, "mob.endermen.portal", 1F, 0.6F);
        w.playSoundEffect(cx, cy, cz, "mob.enderdragon.wings", 0.6F, 1.4F);
        if (w instanceof net.minecraft.world.WorldServer) {
            net.minecraft.world.WorldServer ws = (net.minecraft.world.WorldServer) w;
            ws.func_147487_a("portal", cx, cy, cz, 160, size / 3.0, size / 3.0, size / 3.0, 1.0);
            ws.func_147487_a("happyVillager", cx, cy, cz, 40, size / 3.0, size / 3.0, size / 3.0, 0.1);
        }
        p.inventoryContainer.detectAndSendChanges();
        return Boolean.TRUE;
    }

    /** A BreakEvent for a block the saw takes beyond the clicked one: cancelled (a claim)? FakePlayers get no packet. */
    private static boolean breakDenied(EntityPlayerMP p, World w, Block b, int meta, int x, int y, int z) {
        net.minecraftforge.event.world.BlockEvent.BreakEvent ev;
        if (p.playerNetServerHandler != null) {
            ev = net.minecraftforge.common.ForgeHooks.onBlockBreakEvent(w, p.theItemInWorldManager.getGameType(), p, x, y, z);
        } else {
            ev = new net.minecraftforge.event.world.BlockEvent.BreakEvent(x, y, z, w, b, meta, p);
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(ev);
        }
        return ev.isCanceled();
    }

    /**
     * The trunk grab (its key, level 3): the tree looked at, up to grabRange blocks away through air, leaves and plants,
     * is felled whole (its leaves too) as if cut at the log the look hits. Every block keeps the rules (BreakEvent, EU);
     * SM gasMb, a short cooldown; the drops come to the player (the magnet, the link) or fall at his feet.
     */
    public static void trunkGrab(EntityPlayerMP p) {
        ItemStack saw = held(p);
        SawFeature f = SawFeature.TRUNK_GRAB;
        if (saw == null || !on(p, saw, f) || ItemSawSC.overheated(saw)) {
            return;
        }
        World w = p.worldObj;
        if (ToolLevelSC.cooldownLeft(saw, f.key(), w) > 0) {
            return;
        }
        if (!ToolGasSC.has(p, f.gas(), f.gasMb())) {
            ToolGasSC.noGasMessage(p, f.gas(), f.gasMb());
            return;
        }
        Vec3 eyes = Vec3.createVectorHelper(p.posX, DrillLogicSC.eyeY(p), p.posZ);
        Vec3 look = p.getLookVec();
        int[] hit = null;
        for (double d = 0.5; d <= grabRange(p, saw) && hit == null; d += 0.2) {
            int x = MathHelper.floor_double(eyes.xCoord + look.xCoord * d);
            int y = MathHelper.floor_double(eyes.yCoord + look.yCoord * d);
            int z = MathHelper.floor_double(eyes.zCoord + look.zCoord * d);
            if (y < 0 || y > 255 || !w.blockExists(x, y, z)) {
                break;
            }
            Block b = w.getBlock(x, y, z);
            int m = w.getBlockMetadata(x, y, z);
            if (isLog(b, m)) {
                if (rubber(b) || PlacedChunksSC.placed(w, x, y, z)) {
                    break;                                        // a rubber tree, a log house: no
                }
                hit = new int[]{x, y, z};
            } else if (!b.isAir(w, x, y, z) && b.getMaterial().blocksMovement() && b.getMaterial() != Material.leaves) {
                break;                                            // a wall in the way
            }
        }
        if (hit == null) {
            p.addChatComponentMessage(new ChatComponentTranslation("sc.saw.grab.none"));
            return;
        }
        Block center = w.getBlock(hit[0], hit[1], hit[2]);
        int meta = w.getBlockMetadata(hit[0], hit[1], hit[2]);
        while (hit[1] > 0 && sameWood(w.getBlock(hit[0], hit[1] - 1, hit[2]), w.getBlockMetadata(hit[0], hit[1] - 1, hit[2]), center, meta)
                && !PlacedChunksSC.placed(w, hit[0], hit[1] - 1, hit[2])) {
            hit[1]--;                                             // the whole tree: from the trunk's foot, not from the eyes' height
        }
        List<int[]> logs = trees(p, saw, hit[0], hit[1], hit[2], center, meta, 0, false, fellMax(p, saw));
        List<int[]> leaves = leavesOf(w, logs, SawFeature.LEAVES_MAX);
        List<int[]> bases = on(p, saw, SawFeature.REPLANT) ? trunks(w, logs) : null;
        Harvest h = new Harvest(p, saw, false);
        SawType t = ItemSawSC.typeOf(saw);
        boolean paid = true;
        for (int i = 0; i < logs.size() && paid; i++) {
            int[] b = logs.get(i);
            paid = h.breakOne(b[0], b[1], b[2], false, i == 0 ? t.euPerBlock : extraCost(p, saw));
        }
        for (int i = 0; i < leaves.size() && paid; i++) {
            int[] b = leaves.get(i);
            paid = h.breakOne(b[0], b[1], b[2], false, softCost(p, saw));
        }
        if (!paid) {
            p.addChatComponentMessage(new ChatComponentTranslation("sc.saw.empty"));
        }
        if (bases != null) {
            replant(p, bases);
        }
        if (on(p, saw, SawFeature.EXTINGUISH)) {
            extinguish(p, h.box);
        }
        h.deliver(p.posX, p.posY + 0.5, p.posZ);
        if (h.broken == 0) {
            return;                                               // nothing cut (no EU / protected): no gas, no cooldown
        }
        ToolGasSC.drainExact(p, f.gas(), f.gasMb());
        ToolLevelSC.setCooldown(saw, f.key(), w, ToolLevelSC.cooldownTicks(p, f.cooldownTicks()));
        w.playSoundAtEntity(p, "mob.endermen.portal", 0.7F, 1.4F);
        if (w instanceof net.minecraft.world.WorldServer) {
            ((net.minecraft.world.WorldServer) w).func_147487_a("portal", hit[0] + 0.5, hit[1] + 1, hit[2] + 0.5, 60, 0.6, 2, 0.6, 0.6);
        }
    }

    /**
     * Shift + wheel with the Singular saw / the K menu's mode button (SAW_MODE), exactly one step per call:
     * off -> 5 -> 9 -> 12 -> off, only the sizes its level opens.
     */
    public static void cycleMode(EntityPlayerMP p, int delta) {
        ItemStack saw = held(p);
        if (!ToolLevelSC.isSaw(saw) || delta == 0 || !BladeSingularSC.wheelReady(p)) {
            return;
        }
        int next = com.sc.util.DrillZoneSC.nextHole(ItemSawSC.vortexSize(saw), delta, ToolLevelSC.effectiveLevel(p, saw));
        if (next == 0) {
            ItemSawSC.setEnabled(saw, SawFeature.VORTEX, false);  // remembers the zone for the key
        } else {
            ItemSawSC.setVortexSize(saw, next);
        }
        p.worldObj.playSoundAtEntity(p, "random.click", 0.3F, next > 0 ? 0.6F + next * 0.05F : 0.5F);
        p.inventoryContainer.detectAndSendChanges();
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
        Harvest h = new Harvest(p, saw, false);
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

    /** A switch from the K screen: a function the saw lacks - or, switching on, one its level hasn't opened - is refused. */
    public static void toggle(EntityPlayer p, ItemStack saw, SawFeature f, boolean on) {
        SawType t = ItemSawSC.typeOf(saw);
        if (t == null || f == null || !f.availableIn(t) || on && !unlocked(p, saw, f)) {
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
