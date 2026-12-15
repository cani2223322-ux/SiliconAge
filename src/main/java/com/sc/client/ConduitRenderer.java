package com.sc.client;

import org.lwjgl.opengl.GL11;

import com.sc.block.BlockConduitSC;
import com.sc.block.BlockItemTubeSC;
import com.sc.block.BlockPipeSC;
import com.sc.conduit.ConduitKind;
import com.sc.conduit.ConduitMode;
import com.sc.conduit.MeConduitBridgeSC;
import com.sc.tileentity.TileEntityConduitBundleSC;

import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

/**
 * Draws conduit bundles the Ender IO way: every conduit is a thin tube whose texture runs along
 * its length (the coloured stripe follows the conduit round corners), a core where its arms meet,
 * a dark connector plate where it plugs into a machine / tank / chest (orange-rimmed when it
 * extracts, blue when it inserts, green for a pipe's or tube's in / out), and a pipe shows the fluid inside through its glass.
 * Also draws the cable / pipe / tube items (a short straight run with its core).
 */
public class ConduitRenderer implements ISimpleBlockRenderingHandler {

    private static final float CONNECTOR_DEPTH = 0.0625F;
    private static final float CONNECTOR_MARGIN = 0.0625F;
    /** Fluid sits this far inside the pipe's glass. */
    private static final float FLUID_INSET = 0.015625F;

    private final int renderId;

    public ConduitRenderer(int renderId) {
        this.renderId = renderId;
    }

    // ------------------------------------------------------------------ world

    @Override
    public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId, RenderBlocks renderer) {
        Tessellator t = Tessellator.instance;
        int light = block.getMixedBrightnessForBlock(world, x, y, z);
        TileEntityConduitBundleSC te = BlockConduitSC.bundle(world, x, y, z);
        if (te == null) {
            // a pre-bundle single conduit that hasn't converted itself yet: just its core
            ConduitKind kind = kindOf(block);
            IIcon[] icons = icons(kind, world.getBlockMetadata(x, y, z));
            box(t, x, y, z, BlockConduitSC.coreBox(kind), icons[1], -1, light, 1, 1, 1);
            return true;
        }
        for (ConduitKind kind : ConduitKind.values()) {
            if (!te.has(kind)) {
                continue;
            }
            if (kind == ConduitKind.ME) {
                renderMeConduit(t, world, block, x, y, z, light, te);
                continue;
            }
            IIcon[] icons = icons(kind, te.subtype(kind));
            FluidStack fluid = kind == ConduitKind.PIPE ? te.getFluid() : null;
            IIcon fluidIcon = null;
            float fr = 1, fg = 1, fb = 1;
            if (fluid != null && fluid.amount > 0) {
                Fluid f = fluid.getFluid();
                fluidIcon = f.getStillIcon() != null ? f.getStillIcon() : f.getIcon();
                int c = f.getColor(fluid);
                fr = ((c >> 16) & 255) / 255F;
                fg = ((c >> 8) & 255) / 255F;
                fb = (c & 255) / 255F;
            }
            float[] core = BlockConduitSC.coreBox(kind);
            if (fluidIcon != null) {
                box(t, x, y, z, inset(core), fluidIcon, -1, light, fr, fg, fb);
            }
            box(t, x, y, z, core, icons[1], -1, light, 1, 1, 1);
            for (ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
                if (!te.connects(kind, dir)) {
                    continue;
                }
                float[] arm = BlockConduitSC.armBox(kind, dir);
                int axis = axisOf(dir);
                if (te.connectorAt(kind, dir)) {
                    // stop at the connector plate instead of sharing the block face with it
                    if (dir.offsetX + dir.offsetY + dir.offsetZ > 0) {
                        arm[axis + 3] = 1 - CONNECTOR_DEPTH;
                    } else {
                        arm[axis] = CONNECTOR_DEPTH;
                    }
                }
                if (fluidIcon != null) {
                    box(t, x, y, z, inset(arm, axis), fluidIcon, axis, light, fr, fg, fb);
                }
                box(t, x, y, z, arm, icons[0], axis, light, 1, 1, 1);
            }
        }
        // one connector plate per face, over every conduit plugged in there
        for (ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
            float[] plate = null;
            IIcon icon = BlockConduitSC.connector;
            for (ConduitKind kind : ConduitKind.values()) {
                if (!te.connectorAt(kind, dir)) {
                    continue;
                }
                if (kind == ConduitKind.ME) {
                    // a "bare" AE2/EC2 part (bus / terminal) has its own connector inside the
                    // neighbour block, so no wide flat plate floating on the block border
                    MeConduitBridgeSC meBridge = MeConduitBridgeSC.get();
                    if (meBridge != null) {
                        TileEntity meOther = world.getTileEntity(x + dir.offsetX, y + dir.offsetY, z + dir.offsetZ);
                        if (meBridge.barePartExtents(te, meOther, dir, te.getMeColor()) != null) {
                            continue;
                        }
                    }
                }
                ConduitMode mode = te.mode(kind, dir);
                boolean out = mode.extracts(kind), in = mode.inserts(kind);
                if (icon == BlockConduitSC.connector && !(kind == ConduitKind.CABLE && out && in) && kind != ConduitKind.ME) {
                    // orange rim: takes out of the block, blue: puts into it, green: both (a cable's
                    // default in / out stays plain)
                    icon = out && in ? BlockConduitSC.connectorBoth : out ? BlockConduitSC.connectorExtract : BlockConduitSC.connectorInsert;
                }
                float[] b = plateBox(dir, kind);
                plate = plate == null ? b : union(plate, b);
            }
            if (plate != null) {
                box(t, x, y, z, plate, icon, -1, light, 1, 1, 1);
            }
        }
        return true;
    }

    private static ConduitKind kindOf(Block block) {
        if (block instanceof BlockPipeSC) {
            return ConduitKind.PIPE;
        }
        if (block instanceof BlockItemTubeSC) {
            return ConduitKind.TUBE;
        }
        return ConduitKind.CABLE;
    }

    /** {arm, core} icons of a conduit. */
    private static IIcon[] icons(ConduitKind kind, int subtype) {
        switch (kind) {
            case CABLE: {
                int i = Math.max(0, Math.min(BlockConduitSC.cableArm.length - 1, subtype));
                return new IIcon[]{BlockConduitSC.cableArm[i], BlockConduitSC.cableCore[i]};
            }
            case PIPE: {
                int i = Math.max(0, Math.min(BlockConduitSC.pipeArm.length - 1, subtype));
                return new IIcon[]{BlockConduitSC.pipeArm[i], BlockConduitSC.pipeCore[i]};
            }
            default:
                return new IIcon[]{BlockConduitSC.tubeArm, BlockConduitSC.tubeCore};
        }
    }

    private static int axisOf(ForgeDirection dir) {
        return dir.offsetX != 0 ? 0 : dir.offsetY != 0 ? 1 : 2;
    }

    private static void renderMeConduit(Tessellator t, IBlockAccess world, Block block, int x, int y, int z, int light,
                                        TileEntityConduitBundleSC te) {
        MeConduitBridgeSC bridge = MeConduitBridgeSC.get();
        if (bridge == null) {
            return;
        }
        IIcon[] ic = bridge.icons();
        if (ic == null || ic.length < 12) {
            return;
        }
        int color = te.getMeColor();
        boolean powered = te.isMePowered();
        int ch = te.getMeChannels();
        int level = !powered || ch <= 0 ? 0 : Math.min(8, (ch + 3) / 4);
        int rgb = bridge.colorRgb(color, powered);
        float cr = ((rgb >> 16) & 255) / 255F;
        float cg = ((rgb >> 8) & 255) / 255F;
        float cb = (rgb & 255) / 255F;
        int glowLight = powered ? (15 << 20 | 15 << 4) : light;

        float[] core = BlockConduitSC.coreBox(ConduitKind.ME);
        box(t, x, y, z, core, ic[1], -1, light, 1, 1, 1);
        box(t, x, y, z, expand(core, -1, 0.0015F), ic[2], -1, glowLight, cr, cg, cb);

        IIcon armGlow = ic[3 + level];
        for (ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
            if (!te.connects(ConduitKind.ME, dir)) {
                continue;
            }
            float[] arm = BlockConduitSC.armBox(ConduitKind.ME, dir);
            int axis = axisOf(dir);
            int nx = x + dir.offsetX, ny = y + dir.offsetY, nz = z + dir.offsetZ;
            int[] ext = bridge.barePartExtents(te, world.getTileEntity(nx, ny, nz), dir, color);
            if (ext == null && te.connectorAt(ConduitKind.ME, dir)) {
                if (dir.offsetX + dir.offsetY + dir.offsetZ > 0) {
                    arm[axis + 3] = 1 - CONNECTOR_DEPTH;
                } else {
                    arm[axis] = CONNECTOR_DEPTH;
                }
            }
            box(t, x, y, z, arm, ic[0], axis, light, 1, 1, 1);
            box(t, x, y, z, expand(arm, axis, 0.0015F), armGlow, axis, glowLight, cr, cg, cb);
            if (ext != null) {
                // the arm reaches the block border untouched; the rest of the run into the AE2
                // part host is drawn inside the neighbour block, shifted onto its centre
                renderBarePartStub(t, world, block, nx, ny, nz, dir, ext, ic, armGlow, cr, cg, cb, glowLight);
            }
        }
    }

    /**
     * Draws the ME conduit's run inside a "bare" AE2/EC2 part host block: entry segment from the
     * shared face, an orthogonal jog from the ME slot offset onto the block centre (where every
     * AE2 part connector lives), the centre node, and a stub out to each part on side `ext[s] > 0`.
     */
    private static void renderBarePartStub(Tessellator t, IBlockAccess world, Block block, int nx, int ny, int nz,
                                           ForgeDirection dir, int[] ext, IIcon[] ic, IIcon armGlow,
                                           float cr, float cg, float cb, int glowLight) {
        float hw = ConduitKind.HALF_WIDTH;
        int nLight = block.getMixedBrightnessForBlock(world, nx, ny, nz);
        int axis = axisOf(dir);
        ForgeDirection opp = dir.getOpposite();
        boolean positive = dir.offsetX + dir.offsetY + dir.offsetZ > 0;

        // a) entry segment from the shared block face to the neighbour's centre slot
        float[] seg = new float[6];
        for (int k = 0; k < 3; k++) {
            if (k == axis) {
                continue;
            }
            seg[k] = ConduitKind.ME.lo(k);
            seg[k + 3] = ConduitKind.ME.hi(k);
        }
        if (positive) {
            seg[axis] = 0F;
            seg[axis + 3] = 0.5F + hw;
        } else {
            seg[axis] = 0.5F - hw;
            seg[axis + 3] = 1F;
        }
        box(t, nx, ny, nz, seg, ic[0], axis, nLight, 1, 1, 1);
        box(t, nx, ny, nz, expand(seg, axis, 0.0015F), armGlow, axis, glowLight, cr, cg, cb);

        // b) smooth orthogonal jog from the ME slot onto the centre (0.5, 0.5, 0.5)
        float[] cur = {0.5F + ConduitKind.ME.offset(0), 0.5F + ConduitKind.ME.offset(1),
                0.5F + ConduitKind.ME.offset(2)};
        cur[axis] = 0.5F;
        for (int p = 0; p < 3; p++) {
            if (p == axis || Math.abs(cur[p] - 0.5F) <= 1e-4F) {
                continue;
            }
            float[] jog = new float[6];
            for (int k = 0; k < 3; k++) {
                if (k == p) {
                    continue;
                }
                jog[k] = cur[k] - hw;
                jog[k + 3] = cur[k] + hw;
            }
            jog[p] = Math.min(cur[p], 0.5F) - hw;
            jog[p + 3] = Math.max(cur[p], 0.5F) + hw;
            box(t, nx, ny, nz, jog, ic[0], p, nLight, 1, 1, 1);
            box(t, nx, ny, nz, expand(jog, p, 0.0015F), armGlow, p, glowLight, cr, cg, cb);
            cur[p] = 0.5F;
        }

        // c) centre node cube
        float[] node = {0.5F - hw, 0.5F - hw, 0.5F - hw, 0.5F + hw, 0.5F + hw, 0.5F + hw};
        box(t, nx, ny, nz, node, ic[1], -1, nLight, 1, 1, 1);
        box(t, nx, ny, nz, expand(node, -1, 0.0015F), ic[2], -1, glowLight, cr, cg, cb);

        // d) stubs from the centre out to every AE2 part plugged into this block
        for (int s = 0; s < 6; s++) {
            if (s == opp.ordinal() || ext[s] <= 0) {
                continue;
            }
            ForgeDirection sd = ForgeDirection.getOrientation(s);
            int sa = axisOf(sd);
            float depth = Math.max(0.0625F, (ext[s] - 0.5F) / 16.0F);
            float[] stub = new float[6];
            for (int k = 0; k < 3; k++) {
                if (k == sa) {
                    continue;
                }
                stub[k] = 0.5F - hw;
                stub[k + 3] = 0.5F + hw;
            }
            if (sd.offsetX + sd.offsetY + sd.offsetZ > 0) {
                stub[sa] = 0.5F + hw;
                stub[sa + 3] = Math.max(0.5F + hw, 1.0F - depth);
            } else {
                stub[sa] = Math.min(0.5F - hw, depth);
                stub[sa + 3] = 0.5F - hw;
            }
            if (stub[sa + 3] - stub[sa] > 0.005F) {
                box(t, nx, ny, nz, stub, ic[0], sa, nLight, 1, 1, 1);
                box(t, nx, ny, nz, expand(stub, sa, 0.0015F), armGlow, sa, glowLight, cr, cg, cb);
            }
        }
    }

    private static float[] expand(float[] b, int keepAxis, float d) {
        float[] o = b.clone();
        for (int i = 0; i < 3; i++) {
            if (i != keepAxis) {
                o[i] -= d;
                o[i + 3] += d;
            }
        }
        return o;
    }

    /** Thin square plate on face `dir`, spanning kind's cross-section + margin on the other two axes. */
    private static float[] plateBox(ForgeDirection dir, ConduitKind kind) {
        float[] b = {
            kind.lo(0) - CONNECTOR_MARGIN, kind.lo(1) - CONNECTOR_MARGIN, kind.lo(2) - CONNECTOR_MARGIN,
            kind.hi(0) + CONNECTOR_MARGIN, kind.hi(1) + CONNECTOR_MARGIN, kind.hi(2) + CONNECTOR_MARGIN
        };
        int axis = axisOf(dir);
        boolean positive = dir.offsetX + dir.offsetY + dir.offsetZ > 0;
        b[axis] = positive ? 1 - CONNECTOR_DEPTH : 0;
        b[axis + 3] = positive ? 1 : CONNECTOR_DEPTH;
        return b;
    }

    private static float[] union(float[] a, float[] b) {
        return new float[]{Math.min(a[0], b[0]), Math.min(a[1], b[1]), Math.min(a[2], b[2]),
                Math.max(a[3], b[3]), Math.max(a[4], b[4]), Math.max(a[5], b[5])};
    }

    private static float[] inset(float[] b) {
        return inset(b, -1);
    }

    /** Shrinks a box, except along `keepAxis` (fluid in an arm reaches the block edge). */
    private static float[] inset(float[] b, int keepAxis) {
        float[] o = b.clone();
        for (int i = 0; i < 3; i++) {
            if (i != keepAxis) {
                o[i] += FLUID_INSET;
                o[i + 3] -= FLUID_INSET;
            }
        }
        return o;
    }

    /**
     * One box. On the faces lying along `axis` (-1: none, a core) the texture's u runs along the
     * axis, one full texture per block, so a stripe continues from arm to arm; v covers the
     * conduit's width. Other faces get the whole texture. Shading as vanilla's block faces.
     */
    private static void box(Tessellator t, double x, double y, double z, float[] b, IIcon icon, int axis, int light,
                            float r, float g, float bl) {
        if (icon == null) {
            return;
        }
        if (light >= 0) {
            t.setBrightness(light);         // world only - items are lit by GL
        }
        float x0 = b[0], y0 = b[1], z0 = b[2], x1 = b[3], y1 = b[4], z1 = b[5];
        // corners counter-clockwise seen from outside; the two axes each face spans
        face(t, x, y, z, icon, axis, 0.5F, r, g, bl, b, 0, 2,
                new float[][]{{x0, y0, z0}, {x1, y0, z0}, {x1, y0, z1}, {x0, y0, z1}});          // DOWN
        face(t, x, y, z, icon, axis, 1.0F, r, g, bl, b, 0, 2,
                new float[][]{{x0, y1, z1}, {x1, y1, z1}, {x1, y1, z0}, {x0, y1, z0}});          // UP
        face(t, x, y, z, icon, axis, 0.8F, r, g, bl, b, 0, 1,
                new float[][]{{x1, y0, z0}, {x0, y0, z0}, {x0, y1, z0}, {x1, y1, z0}});          // NORTH
        face(t, x, y, z, icon, axis, 0.8F, r, g, bl, b, 0, 1,
                new float[][]{{x0, y0, z1}, {x1, y0, z1}, {x1, y1, z1}, {x0, y1, z1}});          // SOUTH
        face(t, x, y, z, icon, axis, 0.6F, r, g, bl, b, 2, 1,
                new float[][]{{x0, y0, z0}, {x0, y0, z1}, {x0, y1, z1}, {x0, y1, z0}});          // WEST
        face(t, x, y, z, icon, axis, 0.6F, r, g, bl, b, 2, 1,
                new float[][]{{x1, y0, z1}, {x1, y0, z0}, {x1, y1, z0}, {x1, y1, z1}});          // EAST
    }

    /**
     * One quad from local (0..1) corners. `a`/`c` are the axes the face spans: when one of them
     * is the conduit's axis, u follows it (position in the block x 16) and v spans the width;
     * otherwise the whole icon is stretched over the face.
     */
    private static void face(Tessellator t, double x, double y, double z, IIcon icon, int axis, float shade,
                             float r, float g, float bl, float[] b, int a, int c, float[][] corners) {
        t.setColorOpaque_F(shade * r, shade * g, shade * bl);
        int along = axis == a ? a : axis == c ? c : -1;
        for (float[] p : corners) {
            double u, v;
            if (along >= 0) {
                int across = along == a ? c : a;
                u = icon.getInterpolatedU(p[along] * 16);
                v = icon.getInterpolatedV(fraction(p[across], b[across], b[across + 3]) * 16);
            } else {
                u = icon.getInterpolatedU(fraction(p[a], b[a], b[a + 3]) * 16);
                v = icon.getInterpolatedV(16 - fraction(p[c], b[c], b[c + 3]) * 16);
            }
            t.addVertexWithUV(x + p[0], y + p[1], z + p[2], u, v);
        }
    }

    private static double fraction(float value, float lo, float hi) {
        return hi > lo ? (value - lo) / (hi - lo) : 0;
    }

    // ------------------------------------------------------------------ items

    @Override
    public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {
        ConduitKind kind = kindOf(block);
        IIcon[] icons = icons(kind, metadata);
        float lo = 0.5F - ConduitKind.HALF_WIDTH * 1.6F, hi = 0.5F + ConduitKind.HALF_WIDTH * 1.6F;
        float clo = 0.5F - ConduitKind.HALF_WIDTH * 2.2F, chi = 0.5F + ConduitKind.HALF_WIDTH * 2.2F;
        Tessellator t = Tessellator.instance;
        GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
        t.startDrawingQuads();
        t.setNormal(0, 1, 0);
        box(t, 0, 0, 0, new float[]{0, lo, lo, 1, hi, hi}, icons[0], 0, -1, 1, 1, 1);
        box(t, 0, 0, 0, new float[]{clo, clo, clo, chi, chi, chi}, icons[1], -1, -1, 1, 1, 1);
        t.draw();
        GL11.glTranslatef(0.5F, 0.5F, 0.5F);
    }

    @Override
    public boolean shouldRender3DInInventory(int modelId) {
        return true;
    }

    @Override
    public int getRenderId() {
        return renderId;
    }
}
