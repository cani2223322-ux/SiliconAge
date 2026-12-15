package com.sc.conduit;

import com.sc.tileentity.TileEntityConduitBundleSC;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * Optional runtime bridge registered by the SiliconAgeAE2 addon so TileEntityConduitBundleSC can
 * host an Improved ME Smart Cable (32 channels, 17 AE2 colours) inside the shared conduit bundle
 * without introducing a runtime dependency on Applied Energistics 2 in SiliconAge core.
 */
public abstract class MeConduitBridgeSC {

    public static final int COLOR_FLUIX = 16;
    public static final int MAX_CHANNELS = 32;

    private static volatile MeConduitBridgeSC instance;

    public static void set(MeConduitBridgeSC bridge) {
        instance = bridge;
    }

    public static MeConduitBridgeSC get() {
        return instance;
    }

    /** Creates the AE2 IGridNode handle for this bundle's ME cable (server only). */
    public abstract Object createNode(TileEntityConduitBundleSC bundle, int color, NBTTagCompound savedNode, int ownerId);

    /** Destroys the AE2 IGridNode handle when the ME part is removed or the bundle unloads. */
    public abstract void destroyNode(Object handle);

    /** Updates connectable sides / colour on an existing handle. */
    public abstract void updateNode(TileEntityConduitBundleSC bundle, Object handle, int color);

    /** Server tick hook: pushes latest channel count and power state into bundle.setMeStatus(...). */
    public abstract void tickNode(TileEntityConduitBundleSC bundle, Object handle);

    /** Saves the AE2 node NBT into `out`. */
    public abstract void saveNode(Object handle, NBTTagCompound out);

    /** Whether this bundle's ME cable visually and logically connects to a non-bundle neighbour tile. */
    public abstract boolean connectsToBlock(TileEntityConduitBundleSC bundle, TileEntity other, ForgeDirection dir, int color);

    /** Returns the IGridNode (typed as Object to keep AE2 out of this class's signature). */
    public abstract Object gridNode(Object handle, ForgeDirection dir);

    /** Returns the AECableType for this bundle's side (typed as Object). */
    public abstract Object cableType(TileEntityConduitBundleSC bundle, ForgeDirection dir);

    /** ItemStack dropped / picked / shown on GUI tab for the ME conduit of `color` (0..16). */
    public abstract ItemStack partStack(int color);

    /** RGB colour (0xRRGGBB) for rendering the ME conduit's glowing core / channel bars. */
    public abstract int colorRgb(int color, boolean bright);

    /** Localized colour name for WAILA / GUI (empty for Fluix or unknown). */
    public abstract String colorLabel(int color);

    /**
     * For a "bare" AE2/EC2 part host neighbour on `dir` (buses/terminals without a central AE2 cable):
     * returns an int[6] indexed by ForgeDirection.ordinal() where each entry > 0 is the part's
     * cableConnectionRenderTo() depth in 1/16ths (1..8), or 0 when no part sits there.
     * Returns null for normal blocks and normal AE2 cables.
     */
    public int[] barePartExtents(TileEntityConduitBundleSC bundle, TileEntity other, ForgeDirection dir, int color) {
        return null;
    }

    /**
     * Client block-atlas icons:
     * [0] = armBase, [1] = coreBase, [2] = coreGlow, [3..11] = armGlow for channel levels 0..8.
     */
    public abstract IIcon[] icons();
}
