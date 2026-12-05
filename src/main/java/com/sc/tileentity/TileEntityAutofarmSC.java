package com.sc.tileentity;

import java.util.List;

import com.sc.energy.Tier;
import com.sc.energy.TileEntityEnergyBase;
import com.sc.machine.UpgradeType;

import net.minecraft.block.Block;
import net.minecraft.block.IGrowable;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.AxisAlignedBB;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidHandler;

/**
 * The Autofarm (LV, 2026-12-05): a field BASE_SIZE x BASE_SIZE (+4 a side per Area module, up to 2: 13, 17) on the level the machine
 * stands on, moved by the offsets (X/Z ±MAX_OFFSET, Y ±MAX_OFFSET_Y). It hoes grass and dirt (nothing else: no stone, nothing built),
 * lays water sources into a fixed grid of cells (one for 9 x 9, four for the larger fields) from its tank, plants wheat, carrots or
 * potatoes from its seed slots - one crop, in stripes, or by shares - harvests only ripe crops, keeps up to SEED_RESERVE seeds of each
 * crop for replanting and sends the rest to the output, and speeds growth with bone meal or Forestry's fertiliser (only accepted in its
 * slot, never used in a recipe). Not in another player's private field zone. The zone's frame: «Показать», as the Livestock Controller.
 * <p>
 * Water: a pipe, the water intake or a pump beside it fill the tank, a tank beside it is drawn from, a water bucket is poured in by hand.
 */
public class TileEntityAutofarmSC extends TileEntityEnergyBase implements ISidedInventory, IFluidHandler, IZoneFrameSC {

    /** Sugar cane (2026-12-05, the user's addition): on dirt or grass by water - its cells are never hoed, a water ditch every third column. */
    public static final int CROP_WHEAT = 0, CROP_CARROT = 1, CROP_POTATO = 2, CROP_REED = 3, CROPS = 4;
    /** One crop over the whole field; crops in rows one after another; parts of the field by the crops' shares. */
    public static final int MODE_ONE = 0, MODE_STRIPES = 1, MODE_SHARES = 2, MODES = 3;
    /** A crop's share: 0..MAX_SHARE tenths of the field. */
    public static final int MAX_SHARE = 10;
    public static final int BASE_SIZE = 9, RANGE_STEP = 2, MAX_RANGE_MODULES = 2;
    public static final int MAX_OFFSET = 8, MAX_OFFSET_Y = 4;
    /** EU: hoeing a block, planting, harvesting, one dose of fertiliser. */
    public static final int HOE_EU = 50, PLANT_EU = 20, HARVEST_EU = 30, FERT_EU = 100;
    /** mB a water source costs; the tank. */
    public static final int WATER_MB = 1000, TANK = 8000;
    /** One round every CYCLE ticks: up to OPS_PER_CYCLE blocks hoed / planted / harvested / watered, FERT_PER_CYCLE doses. */
    public static final int CYCLE = 20, OPS_PER_CYCLE = 4, FERT_PER_CYCLE = 1, PUSH_EVERY = 10;
    /** Seeds of each crop kept in the seed slots for replanting; the harvest's rest goes to the output. */
    public static final int SEED_RESERVE = 64;
    /** Doses in one Forestry fertiliser (bone meal: one). */
    public static final int FORESTRY_DOSES = 2;
    public static final String FORESTRY_FERTILISER = "Forestry:fertilizerCompound";
    public static final int SHOW_TICKS = 1200;

    public static final int SEED_SLOTS = 6, FIRST_SEED = 0, FERT_SLOTS = 2, FIRST_FERT = SEED_SLOTS, OUT_SLOTS = 9,
            FIRST_OUT = FIRST_FERT + FERT_SLOTS, UPGRADE_SLOTS = 3, FIRST_UPGRADE_SLOT = FIRST_OUT + OUT_SLOTS,
            ALL_SLOTS = FIRST_UPGRADE_SLOT + UPGRADE_SLOTS;
    public static final String ITEM_UPGRADES_KEY = "UpgradesSC";

    /** ST_READY: on, the field is in order - the crops are growing. */
    public static final int ST_OFF = 0, ST_NO_SEEDS = 1, ST_READY = 2, ST_NO_ENERGY = 3, ST_WORKING = 4, ST_FULL = 5, ST_NO_SOIL = 6;

    private final ItemStack[] slots = new ItemStack[ALL_SLOTS];
    private final FluidTank tank = new FluidTank(TANK);
    private ForgeDirection facing = ForgeDirection.NORTH;
    private int mode = MODE_ONE, crop = CROP_WHEAT, stripeMask = 7, offX, offY, offZ;
    private final int[] shares = {4, 3, 3, 0};
    private long showUntil;
    private String showBy = "";
    /** Screen copies: status, planted cells, the crop short of seeds, the frame on. */
    private int status, planted, missing;
    private boolean showing;
    private int waterClient;
    /** Where the next round starts in the field (the work goes round it); doses left of an opened Forestry fertiliser. */
    private int cursor, fertDoses;
    /** What the rounds did (the self-test, the world test). */
    public int doneHoed, donePlanted, doneHarvested, doneWatered, doneFertilised;

    private final com.sc.util.OwnerSC owner = new com.sc.util.OwnerSC();
    private com.sc.handler.NetViewNetSC.Claims claims;

    public TileEntityAutofarmSC() {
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

    public int getCrop() {
        return crop;
    }

    /** The crop button: in MODE_ONE picks the crop, in MODE_STRIPES puts it in or out of the rows (one stays in). */
    public void cropButton(int c) {
        if (c < 0 || c >= CROPS) {
            return;
        }
        if (mode == MODE_STRIPES) {
            int m = stripeMask ^ (1 << c);
            if (m != 0) {
                stripeMask = m;
            }
        } else {
            crop = c;
        }
        markDirty();
    }

    public boolean inStripes(int c) {
        return (stripeMask & (1 << c)) != 0;
    }

    public int getShare(int c) {
        return shares[c];
    }

    public void changeShare(int c, int by) {
        if (c >= 0 && c < CROPS) {
            shares[c] = Math.max(0, Math.min(MAX_SHARE, shares[c] + by));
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

    /** Mode, crop, stripes, shares packed for the screen. */
    public int settingsFlags() {
        int f = mode | (crop << 2) | (stripeMask << 4);
        for (int c = 0; c < CROPS; c++) {
            f |= shares[c] << (8 + 4 * c);
        }
        return f;
    }

    public void setSettingsClient(int f) {
        mode = f & 3;
        crop = (f >> 2) & 3;
        stripeMask = (f >> 4) & 15;
        for (int c = 0; c < CROPS; c++) {
            shares[c] = (f >> (8 + 4 * c)) & 15;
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
        return (status & 0xFF) | (Math.min(planted, 0xFFFF) << 8) | (isShowing() ? 1 << 24 : 0) | ((missing & 3) << 25);
    }

    public void setScreenClient(int f) {
        status = f & 0xFF;
        planted = (f >> 8) & 0xFFFF;
        showing = (f & (1 << 24)) != 0;
        missing = (f >> 25) & 3;
    }

    public int getStatus() {
        return status;
    }

    public int getPlanted() {
        return planted;
    }

    /** The crop the field is short of seeds for (ST_NO_SEEDS). */
    public int getMissing() {
        return missing;
    }

    public int getWater() {
        return worldObj != null && worldObj.isRemote ? waterClient : tank.getFluidAmount();
    }

    public void setWaterClient(int w) {
        waterClient = w;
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

    /** The ground's level: the block the machine stands on, moved by the Y offset. */
    public int groundY() {
        return yCoord - 1 + offY;
    }

    /** The field {x1, y1, z1, x2, y2, z2}, inclusive: the ground and the crops' level above it. */
    public int[] zone() {
        int h = halfSize(), cx = xCoord + offX, cz = zCoord + offZ, gy = groundY();
        return new int[]{cx - h, gy, cz - h, cx + h, gy + 1, cz + h};
    }

    /** Water cells, relative to the field's centre: the centre for 9 x 9, four cells at ±4 for 13 and 17 (every farmland within 4). */
    public static boolean isWaterCell(int half, int dx, int dz) {
        return half <= BASE_SIZE / 2 ? dx == 0 && dz == 0 : Math.abs(dx) == 4 && Math.abs(dz) == 4;
    }

    /** The crop a cell (column i, row j of an n x n field) is meant to carry. */
    public int cropFor(int i, int j, int n) {
        if (mode == MODE_STRIPES) {
            int k = 0;
            int[] on = new int[CROPS];
            for (int c = 0; c < CROPS; c++) {
                if (inStripes(c)) {
                    on[k++] = c;
                }
            }
            return k == 0 ? crop : on[j % k];
        }
        if (mode == MODE_SHARES) {
            int sum = 0;
            for (int s : shares) {
                sum += s;
            }
            if (sum == 0) {
                return crop;
            }
            long cell = (long) j * n + i, total = (long) n * n, cum = 0;
            for (int c = 0; c < CROPS; c++) {
                cum += shares[c];
                if (cell * sum < total * cum) {
                    return c;
                }
            }
            return CROPS - 1;
        }
        return crop;
    }

    public static Item seedOf(int c) {
        return c == CROP_CARROT ? Items.carrot : c == CROP_POTATO ? Items.potato : c == CROP_REED ? Items.reeds : Items.wheat_seeds;
    }

    public static Block blockOf(int c) {
        return c == CROP_CARROT ? Blocks.carrots : c == CROP_POTATO ? Blocks.potatoes : c == CROP_REED ? Blocks.reeds : Blocks.wheat;
    }

    /** A sugar cane cell's ditch: every third column of the cane's cells is water, the cane on both sides of it. */
    public static boolean isReedDitch(int i) {
        return i % 3 == 1;
    }

    /** The crop a block is that ripens by its meta (-1: none of those - the sugar cane is looked after apart). */
    public static int cropOf(Block b) {
        return b == Blocks.wheat ? CROP_WHEAT : b == Blocks.carrots ? CROP_CARROT : b == Blocks.potatoes ? CROP_POTATO : -1;
    }

    public static int cropOfSeed(ItemStack s) {
        if (s == null) {
            return -1;
        }
        for (int c = 0; c < CROPS; c++) {
            if (s.getItem() == seedOf(c)) {
                return c;
            }
        }
        return -1;
    }

    public static boolean isSeed(ItemStack s) {
        return cropOfSeed(s) >= 0;
    }

    /** Bone meal, or Forestry's fertiliser (by its registry name - no dependency on Forestry). */
    public static boolean isFertiliser(ItemStack s) {
        return s != null && (s.getItem() == Items.dye && s.getItemDamage() == 15 || isForestry(s));
    }

    private static boolean isForestry(ItemStack s) {
        return s != null && FORESTRY_FERTILISER.equals(Item.itemRegistry.getNameForObject(s.getItem()));
    }

    // ------------------------------------------------------------------ modules

    public static boolean acceptsModule(ItemStack s) {
        if (s == null || !(s.getItem() instanceof com.sc.item.ItemUpgradeSC)) {
            return false;
        }
        UpgradeType t = com.sc.item.ItemUpgradeSC.typeOf(s);
        return t == UpgradeType.FARM_RANGE || t == UpgradeType.TRANSFORMER || t == UpgradeType.UNIVERSAL_TRANSFORMER
                || t == UpgradeType.ENERGY_STORAGE;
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
        return super.getMaxEnergyStored() + upgradeCount(UpgradeType.ENERGY_STORAGE) * UpgradeType.STORAGE_PER_UPGRADE;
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
            drawWater();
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

    /** What a cell's step came to. */
    private static final int NOTHING = 0, DID = 1, NO_ENERGY = 2, NO_SEED = 3, FULL = 4;

    /** One round: the whole field is looked over (the count of planted cells), up to OPS_PER_CYCLE steps done, then the fertiliser. */
    private void work() {
        int h = halfSize(), n = h * 2 + 1, total = n * n, gy = groundY();
        int[] z = zone();
        boolean on = switchedOn();
        int ops = 0, last = -1, soil = 0, count = 0;
        boolean noEnergy = false, noSeed = false, full = false;
        List<int[]> growing = new java.util.ArrayList<int[]>();
        for (int s = 0; s < total; s++) {
            int k = (cursor + s) % total, i = k % n, j = k / n, x = z[0] + i, zz = z[2] + j;
            if (!worldObj.blockExists(x, gy, zz)) {
                continue;
            }
            Block a = worldObj.getBlock(x, gy + 1, zz);
            int c = cropOf(a);
            Block g = worldObj.getBlock(x, gy, zz);
            if (c >= 0 || a == Blocks.reeds || g == Blocks.farmland || tillable(g, worldObj.getBlockMetadata(x, gy, zz))) {
                soil++;
            }
            if (c >= 0 || a == Blocks.reeds) {
                count++;
                if (c >= 0 && worldObj.getBlockMetadata(x, gy + 1, zz) < 7) {
                    growing.add(new int[]{x, gy + 1, zz});
                }
            }
            if (!on || ops >= OPS_PER_CYCLE || !mayTend(x, gy, zz) || !mayTend(x, gy + 1, zz)) {
                continue;
            }
            int r = tend(x, gy, zz, i - h, j - h, cropFor(i, j, n), h);
            if (r == DID) {
                ops++;
                last = k;
            } else if (r == NO_ENERGY) {
                noEnergy = true;
            } else if (r == NO_SEED) {
                noSeed = true;
                missing = cropFor(i, j, n);
            } else if (r == FULL) {
                full = true;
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
        boolean did = ops > 0;
        for (int f = 0; f < FERT_PER_CYCLE && !growing.isEmpty(); f++) {
            if (!hasFertiliser()) {
                break;
            }
            if (getEnergyStored() < FERT_EU) {
                noEnergy = true;
                break;
            }
            int[] p = growing.remove(worldObj.rand.nextInt(growing.size()));
            if (!mayTend(p[0], p[1], p[2])) {
                continue;
            }
            Block b = worldObj.getBlock(p[0], p[1], p[2]);
            if (b instanceof IGrowable && ((IGrowable) b).func_149851_a(worldObj, p[0], p[1], p[2], false)) {
                ((IGrowable) b).func_149853_b(worldObj, worldObj.rand, p[0], p[1], p[2]);
                worldObj.playAuxSFX(2005, p[0], p[1], p[2], 0);      // the bone meal's sparkles
                useFertiliser();
                removeEnergy(FERT_EU);
                doneFertilised++;
                did = true;
            }
        }
        if (did) {
            markDirty();
        }
        status = did ? ST_WORKING : full ? ST_FULL : noEnergy ? ST_NO_ENERGY : noSeed ? ST_NO_SEEDS : soil == 0 ? ST_NO_SOIL : ST_READY;
    }

    /** Grass and plain dirt: what a hoe turns. Nothing else is ever dug. */
    private static boolean tillable(Block g, int meta) {
        return g == Blocks.grass || g == Blocks.dirt && meta == 0;
    }

    /** Air, tall grass or fallen snow above: room for a crop (the grass and the snow go). */
    private boolean clearAbove(int x, int y, int z) {
        Block a = worldObj.getBlock(x, y, z);
        return a.isAir(worldObj, x, y, z) || a == Blocks.tallgrass || a == Blocks.snow_layer;
    }

    private int tend(int x, int gy, int z, int dx, int dz, int want, int half) {
        Block g = worldObj.getBlock(x, gy, z), a = worldObj.getBlock(x, gy + 1, z);
        int gm = worldObj.getBlockMetadata(x, gy, z);
        // what grows there first: a ripe crop is harvested whatever the cell is meant for now
        int c = cropOf(a);
        if (c >= 0) {
            if (worldObj.getBlockMetadata(x, gy + 1, z) < 7) {
                return NOTHING;
            }
            if (freeOutputSlots() < 1) {
                return FULL;
            }
            if (getEnergyStored() < HARVEST_EU) {
                return NO_ENERGY;
            }
            for (ItemStack d : a.getDrops(worldObj, x, gy + 1, z, worldObj.getBlockMetadata(x, gy + 1, z), 0)) {
                keepOrOutput(d);
            }
            worldObj.setBlockToAir(x, gy + 1, z);
            worldObj.playAuxSFX(2001, x, gy + 1, z, Block.getIdFromBlock(a) + (7 << 12));
            removeEnergy(HARVEST_EU);
            doneHarvested++;
            if (want != CROP_REED && g == Blocks.farmland && getEnergyStored() >= PLANT_EU && takeSeed(want)) {
                plant(x, gy + 1, z, want);                  // straight back in
            }
            return DID;
        }
        if (a == Blocks.reeds) {
            return cutReeds(x, gy + 1, z);
        }
        // the water: the grid's cells, and the sugar cane's ditches
        boolean ditch = want == CROP_REED && isReedDitch(dx + half);
        if (isWaterCell(half, dx, dz) || ditch) {
            // the 9 x 9 field's water cell is right under the machine when the zone is centred: it may stand on the water
            boolean underMe = x == xCoord && gy + 1 == yCoord && z == zCoord;
            if ((tillable(g, gm) || g == Blocks.farmland) && (underMe || clearAbove(x, gy + 1, z)) && holdsWater(x, gy, z)
                    && tank.getFluidAmount() >= WATER_MB) {
                if (!underMe) {
                    worldObj.setBlockToAir(x, gy + 1, z);
                }
                worldObj.setBlock(x, gy, z, Blocks.water, 0, 3);
                tank.drain(WATER_MB, true);
                doneWatered++;
                return DID;
            }
            return NOTHING;                                // the water cell stays as it is without water
        }
        if (!clearAbove(x, gy + 1, z)) {
            return NOTHING;
        }
        if (want == CROP_REED) {
            // sugar cane: on dirt or grass by water, never on farmland - our own farmland there goes back to dirt
            if (g == Blocks.farmland) {
                if (getEnergyStored() < HOE_EU) {
                    return NO_ENERGY;
                }
                worldObj.setBlock(x, gy, z, Blocks.dirt, 0, 3);
                removeEnergy(HOE_EU);
                doneHoed++;
                return DID;
            }
            if (!(tillable(g, gm) || g == Blocks.sand) || !Blocks.reeds.canPlaceBlockAt(worldObj, x, gy + 1, z)) {
                return NOTHING;                            // no water beside it yet
            }
            if (seedCount(want) <= 0) {
                return NO_SEED;
            }
            if (getEnergyStored() < PLANT_EU) {
                return NO_ENERGY;
            }
            worldObj.setBlockToAir(x, gy + 1, z);
            takeSeed(want);
            plant(x, gy + 1, z, want);
            return DID;
        }
        if (g == Blocks.farmland) {
            if (seedCount(want) <= 0) {
                return NO_SEED;
            }
            if (getEnergyStored() < PLANT_EU) {
                return NO_ENERGY;
            }
            takeSeed(want);
            plant(x, gy + 1, z, want);
            return DID;
        }
        if (tillable(g, gm)) {
            if (getEnergyStored() < HOE_EU) {
                return NO_ENERGY;
            }
            worldObj.setBlockToAir(x, gy + 1, z);
            worldObj.setBlock(x, gy, z, Blocks.farmland, 0, 3);
            worldObj.playSoundEffect(x + 0.5, gy + 0.5, z + 0.5, Blocks.farmland.stepSound.getStepResourcePath(), 1F, 0.8F);
            removeEnergy(HOE_EU);
            doneHoed++;
            return DID;
        }
        return NOTHING;
    }

    /** Sugar cane: grown two or more high, everything above the lowest block is cut (top down, no drops on the ground); the base grows on. */
    private int cutReeds(int x, int y, int z) {
        int top = y;
        while (top + 1 < 256 && worldObj.getBlock(x, top + 1, z) == Blocks.reeds) {
            top++;
        }
        if (top == y) {
            return NOTHING;
        }
        if (freeOutputSlots() < 1) {
            return FULL;
        }
        if (getEnergyStored() < HARVEST_EU) {
            return NO_ENERGY;
        }
        for (int k = top; k > y; k--) {
            if (!mayTend(x, k, z)) {
                return NOTHING;
            }
        }
        for (int k = top; k > y; k--) {
            worldObj.setBlock(x, k, z, Blocks.air, 0, 2);
        }
        worldObj.playAuxSFX(2001, x, y + 1, z, Block.getIdFromBlock(Blocks.reeds));
        keepOrOutput(new ItemStack(Items.reeds, top - y));
        removeEnergy(HARVEST_EU);
        doneHarvested++;
        return DID;
    }

    private void plant(int x, int y, int z, int c) {
        worldObj.setBlock(x, y, z, blockOf(c), 0, 3);
        worldObj.playSoundEffect(x + 0.5, y + 0.5, z + 0.5, "dig.grass", 0.6F, 1F);
        removeEnergy(PLANT_EU);
        donePlanted++;
    }

    /** A water source there stays put: every side is ground (or water), so it never runs out over the field. */
    private boolean holdsWater(int x, int y, int z) {
        for (ForgeDirection d : new ForgeDirection[]{ForgeDirection.NORTH, ForgeDirection.SOUTH, ForgeDirection.EAST, ForgeDirection.WEST,
                ForgeDirection.DOWN}) {
            int nx = x + d.offsetX, ny = y + d.offsetY, nz = z + d.offsetZ;
            if (!worldObj.blockExists(nx, ny, nz)) {
                return false;
            }
            net.minecraft.block.material.Material m = worldObj.getBlock(nx, ny, nz).getMaterial();
            if (m != net.minecraft.block.material.Material.water && !m.blocksMovement()) {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ seeds, fertiliser, output

    public int seedCount(int c) {
        int n = 0;
        for (int i = FIRST_SEED; i < FIRST_SEED + SEED_SLOTS; i++) {
            if (slots[i] != null && slots[i].getItem() == seedOf(c)) {
                n += slots[i].stackSize;
            }
        }
        return n;
    }

    private boolean takeSeed(int c) {
        for (int i = FIRST_SEED; i < FIRST_SEED + SEED_SLOTS; i++) {
            if (slots[i] != null && slots[i].getItem() == seedOf(c)) {
                if (--slots[i].stackSize <= 0) {
                    slots[i] = null;
                }
                return true;
            }
        }
        return false;
    }

    /** A harvest's drop: seeds back into the seed slots up to SEED_RESERVE of the crop, the rest to the output. */
    private void keepOrOutput(ItemStack d) {
        int c = cropOfSeed(d);
        if (c >= 0) {
            int room = SEED_RESERVE - seedCount(c);
            for (int pass = 0; pass < 2 && room > 0 && d.stackSize > 0; pass++) {
                for (int i = FIRST_SEED; i < FIRST_SEED + SEED_SLOTS && room > 0 && d.stackSize > 0; i++) {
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

    /** One dose: what is left of a Forestry fertiliser first, then a bone meal or a new Forestry one. */
    private void useFertiliser() {
        if (fertDoses > 0) {
            fertDoses--;
            return;
        }
        for (int i = FIRST_FERT; i < FIRST_FERT + FERT_SLOTS; i++) {
            if (isFertiliser(slots[i])) {
                if (isForestry(slots[i])) {
                    fertDoses = FORESTRY_DOSES - 1;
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
            if (!(te instanceof net.minecraft.inventory.IInventory) || te instanceof TileEntityAutofarmSC) {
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

    /** Water from a tank (or anything that gives water) beside it; pipes, the intake and pumps fill the tank by themselves. */
    private void drawWater() {
        for (ForgeDirection d : ForgeDirection.VALID_DIRECTIONS) {
            int space = TANK - tank.getFluidAmount();
            if (space <= 0) {
                return;
            }
            int nx = xCoord + d.offsetX, ny = yCoord + d.offsetY, nz = zCoord + d.offsetZ;
            if (!worldObj.blockExists(nx, ny, nz)) {
                continue;
            }
            net.minecraft.tileentity.TileEntity te = worldObj.getTileEntity(nx, ny, nz);
            if (!(te instanceof IFluidHandler) || te instanceof TileEntityAutofarmSC
                    || !((IFluidHandler) te).canDrain(d.getOpposite(), FluidRegistry.WATER)) {
                continue;
            }
            FluidStack got = ((IFluidHandler) te).drain(d.getOpposite(), new FluidStack(FluidRegistry.WATER, Math.min(space, WATER_MB)), true);
            if (got != null && got.amount > 0) {
                tank.fill(new FluidStack(FluidRegistry.WATER, got.amount), true);
                markDirty();
            }
        }
    }

    /** A water bucket poured in by hand: true if it went in. */
    public boolean pourBucket() {
        if (TANK - tank.getFluidAmount() < WATER_MB) {
            return false;
        }
        tank.fill(new FluidStack(FluidRegistry.WATER, WATER_MB), true);
        markDirty();
        return true;
    }

    // ------------------------------------------------------------------ IFluidHandler: water in only

    @Override
    public int fill(ForgeDirection from, FluidStack resource, boolean doFill) {
        if (resource == null || resource.getFluid() != FluidRegistry.WATER) {
            return 0;
        }
        int n = tank.fill(resource, doFill);
        if (doFill && n > 0) {
            markDirty();
        }
        return n;
    }

    @Override
    public FluidStack drain(ForgeDirection from, FluidStack resource, boolean doDrain) {
        return null;
    }

    @Override
    public FluidStack drain(ForgeDirection from, int maxDrain, boolean doDrain) {
        return null;
    }

    @Override
    public boolean canFill(ForgeDirection from, Fluid fluid) {
        return fluid == FluidRegistry.WATER;
    }

    @Override
    public boolean canDrain(ForgeDirection from, Fluid fluid) {
        return false;
    }

    @Override
    public FluidTankInfo[] getTankInfo(ForgeDirection from) {
        return new FluidTankInfo[]{tank.getInfo()};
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
        return "tile.siliconage.autofarm.name";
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
        if (slot >= FIRST_SEED && slot < FIRST_SEED + SEED_SLOTS) {
            return isSeed(stack);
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
        SIDE_SLOTS = new int[SEED_SLOTS + FERT_SLOTS + OUT_SLOTS];
        for (int i = 0; i < SIDE_SLOTS.length; i++) {
            SIDE_SLOTS[i] = i;                             // seeds, fertiliser, output - not the modules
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

    public java.util.List<ItemStack> takeLooseContents() {
        java.util.List<ItemStack> out = new java.util.ArrayList<ItemStack>();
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
        ItemStack[] ups = new ItemStack[UPGRADE_SLOTS];
        NBTTagList list = tag == null ? null : tag.getTagList("Items", 10);
        for (int k = 0; list != null && k < list.tagCount(); k++) {
            NBTTagCompound t = list.getCompoundTagAt(k);
            int i = t.getByte("Slot");
            if (i >= 0 && i < UPGRADE_SLOTS) {
                ups[i] = ItemStack.loadItemStackFromNBT(t);
            }
        }
        return ups;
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
        if (tank.getFluidAmount() > 0) {
            nbt.setInteger("WaterSC", tank.getFluidAmount());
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
        if (nbt.getInteger("WaterSC") > 0) {
            tank.setFluid(new FluidStack(FluidRegistry.WATER, Math.min(TANK, nbt.getInteger("WaterSC"))));
        }
        if (nbt.hasKey("FarmMode")) {
            readSettings(nbt);
        }
        markDirty();
    }

    private void writeSettings(NBTTagCompound nbt) {
        nbt.setInteger("FarmMode", mode);
        nbt.setInteger("FarmCrop", crop);
        nbt.setInteger("FarmStripes", stripeMask);
        nbt.setIntArray("FarmShares", shares.clone());
        nbt.setIntArray("FarmOffset", new int[]{offX, offY, offZ});
    }

    private void readSettings(NBTTagCompound nbt) {
        mode = Math.max(0, Math.min(MODES - 1, nbt.getInteger("FarmMode")));
        crop = Math.max(0, Math.min(CROPS - 1, nbt.getInteger("FarmCrop")));
        stripeMask = nbt.hasKey("FarmStripes") ? nbt.getInteger("FarmStripes") & 15 : 7;
        if (stripeMask == 0) {
            stripeMask = 7;
        }
        int[] s = nbt.getIntArray("FarmShares");
        if (s.length > 0) {
            for (int c = 0; c < Math.min(CROPS, s.length); c++) {
                shares[c] = Math.max(0, Math.min(MAX_SHARE, s[c]));
            }
        }
        int[] o = nbt.getIntArray("FarmOffset");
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
        facing = ForgeDirection.getOrientation(nbt.getInteger("Facing"));
        if (facing.offsetY == 0 && facing != ForgeDirection.UNKNOWN) {
            // kept
        } else {
            facing = ForgeDirection.NORTH;
        }
        readSettings(nbt);
        owner.read(nbt, "FarmOwner", "FarmOwnerId");
        tank.setFluid(null);
        tank.readFromNBT(nbt.getCompoundTag("Tank"));
        cursor = nbt.getInteger("FarmCursor");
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
        nbt.setTag("Tank", tank.writeToNBT(new NBTTagCompound()));
        nbt.setInteger("FarmCursor", cursor);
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
