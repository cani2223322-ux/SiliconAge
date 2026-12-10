package com.sc.radiation;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import com.sc.init.ModBlocks;
import com.sc.init.ModItems;
import com.sc.item.ArmorLogicSC;
import com.sc.tileentity.TileEntityFieldGeneratorSC;
import com.sc.util.ArmorFeature;
import com.sc.util.ArmorSuit;
import com.sc.util.ConfigSC;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

/**
 * Radiation. RTGs and running reactors report themselves once a second (level, reach); a player's
 * level is the sum of what reaches them - weaker with distance, and through every block in the
 * way (lead almost stops it) - plus what they carry (isotope capsules, monazite ore). A field
 * with its radiation shield, the lead suit and the Quantum / Exo radiation shield take their share;
 * what's left builds up a dose (0-100%) that makes the player ill, and it falls again away from
 * radiation. Server side, once a second per player; the numbers go to the player's client
 * (RadiationNetSC) for the dosimeter and the warning on screen.
 */
public final class RadiationSC {

    /** Player data: the dose (0-100) and the radiation shield's heat below one whole unit. */
    public static final String DOSE = "scRadDose", HEAT_FRAC = "scRadHeat", NAUSEA = "scRadNausea", PROT = "scRadProt";
    /** Dose a second for each level that gets through; the fall a second while nothing gets through. */
    public static final float DOSE_PER_LEVEL = 1.0F, DOSE_DECAY = 0.1F;
    /**
     * Acute effects, from the radiation getting through right now (not the dose): nausea from this
     * level, slowness from this, weakness and hunger from this, harm and wither from this.
     * Entering radiation with nothing stopping it: a warning and nausea at once.
     */
    public static final float ACUTE_NAUSEA = 1F, ACUTE_SLOW = 3F, ACUTE_WEAK = 5F, ACUTE_HARM = 8F, ENTER_LEVEL = 0.3F;
    /**
     * Nausea only shows (the screen sways) while more than 3 seconds of it are left, and it builds
     * up over ~7 seconds - so it's given long and topped up, never in short bursts.
     */
    public static final int NAUSEA_TICKS = 200;
    public static final String LEFT = "scRadLeft", INSIDE = "scRadInside", WARNED = "scRadWarned";
    /** "Inside" ends only well below the entering level; the warning comes at most once in this many ticks. */
    public static final float LEAVE_LEVEL = 0.1F;
    public static final int WARN_COOLDOWN = 600;
    /** Dose steps: nausea, weakness and hunger, wither, harm. */
    public static final float STAGE_NAUSEA = 10F, STAGE_WEAK = 25F, STAGE_SLOW = 50F, STAGE_WITHER = 75F, STAGE_HARM = 100F;
    /** A field's radiation shield: EU a second for each level it stops round a player. */
    public static final int FIELD_EU_PER_LEVEL = 300;
    /** What one carried item gives: an isotope capsule; a full stack of monazite ore. */
    public static final float CAPSULE_LEVEL = 0.3F, MONAZITE_STACK_LEVEL = 0.25F;
    /** Share of the radiation one block lets through: lead, lead glass, water, any other solid block. */
    public static final float THROUGH_LEAD = 0.02F, THROUGH_LEAD_GLASS = 0.05F, THROUGH_WATER = 0.6F, THROUGH_SOLID = 0.7F;
    /** Nothing reaches past this (a stray sum of many sources is still bounded). */
    public static final float MAX_LEVEL = 20F;

    public static final DamageSource DAMAGE = new DamageSource("sc.radiation").setDamageBypassesArmor();

    private static final class Source {
        /** Its place (a block's; a moving one's - reportEntity - follows it). */
        int x, y, z;
        float level;
        int radius;
        long seen;
        /** A burst that walls don't stop (the Singular Reactor's flash): no blocks in the way count. */
        boolean pierce;

        Source(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    /** dimension -> packed position -> source; a source not reported for two seconds is gone. */
    private static final Map<Integer, Map<Long, Source>> SOURCES = new HashMap<Integer, Map<Long, Source>>();
    /** A moving source's key: this + its entity id (one record per entity; a block's key never reaches it within the world's border). */
    private static final long ENTITY_KEY = Long.MIN_VALUE;
    /** How long a source lives unreported (ticks); dimension -> when its gone ones were last dropped (report does it too). */
    private static final int STALE_TICKS = 40;
    private static final Map<Integer, Long> PURGED = new HashMap<Integer, Long>();

    private RadiationSC() {
    }

    private static long key(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
    }

    /** A source says it's radiating (once a second). */
    public static void report(World w, int x, int y, int z, float level, int radius) {
        report(w, x, y, z, level, radius, false);
    }

    /** A source whose radiation goes through any wall, lead too (the Singular Reactor's flash) - once a second. */
    public static void reportPiercing(World w, int x, int y, int z, float level, int radius) {
        report(w, x, y, z, level, radius, true);
    }

    /**
     * A moving source (a mob: the Overheated) radiating at block (x, y, z) - once a second. One record for the entity, moved
     * with it: keyed by the block, the places it walked through would stay sources for two more seconds and add up.
     */
    public static void reportEntity(Entity e, int x, int y, int z, float level, int radius) {
        if (e != null) {
            put(e.worldObj, ENTITY_KEY + e.getEntityId(), x, y, z, level, radius, false);
        }
    }

    private static void report(World w, int x, int y, int z, float level, int radius, boolean pierce) {
        put(w, key(x, y, z), x, y, z, level, radius, pierce);
    }

    private static void put(World w, long k, int x, int y, int z, float level, int radius, boolean pierce) {
        if (w == null || w.isRemote || level <= 0 || radius <= 0) {
            return;
        }
        Integer dim = Integer.valueOf(w.provider.dimensionId);
        Map<Long, Source> map = SOURCES.get(dim);
        if (map == null) {
            map = new HashMap<Long, Source>();
            SOURCES.put(dim, map);
        }
        long now = w.getTotalWorldTime();
        Long last = PURGED.get(dim);
        if (last == null || now - last.longValue() >= STALE_TICKS || now < last.longValue()) {
            PURGED.put(dim, Long.valueOf(now));                 // the gone ones out here too: no player asking (fromSources) - no growth
            for (Iterator<Source> it = map.values().iterator(); it.hasNext(); ) {
                Source o = it.next();
                if (now - o.seen > STALE_TICKS || now < o.seen) {
                    it.remove();
                }
            }
        }
        Source s = map.get(k);
        if (s == null) {
            s = new Source(x, y, z);
            map.put(k, s);
        }
        s.x = x;
        s.y = y;
        s.z = z;
        s.level = level;
        s.radius = radius;
        s.pierce = pierce;
        s.seen = now;
    }

    /** What the sources send to a point (after distance and the blocks in the way). */
    public static float fromSources(World w, double px, double py, double pz) {
        Map<Long, Source> map = SOURCES.get(w.provider.dimensionId);
        if (map == null) {
            return 0F;
        }
        long now = w.getTotalWorldTime();
        float sum = 0F;
        for (Iterator<Source> it = map.values().iterator(); it.hasNext(); ) {
            Source s = it.next();
            if (now - s.seen > STALE_TICKS || now < s.seen) {
                it.remove();
                continue;
            }
            double sx = s.x + 0.5, sy = s.y + 0.5, sz = s.z + 0.5;
            double d = Math.sqrt((px - sx) * (px - sx) + (py - sy) * (py - sy) + (pz - sz) * (pz - sz));
            if (d >= s.radius) {
                continue;
            }
            float base = (float) (s.level * (1.0 - d / s.radius));
            if (base > 0.01F) {
                sum += s.pierce ? base : base * through(w, sx, sy, sz, px, py, pz, s.x, s.y, s.z);
            }
        }
        return sum;
    }

    /** The part of the sources' radiation at a player that comes from wall-piercing flashes (x the config's multiplier). */
    public static float piercingAt(EntityPlayer p) {
        Map<Long, Source> map = SOURCES.get(p.worldObj.provider.dimensionId);
        if (map == null) {
            return 0F;
        }
        long now = p.worldObj.getTotalWorldTime();
        double px = p.posX, py = p.posY + 1.0, pz = p.posZ;
        float sum = 0F;
        for (Source s : map.values()) {
            if (!s.pierce || now - s.seen > STALE_TICKS || now < s.seen) {
                continue;
            }
            double sx = s.x + 0.5, sy = s.y + 0.5, sz = s.z + 0.5;
            sum += atDistance(s.level, s.radius, Math.sqrt((px - sx) * (px - sx) + (py - sy) * (py - sy) + (pz - sz) * (pz - sz)));
        }
        return Math.min(MAX_LEVEL, sum * ConfigSC.radiationMultiplier);
    }

    /** The share heavy water in the worn leggings adds to the suit's radiation protection, % (0 without it). */
    public static int heavyWaterPct(EntityPlayer p) {
        return com.sc.util.ArmorGasSC.suitAmount(p, com.sc.util.ArmorGasSC.Gas.HEAVY_WATER) > 0 ? com.sc.util.ArmorGasSC.HEAVY_WATER_PCT : 0;
    }

    /** Level of one source at a distance, before any blocks (the handbook's and the screen's numbers). */
    public static float atDistance(float level, int radius, double d) {
        return d >= radius ? 0F : (float) (level * (1.0 - d / radius));
    }

    /**
     * Share of the radiation that gets from one point to another: every block the line passes
     * through takes its part (a voxel walk - a diagonal wall has no gaps). The source's own block
     * and the player's two blocks don't count.
     */
    public static float through(World w, double x0, double y0, double z0, double x1, double y1, double z1, int sx, int sy, int sz) {
        double dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
        int x = MathHelper.floor_double(x0), y = MathHelper.floor_double(y0), z = MathHelper.floor_double(z0);
        int ex = MathHelper.floor_double(x1), ey = MathHelper.floor_double(y1), ez = MathHelper.floor_double(z1);
        int stepX = dx > 0 ? 1 : dx < 0 ? -1 : 0, stepY = dy > 0 ? 1 : dy < 0 ? -1 : 0, stepZ = dz > 0 ? 1 : dz < 0 ? -1 : 0;
        double inf = Double.POSITIVE_INFINITY;
        double tMaxX = stepX == 0 ? inf : (stepX > 0 ? x + 1 - x0 : x0 - x) / Math.abs(dx);
        double tMaxY = stepY == 0 ? inf : (stepY > 0 ? y + 1 - y0 : y0 - y) / Math.abs(dy);
        double tMaxZ = stepZ == 0 ? inf : (stepZ > 0 ? z + 1 - z0 : z0 - z) / Math.abs(dz);
        double dtX = stepX == 0 ? inf : 1.0 / Math.abs(dx), dtY = stepY == 0 ? inf : 1.0 / Math.abs(dy), dtZ = stepZ == 0 ? inf : 1.0 / Math.abs(dz);
        float f = 1F;
        for (int guard = 0; guard < 256; guard++) {
            if (tMaxX <= tMaxY && tMaxX <= tMaxZ) {
                if (tMaxX > 1) {
                    break;
                }
                x += stepX;
                tMaxX += dtX;
            } else if (tMaxY <= tMaxZ) {
                if (tMaxY > 1) {
                    break;
                }
                y += stepY;
                tMaxY += dtY;
            } else {
                if (tMaxZ > 1) {
                    break;
                }
                z += stepZ;
                tMaxZ += dtZ;
            }
            if (x == ex && z == ez && (y == ey || y == ey - 1)) {
                break;                                      // the player's own blocks
            }
            Block b = w.getBlock(x, y, z);
            int meta = w.getBlockMetadata(x, y, z);
            float pass = blockPasses(b, meta);
            // ГН-1 (audit 2026-10-20): a port of a standing build (a tank / store in the wall of a lit Tokamak XV or a compressing
            // Singular reactor - exactly when there is radiation) is part of its shell: it shields as lead glass. Server only,
            // and only blocks with a tile entity are looked up (a map lookup)
            if (pass > THROUGH_LEAD_GLASS && !w.isRemote && b.hasTileEntity(meta)
                    && com.sc.tileentity.TileEntityGeneratorSC.portHolder(w, x, y, z) != null) {
                pass = THROUGH_LEAD_GLASS;
            }
            f *= pass;
            if (f < 0.001F) {
                return 0F;
            }
        }
        return f;
    }

    /** Share one block lets through. */
    public static float blockPasses(Block b) {
        return blockPasses(b, 0);
    }

    /**
     * Any block of lead - ours or another mod's ("blockLead"): a pack that unifies lead (UniDict) crafts only one mod's
     * block, so the reactor shells take any of them too.
     */
    public static boolean isLeadBlock(Block b, int meta) {
        return com.sc.block.BlockMetalSC.isBlockOf("Lead", b, meta);
    }

    public static float blockPasses(Block b, int meta) {
        if (b == null || b.getMaterial() == net.minecraft.block.material.Material.air) {
            return 1F;
        }
        if (b == ModBlocks.leadBlock || b == ModBlocks.capsulePort || isLeadBlock(b, meta)) {
            return THROUGH_LEAD;
        }
        if (com.sc.init.IdeaBlocksSC.dataPort != null && b == com.sc.init.IdeaBlocksSC.dataPort) {
            return THROUGH_LEAD;                        // ОМ-5: the port is made of a lead block and stands in the shell for one
        }
        if (b == ModBlocks.leadGlass) {
            return THROUGH_LEAD_GLASS;
        }
        if (b.getMaterial() == net.minecraft.block.material.Material.water) {
            return THROUGH_WATER;
        }
        return b.isOpaqueCube() ? THROUGH_SOLID : 1F;
    }

    /** What a player carries. */
    public static float carried(EntityPlayer p) {
        float sum = 0F;
        for (ItemStack s : p.inventory.mainInventory) {
            if (s == null) {
                continue;
            }
            if (s.getItem() == ModItems.isotopeCapsule) {
                sum += CAPSULE_LEVEL * s.stackSize;
            } else if (isMonaziteOre(s)) {
                sum += MONAZITE_STACK_LEVEL * s.stackSize / 64F;
            }
        }
        return sum;
    }

    private static boolean isMonaziteOre(ItemStack s) {
        return s.getItem() == net.minecraft.item.Item.getItemFromBlock(ModBlocks.oreSC)
                && s.getItemDamage() == com.sc.util.OreEntry.MONAZITE.meta();
    }

    /** The radiation level where a player is (sources and carried things, x the config's multiplier). */
    public static float levelAt(EntityPlayer p) {
        // + the Substrate's background (Ф4, ПА-1: the Oxide Fields, the Rift - SubstrateRadiationSC, package W)
        float level = fromSources(p.worldObj, p.posX, p.posY + 1.0, p.posZ) + carried(p) + com.sc.dim.SubstrateRadiationSC.background(p);
        return Math.min(MAX_LEVEL, level * ConfigSC.radiationMultiplier);
    }

    public static float doseOf(EntityPlayer p) {
        return p.getEntityData().getFloat(DOSE);
    }

    /** The share of the radiation the protection took last second, %. */
    public static int lastProtection(EntityPlayer p) {
        return p.getEntityData().getInteger(PROT);
    }

    public static void setDose(EntityPlayer p, float dose) {
        p.getEntityData().setFloat(DOSE, Math.max(0F, Math.min(STAGE_HARM, dose)));
    }

    /** The lead suit's share (ConfigSC.leadSuitPartProtection a piece, 22% by default). */
    public static float leadShare(EntityPlayer p) {
        return LeadSuitSC.parts(p) * Math.max(0, Math.min(25, ConfigSC.leadSuitPartProtection)) / 100F;
    }

    /** The radiation shield's share for the worn chestplate and power mode (0 without it). */
    public static int armorSharePct(EntityPlayer p) {
        ItemStack chest = ArmorLogicSC.piece(p, 1);
        if (chest == null) {
            return 0;
        }
        ArmorSuit suit = ArmorLogicSC.suitOf(chest);
        if (suit == null || suit.ordinal() < ArmorSuit.QUANTUM.ordinal()) {
            return 0;
        }
        int pct = ArmorSuit.exoClass(suit) ? ArmorFeature.RAD_EXO_PCT : ArmorFeature.RAD_QUANTUM_PCT;
        return ArmorLogicSC.powerMode(p) == 0 ? pct - ArmorFeature.RAD_ECO_PCT_LESS : pct;
    }

    /** Result flags sent to the client. */
    public static final int F_FIELD = 1, F_LEAD = 2, F_ARMOR = 4, F_ARMOR_FAIL = 8;
    /** БР-2 (audit 2026-10-20): with F_ARMOR_FAIL, its reason (ArmorLogicSC.RAD_FAIL_*) in bits 4-6 - the packet's byte holds them. */
    public static final int F_REASON_SHIFT = 4, F_REASON_MASK = 7;

    /** БР-2, pure: the shield's failure reason in the flags, 0 - none told. */
    public static int reasonOf(int flags) {
        return flags >> F_REASON_SHIFT & F_REASON_MASK;
    }

    /** Once a second, server side. */
    public static void perSecond(EntityPlayer p) {
        if (p.worldObj.isRemote) {
            return;
        }
        if (!ConfigSC.radiation) {
            if (doseOf(p) > 0) {
                setDose(p, 0F);
            }
            send(p, 0F, 0F, 0, 0);
            return;
        }
        float level = levelAt(p);
        float left = level;
        int flags = 0;
        if (left > 0.01F) {
            if (TileEntityFieldGeneratorSC.payRadiationAt(p.worldObj, p, p.posX, p.posY + 1.0, p.posZ, (int) Math.ceil(left * FIELD_EU_PER_LEVEL))) {
                left = 0F;
                flags |= F_FIELD;
            }
        }
        float leadKeep = 1F;                                // the part the lead pieces let through
        if (left > 0.01F && LeadSuitSC.parts(p) > 0) {
            leadKeep = 1F - leadShare(p);
            left *= leadKeep;
            flags |= F_LEAD;
        }
        // heavy water in the leggings (docs/plan-armor-gases.md): an Exo piece stops the wall-piercing
        // flashes outright; any piece adds HEAVY_WATER_PCT to the suit's share. Used only under radiation.
        ItemStack[] worn = com.sc.util.ArmorGasSC.wornSet(p);
        // spent on what reaches the wearer (not on what the field already took), never in creative (no dose there)
        boolean heavy = left > 0.01F && !p.capabilities.isCreativeMode
                && com.sc.util.ArmorGasSC.amountOf(worn, com.sc.util.ArmorGasSC.Gas.HEAVY_WATER) > 0;
        if (heavy) {
            com.sc.util.ArmorGasSC.drainFractionUse(worn, com.sc.util.ArmorGasSC.Gas.HEAVY_WATER,
                    left * com.sc.util.ArmorGasSC.HEAVY_WATER_PER_LEVEL_MIN / 60F);
            if (left > 0.01F && ArmorSuit.exoClass(ArmorLogicSC.suitOf(worn[com.sc.util.ArmorGasSC.LEGS]))) {
                float pierce = Math.min(left, piercingAt(p) * leadKeep);  // the flashes are past the lead too
                if (pierce > 0F) {
                    left -= pierce;
                    flags |= F_ARMOR;
                }
            }
        }
        float beforeSuit = left;
        ItemStack chest = ArmorLogicSC.piece(p, 1);
        boolean shieldOn = chest != null && com.sc.item.ItemArmorSC.isEnabled(chest, ArmorFeature.RAD_SHIELD) && armorSharePct(p) > 0;
        if (left > 0.01F && shieldOn) {
            boolean exo = ArmorSuit.exoClass(ArmorLogicSC.suitOf(chest));
            float absorbed = left * armorSharePct(p) / 100F;
            int eu = (int) Math.ceil(absorbed * (exo ? ArmorFeature.RAD_EXO_EU : ArmorFeature.RAD_QUANTUM_EU));
            if (ArmorLogicSC.active(p, ArmorFeature.RAD_SHIELD) && ArmorLogicSC.pay(p, ArmorFeature.RAD_SHIELD, eu)) {
                left -= absorbed;
                flags |= F_ARMOR;
                NBTTagCompound data = p.getEntityData();
                float heat = data.getFloat(HEAT_FRAC) + absorbed * ArmorFeature.RAD_HEAT_PER_LEVEL;
                int whole = (int) heat;
                data.setFloat(HEAT_FRAC, heat - whole);
                if (whole > 0) {
                    ArmorLogicSC.addHeat(p, whole);
                }
            } else {
                flags |= F_ARMOR_FAIL                       // switched on but overheated or out of charge - БР-2: and why
                        | (ArmorLogicSC.radShieldFailure(p) & F_REASON_MASK) << F_REASON_SHIFT;
            }
        }
        if (heavy && left > 0.01F) {                        // added to the shield's share: Quantum 75 + 20 = 95%
            left -= Math.min(left, beforeSuit * com.sc.util.ArmorGasSC.HEAVY_WATER_PCT / 100F);
            flags |= F_ARMOR;
        }
        float dose = doseOf(p);
        if (left > 0.01F && !p.capabilities.isCreativeMode) {
            dose += left * DOSE_PER_LEVEL;
        } else {
            dose -= DOSE_DECAY;
        }
        setDose(p, dose);
        if (!(p instanceof net.minecraftforge.common.util.FakePlayer) && !p.capabilities.isCreativeMode) {
            // (no connection: a potion effect on a fake player would crash; creative: no sickness)
            float harm = effects(p, doseOf(p)) + acute(p, left);
            if (harm > 0) {
                p.attackEntityFrom(DAMAGE, harm);                           // one blow: a second would fall in the hurt pause
            }
        }
        int prot = level <= 0.01F ? 0 : Math.round((1F - left / level) * 100F);
        p.getEntityData().setInteger(PROT, prot);
        send(p, level, doseOf(p), prot, flags);
    }

    private static void send(EntityPlayer p, float level, float dose, int prot, int flags) {
        if (p instanceof EntityPlayerMP && ((EntityPlayerMP) p).playerNetServerHandler != null
                && !(p instanceof net.minecraftforge.common.util.FakePlayer)) {
            RadiationNetSC.send((EntityPlayerMP) p, level, dose, prot, flags);
        }
    }

    /** What the radiation getting through does at once, and the warning on the way in. */
    /** @return the harm it does this second */
    private static float acute(EntityPlayer p, float left) {
        NBTTagCompound data = p.getEntityData();
        data.setFloat(LEFT, left);
        boolean was = data.getBoolean(INSIDE);
        boolean inside = was ? left >= LEAVE_LEVEL : left >= ENTER_LEVEL;
        long now = p.worldObj.getTotalWorldTime();
        if (inside && !was && now - data.getLong(WARNED) > WARN_COOLDOWN) {
            data.setLong(WARNED, now);
            p.addChatComponentMessage(new net.minecraft.util.ChatComponentTranslation("sc.chat.rad.enter", fmt(left)));
            p.addPotionEffect(new PotionEffect(Potion.confusion.id, NAUSEA_TICKS, 0, true));
        }
        data.setBoolean(INSIDE, inside);
        if (left >= ACUTE_NAUSEA) {
            p.addPotionEffect(new PotionEffect(Potion.confusion.id, NAUSEA_TICKS, 0, true));
        }
        if (left >= ACUTE_SLOW) {
            p.addPotionEffect(new PotionEffect(Potion.moveSlowdown.id, 45, left >= ACUTE_HARM ? 1 : 0, true));
        }
        if (left >= ACUTE_WEAK) {
            p.addPotionEffect(new PotionEffect(Potion.weakness.id, 45, 0, true));
            p.addPotionEffect(new PotionEffect(Potion.hunger.id, 45, 1, true));
        }
        if (left >= ACUTE_HARM) {
            p.addPotionEffect(new PotionEffect(Potion.wither.id, 45, 0, true));
            return 2.0F;
        }
        return 0F;
    }

    /** What the dose does: nausea now and then, then weakness and hunger, then wither, at the top harm every second. */
    /** @return the harm it does this second */
    private static float effects(EntityPlayer p, float dose) {
        if (dose >= STAGE_NAUSEA) {
            PotionEffect now = p.getActivePotionEffect(Potion.confusion);
            if (now == null || now.getDuration() < NAUSEA_TICKS - 60) {
                p.addPotionEffect(new PotionEffect(Potion.confusion.id, NAUSEA_TICKS, 0, true));
            }
        }
        if (dose >= STAGE_WEAK) {
            p.addPotionEffect(new PotionEffect(Potion.weakness.id, 45, 0, true));
            p.addPotionEffect(new PotionEffect(Potion.hunger.id, 45, 0, true));
        }
        if (dose >= STAGE_SLOW) {
            p.addPotionEffect(new PotionEffect(Potion.moveSlowdown.id, 45, 1, true));
            p.addPotionEffect(new PotionEffect(Potion.digSlowdown.id, 45, 1, true));
        }
        if (dose >= STAGE_WITHER) {
            p.addPotionEffect(new PotionEffect(Potion.wither.id, 45, 1, true));
        }
        return dose >= STAGE_HARM ? 2.0F : 0F;
    }

    /** Level the numbers stand for, one decimal ("4.5"). */
    public static String fmt(float level) {
        int tenths = Math.round(level * 10F);
        return (tenths / 10) + "." + (tenths % 10);
    }

    /** Server stop (and tests): forget every source. */
    public static void clearSources() {
        SOURCES.clear();
        PURGED.clear();
        com.sc.block.BlockMetalSC.clearCache();   // keyed by block id - the next world may number its blocks differently
    }

    /** A dimension unloads: its sources go. */
    public static void forgetDimension(int dim) {
        SOURCES.remove(dim);
        PURGED.remove(dim);
    }

    /** The dose keeps up this effect (the suit's cleansing leaves it: radiation sickness isn't a poison). */
    public static boolean sicknessHolds(EntityPlayer p, int potionId) {
        float d = doseOf(p), now = p.getEntityData().getFloat(LEFT);
        return potionId == Potion.confusion.id && (d >= STAGE_NAUSEA || now >= ACUTE_NAUSEA)
                || (potionId == Potion.weakness.id || potionId == Potion.hunger.id) && (d >= STAGE_WEAK || now >= ACUTE_WEAK)
                || potionId == Potion.wither.id && (d >= STAGE_WITHER || now >= ACUTE_HARM);
    }

    /** A new player entity not from a death (leaving the End): the dose goes with it. */
    public static void copy(EntityPlayer from, EntityPlayer to) {
        NBTTagCompound a = from.getEntityData(), b = to.getEntityData();
        b.setFloat(DOSE, a.getFloat(DOSE));
        b.setFloat(HEAT_FRAC, a.getFloat(HEAT_FRAC));
        b.setInteger(NAUSEA, a.getInteger(NAUSEA));
    }

    /** Respawned after a death: the dose goes with the player, but no higher than the weakness step. */
    public static void copyAfterDeath(EntityPlayer from, EntityPlayer to) {
        setDose(to, Math.min(doseOf(from), STAGE_WEAK - 0.1F));
    }
}
