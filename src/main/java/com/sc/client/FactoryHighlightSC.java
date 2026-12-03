package com.sc.client;

import java.lang.ref.WeakReference;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.common.MinecraftForge;

/**
 * The Ore Processing Plant's «Показать» / «Подсветить в мире»: blocks outlined in the world for a few seconds, seen through walls
 * (a hatch blue, the wrong blocks of the box red) - BridgeHighlightSC's way, for several blocks at once.
 */
public final class FactoryHighlightSC {

    private static int[][] blocks;
    private static int colour;
    private static long until;
    private static WeakReference<World> world;

    private FactoryHighlightSC() {
    }

    public static void register() {
        MinecraftForge.EVENT_BUS.register(new FactoryHighlightSC());
    }

    /** `at`: x, y, z of each block; `argb` the outline's colour; for `ticks`. */
    public static void set(int[][] at, int argb, int ticks) {
        if (at == null || at.length == 0) {
            return;
        }
        blocks = at.clone();
        colour = argb;
        until = System.currentTimeMillis() + Math.max(1, ticks) * 50L;
        world = new WeakReference<World>(Minecraft.getMinecraft().theWorld);
    }

    @SubscribeEvent
    public void render(RenderWorldLastEvent e) {
        if (blocks == null) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (System.currentTimeMillis() > until || mc.theWorld == null || world == null || world.get() != mc.theWorld) {
            blocks = null;
            world = null;
            return;
        }
        EntityLivingBase v = mc.renderViewEntity;
        if (v == null) {
            return;
        }
        double px = v.lastTickPosX + (v.posX - v.lastTickPosX) * e.partialTicks;
        double py = v.lastTickPosY + (v.posY - v.lastTickPosY) * e.partialTicks;
        double pz = v.lastTickPosZ + (v.posZ - v.lastTickPosZ) * e.partialTicks;
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_LINE_BIT);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glLineWidth(3F);
        float a = 0.8F + 0.2F * (float) Math.sin(System.currentTimeMillis() / 150.0);
        GL11.glColor4f(((colour >> 16) & 255) / 255F, ((colour >> 8) & 255) / 255F, (colour & 255) / 255F, a);
        for (int[] p : blocks) {
            AxisAlignedBB box = AxisAlignedBB.getBoundingBox(p[0] - 0.02, p[1] - 0.02, p[2] - 0.02, p[0] + 1.02, p[1] + 1.02, p[2] + 1.02)
                    .getOffsetBoundingBox(-px, -py, -pz);
            RenderGlobal.drawOutlinedBoundingBox(box, -1);
        }
        GL11.glPopAttrib();
        GL11.glColor4f(1F, 1F, 1F, 1F);
    }
}
