package com.sc.debug;

import java.io.InputStream;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.sc.achievement.AchievementsSC;
import com.sc.block.BlockMachineSC;
import com.sc.energy.GeneratorType;
import com.sc.energy.Tier;
import com.sc.init.ModBlocks;
import com.sc.machine.MachineType;

import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.stats.Achievement;
import net.minecraft.stats.StatList;
import net.minecraftforge.common.AchievementPage;

/** The "Silicon Age" achievements page (com.sc.achievement.AchievementsSC). */
final class SelfTestAchievementsSC {

    private SelfTestAchievementsSC() {
    }

    static void run() {
        List<Achievement> all = AchievementsSC.all();
        SelfTestSC.check(all.size() == 42, "achievements: 42 on the page (" + all.size() + ")");
        SelfTestSC.check(AchievementPage.getAchievementPage("Silicon Age") != null, "achievements: the page is registered");
        Set<String> ids = new HashSet<String>(), cells = new HashSet<String>();
        String ru = lang("ru_RU"), en = lang("en_US");
        boolean unique = true, stats = true, parents = true, cellsOk = true, langOk = true;
        String missing = "";
        for (Achievement a : all) {
            unique &= ids.add(a.statId);
            stats &= StatList.func_151177_a(a.statId) == a;
            parents &= a.parentAchievement == null || all.contains(a.parentAchievement);
            cellsOk &= cells.add(a.displayColumn + "," + a.displayRow);
            String key = a.statId;
            for (String k : new String[]{key + "=", key + ".desc="}) {
                if (ru == null || en == null || !ru.contains("\n" + k) || !en.contains("\n" + k)) {
                    langOk = false;
                    missing = k;
                }
            }
        }
        SelfTestSC.check(unique, "achievements: unique ids");
        SelfTestSC.check(stats, "achievements: every one is in the stat list");
        SelfTestSC.check(parents, "achievements: the parents are on the page");
        SelfTestSC.check(cellsOk, "achievements: no two in one cell");
        SelfTestSC.check(langOk, "achievements: the names and descriptions in ru_RU and en_US " + missing);

        SelfTestSC.check(AchievementsSC.tierOfStack(new ItemStack(ModBlocks.energyStorageSC, 1, Tier.SV.ordinal())) == Tier.SV,
                "achievements: an SV energy storage is SV");
        SelfTestSC.check(AchievementsSC.tierOfStack(ModBlocks.generatorStack(GeneratorType.SINGULAR_REACTOR, 1)) == Tier.SV,
                "achievements: the Singular Reactor is SV");
        SelfTestSC.check(AchievementsSC.tierOfStack(ModBlocks.generatorStack(GeneratorType.CREATIVE, 1)) == null,
                "achievements: the creative generator is no tier");
        SelfTestSC.check(AchievementsSC.tierOfStack(BlockMachineSC.stackOf(MachineType.EUV_LITHOGRAPH, 1)) == Tier.QV,
                "achievements: the EUV Lithograph is QV");
        SelfTestSC.check(AchievementsSC.tierOfStack(BlockMachineSC.stackOf(MachineType.CRUSHER, 1)) == Tier.LV,
                "achievements: the Crusher is LV");
        SelfTestSC.check(AchievementsSC.tierOfStack(new ItemStack(Blocks.stone)) == null, "achievements: stone is no tier");
    }

    private static String lang(String name) {
        InputStream in = SelfTestAchievementsSC.class.getResourceAsStream("/assets/siliconage/lang/" + name + ".lang");
        if (in == null) {
            return null;
        }
        try {
            return "\n" + org.apache.commons.io.IOUtils.toString(in, "UTF-8").replace("\r", "");
        } catch (Exception e) {
            return null;
        } finally {
            org.apache.commons.io.IOUtils.closeQuietly(in);
        }
    }
}
