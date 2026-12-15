package com.sc.client;

import com.sc.machine.ReplicatorCatalogSC;
import com.sc.tileentity.TileEntityReplicatorSC;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import org.lwjgl.opengl.GL11;

/**
 * TESR for the Silicon Age Replicator.
 *
 * Local coordinate space (after block-center translate + facing rotation):
 *   +Z = outward, straight out of the chamber window (block front face is z = +0.5)
 *   x in [-0.5 .. 0.5] (left/right), y in [-0.5 .. 0.5] (down/up)
 *
 * All holographic geometry lives in the thin slab z = 0.502 .. 0.57 so it is always
 * in front of the opaque machine cube: no z-fighting, never hidden behind solid faces.
 */
@SideOnly(Side.CLIENT)
public class ReplicatorRendererSC extends TileEntitySpecialRenderer
{
    /* ------------------------------------------------------------------ */
    /* Constants                                                          */
    /* ------------------------------------------------------------------ */

    private static final float MATTER_FULL = 64000.0F;

    /** Z planes, all just in front of the block front face (z = +0.5). */
    private static final float Z_PANEL = 0.5020F;
    private static final float Z_BARS = 0.5035F;
    private static final float Z_GLASS = 0.5060F;
    private static final float Z_BEAMS = 0.5090F;
    private static final float Z_ITEM = 0.5600F;

    /** Chamber window rectangle (local XY). */
    private static final float WIN_X = 0.30F;
    private static final float WIN_Y = 0.32F;

    /** Matter level bars on the left / right front bevels. */
    private static final float BAR_X_IN = 0.38F;
    private static final float BAR_W = 0.06F;
    private static final float BAR_Y = 0.30F;

    /** Scanner emitter strips (top / bottom). */
    private static final float EMIT_X = 0.26F;
    private static final float EMIT_Y = 0.30F;

    private static final float TWO_PI = 6.2831855F;

    /* ------------------------------------------------------------------ */
    /* State                                                              */
    /* ------------------------------------------------------------------ */

    private RenderItem itemRenderer;
    private EntityItem ghostItem;
    private World ghostWorld;

    /* ------------------------------------------------------------------ */
    /* Entry point                                                        */
    /* ------------------------------------------------------------------ */

    @Override
    public void renderTileEntityAt(TileEntity tileentity, double x, double y, double z, float partialTicks)
    {
        if (!(tileentity instanceof TileEntityReplicatorSC))
        {
            return;
        }

        TileEntityReplicatorSC te = (TileEntityReplicatorSC) tileentity;

        int state = te.getState();
        int progress = te.getProgressPct();
        int matter = te.getMatterAmount();
        String key = te.getActiveKey();

        if (progress < 0)
        {
            progress = 0;
        }
        if (progress > 100)
        {
            progress = 100;
        }

        ItemStack preview = null;
        if (key != null && key.length() > 0)
        {
            preview = ReplicatorCatalogSC.stackFromKey(key);
        }

        float animT = 0.0F;
        World world = te.getWorldObj();
        if (world != null)
        {
            animT = (float) (world.getTotalWorldTime() % 72000L) + partialTicks;
        }

        Tessellator tes = Tessellator.instance;

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT
                | GL11.GL_LIGHTING_BIT | GL11.GL_CURRENT_BIT);
        GL11.glPushMatrix();
        GL11.glTranslated(x + 0.5D, y + 0.5D, z + 0.5D);
        GL11.glRotatef(facingAngle(te.getFacing()), 0.0F, 1.0F, 0.0F);

        /* ---- our own state: unlit, untextured, blended, no depth writes ---- */
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glDepthMask(false);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);

        /* ---- 0. dark chamber panel + window frame (always) ---- */
        renderChamberPanel(tes, state);

        /* ---- 1. side matter level bars (always) ---- */
        renderMatterBars(tes, matter, animT, state != TileEntityReplicatorSC.STATE_IDLE);

        /* ---- 2. per-state glow geometry ---- */
        if (state == TileEntityReplicatorSC.STATE_SCAN)
        {
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
            renderScanBeams(tes, animT);
            renderScanLine(tes, animT);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        }
        else if (state == TileEntityReplicatorSC.STATE_REPLICATE)
        {
            renderConduits(tes, animT);

            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
            renderEnergyArcs(tes, animT);
            renderItemHalo(tes, 0.0F, 0.0F, Z_ITEM - 0.012F, haloRadius(progress), animT);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        }
        else
        {
            renderIdleFrame(tes, animT);
        }

        /* ---- 3. floating rotating 3D item hologram ---- */
        if (preview != null)
        {
            if (state == TileEntityReplicatorSC.STATE_SCAN)
            {
                float bob = (float) Math.sin(animT * 0.18F) * 0.032F;
                float yaw = animT * 3.2F;
                renderHologramItem(te, preview, 0.0F, bob, Z_ITEM, 0.42F, yaw);
            }
            else if (state == TileEntityReplicatorSC.STATE_REPLICATE)
            {
                float bob = (float) Math.sin(animT * 0.22F) * 0.022F;
                float yaw = animT * 2.4F;
                float scale = 0.35F + 0.45F * ((float) progress / 100.0F);
                renderHologramItem(te, preview, 0.0F, bob, Z_ITEM, scale, yaw);
            }
            else
            {
                /* IDLE: dim miniature preview so the configured structure is readable at a glance */
                float bob = (float) Math.sin(animT * 0.12F) * 0.014F;
                float yaw = animT * 1.6F;
                renderHologramItem(te, preview, 0.0F, bob, Z_ITEM, 0.35F, yaw);
            }
        }

        /* ---- restore every state we touched ---- */
        GL11.glPopMatrix();
        GL11.glPopAttrib();
    }

    /* ------------------------------------------------------------------ */
    /* Facing                                                             */
    /* ------------------------------------------------------------------ */

    /**
     * Y rotation so that local +Z points along the given facing.
     * In Minecraft +Z is SOUTH, +X is EAST, -Z is NORTH, -X is WEST.
     */
    private static float facingAngle(ForgeDirection dir)
    {
        if (dir == ForgeDirection.SOUTH)
        {
            return 0.0F;
        }
        if (dir == ForgeDirection.EAST)
        {
            return 90.0F;
        }
        if (dir == ForgeDirection.NORTH)
        {
            return 180.0F;
        }
        if (dir == ForgeDirection.WEST)
        {
            return 270.0F;
        }
        return 0.0F;
    }

    /* ------------------------------------------------------------------ */
    /* 0. Chamber panel                                                   */
    /* ------------------------------------------------------------------ */

    private void renderChamberPanel(Tessellator tes, int state)
    {
        /* dark glass interior so the hologram reads against it */
        GL11.glColor4f(0.03F, 0.06F, 0.10F, 0.55F);
        drawRectXY(tes, -WIN_X, -WIN_Y, WIN_X, WIN_Y, Z_GLASS);

        /* mood tint that follows the machine state */
        float gr;
        float gg;
        float gb;
        float ga;

        if (state == TileEntityReplicatorSC.STATE_SCAN)
        {
            gr = 0.33F;
            gg = 0.90F;
            gb = 1.00F;
            ga = 0.10F;
        }
        else if (state == TileEntityReplicatorSC.STATE_REPLICATE)
        {
            gr = 0.82F;
            gg = 0.38F;
            gb = 1.00F;
            ga = 0.13F;
        }
        else
        {
            gr = 0.42F;
            gg = 0.52F;
            gb = 0.95F;
            ga = 0.06F;
        }

        GL11.glColor4f(gr, gg, gb, ga);
        drawRectXY(tes, -WIN_X + 0.018F, -WIN_Y + 0.018F, WIN_X - 0.018F, WIN_Y - 0.018F, Z_GLASS + 0.0010F);

        /* thin metal window frame */
        float t = 0.014F;
        GL11.glColor4f(0.45F, 0.50F, 0.66F, 0.55F);
        tes.startDrawingQuads();
        addRect(tes, -WIN_X - t, WIN_Y, WIN_X + t, WIN_Y + t, Z_GLASS + 0.0020F);
        addRect(tes, -WIN_X - t, -WIN_Y - t, WIN_X + t, -WIN_Y, Z_GLASS + 0.0020F);
        addRect(tes, -WIN_X - t, -WIN_Y, -WIN_X, WIN_Y, Z_GLASS + 0.0020F);
        addRect(tes, WIN_X, -WIN_Y, WIN_X + t, WIN_Y, Z_GLASS + 0.0020F);
        tes.draw();
    }

    /* ------------------------------------------------------------------ */
    /* 1. Matter level bars                                               */
    /* ------------------------------------------------------------------ */

    private void renderMatterBars(Tessellator tes, int matter, float animT, boolean active)
    {
        float frac = (float) matter / MATTER_FULL;
        if (frac < 0.0F)
        {
            frac = 0.0F;
        }
        if (frac > 1.0F)
        {
            frac = 1.0F;
        }

        float pulse = 1.0F;
        if (active)
        {
            pulse = 0.78F + 0.22F * (float) Math.sin(animT * 0.22F);
        }

        float yBot = -BAR_Y;
        float yTop = BAR_Y;
        float height = yTop - yBot;
        float fillH = height * frac;

        for (int side = 0; side < 2; side++)
        {
            float x0 = (side == 0) ? (-BAR_X_IN - BAR_W) : BAR_X_IN;
            float x1 = x0 + BAR_W;

            /* soft outer glow halo */
            GL11.glColor4f(0.62F, 0.22F, 0.95F, 0.18F * pulse);
            drawRectXY(tes, x0 - 0.022F, yBot - 0.020F, x1 + 0.022F, yTop + 0.020F, Z_BARS - 0.0010F);

            /* empty track */
            GL11.glColor4f(0.10F, 0.04F, 0.16F, 0.60F);
            drawRectXY(tes, x0, yBot, x1, yTop, Z_BARS);

            if (fillH > 0.024F)
            {
                float yFillTop = yBot + fillH;

                /* filled part: bright magenta-purple 0xC85AFF */
                GL11.glColor4f(0.784F * pulse, 0.353F * pulse, 1.0F, 0.90F);
                drawRectXY(tes, x0 + 0.008F, yBot + 0.008F, x1 - 0.008F, yFillTop - 0.008F, Z_BARS + 0.0015F);

                /* brighter inner core */
                if (fillH > 0.060F)
                {
                    float core = 0.78F * pulse + 0.10F;
                    GL11.glColor4f(1.0F, core, 1.0F, 0.60F);
                    drawRectXY(tes, x0 + 0.023F, yBot + 0.016F, x1 - 0.023F, yFillTop - 0.016F, Z_BARS + 0.0030F);
                }
            }
        }
    }

    /* ------------------------------------------------------------------ */
    /* 2a. SCAN : laser pyramid + sweeping scan line                      */
    /* ------------------------------------------------------------------ */

    private void renderScanBeams(Tessellator tes, float animT)
    {
        float pulse = 0.55F + 0.45F * (float) Math.sin(animT * 0.35F);
        if (pulse < 0.0F)
        {
            pulse = 0.0F;
        }
        if (pulse > 1.0F)
        {
            pulse = 1.0F;
        }

        float apexX = 0.0F;
        float apexY = 0.0F;
        float apexZ = Z_ITEM;

        int strips = 7;

        /* wide, faint beam pyramid from top and bottom emitter strips to the item */
        GL11.glColor4f(0.33F, 0.90F, 1.0F, 0.07F + 0.09F * pulse);
        tes.startDrawing(GL11.GL_TRIANGLES);
        for (int i = 0; i < strips; i++)
        {
            float xa = -EMIT_X + 2.0F * EMIT_X * (float) i / (float) strips;
            float xb = -EMIT_X + 2.0F * EMIT_X * (float) (i + 1) / (float) strips;

            /* top emitter -> apex */
            tes.addVertex(xa, EMIT_Y, Z_BEAMS);
            tes.addVertex(xb, EMIT_Y, Z_BEAMS);
            tes.addVertex(apexX, apexY, apexZ);

            /* bottom emitter -> apex */
            tes.addVertex(xa, -EMIT_Y, Z_BEAMS);
            tes.addVertex(xb, -EMIT_Y, Z_BEAMS);
            tes.addVertex(apexX, apexY, apexZ);
        }
        tes.draw();

        /* bright narrow core beams */
        GL11.glColor4f(0.75F, 0.98F, 1.0F, 0.28F + 0.35F * pulse);
        tes.startDrawing(GL11.GL_TRIANGLES);
        for (int i = 0; i < 3; i++)
        {
            float xa = -0.070F + 0.140F * (float) i / 3.0F;
            float xb = -0.070F + 0.140F * (float) (i + 1) / 3.0F;

            tes.addVertex(xa, EMIT_Y, Z_BEAMS + 0.0020F);
            tes.addVertex(xb, EMIT_Y, Z_BEAMS + 0.0020F);
            tes.addVertex(apexX, apexY, apexZ);

            tes.addVertex(xa, -EMIT_Y, Z_BEAMS + 0.0020F);
            tes.addVertex(xb, -EMIT_Y, Z_BEAMS + 0.0020F);
            tes.addVertex(apexX, apexY, apexZ);
        }
        tes.draw();

        /* glowing emitter strips themselves */
        GL11.glColor4f(0.55F, 0.95F, 1.0F, 0.55F + 0.35F * pulse);
        tes.startDrawingQuads();
        addRect(tes, -EMIT_X - 0.02F, EMIT_Y - 0.012F, EMIT_X + 0.02F, EMIT_Y + 0.012F, Z_BEAMS);
        addRect(tes, -EMIT_X - 0.02F, -EMIT_Y - 0.012F, EMIT_X + 0.02F, -EMIT_Y + 0.012F, Z_BEAMS);
        tes.draw();
    }

    private void renderScanLine(Tessellator tes, float animT)
    {
        float y = WIN_Y * (float) Math.sin(animT * 0.15F);
        float halfX = WIN_X - 0.015F;

        /* wide soft band */
        GL11.glColor4f(0.33F, 0.90F, 1.0F, 0.12F);
        drawRectXY(tes, -halfX, y - 0.038F, halfX, y + 0.038F, Z_GLASS + 0.0040F);

        /* core line */
        GL11.glColor4f(0.80F, 0.99F, 1.0F, 0.75F);
        drawRectXY(tes, -halfX, y - 0.006F, halfX, y + 0.006F, Z_GLASS + 0.0050F);
    }

    /* ------------------------------------------------------------------ */
    /* 2b. REPLICATE : conduits, energy arcs, item halo                   */
    /* ------------------------------------------------------------------ */

    private void renderConduits(Tessellator tes, float animT)
    {
        float yBot = -BAR_Y;
        float yTop = BAR_Y;
        float height = yTop - yBot;
        int segs = 7;

        for (int side = 0; side < 2; side++)
        {
            float x0 = (side == 0) ? (-BAR_X_IN - BAR_W) : BAR_X_IN;
            float x1 = x0 + BAR_W;
            float z = Z_BARS + 0.0040F;

            /* conduit trough */
            GL11.glColor4f(0.80F, 0.36F, 1.0F, 0.16F);
            drawRectXY(tes, x0, yBot, x1, yTop, z);

            /* pulsing liquid energy blobs scrolling upward */
            for (int i = 0; i < segs; i++)
            {
                float p = ((animT * 0.045F) + (float) i / (float) segs) % 1.0F;
                float bri = (float) Math.sin(p * (float) Math.PI);

                float ys = yBot + height * p;
                float ye = ys + (height / (float) segs) * 0.80F;
                if (ys > yTop)
                {
                    ys = yTop;
                }
                if (ye > yTop)
                {
                    ye = yTop;
                }
                if (ye - ys < 0.010F)
                {
                    continue;
                }

                float alpha = 0.20F + 0.62F * bri;
                GL11.glColor4f(0.93F, 0.25F + 0.50F * bri, 1.0F, alpha);
                drawRectXY(tes, x0 + 0.010F, ys, x1 - 0.010F, ye, z + 0.0015F);
            }
        }
    }

    private void renderEnergyArcs(Tessellator tes, float animT)
    {
        float radius = 0.365F;
        int arcs = 3;
        int segs = 6;
        float span = 0.95F;
        float z = Z_GLASS + 0.0060F;

        for (int a = 0; a < arcs; a++)
        {
            float base = animT * 0.05F + (float) a * (TWO_PI / (float) arcs);
            float blend = 0.5F + 0.5F * (float) Math.sin(animT * 0.11F + (float) a * 1.7F);

            /* violet (1) <-> cyan (0) */
            float cr = 0.82F * blend + 0.33F * (1.0F - blend);
            float cg = 0.38F * blend + 0.90F * (1.0F - blend);
            float cb = 1.0F;
            float alpha = 0.18F + 0.35F * (float) Math.abs(Math.sin(animT * 0.13F + (float) a));

            GL11.glColor4f(cr, cg, cb, alpha);
            tes.startDrawingQuads();

            for (int s = 0; s < segs; s++)
            {
                float a0 = base + span * (float) s / (float) segs;
                float a1 = base + span * (float) (s + 1) / (float) segs;

                /* tapered half-width, so each arc is thin at both ends */
                float w0 = 0.011F * (float) Math.sin(Math.PI * ((float) s + 0.5F) / (float) segs);
                float w1 = 0.011F * (float) Math.sin(Math.PI * ((float) s + 1.5F) / (float) segs);

                float cos0 = (float) Math.cos(a0);
                float sin0 = (float) Math.sin(a0);
                float cos1 = (float) Math.cos(a1);
                float sin1 = (float) Math.sin(a1);

                tes.addVertex((radius - w0) * cos0, (radius - w0) * sin0, z);
                tes.addVertex((radius + w0) * cos0, (radius + w0) * sin0, z);
                tes.addVertex((radius + w1) * cos1, (radius + w1) * sin1, z);
                tes.addVertex((radius - w1) * cos1, (radius - w1) * sin1, z);
            }

            tes.draw();
        }
    }

    private float haloRadius(int progress)
    {
        float scale = 0.35F + 0.45F * ((float) progress / 100.0F);
        return 0.16F + 0.30F * scale;
    }

    private void renderItemHalo(Tessellator tes, float cx, float cy, float cz, float radius, float animT)
    {
        float pulse = 0.80F + 0.20F * (float) Math.sin(animT * 0.30F);

        GL11.glColor4f(0.78F, 0.40F, 1.0F, 0.09F * pulse);
        drawDiamond(tes, cx, cy, cz, radius * 1.45F);

        GL11.glColor4f(0.86F, 0.52F, 1.0F, 0.14F * pulse);
        drawDiamond(tes, cx, cy, cz, radius * 1.00F);

        GL11.glColor4f(0.96F, 0.72F, 1.0F, 0.20F * pulse);
        drawDiamond(tes, cx, cy, cz, radius * 0.58F);
    }

    /* ------------------------------------------------------------------ */
    /* 2c. IDLE : dim preview brackets                                    */
    /* ------------------------------------------------------------------ */

    private void renderIdleFrame(Tessellator tes, float animT)
    {
        float pulse = 0.62F + 0.24F * (float) Math.sin(animT * 0.08F);
        float t = 0.012F;
        float len = 0.095F;
        float z = Z_GLASS + 0.0040F;

        /* subtle inner scan grid line so the window reads as "standby" */
        GL11.glColor4f(0.42F, 0.52F, 0.95F, 0.10F * pulse);
        drawRectXY(tes, -WIN_X + 0.020F, -WIN_Y + 0.020F, WIN_X - 0.020F, WIN_Y - 0.020F, Z_GLASS + 0.0025F);

        /* four corner brackets */
        GL11.glColor4f(0.46F, 0.56F, 0.98F, 0.55F * pulse);
        tes.startDrawingQuads();

        /* top-left */
        addRect(tes, -WIN_X, WIN_Y - t, -WIN_X + len, WIN_Y, z);
        addRect(tes, -WIN_X, WIN_Y - len, -WIN_X + t, WIN_Y, z);
        /* top-right */
        addRect(tes, WIN_X - len, WIN_Y - t, WIN_X, WIN_Y, z);
        addRect(tes, WIN_X - t, WIN_Y - len, WIN_X, WIN_Y, z);
        /* bottom-left */
        addRect(tes, -WIN_X, -WIN_Y, -WIN_X + len, -WIN_Y + t, z);
        addRect(tes, -WIN_X, -WIN_Y, -WIN_X + t, -WIN_Y + len, z);
        /* bottom-right */
        addRect(tes, WIN_X - len, -WIN_Y, WIN_X, -WIN_Y + t, z);
        addRect(tes, WIN_X - t, -WIN_Y, WIN_X, -WIN_Y + len, z);

        tes.draw();
    }

    /* ------------------------------------------------------------------ */
    /* 3. Floating rotating 3D item hologram                              */
    /* ------------------------------------------------------------------ */

    private RenderItem getItemRenderer()
    {
        if (this.itemRenderer == null)
        {
            this.itemRenderer = RenderItem.getInstance();
        }
        return this.itemRenderer;
    }

    private EntityItem getGhost(World world)
    {
        if (world == null)
        {
            return null;
        }
        if (this.ghostItem == null || this.ghostWorld != world)
        {
            this.ghostWorld = world;
            this.ghostItem = new EntityItem(world);
            this.ghostItem.setPosition(0.0D, 0.0D, 0.0D);
            this.ghostItem.hoverStart = 0.0F;
            this.ghostItem.ticksExisted = 0;
            this.ghostItem.rotationYaw = 0.0F;
            this.ghostItem.prevRotationYaw = 0.0F;
        }
        this.ghostItem.hoverStart = 0.0F;
        return this.ghostItem;
    }

    /**
     * Renders the given stack as a floating, rotating 3D hologram at the local offset.
     */
    private void renderHologramItem(TileEntityReplicatorSC te, ItemStack stack, float offX, float offY, float offZ,
            float scale, float yawDeg)
    {
        if (stack == null)
        {
            return;
        }

        RenderItem renderer = getItemRenderer();
        if (renderer == null)
        {
            return;
        }

        EntityItem ghost = getGhost(te.getWorldObj());
        if (ghost == null)
        {
            return;
        }

        ItemStack display = stack;
        if (display.stackSize != 1)
        {
            display = stack.copy();
            display.stackSize = 1;
        }
        ghost.setEntityItemStack(display);

        GL11.glPushMatrix();
        GL11.glTranslated(offX, offY, offZ);
        GL11.glRotatef(yawDeg, 0.0F, 1.0F, 0.0F);
        GL11.glScalef(scale, scale, scale);

        /* the entity renderer needs texturing, lighting and depth writes */
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_LIGHTING);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glDepthMask(true);
        RenderHelper.enableStandardItemLighting();

        boolean prevInFrame = renderer.renderInFrame;
        renderer.renderInFrame = true;
        try
        {
            RenderManager.instance.renderEntityWithPosYaw(ghost, 0.0D, 0.0D, 0.0D, 0.0F, 0.0F);
        }
        finally
        {
            renderer.renderInFrame = prevInFrame;
        }

        RenderHelper.disableStandardItemLighting();
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glDepthMask(false);

        GL11.glPopMatrix();

        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /* ------------------------------------------------------------------ */
    /* Tessellator helpers (always called with untextured, colored quads)  */
    /* ------------------------------------------------------------------ */

    private static void addRect(Tessellator tes, float x0, float y0, float x1, float y1, float z)
    {
        tes.addVertex(x0, y0, z);
        tes.addVertex(x1, y0, z);
        tes.addVertex(x1, y1, z);
        tes.addVertex(x0, y1, z);
    }

    private static void drawRectXY(Tessellator tes, float x0, float y0, float x1, float y1, float z)
    {
        tes.startDrawingQuads();
        addRect(tes, x0, y0, x1, y1, z);
        tes.draw();
    }

    private static void drawDiamond(Tessellator tes, float cx, float cy, float cz, float r)
    {
        tes.startDrawingQuads();
        tes.addVertex(cx, cy + r, cz);
        tes.addVertex(cx + r * 0.80F, cy, cz);
        tes.addVertex(cx, cy - r, cz);
        tes.addVertex(cx - r * 0.80F, cy, cz);
        tes.draw();
    }
}
