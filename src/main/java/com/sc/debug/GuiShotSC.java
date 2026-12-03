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

    private boolean opened;
    private int menuTicks, server, client;
    private String shot;

    private GuiShotSC() {
    }

    public static boolean wanted() {
        return Boolean.getBoolean("sc.guishot");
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
        TileEntityFactorySC c = server > 20 && w.getTileEntity(X + 2, Y + 1, Z) instanceof TileEntityFactorySC
                ? (TileEntityFactorySC) w.getTileEntity(X + 2, Y + 1, Z) : null;
        if (server == 20) {
            w.setWorldTime(6000);
            p.playerNetServerHandler.setPlayerLocation(X + 2.5, Y, Z - 4.5, 0F, 5F);
            build(w);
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
        } else if (server == 900) {
            open(p);
        } else if (server == 1100) {
            w.setBlockToAir(X + 4, Y + 2, Z);
        } else if (server == 1140) {
            open(p);
        }
        if (c != null && server > 40) {
            c.setEnergyStoredClient(26000);
            c.fillInput(new FluidStack(FluidRegistry.WATER, 1000), true);
        }
    }

    private static void open(EntityPlayerMP p) {
        p.openGui(SCMod.instance, GuiHandlerSC.FACTORY_GUI_ID, p.worldObj, X + 2, Y + 1, Z);
    }

    private static void build(World w) {
        for (int x = X; x <= X + 4; x++) {
            for (int y = Y; y <= Y + 2; y++) {
                for (int z = Z; z <= Z + 4; z++) {
                    boolean shell = x == X || x == X + 4 || y == Y || y == Y + 2 || z == Z || z == Z + 4;
                    w.setBlock(x, y, z, shell ? ModBlocks.factory : Blocks.air, 0, 3);
                }
            }
        }
        w.setBlock(X + 2, Y + 1, Z, ModBlocks.factory, BlockFactorySC.CONTROLLER, 3);
        w.setBlock(X + 1, Y + 1, Z, ModBlocks.factory, BlockFactorySC.ITEM_HATCH, 3);
        w.setBlock(X + 3, Y + 1, Z, ModBlocks.factory, BlockFactorySC.FLUID_HATCH, 3);
        w.setBlock(X + 2, Y + 2, Z, ModBlocks.factory, BlockFactorySC.VENT, 3);
        w.setBlock(X + 4, Y + 1, Z + 2, ModBlocks.factory, BlockFactorySC.SOCKET, 3);
        machine(w, MachineType.CRUSHER, 1, 1);
        machine(w, MachineType.CRUSHER, 2, 1);
        machine(w, MachineType.ORE_WASHER, 3, 1);
        machine(w, MachineType.CENTRIFUGE, 1, 2);
        machine(w, MachineType.ELECTRIC_FURNACE, 2, 3);
        ((TileEntityFactorySC) w.getTileEntity(X + 2, Y + 1, Z)).setFacing(2);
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
        client = mc.currentScreen instanceof GuiFactorySC ? client + 1 : client;
        boolean broken = server > 1110;
        if (server == 860) {
            shot = "0-world";
        }
        if (!(mc.currentScreen instanceof GuiFactorySC)) {
            if (server > 1200) {
                shot = server == 1215 ? "7-highlight" : shot;
            }
            if (server > 1260) {
                mc.shutdown();
            }
            return;
        }
        GuiFactorySC g = (GuiFactorySC) mc.currentScreen;
        int left = (g.width - ContainerFactorySC.W) / 2, top = (g.height - ContainerFactorySC.H) / 2;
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
