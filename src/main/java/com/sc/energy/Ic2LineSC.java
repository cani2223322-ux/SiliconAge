package com.sc.energy;

import ic2.api.energy.tile.IEnergyConductor;
import ic2.api.energy.tile.IEnergyEmitter;
import ic2.api.energy.tile.IEnergySource;

import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * ЭН-1 (audit 2026-10-20, ★ A): the "line stronger than the input" check (TileEntityEnergyBase.lineTier) for IC2's own blocks - an
 * IC2 cable by its rated packet, an IC2 source (MFSU, generators, transformers) by its output tier. Holds IC2's API types, so it
 * is loaded only behind Loader.isModLoaded(Reference.IC2_MODID), as NetViewNetSC.Ic2 is. Works on the client too (IC2's tiles are
 * there; a transformer's mode may lag behind the server there - fine for a warning).
 */
public final class Ic2LineSC {

    private Ic2LineSC() {
    }

    /**
     * The tier `te` (an IC2 tile beside `receiver`) can bring into it through its side `sideOfTe` (the direction from `te` to the
     * receiver), or null: not IC2's, not giving that way, or misbehaving. A cable: IC2 gives its breakdown energy as the rated
     * packet + 1 (tin 33 - LV, copper 129 - MV, gold 513 - HV, HV cable 2049 - EV, glass fibre 8193 - IV).
     */
    static Tier tierTowards(TileEntity te, TileEntity receiver, ForgeDirection sideOfTe) {
        try {
            if (te instanceof IEnergyConductor) {
                if (!((IEnergyEmitter) te).emitsEnergyTo(receiver, sideOfTe)) {
                    return null;
                }
                return lineSourceTier(te, receiver);   // what the line's sources put in, not the cable's rating
            }
            if (te instanceof IEnergySource && ((IEnergySource) te).emitsEnergyTo(receiver, sideOfTe)) {
                return Tier.fromIc2Tier(((IEnergySource) te).getSourceTier());
            }
        } catch (RuntimeException ex) {
            // a foreign block misbehaving - no warning from it
        }
        return null;
    }

    /**
     * The strongest tier the sources on a line of IC2 conductors give into it, or null: none (2026-12-05: was the
     * cable's rating - IC2's glass fibre, Industrial Upgrade's cables and the mod's superconductor warned "line IV/EV"
     * on a line of HV generators). The line is followed from `start` through the conductors that pass energy to each
     * other - IC2's, Industrial Upgrade's and the mod's own bundles alike (they are IC2 conductors under IC2), up to
     * TileEntityEnergyBase.LINE_SEARCH_LIMIT of them; a source counts when it gives energy into the line (IC2's
     * sources, other mods', the mod's generators and storages). `receiver` itself doesn't count.
     */
    static Tier lineSourceTier(TileEntity start, TileEntity receiver) {
        net.minecraft.world.World w = start.getWorldObj();
        Tier best = null;
        java.util.Set<TileEntity> seen = new java.util.HashSet<TileEntity>();
        java.util.ArrayDeque<TileEntity> queue = new java.util.ArrayDeque<TileEntity>();
        seen.add(start);
        queue.add(start);
        while (!queue.isEmpty() && seen.size() <= TileEntityEnergyBase.LINE_SEARCH_LIMIT) {
            TileEntity n = queue.poll();
            for (ForgeDirection d : ForgeDirection.VALID_DIRECTIONS) {
                int x = n.xCoord + d.offsetX, y = n.yCoord + d.offsetY, z = n.zCoord + d.offsetZ;
                if (!w.blockExists(x, y, z)) {
                    continue;
                }
                TileEntity te = w.getTileEntity(x, y, z);
                if (te == null || te == receiver || seen.contains(te)) {
                    continue;
                }
                try {
                    if (te instanceof IEnergyConductor) {
                        if (((IEnergyEmitter) n).emitsEnergyTo(te, d) && ((IEnergyConductor) te).acceptsEnergyFrom(n, d.getOpposite())
                                || ((IEnergyEmitter) te).emitsEnergyTo(n, d.getOpposite()) && ((IEnergyConductor) n).acceptsEnergyFrom(te, d)) {
                            seen.add(te);
                            queue.add(te);
                        }
                    } else if (te instanceof IEnergySource && ((IEnergySource) te).emitsEnergyTo(n, d.getOpposite())
                            && ((IEnergyConductor) n).acceptsEnergyFrom(te, d)) {
                        Tier t = Tier.fromIc2Tier(((IEnergySource) te).getSourceTier());
                        if (t != null && (best == null || t.ordinal() > best.ordinal())) {
                            best = t;
                        }
                    }
                } catch (RuntimeException ex) {
                    // a foreign block misbehaving - it counts for nothing
                }
            }
        }
        return best;
    }
}
