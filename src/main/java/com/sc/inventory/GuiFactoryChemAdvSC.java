package com.sc.inventory;

import static com.sc.tileentity.FactoryLinesSC.*;
import static com.sc.tileentity.TileEntityFactoryChemAdvSC.*;

import java.util.ArrayList;
import java.util.List;

import com.sc.block.BlockMachineSC;
import com.sc.machine.MachineRecipe;
import com.sc.machine.MachineType;
import com.sc.manual.Lang;
import com.sc.tileentity.TileEntityFactoryChemAdvSC;
import com.sc.tileentity.TileEntityFactoryHatchSC;
import com.sc.tileentity.TileEntityFactorySC;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

/**
 * The Improved Chemical Plant's screen (2026-12-06): «Вещества» - the 22 substances, a group filter above, seven rows at a time (the wheel
 * scrolls): the switch, the colour, the name, what holds it, «N из M вёдер», - and +, the output mode, «Схема» - what it is made of, built
 * from the recipes; «Склад» - the store 9 x 3, the outputs; «Баки» - every tank, big; «Люки» - what each fluid hatch gives (a click - on, Shift - back).
 * A row's buttons pick their line first (ContainerFactorySC: a negative button), then act on it.
 */
final class GuiFactoryChemAdvSC extends GuiFactoryViewSC {

    private static final String C = K + "chemAdv.", CH = K + "chem.";
    private static final String[] STATES = {"off", "full", "stopped", "noenergy", "plates", "wait", "lacks", "queue", "work"};
    /** The list: rows shown, where, how tall; the columns. */
    private static final int ROWS = 7, ROW_Y = SY + 17, STEP = 13, H = 12, LIST_X = 12, LIST_W = 292;
    private static final int SQ_X = 31, NAME_X = 42, NAME_W = 56, STATE_X = 100, STATE_W = 60, KEEP_X = 162, KEEP_W = 52, LESS_X = 216,
            MORE_X = 228, MODE_X = 241, MODE_W = 33, SCHEME_X = 276, SCHEME_W = 28;
    private static final int B_ROW = 200, ROW_BTNS = 5, B_SWITCH = 0, B_LESS = 1, B_MORE = 2, B_MODE = 3, B_SCHEME = 4, B_GROUP = 300, B_HATCH = 320;
    /** The scheme: machines in a row, the side one under. */
    private static final int M = 20, ROW = SY + 18, ROW_2 = SY + 54, FIRST_X = 52, GAP = 61;
    /** «Баки»: two rows of 12 - the short name, the tank, how much; a cell's width, the first cell, the rows' tops and step. */
    private static final int T_COLS = 12, T_CELL = 24, T_X = SX + (SW - T_COLS * T_CELL) / 2, T_Y = SY + 14, T_ROW = 53, T_W = 18, T_H = 33;

    private final TileEntityFactoryChemAdvSC chem;
    private final List<GuiButton> rows = new ArrayList<GuiButton>(), groups = new ArrayList<GuiButton>(), hatches = new ArrayList<GuiButton>();
    /** The group shown (-1: all), the first row shown, the line whose scheme is open (-1: the list), the tick it was opened on. */
    private int group = -1, top, line = -1, opened = -1;

    GuiFactoryChemAdvSC(GuiFactorySC gui, ContainerFactorySC box, TileEntityFactoryChemAdvSC te) {
        super(gui, box, te);
        chem = te;
    }

    private static String fluidName(int f) {
        return Lang.tr(C + "fluid." + f);
    }

    private static int colourOf(int f) {
        return 0xFF000000 | GuiTankGaugeSC.colourOf(fluid(f));
    }

    /** The lines the filter lets through. */
    private int[] shown() {
        int from = group < 0 ? 0 : GROUPS[group] - 1, to = group < 0 ? LINES : GROUPS[group + 1] - 1;
        int[] all = new int[to - from];
        for (int i = 0; i < all.length; i++) {
            all[i] = from + i;
        }
        return all;
    }

    private boolean listed() {
        return box.tab() == ContainerFactorySC.TAB_CHAIN && whole() && line < 0;
    }

    // ------------------------------------------------------------------ the buttons

    @Override
    void buttons(int x, int y, List<GuiButton> to) {
        rows.clear();
        groups.clear();
        hatches.clear();
        int gx = x + LIST_X;
        for (int g = -1; g < GROUPS.length - 1; g++) {
            int w = g < 0 ? 26 : 44;
            groups.add(new TextFitSC.Choice(B_GROUP + g + 1, gx, y + SY + 3, w - 1, 11, Lang.tr(C + "group." + (g < 0 ? "all" : String.valueOf(g)))));
            gx += w;
        }
        for (int r = 0; r < ROWS; r++) {
            int id = B_ROW + r * ROW_BTNS, ry = y + ROW_Y + r * STEP;
            rows.add(new GuiFactoryListSC.Switch(id + B_SWITCH, x + LIST_X + 3, ry + (H - 8) / 2));
            rows.add(new TextFitSC.Button(id + B_LESS, x + LESS_X, ry + 1, 11, H - 2, "-"));
            rows.add(new TextFitSC.Button(id + B_MORE, x + MORE_X, ry + 1, 11, H - 2, "+"));
            rows.add(new TextFitSC.Button(id + B_MODE, x + MODE_X, ry + 1, MODE_W, H - 2, ""));
            rows.add(new TextFitSC.Button(id + B_SCHEME, x + SCHEME_X, ry + 1, SCHEME_W, H - 2, Lang.tr(GuiFactoryListSC.L + "scheme")));
        }
        for (int r = 0; r < GuiFactorySC.ROWS; r++) {
            hatches.add(new TextFitSC.Button(B_HATCH + r, x + 130, y + GuiFactorySC.ROW_Y + r * GuiFactorySC.ROW_H, 62, 11, ""));
        }
        to.addAll(groups);
        to.addAll(rows);
        to.addAll(hatches);
    }

    @Override
    void refresh(boolean shown) {
        int[] lines = shown();
        top = Math.max(0, Math.min(top, lines.length - ROWS));
        for (GuiButton b : groups) {
            b.visible = listed();
            b.enabled = b.id - B_GROUP - 1 != group;
        }
        for (GuiButton b : rows) {
            int r = (b.id - B_ROW) / ROW_BTNS, what = (b.id - B_ROW) % ROW_BTNS, l = top + r < lines.length ? lines[top + r] : -1;
            b.visible = listed() && l >= 0;
            if (l < 0) {
                continue;
            }
            boolean on = chem.info(l, INFO_ON) != 0;
            b.enabled = what != B_LESS && what != B_MORE || on && (what == B_MORE || chem.info(l, INFO_ORDER) > 1);
            if (b instanceof GuiFactoryListSC.Switch) {
                ((GuiFactoryListSC.Switch) b).on = on;
            } else if (what == B_MODE) {
                b.displayString = Lang.tr(C + "mode." + chem.info(l, INFO_MODE));
            }
        }
        for (int r = 0; r < hatches.size(); r++) {
            GuiButton b = hatches.get(r);
            b.visible = box.tab() == ContainerFactorySC.TAB_HATCHES && hatchButton(r);
            b.enabled = box.hatches[r][4] != TileEntityFactoryHatchSC.MODE_IN;
            b.displayString = box.hatches[r][5] == 0 ? Lang.tr(C + "all.fluids") : fluidName(box.hatches[r][5]);
        }
    }

    @Override
    boolean action(GuiButton b) {
        if (b.id >= B_HATCH) {
            gui.send(-1 - (b.id - B_HATCH));
            gui.send(ContainerFactorySC.BTN_OWN + (GuiScreen.isShiftKeyDown() ? OWN_HATCH_BACK : OWN_HATCH_NEXT));
            return true;
        }
        if (b.id >= B_GROUP) {
            group = b.id - B_GROUP - 1;
            top = 0;
            return true;
        }
        if (b.id < B_ROW) {
            return false;
        }
        int[] lines = shown();
        int r = (b.id - B_ROW) / ROW_BTNS, what = (b.id - B_ROW) % ROW_BTNS;
        if (top + r >= lines.length) {
            return true;
        }
        int l = lines[top + r];
        if (what == B_SCHEME) {
            line = l;
            stage = row()[0];
            opened = clock;
            return true;
        }
        gui.send(-1 - l);
        if (what == B_MODE) {
            gui.send(ContainerFactorySC.BTN_OWN + OWN_MODE);
        } else {
            gui.send(ContainerFactorySC.BTN_LINE + (what != B_SWITCH && GuiScreen.isShiftKeyDown() ? what + 2 : what));
        }
        return true;
    }

    /** The wheel over the list. */
    @Override
    void scroll(int by) {
        if (listed()) {
            top = Math.max(0, Math.min(shown().length - ROWS, top + by));
        }
    }

    @Override
    boolean click(int x, int y) {
        return line >= 0 && opened != clock && super.click(x, y);
    }

    @Override
    void back() {
        if (whole() && line >= 0) {
            line = -1;
        } else {
            super.back();
        }
    }

    @Override
    String backText() {
        return close() ? Lang.tr(GuiFactoryListSC.L + "back") : whole() && line >= 0 ? Lang.tr(C + "all") : null;
    }

    @Override
    int[] taken() {
        return new int[0];
    }

    // ------------------------------------------------------------------ the list

    @Override
    void background(int x, int y) {
        if (!listed()) {
            return;
        }
        int n = Math.min(ROWS, shown().length - top);
        for (int r = 0; r < n; r++) {
            rect(x + LIST_X, y + ROW_Y + r * STEP, LIST_W, H, GuiHoloSC.CYAN_DIM);
            rect(x + LIST_X + 1, y + ROW_Y + r * STEP + 1, LIST_W - 2, H - 2, 0xFF0A121C);
        }
    }

    private void drawList() {
        int[] lines = shown();
        for (int r = 0; r < ROWS && top + r < lines.length; r++) {
            int l = lines[top + r], y = ROW_Y + r * STEP, state = chem.info(l, INFO_STATE);
            boolean on = chem.info(l, INFO_ON) != 0;
            drop(l + 1, SQ_X, y + 2, 8);
            gui.fit(fluidName(l + 1), NAME_X, y + 2, NAME_W, on ? GuiHoloSC.VALUE : GuiHoloSC.IDLE);
            hover(LIST_X + 2, y + 1, NAME_X + NAME_W - LIST_X - 2, H - 2, Lang.tr(C + "about." + (l + 1)));
            gui.fit(stateText("state.", l), STATE_X, y + 2, STATE_W, colour(state));
            hover(STATE_X, y + 1, STATE_W, H - 2, stateText("help.", l));
            int keep = chem.info(l, INFO_ORDER) * 1000, mb = Math.min(keep, chem.info(l + 1));
            gui.fit(Lang.tr(CH + "keep", chem.info(l, INFO_MADE), chem.info(l, INFO_ORDER)), KEEP_X, y + 1, KEEP_W, on ? GuiHoloSC.VALUE : GuiHoloSC.IDLE);
            rect(KEEP_X, y + 9, KEEP_W - 2, 2, 0xFF1A2A38);
            rect(KEEP_X, y + 9, keep == 0 ? 0 : (int) ((long) (KEEP_W - 2) * mb / keep), 2, colourOf(l + 1));
            hover(KEEP_X, y + 1, KEEP_W, H - 2, Lang.tr(CH + "keep.help"));
            hover(MODE_X, y + 1, MODE_W, H - 2, modeHelp(chem.info(l, INFO_MODE)));
        }
        if (lines.length > ROWS) {                                          // where the rows shown are
            int all = ROWS * STEP - 1, bar = all * ROWS / lines.length, at = all * top / lines.length;
            rect(LIST_X + LIST_W + 1, ROW_Y, 2, all, 0xFF1A2A38);
            rect(LIST_X + LIST_W + 1, ROW_Y + at, 2, bar, GuiHoloSC.CYAN_MID);
        }
        power(chem.info(P_NEED), chem.info(P_INCOME));
    }

    private String modeHelp(int mode) {
        String s = Lang.tr(C + "mode.help." + mode);
        return mode == MODE_SPILL && !chem.spills() ? s + " " + Lang.tr(C + "mode.nospill") : s;
    }

    private String stateText(String what, int l) {
        int s = chem.info(l, INFO_STATE) & 255, of = chem.info(l, INFO_STATE) >> 8;
        return Lang.tr(C + what + STATES[s], s == L_LACKS ? Lang.tr(C + "of." + of) : s == L_WAIT ? fluidName(of)
                : s == L_QUEUE ? Lang.tr(CH + "kinds." + of) : "");
    }

    private static int colour(int state) {
        switch (state & 255) {
            case L_WORK:
                return GuiHoloSC.OK;
            case L_OFF:
                return GuiHoloSC.IDLE;
            case L_FULL:
            case L_QUEUE:
                return GuiHoloSC.LABEL;
            case L_STOPPED:
            case L_WAIT:
            case L_PLATES:
                return GuiHoloSC.WARN;
            default:
                return GuiHoloSC.BAD;
        }
    }

    /** The bottom line: whether the energy is enough. */
    private void power(int need, int income) {
        String text;
        int colour = GuiHoloSC.WARN;
        if (te.status() == TileEntityFactorySC.S_UNFORMED) {
            text = Lang.tr(K + "info.unformed");
            colour = GuiHoloSC.BAD;
        } else if (te.count(TileEntityFactorySC.C_SOCKET) == 0) {
            text = Lang.tr(K + "info.nosocket");
        } else {
            boolean enough = income >= need || te.getEnergyStored() > te.getMaxEnergyStored() * 0.95;
            text = Lang.tr(GuiFactoryListSC.L + (enough ? "power" : "power.less"), GuiFactorySC.num(need), GuiFactorySC.num(income));
            colour = enough ? GuiHoloSC.OK : GuiHoloSC.WARN;
        }
        gui.fit(text, LIST_X + 2, SY + SH - 12, LIST_W - 4, colour);
    }

    /** A fluid's square of size s, its name and amount on hover. */
    private void drop(int f, int x, int y, int s) {
        int c = colourOf(f);
        rect(x, y, s, s, 0xFF96AAB8);
        rect(x + 1, y + 1, s - 2, s - 2, c);
        rect(x + 1, y + 1, Math.max(1, s / 3), 1, 0x80FFFFFF);
        hover(x, y, s, s, GuiGaugeSC.fluidLabel(new FluidStack(fluid(f), Math.max(1, chem.info(f))), te.tankCapacity()));
    }

    // ------------------------------------------------------------------ a line's scheme, from the recipes

    /** The maker shown for fluid f: a busy one, else the first. */
    private int maker(int f) {
        for (int m : makers(f)) {
            if (box.stageBusy[m] > 0) {
                return m;
            }
        }
        return makers(f)[0];
    }

    /** An operation's fluids from the machines inside (water - no). */
    private int[] inner(int node) {
        MachineRecipe r = chem.recipe(node);
        int a = r == null ? -1 : index(r.fluidInputA), b = r == null ? -1 : index(r.fluidInputB);
        return new int[]{a > WATER ? a : -1, b > WATER ? b : -1};
    }

    /** The row: the line's maker, what makes its first fluid, and so on - three at most. */
    private int[] path() {
        int l = Math.max(0, line);
        List<Integer> p = new ArrayList<Integer>();
        int m = maker(l + 1);
        p.add(m);
        while (p.size() < 3) {
            int[] in = inner(m);
            int f = in[0] >= 0 ? in[0] : in[1];
            if (f < 0) {
                break;
            }
            m = maker(f);
            p.add(0, m);
        }
        int[] row = new int[p.size()];
        for (int i = 0; i < row.length; i++) {
            row[i] = p.get(i);
        }
        return row;
    }

    /** The second fluid of the row's machine `at` comes from `node` under it: {at, node, fluid} (null - none). */
    private int[] side(int[] path) {
        for (int at = 1; at < path.length; at++) {
            int[] in = inner(path[at]);
            for (int f : in) {
                int m = f < 0 ? -1 : maker(f);
                if (m >= 0 && m != path[at - 1]) {
                    return new int[]{at, m, f};
                }
            }
        }
        return null;
    }

    @Override
    int[] row() {
        int[] p = path(), s = side(p);
        if (s == null) {
            return p;
        }
        int[] row = java.util.Arrays.copyOf(p, p.length + 1);
        row[p.length] = s[1];
        return row;
    }

    private int[] at(int s) {
        int[] p = path();
        for (int i = 0; i < p.length; i++) {
            if (p[i] == s) {
                return new int[]{FIRST_X + i * GAP, ROW};
            }
        }
        return new int[]{FIRST_X, ROW_2};
    }

    @Override
    int[] centre(int s) {
        return new int[]{at(s)[0] + M / 2, at(s)[1] + M / 2};
    }

    @Override
    boolean over(int s, int x, int y) {
        return line >= 0 && GuiGaugeSC.isOver(at(s)[0] - 1, at(s)[1] - 1, M + 2, M + 2, x, y);
    }

    @Override
    void picture(int mx, int my) {
        if (line < 0) {
            drawList();
            return;
        }
        int l = line, f = l + 1;
        int[] p = path(), side = side(p);
        int n = p.length, last = p[n - 1], end = at(last)[0] + M, mid = ROW + M / 2;
        for (int i = 0; i < n; i++) {
            int s = p[i], x = at(s)[0];
            if (i == 0) {
                sources(s, ROW);
            } else {
                int between = linking(p[i - 1], s);
                flow(x - GAP + M + 2, x - 3, mid);
                drop(between, x - 26, mid - 6, 12);
                gui.fitC(fluidName(between), x - GAP + M, ROW - 6, GAP - M, GuiHoloSC.LABEL);
                under(s, x);
            }
        }
        if (side != null) {
            int s = side[1], y = ROW_2 + M / 2, x = at(p[side[0]])[0] + M / 2;
            sources(s, ROW_2);
            flow(FIRST_X + M + 2, x, y);
            rect(x, ROW + M + 4, 1, y - ROW - M - 3, GuiHoloSC.CYAN_MID);
            up(x, ROW + M + 2);
            drop(side[2], FIRST_X + M + 15, y - 6, 12);
            gui.fitC(fluidName(side[2]), FIRST_X + M, y + 8, GAP - M, GuiHoloSC.LABEL);
        }
        flow(end + 2, end + 18, mid);
        drop(f, end + 21, mid - 9, 18);
        int tx = end + 43;
        gui.fit(fluidName(f), tx, mid - 9, RIGHT - tx, GuiHoloSC.VALUE);
        gui.fit(Lang.tr(CH + "rate", chem.info(l, INFO_RATE)), tx, mid + 1, RIGHT - tx, GuiHoloSC.LABEL);
        also(last, f, end, tx, mid);
        if (makers(f).length > 1) {
            int other = makers(f)[0] == last ? makers(f)[1] : makers(f)[0];
            gui.fit(Lang.tr(C + "other", name(other)), tx, mid + 11, RIGHT - tx, GuiHoloSC.IDLE);
        }
        for (int s : row()) {
            boolean over = over(s, mx - gui.left(), my - gui.top());
            counted(s, at(s)[0], at(s)[1], M, over, dry(s));
            if (over) {
                tip(s, box.stageCount[s] > 0 ? null : Lang.tr(K + "elec.needed"), at(s)[0] - 1, at(s)[1] - 1, M + 2, M + 2);
            }
        }
        lines(stateText("help.", l), 90, SY + 99, RIGHT - 90, SY + 108, colour(chem.info(l, INFO_STATE)));
    }

    /** What comes out of the last machine along with the line's fluid: the other fluid, the items. */
    private void also(int last, int f, int end, int tx, int mid) {
        MachineRecipe r = chem.recipe(last);
        int other = r == null ? -1 : index(r.fluidOutputA) == f ? index(r.fluidOutputB) : index(r.fluidOutputA);
        if (r == null || other < 0 && r.outputs.length == 0) {
            return;
        }
        int y = mid + 31;
        rect(end + 8, mid, 1, y - mid, GuiHoloSC.CYAN_MID);
        flow(end + 8, end + 18, y);
        if (other >= 0) {
            drop(other, end + 23, y - 7, 14);
            gui.fit(Lang.tr(CH + "also", fluidName(other)), tx, y - 4, RIGHT - tx, GuiHoloSC.LABEL);
            return;
        }
        for (int i = 0; i < r.outputs.length; i++) {
            gui.item(r.outputs[i], end + 21 + 18 * i, y - 8);
            hover(end + 21 + 18 * i, y - 8, 16, 16, r.outputs[i].getDisplayName());
        }
        int x = end + 23 + 18 * r.outputs.length;
        gui.fit(Lang.tr(CH + "plates"), x, y - 4, RIGHT - x, GuiHoloSC.LABEL);
    }

    /** The fluid `from` makes that `to` takes. */
    private int linking(int from, int to) {
        MachineRecipe r = chem.recipe(from);
        for (int f : inner(to)) {
            if (f >= 0 && r != null && (index(r.fluidOutputA) == f || index(r.fluidOutputB) == f)) {
                return f;
            }
        }
        return fluidOf(from);
    }

    private void flow(int x0, int x1, int y) {
        rect(x0, y, x1 - x0, 1, GuiHoloSC.CYAN_MID);
        if (te.status() == TileEntityFactorySC.S_WORKING) {
            rect(x0 + belt / 2 % Math.max(1, x1 - x0), y, 2, 1, 0xFFFFFFFF);
        }
        rect(x1 - 2, y - 1, 1, 3, GuiHoloSC.CYAN_MID);
        rect(x1 - 3, y - 2, 1, 5, GuiHoloSC.CYAN_MID);
    }

    private static void up(int x, int y) {
        for (int k = 0; k < 3; k++) {
            rect(x - k, y + k, 2 * k + 1, 1, GuiHoloSC.CYAN_MID);
        }
    }

    /** What a first machine takes from outside: its materials, water. */
    private void sources(int s, int y) {
        boolean water = water(s);
        int[] mats = materialsOf(s);
        for (int i = 0; i < mats.length; i++) {
            material(mats[i], (water ? 11 : 20) - (mats.length - 1 - i) * 17, y + 2);
        }
        if (water) {
            drop(WATER, 30, y + 5, 10);
        }
        flow(water ? 42 : 38, FIRST_X - 2, y + M / 2);
    }

    /** What a further machine takes from outside - from below. */
    private void under(int s, int x) {
        boolean water = water(s);
        int[] mats = materialsOf(s);
        if (mats.length == 0 && !water) {
            return;
        }
        up(x + M / 2, ROW + M + 3);
        rect(x + M / 2, ROW + M + 6, 1, 8, GuiHoloSC.CYAN_MID);
        if (water) {
            drop(WATER, x + 4, ROW + M + 16, 12);
        } else {
            for (int i = 0; i < mats.length; i++) {
                material(mats[i], x + 2 + (i * 2 - mats.length + 1) * 9, ROW + M + 15);
            }
        }
        gui.fitC(water ? fluidName(WATER) : Lang.tr(C + "of." + mats[0]), x - 16, ROW + M + 32, M + 32, GuiHoloSC.LABEL);
    }

    private void material(int m, int x, int y) {
        ItemStack s = sample(m);
        gui.item(s, x, y);
        hover(x, y, 16, 16, s.getDisplayName());
    }

    private boolean water(int s) {
        MachineRecipe r = chem.recipe(s);
        return r != null && (index(r.fluidInputA) == WATER || index(r.fluidInputB) == WATER);
    }

    // ------------------------------------------------------------------ a machine close up

    @Override
    void follow() {
    }

    @Override
    MachineType type(int s) {
        return chem.machineOf(s);
    }

    @Override
    String name(int s) {
        return Lang.tr(C + "op." + s);
    }

    @Override
    String names(int s) {
        return BlockMachineSC.stackOf(type(s), 1).getDisplayName();
    }

    @Override
    boolean slow(int s) {
        return false;
    }

    @Override
    boolean dry(int s) {
        int state = chem.info(Math.max(0, line), INFO_STATE), of = state >> 8;
        boolean lacks = (state & 255) == L_LACKS && box.stageBusy[s] == 0;
        boolean takes = false;
        for (int m : materialsOf(s)) {
            takes |= m == of;
        }
        return box.stageCount[s] > 0 && lacks && (takes || of == MATERIALS && water(s));
    }

    @Override
    void scene(int s, int x, int y, int w, int h, float t, boolean run, float p) {
        MachineRecipe r = chem.recipe(s);
        int a = r == null || index(r.fluidInputA) < 0 ? 0xFFD8D8D8 : colourOf(index(r.fluidInputA)),
                b = r == null || index(r.fluidInputB) < 0 ? 0xFFD8D8D8 : colourOf(index(r.fluidInputB)), out = colourOf(fluidOf(s));
        switch (type(s)) {
            case AIR_SEPARATOR:
                GuiSceneSC.airColumn(x, y, w, h, t, run, p);
                break;
            case REFINERY:
                GuiSceneSC.refineryTower(x, y, w, h, t, run, 1);
                break;
            case CHLOR_ALKALI_ELECTROLYZER:
                GuiSceneSC.electrolysisCell(x, y, w, h, t, run, s == BRINE ? colourOf(CHLORINE) : out, out);
                break;
            default:
                GuiSceneSC.flask(x, y, w, h, t, run, a, b, out, p);
                break;
        }
    }

    @Override
    String jobName(int s) {
        MachineRecipe r = chem.recipe(s);
        int a = r == null ? -1 : index(r.fluidOutputA), b = r == null ? -1 : index(r.fluidOutputB);
        return a < 0 || b < 0 ? fluidName(fluidOf(s)) : fluidName(a) + ", " + fluidName(b);
    }

    @Override
    void piece(int s, int x, int y) {
        MachineRecipe r = chem.recipe(s);
        if (materialsOf(s).length > 0) {
            small(sample(materialsOf(s)[0]), x, y);
            hover(x, y, 12, 12, sample(materialsOf(s)[0]).getDisplayName());
        } else if (r != null && index(r.fluidInputA) >= 0) {
            drop(index(r.fluidInputA), x, y, 12);
        }
    }

    @Override
    void product(int s, int x, int y) {
        drop(fluidOf(s), x, y, 12);
    }

    @Override
    boolean queues() {
        return false;
    }

    /** What it takes, how much of it there is - a line each. */
    @Override
    int facts(int s, int x, int y, int w) {
        MachineRecipe r = chem.recipe(s);
        for (int m : materialsOf(s)) {
            gui.fit(sample(m).getDisplayName() + ": " + chem.stock(m), x, y, w, GuiHoloSC.LABEL);
            y += 9;
        }
        for (int k = 0; k < 2 && r != null; k++) {
            int f = index(k == 0 ? r.fluidInputA : r.fluidInputB);
            if (f >= 0) {
                gui.fit(Lang.tr(K + "line.gas", fluidName(f), GuiFactorySC.num(chem.info(f))), x, y, w, GuiHoloSC.LABEL);
                y += 9;
            }
        }
        return y;
    }

    @Override
    String advice(int s, int n, boolean dry, boolean slow, boolean run) {
        return n == 0 ? Lang.tr(K + "elec.needed") : dry ? stateText("state.", Math.max(0, line)) : "";
    }

    @Override
    boolean adviceWarns(int s, int n) {
        return n == 0;
    }

    @Override
    void corner() {
    }

    // ------------------------------------------------------------------ the store and the hatches' tanks

    /** A tank's cell on «Баки»: its left and top (the name's line). */
    private static int cellX(int t) {
        return T_X + t % T_COLS * T_CELL;
    }

    private static int cellY(int t) {
        return T_Y + t / T_COLS * T_ROW;
    }

    /** 0, 500, 64k, 192k: what fits under a tank. */
    private static String shortMb(int mb) {
        return mb < 1000 ? String.valueOf(mb) : mb / 1000 + "k";
    }

    @Override
    void tanksBack(int x, int y) {
        for (int t = 0; t < FLUIDS; t++) {
            GuiTankGaugeSC.drawCompact(Minecraft.getMinecraft(), x + cellX(t) + (T_CELL - T_W) / 2, y + cellY(t) + 9, T_W, T_H, chem.held(t),
                    te.tankCapacity(), false);
        }
    }

    @Override
    void tanksFront() {
        gui.fit(Lang.tr(C + "tanks", GuiFactorySC.num(te.tankCapacity())), 16, SY + 3, 200, GuiHoloSC.LABEL);
        for (int t = 0; t < FLUIDS; t++) {
            int cx = cellX(t), cy = cellY(t);
            FluidStack f = chem.held(t);
            int mb = f == null ? 0 : f.amount;
            gui.fitC(Lang.tr(C + "short." + t), cx, cy, T_CELL - 1, GuiHoloSC.VALUE);
            gui.fitC(shortMb(mb), cx, cy + T_H + 11, T_CELL - 1, mb > 0 ? GuiHoloSC.LABEL : GuiHoloSC.IDLE);
            tankTip(t, cx, cy, T_CELL, T_H + 19);
        }
    }

    private void tankTip(int t, int x, int y, int w, int h) {
        FluidStack f = chem.held(t);
        hover(x, y, w, h, f == null ? Lang.tr(K + "elec.empty", fluidName(t)) : fluidName(t) + ": " + GuiGaugeSC.fluidLabel(f, te.tankCapacity()));
    }

    @Override
    boolean store() {
        gui.fit(Lang.tr(C + "store"), 16, SY + 3, 120, GuiHoloSC.LABEL);
        List<String> tip = new ArrayList<String>();
        tip.add(Lang.tr(C + "store.help"));
        for (int m = 0; m < MATERIALS; m++) {
            tip.add(sample(m).getDisplayName() + ": " + chem.stock(m));
        }
        TextFitSC.hover(gui.left() + 16, gui.top() + SY + 2, 162, 10, tip);
        gui.fit(Lang.tr(K + "out"), 234, SY + 3, 72, GuiHoloSC.LABEL);
        int runs = chem.info(I_CATALYST);
        gui.fit(Lang.tr(C + "catalyst", runs), 234, SY + 50, 72, runs > 0 ? GuiHoloSC.VALUE : GuiHoloSC.IDLE);
        hover(234, SY + 49, 72, 10, Lang.tr(C + "catalyst.help"));
        return true;
    }

    @Override
    void hatchesBack(int x, int y) {
        for (int t = 0; t < FLUIDS; t++) {
            GuiTankGaugeSC.drawCompact(Minecraft.getMinecraft(), x + 13 + t % 6 * 10, y + SY + 17 + t / 6 * 22, 8, 19, chem.held(t),
                    te.tankCapacity(), false);
        }
    }

    @Override
    boolean hatchTanks() {
        gui.fit(Lang.tr(K + "elec.tanks"), 13, SY + 6, 60, GuiHoloSC.LABEL);
        for (int t = 0; t < FLUIDS; t++) {
            tankTip(t, 13 + t % 6 * 10, SY + 17 + t / 6 * 22, 8, 19);
        }
        for (int r = 0; r < GuiFactorySC.ROWS; r++) {
            if (hatchButton(r)) {
                hover(130, GuiFactorySC.ROW_Y + r * GuiFactorySC.ROW_H, 62, 11, Lang.tr(C + "hatch.help"));
            }
        }
        return true;
    }

    @Override
    boolean hatchButton(int r) {
        return r < box.hatchCount && box.hatches[r][3] != 0;
    }
}
