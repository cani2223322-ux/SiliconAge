package com.sc.tileentity;

import net.minecraft.entity.player.EntityPlayer;

/** A machine whose work zone can be shown as a green laser frame (ZoneFrameRendererSC): the Livestock Controller, the Autofarm. */
public interface IZoneFrameSC {

    /** Clients: whether the frame is on for this player (only the one who pressed «Показать» sees it). */
    boolean frameFor(EntityPlayer p);

    /** The zone's corners {x1, y1, z1, x2, y2, z2}, inclusive, as the server last sent them. */
    int[] shownZone();
}
