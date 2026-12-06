package com.sc.util;

/**
 * Functions of the saws (ItemSawSC), switched on / off and bound to keys in the armour screen (K, the
 * "Saw" tab) like the drills' functions. A function comes with its saw tier and every tier above it.
 * Ordinals are the bits of the saw's "FnToggled" NBT - only ever append.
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
    LINK(SawType.EXO, false),         // drops go to the linked chest (sneak + right-click on it to link)
    // ---- Singular (2026-12-06, appended): the saw's level opens them (SawLogicSC.unlocked) ----
    GRAV_FELL(SawType.SINGULAR, false, 2, ArmorGasSC.Gas.ARGON, 1, 0),            // every tree in a 9x9 zone (lv 4: 13x13; Lumberjack lv 5: 17x17) at full speed, Ar 1 mB a tree
    CROSS_LINK(SawType.SINGULAR, false, 1, ArmorGasSC.Gas.SINGULAR_MATTER, 1, 0), // the linked chest in any dimension (loaded), SM 1 mB a stack
    REPLANT(SawType.SINGULAR, false, 2, null, 0, 0),                                // a sapling from the inventory where a felled tree stood
    EXTINGUISH(SawType.SINGULAR, false, 1, null, 0, 0),                             // fire in and around the cut zone put out
    TRUNK_GRAB(SawType.SINGULAR, true, 3, ArmorGasSC.Gas.SINGULAR_MATTER, 2, 10), // on its key: fells the tree looked at, up to 16 blocks away
    VORTEX(SawType.SINGULAR, false, 1, ArmorGasSC.Gas.SINGULAR_MATTER, 1, 20);    // the mode (NBT "SingVortex"): plants in the zone destroyed into crumbs, SM 1 mB per 25 blocks, 12x12: 1 s

    public final SawType minType;
    public final boolean onByDefault;
    /** Singular functions: the level of the Singular saw that opens it, its gas (null: none), mB per use / tree / stack, base cooldown. */
    private final int singLevel, gasMb, cooldownTicks;
    private final ArmorGasSC.Gas gas;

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

    // ---- Singular numbers (TODO(balance)) ----
    /** Gravitational felling: the zone's half-size at level 2 / 4 / Lumberjack level 5 (9x9, 13x13, 17x17). */
    public static final int GRAV_RADIUS = 4, GRAV_RADIUS_4 = 6, GRAV_RADIUS_LUMBER = 8;
    /** Gravitational felling: logs and leaves one cut takes at most. */
    public static final int GRAV_MAX = 512, GRAV_LEAVES_MAX = 1024;
    /** Trunk grab: reach (Gardener level 3: GRAB_RANGE_GARDENER). */
    public static final int GRAB_RANGE = 16, GRAB_RANGE_GARDENER = 24;
    /** Gardener level 5: one tree's logs. */
    public static final int FELL_MAX_GARDENER = 256;
    /** Vortex: blocks per mB of singular matter; EU per block = euPerBlock x VORTEX_EU_MUL; heat per block. */
    public static final int VORTEX_BLOCKS_PER_MB = 25;
    public static final float VORTEX_EU_MUL = 0.5F, VORTEX_HEAT_PER_BLOCK = 1.5F;
    /** Fire blocks one cut may put out at most. */
    public static final int EXTINGUISH_MAX = 512;
    /** Level points: one per this many natural blocks cut by the Singular saw. */
    public static final int BLOCKS_PER_POINT = 16;
    /** Lumberjack level 3: cutting speed x this. */
    public static final float LUMBER_SPEED = 1.25F;

    SawFeature(SawType minType, boolean onByDefault) {
        this(minType, onByDefault, 1, null, 0, 0);
    }

    SawFeature(SawType minType, boolean onByDefault, int singLevel, ArmorGasSC.Gas gas, int gasMb, int cooldownTicks) {
        this.minType = minType;
        this.onByDefault = onByDefault;
        this.singLevel = singLevel;
        this.gas = gas;
        this.gasMb = gasMb;
        this.cooldownTicks = cooldownTicks;
    }

    /** Fired by its key (the switch is a safety catch) instead of switched on and off. */
    public boolean isAction() {
        return this == LASER || this == TRUNK_GRAB;
    }

    /** One of the Singular saw's own functions (needs its level; its gas comes from the worn armour). */
    public boolean singular() {
        return minType == SawType.SINGULAR;
    }

    /** The Singular saw's level that opens it (older functions: 1). */
    public int singLevel() {
        return singLevel;
    }

    /** The ToolLevelSC branch it needs (none: the branches only improve the functions). */
    public int branch() {
        return ToolLevelSC.BRANCH_NONE;
    }

    /** Its gas from the worn armour, or null. */
    public ArmorGasSC.Gas gas() {
        return gas;
    }

    /** mB per use - the gravitational felling: per tree, the cross link: per stack, the vortex: per VORTEX_BLOCKS_PER_MB blocks. */
    public int gasMb() {
        return gasMb;
    }

    public boolean gasPerSecond() {
        return false;
    }

    /** Base cooldown (ticks) of a key function; the vortex's applies to the 12x12 zone only. Cooldown key = key() (in the saw's own "SingCd"). */
    public int cooldownTicks() {
        return cooldownTicks;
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
