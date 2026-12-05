package com.sc.debug;

import java.util.List;

import com.sc.init.ModBlocks;
import com.sc.tileentity.TileEntityLivestockSC;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.passive.EntityAnimal;
import net.minecraft.entity.passive.EntityChicken;
import net.minecraft.entity.passive.EntityCow;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.entity.passive.EntitySheep;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;

/**
 * The Livestock Controller in a world (2026-12-05, -Dsc.worldtest=true or -Dsc.worldtest.farm=true; the Overworld, X 7200.., Y 150, grass
 * pens fenced in the air): sheep sheared and bred up to the limit; cows slaughtered down to the limit - a name-tagged one spared, no
 * experience, the meat and leather in the output and pushed into the chest beside it; chickens bred, their eggs picked up; the count in
 * the zone (the screen's «В зоне») right for animals inside and outside a moved zone.
 */
public class WorldTestLivestockSC {

    private static final int X = 7200, Y = 150, Z = 0, STEP = 30;
    private int ticks;
    private TileEntityLivestockSC sheep, cows, chickens;
    private EntityCow named;
    private final WorldTestChunksSC chunks = new WorldTestChunksSC();

    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) {
            return;
        }
        World w = DimensionManager.getWorld(0);
        if (w == null) {
            return;
        }
        ticks++;
        if (ticks == 20) {
            chunks.hold(w, X - 12, Z - 12, X + 4 * STEP + 12, Z + 12);   // loaded (with a kept world's animals) before the set-up
        }
        if (ticks == 50) {
            // a world kept from an earlier run: its animals, drops and orbs go first
            AxisAlignedBB all = AxisAlignedBB.getBoundingBox(X - 12, Y - 4, Z - 12, X + 4 * STEP + 12, Y + 12, Z + 12);
            for (Object o : w.getEntitiesWithinAABB(EntityAnimal.class, all)) {
                ((net.minecraft.entity.Entity) o).setDead();
            }
            for (Object o : w.getEntitiesWithinAABB(EntityItem.class, all)) {
                ((net.minecraft.entity.Entity) o).setDead();
            }
            for (Object o : w.getEntitiesWithinAABB(EntityXPOrb.class, all)) {
                ((net.minecraft.entity.Entity) o).setDead();
            }
            count(w);
            sheep = pen(w, X, TileEntityLivestockSC.MODE_SHEEP, 6);
            sheep.setInventorySlotContents(0, new ItemStack(Items.wheat, 16));
            sheep.setInventorySlotContents(TileEntityLivestockSC.SHEARS_SLOT, new ItemStack(Items.shears));
            for (int k = 0; k < 4; k++) {
                animal(w, new EntitySheep(w), X - 2 + k, Z + 2);
            }
            cows = pen(w, X + STEP, TileEntityLivestockSC.MODE_COWS, 4);
            w.setBlock(X + STEP, Y, Z - 1, Blocks.chest, 0, 3);          // the chest beside it, north
            for (int k = 0; k < 8; k++) {
                EntityCow c = new EntityCow(w);
                if (k == 0) {
                    c.setCustomNameTag("Burenka");
                    named = c;
                }
                animal(w, c, X + STEP - 3 + k % 4, Z + 1 + k / 4 * 2);
            }
            chickens = pen(w, X + 2 * STEP, TileEntityLivestockSC.MODE_CHICKENS, 4);
            chickens.setInventorySlotContents(0, new ItemStack(Items.wheat_seeds, 16));
            chickens.setInventorySlotContents(1, new ItemStack(Items.wheat, 16));     // not chickens' feed: stays
            for (int k = 0; k < 2; k++) {
                animal(w, new EntityChicken(w), X + 2 * STEP - 1 + k * 2, Z + 2);
            }
            for (int k = 0; k < 3; k++) {
                w.spawnEntityInWorld(new EntityItem(w, X + 2 * STEP + 2.5, Y + 0.2, Z - 2.5, new ItemStack(Items.egg)));
            }
        }
        if (ticks > 50 && ticks < 1300) {
            for (TileEntityLivestockSC t : new TileEntityLivestockSC[]{sheep, cows, chickens}) {
                if (t != null) {
                    t.setEnergyStoredClient(t.getMaxEnergyStored());
                }
            }
        }
        if (ticks == 1250) {
            check(w);
        }
    }

    /** A controller at (x, Y, Z) facing north in a fenced 9 x 9 pen (fence on the zone's edge), the mode, the limit. */
    private static TileEntityLivestockSC pen(World w, int x, int mode, int limit) {
        for (int dx = -6; dx <= 6; dx++) {
            for (int dz = -6; dz <= 6; dz++) {
                for (int y = Y; y < Y + 5; y++) {
                    w.setBlockToAir(x + dx, y, Z + dz);
                }
                w.setBlock(x + dx, Y - 1, Z + dz, Blocks.grass, 0, 2);
                if (Math.abs(dx) == 4 || Math.abs(dz) == 4) {
                    if (Math.abs(dx) <= 4 && Math.abs(dz) <= 4) {
                        w.setBlock(x + dx, Y, Z + dz, Blocks.fence, 0, 2);
                    }
                }
            }
        }
        w.setBlock(x, Y, Z, ModBlocks.livestock, 0, 3);
        TileEntityLivestockSC t = (TileEntityLivestockSC) w.getTileEntity(x, Y, Z);
        t.setMode(mode);
        t.changeLimit(limit - t.getLimit());
        t.setPowerOn(true);
        return t;
    }

    private static void animal(World w, EntityAnimal a, double x, double z) {
        a.setLocationAndAngles(x + 0.5, Y, z + 0.5, 0F, 0F);
        w.spawnEntityInWorld(a);
    }

    /** The count in the zone: pigs inside a zone moved 2 east are counted, one outside it isn't, nor a cow. */
    private void count(World w) {
        int x = X + 3 * STEP;
        TileEntityLivestockSC t = pen(w, x, TileEntityLivestockSC.MODE_PIGS, 10);
        t.changeOffset(0, 2);                                              // the zone: x-2 .. x+6
        int[] in = {-2, 0, 3, 6};
        for (int dx : in) {
            animal(w, new EntityPig(w), x + dx, Z + 3);
        }
        animal(w, new EntityPig(w), x - 4, Z - 3);                         // outside (west of x-2)
        animal(w, new EntityCow(w), x + 1, Z + 1);                         // not a pig
        int n = t.herd().size();
        int[] z = t.zone();
        boolean ok = n == in.length && z[0] == x - 2 && z[3] == x + 6;
        System.out.println("[SC-WORLDTEST] " + (ok ? "PASS" : "FAIL") + " livestock count: " + n + " pigs counted of " + in.length
                + " inside, zone x " + z[0] + ".." + z[3]);
    }

    @SuppressWarnings("unchecked")
    private void check(World w) {
        // sheep: sheared, bred, not over the limit
        int wool = outCount(sheep, Item.WOOL), herdS = sheep.herd().size();
        boolean okS = sheep.doneSheared >= 4 && wool >= 4 && sheep.doneBred >= 1 && herdS > 4 && herdS <= 6
                && sheep.getStackInSlot(TileEntityLivestockSC.SHEARS_SLOT) != null
                && sheep.getStackInSlot(TileEntityLivestockSC.SHEARS_SLOT).getItemDamage() >= 4;
        System.out.println("[SC-WORLDTEST] " + (okS ? "PASS" : "FAIL") + " livestock sheep: sheared " + sheep.doneSheared + ", wool out "
                + wool + ", pairs fed " + sheep.doneBred + ", herd " + herdS + " (limit 6), wheat left " + feedLeft(sheep));
        // cows: down to the limit, the named one alive, no experience, the drops in the output / the chest
        List<EntityXPOrb> orbs = w.getEntitiesWithinAABB(EntityXPOrb.class, cows.zoneBox().expand(3, 3, 3));
        net.minecraft.inventory.IInventory chest = (net.minecraft.inventory.IInventory) w.getTileEntity(X + STEP, Y, Z - 1);
        int beef = outCount(cows, Item.BEEF) + invCount(chest, Items.beef), herdC = cows.herd().size();
        boolean okC = cows.doneSlaughtered == 4 && herdC == 4 && named.isEntityAlive() && orbs.isEmpty() && beef >= 4
                && invCount(chest, Items.beef) + invCount(chest, Items.leather) > 0;
        System.out.println("[SC-WORLDTEST] " + (okC ? "PASS" : "FAIL") + " livestock cows: slaughtered " + cows.doneSlaughtered + ", herd "
                + herdC + " (limit 4), named alive " + named.isEntityAlive() + ", xp orbs " + orbs.size() + ", beef " + beef + " (chest "
                + invCount(chest, Items.beef) + " beef, " + invCount(chest, Items.leather) + " leather)");
        // chickens: eggs picked up, bred on seeds (the wheat left alone)
        int herdH = chickens.herd().size();
        boolean okH = chickens.doneEggs >= 3 && outCount(chickens, Item.EGG) >= 3 && chickens.doneBred >= 1 && herdH > 2
                && chickens.getStackInSlot(1) != null && chickens.getStackInSlot(1).stackSize == 16;
        System.out.println("[SC-WORLDTEST] " + (okH ? "PASS" : "FAIL") + " livestock chickens: eggs " + chickens.doneEggs + ", pairs fed "
                + chickens.doneBred + ", herd " + herdH + ", wheat untouched " + (chickens.getStackInSlot(1) != null
                ? chickens.getStackInSlot(1).stackSize : 0));
        System.out.println("[SC-WORLDTEST] LIVESTOCK DONE");
    }

    private enum Item {
        WOOL, BEEF, EGG;

        boolean is(ItemStack s) {
            return s != null && (this == WOOL ? s.getItem() == net.minecraft.item.Item.getItemFromBlock(Blocks.wool)
                    : this == BEEF ? s.getItem() == Items.beef : s.getItem() == Items.egg);
        }
    }

    private static int outCount(TileEntityLivestockSC t, Item what) {
        int n = 0;
        for (int i = TileEntityLivestockSC.FIRST_OUT; i < TileEntityLivestockSC.FIRST_OUT + TileEntityLivestockSC.OUT_SLOTS; i++) {
            n += what.is(t.getStackInSlot(i)) ? t.getStackInSlot(i).stackSize : 0;
        }
        return n;
    }

    private static int invCount(net.minecraft.inventory.IInventory inv, net.minecraft.item.Item item) {
        int n = 0;
        for (int i = 0; inv != null && i < inv.getSizeInventory(); i++) {
            ItemStack s = inv.getStackInSlot(i);
            n += s != null && s.getItem() == item ? s.stackSize : 0;
        }
        return n;
    }

    private static int feedLeft(TileEntityLivestockSC t) {
        int n = 0;
        for (int i = 0; i < TileEntityLivestockSC.FEED_SLOTS; i++) {
            n += t.getStackInSlot(i) != null ? t.getStackInSlot(i).stackSize : 0;
        }
        return n;
    }
}
