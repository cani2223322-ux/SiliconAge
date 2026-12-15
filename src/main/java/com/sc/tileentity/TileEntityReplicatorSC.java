package com.sc.tileentity;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidContainerRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidContainerItem;
import net.minecraftforge.fluids.IFluidHandler;

import com.sc.energy.Tier;
import com.sc.energy.TileEntityEnergyBase;
import com.sc.init.ModFluids;
import com.sc.item.BatteryFeedSC;
import com.sc.item.ItemReplicatorChipSC;
import com.sc.item.ItemUpgradeSC;
import com.sc.machine.ReplicatorCatalogSC;
import com.sc.machine.UpgradeType;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

public class TileEntityReplicatorSC extends TileEntityEnergyBase implements ISidedInventory, IFluidHandler {

    public static final int BASE_BUFFER = 50000000;
    public static final int ENERGY_UPGRADE_BONUS = 4000000;
    public static final int TANK_CAPACITY = 64000;
    public static final int MAX_PATTERNS = 32;

    public static final int SCAN_TICKS = 100;
    public static final long SCAN_EU = 2000000L;
    public static final int MAX_OVERCLOCKERS = 8;

    public static final int MODE_STOP = 0;
    public static final int MODE_SINGLE = 1;
    public static final int MODE_LOOP = 2;

    public static final int STATE_IDLE = 0;
    public static final int STATE_SCAN = 1;
    public static final int STATE_REPLICATE = 2;

    private static final com.sc.util.SoundsSC.Loop SOUND_SCAN =
            new com.sc.util.SoundsSC.Loop("machine.laser", 0.40F, 1.25F);
    private static final com.sc.util.SoundsSC.Loop SOUND_REPLICATE =
            new com.sc.util.SoundsSC.Loop("machine.hum", 0.45F, 0.85F);

    public static final int SLOT_SCAN = 0;
    public static final int SLOT_OUTPUT = 1;
    public static final int SLOT_CELL_IN = 2;
    public static final int SLOT_CELL_OUT = 3;
    public static final int SLOT_CHIP = 4;
    public static final int SLOT_BATTERY = 5;
    public static final int FIRST_UPGRADE = 6;
    public static final int UPGRADE_SLOTS = 3;
    public static final int SLOTS = 9;

    private static final int[] ACCESSIBLE_SLOTS = new int[] { SLOT_OUTPUT, SLOT_CELL_IN, SLOT_CELL_OUT };

    private final ItemStack[] slots = new ItemStack[SLOTS];
    private final FluidTank tank = new FluidTank(TANK_CAPACITY);

    private ForgeDirection facing = ForgeDirection.NORTH;

    private final List<String> patterns = new ArrayList<String>();
    private String selectedKey = "";
    private int runMode = MODE_STOP;

    private boolean scanning;
    private String scanKey = "";
    private int scanProgress;
    private int scanTotal;
    private long scanEuPaid;
    private long scanEuNeed;

    private boolean repCommitted;
    private String repKey = "";
    private ItemStack repStack;
    private int repProgress;
    private int repTotal;
    private long repEuPaid;
    private long repEuNeed;

    private int state = STATE_IDLE;
    private String activeKey = "";

    private int lastSyncState = -1;
    private String lastSyncKey = "";
    private int syncTicks;

    private boolean savedToItem;
    private long savedToItemTick = Long.MIN_VALUE;

    public TileEntityReplicatorSC() {
        super(Tier.XV);
    }

    @Override
    public boolean isEnergySink() {
        return true;
    }

    @Override
    public int demandedEnergy() {
        return powerOn ? super.demandedEnergy() : 0;
    }

    @Override
    public int receiveEnergy(ForgeDirection from, int voltage, int amount, boolean simulate) {
        return powerOn ? super.receiveEnergy(from, voltage, amount, simulate) : 0;
    }

    @Override
    public boolean acceptsAnyVoltage() {
        return upgradeCount(UpgradeType.UNIVERSAL_TRANSFORMER) > 0;
    }

    @Override
    public Tier inputTier() {
        if (upgradeCount(UpgradeType.UNIVERSAL_TRANSFORMER) > 0) {
            return Tier.max();
        }
        Tier[] tiers = Tier.values();
        return tiers[Math.min(tiers.length - 1, getTier().ordinal() + upgradeCount(UpgradeType.TRANSFORMER))];
    }

    @Override
    public void setPowerOn(boolean on) {
        super.setPowerOn(on);
        syncVisual();
    }

    @Override
    public int getMaxEnergyStored() {
        return BASE_BUFFER + upgradeCount(UpgradeType.ENERGY_STORAGE) * ENERGY_UPGRADE_BONUS;
    }

    // ------------------------------------------------------------------
    // Upgrades / math helpers
    // ------------------------------------------------------------------

    public int upgradeCount(UpgradeType type) {
        if (type == null) {
            return 0;
        }
        int total = 0;
        int ordinal = type.ordinal();
        for (int i = FIRST_UPGRADE; i < FIRST_UPGRADE + UPGRADE_SLOTS && i < SLOTS; i++) {
            ItemStack s = slots[i];
            if (s != null && s.getItem() instanceof ItemUpgradeSC && s.getItemDamage() == ordinal) {
                total += s.stackSize;
            }
        }
        if (type == UpgradeType.OVERCLOCKER && total > MAX_OVERCLOCKERS) {
            total = MAX_OVERCLOCKERS;
        }
        return total;
    }

    public int effectiveTicks(int baseTicks) {
        int oc = upgradeCount(UpgradeType.OVERCLOCKER);
        return Math.max(4, (int) Math.round(baseTicks * Math.pow(0.75D, oc)));
    }

    public long effectiveEu(long baseEu) {
        int oc = upgradeCount(UpgradeType.OVERCLOCKER);
        return (long) Math.ceil(baseEu * Math.pow(1.05D, oc));
    }

    // ------------------------------------------------------------------
    // Tick logic
    // ------------------------------------------------------------------

    @Override
    public void updateEntity() {
        super.updateEntity();
        if (worldObj == null || worldObj.isRemote) {
            return;
        }

        if (switchedOn()) {
            feedFromBattery(slots[SLOT_BATTERY]);
        }
        drainCell();

        if (scanning) {
            if (!scanStillValid()) {
                cancelScan();
                syncVisual();
            } else {
                if (powerOn && redstoneAllows()) {
                    long need = scanEuNeed > 0L ? scanEuNeed : effectiveEu(SCAN_EU);
                    long targetPaid = need * (long) (scanProgress + 1) / Math.max(1, scanTotal);
                    int stepEu = (int) Math.max(0L, Math.min(Integer.MAX_VALUE, targetPaid - scanEuPaid));
                    if (getEnergyStored() >= stepEu) {
                        removeEnergy(stepEu);
                        scanEuPaid += stepEu;
                        scanProgress++;
                        com.sc.util.SoundsSC.loop(this, SOUND_SCAN);
                    }
                }
                if (scanTotal > 0 && scanProgress >= scanTotal) {
                    finishScan();
                }
            }
        } else if (powerOn && redstoneAllows()) {
            if (repCommitted) {
                ReplicatorCatalogSC.Cost cost = ReplicatorCatalogSC.costOfKey(repKey);
                ItemStack out = repStack != null ? repStack : ReplicatorCatalogSC.stackFromKey(repKey);
                if (cost == null || out == null) {
                    cancelReplication();
                    syncVisual();
                } else if (canOutput(out)) {
                    long targetPaid = repEuNeed * (long) (repProgress + 1) / Math.max(1, repTotal);
                    int stepEu = (int) Math.max(0L, Math.min(Integer.MAX_VALUE, targetPaid - repEuPaid));
                    if (getEnergyStored() >= stepEu) {
                        removeEnergy(stepEu);
                        repEuPaid += stepEu;
                        repProgress++;
                        com.sc.util.SoundsSC.loop(this, SOUND_REPLICATE);
                    }
                    if (repTotal > 0 && repProgress >= repTotal) {
                        insertOutput(out);
                        com.sc.util.SoundsSC.play(worldObj, xCoord + 0.5, yCoord + 0.5, zCoord + 0.5,
                                "machine.done", 0.50F, 1.0F);
                        repCommitted = false;
                        repProgress = 0;
                        repEuPaid = 0;
                        repEuNeed = 0L;
                        repTotal = 0;
                        repKey = "";
                        repStack = null;
                        if (runMode == MODE_SINGLE) {
                            runMode = MODE_STOP;
                        }
                        syncVisual();
                    }
                }
            } else if (runMode != MODE_STOP && selectedKey != null && selectedKey.length() > 0
                    && patterns.contains(selectedKey)) {
                ReplicatorCatalogSC.Cost cost = ReplicatorCatalogSC.costOfKey(selectedKey);
                ItemStack out = ReplicatorCatalogSC.stackFromKey(selectedKey);
                if (cost != null && out != null && canOutput(out) && tank.getFluidAmount() >= cost.matterMb) {
                    ItemStack single = out.copy();
                    single.stackSize = 1;
                    if (canOutput(single)) {
                        tank.drain(cost.matterMb, true);
                        repCommitted = true;
                        repKey = selectedKey;
                        repStack = single;
                        repProgress = 0;
                        repTotal = effectiveTicks(cost.ticks);
                        repEuPaid = 0L;
                        repEuNeed = effectiveEu(cost.eu);
                        syncVisual();
                    }
                }
            }
        }

        recalcState();

        if (state != lastSyncState || !activeKey.equals(lastSyncKey)) {
            lastSyncState = state;
            lastSyncKey = activeKey;
            syncTicks = 0;
            syncVisual();
        } else if (state != STATE_IDLE) {
            syncTicks++;
            if (syncTicks >= 10) {
                syncTicks = 0;
                syncVisual();
            }
        } else {
            syncTicks = 0;
        }
    }

    private void recalcState() {
        int newState = STATE_IDLE;
        String newKey = "";
        if (scanning) {
            newState = STATE_SCAN;
            newKey = scanKey;
        } else if (repCommitted) {
            newState = STATE_REPLICATE;
            newKey = repKey;
        }
        state = newState;
        activeKey = newKey == null ? "" : newKey;
    }

    private boolean scanStillValid() {
        if (patterns.size() >= MAX_PATTERNS) {
            return false;
        }
        ItemStack in = slots[SLOT_SCAN];
        if (in == null) {
            return false;
        }
        String key = ReplicatorCatalogSC.key(in);
        if (key == null || key.length() == 0) {
            return false;
        }
        return key.equals(scanKey);
    }

    private void cancelScan() {
        scanning = false;
        scanProgress = 0;
        scanEuPaid = 0L;
        scanEuNeed = 0L;
        scanTotal = 0;
        scanKey = "";
    }

    private void finishScan() {
        ItemStack in = slots[SLOT_SCAN];
        if (in != null) {
            decrStackSize(SLOT_SCAN, 1);
        }
        if (scanKey != null && scanKey.length() > 0 && !patterns.contains(scanKey) && patterns.size() < MAX_PATTERNS) {
            patterns.add(scanKey);
        }
        if (scanKey != null) {
            selectedKey = scanKey;
        }
        scanning = false;
        scanProgress = 0;
        scanEuPaid = 0L;
        scanEuNeed = 0L;
        scanTotal = 0;
        scanKey = "";
        com.sc.util.SoundsSC.play(worldObj, xCoord + 0.5, yCoord + 0.5, zCoord + 0.5,
                "machine.done", 0.50F, 1.20F);
        syncVisual();
    }

    private void cancelReplication() {
        repCommitted = false;
        repProgress = 0;
        repEuPaid = 0L;
        repEuNeed = 0L;
        repTotal = 0;
        repKey = "";
        repStack = null;
    }

    // ------------------------------------------------------------------
    // Fluid containers
    // ------------------------------------------------------------------

    private static boolean isMatter(Fluid fluid) {
        if (fluid == null) {
            return false;
        }
        Fluid matter = ModFluids.singularMatter;
        if (matter == null) {
            return false;
        }
        if (fluid == matter) {
            return true;
        }
        String a = fluid.getName();
        String b = matter.getName();
        return a != null && b != null && a.equals(b);
    }

    private void drainCell() {
        ItemStack cell = slots[SLOT_CELL_IN];
        if (cell == null) {
            return;
        }
        int space = tank.getCapacity() - tank.getFluidAmount();
        if (space <= 0) {
            return;
        }

        if (cell.getItem() instanceof IFluidContainerItem) {
            IFluidContainerItem fci = (IFluidContainerItem) cell.getItem();
            FluidStack held = fci.getFluid(cell);
            if (held == null || held.amount <= 0 || !isMatter(held.getFluid())) {
                return;
            }
            int want = Math.min(space, held.amount);
            FluidStack drained = fci.drain(cell, want, true);
            if (drained == null || drained.amount <= 0) {
                return;
            }
            tank.fill(drained, true);
            FluidStack remaining = fci.getFluid(cell);
            if (remaining == null || remaining.amount <= 0) {
                if (cell.stackSize <= 1) {
                    if (cellOutFits(cell)) {
                        ItemStack moved = cell.copy();
                        slots[SLOT_CELL_IN] = null;
                        moveToCellOut(moved);
                        markDirty();
                    }
                } else {
                    ItemStack one = cell.copy();
                    one.stackSize = 1;
                    if (cellOutFits(one)) {
                        decrStackSize(SLOT_CELL_IN, 1);
                        moveToCellOut(one);
                        markDirty();
                    }
                }
            }
            return;
        }

        FluidStack liquid = FluidContainerRegistry.getFluidForFilledItem(cell);
        if (liquid == null || liquid.amount <= 0 || !isMatter(liquid.getFluid())) {
            return;
        }
        if (tank.fill(liquid, false) < liquid.amount) {
            return;
        }
        ItemStack one = cell.copy();
        one.stackSize = 1;
        ItemStack empty = FluidContainerRegistry.drainFluidContainer(one);
        if (empty == null) {
            return;
        }
        if (!cellOutFits(empty)) {
            return;
        }
        tank.fill(liquid, true);
        decrStackSize(SLOT_CELL_IN, 1);
        moveToCellOut(empty);
        markDirty();
    }

    private boolean cellOutFits(ItemStack st) {
        if (st == null) {
            return false;
        }
        ItemStack cur = slots[SLOT_CELL_OUT];
        if (cur == null) {
            return true;
        }
        if (!cur.isItemEqual(st)) {
            return false;
        }
        int limit = Math.min(cur.getMaxStackSize(), st.getMaxStackSize());
        return cur.stackSize + st.stackSize <= limit;
    }

    private void moveToCellOut(ItemStack st) {
        if (st == null) {
            return;
        }
        ItemStack cur = slots[SLOT_CELL_OUT];
        if (cur == null) {
            slots[SLOT_CELL_OUT] = st.copy();
            return;
        }
        cur.stackSize += st.stackSize;
    }

    // ------------------------------------------------------------------
    // Output helpers
    // ------------------------------------------------------------------

    private boolean canOutput(ItemStack out) {
        if (out == null) {
            return false;
        }
        ItemStack cur = slots[SLOT_OUTPUT];
        if (cur == null) {
            return true;
        }
        if (!cur.isItemEqual(out)) {
            return false;
        }
        int limit = Math.min(cur.getMaxStackSize(), out.getMaxStackSize());
        return cur.stackSize + out.stackSize <= limit;
    }

    private boolean insertOutput(ItemStack out) {
        if (out == null || !canOutput(out)) {
            return false;
        }
        ItemStack cur = slots[SLOT_OUTPUT];
        if (cur == null) {
            slots[SLOT_OUTPUT] = out.copy();
            markDirty();
            return true;
        }
        cur.stackSize += out.stackSize;
        markDirty();
        return true;
    }

    // ------------------------------------------------------------------
    // Control API
    // ------------------------------------------------------------------

    public ForgeDirection getFacing() {
        return facing;
    }

    public void setFacing(ForgeDirection dir) {
        if (dir == null) {
            return;
        }
        facing = dir;
        syncVisual();
    }

    public FluidTank getTank() {
        return tank;
    }

    public int getMatterAmount() {
        return tank.getFluidAmount();
    }

    public void setMatterClient(int amountMb) {
        setTankAmount(amountMb);
    }

    public int getTankCapacity() {
        int ext = Math.min(UpgradeType.MAX_TANK_UPGRADES, upgradeCount(UpgradeType.TANK_EXTENSION));
        return TANK_CAPACITY + ext * UpgradeType.TANK_PER_UPGRADE;
    }

    private void updateTankCapacity() {
        int cap = getTankCapacity();
        tank.setCapacity(cap);
        if (tank.getFluidAmount() > cap) {
            setTankAmount(cap);
        }
    }

    private void setTankAmount(int amountMb) {
        int mb = amountMb;
        if (mb < 0) {
            mb = 0;
        }
        int cap = tank.getCapacity();
        if (mb > cap) {
            mb = cap;
        }
        if (mb <= 0) {
            tank.setFluid(null);
            return;
        }
        FluidStack cur = tank.getFluid();
        if (cur != null && isMatter(cur.getFluid())) {
            cur.amount = mb;
            tank.setFluid(cur);
            return;
        }
        if (ModFluids.singularMatter == null) {
            return;
        }
        tank.setFluid(new FluidStack(ModFluids.singularMatter, mb));
    }

    public List<String> getPatterns() {
        return patterns;
    }

    public String getSelectedKey() {
        return selectedKey == null ? "" : selectedKey;
    }

    public void setSelectedKey(String key) {
        String k = key == null ? "" : key;
        if (k.length() > 0 && !patterns.contains(k)) {
            k = "";
        }
        selectedKey = k;
        syncVisual();
    }

    public int getRunMode() {
        return runMode;
    }

    public void setRunMode(int mode) {
        int m = mode;
        if (m < MODE_STOP || m > MODE_LOOP) {
            m = MODE_STOP;
        }
        runMode = m;
        syncVisual();
    }

    public void deletePattern(String key) {
        if (key == null) {
            return;
        }
        if (!patterns.remove(key)) {
            return;
        }
        if (key.equals(selectedKey)) {
            selectedKey = "";
        }
        if (scanning && key.equals(scanKey)) {
            cancelScan();
        }
        if (repCommitted && key.equals(repKey)) {
            cancelReplication();
        }
        syncVisual();
    }

    public void syncChip() {
        ItemStack chip = slots[SLOT_CHIP];
        if (chip == null || !(chip.getItem() instanceof ItemReplicatorChipSC)) {
            return;
        }
        ItemReplicatorChipSC.merge(patterns, chip);
        markDirty();
        syncVisual();
    }

    public boolean canStartScan() {
        if (scanning || repCommitted) {
            return false;
        }
        if (patterns.size() >= MAX_PATTERNS) {
            return false;
        }
        ItemStack in = slots[SLOT_SCAN];
        if (in == null) {
            return false;
        }
        if (!ReplicatorCatalogSC.canScan(in)) {
            return false;
        }
        String key = ReplicatorCatalogSC.key(in);
        return key != null && key.length() > 0;
    }

    public boolean startScan() {
        if (worldObj != null && worldObj.isRemote) {
            return false;
        }
        if (!canStartScan()) {
            return false;
        }
        ItemStack in = slots[SLOT_SCAN];
        String key = ReplicatorCatalogSC.key(in);
        if (key == null || key.length() == 0) {
            return false;
        }
        if (patterns.contains(key)) {
            return false;
        }
        scanKey = key;
        scanTotal = effectiveTicks(SCAN_TICKS);
        scanProgress = 0;
        scanEuPaid = 0L;
        scanEuNeed = effectiveEu(SCAN_EU);
        scanning = true;
        syncVisual();
        return true;
    }

    /** True while scanning a sample or replicating an item (AE2 Pattern Interface busy guard). */
    public boolean isBusy() {
        return scanning || repCommitted;
    }

    /** True when the replicator can immediately start replicating the given pattern key. */
    public boolean canAcceptPattern(String key) {
        if (key == null || key.length() == 0 || isBusy() || !patterns.contains(key)) {
            return false;
        }
        ReplicatorCatalogSC.Cost c = ReplicatorCatalogSC.costOfKey(key);
        ItemStack out = ReplicatorCatalogSC.stackFromKey(key);
        return c != null && out != null && canOutput(out) && tank.getFluidAmount() >= c.matterMb;
    }

    public int getState() {
        return state;
    }

    public String getActiveKey() {
        return activeKey == null ? "" : activeKey;
    }

    public int getProgressPct() {
        int pct = 0;
        if (state == STATE_SCAN) {
            pct = scanTotal > 0 ? (int) ((long) scanProgress * 100L / (long) scanTotal) : 0;
        } else if (state == STATE_REPLICATE) {
            pct = repTotal > 0 ? (int) ((long) repProgress * 100L / (long) repTotal) : 0;
        }
        if (pct < 0) {
            pct = 0;
        }
        if (pct > 100) {
            pct = 100;
        }
        return pct;
    }

    public boolean isScanning() {
        return scanning || state == STATE_SCAN;
    }

    public int getScanProgress() {
        return scanProgress;
    }

    public int getScanTotal() {
        return scanTotal;
    }

    public int getRepProgress() {
        return repProgress;
    }

    public int getRepTotal() {
        return repTotal;
    }

    public void setProgressClient(int scanProg, int scanTot, int repProg, int repTot, int mode, int newState) {
        scanProgress = scanProg < 0 ? 0 : scanProg;
        scanTotal = scanTot < 0 ? 0 : scanTot;
        repProgress = repProg < 0 ? 0 : repProg;
        repTotal = repTot < 0 ? 0 : repTot;
        runMode = (mode < MODE_STOP || mode > MODE_LOOP) ? MODE_STOP : mode;
        state = newState;
    }

    // ------------------------------------------------------------------
    // Item save / restore
    // ------------------------------------------------------------------

    public NBTTagCompound writeToItem() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("Energy", getEnergyStored());
        tag.setInteger("TankAmount", tank.getFluidAmount());
        writePatterns(tag);
        tag.setString("Selected", getSelectedKey());
        tag.setInteger("RunMode", runMode);
        writeUpgrades(tag);
        NBTTagCompound common = new NBTTagCompound();
        writeCommonItem(common);
        tag.setTag("commonItem", common);
        savedToItem = true;
        savedToItemTick = worldObj != null ? worldObj.getTotalWorldTime() : Long.MIN_VALUE;
        return tag;
    }

    public void readFromItem(NBTTagCompound tag) {
        if (tag == null) {
            return;
        }
        if (tag.hasKey("commonItem")) {
            readCommonItem(tag.getCompoundTag("commonItem"));
        }
        for (int i = FIRST_UPGRADE; i < SLOTS; i++) {
            slots[i] = null;
        }
        readUpgrades(tag);
        updateTankCapacity();
        if (worldObj != null && !worldObj.isRemote) {
            refreshEnergyNet();
        }
        if (tag.hasKey("Energy")) {
            int target = tag.getInteger("Energy");
            int cur = getEnergyStored();
            if (target > cur) {
                addEnergy(target - cur);
            } else if (target < cur) {
                removeEnergy(cur - target);
            }
        }
        if (tag.hasKey("TankAmount")) {
            updateTankCapacity();
        setTankAmount(tag.getInteger("TankAmount"));
        if (worldObj != null && !worldObj.isRemote) {
            refreshEnergyNet();
        }
        }
        patterns.clear();
        readPatterns(tag);
        String sel = tag.hasKey("Selected") ? tag.getString("Selected") : "";
        selectedKey = (sel != null && patterns.contains(sel)) ? sel : "";
        if (tag.hasKey("RunMode")) {
            setRunMode(tag.getInteger("RunMode"));
        }
        savedToItem = false;
        markDirty();
    }

    public List<ItemStack> takeLooseContents() {
        List<ItemStack> out = new ArrayList<ItemStack>();
        for (int i = SLOT_SCAN; i <= SLOT_BATTERY && i < SLOTS; i++) {
            if (slots[i] != null) {
                out.add(slots[i]);
                slots[i] = null;
            }
        }
        boolean keptInItem = savedToItem && (worldObj == null || savedToItemTick == worldObj.getTotalWorldTime());
        if (!keptInItem) {
            for (int i = FIRST_UPGRADE; i < SLOTS; i++) {
                if (slots[i] != null) {
                    out.add(slots[i]);
                    slots[i] = null;
                }
            }
        }
        savedToItem = false;
        savedToItemTick = Long.MIN_VALUE;
        scanning = false;
        repCommitted = false;
        scanProgress = 0;
        scanEuPaid = 0L;
        scanEuNeed = 0L;
        scanTotal = 0;
        scanKey = "";
        repProgress = 0;
        repEuPaid = 0L;
        repEuNeed = 0L;
        repTotal = 0;
        repKey = "";
        repStack = null;
        markDirty();
        return out;
    }

    // ------------------------------------------------------------------
    // Sync
    // ------------------------------------------------------------------

    public void syncVisual() {
        if (worldObj != null && !worldObj.isRemote) {
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
            markDirty();
        }
    }

    public void writeDescriptionTag(NBTTagCompound tag) {
        tag.setInteger("PowerFlags", powerFlags());
        tag.setInteger("Facing", facing == null ? 2 : facing.ordinal());
        tag.setInteger("Energy", getEnergyStored());
        tag.setInteger("TankAmount", tank.getFluidAmount());
        tag.setInteger("RunMode", runMode);
        tag.setInteger("State", state);
        tag.setString("ActiveKey", getActiveKey());
        tag.setString("Selected", getSelectedKey());
        tag.setInteger("ScanProgress", scanProgress);
        tag.setInteger("ScanTotal", scanTotal);
        tag.setInteger("RepProgress", repProgress);
        tag.setInteger("RepTotal", repTotal);
        writePatterns(tag);
        writeUpgrades(tag);
    }

    public void readDescriptionTag(NBTTagCompound tag) {
        if (tag == null) {
            return;
        }
        if (tag.hasKey("PowerFlags")) {
            setPowerFlagsClient(tag.getInteger("PowerFlags"));
        }
        if (tag.hasKey("Facing")) {
            int f = tag.getInteger("Facing");
            if (f < 0 || f >= ForgeDirection.values().length) {
                f = 2;
            }
            facing = ForgeDirection.getOrientation(f);
        }
        for (int i = FIRST_UPGRADE; i < SLOTS; i++) {
            slots[i] = null;
        }
        readUpgrades(tag);
        updateTankCapacity();
        if (worldObj != null && !worldObj.isRemote) {
            refreshEnergyNet();
        }
        if (tag.hasKey("Energy")) {
            setEnergyStoredClient(tag.getInteger("Energy"));
        }
        if (tag.hasKey("TankAmount")) {
            updateTankCapacity();
        setTankAmount(tag.getInteger("TankAmount"));
        if (worldObj != null && !worldObj.isRemote) {
            refreshEnergyNet();
        }
        }
        setProgressClient(tag.getInteger("ScanProgress"), tag.getInteger("ScanTotal"),
                tag.getInteger("RepProgress"), tag.getInteger("RepTotal"),
                tag.getInteger("RunMode"), tag.getInteger("State"));
        String act = tag.hasKey("ActiveKey") ? tag.getString("ActiveKey") : "";
        activeKey = act == null ? "" : act;
        patterns.clear();
        readPatterns(tag);
        String sel = tag.hasKey("Selected") ? tag.getString("Selected") : "";
        selectedKey = sel == null ? "" : sel;
    }

    @Override
    public Packet getDescriptionPacket() {
        NBTTagCompound tag = new NBTTagCompound();
        writeDescriptionTag(tag);
        return new S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 1, tag);
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity pkt) {
        if (pkt == null) {
            return;
        }
        NBTTagCompound tag = pkt.func_148857_g();
        if (tag == null) {
            return;
        }
        readDescriptionTag(tag);
        if (worldObj != null) {
            worldObj.markBlockRangeForRenderUpdate(xCoord, yCoord, zCoord, xCoord, yCoord, zCoord);
        }
    }

    // ------------------------------------------------------------------
    // NBT helpers
    // ------------------------------------------------------------------

    private void writePatterns(NBTTagCompound tag) {
        NBTTagList list = new NBTTagList();
        for (int i = 0; i < patterns.size(); i++) {
            String key = patterns.get(i);
            if (key == null || key.length() == 0) {
                continue;
            }
            NBTTagCompound entry = new NBTTagCompound();
            entry.setString("Key", key);
            list.appendTag(entry);
        }
        tag.setTag("Patterns", list);
    }

    private void readPatterns(NBTTagCompound tag) {
        if (!tag.hasKey("Patterns")) {
            return;
        }
        NBTTagList list = tag.getTagList("Patterns", 10);
        if (list == null) {
            return;
        }
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound entry = list.getCompoundTagAt(i);
            if (entry == null) {
                continue;
            }
            String key = entry.getString("Key");
            if (key == null || key.length() == 0) {
                continue;
            }
            if (patterns.contains(key)) {
                continue;
            }
            if (patterns.size() >= MAX_PATTERNS) {
                break;
            }
            patterns.add(key);
        }
    }

    private void writeUpgrades(NBTTagCompound tag) {
        NBTTagList list = new NBTTagList();
        for (int i = FIRST_UPGRADE; i < SLOTS; i++) {
            ItemStack s = slots[i];
            if (s == null) {
                continue;
            }
            NBTTagCompound entry = new NBTTagCompound();
            entry.setByte("Slot", (byte) i);
            s.writeToNBT(entry);
            list.appendTag(entry);
        }
        tag.setTag("Upgrades", list);
    }

    private void readUpgrades(NBTTagCompound tag) {
        if (!tag.hasKey("Upgrades")) {
            return;
        }
        NBTTagList list = tag.getTagList("Upgrades", 10);
        if (list == null) {
            return;
        }
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound entry = list.getCompoundTagAt(i);
            if (entry == null) {
                continue;
            }
            int slot = entry.getByte("Slot") & 255;
            if (slot < FIRST_UPGRADE || slot >= SLOTS) {
                continue;
            }
            slots[slot] = ItemStack.loadItemStackFromNBT(entry);
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setInteger("Facing", facing == null ? 2 : facing.ordinal());

        NBTTagList items = new NBTTagList();
        for (int i = 0; i < SLOTS; i++) {
            ItemStack s = slots[i];
            if (s == null) {
                continue;
            }
            NBTTagCompound entry = new NBTTagCompound();
            entry.setByte("Slot", (byte) i);
            s.writeToNBT(entry);
            items.appendTag(entry);
        }
        tag.setTag("Items", items);

        tag.setInteger("TankAmount", tank.getFluidAmount());
        writePatterns(tag);
        tag.setString("Selected", getSelectedKey());
        tag.setInteger("RunMode", runMode);

        tag.setBoolean("Scanning", scanning);
        tag.setString("ScanKey", scanKey == null ? "" : scanKey);
        tag.setInteger("ScanProgress", scanProgress);
        tag.setInteger("ScanTotal", scanTotal);
        tag.setLong("ScanEuPaid", scanEuPaid);
        tag.setLong("ScanEuNeed", scanEuNeed);

        tag.setBoolean("RepCommitted", repCommitted);
        tag.setString("RepKey", repKey == null ? "" : repKey);
        tag.setInteger("RepProgress", repProgress);
        tag.setInteger("RepTotal", repTotal);
        tag.setLong("RepEuPaid", repEuPaid);
        tag.setLong("RepEuNeed", repEuNeed);
        if (repStack != null) {
            NBTTagCompound rs = new NBTTagCompound();
            repStack.writeToNBT(rs);
            tag.setTag("RepStack", rs);
        }

        NBTTagCompound common = new NBTTagCompound();
        writeCommonItem(common);
        tag.setTag("Common", common);
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);

        if (tag.hasKey("Common")) {
            readCommonItem(tag.getCompoundTag("Common"));
        }

        if (tag.hasKey("Facing")) {
            int f = tag.getInteger("Facing");
            if (f < 0 || f >= ForgeDirection.values().length) {
                f = 2;
            }
            facing = ForgeDirection.getOrientation(f);
        }

        for (int i = 0; i < SLOTS; i++) {
            slots[i] = null;
        }
        NBTTagList items = tag.getTagList("Items", 10);
        if (items != null) {
            for (int i = 0; i < items.tagCount(); i++) {
                NBTTagCompound entry = items.getCompoundTagAt(i);
                if (entry == null) {
                    continue;
                }
                int slot = entry.getByte("Slot") & 255;
                if (slot < 0 || slot >= SLOTS) {
                    continue;
                }
                slots[slot] = ItemStack.loadItemStackFromNBT(entry);
            }
        }

        updateTankCapacity();
        setTankAmount(tag.getInteger("TankAmount"));
        if (worldObj != null && !worldObj.isRemote) {
            refreshEnergyNet();
        }

        patterns.clear();
        readPatterns(tag);
        String sel = tag.hasKey("Selected") ? tag.getString("Selected") : "";
        selectedKey = (sel == null) ? "" : sel;
        runMode = tag.getInteger("RunMode");
        if (runMode < MODE_STOP || runMode > MODE_LOOP) {
            runMode = MODE_STOP;
        }

        scanning = tag.getBoolean("Scanning");
        scanKey = tag.hasKey("ScanKey") ? tag.getString("ScanKey") : "";
        if (scanKey == null) {
            scanKey = "";
        }
        scanProgress = tag.getInteger("ScanProgress");
        scanTotal = tag.getInteger("ScanTotal");
        scanEuPaid = tag.getLong("ScanEuPaid");
        scanEuNeed = tag.hasKey("ScanEuNeed") ? tag.getLong("ScanEuNeed") : (scanning ? effectiveEu(SCAN_EU) : 0L);

        repCommitted = tag.getBoolean("RepCommitted");
        repKey = tag.hasKey("RepKey") ? tag.getString("RepKey") : "";
        if (repKey == null) {
            repKey = "";
        }
        repProgress = tag.getInteger("RepProgress");
        repTotal = tag.getInteger("RepTotal");
        repEuPaid = tag.getLong("RepEuPaid");
        repEuNeed = tag.getLong("RepEuNeed");
        repStack = tag.hasKey("RepStack") ? ItemStack.loadItemStackFromNBT(tag.getCompoundTag("RepStack")) : null;

        recalcState();
        savedToItem = false;
    }

    // ------------------------------------------------------------------
    // ISidedInventory
    // ------------------------------------------------------------------

    @Override
    public int[] getAccessibleSlotsFromSide(int side) {
        return ACCESSIBLE_SLOTS;
    }

    @Override
    public boolean canInsertItem(int slot, ItemStack stack, int side) {
        if (stack == null) {
            return false;
        }
        if (slot == SLOT_CELL_IN) {
            return isMatterContainer(stack);
        }
        return false;
    }

    private static boolean isMatterContainer(ItemStack stack) {
        if (stack == null) {
            return false;
        }
        if (stack.getItem() instanceof IFluidContainerItem) {
            FluidStack fs = ((IFluidContainerItem) stack.getItem()).getFluid(stack);
            return fs != null && fs.amount > 0 && isMatter(fs.getFluid());
        }
        FluidStack fs = FluidContainerRegistry.getFluidForFilledItem(stack);
        return fs != null && fs.amount > 0 && isMatter(fs.getFluid());
    }

    @Override
    public boolean canExtractItem(int slot, ItemStack stack, int side) {
        return slot == SLOT_OUTPUT || slot == SLOT_CELL_OUT;
    }

    @Override
    public int getSizeInventory() {
        return SLOTS;
    }

    @Override
    public ItemStack getStackInSlot(int index) {
        if (index < 0 || index >= SLOTS) {
            return null;
        }
        return slots[index];
    }

    @Override
    public ItemStack decrStackSize(int index, int count) {
        if (index < 0 || index >= SLOTS) {
            return null;
        }
        ItemStack st = slots[index];
        if (st == null) {
            return null;
        }
        if (st.stackSize <= count) {
            slots[index] = null;
            markDirty();
            if (index >= FIRST_UPGRADE) {
                updateTankCapacity();
                if (worldObj != null && !worldObj.isRemote) {
                    refreshEnergyNet();
                    syncVisual();
                }
            }
            return st;
        }
        ItemStack split = st.splitStack(count);
        markDirty();
        if (index >= FIRST_UPGRADE) {
            updateTankCapacity();
            if (worldObj != null && !worldObj.isRemote) {
                refreshEnergyNet();
                syncVisual();
            }
        }
        return split;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int index) {
        if (index < 0 || index >= SLOTS) {
            return null;
        }
        ItemStack st = slots[index];
        slots[index] = null;
        markDirty();
        if (index >= FIRST_UPGRADE) {
            updateTankCapacity();
            if (worldObj != null && !worldObj.isRemote) {
                refreshEnergyNet();
                syncVisual();
            }
        }
        return st;
    }

    @Override
    public void setInventorySlotContents(int index, ItemStack stack) {
        if (index < 0 || index >= SLOTS) {
            return;
        }
        slots[index] = stack;
        if (stack != null && stack.stackSize > getInventoryStackLimit()) {
            stack.stackSize = getInventoryStackLimit();
        }
        markDirty();
        if (index >= FIRST_UPGRADE) {
            updateTankCapacity();
            if (worldObj != null && !worldObj.isRemote) {
                refreshEnergyNet();
                syncVisual();
            }
        }
    }

    @Override
    public String getInventoryName() {
        return "container.replicator";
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
        if (worldObj == null || player == null) {
            return false;
        }
        if (worldObj.getTileEntity(xCoord, yCoord, zCoord) != this) {
            return false;
        }
        return player.getDistanceSq(xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D) <= 64.0D;
    }

    @Override
    public void openInventory() {
    }

    @Override
    public void closeInventory() {
    }

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack stack) {
        if (stack == null) {
            return false;
        }
        if (slot == SLOT_SCAN) {
            return ReplicatorCatalogSC.canScan(stack);
        }
        if (slot == SLOT_OUTPUT) {
            return false;
        }
        if (slot == SLOT_CELL_IN) {
            return isMatterContainer(stack);
        }
        if (slot == SLOT_CELL_OUT) {
            return false;
        }
        if (slot == SLOT_CHIP) {
            return stack.getItem() instanceof ItemReplicatorChipSC;
        }
        if (slot == SLOT_BATTERY) {
            return BatteryFeedSC.accepts(stack);
        }
        if (slot >= FIRST_UPGRADE && slot < FIRST_UPGRADE + UPGRADE_SLOTS) {
            if (!(stack.getItem() instanceof ItemUpgradeSC)) {
                return false;
            }
            int dmg = stack.getItemDamage();
            return dmg == UpgradeType.OVERCLOCKER.ordinal()
                    || dmg == UpgradeType.ENERGY_STORAGE.ordinal()
                    || dmg == UpgradeType.TRANSFORMER.ordinal()
                    || dmg == UpgradeType.UNIVERSAL_TRANSFORMER.ordinal()
                    || dmg == UpgradeType.TANK_EXTENSION.ordinal();
        }
        return false;
    }

    // ------------------------------------------------------------------
    // IFluidHandler
    // ------------------------------------------------------------------

    @Override
    public int fill(ForgeDirection from, FluidStack resource, boolean doFill) {
        if (resource == null || !isMatter(resource.getFluid())) {
            return 0;
        }
        return tank.fill(resource, doFill);
    }

    @Override
    public FluidStack drain(ForgeDirection from, FluidStack resource, boolean doDrain) {
        if (resource == null || !isMatter(resource.getFluid())) {
            return null;
        }
        return tank.drain(resource.amount, doDrain);
    }

    @Override
    public FluidStack drain(ForgeDirection from, int maxDrain, boolean doDrain) {
        return tank.drain(maxDrain, doDrain);
    }

    @Override
    public boolean canFill(ForgeDirection from, Fluid fluid) {
        return isMatter(fluid);
    }

    @Override
    public boolean canDrain(ForgeDirection from, Fluid fluid) {
        return isMatter(fluid);
    }

    @Override
    public FluidTankInfo[] getTankInfo(ForgeDirection from) {
        return new FluidTankInfo[] { tank.getInfo() };
    }
}
