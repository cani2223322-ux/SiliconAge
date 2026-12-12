package com.sc.conduit;

/**
 * The four conduits a bundle can hold, one of each (Ender IO style). Each runs in its own 3D slot
 * of the block so no two cores or arms ever intersect on any axis, and matching conduits line up
 * cleanly from bundle to bundle. Cables take the centre slot, being the most common thing to lay
 * on its own; ME runs in the (+3/16, -3/16, 0) slot so its projections on XY, XZ and YZ are
 * disjoint from CABLE (0,0,0), PIPE (+,+,+) and TUBE (-,-,-).
 */
public enum ConduitKind {

    CABLE(0F, 0F, 0F),
    PIPE(0.1875F, 0.1875F, 0.1875F),
    TUBE(-0.1875F, -0.1875F, -0.1875F),
    ME(0.1875F, -0.1875F, 0F);

    /** Half the thickness of every conduit: 3/16 of a block wide, like Ender IO's. */
    public static final float HALF_WIDTH = 0.09375F;

    /** Legacy scalar offset (= offsetX, identical on all three axes for CABLE/PIPE/TUBE). */
    public final float offset;
    public final float offsetX, offsetY, offsetZ;

    ConduitKind(float ox, float oy, float oz) {
        this.offset = ox;
        this.offsetX = ox;
        this.offsetY = oy;
        this.offsetZ = oz;
    }

    public float offset(int axis) {
        return axis == 0 ? offsetX : axis == 1 ? offsetY : offsetZ;
    }

    /** Low / high edge of this conduit's cross-section on axis (0=X, 1=Y, 2=Z). */
    public float lo(int axis) {
        return 0.5F + offset(axis) - HALF_WIDTH;
    }

    public float hi(int axis) {
        return 0.5F + offset(axis) + HALF_WIDTH;
    }

    /** Low / high edge along X (identical on all three axes for CABLE/PIPE/TUBE). */
    public float lo() {
        return lo(0);
    }

    public float hi() {
        return hi(0);
    }
}
