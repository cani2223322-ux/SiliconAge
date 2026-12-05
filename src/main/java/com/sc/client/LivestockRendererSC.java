package com.sc.client;

import org.lwjgl.opengl.GL11;

import com.sc.tileentity.TileEntityLivestockSC;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntity;

/**
 * The Livestock Controller's zone (2026-12-05): after «Показать» a green laser frame - the box's edges as dashes running round it,
 * a faint grid on the floor - for SHOW_TICKS, seen only by the player who switched it on (as the quarry's area lines).
 */
public class LivestockRendererSC extends TileEntitySpecialRenderer {

    private static final int GREEN = 0x5AE66E;

    @Override
    public void renderTileEntityAt(TileEntity te, double x, double y, double z, float partial) {
        if (!(te instanceof TileEntityLivestockSC) || !((TileEntityLivestockSC) te).frameFor(Minecraft.getMinecraft().thePlayer)) {
            return;
        }
        int[] a = ((TileEntityLivestockSC) te).shownZone();
        double time = (te.getWorldObj().getTotalWorldTime() + partial) / 20.0;
        GL11.glPushMatrix();
        GL11.glTranslated(x - te.xCoord, y - te.yCoord, z - te.zCoord);
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_LINE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        GL11.glDepthMask(false);
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240F, 240F);
        double x0 = a[0], y0 = a[1], z0 = a[2], x1 = a[3] + 1, y1 = a[4] + 1, z1 = a[5] + 1;
        double[][] c = {{x0, z0}, {x1, z0}, {x1, z1}, {x0, z1}};
        GL11.glLineWidth(2.5F);
        for (int i = 0; i < 4; i++) {
            double[] p = c[i], n = c[(i + 1) % 4];
            edge(p[0], y1, p[1], n[0], y1, n[1], 0.9F, time);
            edge(p[0], y0, p[1], n[0], y0, n[1], 0.6F, time);
            edge(p[0], y1, p[1], p[0], y0, p[1], 0.7F, time);
        }
        GL11.glLineWidth(1F);                               // the floor's grid, faint
        color(0.18F);
        GL11.glBegin(GL11.GL_LINES);
        for (double gx = x0; gx <= x1 + 0.001; gx += 1) {
            GL11.glVertex3d(gx, y0 + 0.02, z0);
            GL11.glVertex3d(gx, y0 + 0.02, z1);
        }
        for (double gz = z0; gz <= z1 + 0.001; gz += 1) {
            GL11.glVertex3d(x0, y0 + 0.02, gz);
            GL11.glVertex3d(x1, y0 + 0.02, gz);
        }
        GL11.glEnd();
        GL11.glPopAttrib();
        GL11.glPopMatrix();
    }

    private static void color(float alpha) {
        GL11.glColor4f((GREEN >> 16 & 255) / 255F, (GREEN >> 8 & 255) / 255F, (GREEN & 255) / 255F, alpha);
    }

    /** A laser edge as dashes running along it (half a block on, half off). */
    private static void edge(double ax, double ay, double az, double bx, double by, double bz, float alpha, double time) {
        double len = Math.sqrt((bx - ax) * (bx - ax) + (by - ay) * (by - ay) + (bz - az) * (bz - az));
        if (len < 0.01) {
            return;
        }
        color(alpha);
        GL11.glBegin(GL11.GL_LINES);
        double shift = (time * 1.5) % 1.0;
        for (double s = shift - 1; s < len; s += 1.0) {
            double s0 = Math.max(0, s), s1 = Math.min(len, s + 0.5);
            if (s1 <= s0) {
                continue;
            }
            GL11.glVertex3d(ax + (bx - ax) * s0 / len, ay + (by - ay) * s0 / len, az + (bz - az) * s0 / len);
            GL11.glVertex3d(ax + (bx - ax) * s1 / len, ay + (by - ay) * s1 / len, az + (bz - az) * s1 / len);
        }
        GL11.glEnd();
    }
}
