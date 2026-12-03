package com.sc.inventory;

import static com.sc.tileentity.TileEntityFactoryAdvSC.*;

import java.util.ArrayList;
import java.util.List;

import com.sc.block.BlockMachineSC;
import com.sc.init.ModBlocks;
import com.sc.init.ModFluids;
import com.sc.init.ModItems;
import com.sc.machine.MachineType;
import com.sc.machine.UpgradeType;
import com.sc.manual.Lang;
import com.sc.tileentity.TileEntityFactoryAdvSC;
import com.sc.tileentity.TileEntityFactorySC;
import com.sc.util.Material;
import com.sc.util.OreEntry;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;

/**
 * The improved plant's «Линии» tab: its lines (a switch, the speed, what holds it, the order); «Схема» - one line's machines from the ore
 * to the metal; a click on a machine - that machine close up (GuiFactoryViewSC).
 */
final class GuiFactoryLinesSC extends GuiFactoryViewSC {

    private static final int ROW_X = 12, ROW_Y = SY + 4, ROW_H = 20, ROW_W = 296, WIDE = 32, SMALL = 20, BAR_W = 58;
    private static final int B_FIRST = 100, B_KINDS = 4, B_SWITCH = 0, B_LESS = 1, B_MORE = 2, B_SCHEME = 3;
    private static final String L = K + "line.";
    private static final String[] LINE_KEYS = {"ores", "magnesium", "aluminium", "steel", "titanium"};
    private static final String[] STATE_KEYS = {"off", "done", "nomachine", "stopped", "noenergy", "full", "nocoal", "nohalite", "nowater", "nomagnesium",
            "noiron", "lye", "slow", "work", "idle", "fortitanium"};
    private static final int[][] ROWS = {{ORE_CRUSH, ORE_WASH, ORE_SPIN, ORE_SMELT}, {MG_CRUSH, MG_BAKE, MG_CELL}, {AL_CRUSH, AL_SPIN, AL_CELL},
            {ST_COAL, ST_BLAST}, {TI_CRUSH, TI_SPIN, TI_REACT, TI_BLAST, MG_CRUSH, MG_BAKE, MG_CELL, TI_SALT}};
    /** Titanium's machines, in ROWS' order. */
    private static final int[][] TITANIUM_AT = {{43, 45}, {85, 45}, {180, 45}, {234, 45}, {43, 74}, {85, 74}, {127, 74}, {85, 103}};

    private final TileEntityFactoryAdvSC adv;
    private final List<GuiButton> mine = new ArrayList<GuiButton>();
    private final ItemStack[] ores = {ore(OreEntry.CHALCOPYRITE), ore(OreEntry.MAGNESITE), ore(OreEntry.BAUXITE), new ItemStack(Items.coal), ore(OreEntry.ILMENITE)},
            metals = {ingot(Material.COPPER), ingot(Material.MAGNESIUM), ingot(Material.ALUMINIUM), ingot(Material.STEEL), ingot(Material.TITANIUM)};
    private final ItemStack halite = ore(OreEntry.HALITE), disposal = new ItemStack(ModBlocks.disposalTank);
    /** The line shown (-1: the list), the tick it was opened on. */
    private int line = -1, opened = -1;

    GuiFactoryLinesSC(GuiFactorySC gui, ContainerFactorySC box, TileEntityFactoryAdvSC te) {
        super(gui, box, te);
        adv = te;
    }

    private static ItemStack ore(OreEntry e) {
        return new ItemStack(ModBlocks.oreSC, 1, e.meta());
    }

    private static ItemStack ingot(Material m) {
        return ModItems.ingot.stackOf(m);
    }

    // ------------------------------------------------------------------ the buttons

    @Override
    void buttons(int x, int y, List<GuiButton> to) {
        mine.clear();
        for (int l = 0; l < LINES; l++) {
            int id = B_FIRST + l * B_KINDS, ry = y + ROW_Y + l * ROW_H;
            mine.add(new Switch(id + B_SWITCH, x + 15, ry + 5));
            mine.add(new TextFitSC.Button(id + B_LESS, x + 247, ry + 3, 13, 12, "-"));
            mine.add(new TextFitSC.Button(id + B_MORE, x + 261, ry + 3, 13, 12, "+"));
            mine.add(new TextFitSC.Button(id + B_SCHEME, x + 276, ry + 3, 30, 12, Lang.tr(L + "scheme")));
        }
        to.addAll(mine);
    }

    @Override
    void refresh(boolean shown) {
        for (GuiButton b : mine) {
            int l = (b.id - B_FIRST) / B_KINDS, what = (b.id - B_FIRST) % B_KINDS;
            b.visible = shown && whole() && line < 0;
            b.enabled = what != B_LESS && what != B_MORE || adv.info(l, INFO_ON) != 0 && (what == B_MORE || adv.info(l, INFO_ORDER) > 0);
            if (b instanceof Switch) {
                ((Switch) b).on = adv.info(l, INFO_ON) != 0;
            }
        }
    }

    @Override
    boolean action(GuiButton b) {
        if (b.id < B_FIRST) {
            return false;
        }
        int l = (b.id - B_FIRST) / B_KINDS, what = (b.id - B_FIRST) % B_KINDS;
        if (what == B_SCHEME) {
            line = l;
            stage = ROWS[l][0];
            opened = clock;
        } else {
            gui.send(ContainerFactorySC.BTN_LINE + l * ContainerFactorySC.LINE_BTNS + (what > 0 && GuiScreen.isShiftKeyDown() ? what + 2 : what));
        }
        return true;
    }

    /** The line's switch: green with the knob at the right - on. */
    private static final class Switch extends GuiButton {
        boolean on;

        Switch(int id, int x, int y) {
            super(id, x, y, 15, 8, "");
        }

        @Override
        public void drawButton(Minecraft mc, int mx, int my) {
            if (visible) {
                boolean over = mx >= xPosition && my >= yPosition && mx < xPosition + width && my < yPosition + height;
                rect(xPosition, yPosition, width, height, over ? 0xFFFFFFFF : 0xFF000000);
                rect(xPosition + 1, yPosition + 1, width - 2, height - 2, on ? 0xFF28703C : 0xFF3C424A);
                rect(xPosition + (on ? 8 : 1), yPosition + 1, 6, 6, 0xFFD2DCE1);
            }
        }
    }

    @Override
    String backText() {
        return close() ? Lang.tr(L + "back") : whole() && line >= 0 ? Lang.tr(L + "all") : null;
    }

    @Override
    void back() {
        if (whole()) {
            line = -1;
        } else {
            super.back();
        }
    }

    /** In the scheme - every machine of the line. */
    @Override
    int[] taken() {
        return close() ? super.taken() : row();
    }

    @Override
    boolean click(int x, int y) {
        return line >= 0 && opened != clock && super.click(x, y);
    }

    // ------------------------------------------------------------------ the list of lines

    @Override
    void picture(int mx, int my) {
        if (line >= 0) {
            scheme(mx - gui.left(), my - gui.top());
            return;
        }
        for (int l = 0; l < LINES; l++) {
            int y = ROW_Y + l * ROW_H;
            boolean on = adv.info(l, INFO_ON) != 0 || state(l) == L_FOR_TITANIUM;
            gui.item(metals[l], 33, y + 1);
            gui.fit(Lang.tr(L + LINE_KEYS[l]), 52, y + 1, 44, on ? GuiHoloSC.VALUE : GuiHoloSC.IDLE);
            gui.fit(adv.info(l, INFO_RATE) > 0 ? speedText(l) : "-", 52, y + 9, 44, GuiHoloSC.LABEL);
            gui.fit(stateText(l), 99, y + 5, 80, colour(l));
            hover(99, y + 2, 80, 14, helpText(l));
            order(l, 184, y + 1);
            hover(184, y + 1, 60, 16, Lang.tr(L + "order.help"));
            hover(ROW_X + 2, y + 2, 84, 14, Lang.tr(L + "about." + LINE_KEYS[l]));
        }
        power();
    }

    @Override
    void background(int x, int y) {
        for (int l = 0; l < LINES && line < 0; l++) {
            rect(x + ROW_X, y + ROW_Y + l * ROW_H, ROW_W, ROW_H - 2, GuiHoloSC.CYAN_DIM);
            rect(x + ROW_X + 1, y + ROW_Y + l * ROW_H + 1, ROW_W - 2, ROW_H - 4, 0xFF0A121C);
        }
    }

    private void order(int l, int x, int y) {
        int order = adv.info(l, INFO_ORDER), made = Math.min(order, adv.info(l, INFO_MADE));
        if (order == 0) {
            gui.fit(Lang.tr(L + "noorder"), x, y + 4, 60, GuiHoloSC.IDLE);
            return;
        }
        gui.fit(Lang.tr(L + "order", made, order), x, y, 60, GuiHoloSC.VALUE);
        rect(x, y + 11, BAR_W, 3, 0xFF1A2A38);
        rect(x, y + 11, (int) ((long) BAR_W * made / order), 3, GuiHoloSC.CYAN);
    }

    /** The bottom line: whether the energy is enough. */
    private void power() {
        int need = adv.info(P_NEED), income = adv.info(P_INCOME), st = te.status();
        String text;
        int colour = GuiHoloSC.WARN;
        if (st == TileEntityFactorySC.S_UNFORMED) {
            text = Lang.tr(K + "info.unformed");
            colour = GuiHoloSC.BAD;
        } else if (te.count(TileEntityFactorySC.C_SOCKET) == 0) {
            text = Lang.tr(K + "info.nosocket");
        } else {
            boolean enough = income >= need || te.getEnergyStored() > te.getMaxEnergyStored() * 0.95;
            text = Lang.tr(L + (enough ? "power" : "power.less"), GuiFactorySC.num(need), GuiFactorySC.num(income));
            colour = enough ? GuiHoloSC.OK : GuiHoloSC.WARN;
        }
        gui.fit(text, ROW_X + 2, SY + SH - 13, ROW_W - 4, colour);
    }

    private int state(int l) {
        return adv.info(l, INFO_STATE) & 255;
    }

    private String stateText(int l) {
        return Lang.tr(L + "state." + STATE_KEYS[state(l)], Lang.tr(L + "kinds." + (adv.info(l, INFO_STATE) >> 8)));
    }

    private String helpText(int l) {
        return Lang.tr(L + "help." + STATE_KEYS[state(l)], Lang.tr(L + "kinds." + (adv.info(l, INFO_STATE) >> 8)));
    }

    private int colour(int l) {
        switch (state(l)) {
            case L_WORK:
            case L_FOR_TITANIUM:
                return GuiHoloSC.OK;
            case L_OFF:
                return GuiHoloSC.IDLE;
            case L_IDLE:
            case L_DONE:
                return GuiHoloSC.LABEL;
            case L_SLOW:
            case L_STOPPED:
                return GuiHoloSC.WARN;
            default:
                return GuiHoloSC.BAD;
        }
    }

    private String speedText(int l) {
        return Lang.tr(l == ORES ? K + "perf" : L + "perf", adv.info(l, INFO_RATE));
    }

    // ------------------------------------------------------------------ a line's scheme

    private int size() {
        return line == TITANIUM ? SMALL : WIDE;
    }

    /** The i-th machine's left top corner. */
    private int[] at(int i) {
        int step = 230 / row().length;
        return line == TITANIUM ? TITANIUM_AT[i] : new int[]{46 + step * i + (step - WIDE) / 2, SY + 10};
    }

    private int index(int s) {
        int i = 0;
        for (int k = 0; k < row().length; k++) {
            i = row()[k] == s ? k : i;
        }
        return i;
    }

    @Override
    int[] row() {
        return ROWS[Math.max(0, line)];
    }

    @Override
    int[] centre(int s) {
        int[] a = at(index(s));
        return new int[]{a[0] + size() / 2, a[1] + size() / 2};
    }

    @Override
    boolean over(int s, int x, int y) {
        int[] a = at(index(s));
        return line >= 0 && GuiGaugeSC.isOver(a[0] - 1, a[1] - 1, size() + 2, size() + 2, x, y);
    }

    private void scheme(int mx, int my) {
        int n = row().length, last = SX + SW - 28;
        if (line == TITANIUM) {
            titanium();
        } else {
            int y = SY + 18, mid = y + 8;
            gui.item(ores[line], 18, y);
            hover(18, y, 16, 16, ores[line].getDisplayName());
            for (int i = 0; i <= n; i++) {
                arrow(i == 0 ? 37 : at(i - 1)[0] + WIDE + 4, mid, i == n ? last - 3 : at(i)[0] - 4);
            }
            gui.item(metals[line], last, y);
            hover(last, y, 16, 16, metals[line].getDisplayName());
        }
        for (int i = 0; i < n; i++) {
            machine(row()[i], at(i)[0], at(i)[1], over(row()[i], mx, my));
        }
        boolean ti = line == TITANIUM;
        int x = ti ? 200 : 18, w = ti ? RIGHT - x : 175, y = ti ? 90 : SY + 66;
        gui.fit(adv.info(line, INFO_RATE) > 0 ? speedText(line) : Lang.tr(L + LINE_KEYS[line]), x, y, w, GuiHoloSC.VALUE);
        String hint = state(line) == L_WORK || state(line) == L_OFF ? stateText(line) : helpText(line);
        lines(hint, x, y + 9, w, y + 18, colour(line));
        hover(x, y + 9, w, 18, hint);
        order(line, ti ? x : 224, ti ? y + 28 : y);
        int left = adv.info(line, INFO_LEFT);
        if (left >= 0 && adv.info(line, INFO_RATE) > 0) {
            gui.fit(Lang.tr(L + "left", GuiFactorySC.duration(left), Lang.tr(L + "left." + (line == STEEL && adv.info(line, INFO_LEFT_OF) == LEFT_ORE ? "iron"
                    : String.valueOf(adv.info(line, INFO_LEFT_OF))))), 153, SY + SH - 15, RIGHT - 153, left < 600 ? GuiHoloSC.WARN : GuiHoloSC.LABEL);
        }
    }

    private void titanium() {
        int a = 55, b = 84, c = 113, flow = GuiHoloSC.CYAN_MID;
        source(ores[TITANIUM], 14, a - 8);
        source(ores[MAGNESIUM], 14, b - 8);
        source(halite, 14, c - 8);
        arrow(31, a, 41);
        arrow(64, a, 83);
        arrow(107, a, 178);
        source(ModItems.dust.stackOf(Material.TITANIUM), 110, a - 8);
        gui.fit(Lang.tr(L + "coal"), 129, a - 10, 46, GuiHoloSC.LABEL);
        arrow(202, a, 232);
        gui.fit("TiCl4", 204, a - 10, 26, GuiHoloSC.LABEL);
        arrow(256, a, 276);
        source(metals[TITANIUM], 282, a - 8);
        arrow(31, b, 41);
        arrow(64, b, 83);
        arrow(107, b, 125);
        source(metals[MAGNESIUM], 151, b - 8);
        rect(169, b, 17, 1, flow);                                          // the magnesium passes the chlorine pipe
        rect(194, b, 51, 1, flow);
        gui.fit(Lang.tr(L + "magnesium.in"), 197, b - 9, 44, GuiHoloSC.LABEL);
        up(244, 68, b);
        arrow(31, c, 83);
        gui.fit(Lang.tr(L + "water"), 36, c - 10, 44, GuiHoloSC.LABEL);
        rect(107, c - 4, 84, 1, flow);
        gui.fit(Lang.tr(L + "chlorine"), 112, c - 13, 72, GuiHoloSC.LABEL);
        up(190, 68, c - 4);
        rect(107, c + 6, 48, 1, 0xFF508250);
        head(155, c + 6, 0xFF508250);
        gui.fit(Lang.tr(L + "lye"), 112, c + 8, 42, GuiHoloSC.LABEL);
        boolean tank = te.count(TileEntityFactorySC.C_DISPOSAL) > 0;
        if (tank) {
            gui.item(disposal, 162, c - 2);
        } else {
            part(com.sc.block.BlockFactorySC.FLUID_HATCH, 162, c - 2);
        }
        hover(162, c - 2, 16, 16, Lang.tr(L + (tank ? "lye.gone" : "lye.out")));
    }

    private void source(ItemStack s, int x, int y) {
        gui.item(s, x, y);
        hover(x, y, 16, 16, s.getDisplayName());
    }

    private boolean flows() {
        return state(line) == L_WORK || state(line) == L_SLOW;
    }

    private void arrow(int x0, int y, int x1) {
        rect(x0, y, x1 - x0, 1, GuiHoloSC.CYAN_MID);
        if (flows()) {
            rect(x0 + belt / 2 % Math.max(1, x1 - x0), y, 2, 1, 0xFFFFFFFF);
        }
        head(x1, y, GuiHoloSC.CYAN_MID);
    }

    private static void head(int x, int y, int c) {
        rect(x - 2, y - 2, 1, 5, c);
        rect(x - 1, y - 1, 1, 3, c);
        rect(x, y, 1, 1, c);
    }

    private static void up(int x, int top, int bottom) {
        rect(x, top, 1, bottom - top + 1, GuiHoloSC.CYAN_MID);
        rect(x - 1, top + 1, 3, 1, GuiHoloSC.CYAN_MID);
        rect(x - 2, top + 2, 5, 1, GuiHoloSC.CYAN_MID);
    }

    private void machine(int s, int x, int y, boolean over) {
        int n = box.stageCount[s], m = size();
        boolean bad = slow(s) || dry(s), run = running(s);
        if (n == 0) {
            rect(x, y, m, m, 0xFF0E161E);
            dashes(x, y, m, m);
        } else {
            rect(x - 1, y - 1, m + 2, m + 2, over ? 0xFFFFFFFF : bad ? 0xFFFFB040 : run ? GuiHoloSC.CYAN : GuiHoloSC.CYAN_DIM);
            face(type(s), x, y, m);
        }
        rect(x + m - 6, y + m - 7, 10, 9, 0xFF000000);
        gui.fitC("x" + n, x + m - 5, y + m - 6, 9, n == 0 ? GuiHoloSC.BAD : bad ? GuiHoloSC.WARN : GuiHoloSC.VALUE);
        if (line != TITANIUM) {
            int step = 230 / row().length, cx = x + m / 2 - step / 2;
            gui.fitC(name(s), cx + 1, y + m + 5, step - 2, n == 0 ? GuiHoloSC.IDLE : GuiHoloSC.VALUE);
            String with = s == ORE_WASH ? "water" : s == ST_BLAST ? "iron" : null;
            if (with != null) {
                gui.fitC(Lang.tr(L + with), cx + 1, y + m + 14, step - 2, GuiHoloSC.LABEL);
            }
        }
        if (over) {
            List<String> tip = new ArrayList<String>();
            tip.add(names(s) + ": " + n);
            tip.add(n == 0 ? missing(s) : Lang.tr(K + "busy", box.stageBusy[s], n));
            if (box.stageJob[s] != null) {
                tip.add(Lang.tr(K + "now", box.stageJob[s].getDisplayName(), box.stageProgress[s]));
            }
            if (slow(s)) {
                tip.add(Lang.tr(K + "slow.help"));
            }
            tip.add("§8" + Lang.tr(K + "look"));
            TextFitSC.hover(gui.left() + x - 1, gui.top() + y - 1, m + 2, m + 2, tip);
        }
    }

    private String missing(int s) {
        return Lang.tr(s == ORE_WASH ? K + "skip.wash" : s == ORE_SPIN ? K + "skip.spin" : s == ORE_SMELT ? K + "skip.smelt" : L + "needed");
    }

    // ------------------------------------------------------------------ a machine close up

    @Override
    void follow() {
        ItemStack job = box.stageJob[stage];
        made[stage] = job == null || whole() ? null : te.resultOf(stage, job);
    }

    /** The reactor and the salt's electrolyser make gases. */
    @Override
    void product(int s, int x, int y) {
        Fluid f = s == TI_REACT ? ModFluids.ticl4 : s == TI_SALT ? ModFluids.chlorine : null;
        if (f == null) {
            super.product(s, x, y);
            return;
        }
        icon(f.getStillIcon(), x, y, 12);
        hover(x, y, 12, 12, f.getLocalizedName(new net.minecraftforge.fluids.FluidStack(f, 1)));
    }

    @Override
    boolean arrows() {
        return line != TITANIUM;
    }

    @Override
    MachineType type(int s) {
        return kindOf(s) == K_FURNACE ? furnaceType() : typeOf(kindOf(s));
    }

    @Override
    String name(int s) {
        return Lang.tr(L + "kind." + kindOf(s));
    }

    @Override
    String names(int s) {
        return kindOf(s) == K_CELL ? name(s) : BlockMachineSC.stackOf(type(s), 1).getDisplayName();
    }

    @Override
    boolean slow(int s) {
        return (adv.info(P_SLOW) >> kindOf(s) & 1) != 0;
    }

    @Override
    boolean dry(int s) {
        return (s == ORE_WASH || s == TI_SALT) && box.stageCount[s] > 0 && !te.washWater() && !running(s);
    }

    @Override
    void scene(int s, int x, int y, int w, int h, float t, boolean run, float p) {
        switch (kindOf(s)) {
            case K_CRUSHER:
                GuiSceneSC.crusher(x, y, w, h, t, run, p);
                break;
            case K_WASHER:
                GuiSceneSC.washer(x, y, w, h, t, run, te.inTank().getFluidAmount() / (float) te.tankCapacity());
                break;
            case K_CENTRIFUGE:
                GuiSceneSC.centrifuge(x, y, w, h, t, run, p, s == TI_SPIN ? 0xFFB8A8D0 : 0xFFB8A898);
                break;
            case K_KILN:
                GuiSceneSC.kiln(x, y, w, h, t, run, p, 0xFFD8D0C0, 0xFFF4F0E8);
                break;
            case K_CELL:
                GuiSceneSC.electrolysisCell(x, y, w, h, t, run, s == TI_SALT ? 0xFFC8E65A : 0, 0);
                break;
            case K_REACTOR:
                GuiSceneSC.flask(x, y, w, h, t, run, 0xFFC8E65A, 0xFF484848, 0xFFB8D8C8, p);
                break;
            case K_BLAST:
                GuiSceneSC.furnace(x, y, w, h, t, run, run ? 1F : 0.15F);
                break;
            default:
                furnace(s, x, y, w, h, t, run);
                break;
        }
    }

    @Override
    String own(int s) {
        if (s == ORE_WASH) {
            return waterText();
        }
        if (s == ORE_SPIN || s == TI_SPIN || s == AL_SPIN) {
            return Lang.tr(K + "byproducts", GuiFactorySC.num(box.byproducts));
        }
        if (s == TI_REACT || s == TI_SALT) {
            return Lang.tr(L + "gas", Lang.tr(L + "chlorine.name"), GuiFactorySC.num(adv.info(P_CHLORINE)));
        }
        if (s == TI_BLAST) {
            return Lang.tr(L + "gas", "TiCl4", GuiFactorySC.num(adv.info(P_TICL4)));
        }
        return Lang.tr(K + "speed", GuiFactorySC.speed(te.upgradeCount(UpgradeType.OVERCLOCKER)));
    }

    @Override
    String advice(int s, int n, boolean dry, boolean slow, boolean run) {
        return n == 0 ? missing(s) : dry ? Lang.tr(s == ORE_WASH ? K + "info.nowater" : L + "help.nowater") : slow ? Lang.tr(K + "slow.short")
                : run ? Lang.tr(K + "keepsup") : "";
    }

    @Override
    boolean adviceWarns(int s, int n) {
        return n == 0;
    }

    @Override
    void corner() {
        if (adv.info(line, INFO_RATE) > 0) {
            right(speedText(line), SY + 104, GuiHoloSC.VALUE);
        }
    }
}
