package com.sc.achievement;

import java.util.ArrayList;
import java.util.List;

import com.sc.block.BlockBridgeSC;
import com.sc.block.BlockMachineSC;
import com.sc.energy.GeneratorType;
import com.sc.energy.Tier;
import com.sc.init.ModBlocks;
import com.sc.init.ModItems;
import com.sc.item.ItemArmorSC;
import com.sc.machine.MachineType;
import com.sc.mob.EntityBreakdownWardenSC;
import com.sc.mob.IArmoredMobSC;
import com.sc.ruin.ItemRelicSC;
import com.sc.ruin.RelicItemsSC;
import com.sc.settle.SettlementItemsSC;
import com.sc.util.ArmorSuit;
import com.sc.util.BladeType;
import com.sc.util.DrillType;
import com.sc.util.SiliconMaterial;
import com.sc.util.SingularLevel;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.stats.Achievement;
import net.minecraftforge.common.AchievementPage;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.LivingDeathEvent;

/**
 * The mod's own achievements: the "Silicon Age" page in the achievements screen - six lines (the
 * semiconductors, the energy tiers and the reactors, radiation, the infrastructure after the controller, the
 * suits, the Substrate). Server side: most are an item turning up in the player's inventory (looked over every
 * SCAN_TICKS and on crafting / smelting / pick-up, so machine output, trades and loot count too); the Substrate,
 * the armoured kills and the Breakdown Warden come from their events. Reaching a step grants its locked
 * parents first (each parent is a step on the way), so an old world's progress is caught up at once.
 */
public final class AchievementsSC {

    public static final AchievementsSC INSTANCE = new AchievementsSC();
    private static final int SCAN_TICKS = 40;
    /** The Warden's fight is a group's: everyone this close in its world gets it. */
    private static final double WARDEN_RANGE = 64;

    /** What an item step looks for in one stack. */
    private interface Test {
        boolean has(ItemStack s);
    }

    /** What a whole-player step looks for (the worn armour, the world). */
    private interface PlayerTest {
        boolean has(EntityPlayer p);
    }

    private static final List<Achievement> ALL = new ArrayList<Achievement>();
    private static final List<Achievement> ITEM_A = new ArrayList<Achievement>();
    private static final List<Test> ITEM_T = new ArrayList<Test>();
    private static final List<Achievement> PLAYER_A = new ArrayList<Achievement>();
    private static final List<PlayerTest> PLAYER_T = new ArrayList<PlayerTest>();

    public static Achievement substrate, armoredKill, warden;
    private static boolean done;

    private AchievementsSC() {
    }

    // ------------------------------------------------------------------ the tree

    public static void init() {
        if (done) {
            return;
        }
        done = true;
        // the semiconductors (row 0, then the processors down column 12)
        Achievement start = add("start", 0, 0, new ItemStack(ModItems.manual), null, false,
                new Test() {
                    public boolean has(ItemStack s) {
                        return s.getItem() == ModItems.manual || s.getItem() == ModItems.siliconMaterial;
                    }
                });
        Achievement pureSi = material("pureSi", 2, 0, SiliconMaterial.ELECTRONIC_GRADE_SI, start, false);
        Achievement crystal = material("crystal", 4, 0, SiliconMaterial.SI_INGOT, pureSi, false);
        Achievement wafer = material("wafer", 6, 0, SiliconMaterial.SI_WAFER, crystal, false);
        Achievement transistor = material("transistor", 8, 0, SiliconMaterial.TRANSISTOR, wafer, false);
        Achievement controller = material("controller", 10, 0, SiliconMaterial.CONTROLLER, transistor, false);
        Achievement processor = material("processor", 12, 0, SiliconMaterial.PROCESSOR, controller, false);
        Achievement exoProcessor = material("exoProcessor", 12, 2, SiliconMaterial.EXO_PROCESSOR, processor, false);
        material("singularMatrix", 12, 4, SiliconMaterial.SINGULAR_MATRIX, exoProcessor, true);

        // the energy tiers (row 2, then down column 10)
        Achievement spark = add("spark", 0, 2, ModBlocks.generatorStack(GeneratorType.SOLID_FUEL, 1), start, false,
                new Test() {
                    public boolean has(ItemStack s) {
                        GeneratorType g = ModBlocks.generatorTypeOf(s);
                        return g != null && g != GeneratorType.CREATIVE;
                    }
                });
        Achievement mv = tier("tierMV", 2, 2, Tier.MV, spark, false);
        Achievement hv = tier("tierHV", 4, 2, Tier.HV, mv, false);
        Achievement ev = tier("tierEV", 6, 2, Tier.EV, hv, false);
        Achievement iv = tier("tierIV", 8, 2, Tier.IV, ev, false);
        Achievement qv = tier("tierQV", 10, 2, Tier.QV, iv, false);
        Achievement xv = tier("tierXV", 10, 4, Tier.XV, qv, false);
        Achievement sv = tier("tierSV", 10, 6, Tier.SV, xv, true);
        add("bridge", 8, 6, new ItemStack(ModBlocks.bridge, 1, BlockBridgeSC.CONTROLLER), sv, false, block(ModBlocks.bridge));

        // the reactors (row 4, right to left)
        Achievement fusion = generator("fusion", 6, 4, GeneratorType.FUSION_REACTOR, ev, false);
        Achievement tokamak = generator("tokamak", 4, 4, GeneratorType.TOKAMAK, fusion, false);
        Achievement tokamakXV = generator("tokamakXV", 2, 4, GeneratorType.TOKAMAK_XV, tokamak, false);
        generator("singularReactor", 0, 4, GeneratorType.SINGULAR_REACTOR, tokamakXV, true);

        // radiation (column -2)
        Achievement dosimeter = add("dosimeter", -2, 2, new ItemStack(ModItems.dosimeter), spark, false, item(ModItems.dosimeter));
        addPlayer("leadSuit", -2, 4, new ItemStack(ModItems.leadSuit[1]), dosimeter, false, new PlayerTest() {
            public boolean has(EntityPlayer p) {
                for (int i = 0; i < 4; i++) {
                    ItemStack w = p.inventory.armorInventory[i];
                    if (w == null || !(w.getItem() instanceof com.sc.item.ItemLeadSuitSC)) {
                        return false;
                    }
                }
                return true;
            }
        });

        // after the controller (row -2, right to left)
        // the quarries (2026-12-02): the LV one is made of iron now (no transistor, no controller), so it has a line of its own -
        // the iron drill head (no parent: granting the quarry must not hand out the semiconductors) -> any quarry -> HV and up
        final Item ironHead = ModItems.DRILL_HEADS.get(com.sc.item.ItemDrillHeadSC.Kind.IRON.ordinal());
        Achievement head = add("ironHead", 8, -4, new ItemStack(ironHead), null, false, item(ironHead));
        Achievement quarryLV = add("quarryLV", 10, -4, new ItemStack(ModBlocks.quarrySC, 1, 0), head, false, block(ModBlocks.quarrySC));
        final Item quarryItem = Item.getItemFromBlock(ModBlocks.quarrySC);
        add("quarry", 10, -2, new ItemStack(ModBlocks.quarrySC, 1, 2), quarryLV, false, new Test() {
            public boolean has(ItemStack s) {
                return s.getItem() == quarryItem && s.getItemDamage() >= 2;        // HV, EV, the Exo Drilling Rig
            }
        });
        add("field", 8, -2, new ItemStack(ModBlocks.fieldGeneratorSC), controller, false, block(ModBlocks.fieldGeneratorSC));
        Achievement wireless = add("wireless", 6, -2, new ItemStack(ModBlocks.wirelessTx), controller, false, block(ModBlocks.wirelessTx));
        add("translator", 4, -2, new ItemStack(ModBlocks.quantumTranslator), wireless, false, block(ModBlocks.quantumTranslator));

        // the suits (column -2 upwards, then row -4)
        Achievement nano = suit("nano", -2, 0, ArmorSuit.NANO, start, false);
        addPlayer("fullSet", -4, 0, new ItemStack(ModItems.ARMOR.get(ArmorSuit.NANO)[0]), nano, false, new PlayerTest() {
            public boolean has(EntityPlayer p) {
                ArmorSuit first = null;
                for (int i = 0; i < 4; i++) {
                    ItemStack w = p.inventory.armorInventory[i];
                    if (w == null || !(w.getItem() instanceof ItemArmorSC)) {
                        return false;
                    }
                    ArmorSuit s = ((ItemArmorSC) w.getItem()).getSuit();
                    if (first == null) {
                        first = s;
                    } else if (first != s) {
                        return false;
                    }
                }
                return true;
            }
        });
        Achievement quantum = suit("quantum", -2, -2, ArmorSuit.QUANTUM, nano, false);
        add("armorStation", -4, -2, new ItemStack(ModBlocks.armorStation), quantum, false, block(ModBlocks.armorStation));
        Achievement exo = suit("exo", -2, -4, ArmorSuit.EXO, quantum, false);
        Achievement singular = suit("singularSuit", 0, -4, ArmorSuit.SINGULAR, exo, false);
        add("singularMax", 2, -4, new ItemStack(ModItems.ARMOR.get(ArmorSuit.SINGULAR)[0]), singular, true, new Test() {
            public boolean has(ItemStack s) {
                return s.getItem() instanceof ItemArmorSC && ((ItemArmorSC) s.getItem()).getSuit() == ArmorSuit.SINGULAR
                        && SingularLevel.levelOf(s) >= SingularLevel.MAX;
            }
        });
        final Item sBlade = ModItems.BLADES.get(BladeType.SINGULAR), sDrill = ModItems.DRILLS.get(DrillType.SINGULAR),
                sSaw = ModItems.SAWS.get(com.sc.util.SawType.SINGULAR);
        add("singularTool", 0, -2, new ItemStack(sBlade), singular, false, new Test() {
            public boolean has(ItemStack s) {
                return s.getItem() == sBlade || s.getItem() == sDrill || s.getItem() == sSaw;
            }
        });

        // the Substrate (rows 6 and 8, a line of its own: the way in needs no bridge - the embassies fly there too)
        add("credit", -6, 6, new ItemStack(SettlementItemsSC.creditChip), null, false, item(SettlementItemsSC.creditChip));
        substrate = addPlayer("substrate", -4, 6, new ItemStack(ModBlocks.bridge, 1, BlockBridgeSC.CONTROLLER), null, false,
                new PlayerTest() {
                    public boolean has(EntityPlayer p) {
                        return p.dimension == com.sc.dim.SubstrateSC.dimId();
                    }
                });
        // no parent: the armoured enemies come to the Overworld too (the embassies' raids, the Wanted)
        armoredKill = add("armoredKill", -2, 6, new ItemStack(ModItems.empGun), null, false, null);
        Achievement fragment = add("fragment", -4, 8, RelicItemsSC.relic(ItemRelicSC.KEY_FRAGMENT, 1), substrate, false,
                relic(ItemRelicSC.KEY_FRAGMENT));
        Achievement key = add("breachKey", -2, 8, RelicItemsSC.relic(ItemRelicSC.BREAKDOWN_KEY, 1), fragment, false,
                relic(ItemRelicSC.BREAKDOWN_KEY));
        warden = add("warden", 0, 8, RelicItemsSC.relic(ItemRelicSC.BREAKDOWN_MATRIX, 1), key, true,
                relic(ItemRelicSC.BREAKDOWN_MATRIX));

        AchievementPage.registerAchievementPage(new AchievementPage("Silicon Age", ALL.toArray(new Achievement[ALL.size()])));
        MinecraftForge.EVENT_BUS.register(INSTANCE);
        FMLCommonHandler.instance().bus().register(INSTANCE);
    }

    private static Achievement add(String id, int col, int row, ItemStack icon, Achievement parent, boolean special, Test t) {
        Achievement a = new Achievement("achievement.siliconage." + id, "siliconage." + id, col, row, icon, parent);
        if (parent == null) {
            a.initIndependentStat();
        }
        if (special) {
            a.setSpecial();
        }
        a.registerStat();
        ALL.add(a);
        if (t != null) {
            ITEM_A.add(a);
            ITEM_T.add(t);
        }
        return a;
    }

    private static Achievement addPlayer(String id, int col, int row, ItemStack icon, Achievement parent, boolean special, PlayerTest t) {
        Achievement a = add(id, col, row, icon, parent, special, null);
        PLAYER_A.add(a);
        PLAYER_T.add(t);
        return a;
    }

    private static Achievement material(String id, int col, int row, final SiliconMaterial m, Achievement parent, boolean special) {
        return add(id, col, row, ModItems.siliconMaterial.stackOf(m), parent, special, new Test() {
            public boolean has(ItemStack s) {
                return s.getItem() == ModItems.siliconMaterial && s.getItemDamage() == m.ordinal();
            }
        });
    }

    private static Achievement generator(String id, int col, int row, final GeneratorType g, Achievement parent, boolean special) {
        return add(id, col, row, ModBlocks.generatorStack(g, 1), parent, special, new Test() {
            public boolean has(ItemStack s) {
                return ModBlocks.generatorTypeOf(s) == g;
            }
        });
    }

    private static Achievement tier(String id, int col, int row, final Tier t, Achievement parent, boolean special) {
        return add(id, col, row, new ItemStack(ModBlocks.energyStorageSC, 1, t.ordinal()), parent, special, new Test() {
            public boolean has(ItemStack s) {
                Tier at = tierOf(s);
                return at != null && at.ordinal() >= t.ordinal();
            }
        });
    }

    private static Achievement suit(String id, int col, int row, final ArmorSuit suit, Achievement parent, boolean special) {
        return add(id, col, row, new ItemStack(ModItems.ARMOR.get(suit)[1]), parent, special, new Test() {
            public boolean has(ItemStack s) {
                return s.getItem() instanceof ItemArmorSC && ((ItemArmorSC) s.getItem()).getSuit() == suit;
            }
        });
    }

    private static Test item(final Item it) {
        return new Test() {
            public boolean has(ItemStack s) {
                return it != null && s.getItem() == it;
            }
        };
    }

    private static Test block(Block b) {
        return item(b == null ? null : Item.getItemFromBlock(b));
    }

    private static Test relic(final int meta) {
        return new Test() {
            public boolean has(ItemStack s) {
                return RelicItemsSC.relic != null && s.getItem() == RelicItemsSC.relic && s.getItemDamage() == meta;
            }
        };
    }

    /** The voltage tier a stack stands for: an energy storage, a generator (not the creative one) or a machine. */
    static Tier tierOf(ItemStack s) {
        Block b = Block.getBlockFromItem(s.getItem());
        if (b == null) {
            return null;
        }
        if (b == ModBlocks.energyStorageSC) {
            int m = s.getItemDamage();
            return m >= 0 && m < Tier.values().length ? Tier.values()[m] : null;
        }
        GeneratorType g = ModBlocks.generatorTypeOf(s);
        if (g != null) {
            return g == GeneratorType.CREATIVE ? null : g.tier;
        }
        if (b == ModBlocks.machineSC || b == ModBlocks.machineSC2 || b == ModBlocks.machineSC3) {
            for (MachineType m : MachineType.values()) {
                if (BlockMachineSC.blockFor(m) == b && BlockMachineSC.metaFor(m) == s.getItemDamage()) {
                    return m.tier;
                }
            }
        }
        return null;
    }

    /** Whether stack s earns achievement a (the self-test's; the item steps only). */
    public static boolean earns(Achievement a, ItemStack s) {
        int i = ITEM_A.indexOf(a);
        return i >= 0 && s != null && s.getItem() != null && ITEM_T.get(i).has(s);
    }

    /** The page's achievement with this id (the part after "achievement.siliconage."), or null - the self-test's. */
    public static Achievement byId(String id) {
        for (Achievement a : ALL) {
            if (a.statId.equals("achievement.siliconage." + id)) {
                return a;
            }
        }
        return null;
    }

    /** The page's achievements in order (the self-test's). */
    public static List<Achievement> all() {
        return java.util.Collections.unmodifiableList(ALL);
    }

    /** The voltage tier of a stack - public for the self-test. */
    public static Tier tierOfStack(ItemStack s) {
        return s == null || s.getItem() == null ? null : tierOf(s);
    }

    // ------------------------------------------------------------------ granting

    /** Grants a (its locked parents of this page first); a real player on the server only. */
    public static void grant(EntityPlayer player, Achievement a) {
        if (a == null || !(player instanceof EntityPlayerMP) || player instanceof FakePlayer) {
            return;
        }
        EntityPlayerMP p = (EntityPlayerMP) player;
        if (p.func_147099_x().hasAchievementUnlocked(a)) {
            return;
        }
        if (a.parentAchievement != null && ALL.contains(a.parentAchievement)) {
            grant(p, a.parentAchievement);
        }
        p.triggerAchievement(a);
    }

    private static boolean has(EntityPlayerMP p, Achievement a) {
        return p.func_147099_x().hasAchievementUnlocked(a);
    }

    private static void check(EntityPlayerMP p, ItemStack s) {
        if (s == null || s.getItem() == null) {
            return;
        }
        for (int i = 0; i < ITEM_A.size(); i++) {
            Achievement a = ITEM_A.get(i);
            if (!has(p, a) && ITEM_T.get(i).has(s)) {
                grant(p, a);
            }
        }
    }

    /** Everything the player carries and wears, and the whole-player steps. */
    static void scan(EntityPlayerMP p) {
        for (ItemStack s : p.inventory.mainInventory) {
            check(p, s);
        }
        for (ItemStack s : p.inventory.armorInventory) {
            check(p, s);
        }
        for (int i = 0; i < PLAYER_A.size(); i++) {
            Achievement a = PLAYER_A.get(i);
            if (!has(p, a) && PLAYER_T.get(i).has(p)) {
                grant(p, a);
            }
        }
    }

    private static EntityPlayerMP real(EntityPlayer p) {
        return p instanceof EntityPlayerMP && !(p instanceof FakePlayer) ? (EntityPlayerMP) p : null;
    }

    // ------------------------------------------------------------------ events

    @SubscribeEvent
    public void onTick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || e.player.worldObj.isRemote) {
            return;
        }
        EntityPlayerMP p = real(e.player);
        if (p != null && (p.ticksExisted + p.getEntityId()) % SCAN_TICKS == 0) {
            scan(p);
        }
    }

    @SubscribeEvent
    public void onCrafted(PlayerEvent.ItemCraftedEvent e) {
        EntityPlayerMP p = real(e.player);
        if (p != null) {
            check(p, e.crafting);
        }
    }

    @SubscribeEvent
    public void onSmelted(PlayerEvent.ItemSmeltedEvent e) {
        EntityPlayerMP p = real(e.player);
        if (p != null) {
            check(p, e.smelting);
        }
    }

    @SubscribeEvent
    public void onPickup(PlayerEvent.ItemPickupEvent e) {
        EntityPlayerMP p = real(e.player);
        if (p != null && e.pickedUp != null) {
            check(p, e.pickedUp.getEntityItem());
        }
    }

    @SubscribeEvent
    public void onDimension(PlayerEvent.PlayerChangedDimensionEvent e) {
        if (e.toDim == com.sc.dim.SubstrateSC.dimId()) {
            grant(e.player, substrate);
        }
    }

    @SubscribeEvent
    public void onDeath(LivingDeathEvent e) {
        if (e.entityLiving.worldObj.isRemote || !(e.entityLiving instanceof IArmoredMobSC)) {
            return;
        }
        Entity src = e.source == null ? null : e.source.getEntity();
        if (src instanceof EntityPlayer) {
            grant((EntityPlayer) src, armoredKill);
        }
        if (e.entityLiving instanceof EntityBreakdownWardenSC) {
            for (Object o : e.entityLiving.worldObj.playerEntities) {
                EntityPlayer p = (EntityPlayer) o;
                if (p == src || p.getDistanceSqToEntity(e.entityLiving) <= WARDEN_RANGE * WARDEN_RANGE) {
                    grant(p, armoredKill);
                    grant(p, warden);
                }
            }
        }
    }
}
