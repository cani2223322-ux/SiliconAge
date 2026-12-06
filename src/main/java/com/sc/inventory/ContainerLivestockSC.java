package com.sc.inventory;

import com.sc.tileentity.TileEntityLivestockSC;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

/** The Livestock Controller's screen (GuiBigSC's layout): feed, shears, output, the module row, the player's inventory, the numbers synced. */
public class ContainerLivestockSC extends Container {

    /** BTN_MODE + mode; BTN_OFFSET + axis * 2 (+1: plus). */
    public static final int BTN_POWER = 10, BTN_REDSTONE = 11, BTN_MODE = 20, BTN_LIMIT_DOWN = 30, BTN_LIMIT_UP = 31,
            BTN_OFFSET = 40, BTN_CENTRE = 50, BTN_SHOW = 51, BTN_FATTEN = 32, BTN_LITTER_DOWN = 33, BTN_LITTER_UP = 34;
    /** Item coordinates: the feed 3 x 2, the shears under it, the output 3 x 3. */
    public static final int FEED_X = 14, FEED_Y = 57, SHEARS_X = 14, SHEARS_Y = 96, OUT_X = 76, OUT_Y = 57;
    /** Where the shears slot hides while the mode isn't sheep. */
    public static final int HIDDEN = -2000;

    private final TileEntityLivestockSC te;
    /** energy, power flags, settings, screen flags. */
    private final IntSyncSC sync = new IntSyncSC(4);

    public ContainerLivestockSC(InventoryPlayer playerInv, TileEntityLivestockSC te) {
        this.te = te;
        for (int i = 0; i < TileEntityLivestockSC.FEED_SLOTS; i++) {
            addSlotToContainer(new SlotValid(te, TileEntityLivestockSC.FIRST_FEED + i, FEED_X + (i % 3) * 18, FEED_Y + (i / 3) * 18));
        }
        addSlotToContainer(new SlotValid(te, TileEntityLivestockSC.SHEARS_SLOT, SHEARS_X, SHEARS_Y));
        for (int i = 0; i < TileEntityLivestockSC.OUT_SLOTS; i++) {
            addSlotToContainer(new SlotValid(te, TileEntityLivestockSC.FIRST_OUT + i, OUT_X + (i % 3) * 18, OUT_Y + (i / 3) * 18));
        }
        for (int i = 0; i < TileEntityLivestockSC.UPGRADE_SLOTS; i++) {
            addSlotToContainer(new SlotValid(te, TileEntityLivestockSC.FIRST_UPGRADE_SLOT + i, GuiBigSC.UPG_X + i * 18, GuiBigSC.UPG_Y));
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

    /** A slot that takes what the controller's isItemValidForSlot takes (the output: nothing). */
    public static class SlotValid extends Slot {
        public SlotValid(IInventory inv, int index, int x, int y) {
            super(inv, index, x, y);
        }

        @Override
        public boolean isItemValid(ItemStack stack) {
            return inventory.isItemValidForSlot(getSlotIndex(), stack);
        }

        @Override
        public int getSlotStackLimit() {
            return getSlotIndex() == TileEntityLivestockSC.SHEARS_SLOT ? 1 : super.getSlotStackLimit();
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
        if (id >= BTN_MODE && id < BTN_MODE + TileEntityLivestockSC.MODES) {
            te.setMode(id - BTN_MODE);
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
            case BTN_LIMIT_DOWN: te.changeLimit(-1); return true;
            case BTN_LIMIT_UP: te.changeLimit(1); return true;
            case BTN_FATTEN: te.toggleFatten(); return true;
            case BTN_LITTER_DOWN: te.changeLitter(-1); return true;
            case BTN_LITTER_UP: te.changeLitter(1); return true;
            case BTN_CENTRE: te.centre(); return true;
            case BTN_SHOW: te.toggleShow(player); return true;
            default: return false;
        }
    }

    @Override
    public void detectAndSendChanges() {
        super.detectAndSendChanges();
        sync.send(this, crafters, new int[]{te.getEnergyStored(), te.powerFlags(), te.settingsFlags(), te.screenFlags()});
    }

    @Override
    public void updateProgressBar(int property, int half) {
        int id = sync.receive(property, half);
        switch (id) {
            case 0: te.setEnergyStoredClient(sync.value(0)); break;
            case 1: te.setPowerFlagsClient(sync.value(1)); break;
            case 2: te.setSettingsClient(sync.value(2)); break;
            case 3: te.setScreenClient(sync.value(3)); break;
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
        int own = TileEntityLivestockSC.ALL_SLOTS, end = own + 36, hotbar = own + 27;
        if (index < own) {
            if (!mergeItemStack(original, own, end, true)) {
                return null;
            }
        } else if (TileEntityLivestockSC.isFeed(original)
                && SlotMergeSC.mergeValid(inventorySlots, original, TileEntityLivestockSC.FIRST_FEED, TileEntityLivestockSC.FEED_SLOTS)) {
            // feed: into the feed slots
        } else if (TileEntityLivestockSC.isShears(original) && !((Slot) inventorySlots.get(TileEntityLivestockSC.SHEARS_SLOT)).getHasStack()) {
            ((Slot) inventorySlots.get(TileEntityLivestockSC.SHEARS_SLOT)).putStack(original.splitStack(1));
        } else if (TileEntityLivestockSC.acceptsModule(original)
                && SlotMergeSC.mergeValid(inventorySlots, original, TileEntityLivestockSC.FIRST_UPGRADE_SLOT, own)) {
            // a module: into the module row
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
