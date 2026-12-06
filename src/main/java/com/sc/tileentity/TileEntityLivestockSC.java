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
 * cows, pigs, chickens (breeding and slaughter down to the herd limit MIN_LIMIT..MAX_LIMIT; chickens' eggs picked up). One round of
 * work every CYCLE ticks; the output goes into the inventories beside it; «Показать» draws the zone's frame (ZoneFrameRendererSC).
 * <p>
 * Slots: FEED_SLOTS feed (wheat, carrots, potatoes), the shears, OUT_SLOTS output, UPGRADE_SLOTS modules (Area, Transformer,
 * Universal Transformer, Energy Storage).
 */
public class TileEntityLivestockSC extends TileEntityEnergyBase implements ISidedInventory, IZoneFrameSC {

    /** Chickens (2026-12-05, the user's addition): seeds, breeding and slaughter; the eggs in the zone go to the output. */
    public static final int MODE_SHEEP = 0, MODE_COWS = 1, MODE_PIGS = 2, MODE_CHICKENS = 3, MODES = 4;
    public static final int MIN_LIMIT = 2, MAX_LIMIT = 40, DEFAULT_LIMIT = 10;
    /**
     * «Откорм» (2026-12-06, the user's idea): the limit is the herd of adults kept, and LITTER young are raised over it - pairs are
     * fed while adults + young stay under herd + litter, the adults over the herd (the grown young) are slaughtered: meat without end,
     * the animals never past herd + litter. Not for sheep (no mutton in 1.7.10).
     */
    public static final int MIN_LITTER = 1, MAX_LITTER = 40, DEFAULT_LITTER = 8;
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

    /** ST_READY: on, nothing to do (the herd is at its limit, the sheep are bare). */
    public static final int ST_OFF = 0, ST_NO_FEED = 1, ST_NO_SHEARS = 2, ST_READY = 3, ST_NO_ENERGY = 4, ST_WORKING = 5, ST_FULL = 6;

    private final ItemStack[] slots = new ItemStack[ALL_SLOTS];
    private ForgeDirection facing = ForgeDirection.NORTH;
    private int mode = MODE_SHEEP, limit = DEFAULT_LIMIT, offX, offY, offZ;
    private boolean fatten;
    private int litter = DEFAULT_LITTER;
    /** World tick the zone frame goes out at (0: not shown). */
    private long showUntil;
    /** Screen copies (the server's live, the client's synced). */
    private int status, inZone, young;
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

    /** «Откорм» on (never in the sheep mode - the switch is there, the work is the plain limit's). */
    public boolean isFatten() {
        return fatten;
    }

    public boolean fattening() {
        return fatten && mode != MODE_SHEEP;
    }

    public void toggleFatten() {
        fatten = !fatten;
        markDirty();
    }

    public int getLitter() {
        return litter;
    }

    public void changeLitter(int by) {
        litter = Math.max(MIN_LITTER, Math.min(MAX_LITTER, litter + by));
        markDirty();
    }

    /** Most animals the pen holds: the limit, with «Откорм» the herd and its young. */
    public int ceiling() {
        return fattening() ? limit + litter : limit;
    }

    /** Whether a pair may be fed: the herd and the babies on the way (inLove / 2) under the ceiling. */
    public static boolean breedRoom(int herd, int inLove, int ceiling) {
        return herd + (inLove + 1) / 2 < ceiling;
    }

    /** Whether one goes to slaughter: «Откорм» - adults over the herd; else the whole herd (babies too) over the limit; never below KEEP_AT_LEAST. */
    public static boolean overHerd(boolean fatten, int herd, int adults, int limit) {
        int n = fatten ? adults : herd;
        return n > limit && n > KEEP_AT_LEAST;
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

    /** Who switched the frame on: only that player sees it. */
    private String showBy = "";

    /** «Показать зону»: on for SHOW_TICKS for the player who pressed it, a second press puts it out. */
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

    /** Clients: whether the frame is on for this player (the renderer). */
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

    public int getStatus() {
        return status;
    }

    public int getInZone() {
        return inZone;
    }

    /** The young (babies) of the mode's animals in the zone. */
    public int getYoung() {
        return young;
    }

    /** Status, animals in the zone (12 bits), the shown flag, the young (6 bits) - one number for the screen's sync. */
    public int screenFlags() {
        return (status & 0xFF) | (Math.min(inZone, 0xFFF) << 8) | (isShowing() ? 1 << 20 : 0) | (Math.min(young, 63) << 21);
    }

    public void setScreenClient(int flags) {
        status = flags & 0xFF;
        inZone = (flags >> 8) & 0xFFF;
        showing = (flags & (1 << 20)) != 0;
        young = (flags >> 21) & 63;
    }

    /** Mode, limit and the offsets packed (offsets +16 each, 5 bits), «Откорм» (bit 23) and the litter (6 bits). */
    public int settingsFlags() {
        return mode | (limit << 2) | ((offX + 16) << 8) | ((offY + 16) << 13) | ((offZ + 16) << 18) | (fatten ? 1 << 23 : 0)
                | (litter << 24);
    }

    public void setSettingsClient(int f) {
        mode = f & 3;
        limit = (f >> 2) & 0x3F;
        offX = ((f >> 8) & 31) - 16;
        offY = ((f >> 13) & 31) - 16;
        offZ = ((f >> 18) & 31) - 16;
        fatten = (f & (1 << 23)) != 0;
        litter = (f >> 24) & 0x3F;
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
        long now = worldObj.getTotalWorldTime();
        if (now % PUSH_EVERY == 0) {
            pushOut();
        }
        if (showUntil > 0 && now >= showUntil) {
            showUntil = 0;                                 // the frame went out: the clients hear it
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        } else if (showUntil > 0 && now % 5 == 0 && !java.util.Arrays.equals(zone(), sentZone)) {
            sentZone = zone();                             // moved or resized while shown: the frame follows
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        }
        if (now % CYCLE != 0) {
            return;
        }
        claims = null;
        work();
    }

    // ------------------------------------------------------------------ the work (2026-12-05)

    /** One round of work every CYCLE ticks (2 s): shearing, one pair fed, one slaughter, the eggs. */
    public static final int CYCLE = 40;
    /** Sheep sheared in one round at most. */
    public static final int SHEAR_PER_CYCLE = 4;
    /** The herd is never slaughtered below this many. */
    public static final int KEEP_AT_LEAST = 2;
    /** Free output slots a slaughter needs (meat, leather / feathers, a spare). */
    public static final int SLAUGHTER_ROOM = 3;
    public static final int PUSH_EVERY = 10;
    /** What the rounds did (the self-test, the world test): sheared, pairs fed, slaughtered, eggs picked up. */
    public int doneSheared, doneBred, doneSlaughtered, doneEggs;

    /** The damage of a slaughter: no player, so no experience and no player-only drops. */
    public static final net.minecraft.util.DamageSource SLAUGHTER = new net.minecraft.util.DamageSource("sc.livestock").setDamageBypassesArmor();

    private final com.sc.util.OwnerSC owner = new com.sc.util.OwnerSC();
    private com.sc.handler.NetViewNetSC.Claims claims;

    public void setOwner(EntityPlayer p) {
        owner.set(p);
        claims = null;
        markDirty();
    }

    /** The controller may touch what is at that block: other players' private fields and other mods' claims keep it out. */
    public boolean mayTend(int x, int y, int z) {
        if (TileEntityFieldGeneratorSC.refusesMachine(worldObj, owner, xCoord, yCoord, zCoord, x, y, z)) {
            return false;
        }
        if (claims == null) {
            claims = new com.sc.handler.NetViewNetSC.Claims(worldObj, owner.profile(this));
        }
        return !claims.refused(x, y, z);
    }

    private boolean mayTend(Entity e) {
        return mayTend(net.minecraft.util.MathHelper.floor_double(e.posX), net.minecraft.util.MathHelper.floor_double(e.posY),
                net.minecraft.util.MathHelper.floor_double(e.posZ));
    }

    /** The mode's animals in the zone, alive, babies too. */
    @SuppressWarnings("unchecked")
    public List<net.minecraft.entity.passive.EntityAnimal> herd() {
        List<net.minecraft.entity.passive.EntityAnimal> out = new java.util.ArrayList<net.minecraft.entity.passive.EntityAnimal>();
        if (worldObj == null) {
            return out;
        }
        for (Entity e : (List<Entity>) worldObj.getEntitiesWithinAABB(net.minecraft.entity.passive.EntityAnimal.class, zoneBox())) {
            if (e.isEntityAlive() && isHerd(mode, e)) {
                out.add((net.minecraft.entity.passive.EntityAnimal) e);
            }
        }
        return out;
    }

    private void work() {
        List<net.minecraft.entity.passive.EntityAnimal> herd = herd();
        inZone = herd.size();
        young = 0;
        for (net.minecraft.entity.passive.EntityAnimal a : herd) {
            young += a.isChild() ? 1 : 0;
        }
        if (!switchedOn()) {
            status = ST_OFF;
            return;
        }
        boolean did = false, noFeed = false, noEnergy = false, full = false;
        // sheep: shear the woolly adults
        if (mode == MODE_SHEEP) {
            if (!isShears(slots[SHEARS_SLOT])) {
                status = ST_NO_SHEARS;
                return;
            }
            int n = 0;
            for (net.minecraft.entity.passive.EntityAnimal a : herd) {
                if (n >= SHEAR_PER_CYCLE || slots[SHEARS_SLOT] == null) {
                    break;
                }
                EntitySheep s = (EntitySheep) a;
                if (s.isChild() || s.getSheared() || !mayTend(s)) {
                    continue;
                }
                if (freeOutputSlots() < 1) {
                    full = true;
                    break;
                }
                if (getEnergyStored() < SHEAR_EU) {
                    noEnergy = true;
                    break;
                }
                for (ItemStack w : s.onSheared(slots[SHEARS_SLOT], worldObj, xCoord, yCoord, zCoord, 0)) {
                    insertOutput(w);
                }
                removeEnergy(SHEAR_EU);
                if (slots[SHEARS_SLOT].attemptDamageItem(1, worldObj.rand)) {
                    slots[SHEARS_SLOT] = null;             // the shears broke
                }
                worldObj.playSoundAtEntity(s, "mob.sheep.shear", 1F, 1F);
                doneSheared++;
                n++;
                did = true;
            }
        }
        // breeding: one pair a round while the herd (with the babies on the way) is under the limit
        int inLove = 0;
        for (net.minecraft.entity.passive.EntityAnimal a : herd) {
            inLove += a.isInLove() ? 1 : 0;
        }
        if (breedRoom(herd.size(), inLove, ceiling())) {          // «Откорм»: the herd and its young
            net.minecraft.entity.passive.EntityAnimal[] pair = pair(herd);
            if (pair != null) {
                if (feedCount() < 2) {
                    noFeed = true;
                } else if (getEnergyStored() < BREED_EU) {
                    noEnergy = true;
                } else {
                    takeFeed(2);
                    removeEnergy(BREED_EU);
                    pair[0].func_146082_f(null);           // in love, as fed by hand (no player: no achievement)
                    pair[1].func_146082_f(null);
                    doneBred++;
                    did = true;
                }
            }
        }
        // slaughter: cows, pigs, chickens over the limit, one a round («Откорм»: the adults over the herd - the grown young)
        if (mode != MODE_SHEEP && overHerd(fattening(), herd.size(), herd.size() - young, limit)) {
            net.minecraft.entity.passive.EntityAnimal v = victim(herd);
            if (v != null) {
                if (freeOutputSlots() < SLAUGHTER_ROOM) {
                    full = true;
                } else if (getEnergyStored() < SLAUGHTER_EU) {
                    noEnergy = true;
                } else {
                    slaughter(v);
                    removeEnergy(SLAUGHTER_EU);
                    doneSlaughtered++;
                    inZone--;
                    did = true;
                }
            }
        }
        if (mode == MODE_CHICKENS) {
            did |= pickUpEggs();
        }
        if (did) {
            markDirty();
        }
        status = did ? ST_WORKING : full ? ST_FULL : noEnergy ? ST_NO_ENERGY : noFeed ? ST_NO_FEED : ST_READY;
    }

    /** Two adults ready to breed (grown, not on cooldown, not in love, not in another's zone), the second the nearest to the first. */
    private net.minecraft.entity.passive.EntityAnimal[] pair(List<net.minecraft.entity.passive.EntityAnimal> herd) {
        List<net.minecraft.entity.passive.EntityAnimal> ready = new java.util.ArrayList<net.minecraft.entity.passive.EntityAnimal>();
        for (net.minecraft.entity.passive.EntityAnimal a : herd) {
            if (!a.isChild() && a.getGrowingAge() == 0 && !a.isInLove() && mayTend(a)) {
                ready.add(a);
            }
        }
        if (ready.size() < 2) {
            return null;
        }
        net.minecraft.entity.passive.EntityAnimal first = ready.get(0), best = null;
        for (int i = 1; i < ready.size(); i++) {
            if (best == null || first.getDistanceSqToEntity(ready.get(i)) < first.getDistanceSqToEntity(best)) {
                best = ready.get(i);
            }
        }
        return new net.minecraft.entity.passive.EntityAnimal[]{first, best};
    }

    /** Who goes: an adult, never a name-tagged one, never one in love; one on its breeding cooldown first. */
    private net.minecraft.entity.passive.EntityAnimal victim(List<net.minecraft.entity.passive.EntityAnimal> herd) {
        net.minecraft.entity.passive.EntityAnimal any = null;
        for (net.minecraft.entity.passive.EntityAnimal a : herd) {
            if (a.isChild() || a.hasCustomNameTag() || a.isInLove() || !mayTend(a)) {
                continue;
            }
            if (a.getGrowingAge() > 0) {
                return a;
            }
            if (any == null) {
                any = a;
            }
        }
        return any;
    }

    /** Kills it with SLAUGHTER; what it dropped this tick goes into the output (the rest stays on the ground). */
    @SuppressWarnings("unchecked")
    private void slaughter(net.minecraft.entity.passive.EntityAnimal v) {
        double x = v.posX, y = v.posY, z = v.posZ;
        v.attackEntityFrom(SLAUGHTER, 1000F);
        AxisAlignedBB near = AxisAlignedBB.getBoundingBox(x - 1.5, y - 1, z - 1.5, x + 1.5, y + 2, z + 1.5);
        for (net.minecraft.entity.item.EntityItem e : (List<net.minecraft.entity.item.EntityItem>) worldObj.getEntitiesWithinAABB(
                net.minecraft.entity.item.EntityItem.class, near)) {
            if (!e.isDead && e.ticksExisted == 0 && e.getEntityItem() != null) {
                ItemStack s = e.getEntityItem().copy();
                insertOutput(s);
                e.setDead();
            }
        }
    }

    /** Chickens: eggs lying in the zone into the output. */
    @SuppressWarnings("unchecked")
    private boolean pickUpEggs() {
        boolean any = false;
        for (net.minecraft.entity.item.EntityItem e : (List<net.minecraft.entity.item.EntityItem>) worldObj.getEntitiesWithinAABB(
                net.minecraft.entity.item.EntityItem.class, zoneBox())) {
            ItemStack s = e.getEntityItem();
            if (e.isDead || s == null || s.getItem() != Items.egg || !mayTend(e) || freeOutputSlots() < 1 && !fitsOutput(s)) {
                continue;
            }
            int n = s.stackSize;
            ItemStack copy = s.copy();
            insertOutput(copy);
            e.setDead();
            doneEggs += n;
            any = true;
        }
        return any;
    }

    public int freeOutputSlots() {
        int n = 0;
        for (int i = FIRST_OUT; i < FIRST_OUT + OUT_SLOTS; i++) {
            n += slots[i] == null ? 1 : 0;
        }
        return n;
    }

    private boolean fitsOutput(ItemStack s) {
        for (int i = FIRST_OUT; i < FIRST_OUT + OUT_SLOTS; i++) {
            ItemStack o = slots[i];
            if (o == null || o.isItemEqual(s) && ItemStack.areItemStackTagsEqual(o, s) && o.stackSize + s.stackSize <= o.getMaxStackSize()) {
                return true;
            }
        }
        return false;
    }

    /** Into the output slots (topping up first); what doesn't fit falls on top of the controller. */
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

    /** Takes n of the mode's feed from the feed slots. */
    private void takeFeed(int n) {
        for (int i = FIRST_FEED; i < FIRST_FEED + FEED_SLOTS && n > 0; i++) {
            if (feeds(mode, slots[i])) {
                int t = Math.min(n, slots[i].stackSize);
                slots[i].stackSize -= t;
                n -= t;
                if (slots[i].stackSize <= 0) {
                    slots[i] = null;
                }
            }
        }
    }

    /** The output into the inventories beside it (chests, tubes' inventories) - every PUSH_EVERY ticks, up to a stack a side. */
    private void pushOut() {
        for (ForgeDirection d : ForgeDirection.VALID_DIRECTIONS) {
            int nx = xCoord + d.offsetX, ny = yCoord + d.offsetY, nz = zCoord + d.offsetZ;
            if (!worldObj.blockExists(nx, ny, nz)) {
                continue;
            }
            net.minecraft.tileentity.TileEntity te = worldObj.getTileEntity(nx, ny, nz);
            if (!(te instanceof net.minecraft.inventory.IInventory) || te instanceof TileEntityLivestockSC) {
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
        if (mode != MODE_SHEEP || limit != DEFAULT_LIMIT || offX != 0 || offY != 0 || offZ != 0 || fatten || litter != DEFAULT_LITTER) {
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
        nbt.setBoolean("HerdFatten", fatten);
        nbt.setInteger("HerdLitter", litter);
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
        fatten = nbt.getBoolean("HerdFatten");
        litter = nbt.hasKey("HerdLitter") ? Math.max(MIN_LITTER, Math.min(MAX_LITTER, nbt.getInteger("HerdLitter"))) : DEFAULT_LITTER;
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
        owner.read(nbt, "HerdOwner", "HerdOwnerId");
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
            owner.write(nbt, "HerdOwner", "HerdOwnerId");
        }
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
        nbt.setIntArray("Zone", sentZone);                  // the frame's box (the client doesn't know the modules)
        if (showUntil > 0) {
            nbt.setLong("ShowUntil", showUntil);
            nbt.setString("ShowBy", showBy);
        }
        return new net.minecraft.network.play.server.S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 0, nbt);
    }

    /** Clients: the zone as the server last sent it (the frame); the server: the zone it sent last. */
    private int[] shownZone, sentZone;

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
