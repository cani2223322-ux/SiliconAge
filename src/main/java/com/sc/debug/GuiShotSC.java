package com.sc.debug;

import com.sc.SCMod;
import com.sc.block.BlockFactorySC;
import com.sc.block.BlockMachineSC;
import com.sc.handler.GuiHandlerSC;
import com.sc.init.ModBlocks;
import com.sc.inventory.ContainerFactorySC;
import com.sc.inventory.GuiFactorySC;
import com.sc.machine.MachineType;
import com.sc.tileentity.TileEntityFactorySC;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.ReflectionHelper;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.World;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

/**
 * Developer check of the Ore Processing Plant's screen, client only, never in normal play: with -Dsc.guishot=true the game opens a flat
 * creative world, builds a working plant, opens its screen, clicks through the tabs (real clicks on the screen's buttons) and saves a
 * picture of each into <game dir>/screenshots, then the same with a casing missing and the highlight in the world, and quits.
 */
@SideOnly(Side.CLIENT)
public final class GuiShotSC {

    public static final GuiShotSC INSTANCE = new GuiShotSC();
    private static final int X = 0, Y = 4, Z = 0;
    /** -Dsc.guishot=elecadv: the improved Electronics Plant. */
    private static final boolean CHIPS = "elecadv".equals(System.getProperty("sc.guishot"));
    /** -Dsc.guishot=adv: the improved plant; its box and the controller's place. */
    private static final boolean ADV = "adv".equals(System.getProperty("sc.guishot"));
    /** -Dsc.guishot=chemadv: the Improved Chemical Plant (2026-12-06). */
    private static final boolean CHEMADV = "chemadv".equals(System.getProperty("sc.guishot"));
    private static final int S = ADV || CHIPS || CHEMADV ? 6 : 4, MID = S / 2;
    /** -Dsc.guishot=chem: the Chemical Plant. */
    private static final boolean CHEM = "chem".equals(System.getProperty("sc.guishot"));
    /** -Dsc.guishot=elec: the Electronics Plant. */
    private static final boolean ELEC = CHIPS || CHEM || CHEMADV || "elec".equals(System.getProperty("sc.guishot"));
    /** -Dsc.guishot=book: the handbook's articles of 2026-12-05 (id, scroll in pixels; past the end - the article's end). */
    private static final boolean BOOK = "book".equals(System.getProperty("sc.guishot"));
    private static final String[][] BOOK_SHOTS = {{"achievements", "0"}, {"achievements", "260"}, {"achievements", "99999"},
            {"compat", "0"}, {"compat", "300"}, {"compat", "600"}, {"cables", "99999"}, {"explosions", "99999"}, {"ores", "0"},
            {"quarry", "0"}, {"quarry", "250"}, {"keys", "0"}};

    /** -Dsc.guishot=livestock: the Livestock Controller (2026-12-05) - the block in the world, its screen in each mode. */
    private static final boolean LIVESTOCK = "livestock".equals(System.getProperty("sc.guishot"));
    /** -Dsc.guishot=treefarm: the Tree Farm (2026-12-06) - a few trees in the world, its screen in each mode and on the field page. */
    private static final boolean TREEFARM = "treefarm".equals(System.getProperty("sc.guishot"));

    private boolean opened;
    private int menuTicks, server, client;
    private String shot;

    private GuiShotSC() {
    }

    public static boolean wanted() {
        return System.getProperty("sc.guishot") != null;
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent e) {
        MinecraftServer srv = MinecraftServer.getServer();
        if (e.phase != TickEvent.Phase.END || srv == null || srv.getConfigurationManager().playerEntityList.isEmpty()) {
            return;
        }
        EntityPlayerMP p = (EntityPlayerMP) srv.getConfigurationManager().playerEntityList.get(0);
        World w = p.worldObj;
        server++;
        if (BOOK) {
            return;
        }
        if (TREEFARM) {
            treeFarmServer(p, w);
            return;
        }
        if (LIVESTOCK) {
            livestockServer(p, w);
            return;
        }
        TileEntityFactorySC c = server > 20 && w.getTileEntity(X + MID, Y + 1, Z) instanceof TileEntityFactorySC
                ? (TileEntityFactorySC) w.getTileEntity(X + MID, Y + 1, Z) : null;
        if (server == 20) {
            w.setWorldTime(6000);
            p.playerNetServerHandler.setPlayerLocation(X + 2.5, Y, Z - 4.5, 0F, 5F);
            build(w);
        } else if (server == 40 && CHEMADV) {
            feedChemAdv((com.sc.tileentity.TileEntityFactoryChemAdvSC) c);
        } else if (server == 40 && CHEM) {
            feedChem((com.sc.tileentity.TileEntityFactoryChemSC) c);
        } else if (server == 40 && CHIPS) {
            feedElec(c);
            ordersChips((com.sc.tileentity.TileEntityFactoryElecAdvSC) c);
        } else if (server == 40 && ELEC) {
            feedElec(c);
        } else if (server == 40 && ADV) {
            feedAdv(c);
        } else if (server == 40) {
            c.setInventorySlotContents(0, new ItemStack(Blocks.iron_ore, 64));
            c.setInventorySlotContents(1, new ItemStack(Blocks.gold_ore, 32));
            c.setInventorySlotContents(2, new ItemStack(Blocks.cobblestone, 5));
            c.setInventorySlotContents(TileEntityFactorySC.FIRST_FILTER, new ItemStack(Blocks.diamond_ore));
            c.setInventorySlotContents(TileEntityFactorySC.FIRST_UPGRADE, new ItemStack(com.sc.init.ModItems.upgrade, 2,
                    com.sc.machine.UpgradeType.OVERCLOCKER.ordinal()));
            c.setInventorySlotContents(TileEntityFactorySC.FIRST_UPGRADE + 1, new ItemStack(com.sc.init.ModItems.upgrade, 1,
                    com.sc.machine.UpgradeType.TRANSFORMER.ordinal()));
            c.setInventorySlotContents(TileEntityFactorySC.FIRST_UPGRADE + 2, new ItemStack(com.sc.init.ModItems.upgrade, 2,
                    com.sc.machine.UpgradeType.ENERGY_STORAGE.ordinal()));
            c.fillInput(new FluidStack(FluidRegistry.WATER, 12000), true);
        } else if (server == (CHIPS ? 1700 : 900)) {
            open(p);
        } else if (server == 1100 && !ADV && !ELEC) {
            w.setBlockToAir(X + 4, Y + 2, Z);
        } else if (server == 1140 && !ADV && !ELEC) {
            open(p);
        }
        if (c != null && server > 40) {
            c.setEnergyStoredClient(CHIPS ? 390000 : ADV || ELEC ? 260000 : 26000);
            if (CHIPS && server % 20 == 0) {
                feedChips((com.sc.tileentity.TileEntityFactoryElecAdvSC) c);
            }
            c.fillInput(new FluidStack(FluidRegistry.WATER, 1000), true);
        }
    }

    private static void open(EntityPlayerMP p) {
        p.openGui(SCMod.instance, GuiHandlerSC.FACTORY_GUI_ID, p.worldObj, X + MID, Y + 1, Z);
    }

    private static BlockFactorySC wall() {
        return CHEMADV ? ModBlocks.factoryChemAdv : CHEM ? ModBlocks.factoryChem : ADV ? ModBlocks.factoryAdv : CHIPS ? ModBlocks.factoryElecAdv : ELEC ? ModBlocks.factoryElec : ModBlocks.factory;
    }

    private static void build(World w) {
        for (int x = X; x <= X + S; x++) {
            for (int y = Y; y <= Y + 2; y++) {
                for (int z = Z; z <= Z + S; z++) {
                    boolean shell = x == X || x == X + S || y == Y || y == Y + 2 || z == Z || z == Z + S;
                    w.setBlock(x, y, z, shell ? wall() : Blocks.air, 0, 3);
                }
            }
        }
        BlockFactorySC wall = wall();
        w.setBlock(X + MID, Y + 1, Z, wall, BlockFactorySC.CONTROLLER, 3);
        w.setBlock(X + MID - 1, Y + 1, Z, wall, BlockFactorySC.ITEM_HATCH, 3);
        w.setBlock(X + MID + 1, Y + 1, Z, wall, BlockFactorySC.FLUID_HATCH, 3);
        w.setBlock(X + 2, Y + 2, Z, wall, BlockFactorySC.VENT, 3);
        w.setBlock(X + S, Y + 1, Z + 2, wall, BlockFactorySC.SOCKET, 3);
        if (ADV) {
            String plan = "DPEERDPEBC....UDPEBCDPEER";
            for (int k = 0; k < plan.length(); k++) {
                int t = "DPERBC".indexOf(plan.charAt(k));
                MachineType[] types = {MachineType.CRUSHER, MachineType.KILN, MachineType.CHLOR_ALKALI_ELECTROLYZER, MachineType.CHEM_REACTOR,
                        MachineType.BLAST_FURNACE, MachineType.CENTRIFUGE};
                if (t >= 0) {
                    machine(w, types[t], 1 + k % 5, 1 + k / 5);
                }
            }
            machine(w, MachineType.ELECTRIC_FURNACE, 1, 3);
            w.setBlock(X + 5, Y + 1, Z + 3, ModBlocks.disposalTank, 0, 3);
            ((TileEntityFactorySC) w.getTileEntity(X + MID, Y + 1, Z)).setFacing(2);
            return;
        }
        if (CHIPS) {
            String plan = "01122333445566788..9aaaab";
            for (int k = 0; k < plan.length(); k++) {
                if (plan.charAt(k) != '.') {
                    machine(w, com.sc.tileentity.TileEntityFactoryElecAdvSC.MACHINES_ADV[Character.digit(plan.charAt(k), 16)], 1 + k % 5, 1 + k / 5);
                }
            }
            for (int k = 0; k < 10; k++) {
                w.setBlock(X + 1 + k % 5, Y + 2, Z + 1 + k / 5, wall, BlockFactorySC.RADIATOR, 3);
            }
            w.setBlock(X + 5, Y + 1, Z, wall, BlockFactorySC.RADIATOR, 3);
            w.setBlock(X + 1, Y + 1, Z, wall, BlockFactorySC.VENT, 3);
            ((TileEntityFactorySC) w.getTileEntity(X + MID, Y + 1, Z)).setFacing(2);
            return;
        }
        if (CHEMADV) {
            String plan = "RRRREEEA.F..D..F........";
            for (int k = 0; k < plan.length(); k++) {
                int t = "REAF".indexOf(plan.charAt(k));
                if (t >= 0) {
                    machine(w, new MachineType[]{MachineType.CHEM_REACTOR, MachineType.CHLOR_ALKALI_ELECTROLYZER, MachineType.AIR_SEPARATOR,
                            MachineType.REFINERY}[t], 1 + k % 5, 1 + k / 5);
                } else if (plan.charAt(k) == 'D') {
                    w.setBlock(X + 1 + k % 5, Y + 1, Z + 1 + k / 5, ModBlocks.disposalTank, 0, 3);
                }
            }
            w.setBlock(X + 1, Y + 1, Z, wall, BlockFactorySC.FLUID_HATCH, 3);
            w.setBlock(X, Y + 1, Z + 2, wall, BlockFactorySC.ITEM_HATCH, 3);
            w.setBlock(X + S, Y + 1, Z + 4, wall, BlockFactorySC.SOCKET, 3);
            w.setBlock(X + 5, Y + 2, Z, wall, BlockFactorySC.VENT, 3);
            ((TileEntityFactorySC) w.getTileEntity(X + MID, Y + 1, Z)).setFacing(2);
            return;
        }
        if (CHEM) {
            for (int k = 0; k < 6; k++) {
                machine(w, com.sc.tileentity.TileEntityFactoryChemSC.MACHINES[k % 4], 1 + k % 3, 1 + k / 3);
            }
            w.setBlock(X + 1, Y + 1, Z, wall, BlockFactorySC.FLUID_HATCH, 3);
            w.setBlock(X, Y + 1, Z + 2, wall, BlockFactorySC.ITEM_HATCH, 3);
            ((TileEntityFactorySC) w.getTileEntity(X + MID, Y + 1, Z)).setFacing(2);
            return;
        }
        if (ELEC) {
            for (int k = 0; k < com.sc.tileentity.TileEntityFactoryElecSC.KINDS; k++) {
                machine(w, com.sc.tileentity.TileEntityFactoryElecSC.MACHINES[k], 1 + k % 3, 1 + k / 3);
            }
            w.setBlock(X + 1, Y + 2, Z + 1, wall, BlockFactorySC.RADIATOR, 3);
            w.setBlock(X + 3, Y + 2, Z + 3, wall, BlockFactorySC.RADIATOR, 3);
            w.setBlock(X + 1, Y + 1, Z, wall, BlockFactorySC.ITEM_HATCH, 3);
            w.setBlock(X, Y + 1, Z, wall, BlockFactorySC.RADIATOR, 3);
            w.setBlock(X + 4, Y + 1, Z, wall, BlockFactorySC.VENT, 3);
            ((TileEntityFactorySC) w.getTileEntity(X + MID, Y + 1, Z)).setFacing(2);
            return;
        }
        machine(w, MachineType.CRUSHER, 1, 1);
        machine(w, MachineType.CRUSHER, 2, 1);
        machine(w, MachineType.ORE_WASHER, 3, 1);
        machine(w, MachineType.CENTRIFUGE, 1, 2);
        machine(w, MachineType.ELECTRIC_FURNACE, 2, 3);
        ((TileEntityFactorySC) w.getTileEntity(X + MID, Y + 1, Z)).setFacing(2);
    }

    private static void feedAdv(TileEntityFactorySC c) {
        com.sc.util.OreEntry[] ores = {com.sc.util.OreEntry.ILMENITE, com.sc.util.OreEntry.MAGNESITE, com.sc.util.OreEntry.BAUXITE, com.sc.util.OreEntry.CHALCOPYRITE};
        for (int i = 0; i < ores.length; i++) {
            c.setInventorySlotContents(i, new ItemStack(ModBlocks.oreSC, 64, ores[i].meta()));
        }
        c.setInventorySlotContents(5, new ItemStack(ModBlocks.oreSC, 64, com.sc.util.OreEntry.MAGNESITE.meta()));
        c.setInventorySlotContents(TileEntityFactorySC.SLOTS, new ItemStack(net.minecraft.init.Items.coal, 64));
        c.setInventorySlotContents(TileEntityFactorySC.SLOTS + 2, new ItemStack(ModBlocks.oreSC, 40, com.sc.util.OreEntry.HALITE.meta()));
        c.setInventorySlotContents(TileEntityFactorySC.FIRST_UPGRADE, new ItemStack(com.sc.init.ModItems.upgrade, 4,
                com.sc.machine.UpgradeType.OVERCLOCKER.ordinal()));
        c.fillInput(new FluidStack(FluidRegistry.WATER, 12000), true);
        com.sc.tileentity.TileEntityFactoryAdvSC a = (com.sc.tileentity.TileEntityFactoryAdvSC) c;
        a.changeOrder(com.sc.tileentity.TileEntityFactoryAdvSC.TITANIUM, 64);
        a.toggleLine(com.sc.tileentity.TileEntityFactoryAdvSC.STEEL);
    }

    private static void feedChemAdv(com.sc.tileentity.TileEntityFactoryChemAdvSC c) {
        for (int m = 0; m < com.sc.tileentity.TileEntityFactoryChemAdvSC.MATERIALS; m++) {
            ItemStack s = com.sc.tileentity.TileEntityFactoryChemAdvSC.sample(m);
            s.stackSize = 48 - m * 3;
            c.setInventorySlotContents(m < 9 ? m : TileEntityFactorySC.SLOTS + m - 9, s);
        }
        c.setInventorySlotContents(TileEntityFactorySC.FIRST_UPGRADE, new ItemStack(com.sc.init.ModItems.upgrade, 3,
                com.sc.machine.UpgradeType.OVERCLOCKER.ordinal()));
        c.fillInput(new FluidStack(FluidRegistry.WATER, 40000), true);
        int[] held = ReflectionHelper.getPrivateValue(com.sc.tileentity.TileEntityFactoryChemAdvSC.class, c, "info");
        int[] some = {1, 52000, 2, 16000, 5, 64000, 7, 9500, 11, 800, 14, 60000, 15, 48000, 22, 31000};   // a few tanks filled for «Баки»
        for (int k = 0; k < some.length; k += 2) {
            held[some[k]] = some[k + 1];
        }
        c.own(com.sc.tileentity.TileEntityFactoryChemAdvSC.OWN_MODE, com.sc.tileentity.TileEntityFactoryChemAdvSC.DIESEL - 1);
        c.toggleLine(com.sc.tileentity.TileEntityFactoryChemAdvSC.SIHCL3 - 1);
        c.changeOrder(0, 64);
    }

    /** The Improved Chemical Plant: the list, a mode, the groups, three schemes, a machine close up, the other tabs. */
    private void shootChemAdv(GuiFactorySC g, int left, int top) {
        int[][] clicks = {{10, 257, 74}, {22, 280, 46}, {32, 290, 87}, {47, 62, 66}, {72, 30, 146}, {80, 30, 146}, {82, 192, 46}, {90, 290, 87},
                {102, 30, 146}, {104, 148, 46}, {110, 290, 74}, {122, 30, 146}, {124, 25, 46}};
        String[] shots = {"k1-list", "k2-mode", "k3-metals", "k4-scheme-silane", "k5-machine", "k6-scheme-resist", "k7-scheme-hf"};
        int[] at = {5, 20, 30, 45, 70, 100, 120};
        for (int[] c : clicks) {
            if (client == c[0]) {
                click(g, left + c[1], top + c[2]);
            }
        }
        for (int i = 0; i < at.length; i++) {
            shot = client == at[i] ? shots[i] : shot;
        }
        if (client >= 140 && client < 240) {
            int i = (client - 140) / 20 + 1;
            if ((client - 140) % 20 == 1) {
                click(g, left + 8 + i * 51 + 24, top + 26);                    // six tabs 49 wide on this plant
            } else if ((client - 140) % 20 == 14) {
                shot = "k8-tab" + i;
            }
        } else if (client == 250) {
            Minecraft.getMinecraft().shutdown();
        }
    }

    private static void feedChem(com.sc.tileentity.TileEntityFactoryChemSC c) {
        for (int i = 0; i < 7; i++) {
            ItemStack s = com.sc.tileentity.TileEntityFactoryChemSC.sample(i % 4);
            s.stackSize = 40 - i * 5;
            c.setInventorySlotContents(i, s);
        }
        c.setInventorySlotContents(1, null);
        c.setInventorySlotContents(TileEntityFactorySC.FIRST_UPGRADE, new ItemStack(com.sc.init.ModItems.upgrade, 2,
                com.sc.machine.UpgradeType.OVERCLOCKER.ordinal()));
    }

    /** The Chemical Plant: the list, the schemes, some machines close up, the other tabs. */
    private void shootChem(GuiFactorySC g, int left, int top) {
        int l = client / 60 - 1, k = client % 60, sy = top + ContainerFactorySC.SCREEN_Y;
        if (client == 5) {
            shot = "h1-lines";
        } else if (client >= 60 && l < 7) {
            if (k == 2) {
                click(g, left + 290, top + 50 + l * 14);                         // «Схема»
            } else if (k == 12) {
                shot = "h2-scheme" + l;
            } else if (k == 14) {
                click(g, left + 62, sy + (l == 4 || l == 6 ? 62 : 28));          // the first machine, the side one
            } else if (k == 34) {
                shot = "h3-machine" + l;
            } else if (k == 36 || k == 54) {
                click(g, left + 30, top + 146);                                  // back, then «Все жидкости»
            }
        } else if (client >= 480 && client < 560) {
            int i = (client - 480) / 20 + 1;
            if ((client - 480) % 20 == 1) {
                click(g, left + 18 + i * 61, top + 26);
            } else if ((client - 480) % 20 == 5 && i == 1) {
                click(g, left + 100, sy + 18);                                   // the oxygen's switch
            } else if ((client - 480) % 20 == 5 && i == 2) {
                click(g, left + 150, top + 62 + 24);                             // a hatch's fluid
            } else if ((client - 480) % 20 == 14) {
                shot = "h4-tab" + i;
            }
        } else if (client == 570) {
            Minecraft.getMinecraft().shutdown();
        }
    }

    private static void feedElec(TileEntityFactorySC c) {
        net.minecraftforge.fluids.Fluid[] all = {FluidRegistry.WATER, com.sc.init.ModFluids.oxygen, com.sc.init.ModFluids.photoresist, com.sc.init.ModFluids.argon,
                com.sc.init.ModFluids.developer, com.sc.init.ModFluids.hf, com.sc.init.ModFluids.ph3};
        for (int i = 0; i < all.length; i++) {
            c.fillInput(new FluidStack(all[i], 14000 - i * 2000), true);
        }
        c.setInventorySlotContents(0, com.sc.init.ModItems.siliconMaterial.stackOf(com.sc.util.SiliconMaterial.SI_INGOT));
        c.getStackInSlot(0).stackSize = 12;
        com.sc.util.SCToolType[] tools = {com.sc.util.SCToolType.DIAMOND_WIRE, com.sc.util.SCToolType.PHOTOMASK, com.sc.util.SCToolType.SPUTTER_TARGET_COPPER,
                com.sc.util.SCToolType.DIAMOND_BLADE};
        for (int i = 0; i < 8 && !CHIPS; i++) {
            if (i != 6) {
                c.setInventorySlotContents(TileEntityFactorySC.SLOTS + i, new ItemStack(com.sc.init.ModItems.TOOLS.get(tools[i % 4])));
            }
        }
        c.setInventorySlotContents(TileEntityFactorySC.FIRST_UPGRADE, new ItemStack(com.sc.init.ModItems.upgrade, 3,
                com.sc.machine.UpgradeType.OVERCLOCKER.ordinal()));
        ((com.sc.tileentity.TileEntityFactoryElecSC) c).changeOrder(128);
    }

    private static void feedChips(com.sc.tileentity.TileEntityFactoryElecAdvSC c) {
        int[] many = {12, 48, 9, 20, 5, 0, 0};
        for (net.minecraftforge.fluids.Fluid f : new net.minecraftforge.fluids.Fluid[]{com.sc.init.ModFluids.oxygen, com.sc.init.ModFluids.photoresist,
                com.sc.init.ModFluids.argon, com.sc.init.ModFluids.developer, com.sc.init.ModFluids.hf, com.sc.init.ModFluids.ph3}) {
            c.fillInput(new FluidStack(f, 800), true);
        }
        for (int m = 0; m < many.length; m++) {
            if (many[m] > 0) {
                c.setInventorySlotContents(m, new ItemStack(c.sample(m).getItem(), many[m], c.sample(m).getItemDamage()));
            }
        }
        com.sc.util.SCToolType[] tools = {com.sc.util.SCToolType.DIAMOND_WIRE, com.sc.util.SCToolType.PHOTOMASK, com.sc.util.SCToolType.SPUTTER_TARGET_COPPER,
                com.sc.util.SCToolType.DIAMOND_BLADE, com.sc.util.SCToolType.MOLD_LEAD_FRAME_3, com.sc.util.SCToolType.MOLD_LEAD_FRAME_16,
                com.sc.util.SCToolType.MOLD_LEAD_FRAME_40, com.sc.util.SCToolType.EUV_MASK};
        for (int i = 0; i < 12; i++) {
            if (i != 11) {
                c.setInventorySlotContents(TileEntityFactorySC.SLOTS + i, new ItemStack(com.sc.init.ModItems.TOOLS.get(tools[i % 8])));
            }
        }
    }

    private static void ordersChips(com.sc.tileentity.TileEntityFactoryElecAdvSC c) {
        c.changeOrder(1, 64);
        c.changeOrder(2, 4);
        c.changeOrder(3, 128);
        c.changeOrder(4, 8);
        c.toggleLine(4);
    }

    /** The improved Electronics Plant: the list, the schemes, the controller's machines close up, the other tabs. */
    private void shootChips(GuiFactorySC g, int left, int top) {
        int l = client / 40 - 1, k = client % 40;
        if (client == 5) {
            shot = "c1-lines";
        } else if (client >= 40 && l < 6) {
            if (k == 2) {
                click(g, left + 290, top + 50 + l * 17);                         // «Схема»
            } else if (k == 12) {
                shot = "c2-scheme" + l;
            } else if (k == 14) {
                click(g, left + 30, top + 146);                                  // «Все чипы»
            }
        } else if (client == 282) {
            click(g, left + 290, top + 50 + 51);
        } else if (client == 286) {
            click(g, left + 218, top + 53);                                      // the stepper
        } else if (client >= 300 && client < 540) {
            int i = (client - 300) / 20;
            if ((client - 300) % 20 == 1) {
                click(g, left + 22 + i * 24, top + 50);
            } else if ((client - 300) % 20 == 10) {
                shot = "c3-machine" + i;
            }
        } else if (client >= 540 && client < 620) {
            int i = (client - 540) / 20 + 1;
            if ((client - 540) % 20 == 1) {
                click(g, left + 18 + i * 61, top + 26);
            } else if ((client - 540) % 20 == 12) {
                shot = "c4-tab" + i;
            }
        } else if (client == 630) {
            Minecraft.getMinecraft().shutdown();
        }
    }

    /** The Electronics Plant: the tabs, then every machine close up. */
    private void shootElec(GuiFactorySC g, int left, int top) {
        int i = client / 20, k = client % 20;
        if (i < 5) {
            if (k == 2) {
                click(g, left + 18 + i * 61, top + 26);
            } else if (k == 14) {
                shot = "e1-tab" + i;
            }
        } else if (client == 102) {
            click(g, left + 18, top + 26);
        } else if (client == 106) {
            click(g, left + 218, top + 55);                                      // the stepper
        } else if (client >= 120 && i < 15) {
            if (k == 2) {
                click(g, left + 20 + (i - 6) * 32, top + 50);
            } else if (k == 12) {
                shot = "e2-machine" + (i - 6);
            }
        } else if (client == 310) {
            Minecraft.getMinecraft().shutdown();
        }
    }

    /** The improved plant: the list, the schemes, machines close up, the store, the build. */
    private void shootAdv(GuiFactorySC g, int left, int top) {
        int line = client / 40, k = client % 40;
        if (client == 2) {
            shot = "a1-lines";
        } else if (client >= 40 && client < 240) {
            int l = line - 1;
            if (k == 2) {
                click(g, left + 290, top + 50 + l * 20);                         // «Схема»
            } else if (k == 12) {
                shot = "a2-scheme" + l;
            } else if (k == 14) {
                click(g, left + 30, top + 146);                                  // «Все линии»
            }
        } else if (client == 242) {
            click(g, left + 290, top + 50 + 80);
        } else if (client == 246) {
            click(g, left + 190, top + 55);                                      // titanium's reactor
        } else if (client >= 260 && client < 420) {
            int i = (client - 260) / 20;
            if ((client - 260) % 20 == 1) {
                click(g, left + 20 + i * 37, top + 50);
            } else if ((client - 260) % 20 == 10) {
                shot = "a3-machine" + i;
            }
        } else if (client >= 420 && client < 500) {
            int i = (client - 420) / 20 + 1;
            if ((client - 420) % 20 == 1) {
                click(g, left + 18 + i * 61, top + 26);
            } else if ((client - 420) % 20 == 12) {
                shot = "a4-tab" + i;
            }
        } else if (client == 510) {
            Minecraft.getMinecraft().shutdown();
        }
    }

    private static void machine(World w, MachineType t, int dx, int dz) {
        w.setBlock(X + dx, Y + 1, Z + dz, BlockMachineSC.blockFor(t), BlockMachineSC.metaFor(t), 3);
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent e) {
        Minecraft mc = Minecraft.getMinecraft();
        if (e.phase != TickEvent.Phase.END) {
            return;
        }
        if (!opened) {
            if (mc.theWorld == null && mc.currentScreen != null && ++menuTicks >= 40) {
                opened = true;
                mc.launchIntegratedServer("sc-guishot", "sc-guishot",
                        new WorldSettings(1L, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT));
            }
            return;
        }
        if (mc.theWorld == null || mc.thePlayer == null) {
            return;
        }
        mc.gameSettings.pauseOnLostFocus = false;
        if (BOOK) {
            if (server > 60) {
                book(mc, client++);
            }
            return;
        }
        if (TREEFARM) {
            treeFarmClient(mc);
            return;
        }
        if (LIVESTOCK) {
            livestockClient(mc);
            return;
        }
        client = mc.currentScreen instanceof GuiFactorySC ? client + 1 : client;
        boolean broken = server > 1110 && !ADV && !ELEC;
        if (server == (CHIPS ? 1660 : 860)) {
            shot = "0-world";
        }
        if (!(mc.currentScreen instanceof GuiFactorySC)) {
            if (server > 1200 && !ADV && !ELEC) {
                shot = server == 1215 ? "7-highlight" : shot;
            }
            if (server > 1260 && !ADV && !ELEC) {
                mc.shutdown();
            }
            return;
        }
        GuiFactorySC g = (GuiFactorySC) mc.currentScreen;
        int left = (g.width - ContainerFactorySC.W) / 2, top = (g.height - ContainerFactorySC.H) / 2;
        if (ADV || ELEC) {
            if (ADV) {
                shootAdv(g, left, top);
            } else if (CHEMADV) {
                shootChemAdv(g, left, top);
            } else if (CHEM) {
                shootChem(g, left, top);
            } else if (CHIPS) {
                shootChips(g, left, top);
            } else {
                shootElec(g, left, top);
            }
            return;
        }
        String[] names = {"1-chain", "2-store", "3-hatches", "4-modules", "5-build"};
        if (!broken) {
            int t = client / 20, k = client % 20;
            if (t < 5 && k == 2) {
                click(g, left + 18 + t * 61, top + 26);
            } else if (t < 5 && k == 15) {
                shot = names[t];
            } else if (client == 102) {
                click(g, left + 18, top + 26);
            } else if (client == 104) {
                click(g, left + 128, top + 90);                                // the washer, then the crusher by its tile
            } else if (client == 107) {
                shot = "8-zoom";
            } else if (client == 120) {
                shot = "8-washer";
            } else if (client == 122) {
                click(g, left + 30, top + 50);
            } else if (client == 130) {
                shot = "9-crusher";
            } else if (client == 132) {
                click(g, left + 180, top + 50);
            } else if (client == 140) {
                shot = "9-centrifuge";
            } else if (client == 142) {
                click(g, left + 250, top + 50);
            } else if (client == 150) {
                shot = "9-furnace";
            } else if (client == 152) {
                click(g, left + 30, top + 146);                                // back, then «До пыли», «До промытой руды», off
            } else if (client == 162 || client == 164) {
                click(g, left + 30, top + 146);
            } else if (client == 166) {
                click(g, left + 300, top + 186);
            } else if (client == 178) {
                shot = "10-off";
            } else if (client == 180) {
                mc.thePlayer.closeScreen();
                client = 1000;
            }
        } else if (client == 1010) {
            click(g, left + 18 + 4 * 61, top + 26);
        } else if (client == 1030) {
            shot = "6-broken";
        } else if (client == 1050) {
            click(g, left + 200, top + ContainerFactorySC.SCREEN_Y + ContainerFactorySC.SCREEN_H - 10);      // «Подсветить в мире»
        }
    }

    /** The book mode: each article of BOOK_SHOTS opened, scrolled and shot, 30 ticks apiece, then quit. */
    private void book(Minecraft mc, int t) {
        int i = t / 30, k = t % 30;
        if (i >= BOOK_SHOTS.length) {
            mc.shutdown();
            return;
        }
        if (k == 0) {
            com.sc.manual.BookEntry e = com.sc.manual.BookContent.byId(BOOK_SHOTS[i][0]);
            System.out.println("[SC-GUISHOT] article " + BOOK_SHOTS[i][0] + (e == null ? " MISSING" : ""));
            mc.displayGuiScreen(new com.sc.manual.GuiBook(e));
        } else if (k == 5 && mc.currentScreen instanceof com.sc.manual.GuiBook) {
            ReflectionHelper.setPrivateValue(com.sc.manual.GuiBook.class, (com.sc.manual.GuiBook) mc.currentScreen,
                    Integer.parseInt(BOOK_SHOTS[i][1]), "pageScroll");
        } else if (k == 20) {
            shot = "b" + (i < 10 ? "0" : "") + i + "-" + BOOK_SHOTS[i][0];
        }
    }

    /** The tree farm mode, server side: the farm facing the player, saplings, a few grown trees in its field, wood in the output. */
    private void treeFarmServer(EntityPlayerMP p, World w) {
        int lx = X + 2, lz = Z;
        if (server == 20) {
            w.setWorldTime(6000);
            p.playerNetServerHandler.setPlayerLocation(X + 2.5, Y, Z - 6.5, 0F, 15F);
            w.setBlock(lx, Y, lz, ModBlocks.treeFarm, 0, 3);
            com.sc.tileentity.TileEntityTreeFarmSC t = (com.sc.tileentity.TileEntityTreeFarmSC) w.getTileEntity(lx, Y, lz);
            t.setFacing(net.minecraftforge.common.util.ForgeDirection.NORTH);
            t.setInventorySlotContents(0, new ItemStack(Blocks.sapling, 40, 0));
            t.setInventorySlotContents(1, new ItemStack(Blocks.sapling, 24, 2));
            t.setInventorySlotContents(2, new ItemStack(Blocks.sapling, 12, 5));
            t.setInventorySlotContents(com.sc.tileentity.TileEntityTreeFarmSC.FIRST_FERT, new ItemStack(net.minecraft.init.Items.dye, 32, 15));
            t.setInventorySlotContents(com.sc.tileentity.TileEntityTreeFarmSC.FIRST_OUT, new ItemStack(Blocks.log, 64, 0));
            t.setInventorySlotContents(com.sc.tileentity.TileEntityTreeFarmSC.FIRST_OUT + 1, new ItemStack(Blocks.log, 23, 2));
            t.setInventorySlotContents(com.sc.tileentity.TileEntityTreeFarmSC.FIRST_OUT + 2, new ItemStack(net.minecraft.init.Items.apple, 5));
            t.setInventorySlotContents(com.sc.tileentity.TileEntityTreeFarmSC.FIRST_UPGRADE_SLOT, new ItemStack(com.sc.init.ModItems.upgrade, 1,
                    com.sc.machine.UpgradeType.FARM_RANGE.ordinal()));
            t.setInventorySlotContents(com.sc.tileentity.TileEntityTreeFarmSC.FIRST_UPGRADE_SLOT + 1, new ItemStack(com.sc.init.ModItems.upgrade, 1,
                    com.sc.machine.UpgradeType.TREE_SHEARS.ordinal()));
            t.setPowerOn(true);
        }
        com.sc.tileentity.TileEntityTreeFarmSC t = server > 20 && w.getTileEntity(lx, Y, lz) instanceof com.sc.tileentity.TileEntityTreeFarmSC
                ? (com.sc.tileentity.TileEntityTreeFarmSC) w.getTileEntity(lx, Y, lz) : null;
        if (t != null) {
            t.setEnergyStoredClient(14000);
        }
        if (server == 100 && t != null) {                                  // a few of the planted saplings grown, for the world shot
            for (int dx = -6; dx <= 6; dx += 4) {
                for (int dz = -2; dz <= 6; dz += 4) {
                    net.minecraft.block.Block b = w.getBlock(lx + dx, Y, lz + dz);
                    if (b instanceof net.minecraft.block.BlockSapling) {
                        ((net.minecraft.block.BlockSapling) b).func_149878_d(w, lx + dx, Y, lz + dz, w.rand);
                    }
                }
            }
            t.setPowerOn(false);                                           // the trees stay standing for the shot
        }
        if (server == 155 && t != null) {
            t.setPowerOn(true);
        }
        if (server == 160) {
            p.openGui(SCMod.instance, GuiHandlerSC.TREEFARM_GUI_ID, w, lx, Y, lz);
        }
    }

    /** The tree farm mode, client side: the world, the screen in each mode (real clicks), the field page, then quit. */
    private void treeFarmClient(Minecraft mc) {
        if (server == 140) {
            shot = "t0-world";
        }
        if (!(mc.currentScreen instanceof com.sc.inventory.GuiTreeFarmSC)) {
            return;
        }
        GuiScreen g = mc.currentScreen;
        int left = (g.width - com.sc.inventory.GuiBigSC.W) / 2, top = (g.height - com.sc.inventory.GuiBigSC.H) / 2;
        client++;
        if (client == 20) {
            shot = "t1-one";
        } else if (client == 22) {
            click(g, left + 12 + 42 + 20, top + 39);                         // «Полосы»
        } else if (client == 24) {
            click(g, left + 138 + 34, top + 45 + 6 * 9 + 4);                 // the rubber into the stripes
        } else if (client == 60) {
            shot = "t2-stripes";
        } else if (client == 62) {
            click(g, left + 12 + 84 + 20, top + 39);                         // «Доли»
        } else if (client == 100) {
            shot = "t3-shares";
        } else if (client == 102) {
            click(g, left + 138 + 16, top + 39);                             // «Поле»
        } else if (client == 104) {
            click(g, left + 194 + 6, top + 45 + 4);                          // X +
        } else if (client == 140) {
            shot = "t4-field";
        } else if (client == 160) {
            mc.shutdown();
        }
    }

    /** The livestock mode, server side: the controller facing the player, a few sheep, cows, pigs and chickens in its zone, feed. */    private void livestockServer(EntityPlayerMP p, World w) {
        int lx = X + 2, lz = Z;
        if (server == 20) {
            w.setWorldTime(6000);
            p.playerNetServerHandler.setPlayerLocation(X + 2.5, Y, Z - 3.5, 0F, 20F);
            w.setBlock(lx, Y, lz, ModBlocks.livestock, 0, 3);
            com.sc.tileentity.TileEntityLivestockSC t = (com.sc.tileentity.TileEntityLivestockSC) w.getTileEntity(lx, Y, lz);
            t.setFacing(net.minecraftforge.common.util.ForgeDirection.NORTH);
            t.setInventorySlotContents(0, new ItemStack(net.minecraft.init.Items.wheat, 48));
            t.setInventorySlotContents(1, new ItemStack(net.minecraft.init.Items.wheat, 20));
            t.setInventorySlotContents(3, new ItemStack(net.minecraft.init.Items.carrot, 16));
            t.setInventorySlotContents(com.sc.tileentity.TileEntityLivestockSC.SHEARS_SLOT, new ItemStack(net.minecraft.init.Items.shears));
            t.setInventorySlotContents(com.sc.tileentity.TileEntityLivestockSC.FIRST_OUT, new ItemStack(Blocks.wool, 23));
            t.setInventorySlotContents(com.sc.tileentity.TileEntityLivestockSC.FIRST_OUT + 1, new ItemStack(net.minecraft.init.Items.beef, 7));
            t.setInventorySlotContents(com.sc.tileentity.TileEntityLivestockSC.FIRST_OUT + 2, new ItemStack(net.minecraft.init.Items.leather, 4));
            t.setInventorySlotContents(com.sc.tileentity.TileEntityLivestockSC.FIRST_UPGRADE_SLOT, new ItemStack(com.sc.init.ModItems.upgrade, 1,
                    com.sc.machine.UpgradeType.FARM_RANGE.ordinal()));
            t.setPowerOn(true);
            net.minecraft.entity.passive.EntityAnimal[] herd = {new net.minecraft.entity.passive.EntitySheep(w), new net.minecraft.entity.passive.EntitySheep(w),
                    new net.minecraft.entity.passive.EntitySheep(w), new net.minecraft.entity.passive.EntitySheep(w), new net.minecraft.entity.passive.EntityCow(w),
                    new net.minecraft.entity.passive.EntityPig(w), new net.minecraft.entity.passive.EntityChicken(w)};
            for (int k = 0; k < herd.length; k++) {
                herd[k].setLocationAndAngles(lx - 3 + k, Y, lz + 3 + (k % 2), 180F, 0F);
                w.spawnEntityInWorld(herd[k]);
            }
        }
        if (server > 20 && w.getTileEntity(lx, Y, lz) instanceof com.sc.tileentity.TileEntityLivestockSC) {
            ((com.sc.tileentity.TileEntityLivestockSC) w.getTileEntity(lx, Y, lz)).setEnergyStoredClient(2600);
        }
        if (server == 160) {
            p.openGui(SCMod.instance, GuiHandlerSC.LIVESTOCK_GUI_ID, w, lx, Y, lz);
        }
    }

    /** The livestock mode, client side: the world, then the screen in each mode (real clicks on its buttons), then quit. */
    private void livestockClient(Minecraft mc) {
        if (server == 140) {
            shot = "l0-world";
        }
        if (!(mc.currentScreen instanceof com.sc.inventory.GuiLivestockSC)) {
            return;
        }
        GuiScreen g = mc.currentScreen;
        int left = (g.width - com.sc.inventory.GuiBigSC.W) / 2, top = (g.height - com.sc.inventory.GuiBigSC.H) / 2;
        client++;
        if (client == 2 || client == 4) {
            click(g, left + 200, top + 74);                                  // offset X +, twice
        } else if (client == 6) {
            click(g, left + 200, top + 51);                                  // limit +
        } else if (client == 20) {
            shot = "l1-sheep";
        } else if (client == 22) {
            click(g, left + 12 + 49 + 10, top + 39);                         // «Коровы»
        } else if (client == 60) {
            shot = "l2-cows";
        } else if (client == 62) {
            click(g, left + 12 + 98 + 10, top + 39);                         // «Свиньи»
        } else if (client == 64) {
            click(g, left + 178, top + 109);                                 // «Показать»
        } else if (client == 100) {
            shot = "l3-pigs";
        } else if (client == 102) {
            click(g, left + 12 + 147 + 10, top + 39);                        // «Куры»
        } else if (client == 140) {
            shot = "l4-chickens";
        } else if (client == 160) {
            mc.shutdown();
        }
    }

    private static void click(GuiScreen g, int x, int y) {
        try {
            ReflectionHelper.findMethod(GuiScreen.class, g, new String[]{"mouseClicked", "func_73864_a"}, int.class, int.class, int.class)
                    .invoke(g, x, y, 0);
        } catch (Exception ex) {
            ex.printStackTrace();
        }
    }

    @SubscribeEvent
    public void onRender(TickEvent.RenderTickEvent e) {
        if (e.phase == TickEvent.Phase.END && shot != null) {
            Minecraft mc = Minecraft.getMinecraft();
            ScreenShotHelper.saveScreenshot(mc.mcDataDir, shot + ".png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            System.out.println("[SC-GUISHOT] " + shot);
            shot = null;
        }
    }
}
