package com.sc.inventory;

import com.sc.tileentity.TileEntityTreeFarmSC;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

/** The Tree Farm's screen (GuiBigSC's layout, as the Autofarm's): saplings, fertiliser, output, the module row, the inventory, the numbers synced. */
public class ContainerTreeFarmSC extends Container {

    /** BTN_MODE + mode; BTN_TREE + kind; BTN_SHARE + kind * 2 (+1: plus); BTN_OFFSET + axis * 2 (+1: plus). */
    public static final int BTN_POWER = 10, BTN_REDSTONE = 11, BTN_MODE = 20, BTN_TREE = 30, BTN_SHARE = 40, BTN_OFFSET = 60,
            BTN_CENTRE = 70, BTN_SHOW = 71;
    /** Item coordinates: the saplings 3 x 2, the fertiliser 2 under them, the output 3 x 3. */
    public static final int SEED_X = 14, SEED_Y = 57, FERT_X = 14, FERT_Y = 96, OUT_X = 76, OUT_Y = 57;

    private final TileEntityTreeFarmSC te;
    /** energy, power flags, settings, shares, offsets, screen flags. */
    private final IntSyncSC sync = new IntSyncSC(6);

    public ContainerTreeFarmSC(InventoryPlayer playerInv, TileEntityTreeFarmSC te) {
        this.te = te;
        for (int i = 0; i < TileEntityTreeFarmSC.SAPLING_SLOTS; i++) {
            addSlotToContainer(new SlotValid(te, TileEntityTreeFarmSC.FIRST_SAPLING + i, SEED_X + (i % 3) * 18, SEED_Y + (i / 3) * 18));
        }
        for (int i = 0; i < TileEntityTreeFarmSC.FERT_SLOTS; i++) {
            addSlotToContainer(new SlotValid(te, TileEntityTreeFarmSC.FIRST_FERT + i, FERT_X + i * 18, FERT_Y));
        }
        for (int i = 0; i < TileEntityTreeFarmSC.OUT_SLOTS; i++) {
            addSlotToContainer(new SlotValid(te, TileEntityTreeFarmSC.FIRST_OUT + i, OUT_X + (i % 3) * 18, OUT_Y + (i / 3) * 18));
        }
        for (int i = 0; i < TileEntityTreeFarmSC.UPGRADE_SLOTS; i++) {
            addSlotToContainer(new SlotValid(te, TileEntityTreeFarmSC.FIRST_UPGRADE_SLOT + i, GuiBigSC.UPG_X + i * 18, GuiBigSC.UPG_Y));
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlotToContainer(new Slot(playerInv, col + row * 9 + 9, GuiBigSC.INV_X + col * 18, GuiBigSC.INV_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlotToContainer(new Slot(playerInv, col, GuiBigSC.INV_X + col * 18, GuiBigSC.HOTBAR_Y));
        }
    }

    /** A slot that takes what the farm's isItemValidForSlot takes (the output: nothing). */
    static class SlotValid extends Slot {
        SlotValid(net.minecraft.inventory.IInventory inv, int index, int x, int y) {
            super(inv, index, x, y);
        }

        @Override
        public boolean isItemValid(ItemStack stack) {
            return inventory.isItemValidForSlot(getSlotIndex(), stack);
        }
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return te.isUseableByPlayer(player);
    }

    @Override
    public boolean enchantItem(EntityPlayer player, int id) {
        if (!canInteractWith(player)) {
            return false;
        }
        if (id >= BTN_MODE && id < BTN_MODE + TileEntityTreeFarmSC.MODES) {
            te.setMode(id - BTN_MODE);
            return true;
        }
        if (id >= BTN_TREE && id < BTN_TREE + TileEntityTreeFarmSC.TREES) {
            te.treeButton(id - BTN_TREE);
            return true;
        }
        if (id >= BTN_SHARE && id < BTN_SHARE + TileEntityTreeFarmSC.TREES * 2) {
            te.changeShare((id - BTN_SHARE) / 2, (id - BTN_SHARE) % 2 == 0 ? -1 : 1);
            return true;
        }
        if (id >= BTN_OFFSET && id < BTN_OFFSET + 6) {
            te.changeOffset((id - BTN_OFFSET) / 2, (id - BTN_OFFSET) % 2 == 0 ? -1 : 1);
            return true;
        }
        switch (id) {
            case BTN_POWER:
                te.setPowerOn(!te.isPowerOn());
                com.sc.util.SoundsSC.powerClick(te, te.isPowerOn());
                return true;
            case BTN_REDSTONE: te.setRedstoneMode((te.getRedstoneMode() + 1) % 3); return true;
            case BTN_CENTRE: te.centre(); return true;
            case BTN_SHOW: te.toggleShow(player); return true;
            default: return false;
        }
    }

    @Override
    public void detectAndSendChanges() {
        super.detectAndSendChanges();
        sync.send(this, crafters, new int[]{te.getEnergyStored(), te.powerFlags(), te.settingsFlags(), te.sharesFlags(), te.offsetFlags(),
                te.screenFlags()});
    }

    @Override
    public void updateProgressBar(int property, int half) {
        int id = sync.receive(property, half);
        switch (id) {
            case 0: te.setEnergyStoredClient(sync.value(0)); break;
            case 1: te.setPowerFlagsClient(sync.value(1)); break;
            case 2: te.setSettingsClient(sync.value(2)); break;
            case 3: te.setSharesClient(sync.value(3)); break;
            case 4: te.setOffsetsClient(sync.value(4)); break;
            case 5: te.setScreenClient(sync.value(5)); break;
            default: break;
        }
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        Slot slot = (Slot) inventorySlots.get(index);
        if (slot == null || !slot.getHasStack()) {
            return null;
        }
        ItemStack original = slot.getStack();
        ItemStack result = original.copy();
        int own = TileEntityTreeFarmSC.ALL_SLOTS, end = own + 36, hotbar = own + 27;
        if (index < own) {
            if (!mergeItemStack(original, own, end, true)) {
                return null;
            }
        } else if (TileEntityTreeFarmSC.isSapling(original)
                && SlotMergeSC.mergeValid(inventorySlots, original, TileEntityTreeFarmSC.FIRST_SAPLING, TileEntityTreeFarmSC.SAPLING_SLOTS)) {
            // saplings: into the sapling slots
        } else if (TileEntityTreeFarmSC.isFertiliser(original)
                && SlotMergeSC.mergeValid(inventorySlots, original, TileEntityTreeFarmSC.FIRST_FERT, TileEntityTreeFarmSC.FIRST_FERT + TileEntityTreeFarmSC.FERT_SLOTS)) {
            // fertiliser
        } else if (TileEntityTreeFarmSC.acceptsModule(original)
                && SlotMergeSC.mergeValid(inventorySlots, original, TileEntityTreeFarmSC.FIRST_UPGRADE_SLOT, own)) {
            // a module
        } else if (!mergeItemStack(original, index < hotbar ? hotbar : own, index < hotbar ? end : hotbar, false)) {
            return null;
        }
        if (original.stackSize == 0) {
            slot.putStack(null);
        } else {
            slot.onSlotChanged();
        }
        return result;
    }

    @Override
    public ItemStack slotClick(int slotId, int button, int mode, EntityPlayer player) {
        if (SlotMergeSC.refuseHotbarSwap(this, slotId, button, mode, player)) {
            return null;
        }
        return super.slotClick(slotId, button, mode, player);
    }
}
