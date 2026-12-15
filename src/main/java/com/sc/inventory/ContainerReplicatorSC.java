package com.sc.inventory;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.ICrafting;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

import com.sc.handler.ReplicatorNetSC;
import com.sc.tileentity.TileEntityReplicatorSC;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Container for the Replicator (SiliconAge).
 *
 * Syncs machine state to the client through 10 short progress-bar channels:
 *   0 = energy hi, 1 = energy lo, 2 = power flags, 3 = matter hi, 4 = matter lo,
 *   5 = scan progress, 6 = scan total, 7 = replication progress, 8 = replication total,
 *   9 = runMode | (state << 4)
 */
public class ContainerReplicatorSC extends Container {

    public static final int CH_ENERGY_HI = 0;
    public static final int CH_ENERGY_LO = 1;
    public static final int CH_POWER_FLAGS = 2;
    public static final int CH_MATTER_HI = 3;
    public static final int CH_MATTER_LO = 4;
    public static final int CH_SCAN_PROG = 5;
    public static final int CH_SCAN_TOTAL = 6;
    public static final int CH_REP_PROG = 7;
    public static final int CH_REP_TOTAL = 8;
    public static final int CH_RUN_STATE = 9;

    private static final int CHANNEL_COUNT = 10;

    private final TileEntityReplicatorSC te;

    /** Last value sent on every channel (server side). Initialised to -1 so the first tick syncs everything. */
    private final int[] lastSent = new int[CHANNEL_COUNT];

    /* Client side reconstruction state. */
    private int clientEnergyHi;
    private int clientEnergyLo;
    private int clientMatterHi;
    private int clientMatterLo;
    private int clientPowerFlags;
    private int clientScanProg;
    private int clientScanTot;
    private int clientRepProg;
    private int clientRepTot;
    private int clientRunMode;
    private int clientState;

    public ContainerReplicatorSC(InventoryPlayer inv, final TileEntityReplicatorSC te) {
        this.te = te;

        for (int i = 0; i < CHANNEL_COUNT; i++) {
            this.lastSent[i] = -1;
        }

        /* ---- Machine slots (indices 0 .. 8, matching TileEntityReplicatorSC) ---- */

        /* 0: scan slot */
        this.addSlotToContainer(new Slot(this.te, TileEntityReplicatorSC.SLOT_SCAN, 118, 41) {
            @Override
            public boolean isItemValid(ItemStack stack) {
                return te.isItemValidForSlot(TileEntityReplicatorSC.SLOT_SCAN, stack);
            }
        });

        /* 1: output slot (output only) */
        this.addSlotToContainer(new Slot(this.te, TileEntityReplicatorSC.SLOT_OUTPUT, 208, 78) {
            @Override
            public boolean isItemValid(ItemStack stack) {
                return false;
            }
        });

        /* 2: cell input */
        this.addSlotToContainer(new Slot(this.te, TileEntityReplicatorSC.SLOT_CELL_IN, 239, 121) {
            @Override
            public boolean isItemValid(ItemStack stack) {
                return te.isItemValidForSlot(TileEntityReplicatorSC.SLOT_CELL_IN, stack);
            }
        });

        /* 3: cell output (output only) */
        this.addSlotToContainer(new Slot(this.te, TileEntityReplicatorSC.SLOT_CELL_OUT, 239, 142) {
            @Override
            public boolean isItemValid(ItemStack stack) {
                return false;
            }
        });

        /* 4: chip slot */
        this.addSlotToContainer(new Slot(this.te, TileEntityReplicatorSC.SLOT_CHIP, 13, 143) {
            @Override
            public boolean isItemValid(ItemStack stack) {
                return te.isItemValidForSlot(TileEntityReplicatorSC.SLOT_CHIP, stack);
            }

            @Override
            public int getSlotStackLimit() {
                return 1;
            }
        });

        /* 5: battery slot */
        this.addSlotToContainer(new SlotBatterySC(this.te, TileEntityReplicatorSC.SLOT_BATTERY,
                SlotBatterySC.itemX(264), SlotBatterySC.itemY(33 + 82)));

        /* 6..8: upgrade slots */
        for (int i = 0; i < TileEntityReplicatorSC.UPGRADE_SLOTS; i++) {
            final int slotIdx = TileEntityReplicatorSC.FIRST_UPGRADE + i;
            this.addSlotToContainer(new Slot(this.te, slotIdx, 118 + i * 20, 121) {
                @Override
                public boolean isItemValid(ItemStack stack) {
                    return te.isItemValidForSlot(slotIdx, stack);
                }
            });
        }

        /* ---- Player inventory (indices 9 .. 44) ---- */

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlotToContainer(new Slot(inv, 9 + col + row * 9, 67 + col * 18, 175 + row * 18));
            }
        }

        for (int col = 0; col < 9; col++) {
            this.addSlotToContainer(new Slot(inv, col, 67 + col * 18, 233));
        }
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return this.te.isUseableByPlayer(player);
    }

    /* ------------------------------------------------------------------ */
    /* Server -> Client sync                                              */
    /* ------------------------------------------------------------------ */

    private static int clamp16(int value) {
        if (value < 0) {
            return 0;
        }
        if (value > 0xFFFF) {
            return 0xFFFF;
        }
        return value;
    }

    private int[] collectChannelValues() {
        int[] values = new int[CHANNEL_COUNT];

        int energy = this.te.getEnergyStored();
        values[CH_ENERGY_HI] = (energy >>> 16) & 0xFFFF;
        values[CH_ENERGY_LO] = energy & 0xFFFF;

        values[CH_POWER_FLAGS] = this.te.powerFlags() & 0xFFFF;

        int matter = this.te.getMatterAmount();
        values[CH_MATTER_HI] = (matter >>> 16) & 0xFFFF;
        values[CH_MATTER_LO] = matter & 0xFFFF;

        values[CH_SCAN_PROG] = clamp16(this.te.getScanProgress());
        values[CH_SCAN_TOTAL] = clamp16(this.te.getScanTotal());
        values[CH_REP_PROG] = clamp16(this.te.getRepProgress());
        values[CH_REP_TOTAL] = clamp16(this.te.getRepTotal());

        values[CH_RUN_STATE] = (this.te.getRunMode() & 0x0F) | ((this.te.getState() & 0x0FFF) << 4);

        return values;
    }

    @Override
    public void detectAndSendChanges() {
        super.detectAndSendChanges();

        if (this.te == null) {
            return;
        }

        int[] values = this.collectChannelValues();

        for (int i = 0; i < this.crafters.size(); i++) {
            ICrafting crafter = (ICrafting) this.crafters.get(i);
            for (int c = 0; c < CHANNEL_COUNT; c++) {
                if (this.lastSent[c] != values[c]) {
                    crafter.sendProgressBarUpdate(this, c, values[c]);
                }
            }
        }

        System.arraycopy(values, 0, this.lastSent, 0, CHANNEL_COUNT);
    }

    @Override
    public void addCraftingToCrafters(ICrafting crafter) {
        super.addCraftingToCrafters(crafter);

        if (this.te == null || crafter == null) {
            return;
        }

        int[] values = this.collectChannelValues();
        for (int c = 0; c < CHANNEL_COUNT; c++) {
            crafter.sendProgressBarUpdate(this, c, values[c]);
        }
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void updateProgressBar(int id, int val) {
        int v = val & 0xFFFF;

        switch (id) {
            case CH_ENERGY_HI:
                this.clientEnergyHi = v;
                if (this.te != null) {
                    this.te.setEnergyStoredClient((this.clientEnergyHi << 16) | this.clientEnergyLo);
                }
                break;

            case CH_ENERGY_LO:
                this.clientEnergyLo = v;
                if (this.te != null) {
                    this.te.setEnergyStoredClient((this.clientEnergyHi << 16) | this.clientEnergyLo);
                }
                break;

            case CH_POWER_FLAGS:
                this.clientPowerFlags = v;
                if (this.te != null) {
                    this.te.setPowerFlagsClient(this.clientPowerFlags);
                }
                break;

            case CH_MATTER_HI:
                this.clientMatterHi = v;
                if (this.te != null) {
                    this.te.setMatterClient((this.clientMatterHi << 16) | this.clientMatterLo);
                }
                break;

            case CH_MATTER_LO:
                this.clientMatterLo = v;
                if (this.te != null) {
                    this.te.setMatterClient((this.clientMatterHi << 16) | this.clientMatterLo);
                }
                break;

            case CH_SCAN_PROG:
                this.clientScanProg = v;
                this.pushClientProgress();
                break;

            case CH_SCAN_TOTAL:
                this.clientScanTot = v;
                this.pushClientProgress();
                break;

            case CH_REP_PROG:
                this.clientRepProg = v;
                this.pushClientProgress();
                break;

            case CH_REP_TOTAL:
                this.clientRepTot = v;
                this.pushClientProgress();
                break;

            case CH_RUN_STATE:
                this.clientRunMode = v & 0x0F;
                this.clientState = (v >>> 4) & 0x0FFF;
                this.pushClientProgress();
                break;

            default:
                break;
        }
    }

    @SideOnly(Side.CLIENT)
    private void pushClientProgress() {
        if (this.te != null) {
            this.te.setProgressClient(this.clientScanProg, this.clientScanTot,
                    this.clientRepProg, this.clientRepTot,
                    this.clientRunMode, this.clientState);
        }
    }

    /* ------------------------------------------------------------------ */
    /* Client -> Server actions (called from the network handler)         */
    /* ------------------------------------------------------------------ */

    public void handleAction(int action, int arg, String str) {
        if (this.te == null) {
            return;
        }

        switch (action) {
            case ReplicatorNetSC.ACT_POWER:
                this.te.setPowerOn(!this.te.isPowerOn());
                com.sc.util.SoundsSC.powerClick(this.te, this.te.isPowerOn());
                break;

            case ReplicatorNetSC.ACT_REDSTONE:
                this.te.setRedstoneMode((this.te.getRedstoneMode() + 1) % 3);
                break;

            case ReplicatorNetSC.ACT_BATTERY:
                this.te.cycleBatteryMode();
                break;

            case ReplicatorNetSC.ACT_SCAN:
                this.te.startScan();
                break;

            case ReplicatorNetSC.ACT_MODE:
                this.te.setRunMode(arg);
                break;

            case ReplicatorNetSC.ACT_SELECT:
                this.te.setSelectedKey(str);
                break;

            case ReplicatorNetSC.ACT_DELETE:
                this.te.deletePattern(str);
                break;

            case ReplicatorNetSC.ACT_CHIP_SYNC:
                this.te.syncChip();
                break;

            default:
                return;
        }

        this.te.markDirty();
        this.te.syncVisual();
    }

    /* ------------------------------------------------------------------ */
    /* Shift-click transfer                                               */
    /* ------------------------------------------------------------------ */

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        ItemStack result = null;
        Slot slot = (Slot) this.inventorySlots.get(index);

        if (slot != null && slot.getHasStack()) {
            ItemStack stack = slot.getStack();
            result = stack.copy();

            if (index < TileEntityReplicatorSC.SLOTS) {
                /* Machine -> player inventory (fill hotbar first). */
                if (!this.mergeItemStack(stack, TileEntityReplicatorSC.SLOTS, this.inventorySlots.size(), true)) {
                    return null;
                }
            } else {
                /* Player inventory -> machine; if nothing accepts it, shuffle between hotbar and main inventory. */
                if (!this.mergeIntoMachine(stack)) {
                    if (index < 36) {
                        if (!this.mergeItemStack(stack, 36, 45, false)) {
                            return null;
                        }
                    } else {
                        if (!this.mergeItemStack(stack, TileEntityReplicatorSC.SLOTS, 36, false)) {
                            return null;
                        }
                    }
                }
            }

            if (stack.stackSize == 0) {
                slot.putStack((ItemStack) null);
            } else {
                slot.onSlotChanged();
            }

            if (stack.stackSize == result.stackSize) {
                return null;
            }

            slot.onPickupFromSlot(player, stack);
        }

        return result;
    }

    /**
     * Tries to push a stack into the machine, in the order chip -> battery -> upgrades -> cell input -> scan.
     * Output slots (SLOT_OUTPUT, SLOT_CELL_OUT) are never targeted.
     */
    private boolean mergeIntoMachine(ItemStack stack) {
        boolean moved = false;

        /* Chip */
        if (this.te.isItemValidForSlot(TileEntityReplicatorSC.SLOT_CHIP, stack)) {
            moved |= this.mergeItemStack(stack, TileEntityReplicatorSC.SLOT_CHIP,
                    TileEntityReplicatorSC.SLOT_CHIP + 1, false);
            if (stack.stackSize <= 0) {
                return true;
            }
        }

        /* Battery */
        if (this.te.isItemValidForSlot(TileEntityReplicatorSC.SLOT_BATTERY, stack)) {
            moved |= this.mergeItemStack(stack, TileEntityReplicatorSC.SLOT_BATTERY,
                    TileEntityReplicatorSC.SLOT_BATTERY + 1, false);
            if (stack.stackSize <= 0) {
                return true;
            }
        }

        /* Upgrades */
        if (this.te.isItemValidForSlot(TileEntityReplicatorSC.FIRST_UPGRADE, stack)) {
            moved |= this.mergeItemStack(stack, TileEntityReplicatorSC.FIRST_UPGRADE,
                    TileEntityReplicatorSC.FIRST_UPGRADE + TileEntityReplicatorSC.UPGRADE_SLOTS, false);
            if (stack.stackSize <= 0) {
                return true;
            }
        }

        /* Cell input */
        if (this.te.isItemValidForSlot(TileEntityReplicatorSC.SLOT_CELL_IN, stack)) {
            moved |= this.mergeItemStack(stack, TileEntityReplicatorSC.SLOT_CELL_IN,
                    TileEntityReplicatorSC.SLOT_CELL_IN + 1, false);
            if (stack.stackSize <= 0) {
                return true;
            }
        }

        /* Scan slot */
        if (this.te.isItemValidForSlot(TileEntityReplicatorSC.SLOT_SCAN, stack)) {
            moved |= this.mergeItemStack(stack, TileEntityReplicatorSC.SLOT_SCAN,
                    TileEntityReplicatorSC.SLOT_SCAN + 1, false);
        }

        return moved;
    }
}
