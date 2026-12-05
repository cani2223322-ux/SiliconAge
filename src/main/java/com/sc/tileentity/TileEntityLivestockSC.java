package com.sc.tileentity;

import java.util.List;

import com.sc.energy.Tier;
import com.sc.energy.TileEntityEnergyBase;
import com.sc.machine.UpgradeType;

import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.EntityCow;
import net.minecraft.entity.passive.EntityMooshroom;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.entity.passive.EntitySheep;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.AxisAlignedBB;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * The Livestock Controller (LV, 2026-12-05). A zone BASE_SIZE x BASE_SIZE (+4 a side per Area module, up to 2: 13, 17), ±ZONE_DY
 * in height, centred on the block moved by the offsets (X/Z ±MAX_OFFSET, Y ±MAX_OFFSET_Y). Modes: sheep (shearing and breeding),
 * cows, pigs (breeding and slaughter down to the herd limit MIN_LIMIT..MAX_LIMIT).
 * <p>
 * This is the screen's first cut (the user's mockup, 2026-12-05): the block, its slots, its settings, the energy, the count of the
 * mode's animals in the zone and the status are real; the work on the animals (feeding, shearing, slaughter, the zone's laser frame)
 * comes next.
 * <p>
 * Slots: FEED_SLOTS feed (wheat, carrots, potatoes), the shears, OUT_SLOTS output, UPGRADE_SLOTS modules (Area, Transformer,
 * Universal Transformer, Energy Storage).
 */
public class TileEntityLivestockSC extends TileEntityEnergyBase implements ISidedInventory {

    /** Chickens (2026-12-05, the user's addition): seeds, breeding and slaughter; the eggs in the zone go to the output. */
    public static final int MODE_SHEEP = 0, MODE_COWS = 1, MODE_PIGS = 2, MODE_CHICKENS = 3, MODES = 4;
    public static final int MIN_LIMIT = 2, MAX_LIMIT = 40, DEFAULT_LIMIT = 10;
    public static final int BASE_SIZE = 9, RANGE_STEP = 2, MAX_RANGE_MODULES = 2, ZONE_DY = 2;
    public static final int MAX_OFFSET = 8, MAX_OFFSET_Y = 4;
    /** EU: shearing a sheep, feeding a pair, one slaughter. */
    public static final int SHEAR_EU = 200, BREED_EU = 400, SLAUGHTER_EU = 600;
    /** The zone's laser frame stays this long after «Показать зону» (ticks). */
    public static final int SHOW_TICKS = 1200;
    public static final int COUNT_EVERY = 40;

    public static final int FEED_SLOTS = 6, FIRST_FEED = 0, SHEARS_SLOT = FEED_SLOTS, FIRST_OUT = SHEARS_SLOT + 1, OUT_SLOTS = 9,
            FIRST_UPGRADE_SLOT = FIRST_OUT + OUT_SLOTS, UPGRADE_SLOTS = 3, ALL_SLOTS = FIRST_UPGRADE_SLOT + UPGRADE_SLOTS;
    public static final String ITEM_UPGRADES_KEY = "UpgradesSC";

    public static final int ST_OFF = 0, ST_NO_FEED = 1, ST_NO_SHEARS = 2, ST_READY = 3, ST_NO_ENERGY = 4;

    private final ItemStack[] slots = new ItemStack[ALL_SLOTS];
    private ForgeDirection facing = ForgeDirection.NORTH;
    private int mode = MODE_SHEEP, limit = DEFAULT_LIMIT, offX, offY, offZ;
    /** World tick the zone frame goes out at (0: not shown). */
    private long showUntil;
    /** Screen copies (the server's live, the client's synced). */
    private int status, inZone;
    private boolean showing;

    public TileEntityLivestockSC() {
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

    public int getMode() {
        return mode;
    }

    public void setMode(int m) {
        if (m >= 0 && m < MODES && m != mode) {
            mode = m;
            inZone = countInZone();
            markDirty();
        }
    }

    public int getLimit() {
        return limit;
    }

    public void changeLimit(int by) {
        limit = Math.max(MIN_LIMIT, Math.min(MAX_LIMIT, limit + by));
        markDirty();
    }

    public int getOffset(int axis) {
        return axis == 0 ? offX : axis == 1 ? offY : offZ;
    }

    /** axis 0 X, 1 Y, 2 Z. */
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

    /** «Показать зону»: on for SHOW_TICKS, a second press puts it out. */
    public void toggleShow() {
        if (worldObj == null) {
            return;
        }
        showUntil = isShowing() ? 0 : worldObj.getTotalWorldTime() + SHOW_TICKS;
    }

    public boolean isShowing() {
        if (worldObj != null && worldObj.isRemote) {
            return showing;
        }
        return worldObj != null && worldObj.getTotalWorldTime() < showUntil;
    }

    public int getStatus() {
        return status;
    }

    public int getInZone() {
        return inZone;
    }

    /** Status, animals in the zone, the shown flag - one number for the screen's sync. */
    public int screenFlags() {
        return (status & 0xFF) | (Math.min(inZone, 0xFFFF) << 8) | (isShowing() ? 1 << 24 : 0);
    }

    public void setScreenClient(int flags) {
        status = flags & 0xFF;
        inZone = (flags >> 8) & 0xFFFF;
        showing = (flags & (1 << 24)) != 0;
    }

    /** Mode, limit and the offsets packed (offsets +16 each, 5 bits). */
    public int settingsFlags() {
        return mode | (limit << 2) | ((offX + 16) << 8) | ((offY + 16) << 13) | ((offZ + 16) << 18);
    }

    public void setSettingsClient(int f) {
        mode = f & 3;
        limit = (f >> 2) & 0x3F;
        offX = ((f >> 8) & 31) - 16;
        offY = ((f >> 13) & 31) - 16;
        offZ = ((f >> 18) & 31) - 16;
    }

    // ------------------------------------------------------------------ the zone

    /** Half the zone's side: 4, +2 per Area module (up to 2). */
    public int halfSize() {
        return BASE_SIZE / 2 + RANGE_STEP * Math.min(MAX_RANGE_MODULES, upgradeCount(UpgradeType.FARM_RANGE));
    }

    public int zoneSize() {
        return halfSize() * 2 + 1;
    }

    /** The zone's corners {x1, y1, z1, x2, y2, z2}, inclusive. */
    public int[] zone() {
        int h = halfSize(), cx = xCoord + offX, cy = yCoord + offY, cz = zCoord + offZ;
        return new int[]{cx - h, cy - ZONE_DY, cz - h, cx + h, cy + ZONE_DY, cz + h};
    }

    public AxisAlignedBB zoneBox() {
        int[] z = zone();
        return AxisAlignedBB.getBoundingBox(z[0], z[1], z[2], z[3] + 1, z[4] + 1, z[5] + 1);
    }

    /** Whether an entity is the mode's animal (cows: not mooshrooms). */
    public static boolean isHerd(int mode, Entity e) {
        switch (mode) {
            case MODE_SHEEP: return e instanceof EntitySheep;
            case MODE_COWS: return e instanceof EntityCow && !(e instanceof EntityMooshroom);
            case MODE_PIGS: return e instanceof EntityPig;
            case MODE_CHICKENS: return e instanceof net.minecraft.entity.passive.EntityChicken;
            default: return false;
        }
    }

    /** The mode's animals in the zone, babies too. */
    @SuppressWarnings("unchecked")
    public int countInZone() {
        if (worldObj == null) {
            return 0;
        }
        int n = 0;
        for (Entity e : (List<Entity>) worldObj.getEntitiesWithinAABB(net.minecraft.entity.passive.EntityAnimal.class, zoneBox())) {
            if (e.isEntityAlive() && isHerd(mode, e)) {
                n++;
            }
        }
        return n;
    }

    // ------------------------------------------------------------------ feed

    /** Whether a feed slot takes it: wheat, a carrot, a potato, seeds (any mode - the mode can change). */
    public static boolean isFeed(ItemStack s) {
        for (int m = 0; m < MODES; m++) {
            if (feeds(m, s)) {
                return true;
            }
        }
        return false;
    }

    /** The mode's feed: wheat for sheep and cows, carrots or potatoes for pigs, wheat / pumpkin / melon seeds for chickens. */
    public static boolean feeds(int mode, ItemStack s) {
        if (s == null) {
            return false;
        }
        switch (mode) {
            case MODE_PIGS: return s.getItem() == Items.carrot || s.getItem() == Items.potato;
            case MODE_CHICKENS: return s.getItem() == Items.wheat_seeds || s.getItem() == Items.pumpkin_seeds || s.getItem() == Items.melon_seeds;
            default: return s.getItem() == Items.wheat;
        }
    }

    public int feedCount() {
        int n = 0;
        for (int i = FIRST_FEED; i < FIRST_FEED + FEED_SLOTS; i++) {
            if (feeds(mode, slots[i])) {
                n += slots[i].stackSize;
            }
        }
        return n;
    }

    public static boolean isShears(ItemStack s) {
        return s != null && s.getItem() instanceof net.minecraft.item.ItemShears;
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
        if (worldObj.getTotalWorldTime() % COUNT_EVERY == 0) {
            inZone = countInZone();
        }
        status = !switchedOn() ? ST_OFF
                : mode == MODE_SHEEP && !isShears(slots[SHEARS_SLOT]) ? ST_NO_SHEARS
                : feedCount() <= 0 ? ST_NO_FEED
                : getEnergyStored() < SHEAR_EU ? ST_NO_ENERGY : ST_READY;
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
        return "tile.siliconage.livestock.name";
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
        if (slot >= FIRST_FEED && slot < FIRST_FEED + FEED_SLOTS) {
            return isFeed(stack);
        }
        if (slot == SHEARS_SLOT) {
            return isShears(stack);
        }
        if (slot >= FIRST_UPGRADE_SLOT && slot < ALL_SLOTS) {
            return acceptsModule(stack);
        }
        return false;                                      // the output: only the machine puts things there
    }

    private static final int[] SIDE_SLOTS;

    static {
        SIDE_SLOTS = new int[FEED_SLOTS + 1 + OUT_SLOTS];
        for (int i = 0; i < SIDE_SLOTS.length; i++) {
            SIDE_SLOTS[i] = i;                             // feed, shears, output - not the modules
        }
    }

    @Override
    public int[] getAccessibleSlotsFromSide(int side) {
        return SIDE_SLOTS;
    }

    /** Tubes and hoppers: only the current mode's feed (and shears into their slot). */
    @Override
    public boolean canInsertItem(int slot, ItemStack stack, int side) {
        if (slot == SHEARS_SLOT) {
            return isShears(stack) && slots[SHEARS_SLOT] == null;
        }
        return slot >= FIRST_FEED && slot < FIRST_FEED + FEED_SLOTS && feeds(mode, stack);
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

    /** Breaking: everything but the modules that went into the item drops loose. */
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
        if (mode != MODE_SHEEP || limit != DEFAULT_LIMIT || offX != 0 || offY != 0 || offZ != 0) {
            writeSettings(nbt);
        }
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
        if (nbt.hasKey("HerdMode")) {
            readSettings(nbt);
        }
        markDirty();
    }

    private void writeSettings(NBTTagCompound nbt) {
        nbt.setInteger("HerdMode", mode);
        nbt.setInteger("HerdLimit", limit);
        nbt.setIntArray("HerdOffset", new int[]{offX, offY, offZ});
    }

    private void readSettings(NBTTagCompound nbt) {
        mode = Math.max(0, Math.min(MODES - 1, nbt.getInteger("HerdMode")));
        limit = nbt.hasKey("HerdLimit") ? Math.max(MIN_LIMIT, Math.min(MAX_LIMIT, nbt.getInteger("HerdLimit"))) : DEFAULT_LIMIT;
        int[] o = nbt.getIntArray("HerdOffset");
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
        if (facing.offsetY != 0 || facing == ForgeDirection.UNKNOWN) {
            facing = ForgeDirection.NORTH;
        }
        readSettings(nbt);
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
        return new net.minecraft.network.play.server.S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 0, nbt);
    }

    @Override
    public void onDataPacket(net.minecraft.network.NetworkManager manager, net.minecraft.network.play.server.S35PacketUpdateTileEntity pkt) {
        ForgeDirection was = facing;
        ForgeDirection f = ForgeDirection.getOrientation(pkt.func_148857_g().getInteger("Facing"));
        if (f.offsetY == 0 && f != ForgeDirection.UNKNOWN) {
            facing = f;
        }
        if (worldObj != null && was != facing) {
            worldObj.markBlockRangeForRenderUpdate(xCoord, yCoord, zCoord, xCoord, yCoord, zCoord);
        }
    }

    /** Switched off (it's placed so): it takes no energy, so no line can overvolt it. */
    @Override
    public int demandedEnergy() {
        return powerOn ? super.demandedEnergy() : 0;
    }

    @Override
    public int receiveEnergy(ForgeDirection from, int voltage, int amount, boolean simulate) {
        return powerOn ? super.receiveEnergy(from, voltage, amount, simulate) : 0;
    }
}
