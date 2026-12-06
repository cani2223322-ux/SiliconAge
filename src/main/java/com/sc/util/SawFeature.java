package com.sc.util;

/**
 * Functions of the saws (ItemSawSC), switched on / off and bound to keys in the armour screen (K, the
 * "Saw" tab) like the drills' functions. A function comes with its saw tier and every tier above it.
 * Ordinals are the bits of the saw's "FnToggled" NBT - only ever append (the Singular saw's own come later).
 *
 * TODO(not in the design doc): the whole list and all the numbers are this mod's own.
 */
public enum SawFeature {

    ECO(SawType.NANO, false),         // half the EU per block, half the speed
    MAGNET(SawType.NANO, true),       // what it cuts goes straight into the inventory
    SAPLING(SawType.NANO, true),      // right-click plants a sapling from the inventory
    FELL(SawType.QUANTUM, true),      // a log takes the whole tree (up to FELL_MAX logs; its leaves too)
    SHEARS(SawType.QUANTUM, false),   // leaves, vines, grass, webs drop themselves (fortune is skipped while it's on)
    FORTUNE(SawType.QUANTUM, true),   // fortune III (Exo: V): more saplings, apples, cocoa
    MOW_3X3(SawType.QUANTUM, false),  // grass, bushes, flowers, leaves in a 3x3x3 cube at once
    MOW_5X5(SawType.EXO, false),      // the same 5x5x5 (wins over 3x3)
    GROVE(SawType.EXO, false),        // a log fells every tree within GROVE_RADIUS
    CHARCOAL(SawType.EXO, false),     // logs come out as charcoal (furnace recipes)
    LASER(SawType.EXO, true),         // on its key: a beam cuts wood and leaves LASER_RANGE blocks ahead
    LINK(SawType.EXO, false);         // drops go to the linked chest (sneak + right-click on it to link)

    public final SawType minType;
    public final boolean onByDefault;

    public static final int BLOCK_HEAT = 1, LASER_HEAT = 5;
    /** Logs one felled tree takes at most; the grove: logs in all, and its reach (blocks, around the clicked log). */
    public static final int FELL_MAX = 64, GROVE_MAX = 256, GROVE_RADIUS = 5;
    /** Leaves taken with a felled tree at most (a jungle giant has hundreds). */
    public static final int LEAVES_MAX = 512;
    /** How far from its logs a tree's leaves are taken (vanilla leaves decay beyond 4). */
    public static final int LEAF_REACH = 4;
    public static final int LASER_RANGE = 8;
    /** Ticks between two laser shots. */
    public static final int LASER_COOLDOWN = 10;

    SawFeature(SawType minType, boolean onByDefault) {
        this.minType = minType;
        this.onByDefault = onByDefault;
    }

    /** Fired by its key (the switch is a safety catch) instead of switched on and off. */
    public boolean isAction() {
        return this == LASER;
    }

    public boolean availableIn(SawType type) {
        return type != null && type.ordinal() >= minType.ordinal();
    }

    public String key() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    public static SawFeature of(int ordinal) {
        SawFeature[] v = values();
        return ordinal >= 0 && ordinal < v.length ? v[ordinal] : null;
    }
}
