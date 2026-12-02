package com.sc.client;

import org.lwjgl.opengl.GL11;

import com.sc.block.IOreGlowSC;
import com.sc.util.ConfigSC;

import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;

/**
 * The mod's ores glow in the dark (2026-12-02): the block as any cube, then its crystals (ore_<name>_glow.png - the
 * crystal pixels on a transparent ground) once more over every visible face at full brightness. The ore shows from afar
 * in a dark cave, yet gives no light: nothing around it is lit (lightValue stays 0). Off in the client's config
 * (client.oreGlow) - then a plain cube.
 */
public class OreGlowRendererSC implements ISimpleBlockRenderingHandler {

    /** Sky 15, block 15: the face at full light whatever is around it. */
    private static final int FULL_BRIGHT = 0xF000F0;
    private final int renderId;

    public OreGlowRendererSC(int renderId) {
        this.renderId = renderId;
    }

    @Override
    public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId, RenderBlocks renderer) {
        boolean drawn = renderer.renderStandardBlock(block, x, y, z);
        if (!ConfigSC.oreGlow || renderer.hasOverrideBlockTexture() || !(block instanceof IOreGlowSC)) {
            return drawn;                                  // the breaking cracks: only the cube
        }
        IIcon glow = ((IOreGlowSC) block).getGlowIcon(world.getBlockMetadata(x, y, z));
        if (glow == null) {
            return drawn;
        }
        boolean ao = renderer.enableAO;
        renderer.enableAO = false;                         // the per-vertex shade of the cube must not reach the glow
        Tessellator t = Tessellator.instance;
        t.setBrightness(FULL_BRIGHT);
        t.setColorOpaque_F(1F, 1F, 1F);
        boolean all = renderer.renderAllFaces;
        if (all || block.shouldSideBeRendered(world, x, y - 1, z, 0)) {
            renderer.renderFaceYNeg(block, x, y, z, glow);
        }
        if (all || block.shouldSideBeRendered(world, x, y + 1, z, 1)) {
            renderer.renderFaceYPos(block, x, y, z, glow);
        }
        if (all || block.shouldSideBeRendered(world, x, y, z - 1, 2)) {
            renderer.renderFaceZNeg(block, x, y, z, glow);
        }
        if (all || block.shouldSideBeRendered(world, x, y, z + 1, 3)) {
            renderer.renderFaceZPos(block, x, y, z, glow);
        }
        if (all || block.shouldSideBeRendered(world, x - 1, y, z, 4)) {
            renderer.renderFaceXNeg(block, x, y, z, glow);
        }
        if (all || block.shouldSideBeRendered(world, x + 1, y, z, 5)) {
            renderer.renderFaceXPos(block, x, y, z, glow);
        }
        renderer.enableAO = ao;
        return true;
    }

    /** In a hand or a slot: a plain cube, as vanilla draws one (its texture has the crystals already). */
    @Override
    public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {
        Tessellator t = Tessellator.instance;
        block.setBlockBoundsForItemRender();
        renderer.setRenderBoundsFromBlock(block);
        GL11.glRotatef(90F, 0F, 1F, 0F);
        GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
        t.startDrawingQuads();
        t.setNormal(0F, -1F, 0F);
        renderer.renderFaceYNeg(block, 0D, 0D, 0D, renderer.getBlockIconFromSideAndMetadata(block, 0, metadata));
        t.draw();
        t.startDrawingQuads();
        t.setNormal(0F, 1F, 0F);
        renderer.renderFaceYPos(block, 0D, 0D, 0D, renderer.getBlockIconFromSideAndMetadata(block, 1, metadata));
        t.draw();
        t.startDrawingQuads();
        t.setNormal(0F, 0F, -1F);
        renderer.renderFaceZNeg(block, 0D, 0D, 0D, renderer.getBlockIconFromSideAndMetadata(block, 2, metadata));
        t.draw();
        t.startDrawingQuads();
        t.setNormal(0F, 0F, 1F);
        renderer.renderFaceZPos(block, 0D, 0D, 0D, renderer.getBlockIconFromSideAndMetadata(block, 3, metadata));
        t.draw();
        t.startDrawingQuads();
        t.setNormal(-1F, 0F, 0F);
        renderer.renderFaceXNeg(block, 0D, 0D, 0D, renderer.getBlockIconFromSideAndMetadata(block, 4, metadata));
        t.draw();
        t.startDrawingQuads();
        t.setNormal(1F, 0F, 0F);
        renderer.renderFaceXPos(block, 0D, 0D, 0D, renderer.getBlockIconFromSideAndMetadata(block, 5, metadata));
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
