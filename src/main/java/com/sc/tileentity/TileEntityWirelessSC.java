package com.sc.tileentity;

import java.util.HashMap;
import java.util.Map;

import com.sc.SCMod;
import com.sc.energy.Tier;
import com.sc.energy.TileEntityEnergyBase;
import com.sc.item.ItemEntangledCrystalSC;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * Wireless energy, three blocks on one tile:
 * - a TRANSMITTER (LV..XV) takes energy from its grid and sends it to the receiver it's linked
 *   with (a link card: right-click the transmitter, then the receiver), in the same dimension,
 *   up to its tier's range, losing a little per block on the way;
 * - a RECEIVER gives what arrives to its grid through its front face;
 * - a QUANTUM TRANSLATOR (XV) holds half of an entangled crystal: the one holding the other half
 *   is its pair, anywhere, in any dimension, no loss. One end gives, the other takes; the giving
 *   one pays an upkeep, both keep their chunk loaded, and the crystal wears (~1% an hour).
 * The linked ends find each other through a registry of the loaded ones, by id.
 */
public class TileEntityWirelessSC extends TileEntityEnergyBase implements net.minecraft.inventory.ISidedInventory {

    public static final int TRANSMITTER = 0, RECEIVER = 1, QUANTUM = 2;
    /** SLOT_MODULE, SLOT_MODULE + 1 (2026-12-09): a transmitter's transformer / universal transformer modules. */
    public static final int SLOT_CRYSTAL = 0, SLOT_BATTERY = 1, SLOT_MODULE = 2, MODULE_SLOTS = 2, SLOTS = 4;
    /** Status shown on the screen (sc.wl.status.N). */
    public static final int ST_OK = 0, ST_NO_LINK = 1, ST_UNLOADED = 2, ST_TOO_FAR = 3, ST_OFF = 4, ST_FULL = 5, ST_IDLE = 6,
            ST_NO_CRYSTAL = 7, ST_SPENT = 8, ST_PAIR_MISSING = 9, ST_ROLE = 10, ST_PAUSED = 11, ST_NO_ENERGY = 12, ST_OTHER_DIM = 13;
    /** The quantum pair: its upkeep (EU/t, paid by the giving end), its rate, how often the crystal wears a step. */
    public static final int QUANTUM_UPKEEP = 2048, QUANTUM_RATE = 32768, WEAR_EVERY = 72;

    /** The pair's upkeep, EU/t (x the config's quantumUpkeep). */
    public static int quantumUpkeep() {
        return com.sc.util.ConfigSC.scale(QUANTUM_UPKEEP, com.sc.util.ConfigSC.quantumUpkeep, 0);
    }

    /** Loaded wireless tiles on the server, by id. */
    private static final Map<Long, TileEntityWirelessSC> LOADED = new HashMap<Long, TileEntityWirelessSC>();

    private int kind;
    private long id, partnerId;
    private int partnerX, partnerY, partnerZ, partnerDim, partnerTier = -1;
    /** ЭН-3 (audit 2026-10-20): the owner by name and UUID (an old block - by the name until its owner's first action). */
    private final com.sc.util.OwnerSC owner = new com.sc.util.OwnerSC();
    private ForgeDirection facing = ForgeDirection.SOUTH;
    private boolean beam = true, paused, giving = true;
    /** Client: the server's chunk ticket is held (bit 16), chunk loading is on in the config (bit 32). */
    private boolean chunkHeldClient, chunkCfgClient = true;
    private final ItemStack[] slots = new ItemStack[SLOTS];
    private ForgeChunkManager.Ticket ticket;
    // what the screen shows (synced by ContainerWirelessSC)
    private int status = ST_NO_LINK, flow, flowWindow, lossPct, distance;
    private long receivedAt;
    private long wearTicks;
    /** Last tick the pair worked (not saved); a translator holds its chunk for CHUNK_GRACE after that. */
    private long linkedAt = -1;
    /** The next tick a refused chunk ticket may be asked for again. */
    private long ticketRetryAt;
    /** A translator keeps its chunk loaded this long without a working link (5 minutes), then lets it go. */
    public static final long CHUNK_GRACE = 6000;

    public TileEntityWirelessSC() {
        super();
    }

    public void setup(int kind, Tier tier) {
        this.kind = kind;
        setTier(kind == QUANTUM ? Tier.XV : tier);
    }

    public int getKind() {
        return kind;
    }

    /** Saved before the tier went into the NBT ("TierSC"): the tier comes from the block (kind) and its metadata on the first tick. */
    private boolean tierFromMeta;

    private void fixTierFromMeta() {
        tierFromMeta = false;
        if (getBlockType() instanceof com.sc.block.BlockWirelessSC) {
            setTier(((com.sc.block.BlockWirelessSC) getBlockType()).getKind() == QUANTUM ? Tier.XV
                    : com.sc.block.BlockWirelessSC.tierFor(getBlockMetadata()));
            refreshEnergyNet();
            markDirty();
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        }
    }

    // ------------------------------------------------------------------ range and loss

    /** How far a link of this tier reaches (blocks); XV and SV: the whole dimension. */
    public static int range(Tier t) {
        int r = baseRange(t);
        return r == Integer.MAX_VALUE ? r : com.sc.util.ConfigSC.scale(r, com.sc.util.ConfigSC.wirelessRange, 1);
    }

    /** 2026-12-09: twice the old ranges (16 .. 512). */
    private static int baseRange(Tier t) {
        switch (t) {
            case LV: return 32;
            case MV: return 64;
            case HV: return 128;
            case EV: return 256;
            case IV: return 512;
            case QV: return 1024;
            default: return Integer.MAX_VALUE;     // XV, SV: the whole dimension
        }
    }

    /** No loss at all: a link of IV and up (2026-12-09), or the config's wirelessLoss at 0. */
    public static boolean lossless(Tier t) {
        return t.ordinal() >= Tier.IV.ordinal() || com.sc.util.ConfigSC.wirelessLoss <= 0;
    }

    /** Blocks per 1% lost, by tier (a lossless one: Integer.MAX_VALUE / 4). */
    public static int blocksPerPercent(Tier t) {
        return lossless(t) ? Integer.MAX_VALUE / 4 : Math.max(1, Math.round(baseBlocksPerPercent(t) / com.sc.util.ConfigSC.wirelessLoss));
    }

    /** 2026-12-09: half the old loss (8 / 8 / 8 / 12 blocks per 1%); IV and up lose nothing. */
    private static int baseBlocksPerPercent(Tier t) {
        switch (t) {
            case LV:
            case MV:
            case HV: return 16;
            default: return 24;                    // EV
        }
    }

    /** % lost over this distance, at most 50; none for a lossless tier. */
    public static int lossPct(double dist, Tier t) {
        return lossless(t) ? 0 : (int) Math.min(50, dist / blocksPerPercent(t));
    }

    private static Tier lower(Tier a, Tier b) {
        return a.ordinal() <= b.ordinal() ? a : b;
    }

    // ------------------------------------------------------------------ energy roles

    @Override
    public boolean isEnergySink() {
        return kind == TRANSMITTER || kind == QUANTUM && giving;
    }

    @Override
    public boolean isEnergySource() {
        return kind == RECEIVER || kind == QUANTUM && !giving;
    }

    /** outputFaces() for that facing (asked many times a tick - shared, never changed). */
    private ForgeDirection[] outCache;

    @Override
    public ForgeDirection[] outputFaces() {
        if (outCache == null || outCache[0] != facing) {
            outCache = new ForgeDirection[]{facing};
        }
        return outCache;
    }

    /** Switched off (or held by redstone, or a paused translator): nothing taken from the grid or given to it. */
    private boolean flowing() {
        return switchedOn() && !(kind == QUANTUM && paused);
    }

    @Override
    public int demandedEnergy() {
        return flowing() ? super.demandedEnergy() : 0;
    }

    @Override
    public int offerableEnergy() {
        return flowing() ? super.offerableEnergy() : 0;
    }

    @Override
    public int receiveEnergy(ForgeDirection from, int voltage, int amount, boolean simulate) {
        return flowing() ? super.receiveEnergy(from, voltage, amount, simulate) : 0;
    }

    // ------------------------------------------------------------------ transformer modules (a transmitter only)

    /** Whether a transmitter's module slot takes it: a transformer or a universal transformer module. */
    public static boolean isModule(ItemStack s) {
        if (s == null || !(s.getItem() instanceof com.sc.item.ItemUpgradeSC)) {
            return false;
        }
        com.sc.machine.UpgradeType t = com.sc.item.ItemUpgradeSC.typeOf(s);
        return t == com.sc.machine.UpgradeType.TRANSFORMER || t == com.sc.machine.UpgradeType.UNIVERSAL_TRANSFORMER;
    }

    /** How many modules of a kind are in, at most UpgradeType.MAX_EFFECTIVE (as the machines'). */
    public int upgradeCount(com.sc.machine.UpgradeType type) {
        int n = 0;
        if (kind == TRANSMITTER) {
            for (int i = SLOT_MODULE; i < SLOT_MODULE + MODULE_SLOTS; i++) {
                ItemStack s = slots[i];
                if (isModule(s) && com.sc.item.ItemUpgradeSC.typeOf(s) == type) {
                    n += s.stackSize;
                }
            }
        }
        return Math.min(n, com.sc.machine.UpgradeType.MAX_EFFECTIVE);
    }

    @Override
    public boolean acceptsAnyVoltage() {
        return upgradeCount(com.sc.machine.UpgradeType.UNIVERSAL_TRANSFORMER) > 0;
    }

    /** Each transformer module: one tier higher input without exploding; a universal one: any voltage. */
    @Override
    public Tier inputTier() {
        return acceptsAnyVoltage() ? Tier.max() : Tier.byOrdinal(getTier().ordinal() + upgradeCount(com.sc.machine.UpgradeType.TRANSFORMER));
    }

    /** The input as IC2 last heard it (-1: any) - re-announced to the energy net when the modules change it. */
    private int lastSinkKey = Integer.MIN_VALUE;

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

    /** A transmitter or a giving translator takes energy on every face. */
    @Override
    public boolean acceptsFrom(ForgeDirection side) {
        return isEnergySink();
    }

    // ------------------------------------------------------------------ the registry

    @Override
    public void validate() {
        super.validate();
        if (worldObj != null && !worldObj.isRemote) {
            TileEntityWirelessSC other = id == 0 ? null : LOADED.get(id);
            if (id == 0 || other != null && other != this && isLive(other) && !sameSpot(other)) {
                id = newId();
            }
            LOADED.put(id, this);
        }
    }

    /** A registered tile that still stands in a loaded world (not a leftover of an unloaded chunk / world). */
    private static boolean isLive(TileEntityWirelessSC t) {
        if (t.isInvalid() || t.worldObj == null) {
            return false;
        }
        net.minecraft.world.World w = net.minecraftforge.common.DimensionManager.getWorld(t.worldObj.provider.dimensionId);
        return w == t.worldObj && w.getTileEntity(t.xCoord, t.yCoord, t.zCoord) == t;
    }

    private boolean sameSpot(TileEntityWirelessSC t) {
        return t.worldObj != null && worldObj != null && t.worldObj.provider.dimensionId == worldObj.provider.dimensionId
                && t.xCoord == xCoord && t.yCoord == yCoord && t.zCoord == zCoord;
    }

    /** A world goes (server stop, a dimension unloaded): its tiles leave the registry. null: all of them. */
    public static void forgetWorld(net.minecraft.world.World w) {
        for (java.util.Iterator<TileEntityWirelessSC> it = LOADED.values().iterator(); it.hasNext(); ) {
            TileEntityWirelessSC t = it.next();
            if (w == null || t.worldObj == w) {
                it.remove();
            }
        }
    }

    private void unregister() {
        if (LOADED.get(id) == this) {
            LOADED.remove(id);
        }
    }

    private long newId() {
        long n;
        do {
            n = (worldObj.rand.nextLong() & Long.MAX_VALUE) | 1L;
        } while (LOADED.containsKey(n));
        return n;
    }

    @Override
    public void invalidate() {
        if (worldObj != null && !worldObj.isRemote) {
            unregister();
            holdChunk(false);
        }
        quantumCached = null;
        super.invalidate();
    }

    @Override
    public void onChunkUnload() {
        if (worldObj != null && !worldObj.isRemote) {
            unregister();
        }
        quantumCached = null;
        super.onChunkUnload();
    }

    /** The linked other end of an A pair, if loaded and still linked back; null otherwise. */
    private TileEntityWirelessSC partner() {
        if (partnerId == 0) {
            return null;
        }
        TileEntityWirelessSC p = LOADED.get(partnerId);
        if (p == null || p.isInvalid() || p.partnerId != id || p.kind != (kind == TRANSMITTER ? RECEIVER : TRANSMITTER)) {
            return null;
        }
        return p;
    }

    /** Э-3: the other half found last time (server only, not saved) - checked again each tick instead of a registry scan. */
    private TileEntityWirelessSC quantumCached;

    /** The other half's translator: the same pair, the other half, a live crystal. */
    private TileEntityWirelessSC quantumPartner() {
        ItemStack mine = slots[SLOT_CRYSTAL];
        long pair = ItemEntangledCrystalSC.pairOf(mine);
        if (pair == 0) {
            quantumCached = null;
            return null;
        }
        TileEntityWirelessSC c = quantumCached;
        if (c != null && LOADED.get(c.id) == c && isQuantumPartner(c, pair, mine)) {
            return c;                                     // still registered (loaded), still the other half of this pair
        }
        quantumCached = null;
        for (TileEntityWirelessSC t : LOADED.values()) {
            if (isQuantumPartner(t, pair, mine)) {
                quantumCached = t;
                return t;
            }
        }
        return null;
    }

    private boolean isQuantumPartner(TileEntityWirelessSC t, long pair, ItemStack mine) {
        return t != this && t.kind == QUANTUM && !t.isInvalid() && t.worldObj != null && !t.worldObj.isRemote
                && ItemEntangledCrystalSC.pairOf(t.slots[SLOT_CRYSTAL]) == pair
                && ItemEntangledCrystalSC.halfOf(t.slots[SLOT_CRYSTAL]) != ItemEntangledCrystalSC.halfOf(mine);
    }

    /** Self-test: whether the next quantumPartner() starts from a remembered partner. */
    public boolean hasCachedQuantumPartner() {
        return quantumCached != null;
    }

    public static TileEntityWirelessSC loaded(long id) {
        return LOADED.get(id);
    }

    /** The link card: this transmitter and that receiver become a pair (old links on either end dropped). */
    public static void link(TileEntityWirelessSC tx, TileEntityWirelessSC rx) {
        for (TileEntityWirelessSC end : new TileEntityWirelessSC[]{tx, rx}) {
            TileEntityWirelessSC old = end.partnerId == 0 ? null : LOADED.get(end.partnerId);
            if (old != null && old != tx && old != rx && old.partnerId == end.id) {
                old.unlinkHere();
            }
        }
        tx.partnerId = rx.id;
        rx.partnerId = tx.id;
        tx.notePartner(rx);
        rx.notePartner(tx);
    }

    private void notePartner(TileEntityWirelessSC p) {
        partnerX = p.xCoord;
        partnerY = p.yCoord;
        partnerZ = p.zCoord;
        partnerDim = p.worldObj == null ? 0 : p.worldObj.provider.dimensionId;
        partnerTier = p.getTier().ordinal();
        changed();
    }

    private void unlinkHere() {
        partnerId = 0;
        partnerTier = -1;
        flow = 0;
        status = ST_NO_LINK;
        changed();
    }

    /** The screen's Unlink: both ends forget each other. */
    public void unlink() {
        TileEntityWirelessSC p = partner();
        if (p != null) {
            p.unlinkHere();
        }
        unlinkHere();
    }

    public long getId() {
        return id;
    }

    public boolean isLinkedTo(TileEntityWirelessSC other) {
        return partnerId == other.id && other.partnerId == id;
    }

    // ------------------------------------------------------------------ the tick

    @Override
    public void updateEntity() {
        if (worldObj == null || worldObj.isRemote) {
            return;
        }
        if (tierFromMeta) {
            fixTierFromMeta();
        }
        long time = worldObj.getTotalWorldTime();
        if (time % 20 == 0) {
            flow = flowWindow / 20;
            flowWindow = 0;
        }
        if (kind != QUANTUM && partnerId != 0) {
            TileEntityWirelessSC other = LOADED.get(partnerId);
            if (other != null && other != this && !other.isInvalid() && other.partnerId != id) {
                unlinkHere();                                     // the other end was linked to someone else
            } else {
                TileEntityWirelessSC p = partner();
                if (p != null && p.worldObj != null && (partnerX != p.xCoord || partnerY != p.yCoord || partnerZ != p.zCoord
                        || partnerDim != p.worldObj.provider.dimensionId || partnerTier != p.getTier().ordinal())) {
                    notePartner(p);                               // the other end was moved (wrench) or changed
                }
            }
        }
        if (kind == TRANSMITTER) {
            tickTransmitter(time);
        } else if (kind == RECEIVER) {
            TileEntityWirelessSC p = partner();
            status = !switchedOn() ? ST_OFF : p == null ? (partnerId == 0 ? ST_NO_LINK : ST_UNLOADED)
                    : p.worldObj != worldObj ? ST_OTHER_DIM : time - receivedAt < 40 ? ST_OK : ST_IDLE;
            if (p != null && p.worldObj == worldObj) {       // no distance to a transmitter in another dimension
                distance = (int) Math.sqrt(p.getDistanceFrom(xCoord + 0.5, yCoord + 0.5, zCoord + 0.5));
                lossPct = lossPct(distance, lower(getTier(), p.getTier()));
            }
        } else {
            tickQuantum(time);
        }
    }

    private void tickTransmitter(long time) {
        if (!switchedOn()) {
            status = ST_OFF;
            return;
        }
        if (feedFromBattery(slots[SLOT_BATTERY]) > 0) {
            markDirty();
        }
        TileEntityWirelessSC rx = partner();
        if (rx == null) {
            status = partnerId == 0 ? ST_NO_LINK : ST_UNLOADED;
            return;
        }
        if (rx.worldObj != worldObj) {
            status = ST_OTHER_DIM;
            return;
        }
        double dist = Math.sqrt(rx.getDistanceFrom(xCoord + 0.5, yCoord + 0.5, zCoord + 0.5));
        Tier linkTier = lower(getTier(), rx.getTier());
        distance = (int) dist;
        if (dist > range(linkTier)) {
            status = ST_TOO_FAR;
            return;
        }
        if (!rx.flowing()) {                                      // a switched-off receiver takes nothing
            status = ST_PAUSED;
            return;
        }
        int sent = send(rx, dist);
        status = sent > 0 ? ST_OK : rx.getEnergyStored() >= rx.getMaxEnergyStored() ? ST_FULL : ST_IDLE;
        if (sent > 0 && beam && time % 20 == 0) {
            beamParticles(rx);
        }
    }

    /** One tick's sending to the receiver over this distance. @return EU taken from this end */
    private int send(TileEntityWirelessSC rx, double dist) {
        Tier linkTier = lower(getTier(), rx.getTier());
        lossPct = lossPct(dist, linkTier);
        int rate = Math.min(getEnergyStored(), linkTier.getVoltage());
        int room = rx.getMaxEnergyStored() - rx.getEnergyStored();
        if (rate <= 0 || room <= 0) {
            return 0;
        }
        int keep = 100 - lossPct;
        int deliver = Math.min(room, rate * keep / 100);
        int take = Math.min(rate, (deliver * 100 + keep - 1) / keep);
        removeEnergy(take);
        rx.receiveWireless(deliver);
        flowWindow += take;
        markDirty();
        return take;
    }

    private void receiveWireless(int eu) {
        addEnergy(eu);
        flowWindow += eu;
        if (worldObj != null) {
            receivedAt = worldObj.getTotalWorldTime();
        }
        markDirty();
    }

    /** Self-test: one sending tick to that receiver over that distance. */
    public int sendForTest(TileEntityWirelessSC rx, double dist) {
        return send(rx, dist);
    }

    private void beamParticles(TileEntityWirelessSC rx) {
        if (!(worldObj instanceof net.minecraft.world.WorldServer)) {
            return;
        }
        net.minecraft.world.WorldServer ws = (net.minecraft.world.WorldServer) worldObj;
        double dx = rx.xCoord - xCoord, dy = rx.yCoord - yCoord, dz = rx.zCoord - zCoord;
        int n = (int) Math.min(24, Math.max(4, Math.sqrt(dx * dx + dy * dy + dz * dz)));
        for (int i = 1; i < n; i++) {
            double k = (double) i / n;
            // reddust with no count: the "velocity" is its colour
            ws.func_147487_a("reddust", xCoord + 0.5 + dx * k, yCoord + 0.8 + dy * k, zCoord + 0.5 + dz * k, 0, 0.43, 0.9, 1.0, 1.0);
        }
    }

    private void tickQuantum(long time) {
        ItemStack crystal = slots[SLOT_CRYSTAL];
        if (crystal == null || ItemEntangledCrystalSC.pairOf(crystal) == 0) {
            status = ST_NO_CRYSTAL;
            holdChunk(false);
            return;
        }
        if (ItemEntangledCrystalSC.lifeOf(crystal) <= 0) {
            status = ST_SPENT;
            holdChunk(false);
            return;
        }
        if (!switchedOn() || paused) {
            status = paused ? ST_PAUSED : ST_OFF;
            holdChunk(false);
            return;
        }
        if (linkedAt < 0 || linkedAt > time) {
            linkedAt = time;                              // just placed / loaded: a grace to find the other end
        }
        holdChunk(com.sc.util.ConfigSC.quantumChunkLoading && time - linkedAt < CHUNK_GRACE);
        if (giving && feedFromBattery(slots[SLOT_BATTERY]) > 0) {
            markDirty();
        }
        TileEntityWirelessSC p = quantumPartner();
        if (p == null) {
            status = ST_PAIR_MISSING;
            return;
        }
        partnerX = p.xCoord;
        partnerY = p.yCoord;
        partnerZ = p.zCoord;
        partnerDim = p.worldObj == null ? 0 : p.worldObj.provider.dimensionId;
        lossPct = 0;
        if (p.giving == giving || p.paused || !p.switchedOn()) {
            status = p.giving == giving ? ST_ROLE : ST_PAUSED;
            return;
        }
        if (!giving) {
            status = time - receivedAt < 40 ? ST_OK : ST_IDLE;
            linkedAt = time;                              // БП-1: the giving half is there and on - the link is up, sending or not
            return;
        }
        int room = p.getMaxEnergyStored() - p.getEnergyStored();
        if (room <= 0) {                                          // nowhere to put it: no upkeep, no wear, link and chunk kept
            linkedAt = time;
            status = ST_FULL;
            return;
        }
        if (getEnergyStored() < quantumUpkeep()) {
            linkedAt = time;                              // БП-1: short of the upkeep is still a link - both chunks kept (a night on solar)
            status = ST_NO_ENERGY;
            return;
        }
        removeEnergy(quantumUpkeep());
        linkedAt = time;
        int n = Math.min(Math.min(getEnergyStored(), QUANTUM_RATE), room);
        if (n > 0) {
            removeEnergy(n);
            p.receiveWireless(n);
            flowWindow += n;
        }
        status = n > 0 ? ST_OK : ST_FULL;
        if (++wearTicks % WEAR_EVERY == 0) {                      // both halves wear while the link is up
            ItemEntangledCrystalSC.wear(slots[SLOT_CRYSTAL], 1);
            ItemEntangledCrystalSC.wear(p.slots[SLOT_CRYSTAL], 1);
            p.markDirty();
        }
        markDirty();
    }

    // ------------------------------------------------------------------ chunk loading (the quantum pair)

    private void holdChunk(boolean want) {
        if (worldObj == null || worldObj.isRemote) {
            return;
        }
        if (want && ticket == null) {
            long now = worldObj.getTotalWorldTime();
            if (now < ticketRetryAt) {
                return;
            }
            ticket = ForgeChunkManager.requestTicket(SCMod.instance, worldObj, ForgeChunkManager.Type.NORMAL);
            if (ticket == null) {
                ticketRetryAt = now + 100;
                return;
            }
            if (ticket != null) {
                NBTTagCompound d = ticket.getModData();
                d.setInteger("x", xCoord);
                d.setInteger("y", yCoord);
                d.setInteger("z", zCoord);
                ForgeChunkManager.forceChunk(ticket, new ChunkCoordIntPair(xCoord >> 4, zCoord >> 4));
            }
        } else if (!want && ticket != null) {
            ForgeChunkManager.releaseTicket(ticket);
            ticket = null;
        }
    }

    /** After a world load (ChunkLoaderSC): this tile's ticket, kept. */
    public void adoptTicket(ForgeChunkManager.Ticket t) {
        if (ticket != null && ticket != t) {
            ForgeChunkManager.releaseTicket(ticket);
        }
        ticket = t;
        ForgeChunkManager.forceChunk(t, new ChunkCoordIntPair(xCoord >> 4, zCoord >> 4));
    }

    // ------------------------------------------------------------------ settings

    public ForgeDirection getFacing() {
        return facing;
    }

    public void setFacing(ForgeDirection f) {
        boolean was = facing != f;
        facing = f;
        if (was) {
            refreshEnergyNet();
            changed();
        }
    }

    public String getOwner() {
        return owner.name();
    }

    public void setOwner(String name) {
        owner.set(name, worldObj);
    }

    /** ЭН-3: owned by the placer (his name and UUID); a FakePlayer or null leaves it ownerless. */
    public void setOwner(EntityPlayer p) {
        owner.set(p);
    }

    public boolean allowed(EntityPlayer p) {
        return owner.isEmpty() || owner.matches(p, this) || p.capabilities.isCreativeMode;
    }

    /**
     * ЭН-4 (audit 2026-10-20): sneak-click charging of armour / a weapon takes from the owner's block only (an ownerless one -
     * automation's - and creative as allowed() has it); a stranger is told whose it is.
     */
    @Override
    public boolean canItemCharge(EntityPlayer p) {
        if (!allowed(p)) {
            p.addChatComponentMessage(new net.minecraft.util.ChatComponentTranslation("sc.chat.wl.notmine", getOwner()));
            return false;
        }
        return super.canItemCharge(p);
    }

    /** ЭН-4: switched off, it gives nothing to sneak-click charging either (as an energy storage). */
    @Override
    public int extractForItemCharging(int max) {
        return switchedOn() ? super.extractForItemCharging(max) : 0;
    }

    public boolean isBeam() {
        return beam;
    }

    public void toggleBeam() {
        beam = !beam;
        changed();
    }

    public boolean isPaused() {
        return paused;
    }

    public void togglePause() {
        paused = !paused;
        changed();
    }

    public boolean isGiving() {
        return giving;
    }

    public void toggleRole() {
        giving = !giving;
        refreshEnergyNet();
        changed();
    }

    private void changed() {
        markDirty();
        if (worldObj != null && !worldObj.isRemote) {
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        }
    }

    // ---- the screen's numbers (server side read by the container, client side set from it) ----

    public int getStatus() {
        return status;
    }

    public int getFlow() {
        return flow;
    }

    public int getLossPct() {
        return lossPct;
    }

    public int getDistance() {
        return distance;
    }

    public int[] partnerPos() {
        return new int[]{partnerX, partnerY, partnerZ, partnerDim, partnerTier};
    }

    public boolean hasLink() {
        return kind == QUANTUM ? ItemEntangledCrystalSC.pairOf(slots[SLOT_CRYSTAL]) != 0 : partnerId != 0;
    }

    public void setScreenClient(int status, int flow, int loss, int dist, int px, int py, int pz, int pdim, int ptier, int bits) {
        this.status = status;
        this.flow = flow;
        this.lossPct = loss;
        this.distance = dist;
        this.partnerX = px;
        this.partnerY = py;
        this.partnerZ = pz;
        this.partnerDim = pdim;
        this.partnerTier = ptier;
        this.beam = (bits & 1) != 0;
        this.paused = (bits & 2) != 0;
        this.giving = (bits & 4) != 0;
        this.partnerId = (bits & 8) != 0 ? 1 : 0;
        this.chunkHeldClient = (bits & 16) != 0;
        this.chunkCfgClient = (bits & 32) != 0;
    }

    public int screenBits() {
        return (beam ? 1 : 0) | (paused ? 2 : 0) | (giving ? 4 : 0) | (partnerId != 0 ? 8 : 0) | (ticket != null ? 16 : 0)
                | (com.sc.util.ConfigSC.quantumChunkLoading ? 32 : 0);
    }

    /** Client (screen): whether the server holds this block's chunk right now. */
    public boolean isChunkHeld() {
        return worldObj != null && !worldObj.isRemote ? ticket != null : chunkHeldClient;
    }

    /** Client (screen): quantumChunkLoading as the server has it. */
    public boolean isChunkLoadingOn() {
        return worldObj != null && !worldObj.isRemote ? com.sc.util.ConfigSC.quantumChunkLoading : chunkCfgClient;
    }

    // ------------------------------------------------------------------ inventory: the crystal half, a battery

    @Override
    public int getSizeInventory() {
        return SLOTS;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return slot >= 0 && slot < SLOTS ? slots[slot] : null;
    }

    @Override
    public ItemStack decrStackSize(int slot, int count) {
        ItemStack s = getStackInSlot(slot);
        if (s == null) {
            return null;
        }
        ItemStack out = s.stackSize <= count ? s : s.splitStack(count);
        if (out == s) {
            slots[slot] = null;
        }
        markDirty();
        if (slot >= SLOT_MODULE) {
            modulesChanged();
        }
        return out;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int slot) {
        return null;
    }

    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        if (slot >= 0 && slot < SLOTS) {
            slots[slot] = stack;
            markDirty();
            if (slot >= SLOT_MODULE) {
                modulesChanged();
            }
        }
    }

    @Override
    public String getInventoryName() {
        return "container.siliconage.wireless";
    }

    @Override
    public boolean hasCustomInventoryName() {
        return false;
    }

    @Override
    public int getInventoryStackLimit() {
        return 1;
    }

    @Override
    public boolean isUseableByPlayer(EntityPlayer player) {
        return worldObj != null && worldObj.getTileEntity(xCoord, yCoord, zCoord) == this
                && player.getDistanceSq(xCoord + 0.5, yCoord + 0.5, zCoord + 0.5) <= 64;
    }

    @Override
    public void openInventory() {
    }

    @Override
    public void closeInventory() {
    }

    @Override
    public int[] getAccessibleSlotsFromSide(int side) {
        return kind == RECEIVER ? new int[0] : new int[]{SLOT_BATTERY};
    }

    /** БП-4: a quantum half set to take never drains its battery (only the giving one does). */
    private boolean batteryIdle() {
        return kind == QUANTUM && !giving;
    }

    @Override
    public boolean canInsertItem(int slot, ItemStack stack, int side) {
        return slot == SLOT_BATTERY && slots[SLOT_BATTERY] == null && !batteryIdle() && isItemValidForSlot(slot, stack);
    }

    @Override
    public boolean canExtractItem(int slot, ItemStack stack, int side) {
        // an empty one out (a taking quantum half: any - it would sit there); never the crystal
        return slot == SLOT_BATTERY && (batteryIdle() || com.sc.item.BatteryFeedSC.chargeOf(stack) <= 0);
    }

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack stack) {
        if (slot == SLOT_CRYSTAL) {
            return kind == QUANTUM && ItemEntangledCrystalSC.pairOf(stack) != 0;
        }
        if (slot >= SLOT_MODULE) {
            return kind == TRANSMITTER && isModule(stack);
        }
        return slot == SLOT_BATTERY && kind != RECEIVER && com.sc.item.BatteryFeedSC.accepts(stack);
    }

    // ------------------------------------------------------------------ NBT and client sync

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        tierFromMeta = !nbt.hasKey("TierSC");
        kind = nbt.getInteger("Kind");
        id = nbt.getLong("WId");
        partnerId = nbt.getLong("Partner");
        if (nbt.hasKey("PX")) {                           // the description packet leaves them out: the screen's container sends them
            partnerX = nbt.getInteger("PX");
            partnerY = nbt.getInteger("PY");
            partnerZ = nbt.getInteger("PZ");
            partnerDim = nbt.getInteger("PDim");
        }
        partnerTier = nbt.hasKey("PTier") ? nbt.getInteger("PTier") : -1;
        owner.read(nbt, "Owner", "OwnerId");
        facing = ForgeDirection.getOrientation(nbt.getInteger("Facing"));
        if (facing == ForgeDirection.UNKNOWN) {
            facing = ForgeDirection.SOUTH;
        }
        beam = !nbt.getBoolean("NoBeam");
        paused = nbt.getBoolean("Paused");
        giving = !nbt.getBoolean("Taking");
        for (int i = 0; i < SLOTS; i++) {
            slots[i] = nbt.hasKey("Slot" + i) ? ItemStack.loadItemStackFromNBT(nbt.getCompoundTag("Slot" + i)) : null;
        }
        lastSinkKey = sinkKey();                          // as loaded: what IC2 hears when it registers the tile
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        nbt.setInteger("Kind", kind);
        nbt.setLong("WId", id);
        nbt.setLong("Partner", partnerId);
        nbt.setInteger("PX", partnerX);
        nbt.setInteger("PY", partnerY);
        nbt.setInteger("PZ", partnerZ);
        nbt.setInteger("PDim", partnerDim);
        nbt.setInteger("PTier", partnerTier);
        owner.write(nbt, "Owner", "OwnerId");
        nbt.setInteger("Facing", facing.ordinal());
        nbt.setBoolean("NoBeam", !beam);
        nbt.setBoolean("Paused", paused);
        nbt.setBoolean("Taking", !giving);
        for (int i = 0; i < SLOTS; i++) {
            if (slots[i] != null) {
                nbt.setTag("Slot" + i, slots[i].writeToNBT(new NBTTagCompound()));
            }
        }
    }

    /** The item keeps the energy and the link: a transmitter taken with a wrench and put down again stays linked. */
    public NBTTagCompound writeToItem() {
        NBTTagCompound nbt = new NBTTagCompound();
        if (getEnergyStored() > 0) {
            nbt.setInteger("EnergySC", getEnergyStored());
        }
        if (kind != QUANTUM && partnerId != 0) {
            nbt.setLong("WId", id);
            nbt.setLong("Partner", partnerId);
            nbt.setInteger("PX", partnerX);
            nbt.setInteger("PY", partnerY);
            nbt.setInteger("PZ", partnerZ);
            nbt.setInteger("PDim", partnerDim);
            nbt.setInteger("PTier", partnerTier);
        }
        return nbt;
    }

    public void readFromItem(NBTTagCompound nbt) {
        if (nbt.hasKey("EnergySC")) {
            restoreEnergy(Math.min(nbt.getInteger("EnergySC"), getMaxEnergyStored()));   // a storage block's charge, capped on placement
        }
        if (worldObj != null && !worldObj.isRemote && nbt.hasKey("WId") && !LOADED.containsKey(nbt.getLong("WId"))) {
            unregister();
            id = nbt.getLong("WId");
            partnerId = nbt.getLong("Partner");
            if (nbt.hasKey("PTier")) {                    // older items: filled in once the other end is loaded
                partnerX = nbt.getInteger("PX");
                partnerY = nbt.getInteger("PY");
                partnerZ = nbt.getInteger("PZ");
                partnerDim = nbt.getInteger("PDim");
                partnerTier = nbt.getInteger("PTier");
            }
            LOADED.put(id, this);
        }
        markDirty();
    }

    @Override
    public Packet getDescriptionPacket() {
        NBTTagCompound nbt = new NBTTagCompound();
        writeToNBT(nbt);
        nbt.removeTag("PX");                              // where the other end is: not for every client near,
        nbt.removeTag("PY");                              // the screen gets it through the container (only those with access)
        nbt.removeTag("PZ");
        nbt.removeTag("PDim");
        return new S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 1, nbt);
    }

    @Override
    public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity pkt) {
        readFromNBT(pkt.func_148857_g());
        if (worldObj != null) {
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        }
    }
}
