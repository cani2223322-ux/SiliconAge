package com.sc.debug;

import com.sc.energy.Tier;
import com.sc.init.ModBlocks;
import com.sc.init.ModItems;
import com.sc.item.ItemEntangledCrystalSC;
import com.sc.tileentity.TileEntityWirelessSC;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;

/**
 * A live check of wireless energy in a running world (-Dsc.worldtest=true, dedicated test server):
 * a linked HV transmitter / receiver in the Overworld, a quantum pair Overworld -> Nether; after
 * a few seconds the receiving ends must hold energy. The blocks are removed afterwards.
 */
public class WorldTestWirelessSC {

    private int ticks;
    private TileEntityWirelessSC tx, rx, qa, qb;

    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) {
            return;
        }
        ticks++;
        World over = DimensionManager.getWorld(0), nether = DimensionManager.getWorld(-1);
        if (over == null || nether == null) {
            return;
        }
        if (ticks == 40) {
            tx = place(over, ModBlocks.wirelessTx, Tier.HV.ordinal(), 8, 200, 8);
            rx = place(over, ModBlocks.wirelessRx, Tier.HV.ordinal(), 48, 200, 8);
            qa = place(over, ModBlocks.quantumTranslator, 0, 8, 202, 8);
            qb = place(nether, ModBlocks.quantumTranslator, 0, 8, 100, 8);
            if (tx == null || rx == null || qa == null || qb == null) {
                System.out.println("[SC-WORLDTEST] FAIL could not place the blocks");
                return;
            }
            TileEntityWirelessSC.link(tx, rx);
            tx.setEnergyStoredClient(tx.getMaxEnergyStored());
            qa.setEnergyStoredClient(qa.getMaxEnergyStored());
            qa.setInventorySlotContents(TileEntityWirelessSC.SLOT_CRYSTAL, ItemEntangledCrystalSC.half(ModItems.entangledCrystal, 777L, 1));
            qb.setInventorySlotContents(TileEntityWirelessSC.SLOT_CRYSTAL, ItemEntangledCrystalSC.half(ModItems.entangledCrystal, 777L, 2));
            qb.toggleRole();                                   // the Nether end takes
            placeRtg(over);
            placeSmelters(over);
        }
        if (ticks == 160 && tx != null) {
            boolean a = rx.getEnergyStored() > 0 && tx.getLossPct() == 2
                    && (tx.getStatus() == TileEntityWirelessSC.ST_OK || tx.getStatus() == TileEntityWirelessSC.ST_IDLE);
            boolean d = qb.getEnergyStored() > 0
                    && (qa.getStatus() == TileEntityWirelessSC.ST_OK || qa.getStatus() == TileEntityWirelessSC.ST_NO_ENERGY);
            System.out.println("[SC-WORLDTEST] " + (a ? "PASS" : "FAIL") + " wireless A: receiver " + rx.getEnergyStored()
                    + " EU, status tx " + tx.getStatus() + " rx " + rx.getStatus() + ", loss " + tx.getLossPct() + "%");
            System.out.println("[SC-WORLDTEST] " + (d ? "PASS" : "FAIL") + " quantum Overworld -> Nether: nether end " + qb.getEnergyStored()
                    + " EU, status " + qa.getStatus() + " / " + qb.getStatus());
            wrenchTest(over);
            metalRecipeTest();
            radiationTest(over);
            smelterTest(over);
            DimensionManager.getWorld(0).setBlockToAir(8, 200, 8);
            DimensionManager.getWorld(0).setBlockToAir(48, 200, 8);
            DimensionManager.getWorld(0).setBlockToAir(8, 202, 8);
            DimensionManager.getWorld(-1).setBlockToAir(8, 100, 8);
            System.out.println("[SC-WORLDTEST] DONE");
        }
    }

    private static com.sc.tileentity.TileEntityMachineSC smelter(World w, com.sc.machine.MachineType type, int x) {
        w.setBlockToAir(x, 200, 40);
        w.setBlock(x, 200, 40, com.sc.block.BlockMachineSC.blockFor(type), com.sc.block.BlockMachineSC.metaFor(type), 3);
        net.minecraft.tileentity.TileEntity te = w.getTileEntity(x, 200, 40);
        if (!(te instanceof com.sc.tileentity.TileEntityMachineSC)) {
            return null;
        }
        com.sc.tileentity.TileEntityMachineSC m = (com.sc.tileentity.TileEntityMachineSC) te;
        m.setEnergyStoredClient(m.getMaxEnergyStored());
        return m;
    }

    /** An electric furnace with sand, an induction furnace with iron ore and sand, at (20 / 22, 200, 40). */
    private static void placeSmelters(World w) {
        com.sc.tileentity.TileEntityMachineSC e = smelter(w, com.sc.machine.MachineType.ELECTRIC_FURNACE, 20);
        com.sc.tileentity.TileEntityMachineSC ind = smelter(w, com.sc.machine.MachineType.INDUCTION_FURNACE, 22);
        if (e != null) {
            e.setInventorySlotContents(0, new net.minecraft.item.ItemStack(net.minecraft.init.Blocks.sand, 4));
        }
        if (ind != null) {
            ind.setInventorySlotContents(0, new net.minecraft.item.ItemStack(net.minecraft.init.Blocks.iron_ore, 4));
            ind.setInventorySlotContents(1, new net.minecraft.item.ItemStack(net.minecraft.init.Blocks.sand, 4));
        }
    }

    /** 120 ticks later: glass and some experience in the electric furnace; the induction one smelted both and warmed up. */
    private static void smelterTest(World w) {
        net.minecraft.tileentity.TileEntity a = w.getTileEntity(20, 200, 40), b = w.getTileEntity(22, 200, 40);
        if (!(a instanceof com.sc.tileentity.TileEntityMachineSC) || !(b instanceof com.sc.tileentity.TileEntityMachineSC)) {
            System.out.println("[SC-WORLDTEST] FAIL smelters: not placed");
            return;
        }
        com.sc.tileentity.TileEntityMachineSC e = (com.sc.tileentity.TileEntityMachineSC) a, ind = (com.sc.tileentity.TileEntityMachineSC) b;
        net.minecraft.item.ItemStack eo = e.getStackInSlot(3), io = ind.getStackInSlot(3), go = ind.getStackInSlot(4);
        boolean ok = eo != null && eo.getItem() == net.minecraft.item.Item.getItemFromBlock(net.minecraft.init.Blocks.glass) && e.getStoredXp() > 0
                && io != null && io.getItem() == net.minecraft.init.Items.iron_ingot
                && go != null && go.getItem() == net.minecraft.item.Item.getItemFromBlock(net.minecraft.init.Blocks.glass)
                && ind.getHeat() > 50;
        System.out.println("[SC-WORLDTEST] " + (ok ? "PASS" : "FAIL") + " smelters: electric " + eo + " xp " + e.getStoredXp()
                + " (recipe xp ingot " + net.minecraft.item.crafting.FurnaceRecipes.smelting().func_151398_b(new net.minecraft.item.ItemStack(net.minecraft.init.Items.iron_ingot))
                + ", glass " + net.minecraft.item.crafting.FurnaceRecipes.smelting().func_151398_b(new net.minecraft.item.ItemStack(net.minecraft.init.Blocks.glass))
                + ", induction xp " + ind.getStoredXp() + ")"
                + ", induction " + io + " + " + go + ", heat " + ind.getHeat() + ", status " + e.getStatus() + " / " + ind.getStatus());
        e.setInventorySlotContents(0, null);
        ind.setInventorySlotContents(0, null);
        ind.setInventorySlotContents(1, null);
        for (int i = 3; i < 6; i++) {
            e.setInventorySlotContents(i, null);
            ind.setInventorySlotContents(i, null);
        }
        e.setStoredXpClient(0);
        ind.setStoredXpClient(0);
        w.setBlockToAir(20, 200, 40);
        w.setBlockToAir(22, 200, 40);
    }

    /**
     * With every mod loaded (postInit done): each of the 22 metal blocks can be crafted (9 ingots, or
     * two of another mod's blocks), and 9 of our ingots fit exactly one recipe.
     */
    private static void metalRecipeTest() {
        net.minecraft.inventory.Container none = new net.minecraft.inventory.Container() {
            @Override
            public boolean canInteractWith(net.minecraft.entity.player.EntityPlayer p) {
                return true;
            }
        };
        int craftable = 0, clash = 0, converts = 0;
        for (com.sc.util.Material m : com.sc.block.BlockMetalSC.METALS) {
            net.minecraft.item.ItemStack b = com.sc.block.BlockMetalSC.stackOf(m, 1), ing = ModItems.ingot.stackOf(m);
            net.minecraft.inventory.InventoryCrafting nine = new net.minecraft.inventory.InventoryCrafting(none, 3, 3);
            for (int i = 0; i < 9; i++) {
                nine.setInventorySlotContents(i, ing.copy());
            }
            int match = 0;
            boolean made = false;
            for (Object o : net.minecraft.item.crafting.CraftingManager.getInstance().getRecipeList()) {
                net.minecraft.item.crafting.IRecipe r = (net.minecraft.item.crafting.IRecipe) o;
                try {
                    match += r.matches(nine, null) ? 1 : 0;
                } catch (Throwable t) {
                    // needs a world
                }
                net.minecraft.item.ItemStack out = r.getRecipeOutput();
                if (out != null && out.getItem() == b.getItem() && out.getItemDamage() == b.getItemDamage()) {
                    made = true;
                    converts += out.stackSize == 2 ? 1 : 0;
                }
            }
            craftable += made ? 1 : 0;
            clash += match > 1 ? 1 : 0;
        }
        System.out.println("[SC-WORLDTEST] " + (craftable == 22 && clash == 0 ? "PASS" : "FAIL") + " metal blocks: craftable "
                + craftable + "/22 (" + converts + " from another mod's blocks), 9-ingot clashes " + clash);
    }

    /** An RTG with two capsules at (30, 200, 30), open to the air. */
    private static void placeRtg(World w) {
        net.minecraft.item.ItemStack st = ModBlocks.generatorStack(com.sc.energy.GeneratorType.RTG, 1);
        w.setBlock(30, 200, 30, net.minecraft.block.Block.getBlockFromItem(st.getItem()), st.getItemDamage(), 3);
        net.minecraft.tileentity.TileEntity te = w.getTileEntity(30, 200, 30);
        if (te instanceof com.sc.tileentity.TileEntityGeneratorSC) {
            com.sc.tileentity.TileEntityGeneratorSC g = (com.sc.tileentity.TileEntityGeneratorSC) te;
            g.setGeneratorType(com.sc.energy.GeneratorType.RTG);
            g.setInventorySlotContents(com.sc.tileentity.TileEntityGeneratorSC.SLOT_FUEL, new net.minecraft.item.ItemStack(ModItems.isotopeCapsule));
            g.setInventorySlotContents(com.sc.tileentity.TileEntityGeneratorSC.SLOT_BLANKET, new net.minecraft.item.ItemStack(ModItems.isotopeCapsule));
        }
    }

    /**
     * A player 2 blocks from the RTG takes radiation and a dose; a lead wall between cuts it to
     * almost nothing; the full lead suit stops it and the dose falls.
     */
    private static void radiationTest(World w) {
        net.minecraftforge.common.util.FakePlayer p = net.minecraftforge.common.util.FakePlayerFactory.getMinecraft((net.minecraft.world.WorldServer) w);
        p.capabilities.isCreativeMode = false;
        p.setPosition(30.5, 200, 32.5);
        com.sc.radiation.RadiationSC.setDose(p, 0F);
        float open = com.sc.radiation.RadiationSC.levelAt(p);
        com.sc.radiation.RadiationSC.perSecond(p);
        float dose = com.sc.radiation.RadiationSC.doseOf(p);
        w.setBlock(30, 200, 31, ModBlocks.leadBlock);
        w.setBlock(30, 201, 31, ModBlocks.leadBlock);
        float walled = com.sc.radiation.RadiationSC.levelAt(p);
        w.setBlockToAir(30, 200, 31);
        w.setBlockToAir(30, 201, 31);
        for (int i = 0; i < 4; i++) {
            p.inventory.armorInventory[i] = new net.minecraft.item.ItemStack(ModItems.leadSuit[3 - i]);
        }
        com.sc.radiation.RadiationSC.perSecond(p);
        float after = com.sc.radiation.RadiationSC.doseOf(p);
        int prot = com.sc.radiation.RadiationSC.lastProtection(p);
        int parts = com.sc.radiation.LeadSuitSC.parts(p);
        for (int i = 0; i < 4; i++) {
            p.inventory.armorInventory[i] = null;
        }
        boolean ok = open > 0.8F && open < 1.2F && dose > 0.08F && walled < open * 0.05F && parts == 4 && prot == 4 * com.sc.util.ConfigSC.leadSuitPartProtection
                && after - dose < open * 0.2F;   // the suit lets through 12% by default (88% protection)
        System.out.println("[SC-WORLDTEST] " + (ok ? "PASS" : "FAIL") + " radiation: RTG 2 bl. away " + open + ", dose " + dose
                + ", behind lead " + walled + ", lead suit (" + parts + " parts) protection " + prot + "%, dose then " + after);
        com.sc.radiation.RadiationSC.setDose(p, 0F);
        w.setBlockToAir(30, 200, 30);
    }

    /** The quantum wrench in Dismantle mode: a wireless block goes whole; a cable + pipe bundle one part per click. */
    private static void wrenchTest(World w) {
        net.minecraftforge.common.util.FakePlayer p = net.minecraftforge.common.util.FakePlayerFactory.getMinecraft((net.minecraft.world.WorldServer) w);
        p.capabilities.isCreativeMode = true;
        net.minecraft.item.ItemStack wrench = new net.minecraft.item.ItemStack(ModItems.WRENCHES.get(ModItems.WRENCHES.size() - 1));
        wrench.setTagCompound(new net.minecraft.nbt.NBTTagCompound());
        wrench.getTagCompound().setInteger("WrenchMode", com.sc.item.ItemWrenchSC.MODE_DISMANTLE);
        wrench.getItem().onItemUseFirst(wrench, p, w, 48, 200, 8, 1, 0.5F, 0.5F, 0.5F);
        boolean wl = w.isAirBlock(48, 200, 8);
        w.setBlock(12, 200, 8, ModBlocks.conduitBundle, 0, 3);
        com.sc.tileentity.TileEntityConduitBundleSC c = (com.sc.tileentity.TileEntityConduitBundleSC) w.getTileEntity(12, 200, 8);
        c.addPart(com.sc.conduit.ConduitKind.CABLE, 0);
        c.addPart(com.sc.conduit.ConduitKind.PIPE, 0);
        wrench.getItem().onItemUseFirst(wrench, p, w, 12, 200, 8, 1, 0.5F, 0.5F, 0.5F);
        boolean one = w.getTileEntity(12, 200, 8) instanceof com.sc.tileentity.TileEntityConduitBundleSC
                && ((com.sc.tileentity.TileEntityConduitBundleSC) w.getTileEntity(12, 200, 8)).has(com.sc.conduit.ConduitKind.PIPE)
                && !((com.sc.tileentity.TileEntityConduitBundleSC) w.getTileEntity(12, 200, 8)).has(com.sc.conduit.ConduitKind.CABLE);
        wrench.getItem().onItemUseFirst(wrench, p, w, 12, 200, 8, 1, 0.5F, 0.5F, 0.5F);
        boolean gone = w.isAirBlock(12, 200, 8);
        System.out.println("[SC-WORLDTEST] " + (wl && one && gone ? "PASS" : "FAIL") + " wrench dismantle: wireless " + wl
                + ", bundle one part " + one + ", bundle gone " + gone);
        w.setBlockToAir(12, 200, 8);
        // the plain wrench, survival, no charge: a pipe, a machine and a plant's casing go into the inventory; bedrock stays
        p.capabilities.isCreativeMode = false;
        java.util.Arrays.fill(p.inventory.mainInventory, null);
        net.minecraft.item.ItemStack plain = new net.minecraft.item.ItemStack(ModItems.WRENCHES.get(0));
        plain.setTagCompound(new net.minecraft.nbt.NBTTagCompound());
        plain.getTagCompound().setInteger("WrenchMode", com.sc.item.ItemWrenchSC.MODE_DISMANTLE);
        w.setBlock(12, 200, 8, ModBlocks.conduitBundle, 0, 3);
        ((com.sc.tileentity.TileEntityConduitBundleSC) w.getTileEntity(12, 200, 8)).addPart(com.sc.conduit.ConduitKind.PIPE, 0);
        com.sc.machine.MachineType t = com.sc.machine.MachineType.values()[0];
        w.setBlock(13, 200, 8, com.sc.block.BlockMachineSC.blockFor(t), com.sc.block.BlockMachineSC.metaFor(t), 3);
        w.setBlock(14, 200, 8, ModBlocks.factoryAdv, com.sc.block.BlockFactorySC.CASING, 3);
        w.setBlock(15, 200, 8, net.minecraft.init.Blocks.bedrock);
        boolean air = true;
        for (int x = 12; x <= 15; x++) {
            plain.getItem().onItemUseFirst(plain, p, w, x, 200, 8, 1, 0.5F, 0.5F, 0.5F);
            air &= x == 15 || w.isAirBlock(x, 200, 8);
        }
        int got = 0;
        for (net.minecraft.item.ItemStack s : p.inventory.mainInventory) {
            got += s == null ? 0 : s.stackSize;
        }
        boolean stays = w.getBlock(15, 200, 8) == net.minecraft.init.Blocks.bedrock;
        System.out.println("[SC-WORLDTEST] " + (air && got == 3 && stays ? "PASS" : "FAIL") + " wrench dismantle, the plain one: blocks gone " + air
                + ", items " + got + " of 3, bedrock stays " + stays);
        java.util.Arrays.fill(p.inventory.mainInventory, null);
        p.capabilities.isCreativeMode = true;
        for (int x = 12; x <= 15; x++) {
            w.setBlockToAir(x, 200, 8);
        }
        explosionLogTest(w);
        lineWarningTest(w);
    }

    /**
     * The "line stronger than the input" warning goes by the sources on the line, not the cable's rating: a
     * superconductor (EV) line fed by an HV storage doesn't warn an HV storage; fed by an EV one, it does; a
     * source facing away from the line counts for nothing.
     */
    private static void lineWarningTest(World w) {
        w.setBlock(12, 200, 20, ModBlocks.energyStorageSC, com.sc.energy.Tier.HV.ordinal(), 3);
        for (int x = 13; x <= 15; x++) {
            w.setBlock(x, 200, 20, ModBlocks.conduitBundle, 0, 3);
            ((com.sc.tileentity.TileEntityConduitBundleSC) w.getTileEntity(x, 200, 20))
                    .addPart(com.sc.conduit.ConduitKind.CABLE, com.sc.energy.CableType.SUPERCONDUCTOR.ordinal());
        }
        w.setBlock(16, 200, 20, ModBlocks.energyStorageSC, com.sc.energy.Tier.HV.ordinal(), 3);
        com.sc.tileentity.TileEntityEnergyStorageSC src = (com.sc.tileentity.TileEntityEnergyStorageSC) w.getTileEntity(12, 200, 20);
        com.sc.tileentity.TileEntityEnergyStorageSC dst = (com.sc.tileentity.TileEntityEnergyStorageSC) w.getTileEntity(16, 200, 20);
        src.setStorageTier(com.sc.energy.Tier.HV);
        dst.setStorageTier(com.sc.energy.Tier.HV);
        dst.setFacing(net.minecraftforge.common.util.ForgeDirection.EAST);       // its output away from the line
        src.setFacing(net.minecraftforge.common.util.ForgeDirection.EAST);       // into the line
        dst.forgetLine();
        com.sc.energy.Tier hv = dst.lineTier();
        boolean hvOk = hv == com.sc.energy.Tier.HV && !dst.lineTooStrong();
        src.setStorageTier(com.sc.energy.Tier.EV);
        src.setFacing(net.minecraftforge.common.util.ForgeDirection.EAST);
        dst.forgetLine();
        boolean evOk = dst.lineTier() == com.sc.energy.Tier.EV && dst.lineTooStrong();
        src.setFacing(net.minecraftforge.common.util.ForgeDirection.WEST);       // away from the line
        dst.forgetLine();
        boolean awayOk = dst.lineTier() == null && !dst.lineTooStrong();
        // IC2's glass fibre (rated IV) between them, when IC2 is here: still the sources' tier
        String fib = "no IC2";
        boolean ic2Ok = true;
        if (cpw.mods.fml.common.Loader.isModLoaded("IC2")) {
            net.minecraft.item.ItemStack fibre = ic2.api.item.IC2Items.getItem("glassFiberCableBlock");
            if (fibre == null || net.minecraft.block.Block.getBlockFromItem(fibre.getItem()) == null) {
                ic2Ok = false;
                fib = "IC2's glass fibre not found";
            } else {
                for (int x = 13; x <= 15; x++) {
                    w.setBlock(x, 200, 20, net.minecraft.block.Block.getBlockFromItem(fibre.getItem()), fibre.getItemDamage(), 3);
                }
                src.setStorageTier(com.sc.energy.Tier.HV);
                src.setFacing(net.minecraftforge.common.util.ForgeDirection.EAST);
                dst.forgetLine();
                com.sc.energy.Tier f = dst.lineTier();
                ic2Ok = f == com.sc.energy.Tier.HV && !dst.lineTooStrong();
                fib = "IC2's glass fibre from an HV storage " + f + " (" + w.getTileEntity(14, 200, 20) + ")";
            }
        }
        for (int x = 12; x <= 16; x++) {
            w.setBlockToAir(x, 200, 20);
        }
        System.out.println("[SC-WORLDTEST] " + (ic2Ok ? "PASS" : "FAIL") + " line warning through other mods' cables: " + fib);
        boolean ok = hvOk && evOk && awayOk;
        System.out.println("[SC-WORLDTEST] " + (ok ? "PASS" : "FAIL") + " line warning by the sources: superconductor line from an HV storage "
                + hv + " no warning " + hvOk + "; from an EV one warns " + evOk + "; a source facing away counts for nothing " + awayOk);
    }

    /**
     * The server log of blasts: a machine Industrial Upgrade's net blows up (its own explodeMachineAt, when it's
     * in the pack) is named with the net, the cable its blast takes as a victim; a vanilla blast's victims too.
     */
    private static void explosionLogTest(World w) {
        com.sc.machine.MachineType t = com.sc.machine.MachineType.values()[0];
        String iu = "no Industrial Upgrade";
        boolean iuOk = true;
        try {
            Class<?> g = Class.forName("aroma1997.uncomplication.enet.EnergyNetGlobal");
            java.lang.reflect.Method get = null;
            for (java.lang.reflect.Method m : g.getDeclaredMethods()) {
                if (java.lang.reflect.Modifier.isStatic(m.getModifiers()) && m.getParameterTypes().length == 1
                        && m.getParameterTypes()[0] == World.class && m.getReturnType().getName().endsWith("EnergyNetLocal")) {
                    get = m;
                }
            }
            get.setAccessible(true);
            Object local = get.invoke(null, w);
            java.lang.reflect.Method ex = local.getClass().getDeclaredMethod("explodeMachineAt", int.class, int.class, int.class,
                    net.minecraft.tileentity.TileEntity.class);
            ex.setAccessible(true);
            w.setBlock(12, 200, 12, com.sc.block.BlockMachineSC.blockFor(t), com.sc.block.BlockMachineSC.metaFor(t), 3);
            w.setBlock(13, 200, 12, ModBlocks.conduitBundle, 0, 3);
            ((com.sc.tileentity.TileEntityConduitBundleSC) w.getTileEntity(13, 200, 12)).addPart(com.sc.conduit.ConduitKind.CABLE, 0);
            com.sc.energy.ExplosionLogic.lastLogs.clear();
            ex.invoke(local, 12, 200, 12, w.getTileEntity(12, 200, 12));
            boolean blown = false, victim = false;
            for (String s : com.sc.energy.ExplosionLogic.lastLogs) {
                blown |= s.startsWith("BLOWN UP by Industrial Upgrade's energy net overvoltage: " + t.name()) && s.contains("12 200 12");
                victim |= s.startsWith("destroyed by a blast: conduit with a") && s.contains("13 200 12");
            }
            boolean cableGone = !(w.getTileEntity(13, 200, 12) instanceof com.sc.tileentity.TileEntityConduitBundleSC);
            iuOk = blown && victim == cableGone;      // the cable beside is logged if the blast took it (resistance 4 may keep it)
            iu = "Industrial Upgrade's blast: machine named " + blown + ", the cable beside gone " + cableGone + " / logged " + victim;
        } catch (ClassNotFoundException e) {
            // not in this pack
        } catch (Exception e) {
            iuOk = false;
            iu = "Industrial Upgrade's net not reached: " + e;
        }
        w.setBlock(12, 200, 16, ModBlocks.conduitBundle, 0, 3);
        ((com.sc.tileentity.TileEntityConduitBundleSC) w.getTileEntity(12, 200, 16)).addPart(com.sc.conduit.ConduitKind.CABLE, 0);
        w.setBlock(13, 200, 16, ModBlocks.conduitBundle, 0, 3);
        ((com.sc.tileentity.TileEntityConduitBundleSC) w.getTileEntity(13, 200, 16)).addPart(com.sc.conduit.ConduitKind.PIPE, 0);
        com.sc.energy.ExplosionLogic.lastLogs.clear();
        w.newExplosion(null, 12.5D, 200.5D, 17.5D, 3F, false, true);
        boolean cable = false, pipe = false;
        for (String s : com.sc.energy.ExplosionLogic.lastLogs) {
            cable |= s.startsWith("destroyed by a blast") && s.contains("12 200 16");
            pipe |= s.contains("13 200 16");
        }
        boolean gone = w.isAirBlock(12, 200, 16);
        for (int x = 11; x <= 14; x++) {
            for (int z = 11; z <= 18; z++) {
                w.setBlockToAir(x, 200, z);
            }
        }
        boolean ok = iuOk && cable && !pipe && gone;
        System.out.println("[SC-WORLDTEST] " + (ok ? "PASS" : "FAIL") + " explosion log: " + iu + "; a TNT-like blast: the cable logged " + cable
                + " (gone " + gone + "), a bare pipe not " + !pipe);
    }

    private static TileEntityWirelessSC place(World w, net.minecraft.block.Block b, int meta, int x, int y, int z) {
        w.setBlockToAir(x, y, z);                      // a block left by an interrupted run: a fresh one, not the old tile
        w.setBlock(x, y, z, b, meta, 3);
        net.minecraft.tileentity.TileEntity te = w.getTileEntity(x, y, z);
        if (!(te instanceof TileEntityWirelessSC)) {
            return null;
        }
        ((TileEntityWirelessSC) te).setPowerOn(true);
        return (TileEntityWirelessSC) te;
    }
}
