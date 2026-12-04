package com.sc.inventory;

import static com.sc.tileentity.FactoryLinesSC.*;
import static com.sc.tileentity.TileEntityFactoryChemSC.*;

import java.util.ArrayList;
import java.util.List;

import org.lwjgl.opengl.GL11;

import com.sc.block.BlockMachineSC;
import com.sc.machine.MachineRecipe;
import com.sc.machine.MachineType;
import com.sc.manual.Lang;
import com.sc.tileentity.TileEntityFactoryChemSC;
import com.sc.tileentity.TileEntityFactoryHatchSC;
import com.sc.tileentity.TileEntityFactorySC;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

/**
 * The Chemical Plant's screen: «Линии» - the seven fluids with the stock to keep (GuiFactoryListSC), a click on «Схема» - what one is made
 * of; its own «Склад» - the materials, the plates, the tanks and the by-products' switches; on «Люки» - the fluid each hatch gives a pipe.
 */
final class GuiFactoryChemSC extends GuiFactoryViewSC {

    private static final String C = K + "chem.";
    private static final String[] STATES = {"off", "full", "stopped", "noenergy", "plates", "wait", "lacks", "queue", "work"};
    private static final String[] OPS = {"air", "brine", "salt", "lithium", "mix", "mix", "mix", "mix", "oil", "refine"};
    /** Each line's machines: along the picture's first row; the second row's one (-1: none), its fluid goes into the last of the first. */
    private static final int[][] MAIN = {{AIR}, {AIR}, {SALT, COAL, REFINE}, {BRINE, DEVELOP}, {SALT, ACID}, {BRINE, DOPE}, {SALT, BURN}};
    private static final int[] SIDE = {-1, -1, -1, -1, LITHIUM, -1, BRINE};
    private static final int M = 20, ROW = SY + 18, ROW_2 = SY + 54, FIRST_X = 52, STEP = 61;
    private static final int B_SWITCH = 150, B_HATCH = 160, TANK_X = 12, TANK_STEP = 30, TANK_Y = SY + 69, TANK_W = 20, TANK_H = 32, SWITCH_X = 94;

    private final TileEntityFactoryChemSC chem;
    private final GuiFactoryListSC list;
    private final List<GuiFactoryListSC.Switch> switches = new ArrayList<GuiFactoryListSC.Switch>();
    private final List<GuiButton> hatches = new ArrayList<GuiButton>();

    GuiFactoryChemSC(GuiFactorySC gui, ContainerFactorySC box, TileEntityFactoryChemSC te) {
        super(gui, box, te);
        chem = te;
        list = new Rows();
    }

    private String fluidName(int f) {
        return Lang.tr(C + "fluid." + f);
    }

    // ------------------------------------------------------------------ the list

    private final class Rows extends GuiFactoryListSC {
        Rows() {
            super(GuiFactoryChemSC.this, chem, LINES, 14, 15, 64);
        }

        @Override
        void product(int l, int x, int y) {
            drop(l + 1, x + 2, y + 2, 11);
        }

        @Override
        String name(int l) {
            return fluidName(l + 1);
        }

        @Override
        String about(int l) {
            return Lang.tr(C + "about." + (l + 1));
        }

        @Override
        String speed(int l) {
            return null;
        }

        @Override
        String state(int l) {
            return text("state.", l);
        }

        @Override
        String help(int l) {
            return text("help.", l);
        }

        private String text(String what, int l) {
            int s = chem.info(l, INFO_STATE) & 255, of = chem.info(l, INFO_STATE) >> 8;
            return Lang.tr(C + what + STATES[s], s == L_LACKS ? Lang.tr(C + "of." + of) : s == L_WAIT ? fluidName(of)
                    : s == L_QUEUE ? Lang.tr(C + "kinds." + of) : "");
        }

        @Override
        int colour(int l) {
            switch (chem.info(l, INFO_STATE) & 255) {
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

        @Override
        String orderHelp() {
            return Lang.tr(C + "keep.help");
        }

        @Override
        void order(int l, int x, int y) {
            int keep = chem.info(l, INFO_ORDER) * 1000, mb = Math.min(keep, chem.info(l + 1));
            gui.fit(Lang.tr(C + "keep", chem.info(l, INFO_MADE), chem.info(l, INFO_ORDER)), x, y, 60, bright(l) ? GuiHoloSC.VALUE : GuiHoloSC.IDLE);
            rect(x, y + 9, 58, 3, 0xFF1A2A38);
            rect(x, y + 9, keep == 0 ? 0 : (int) (58L * mb / keep), 3, colourOf(l + 1));
        }
    }

    private static int colourOf(int f) {
        return 0xFF000000 | GuiTankGaugeSC.colourOf(fluid(f));
    }

    /** A fluid's square of size s with its name and amount. */
    private void drop(int f, int x, int y, int s) {
        int c = colourOf(f);
        rect(x, y, s, s, 0xFF96AAB8);
        rect(x + 1, y + 1, s - 2, s - 2, c);
        rect(x + 2, y + 2, s / 3, 1, 0x80FFFFFF);
        rect(x + 1, y + s - 1 - s / 4, s - 2, s / 4, 0x40000000);
        hover(x, y, s, s, GuiGaugeSC.fluidLabel(new FluidStack(fluid(f), chem.info(f)), te.tankCapacity()));
    }

    // ------------------------------------------------------------------ the buttons: the list's, the by-products' switches, the hatches' fluids

    @Override
    void buttons(int x, int y, List<GuiButton> to) {
        list.buttons(x, y, to);
        switches.clear();
        hatches.clear();
        for (int i = 0; i < SWITCHES; i++) {
            switches.add(new GuiFactoryListSC.Switch(B_SWITCH + i, x + SWITCH_X, y + SY + 14 + i * 9));
        }
        for (int r = 0; r < GuiFactorySC.ROWS; r++) {
            hatches.add(new TextFitSC.Button(B_HATCH + r, x + 130, y + GuiFactorySC.ROW_Y + r * GuiFactorySC.ROW_H, 62, 11, ""));
        }
        to.addAll(switches);
        to.addAll(hatches);
    }

    @Override
    void refresh(boolean shown) {
        list.refresh(shown);
        for (int i = 0; i < switches.size(); i++) {
            switches.get(i).visible = box.tab() == ContainerFactorySC.TAB_STORE;
            switches.get(i).on = !chem.waits(i);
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
        if (b.id < B_SWITCH) {
            return list.action(b);
        }
        gui.send(ContainerFactorySC.BTN_OWN + (b.id < B_HATCH ? b.id - B_SWITCH : OWN_HATCH + b.id - B_HATCH));
        return true;
    }

    @Override
    boolean hatchButton(int r) {
        return r < box.hatchCount && box.hatches[r][3] != 0;
    }

    @Override
    String backText() {
        return whole() && list.line >= 0 ? Lang.tr(C + "all") : list.backText();
    }

    @Override
    void back() {
        if (whole()) {
            list.line = -1;
        } else {
            super.back();
        }
    }

    @Override
    boolean click(int x, int y) {
        return list.clickable() && super.click(x, y);
    }

    @Override
    int[] taken() {
        return new int[0];
    }

    @Override
    void background(int x, int y) {
        list.background(x, y);
    }

    // ------------------------------------------------------------------ a line's scheme

    @Override
    int[] row() {
        int l = Math.max(0, list.line), n = MAIN[l].length;
        int[] row = java.util.Arrays.copyOf(MAIN[l], SIDE[l] < 0 ? n : n + 1);
        if (SIDE[l] >= 0) {
            row[n] = SIDE[l];
        }
        return row;
    }

    private int[] at(int s) {
        int[] main = MAIN[Math.max(0, list.line)];
        for (int i = 0; i < main.length; i++) {
            if (main[i] == s) {
                return new int[]{FIRST_X + i * STEP, ROW};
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
        return list.line >= 0 && GuiGaugeSC.isOver(at(s)[0] - 1, at(s)[1] - 1, M + 2, M + 2, x, y);
    }

    @Override
    void picture(int mx, int my) {
        if (list.line < 0) {
            list.draw();
            list.power(chem.info(P_NEED), chem.info(P_INCOME));
            return;
        }
        int l = list.line, n = MAIN[l].length, last = MAIN[l][n - 1], end = at(last)[0] + M, mid = ROW + M / 2;
        for (int i = 0; i < n; i++) {
            int s = MAIN[l][i], x = at(s)[0];
            if (i == 0) {
                sources(s, ROW);
            } else {
                int f = fluidOf(MAIN[l][i - 1]);
                f = f == LYE && s != DEVELOP ? CHLORINE : f;
                flow(x - STEP + M + 2, x - 3, mid);
                drop(f, x - 26, mid - 6, 12);
                gui.fitC(fluidName(f), x - STEP + M, ROW - 6, STEP - M, GuiHoloSC.LABEL);
                under(s, x);
            }
        }
        if (SIDE[l] >= 0) {
            int s = SIDE[l], f = s == BRINE ? CHLORINE : fluidOf(s), y = ROW_2 + M / 2, x = at(last)[0] + M / 2;
            sources(s, ROW_2);
            flow(FIRST_X + M + 2, x, y);
            rect(x, ROW + M + 4, 1, y - ROW - M - 3, GuiHoloSC.CYAN_MID);
            up(x, ROW + M + 2);
            drop(f, FIRST_X + M + 15, y - 6, 12);
            gui.fitC(fluidName(f), FIRST_X + M, y + 8, STEP - M, GuiHoloSC.LABEL);
        }
        flow(end + 2, end + 18, mid);
        drop(l + 1, end + 21, mid - 9, 18);
        int tx = end + 43, rate = chem.info(l, INFO_RATE);
        gui.fit(fluidName(l + 1), tx, mid - 9, RIGHT - tx, GuiHoloSC.VALUE);
        gui.fit(Lang.tr(C + "rate", rate), tx, mid + 1, RIGHT - tx, GuiHoloSC.LABEL);
        if (last == AIR || last == REFINE) {                                // what comes out along with it
            int y = mid + 31;
            rect(end + 8, mid, 1, y - mid, GuiHoloSC.CYAN_MID);
            flow(end + 8, end + 18, y);
            MachineRecipe r = chem.recipe(REFINE);
            if (last == AIR) {
                drop(l == 0 ? ARGON : OXYGEN, end + 23, y - 7, 14);
                gui.fit(Lang.tr(C + "also", fluidName(l == 0 ? ARGON : OXYGEN)), tx, y - 4, RIGHT - tx, GuiHoloSC.LABEL);
            } else if (r != null) {
                for (int i = 0; i < r.outputs.length; i++) {
                    gui.item(r.outputs[i], end + 21 + 18 * i, y - 8);
                    hover(end + 21 + 18 * i, y - 8, 16, 16, r.outputs[i].getDisplayName());
                }
                gui.fit(Lang.tr(C + "plates"), end + 23 + 18 * r.outputs.length, y - 4, RIGHT - end - 23 - 18 * r.outputs.length, GuiHoloSC.LABEL);
            }
        }
        for (int s : row()) {
            boolean over = over(s, mx - gui.left(), my - gui.top());
            counted(s, at(s)[0], at(s)[1], M, over, dry(s));
            if (over) {
                tip(s, box.stageCount[s] > 0 ? null : Lang.tr(E_NEEDED), at(s)[0] - 1, at(s)[1] - 1, M + 2, M + 2);
            }
        }
        lines(list.help(l), 90, SY + 99, RIGHT - 90, SY + 108, list.colour(l));
    }

    private static final String E_NEEDED = K + "elec.needed";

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

    /** What a first machine takes from outside: its material, water. */
    private void sources(int s, int y) {
        boolean water = water(s);
        if (materialOf(s) >= 0) {
            material(s, water ? 11 : 20, y + 2);
        }
        if (water) {
            drop(WATER, 30, y + 5, 10);
        }
        flow(water ? 42 : 38, FIRST_X - 2, y + M / 2);
    }

    /** What a further machine takes from outside - from below. */
    private void under(int s, int x) {
        boolean water = water(s);
        if (materialOf(s) < 0 && !water) {
            return;
        }
        up(x + M / 2, ROW + M + 3);
        rect(x + M / 2, ROW + M + 6, 1, 8, GuiHoloSC.CYAN_MID);
        if (water) {
            drop(WATER, x + 4, ROW + M + 16, 12);
        } else {
            material(s, x + 2, ROW + M + 15);
        }
        gui.fitC(water ? fluidName(WATER) : Lang.tr(C + "material." + materialOf(s)), x - 16, ROW + M + 32, M + 32, GuiHoloSC.LABEL);
    }

    private void material(int s, int x, int y) {
        ItemStack m = sample(materialOf(s));
        gui.item(m, x, y);
        hover(x, y, 16, 16, m.getDisplayName());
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
        return Lang.tr(C + "op." + OPS[s]);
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
        int m = materialOf(s), state = chem.info(Math.max(0, list.line), INFO_STATE);
        boolean lacks = (state & 255) == L_LACKS && box.stageBusy[s] == 0;
        return box.stageCount[s] > 0 && lacks && (state >> 8 == m || state >> 8 == MATERIALS && water(s));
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
        if (materialOf(s) >= 0) {
            small(sample(materialOf(s)), x, y);
            hover(x, y, 12, 12, sample(materialOf(s)).getDisplayName());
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
        if (materialOf(s) >= 0) {
            gui.fit(sample(materialOf(s)).getDisplayName() + ": " + chem.stock(materialOf(s)), x, y, w, GuiHoloSC.LABEL);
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
    String own(int s) {
        return "";
    }

    @Override
    String advice(int s, int n, boolean dry, boolean slow, boolean run) {
        return n == 0 ? Lang.tr(E_NEEDED) : dry ? list.state(list.line) : "";
    }

    @Override
    boolean adviceWarns(int s, int n) {
        return n == 0;
    }

    @Override
    void corner() {
    }

    // ------------------------------------------------------------------ the store and the hatches' tanks

    @Override
    void storeBack(int x, int y) {
        for (int t = 0; t < TANKS; t++) {
            tank(t, x + TANK_X + t * TANK_STEP + (TANK_STEP - TANK_W) / 2, y + TANK_Y, TANK_W, TANK_H);
        }
    }

    private void tank(int t, int x, int y, int w, int h) {
        GuiTankGaugeSC.drawCompact(Minecraft.getMinecraft(), x, y, w, h, chem.held(t), te.tankCapacity(), false);
    }

    private void tankTip(int t, int x, int y, int w, int h) {
        FluidStack f = chem.held(t);
        hover(x, y, w, h, f == null ? Lang.tr(K + "elec.empty", fluidName(t)) : GuiGaugeSC.fluidLabel(f, te.tankCapacity()));
    }

    @Override
    boolean store() {
        gui.fit(Lang.tr(K + "chips.in"), 13, SY + 4, 76, GuiHoloSC.LABEL);
        gui.fit(Lang.tr(K + "out"), 233, SY + 4, 70, GuiHoloSC.LABEL);
        for (int i = 0; i < INPUTS; i++) {
            if (te.getStackInSlot(i) == null) {                             // what the empty slot is for
                int x = box.slotX(i), y = box.slotY(i);
                gui.item(sample(i % MATERIALS), x, y);
                GL11.glDisable(GL11.GL_DEPTH_TEST);
                rect(x, y, 16, 16, 0xC00E1A26);
                GL11.glEnable(GL11.GL_DEPTH_TEST);
                hover(x, y, 16, 16, sample(i % MATERIALS).getDisplayName());
            }
        }
        gui.fit(Lang.tr(C + "spill"), SWITCH_X, SY + 4, 134, GuiHoloSC.LABEL);
        for (int i = 0; i < SWITCHES; i++) {
            boolean waits = chem.waits(i);
            gui.fit(Lang.tr(C + "spill." + i) + ": " + Lang.tr(C + (waits ? "spill.wait" : i == PLATES ? "spill.throw" : "spill.vent")),
                    SWITCH_X + 18, SY + 14 + i * 9, 116, waits ? GuiHoloSC.WARN : GuiHoloSC.VALUE);
            hover(SWITCH_X, SY + 14 + i * 9, 134, 8, Lang.tr(C + (i == PLATES ? "spill.help.plates" : "spill.help")));
        }
        for (int t = 0; t < TANKS; t++) {
            int x = TANK_X + t * TANK_STEP;
            gui.fitC(Lang.tr(C + "tank." + t), x - 1, TANK_Y - 9, TANK_STEP, GuiHoloSC.LABEL);
            gui.fitC(Lang.tr(C + "buckets", (chem.info(t) + 500) / 1000), x, TANK_Y + TANK_H + 3, TANK_STEP, GuiHoloSC.VALUE);
            tankTip(t, x + (TANK_STEP - TANK_W) / 2, TANK_Y, TANK_W, TANK_H);
        }
        return true;
    }

    @Override
    void hatchesBack(int x, int y) {
        for (int t = 0; t < TANKS; t++) {
            tank(t, x + 14 + t % 5 * 12, y + SY + 19 + t / 5 * 45, 10, 40);
        }
    }

    @Override
    boolean hatchTanks() {
        gui.fit(Lang.tr(K + "elec.tanks"), 14, SY + 7, 58, GuiHoloSC.LABEL);
        for (int t = 0; t < TANKS; t++) {
            tankTip(t, 14 + t % 5 * 12, SY + 19 + t / 5 * 45, 10, 40);
        }
        for (int r = 0; r < GuiFactorySC.ROWS; r++) {
            if (hatchButton(r)) {
                hover(130, GuiFactorySC.ROW_Y + r * GuiFactorySC.ROW_H, 62, 11, Lang.tr(C + "hatch.help"));
            }
        }
        return true;
    }
}
