package com.sc.util;

import com.sc.energy.Tier;

/**
 * The electric saws (ItemSawSC), one per suit like the drills: axe + shears work, EU per block, no
 * durability, a small battery - worn energy armour feeds it (SawLogicSC.pay) and its weapon charger
 * tops it up. Heat is the saw's own. Ordinals and registry names are saved: only ever append (the
 * Singular saw comes from the Exo saw in the Singular station).
 *
 * TODO(not in the design doc): all the numbers are this mod's own (the drills' with a cheaper block - wood is soft).
 */
public enum SawType {

    NANO(ArmorSuit.NANO, Tier.MV, 10000, 12F, 40, 3, 0, 6F),
    QUANTUM(ArmorSuit.QUANTUM, Tier.HV, 40000, 24F, 120, 4, 3, 8F),
    EXO(ArmorSuit.EXO, Tier.EV, 100000, 48F, 240, 5, 5, 10F),
    /** From the Exo saw in the Singular station (2026-12-06); level, branches, scheme: ToolLevelSC. */
    SINGULAR(ArmorSuit.SINGULAR, Tier.SV, 1000000, 64F, 192, 5, 5, 12F);

    /** The suit it belongs to (its set bonus). */
    public final ArmorSuit suit;
    public final Tier chargeTier;
    public final int maxCharge;
    /** Cutting speed on what it's made for (diamond axe: 8). */
    public final float speed;
    public final int euPerBlock;
    /** Axe harvest level (diamond: 3). */
    public final int harvestLevel;
    /** Fortune level of its fortune function (0: it has none). */
    public final int fortune;
    /** Attack damage (half-hearts), like an axe; a hit costs euPerBlock. */
    public final float damage;
    public final int heatCapacity;
    public final int heatDissipation;

    SawType(ArmorSuit suit, Tier chargeTier, int maxCharge, float speed, int euPerBlock, int harvestLevel, int fortune, float damage) {
        this.suit = suit;
        this.chargeTier = chargeTier;
        this.maxCharge = maxCharge;
        this.speed = speed;
        this.euPerBlock = euPerBlock;
        this.harvestLevel = harvestLevel;
        this.fortune = fortune;
        this.damage = damage;
        this.heatCapacity = 100 << ordinal();   // 100, 200, 400, 800 - like the drills
        this.heatDissipation = 2 << ordinal();  // 2, 4, 8, 16
    }

    /** Exo or above: the halved cost of the blocks beyond the first with its set. */
    public boolean exoClass() {
        return ordinal() >= EXO.ordinal();
    }

    public String key() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
