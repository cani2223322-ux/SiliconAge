package com.sc.tileentity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.sc.energy.Tier;
import com.sc.energy.TileEntityEnergyBase;
import com.sc.item.SawLogicSC;
import com.sc.machine.UpgradeType;

import net.minecraft.block.Block;
import net.minecraft.block.IGrowable;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.AxisAlignedBB;
import net.minecraftforge.common.IShearable;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * The Tree Farm (LV, 2026-12-06): a field BASE_SIZE x BASE_SIZE (Area modules: 13, 17), HEIGHT blocks high, on the level the machine
 * stands on, moved by the offsets as the Autofarm's. Saplings go into spots every second block (dx, dz even from the field's centre;
 * the dark oak as a 2 x 2 square from its spot), from the sapling slots - vanilla's six and IC2's rubber, one kind, in stripes or by
 * shares. A grown natural tree is felled whole in one go - logs, its leaves, vines and cocoa - top down, as far as the energy lasts
 * (the rest next round); player-placed logs and leaves are never touched, nor another player's private field zone. The leaves give
 * their saplings and apples (the Shears module: the leaves themselves, the saplings still by chance); saplings are kept up to
 * SAPLING_RESERVE a kind for replanting. Rubber trees are never felled: the Tapping module takes the resin from their wet holes.
 * Bone meal or Forestry's fertiliser speeds the saplings. Energy is paid per action (as the Autofarm), nothing while it waits.
 */
public class TileEntityTreeFarmSC extends TileEntityEnergyBase implements ISidedInventory, IZoneFrameSC {

    public static final int T_OAK = 0, T_SPRUCE = 1, T_BIRCH = 2, T_JUNGLE = 3, T_ACACIA = 4, T_DARK_OAK = 5, T_RUBBER = 6, TREES = 7;
    public static final int MODE_ONE = 0, MODE_STRIPES = 1, MODE_SHARES = 2, MODES = 3;
    public static final int MAX_SHARE = 10;
    public static final int BASE_SIZE = 9, RANGE_STEP = 2, MAX_RANGE_MODULES = 2;
    public static final int MAX_OFFSET = 8, MAX_OFFSET_Y = 4;
    /** The field's height: logs and leaves above the ground level up to this. */
    public static final int HEIGHT = 35;
    /** EU: planting a sapling, a log, a leaf (vine, cocoa), a dose of fertiliser, a resin hole tapped. */
    public static final int PLANT_EU = 20, LOG_EU = 40, LEAF_EU = 5, FERT_EU = 100, TAP_EU = 20;
    /** The buffer: a big spruce's worth. */
    public static final int BUFFER = 20000;
    /** One round every CYCLE ticks: one tree felled (or its rest), up to OPS_PER_CYCLE saplings planted / holes tapped, one dose. */
    public static final int CYCLE = 20, OPS_PER_CYCLE = 4, FERT_PER_CYCLE = 1, PUSH_EVERY = 10;
    public static final int SAPLING_RESERVE = 64;
    /** One tree's logs and soft blocks at most; how far a crown may reach from its trunk. */
    public static final int MAX_LOGS = 256, MAX_SOFT = 1024, CROWN_REACH = 6;
    public static final int SHOW_TICKS = 1200;

    public static final int SAPLING_SLOTS = 6, FIRST_SAPLING = 0, FERT_SLOTS = 2, FIRST_FERT = SAPLING_SLOTS, OUT_SLOTS = 9,
            FIRST_OUT = FIRST_FERT + FERT_SLOTS, UPGRADE_SLOTS = 3, FIRST_UPGRADE_SLOT = FIRST_OUT + OUT_SLOTS,
            ALL_SLOTS = FIRST_UPGRADE_SLOT + UPGRADE_SLOTS;
    public static final String ITEM_UPGRADES_KEY = "UpgradesSC";

    /** ST_READY: on, the trees are growing; ST_NO_TAP: rubber trees stand there, no Tapping module. */
    public static final int ST_OFF = 0, ST_NO_SAPLINGS = 1, ST_READY = 2, ST_NO_ENERGY = 3, ST_WORKING = 4, ST_FULL = 5, ST_NO_SOIL = 6,
            ST_NO_TAP = 7;

    private final ItemStack[] slots = new ItemStack[ALL_SLOTS];
    private ForgeDirection facing = ForgeDirection.NORTH;
    private int mode = MODE_ONE, tree = T_OAK, stripeMask = 7, offX, offY, offZ;
    private final int[] shares = {4, 3, 3, 0, 0, 0, 0};
    private long showUntil;
    private String showBy = "";
    private int status, planted, missing;
    private boolean showing;
    private int cursor, fertDoses;
    /** What the rounds did (the self-test, the world test). */
    public int donePlanted, doneLogs, doneLeaves, doneTrees, doneTapped, doneFertilised;

    private final com.sc.util.OwnerSC owner = new com.sc.util.OwnerSC();
    private com.sc.handler.NetViewNetSC.Claims claims;

    public TileEntityTreeFarmSC() {
        super(Tier.LV);
    }

    // ------------------------------------------------------------------ settings

    public ForgeDirection getFacing() {
        return facing;
    }

    public void setFacing(ForgeDirection f) {
        if (f != null && f.offsetY == 0 && f != ForgeDirection.UNKNOWN) {
            facing = f;
            markDirty();
        }
    }

    public void setOwner(EntityPlayer p) {
        owner.set(p);
        claims = null;
        markDirty();
    }

    public int getMode() {
        return mode;
    }

    public void setMode(int m) {
        if (m >= 0 && m < MODES) {
            mode = m;
            markDirty();
        }
    }

    public int getTree() {
        return tree;
    }

    /** The tree button: in MODE_ONE picks the kind, in MODE_STRIPES puts it in or out of the rows (one stays in). */
    public void treeButton(int t) {
        if (t < 0 || t >= TREES) {
            return;
        }
        if (mode == MODE_STRIPES) {
            int m = stripeMask ^ (1 << t);
            if (m != 0) {
                stripeMask = m;
            }
        } else {
            tree = t;
        }
        markDirty();
    }

    public boolean inStripes(int t) {
        return (stripeMask & (1 << t)) != 0;
    }

    public int getShare(int t) {
        return shares[t];
    }

    public void changeShare(int t, int by) {
        if (t >= 0 && t < TREES) {
            shares[t] = Math.max(0, Math.min(MAX_SHARE, shares[t] + by));
            markDirty();
        }
    }

    public int getOffset(int axis) {
        return axis == 0 ? offX : axis == 1 ? offY : offZ;
    }

    public void changeOffset(int axis, int by) {
        if (axis == 0) {
            offX = clamp(offX + by, MAX_OFFSET);
        } else if (axis == 1) {
            offY = clamp(offY + by, MAX_OFFSET_Y);
        } else {
            offZ = clamp(offZ + by, MAX_OFFSET);
        }
        markDirty();
    }

    public void centre() {
        offX = offY = offZ = 0;
        markDirty();
    }

    private static int clamp(int v, int max) {
        return Math.max(-max, Math.min(max, v));
    }

    /** Mode, kind, stripes packed for the screen (the shares apart: 7 x 4 bits). */
    public int settingsFlags() {
        return mode | (tree << 2) | (stripeMask << 5);
    }

    public void setSettingsClient(int f) {
        mode = f & 3;
        tree = Math.min(TREES - 1, (f >> 2) & 7);
        stripeMask = (f >> 5) & 127;
    }

    public int sharesFlags() {
        int f = 0;
        for (int t = 0; t < TREES; t++) {
            f |= shares[t] << (4 * t);
        }
        return f;
    }

    public void setSharesClient(int f) {
        for (int t = 0; t < TREES; t++) {
            shares[t] = (f >> (4 * t)) & 15;
        }
    }

    public int offsetFlags() {
        return (offX + 16) | ((offY + 16) << 5) | ((offZ + 16) << 10);
    }

    public void setOffsetsClient(int f) {
        offX = (f & 31) - 16;
        offY = ((f >> 5) & 31) - 16;
        offZ = ((f >> 10) & 31) - 16;
    }

    public int screenFlags() {
        return (status & 0xFF) | (Math.min(planted, 0xFFFF) << 8) | (isShowing() ? 1 << 24 : 0) | ((missing & 7) << 25);
    }

    public void setScreenClient(int f) {
        status = f & 0xFF;
        planted = (f >> 8) & 0xFFFF;
        showing = (f & (1 << 24)) != 0;
        missing = (f >> 25) & 7;
    }

    public int getStatus() {
        return status;
    }

    /** Spots with a sapling or a tree. */
    public int getPlanted() {
        return planted;
    }

    public int getMissing() {
        return missing;
    }

    // ------------------------------------------------------------------ the frame

    public void toggleShow(EntityPlayer p) {
        if (worldObj == null) {
            return;
        }
        boolean off = isShowing() && p != null && p.getCommandSenderName().equals(showBy);
        showUntil = off ? 0 : worldObj.getTotalWorldTime() + SHOW_TICKS;
        showBy = off || p == null ? "" : p.getCommandSenderName();
        worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
    }

    public boolean isShowing() {
        if (worldObj != null && worldObj.isRemote) {
            return showing;
        }
        return worldObj != null && worldObj.getTotalWorldTime() < showUntil;
    }

    @Override
    public boolean frameFor(EntityPlayer p) {
        return worldObj != null && p != null && worldObj.getTotalWorldTime() < showUntil && p.getCommandSenderName().equals(showBy);
    }

    @Override
    @cpw.mods.fml.relauncher.SideOnly(cpw.mods.fml.relauncher.Side.CLIENT)
    public AxisAlignedBB getRenderBoundingBox() {
        return showUntil > 0 ? INFINITE_EXTENT_AABB : super.getRenderBoundingBox();
    }

    @Override
    @cpw.mods.fml.relauncher.SideOnly(cpw.mods.fml.relauncher.Side.CLIENT)
    public double getMaxRenderDistanceSquared() {
        return 96 * 96;
    }

    // ------------------------------------------------------------------ the field

    public int halfSize() {
        return BASE_SIZE / 2 + RANGE_STEP * Math.min(MAX_RANGE_MODULES, upgradeCount(UpgradeType.FARM_RANGE));
    }

    public int zoneSize() {
        return halfSize() * 2 + 1;
    }

    public int groundY() {
        return yCoord - 1 + offY;
    }

    /** The field {x1, y1, z1, x2, y2, z2}, inclusive: the ground and HEIGHT blocks above it. */
    public int[] zone() {
        int h = halfSize(), cx = xCoord + offX, cz = zCoord + offZ, gy = groundY();
        return new int[]{cx - h, gy, cz - h, cx + h, gy + HEIGHT, cz + h};
    }

    /** Spots on a side: dx = -h, -h + 2 .. h (h is even). */
    public static int spotsOnSide(int half) {
        return half + 1;
    }

    /** The kind a spot (column i, row j of an m x m grid of spots) is meant to carry. */
    public int treeFor(int i, int j, int m) {
        if (mode == MODE_STRIPES) {
            int k = 0;
            int[] on = new int[TREES];
            for (int t = 0; t < TREES; t++) {
                if (inStripes(t)) {
                    on[k++] = t;
                }
            }
            return k == 0 ? tree : on[j % k];
        }
        if (mode == MODE_SHARES) {
            int sum = 0;
            for (int s : shares) {
                sum += s;
            }
            if (sum == 0) {
                return tree;
            }
            long cell = (long) j * m + i, total = (long) m * m, cum = 0;
            for (int t = 0; t < TREES; t++) {
                cum += shares[t];
                if (cell * sum < total * cum) {
                    return t;
                }
            }
            return TREES - 1;
        }
        return tree;
    }

    // ------------------------------------------------------------------ saplings: vanilla's and IC2's rubber

    private static ItemStack rubberSapling, resin;
    private static Block rubberSaplingBlock, rubberWood;
    private static boolean ic2Looked;

    private static void lookUpIc2() {
        if (ic2Looked) {
            return;
        }
        ic2Looked = true;
        if (!cpw.mods.fml.common.Loader.isModLoaded("IC2")) {
            return;
        }
        try {
            rubberSapling = ic2.api.item.IC2Items.getItem("rubberSapling");
            resin = ic2.api.item.IC2Items.getItem("resin");
            ItemStack wood = ic2.api.item.IC2Items.getItem("rubberWood");
            rubberSaplingBlock = rubberSapling == null ? null : Block.getBlockFromItem(rubberSapling.getItem());
            rubberWood = wood == null ? null : Block.getBlockFromItem(wood.getItem());
        } catch (Throwable t) {
            rubberSapling = resin = null;
            rubberSaplingBlock = rubberWood = null;
        }
    }

    /** IC2's rubber trees can be planted (IC2 is there). */
    public static boolean hasRubber() {
        lookUpIc2();
        return rubberSapling != null && rubberSaplingBlock != null;
    }

    /** The kind a sapling item is (-1: not one we plant). */
    public static int treeOfSapling(ItemStack s) {
        if (s == null) {
            return -1;
        }
        if (Block.getBlockFromItem(s.getItem()) == Blocks.sapling) {
            int m = s.getItemDamage() & 7;
            return m <= T_DARK_OAK ? m : -1;
        }
        lookUpIc2();
        return rubberSapling != null && s.getItem() == rubberSapling.getItem() ? T_RUBBER : -1;
    }

    public static boolean isSapling(ItemStack s) {
        return treeOfSapling(s) >= 0;
    }

    /** The kind a sapling block in the world is (-1: none). */
    private static int treeOfBlock(Block b, int meta) {
        lookUpIc2();
        if (rubberSaplingBlock != null && b == rubberSaplingBlock) {
            return T_RUBBER;
        }
        if (b == Blocks.sapling) {
            int m = meta & 7;
            return m <= T_DARK_OAK ? m : -1;
        }
        return -1;
    }

    public static boolean isFertiliser(ItemStack s) {
        return TileEntityAutofarmSC.isFertiliser(s);
    }

    // ------------------------------------------------------------------ modules

    public static boolean acceptsModule(ItemStack s) {
        if (s == null || !(s.getItem() instanceof com.sc.item.ItemUpgradeSC)) {
            return false;
        }
        UpgradeType t = com.sc.item.ItemUpgradeSC.typeOf(s);
        return t == UpgradeType.FARM_RANGE || t == UpgradeType.TREE_SHEARS || t == UpgradeType.TREE_TAP || t == UpgradeType.TRANSFORMER
                || t == UpgradeType.UNIVERSAL_TRANSFORMER || t == UpgradeType.ENERGY_STORAGE;
    }

    public int upgradeCount(UpgradeType type) {
        int n = 0;
        for (int i = FIRST_UPGRADE_SLOT; i < ALL_SLOTS; i++) {
            ItemStack s = slots[i];
            if (s != null && s.getItem() instanceof com.sc.item.ItemUpgradeSC && com.sc.item.ItemUpgradeSC.typeOf(s) == type) {
                n += s.stackSize;
            }
        }
        return Math.min(n, UpgradeType.MAX_EFFECTIVE);
    }

    public boolean shears() {
        return upgradeCount(UpgradeType.TREE_SHEARS) > 0;
    }

    public boolean taps() {
        return upgradeCount(UpgradeType.TREE_TAP) > 0;
    }

    @Override
    public boolean acceptsAnyVoltage() {
        return upgradeCount(UpgradeType.UNIVERSAL_TRANSFORMER) > 0;
    }

    @Override
    public Tier inputTier() {
        return acceptsAnyVoltage() ? Tier.max() : Tier.byOrdinal(getTier().ordinal() + upgradeCount(UpgradeType.TRANSFORMER));
    }

    @Override
    public int getMaxEnergyStored() {
        return BUFFER + upgradeCount(UpgradeType.ENERGY_STORAGE) * UpgradeType.STORAGE_PER_UPGRADE;
    }

    private int lastSinkKey = Tier.LV.ordinal();

    private int sinkKey() {
        return acceptsAnyVoltage() ? -1 : inputTier().ordinal();
    }

    private void modulesChanged() {
        int key = sinkKey();
        if (key != lastSinkKey) {
            lastSinkKey = key;
            if (worldObj != null && !worldObj.isRemote) {
                refreshEnergyNet();
            }
        }
    }

    // ------------------------------------------------------------------ ticking

    @Override
    public boolean canUpdate() {
        return true;
    }

    @Override
    public void updateEntity() {
        if (worldObj == null || worldObj.isRemote) {
            return;
        }
        modulesChanged();
        long now = worldObj.getTotalWorldTime();
        if (now % PUSH_EVERY == 0) {
            pushOut();
        }
        if (showUntil > 0 && now >= showUntil) {
            showUntil = 0;
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        } else if (showUntil > 0 && now % 5 == 0 && !java.util.Arrays.equals(zone(), sentZone)) {
            sentZone = zone();
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        }
        if (now % CYCLE != 0) {
            return;
        }
        claims = null;
        work();
    }

    public boolean mayTend(int x, int y, int z) {
        if (TileEntityFieldGeneratorSC.refusesMachine(worldObj, owner, xCoord, yCoord, zCoord, x, y, z)) {
            return false;
        }
        if (claims == null) {
            claims = new com.sc.handler.NetViewNetSC.Claims(worldObj, owner.profile(this));
        }
        return !claims.refused(x, y, z);
    }

    private static final int NOTHING = 0, DID = 1, NO_ENERGY = 2, NO_SAPLING = 3, FULL = 4, NO_TAP = 5;

    /**
     * The spot (dx, dz) of a field with this half size: dark oak's square needs the next row and column inside the field too, and
     * takes every other spot only - squares on neighbouring spots would touch and grow into one wood.
     */
    public static boolean squareFits(int half, int dx, int dz) {
        return dx + 1 <= half && dz + 1 <= half && ((dx + half) / 2) % 2 == 0 && ((dz + half) / 2) % 2 == 0;
    }

    /** One round: every spot looked over (counted), one tree felled, up to OPS_PER_CYCLE plantings / tappings, then the fertiliser. */
    private void work() {
        int h = halfSize(), m = spotsOnSide(h), total = m * m, gy = groundY(), cx = xCoord + offX, cz = zCoord + offZ;
        boolean on = switchedOn();
        int ops = 0, last = -1, soil = 0, count = 0;
        boolean felled = false, noEnergy = false, noSapling = false, full = false, noTap = false, did = false;
        List<int[]> growing = new ArrayList<int[]>();
        for (int s = 0; s < total; s++) {
            int k = (cursor + s) % total, i = k % m, j = k / m, dx = i * 2 - h, dz = j * 2 - h, x = cx + dx, z = cz + dz;
            if (x == xCoord && gy + 1 == yCoord && z == zCoord || !worldObj.blockExists(x, gy, z)) {
                continue;                                          // the machine's own spot
            }
            Block a = worldObj.getBlock(x, gy + 1, z);
            int am = worldObj.getBlockMetadata(x, gy + 1, z);
            boolean rub = isRubberWood(a), log = rub || SawLogicSC.isLog(a, am);
            int sap = treeOfBlock(a, am);
            if (log || sap >= 0 || soil(worldObj.getBlock(x, gy, z))) {
                soil++;
            }
            if (log || sap >= 0) {
                count++;
            }
            if (sap >= 0) {
                growing.add(new int[]{x, gy + 1, z});
            }
            int want = treeFor(i, j, m);
            if (!on || !mayTend(x, gy + 1, z)) {
                continue;
            }
            int r = NOTHING;
            if (rub) {
                r = taps() ? (ops < OPS_PER_CYCLE ? tap(x, gy + 1, z, OPS_PER_CYCLE - ops) : NOTHING) : NO_TAP;
            } else if (log) {
                if (!felled && !com.sc.item.PlacedChunksSC.placed(worldObj, x, gy + 1, z)) {
                    r = fell(x, gy + 1, z, gy);
                    felled = r == DID || r == NO_ENERGY || r == FULL;
                }
            } else if (ops < OPS_PER_CYCLE) {
                r = plant(x, gy, z, dx, dz, h, want);
            }
            if (r == DID) {
                did = true;
                ops++;
                last = k;
            } else if (r == NO_ENERGY) {
                noEnergy = true;
            } else if (r == NO_SAPLING) {
                noSapling = true;
                missing = want;
            } else if (r == FULL) {
                full = true;
            } else if (r == NO_TAP) {
                noTap = true;
            }
        }
        if (last >= 0) {
            cursor = (last + 1) % total;
        }
        planted = count;
        if (!on) {
            status = ST_OFF;
            return;
        }
        for (int f = 0; f < FERT_PER_CYCLE && !growing.isEmpty(); f++) {
            if (!hasFertiliser()) {
                break;
            }
            if (getEnergyStored() < FERT_EU) {
                noEnergy = true;
                break;
            }
            int[] p = growing.remove(worldObj.rand.nextInt(growing.size()));
            Block b = worldObj.getBlock(p[0], p[1], p[2]);
            if (b instanceof IGrowable && ((IGrowable) b).func_149851_a(worldObj, p[0], p[1], p[2], false)) {
                ((IGrowable) b).func_149853_b(worldObj, worldObj.rand, p[0], p[1], p[2]);
                worldObj.playAuxSFX(2005, p[0], p[1], p[2], 0);
                useFertiliser();
                removeEnergy(FERT_EU);
                doneFertilised++;
                did = true;
            }
        }
        if (did) {
            markDirty();
        }
        status = did ? ST_WORKING : full ? ST_FULL : noEnergy ? ST_NO_ENERGY : noSapling ? ST_NO_SAPLINGS : noTap ? ST_NO_TAP
                : soil == 0 ? ST_NO_SOIL : ST_READY;
    }

    /** Grass, dirt (any kind: podzol too): where a sapling takes. */
    private static boolean soil(Block g) {
        return g == Blocks.grass || g == Blocks.dirt;
    }


    private static boolean isRubberWood(Block b) {
        lookUpIc2();
        return rubberWood != null ? b == rubberWood : SawLogicSC.rubber(b);
    }

    // ------------------------------------------------------------------ planting

    /** What stands where a sapling should go: 0 nothing to do there, 1 free, 2 natural leaves to clear first. */
    private int room(int x, int y, int z) {
        Block a = worldObj.getBlock(x, y, z);
        if (a.isAir(worldObj, x, y, z) || a == Blocks.tallgrass || a == Blocks.snow_layer || a == Blocks.double_plant
                || a == Blocks.red_flower || a == Blocks.yellow_flower || a == Blocks.deadbush) {
            return 1;
        }
        return SawLogicSC.naturalLeaves(worldObj, a, x, y, z) ? 2 : 0;
    }

    private int plant(int x, int gy, int z, int dx, int dz, int half, int want) {
        if (want == T_RUBBER && !hasRubber()) {
            return NOTHING;
        }
        int[][] cells = want == T_DARK_OAK ? new int[][]{{0, 0}, {1, 0}, {0, 1}, {1, 1}} : new int[][]{{0, 0}};
        if (want == T_DARK_OAK && !squareFits(half, dx, dz)) {
            return NOTHING;
        }
        // what the spot (or the square) still needs
        List<int[]> todo = new ArrayList<int[]>();
        int leaves = 0;
        for (int[] c : cells) {
            int px = x + c[0], pz = z + c[1];
            Block a = worldObj.getBlock(px, gy + 1, pz);
            if (treeOfBlock(a, worldObj.getBlockMetadata(px, gy + 1, pz)) == want) {
                continue;                                          // already planted
            }
            int r = room(px, gy + 1, pz);
            if (r == 0 || !soil(worldObj.getBlock(px, gy, pz)) || !mayTend(px, gy + 1, pz)) {
                return NOTHING;                                    // the square can't be completed: nothing at all
            }
            leaves += r == 2 ? 1 : 0;
            todo.add(new int[]{px, gy + 1, pz, r});
        }
        if (todo.isEmpty()) {
            return NOTHING;
        }
        if (saplingCount(want) < todo.size()) {
            return NO_SAPLING;
        }
        if (getEnergyStored() < todo.size() * PLANT_EU + leaves * LEAF_EU) {
            return NO_ENERGY;
        }
        for (int[] p : todo) {
            if (p[3] == 2) {
                clearSoft(p[0], p[1], p[2]);
            } else if (!worldObj.isAirBlock(p[0], p[1], p[2])) {
                worldObj.setBlockToAir(p[0], p[1], p[2]);          // grass, a flower, snow: gone
            }
            takeSapling(want);
            if (want == T_RUBBER) {
                worldObj.setBlock(p[0], p[1], p[2], rubberSaplingBlock, rubberSapling.getItemDamage(), 3);
            } else {
                worldObj.setBlock(p[0], p[1], p[2], Blocks.sapling, want, 3);
            }
            removeEnergy(PLANT_EU);
            donePlanted++;
        }
        worldObj.playSoundEffect(x + 0.5, gy + 1.5, z + 0.5, "dig.grass", 0.6F, 1F);
        return DID;
    }

    // ------------------------------------------------------------------ felling

    /**
     * The tree whose trunk stands at (x, y, z): its natural logs (linked through the 26 neighbours, not below the ground's level, within
     * CROWN_REACH of the field and within its height, no rubber), then its natural leaves, vines and cocoa within CROWN_REACH steps.
     * Everything top down, paid per block; what the energy or the output doesn't allow waits for the next round.
     */
    private int fell(int x, int y, int z, int gy) {
        if (getEnergyStored() < LOG_EU) {
            return NO_ENERGY;
        }
        if (freeOutputSlots() < 1) {
            return FULL;
        }
        int fx = xCoord + offX, fz = zCoord + offZ, reach = halfSize() + CROWN_REACH;    // the field and a crown round it
        List<int[]> logs = new ArrayList<int[]>();
        Set<Long> seen = new HashSet<Long>();
        logs.add(new int[]{x, y, z});
        seen.add(key(x, y, z));
        for (int qi = 0; qi < logs.size() && logs.size() < MAX_LOGS; qi++) {
            int[] c = logs.get(qi);
            for (int ox = -1; ox <= 1; ox++) {
                for (int oy = -1; oy <= 1; oy++) {
                    for (int oz = -1; oz <= 1; oz++) {
                        int nx = c[0] + ox, ny = c[1] + oy, nz = c[2] + oz;
                        if (ny < y || ny > gy + HEIGHT || Math.abs(nx - fx) > reach || Math.abs(nz - fz) > reach
                                || !worldObj.blockExists(nx, ny, nz) || seen.contains(key(nx, ny, nz))) {
                            continue;
                        }
                        Block b = worldObj.getBlock(nx, ny, nz);
                        if (SawLogicSC.isLog(b, worldObj.getBlockMetadata(nx, ny, nz)) && !isRubberWood(b)
                                && !com.sc.item.PlacedChunksSC.placed(worldObj, nx, ny, nz) && mayTend(nx, ny, nz) && logs.size() < MAX_LOGS) {
                            seen.add(key(nx, ny, nz));                 // only the logs: their leaves are the crown's, gathered next
                            logs.add(new int[]{nx, ny, nz});
                        }
                    }
                }
            }
        }
        List<int[]> all = new ArrayList<int[]>(logs);
        all.addAll(softOf(logs, seen, gy));
        Collections.sort(all, new Comparator<int[]>() {
            @Override
            public int compare(int[] a, int[] b) {
                return b[1] - a[1];                                // top down: nothing left hanging
            }
        });
        boolean shears = shears(), base = false;
        int done = 0;
        int r = DID;
        for (int[] p : all) {
            Block b = worldObj.getBlock(p[0], p[1], p[2]);
            int meta = worldObj.getBlockMetadata(p[0], p[1], p[2]);
            boolean isLog = SawLogicSC.isLog(b, meta);
            int cost = isLog ? LOG_EU : LEAF_EU;
            if (getEnergyStored() < cost) {
                r = NO_ENERGY;
                break;
            }
            if (freeOutputSlots() < 1) {
                r = FULL;
                break;
            }
            for (ItemStack d : dropsOf(b, meta, p[0], p[1], p[2], isLog, shears)) {
                keepOrOutput(d);
            }
            worldObj.setBlock(p[0], p[1], p[2], Blocks.air, 0, 2);
            removeEnergy(cost);
            if (isLog) {
                doneLogs++;
            } else {
                doneLeaves++;
            }
            done++;
            base |= p[0] == x && p[1] == y && p[2] == z;
        }
        if (done > 0) {
            worldObj.playAuxSFX(2001, x, y, z, Block.getIdFromBlock(Blocks.log));
            if (base) {
                doneTrees++;
            }
        }
        return done > 0 ? DID : r;
    }

    /** The felled logs' leaves (natural only), vines and cocoa, within CROWN_REACH steps of a log. */
    private List<int[]> softOf(List<int[]> logs, Set<Long> seen, int gy) {
        List<int[]> out = new ArrayList<int[]>();
        if (logs.size() < 2) {
            return out;                                            // one log is no tree: its leaves stay
        }
        List<int[]> queue = new ArrayList<int[]>();
        for (int[] l : logs) {
            queue.add(new int[]{l[0], l[1], l[2], 0});
        }
        int[][] dirs = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        for (int qi = 0; qi < queue.size() && out.size() < MAX_SOFT; qi++) {
            int[] c = queue.get(qi);
            if (c[3] >= CROWN_REACH) {
                continue;
            }
            for (int[] d : dirs) {
                int nx = c[0] + d[0], ny = c[1] + d[1], nz = c[2] + d[2];
                if (ny <= gy || ny > gy + HEIGHT || !worldObj.blockExists(nx, ny, nz) || seen.contains(key(nx, ny, nz))) {
                    continue;
                }
                Block b = worldObj.getBlock(nx, ny, nz);
                boolean soft = SawLogicSC.naturalLeaves(worldObj, b, nx, ny, nz) || b == Blocks.vine || b == Blocks.cocoa;
                if (!soft || worldObj.getTileEntity(nx, ny, nz) != null || !mayTend(nx, ny, nz)) {
                    continue;
                }
                seen.add(key(nx, ny, nz));
                int[] n = {nx, ny, nz, c[3] + 1};
                queue.add(n);
                out.add(n);
            }
        }
        return out;
    }

    /** A leaf in the way of a sapling: cleared with its drops. */
    private void clearSoft(int x, int y, int z) {
        Block b = worldObj.getBlock(x, y, z);
        int meta = worldObj.getBlockMetadata(x, y, z);
        for (ItemStack d : dropsOf(b, meta, x, y, z, false, shears())) {
            keepOrOutput(d);
        }
        worldObj.setBlock(x, y, z, Blocks.air, 0, 2);
        removeEnergy(LEAF_EU);
        doneLeaves++;
    }

    /** A block's drops: logs and cocoa as broken; leaves their saplings and apples (Shears: the leaf itself, the saplings by chance too). */
    private List<ItemStack> dropsOf(Block b, int meta, int x, int y, int z, boolean log, boolean shears) {
        List<ItemStack> out = new ArrayList<ItemStack>();
        if (log || b == Blocks.cocoa) {
            out.addAll(b.getDrops(worldObj, x, y, z, meta, 0));
            return out;
        }
        if (shears && b instanceof IShearable && ((IShearable) b).isShearable(null, worldObj, x, y, z)) {
            out.addAll(((IShearable) b).onSheared(null, worldObj, x, y, z, 0));
            if (b.getMaterial() == Material.leaves) {
                for (ItemStack d : b.getDrops(worldObj, x, y, z, meta, 0)) {
                    if (isSapling(d)) {
                        out.add(d);
                    }
                }
            }
            return out;
        }
        if (b.getMaterial() == Material.leaves) {
            out.addAll(b.getDrops(worldObj, x, y, z, meta, 0));
        }
        return out;                                                // a vine without shears: nothing
    }

    private static long key(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
    }

    // ------------------------------------------------------------------ tapping

    /** A rubber tree's trunk from (x, y, z) up: the wet holes tapped (up to `max`) - their resin, the hole dry until it fills again. */
    private int tap(int x, int y, int z, int max) {
        lookUpIc2();
        if (resin == null || rubberWood == null) {
            return NOTHING;
        }
        int n = 0;
        for (int ty = y; ty < y + HEIGHT && n < max && worldObj.getBlock(x, ty, z) == rubberWood; ty++) {
            int meta = worldObj.getBlockMetadata(x, ty, z);
            if (meta < 2 || meta > 5 || !mayTend(x, ty, z)) {
                continue;                                          // no hole, or a dry one
            }
            if (getEnergyStored() < TAP_EU) {
                return n > 0 ? DID : NO_ENERGY;
            }
            if (freeOutputSlots() < 1) {
                return n > 0 ? DID : FULL;
            }
            ItemStack got = resin.copy();
            got.stackSize = 1 + worldObj.rand.nextInt(3);
            insertOutput(got);
            worldObj.setBlockMetadataWithNotify(x, ty, z, meta + 6, 3);
            worldObj.scheduleBlockUpdate(x, ty, z, rubberWood, rubberWood.tickRate(worldObj));
            removeEnergy(TAP_EU);
            doneTapped++;
            n++;
        }
        if (n > 0) {
            worldObj.playSoundEffect(x + 0.5, y + 0.5, z + 0.5, "dig.wood", 0.5F, 1.4F);
        }
        return n > 0 ? DID : NOTHING;
    }

    // ------------------------------------------------------------------ saplings, fertiliser, output

    public int saplingCount(int t) {
        int n = 0;
        for (int i = FIRST_SAPLING; i < FIRST_SAPLING + SAPLING_SLOTS; i++) {
            if (treeOfSapling(slots[i]) == t) {
                n += slots[i].stackSize;
            }
        }
        return n;
    }

    private boolean takeSapling(int t) {
        for (int i = FIRST_SAPLING; i < FIRST_SAPLING + SAPLING_SLOTS; i++) {
            if (treeOfSapling(slots[i]) == t) {
                if (--slots[i].stackSize <= 0) {
                    slots[i] = null;
                }
                return true;
            }
        }
        return false;
    }

    /** A drop: saplings back into the sapling slots up to SAPLING_RESERVE of the kind, the rest to the output. */
    private void keepOrOutput(ItemStack d) {
        int t = treeOfSapling(d);
        if (t >= 0) {
            int room = SAPLING_RESERVE - saplingCount(t);
            for (int pass = 0; pass < 2 && room > 0 && d.stackSize > 0; pass++) {
                for (int i = FIRST_SAPLING; i < FIRST_SAPLING + SAPLING_SLOTS && room > 0 && d.stackSize > 0; i++) {
                    ItemStack o = slots[i];
                    if (pass == 0 && o != null && o.isItemEqual(d)) {
                        int put = Math.min(Math.min(room, d.stackSize), o.getMaxStackSize() - o.stackSize);
                        o.stackSize += put;
                        d.stackSize -= put;
                        room -= put;
                    } else if (pass == 1 && o == null) {
                        int put = Math.min(room, d.stackSize);
                        slots[i] = d.splitStack(put);
                        room -= put;
                    }
                }
            }
        }
        insertOutput(d);
    }

    private boolean hasFertiliser() {
        if (fertDoses > 0) {
            return true;
        }
        for (int i = FIRST_FERT; i < FIRST_FERT + FERT_SLOTS; i++) {
            if (isFertiliser(slots[i])) {
                return true;
            }
        }
        return false;
    }

    private void useFertiliser() {
        if (fertDoses > 0) {
            fertDoses--;
            return;
        }
        for (int i = FIRST_FERT; i < FIRST_FERT + FERT_SLOTS; i++) {
            if (isFertiliser(slots[i])) {
                if (TileEntityAutofarmSC.isForestry(slots[i])) {
                    fertDoses = TileEntityAutofarmSC.FORESTRY_DOSES - 1;
                }
                if (--slots[i].stackSize <= 0) {
                    slots[i] = null;
                }
                return;
            }
        }
    }

    public int freeOutputSlots() {
        int n = 0;
        for (int i = FIRST_OUT; i < FIRST_OUT + OUT_SLOTS; i++) {
            n += slots[i] == null ? 1 : 0;
        }
        return n;
    }

    /** Into the output slots (topping up first); what doesn't fit falls on top of the machine. */
    public void insertOutput(ItemStack s) {
        if (s == null || s.stackSize <= 0) {
            return;
        }
        for (int pass = 0; pass < 2 && s.stackSize > 0; pass++) {
            for (int i = FIRST_OUT; i < FIRST_OUT + OUT_SLOTS && s.stackSize > 0; i++) {
                ItemStack o = slots[i];
                if (pass == 0 && o != null && o.isItemEqual(s) && ItemStack.areItemStackTagsEqual(o, s)) {
                    int put = Math.min(s.stackSize, o.getMaxStackSize() - o.stackSize);
                    o.stackSize += put;
                    s.stackSize -= put;
                } else if (pass == 1 && o == null) {
                    slots[i] = s.splitStack(s.stackSize);
                }
            }
        }
        if (s.stackSize > 0 && worldObj != null) {
            worldObj.spawnEntityInWorld(new net.minecraft.entity.item.EntityItem(worldObj, xCoord + 0.5, yCoord + 1.2, zCoord + 0.5, s));
        }
    }

    /** The output into the inventories beside it - every PUSH_EVERY ticks, up to a stack a side. */
    private void pushOut() {
        for (ForgeDirection d : ForgeDirection.VALID_DIRECTIONS) {
            int nx = xCoord + d.offsetX, ny = yCoord + d.offsetY, nz = zCoord + d.offsetZ;
            if (!worldObj.blockExists(nx, ny, nz)) {
                continue;
            }
            net.minecraft.tileentity.TileEntity te = worldObj.getTileEntity(nx, ny, nz);
            if (!(te instanceof net.minecraft.inventory.IInventory) || te instanceof TileEntityTreeFarmSC) {
                continue;
            }
            for (int i = FIRST_OUT; i < FIRST_OUT + OUT_SLOTS; i++) {
                if (slots[i] == null) {
                    continue;
                }
                int left = com.sc.util.InvUtilSC.insert((net.minecraft.inventory.IInventory) te, d, slots[i]);
                if (left != slots[i].stackSize) {
                    if (left <= 0) {
                        slots[i] = null;
                    } else {
                        slots[i].stackSize = left;
                    }
                    markDirty();
                    break;
                }
            }
        }
    }

    // ------------------------------------------------------------------ inventory

    @Override
    public int getSizeInventory() {
        return ALL_SLOTS;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return slot >= 0 && slot < ALL_SLOTS ? slots[slot] : null;
    }

    @Override
    public ItemStack decrStackSize(int slot, int amount) {
        if (slot < 0 || slot >= ALL_SLOTS || slots[slot] == null) {
            return null;
        }
        ItemStack out = slots[slot].splitStack(Math.min(amount, slots[slot].stackSize));
        if (slots[slot].stackSize <= 0) {
            slots[slot] = null;
        }
        if (slot >= FIRST_UPGRADE_SLOT) {
            modulesChanged();
        }
        markDirty();
        return out;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int slot) {
        return null;
    }

    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        if (slot < 0 || slot >= ALL_SLOTS) {
            return;
        }
        slots[slot] = stack;
        if (slot >= FIRST_UPGRADE_SLOT) {
            modulesChanged();
        }
        markDirty();
    }

    @Override
    public String getInventoryName() {
        return "tile.siliconage.treefarm.name";
    }

    @Override
    public boolean hasCustomInventoryName() {
        return false;
    }

    @Override
    public int getInventoryStackLimit() {
        return 64;
    }

    @Override
    public boolean isUseableByPlayer(EntityPlayer player) {
        return worldObj.getTileEntity(xCoord, yCoord, zCoord) == this
                && player.getDistanceSq(xCoord + 0.5, yCoord + 0.5, zCoord + 0.5) <= 64;
    }

    @Override
    public void openInventory() {
    }

    @Override
    public void closeInventory() {
    }

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack stack) {
        if (slot >= FIRST_SAPLING && slot < FIRST_SAPLING + SAPLING_SLOTS) {
            return isSapling(stack);
        }
        if (slot >= FIRST_FERT && slot < FIRST_FERT + FERT_SLOTS) {
            return isFertiliser(stack);
        }
        if (slot >= FIRST_UPGRADE_SLOT && slot < ALL_SLOTS) {
            return acceptsModule(stack);
        }
        return false;
    }

    private static final int[] SIDE_SLOTS;

    static {
        SIDE_SLOTS = new int[SAPLING_SLOTS + FERT_SLOTS + OUT_SLOTS];
        for (int i = 0; i < SIDE_SLOTS.length; i++) {
            SIDE_SLOTS[i] = i;
        }
    }

    @Override
    public int[] getAccessibleSlotsFromSide(int side) {
        return SIDE_SLOTS;
    }

    @Override
    public boolean canInsertItem(int slot, ItemStack stack, int side) {
        return slot < FIRST_OUT && isItemValidForSlot(slot, stack);
    }

    @Override
    public boolean canExtractItem(int slot, ItemStack stack, int side) {
        return slot >= FIRST_OUT && slot < FIRST_OUT + OUT_SLOTS;
    }

    // ------------------------------------------------------------------ the item

    private boolean upgradesInItem;
    private long upgradesInItemTick = -1;

    private boolean upgradesInItem() {
        return upgradesInItem && (worldObj == null || upgradesInItemTick == worldObj.getTotalWorldTime());
    }

    public List<ItemStack> takeLooseContents() {
        List<ItemStack> out = new ArrayList<ItemStack>();
        boolean modulesKept = upgradesInItem();
        for (int i = 0; i < ALL_SLOTS; i++) {
            if (slots[i] == null) {
                continue;
            }
            if (!(modulesKept && i >= FIRST_UPGRADE_SLOT)) {
                out.add(slots[i]);
            }
            slots[i] = null;
        }
        markDirty();
        return out;
    }

    public static ItemStack[] upgradesOf(NBTTagCompound tag) {
        return TileEntityAutofarmSC.upgradesOf(tag);
    }

    public NBTTagCompound writeToItem() {
        NBTTagCompound nbt = new NBTTagCompound();
        NBTTagList ups = new NBTTagList();
        for (int i = 0; i < UPGRADE_SLOTS; i++) {
            ItemStack s = slots[FIRST_UPGRADE_SLOT + i];
            if (s != null) {
                NBTTagCompound t = s.writeToNBT(new NBTTagCompound());
                t.setByte("Slot", (byte) i);
                ups.appendTag(t);
            }
        }
        upgradesInItem = ups.tagCount() > 0;
        upgradesInItemTick = worldObj != null ? worldObj.getTotalWorldTime() : -1;
        if (upgradesInItem) {
            NBTTagCompound u = new NBTTagCompound();
            u.setTag("Items", ups);
            nbt.setTag(ITEM_UPGRADES_KEY, u);
        }
        if (getEnergyStored() > 0) {
            nbt.setInteger("EnergySC", getEnergyStored());
        }
        writeSettings(nbt);
        return nbt;
    }

    public void readFromItem(NBTTagCompound nbt) {
        if (nbt.hasKey(ITEM_UPGRADES_KEY)) {
            ItemStack[] ups = upgradesOf(nbt.getCompoundTag(ITEM_UPGRADES_KEY));
            for (int i = 0; i < ups.length; i++) {
                if (ups[i] != null) {
                    slots[FIRST_UPGRADE_SLOT + i] = ups[i];
                }
            }
            modulesChanged();
        }
        if (nbt.hasKey("EnergySC")) {
            restoreEnergy(nbt.getInteger("EnergySC"));
        }
        if (nbt.hasKey("TreeMode")) {
            readSettings(nbt);
        }
        markDirty();
    }

    private void writeSettings(NBTTagCompound nbt) {
        nbt.setInteger("TreeMode", mode);
        nbt.setInteger("TreeKind", tree);
        nbt.setInteger("TreeStripes", stripeMask);
        nbt.setIntArray("TreeShares", shares.clone());
        nbt.setIntArray("TreeOffset", new int[]{offX, offY, offZ});
    }

    private void readSettings(NBTTagCompound nbt) {
        mode = Math.max(0, Math.min(MODES - 1, nbt.getInteger("TreeMode")));
        tree = Math.max(0, Math.min(TREES - 1, nbt.getInteger("TreeKind")));
        stripeMask = nbt.hasKey("TreeStripes") ? nbt.getInteger("TreeStripes") & 127 : 7;
        if (stripeMask == 0) {
            stripeMask = 7;
        }
        int[] s = nbt.getIntArray("TreeShares");
        for (int t = 0; t < Math.min(TREES, s.length); t++) {
            shares[t] = Math.max(0, Math.min(MAX_SHARE, s[t]));
        }
        int[] o = nbt.getIntArray("TreeOffset");
        if (o.length == 3) {
            offX = clamp(o[0], MAX_OFFSET);
            offY = clamp(o[1], MAX_OFFSET_Y);
            offZ = clamp(o[2], MAX_OFFSET);
        }
    }

    // ------------------------------------------------------------------ saving, and what clients see

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        ForgeDirection f = ForgeDirection.getOrientation(nbt.getInteger("Facing"));
        facing = f.offsetY == 0 && f != ForgeDirection.UNKNOWN ? f : ForgeDirection.NORTH;
        readSettings(nbt);
        owner.read(nbt, "FarmOwner", "FarmOwnerId");
        cursor = nbt.getInteger("TreeCursor");
        fertDoses = nbt.getInteger("FertDoses");
        for (int i = 0; i < ALL_SLOTS; i++) {
            slots[i] = null;
        }
        NBTTagList list = nbt.getTagList("Items", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound t = list.getCompoundTagAt(i);
            int slot = t.getByte("Slot");
            if (slot >= 0 && slot < ALL_SLOTS) {
                slots[slot] = ItemStack.loadItemStackFromNBT(t);
            }
        }
        lastSinkKey = sinkKey();
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        nbt.setInteger("Facing", facing.ordinal());
        writeSettings(nbt);
        if (!owner.isEmpty()) {
            owner.write(nbt, "FarmOwner", "FarmOwnerId");
        }
        nbt.setInteger("TreeCursor", cursor);
        nbt.setInteger("FertDoses", fertDoses);
        NBTTagList list = new NBTTagList();
        for (int i = 0; i < ALL_SLOTS; i++) {
            if (slots[i] != null) {
                NBTTagCompound t = new NBTTagCompound();
                t.setByte("Slot", (byte) i);
                slots[i].writeToNBT(t);
                list.appendTag(t);
            }
        }
        nbt.setTag("Items", list);
    }

    @Override
    public net.minecraft.network.Packet getDescriptionPacket() {
        NBTTagCompound nbt = new NBTTagCompound();
        nbt.setInteger("Facing", facing.ordinal());
        sentZone = zone();
        nbt.setIntArray("Zone", sentZone);
        if (showUntil > 0) {
            nbt.setLong("ShowUntil", showUntil);
            nbt.setString("ShowBy", showBy);
        }
        return new net.minecraft.network.play.server.S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 0, nbt);
    }

    private int[] shownZone, sentZone;

    @Override
    public int[] shownZone() {
        return shownZone != null ? shownZone : zone();
    }

    @Override
    public void onDataPacket(net.minecraft.network.NetworkManager manager, net.minecraft.network.play.server.S35PacketUpdateTileEntity pkt) {
        ForgeDirection was = facing;
        NBTTagCompound tag = pkt.func_148857_g();
        showUntil = tag.getLong("ShowUntil");
        showBy = tag.getString("ShowBy");
        int[] z = tag.getIntArray("Zone");
        shownZone = z.length == 6 ? z : null;
        ForgeDirection f = ForgeDirection.getOrientation(tag.getInteger("Facing"));
        if (f.offsetY == 0 && f != ForgeDirection.UNKNOWN) {
            facing = f;
        }
        if (worldObj != null && was != facing) {
            worldObj.markBlockRangeForRenderUpdate(xCoord, yCoord, zCoord, xCoord, yCoord, zCoord);
        }
    }

    @Override
    public int demandedEnergy() {
        return powerOn ? super.demandedEnergy() : 0;
    }

    @Override
    public int receiveEnergy(ForgeDirection from, int voltage, int amount, boolean simulate) {
        return powerOn ? super.receiveEnergy(from, voltage, amount, simulate) : 0;
    }
}
