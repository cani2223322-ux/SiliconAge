package com.sc.inventory;

import static com.sc.tileentity.TileEntityFactoryElecSC.*;

import java.util.List;

import com.sc.block.BlockMachineSC;
import com.sc.init.ModItems;
import com.sc.machine.MachineType;
import com.sc.manual.Lang;
import com.sc.tileentity.TileEntityFactoryElecSC;
import com.sc.tileentity.TileEntityFactorySC;
import com.sc.util.SiliconMaterial;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

/**
 * The Electronics Plant's screen: «Цепочка» - nine operations in two rows, the second going back; a click on a machine - that machine close
 * up (GuiFactoryViewSC); its own «Склад» with the tools and the seven tanks, and the tanks on «Люки». The improved plant's - GuiFactoryElecAdvSC.
 */
class GuiFactoryElecSC extends GuiFactoryViewSC {

    static final String E = K + "elec.";
    private static final int M = 20, TOP = SY + 7, LOW_ROW = SY + 45, FIRST_X = 46, STEP = 54, PER_ROW = 5, HINT_Y = SY + 84;
    private static final int B_LESS = 100, B_MORE = 101;
    private static final int[] ROW = {SAW, OXIDIZE, RESIST, EXPOSE, ETCH, IMPLANT, ANNEAL, SPUTTER, DICE};
    private static final String[] KEYS = {"saw", "oxidize", "resist", "expose", "etch", "implant", "anneal", "sputter", "dice"};
    private static final int TANK_X = 15, TANK_STEP = 42, TANK_Y = SY + 63, TANK_W = 25, TANK_H = 43;

    private final TileEntityFactoryElecSC elec;
    /** What goes into each operation; the last - the die. */
    final ItemStack[] pieces = new ItemStack[NODES + 1];
    private GuiButton less, more;

    GuiFactoryElecSC(GuiFactorySC gui, ContainerFactorySC box, TileEntityFactoryElecSC te) {
        super(gui, box, te);
        elec = te;
        for (int i = 0; i <= NODES; i++) {
            pieces[i] = ModItems.siliconMaterial.stackOf(SiliconMaterial.values()[SiliconMaterial.SI_INGOT.ordinal() + i]);
        }
    }

    // ------------------------------------------------------------------ the order's buttons

    @Override
    void buttons(int x, int y, List<GuiButton> to) {
        to.add(less = new TextFitSC.Button(B_LESS, x + 95, y + SY + 101, 13, 13, "-"));
        to.add(more = new TextFitSC.Button(B_MORE, x + 110, y + SY + 101, 13, 13, "+"));
    }

    @Override
    void refresh(boolean shown) {
        less.visible = more.visible = shown && whole();
        less.enabled = elec.info(I_ORDER) > 0;
    }

    @Override
    boolean action(GuiButton b) {
        if (b != less && b != more) {
            return false;
        }
        gui.send(ContainerFactorySC.BTN_LINE + (b == more ? 2 : 1) + (GuiScreen.isShiftKeyDown() ? 2 : 0));
        return true;
    }

    // ------------------------------------------------------------------ the whole chain

    @Override
    int[] row() {
        return ROW;
    }

    /** A machine's left top corner on the picture. */
    int[] at(int s) {
        return s < PER_ROW ? new int[]{FIRST_X + s * STEP, TOP} : new int[]{FIRST_X + (NODES - s) * STEP, LOW_ROW};
    }

    @Override
    int[] centre(int s) {
        return new int[]{at(s)[0] + M / 2, at(s)[1] + M / 2};
    }

    @Override
    boolean over(int s, int x, int y) {
        return GuiGaugeSC.isOver(at(s)[0] - 1, at(s)[1] - 1, M + 2, M + 12, x, y);
    }

    @Override
    void picture(int mx, int my) {
        int a = TOP + M / 2, b = LOW_ROW + M / 2, end = 295;
        source(pieces[0], 15, TOP + 2);
        arrow(33, a, 41);
        for (int s = 0; s < NODES; s++) {
            int x = at(s)[0];
            if (s < PER_ROW - 1) {
                arrow(x + M + 3, a, x + STEP - 4);
                wafer(s + 1, x + M + 11, a - 6);
            } else if (s >= PER_ROW) {
                arrow(x - 4, b, x - STEP + M + 3);
                if (s < NODES - 1) {
                    wafer(s + 1, x - 23, b - 6);
                }
            }
        }
        rect(end - 10, a, 11, 1, GuiHoloSC.CYAN_MID);                       // round the corner, after the etching
        rect(end, a, 1, b - a, GuiHoloSC.CYAN_MID);
        arrow(end, b, 286);
        wafer(IMPLANT, end - 6, (a + b) / 2 - 6);
        for (int s = 0; s < NODES; s++) {
            machine(s, over(s, mx - gui.left(), my - gui.top()));
        }
        source(pieces[NODES], 48, LOW_ROW + 2);
        gui.fitC(Lang.tr(E + "rate", elec.info(I_RATE)), 24, LOW_ROW + 22, 62, GuiHoloSC.VALUE);
        rect(12, HINT_Y - 4, 296, 1, GuiHoloSC.CYAN_DIM);
        hint();
        order();
        int left = elec.info(I_LEFT), need = elec.info(I_SINKS), sinks = te.count(TileEntityFactorySC.C_RADIATOR);
        gui.fit(left < 0 ? Lang.tr(E + "ingots.none") : Lang.tr(E + "ingots", GuiFactorySC.duration(left)), 131, SY + 97, 98,
                left >= 0 && left < 120 ? GuiHoloSC.WARN : GuiHoloSC.LABEL);
        gui.fit(Lang.tr(E + "sinks", sinks, need), 131, SY + 107, 98, sinks >= need ? GuiHoloSC.OK : GuiHoloSC.WARN);
        hover(131, SY + 106, 98, 10, Lang.tr(E + "sinks.help"));
        gui.fit(Lang.tr(E + "yield", elec.info(I_YIELD)), 235, SY + 97, 72, GuiHoloSC.VALUE);
        hover(235, SY + 96, 72, 10, Lang.tr(E + "yield.help"));
        gui.fit(Lang.tr(E + "lost", GuiFactorySC.num(elec.info(I_LOST))), 235, SY + 107, 72, GuiHoloSC.LABEL);
        hover(235, SY + 106, 72, 10, Lang.tr(E + "lost.help"));
    }

    void wafer(int s, int x, int y) {
        small(pieces[s], x, y);
        hover(x, y, 12, 12, pieces[s].getDisplayName());
    }

    void arrow(int x0, int y, int x1) {
        int way = x1 > x0 ? 1 : -1, n = Math.abs(x1 - x0);
        rect(Math.min(x0, x1), y, n + 1, 1, GuiHoloSC.CYAN_MID);
        if (te.status() == TileEntityFactorySC.S_WORKING) {
            rect(x0 + way * (belt / 2 % n), y, 2, 1, 0xFFFFFFFF);
        }
        rect(x1 - way, y - 1, 1, 3, GuiHoloSC.CYAN_MID);
        rect(x1 - 2 * way, y - 2, 1, 5, GuiHoloSC.CYAN_MID);
    }

    private void machine(int s, boolean over) {
        int x = at(s)[0], y = at(s)[1], n = box.stageCount[s], tool = elec.toolOf(s);
        boolean warn = dry(s) || tool >= 0 && worn(tool);
        if (n == 0) {
            rect(x, y, M, M, 0xFF0E161E);
            dashes(x, y, M, M);
        } else {
            rect(x - 1, y - 1, M + 2, M + 2, over ? 0xFFFFFFFF : warn ? 0xFFFFB040 : running(s) ? GuiHoloSC.CYAN : GuiHoloSC.CYAN_DIM);
            face(type(s), x, y, M);
        }
        gui.fitC(name(s) + (n > 1 ? " x" + n : ""), x - 16, y + M + 2, STEP - 2, n == 0 ? GuiHoloSC.IDLE : warn ? GuiHoloSC.WARN : GuiHoloSC.VALUE);
        if (tool >= 0) {
            int left = elec.uses(tool, false), all = elec.tool(s) == null ? 1 : elec.tool(s).getMaxDamage();
            rect(x - 1, y + M + 11, M + 2, 2, 0xFF1A2A38);
            rect(x - 1, y + M + 11, (M + 2) * left / all, 2, worn(tool) ? 0xFFFFB040 : 0xFF5AE66E);
        }
        if (over) {
            tip(s, n == 0 ? Lang.tr(E + "needed") : null, x - 1, y - 1, M + 2, M + 12);
        }
    }

    /** A tool near its end without a spare one. */
    boolean worn(int tool) {
        ItemStack s = te.getStackInSlot(FIRST_TOOL + tool);
        return elec.uses(tool, true) == 0 && (s == null || elec.uses(tool, false) * 4 < s.getMaxDamage());
    }

    private void order() {
        int order = elec.info(I_ORDER), made = Math.min(order, elec.info(I_MADE));
        hover(15, SY + 97, 78, 18, Lang.tr(E + "order.help"));
        if (order == 0) {
            gui.fit(Lang.tr(K + "line.noorder"), 15, SY + 104, 76, GuiHoloSC.IDLE);
            return;
        }
        gui.fit(Lang.tr(K + "line.order", made, order), 15, SY + 101, 76, GuiHoloSC.VALUE);
        rect(15, SY + 111, 75, 3, 0xFF1A2A38);
        rect(15, SY + 111, (int) (75L * made / order), 3, GuiHoloSC.CYAN);
    }

    /** One line: what stops the plant, else what will soon, else its state. */
    private void hint() {
        int st = te.status(), col = GuiHoloSC.WARN;
        String text = null;
        if (st == TileEntityFactorySC.S_UNFORMED) {
            text = Lang.tr(K + "info.unformed");
            col = GuiHoloSC.BAD;
        } else if (st == TileEntityFactorySC.S_OFF) {
            text = gui.statusText();
        } else if (te.count(TileEntityFactorySC.C_SOCKET) == 0) {
            text = Lang.tr(K + "info.nosocket");
        } else if (st == TileEntityFactorySC.S_NO_ENERGY) {
            text = Lang.tr(K + "info.noenergy");
        } else if (st == TileEntityFactorySC.S_OUT_FULL) {
            text = Lang.tr(K + "info.outfull");
        }
        for (int s = 0; s < NODES && text == null; s++) {
            if (elec.lacks(s) >= 0) {
                text = Lang.tr(E + "none", lack(elec.lacks(s)));
                col = GuiHoloSC.BAD;
            }
        }
        for (int t = 0; t < TOOLS && text == null; t++) {
            text = worn(t) ? Lang.tr(E + "worn", Lang.tr(E + "tool." + t)) : null;
        }
        for (int t = 0; t < TANKS && text == null; t++) {
            text = elec.low(t) ? Lang.tr(E + "low", fullName(t)) : null;
        }
        if (text == null && elec.ordered()) {
            text = Lang.tr(E + "done");
            col = GuiHoloSC.OK;
        }
        for (int s = 0; s < NODES && text == null; s++) {
            text = slow(s) ? Lang.tr(E + "slow", names(s)) : null;
            col = GuiHoloSC.LABEL;
        }
        if (text == null) {
            text = gui.statusText();
            col = gui.statusColour();
        }
        gui.fit(text, 15, HINT_Y, 290, col);
    }

    String lack(int what) {
        return what >= TANKS ? Lang.tr(E + "tool." + (what - TANKS)) : fullName(what);
    }

    private String tankName(int t) {
        return Lang.tr(E + "tank." + t + (t == DOPANT ? "." + elec.info(I_DOPANT) : ""));
    }

    /** The fluid's own name, where there is room for it. */
    String fullName(int t) {
        net.minecraftforge.fluids.Fluid f = elec.fluid(t);
        return f == null ? "" : new FluidStack(f, 1).getLocalizedName();
    }

    // ------------------------------------------------------------------ a machine close up

    @Override
    void follow() {
        made[stage] = box.stageJob[stage] == null || whole() ? null : te.resultOf(stage, box.stageJob[stage]);
    }

    @Override
    MachineType type(int s) {
        return s == EXPOSE && te.count(codeFor(MachineType.STEPPER)) == 0 && box.stageCount[s] > 0 ? MachineType.STEPPER_EV : elec.machineOf(s);
    }

    private int codeFor(MachineType t) {
        int c = 0;
        while (c < TileEntityFactorySC.BAD && te.machineAt(c) != t) {
            c++;
        }
        return c;
    }

    @Override
    String name(int s) {
        return Lang.tr(E + "op." + KEYS[s]);
    }

    @Override
    String names(int s) {
        return BlockMachineSC.stackOf(type(s), 1).getDisplayName();
    }

    /** The others wait for it, and there is a free place for another. */
    @Override
    boolean slow(int s) {
        return s == box.slowStage && box.stageBusy[s] > 0 && te.count(TileEntityFactorySC.C_AIR) > 0;
    }

    @Override
    boolean dry(int s) {
        return box.stageCount[s] > 0 && elec.lacks(s) >= 0;
    }

    boolean hot(int s) {
        return elec.heats(s);
    }

    @Override
    void scene(int s, int x, int y, int w, int h, float t, boolean run, float p) {
        switch (s) {
            case SAW:
                GuiSceneSC.wireSaw(x, y, w, h, t, run, p);
                break;
            case OXIDIZE:
            case ANNEAL:
                GuiSceneSC.tubeFurnace(x, y, w, h, t, run, p, run ? box.stageBusy[s] : 0, s == OXIDIZE, s == OXIDIZE);
                break;
            case RESIST:
                GuiSceneSC.spinCoater(x, y, w, h, t, run, p, 0xFFE07020);
                break;
            case EXPOSE:
                GuiSceneSC.stepperColumn(x, y, w, h, t, run, p);
                break;
            case ETCH:
                GuiSceneSC.etchBaths(x, y, w, h, t, run, p, 0xFF78DC96, 0xFFC8E250);
                break;
            case IMPLANT:
                GuiSceneSC.beamLine(x, y, w, h, t, run, p);
                break;
            case SPUTTER:
                GuiSceneSC.sputterChamber(x, y, w, h, t, run, p, 0xFFE28A42);
                break;
            default:
                GuiSceneSC.dicingSaw(x, y, w, h, t, run, p);
                break;
        }
    }

    /** The tool, what it draws, the defects - a line each. */
    @Override
    int facts(int s, int x, int y, int w) {
        int tool = elec.toolOf(s);
        if (tool >= 0) {
            ItemStack has = elec.tool(s);
            gui.fit(Lang.tr(E + "uses", Lang.tr(E + "tool." + tool), elec.uses(tool, false), has == null ? 0 : has.getMaxDamage()), x, y, w,
                    worn(tool) ? GuiHoloSC.WARN : GuiHoloSC.LABEL);
            y += 9;
        }
        for (int t : elec.tanksOf(s)) {
            gui.fit(Lang.tr(K + "line.gas", tankName(t), GuiFactorySC.num(elec.tankMb(t))), x, y, w, elec.low(t) ? GuiHoloSC.WARN : GuiHoloSC.LABEL);
            y += 9;
        }
        return y;
    }

    @Override
    String advice(int s, int n, boolean dry, boolean slow, boolean run) {
        return n == 0 ? Lang.tr(E + "needed") : dry ? Lang.tr(E + "none", lack(elec.lacks(s))) : hot(s) ? Lang.tr(E + "hot.short")
                : slow ? Lang.tr(K + "slow.short") : run ? Lang.tr(K + "keepsup") : "";
    }

    @Override
    boolean adviceWarns(int s, int n) {
        return n == 0 || hot(s);
    }

    @Override
    void corner() {
        right(Lang.tr(E + "rate", elec.info(I_RATE)), SY + 104, GuiHoloSC.VALUE);
    }

    // ------------------------------------------------------------------ the store, the hatches' tanks, the build

    @Override
    void storeBack(int x, int y) {
        for (int t = 0; t < TANKS; t++) {
            tank(t, x + TANK_X + t * TANK_STEP + 7, y + TANK_Y, TANK_W, TANK_H);
        }
    }

    private void tank(int t, int x, int y, int w, int h) {
        if (elec.low(t)) {
            rect(x - 1, y - 1, w + 2, h + 2, 0xFFFFB040);
        }
        GuiTankGaugeSC.drawCompact(Minecraft.getMinecraft(), x, y, w, h, elec.held(t), te.tankCapacity(), false);
    }

    @Override
    boolean store() {
        gui.fit(Lang.tr(E + "in"), 15, SY + 4, 60, GuiHoloSC.LABEL);
        gui.fit(Lang.tr(E + "tools"), 83, SY + 4, 78, GuiHoloSC.LABEL);
        hover(83, SY + 3, 78, 10, Lang.tr(E + "tools.help"));
        gui.fit(Lang.tr(K + "out"), 233, SY + 4, 70, GuiHoloSC.LABEL);
        for (int t = 0; t < TANKS; t++) {
            int x = TANK_X + t * TANK_STEP, mb = elec.info(t);
            gui.fitC(tankName(t), x - 1, SY + 53, TANK_STEP - 1, elec.low(t) ? GuiHoloSC.WARN : GuiHoloSC.LABEL);
            gui.fitC(mb >= 10000 ? mb / 1000 + "k" : String.valueOf(mb), x, SY + 109, TANK_STEP - 3, elec.low(t) ? GuiHoloSC.WARN : GuiHoloSC.VALUE);
            tankTip(t, x + 7, TANK_Y, TANK_W, TANK_H);
        }
        return true;
    }

    private void tankTip(int t, int x, int y, int w, int h) {
        FluidStack f = elec.held(t);
        hover(x, y, w, h, f == null ? Lang.tr(E + "empty", fullName(t)) : GuiGaugeSC.fluidLabel(f, te.tankCapacity()));
    }

    @Override
    void hatchesBack(int x, int y) {
        int count = elec.tanks();
        for (int t = 0; t < count; t++) {
            tank(t, x + 15 + t % 4 * 15, y + SY + 19 + t / 4 * 45, 12, 40);
        }
    }

    @Override
    boolean hatchTanks() {
        gui.fit(Lang.tr(E + "tanks"), 14, SY + 7, 58, GuiHoloSC.LABEL);
        int count = elec.tanks();
        for (int t = 0; t < count; t++) {
            tankTip(t, 15 + t % 4 * 15, SY + 19 + t / 4 * 45, 12, 40);
        }
        return true;
    }
}
