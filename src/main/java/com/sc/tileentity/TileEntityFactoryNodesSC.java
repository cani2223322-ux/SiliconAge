package com.sc.tileentity;

import com.sc.energy.Tier;
import com.sc.machine.MachineRecipe;
import com.sc.machine.MachineType;

/**
 * A plant that works by operations (nodes): several operations share a kind of machines, every kind has its place in the box and its own cell
 * code. The Electronics Plants (TileEntityFactoryElecSC) and the Chemical one (TileEntityFactoryChemSC).
 */
abstract class TileEntityFactoryNodesSC extends TileEntityFactorySC {

    /** The cells: a kind's machine. */
    static final int C_KIND = C_RADIATOR + 1;

    final MachineType[] kinds;
    /** The kind of each operation. */
    final int[] nodeKind;

    TileEntityFactoryNodesSC(Tier tier, int side, MachineType[] kinds, int[] nodeKind, int slotCount) {
        super(tier, side, nodeKind.length, kinds.length, slotCount);
        this.kinds = kinds;
        this.nodeKind = nodeKind;
    }

    @Override
    public int kinds() {
        return kinds.length;
    }

    @Override
    public MachineType kind(int kind) {
        return kinds[kind];
    }

    @Override
    public int machines(int kind) {
        return count(C_KIND + kind);
    }

    public MachineType machineOf(int node) {
        return kinds[nodeKind[node]];
    }

    @Override
    int groupOf(MachineType t) {
        return java.util.Arrays.asList(kinds).indexOf(t);
    }

    @Override
    int machineCode(MachineType t) {
        int k = groupOf(t);
        return k < 0 ? C_WRONG | BAD : C_KIND + k;
    }

    @Override
    public MachineType machineAt(int code) {
        int k = code - C_KIND;
        return k >= 0 && k < kinds.length ? kinds[k] : null;
    }

    @Override
    boolean equipped(int[] count) {
        for (int k = 0; k < count.length; k++) {
            if (count[k] == 0 && required(k)) {
                return false;
            }
        }
        return true;
    }

    @Override
    public int stageCount(int node) {
        return stageCount[nodeKind[node]];
    }

    @Override
    int nodeOf(Station s) {
        return s.node;
    }

    /** The chance to spoil a piece on that machine. */
    float defect(Station s, MachineRecipe r, boolean overheated) {
        TileEntityMachineSC m = tile(s);
        return m == null ? r.defectChance : m.effectiveDefect(r, overheated);
    }
}
