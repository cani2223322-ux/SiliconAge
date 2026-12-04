package com.sc.inventory;

import static com.sc.tileentity.TileEntityFactoryElecAdvSC.*;

import java.util.List;

import org.lwjgl.opengl.GL11;

import com.sc.manual.Lang;
import com.sc.tileentity.TileEntityFactoryElecAdvSC;
import com.sc.tileentity.TileEntityFactorySC;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.item.ItemStack;

/**
 * The Improved Electronics Plant's screen: «Линии» - the six products (GuiFactoryListSC), a click on «Схема» - a product's machines from the
 * ingot on; its own «Склад»: the materials, the tools, what there is inside.
 */
final class GuiFactoryElecAdvSC extends GuiFactoryElecSC {

    private static final int M = 20, ROW_1 = SY + 5, ROW_2 = SY + 33, ROW_3 = SY + 62, PACK_X = 81, HINT_X = 205;
    private static final String C = K + "chips.";
    private static final String[] LINE_KEYS = {"dies", "transistor", "memory", "controller", "hfo2", "processor"};
    private static final String[] STATE_KEYS = {"off", "done", "nomachine", "stopped", "noenergy", "full", "lacks", "slow", "work", "idle"};
    private static final String[] OPS = {"frame", "frame", "frame", "compound", "pack", "pack", "pack", "hfo2", "ceramic", "processor"};
    /** Each line's machines after the dies. */
    private static final int[][] AFTER = {{}, {FRAME, COMPOUND, PACK}, {FRAME + 1, COMPOUND, PACK + 1}, {FRAME + 2, COMPOUND, PACK + 2}, {OXIDE},
            {FRAME + 2, CERAMIC, PROCESSOR}};
    private static final int[][] ROWS = new int[LINES][];

    static {
        for (int l = 0; l < LINES; l++) {
            int dies = l == PROCESSORS ? 0 : NODES;
            ROWS[l] = new int[dies + AFTER[l].length];
            for (int i = 0; i < ROWS[l].length; i++) {
                ROWS[l][i] = i < dies ? i : AFTER[l][i - dies];
            }
        }
    }

    private final TileEntityFactoryElecAdvSC adv;
    private final GuiFactoryListSC list;

    GuiFactoryElecAdvSC(GuiFactorySC gui, ContainerFactorySC box, TileEntityFactoryElecAdvSC te) {
        super(gui, box, te);
        adv = te;
        list = new Rows();
    }

    // ------------------------------------------------------------------ the list

    private final class Rows extends GuiFactoryListSC {
        Rows() {
            super(GuiFactoryElecAdvSC.this, adv, LINES, 17, 18, 57);
        }

        @Override
        ItemStack icon(int l) {
            return adv.product(l);
        }

        @Override
        String name(int l) {
            return Lang.tr(C + LINE_KEYS[l]);
        }

        @Override
        String about(int l) {
            return Lang.tr(C + "about." + LINE_KEYS[l]);
        }

        @Override
        String speed(int l) {
            return adv.info(l, INFO_RATE) > 0 ? Lang.tr(L + "perf", adv.info(l, INFO_RATE)) : "-";
        }

        @Override
        String state(int l) {
            return text("state.", l);
        }

        @Override
        String help(int l) {
            return text("help.", l);
        }

        /** What is lacking - in the genitive: a tank, a tool, a material; or the machines there are few of. */
        private String text(String what, int l) {
            int s = adv.info(l, INFO_STATE) & 255, of = adv.info(l, INFO_STATE) >> 8;
            return Lang.tr((s == L_LACKS || s == L_OFF || s == L_IDLE ? C : L) + what + STATE_KEYS[s], s == L_LACKS ? Lang.tr(C + "of." + of) : Lang.tr(C + "kinds." + of));
        }

        @Override
        int colour(int l) {
            switch (adv.info(l, INFO_STATE) & 255) {
                case L_WORK:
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
    }

    @Override
    void buttons(int x, int y, List<GuiButton> to) {
        list.buttons(x, y, to);
    }

    @Override
    void refresh(boolean shown) {
        list.refresh(shown);
    }

    @Override
    boolean action(GuiButton b) {
        return list.action(b);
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

    /** In the scheme - every machine of the line. */
    @Override
    int[] taken() {
        return close() ? super.taken() : row();
    }

    @Override
    void background(int x, int y) {
        list.background(x, y);
    }

    // ------------------------------------------------------------------ a line's scheme

    @Override
    int[] row() {
        return ROWS[Math.max(0, list.line)];
    }

    @Override
    boolean arrows() {
        return false;
    }

    @Override
    int[] at(int s) {
        if (s < NODES) {
            return s <= ETCH ? new int[]{46 + 54 * s, ROW_1} : new int[]{262 - 50 * (s - IMPLANT), ROW_2};
        }
        boolean cpu = list.line == PROCESSORS;
        int x = s < COMPOUND ? 33 : s == COMPOUND || s == CERAMIC ? 135 : PACK_X;
        return new int[]{x, cpu ? ROW_2 : ROW_3};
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
            list.power(adv.info(P_NEED), adv.info(P_INCOME));
            return;
        }
        int l = list.line, last = l == DIES_LINE ? ROW_2 + 18 : at(AFTER[l][AFTER[l].length - 1])[1] + M + 1, y = l == PROCESSORS ? ROW_3 + 4 : ROW_3 + 21;
        if (l != PROCESSORS) {
            dies();
        }
        if (l != DIES_LINE) {
            after(l);
        }
        rect(PACK_X + 9, last, 1, y + 8 - last, GuiHoloSC.CYAN_MID);              // round the corner, down to the product
        arrow(PACK_X + 9, y + 8, PACK_X + 27);
        source(adv.product(l), PACK_X + 30, y);
        int rate = adv.info(l, INFO_RATE);
        gui.fit(list.name(l) + (rate > 0 ? ": " + Lang.tr(E + "rate", rate) : ""), PACK_X + 50, y + 4, RIGHT - PACK_X - 50, GuiHoloSC.VALUE);
        for (int s : row()) {
            boolean over = over(s, mx - gui.left(), my - gui.top());
            int tool = adv.toolOf(s);
            counted(s, at(s)[0], at(s)[1], M, over, adv.info(l, INFO_ON) != 0 && (dry(s) || slow(s) || hot(s) && box.stageCount[s] > 0 || tool >= 0 && worn(tool)));
            if (over) {
                tip(s, box.stageCount[s] > 0 ? null : Lang.tr(s == CERAMIC ? C + "nokiln" : E + "needed"), at(s)[0] - 1, at(s)[1] - 1, M + 2, M + 2);
            }
        }
        int state = adv.info(l, INFO_STATE) & 255, x = l == PROCESSORS ? PACK_X + 50 : HINT_X, hy = l == PROCESSORS ? ROW_3 + 19 : ROW_3 - 4;
        String hint = state == L_SLOW ? list.help(l) : list.state(l);
        int need = adv.info(I_SINKS), sinks = te.count(TileEntityFactorySC.C_RADIATOR), under = lines(hint, x, hy, RIGHT - x, hy + 9, list.colour(l));
        hover(x, hy, RIGHT - x, under - hy, list.help(l));
        if (l != PROCESSORS) {
            gui.fit(Lang.tr(E + "sinks", sinks, need), x, under + 1, RIGHT - x, sinks >= need ? GuiHoloSC.OK : GuiHoloSC.WARN);
            hover(x, under, RIGHT - x, 10, Lang.tr(E + "sinks.help"));
        }
        int of = adv.info(l, INFO_LEFT_OF);
        list.left(Lang.tr(C + "left." + of));
    }

    /** From the ingot to the die. */
    private void dies() {
        int a = ROW_1 + M / 2, b = ROW_2 + M / 2, end = 295;
        source(pieces[0], 15, ROW_1 + 2);
        arrow(33, a, 43);
        for (int s = 0; s < NODES; s++) {
            int x = at(s)[0];
            if (s < ETCH) {
                arrow(x + M + 3, a, x + 50);
                wafer(s + 1, x + M + 11, a - 6);
            } else if (s > ETCH) {
                arrow(x - 4, b, s == DICE ? 101 : x - 27);
                if (s < DICE) {
                    wafer(s + 1, x - 21, b - 6);
                }
            }
        }
        rect(285, a, 11, 1, GuiHoloSC.CYAN_MID);                            // round the corner, after the etching
        rect(end, a, 1, b - a, GuiHoloSC.CYAN_MID);
        arrow(end, b, 286);
        source(pieces[NODES], PACK_X + 2, ROW_2 + 2);
    }

    /** What the die is packed with: the frame from the left, the compound or the ceramic package from the right. */
    private void after(int l) {
        int y = at(AFTER[l][0])[1], mid = y + M / 2, top = l == PROCESSORS ? ROW_1 + 16 : ROW_2 + 18;
        if (l == PROCESSORS) {
            source(adv.sample(M_WAFER), PACK_X + 2, ROW_1 - 1);
        }
        rect(PACK_X + 9, top, 1, y - 2 - top, GuiHoloSC.CYAN_MID);
        rect(PACK_X + 8, y - 4, 3, 1, GuiHoloSC.CYAN_MID);
        rect(PACK_X + 7, y - 5, 5, 1, GuiHoloSC.CYAN_MID);
        if (l == HFO2) {
            arrow(120, mid, PACK_X + M + 4);
            source(adv.sample(M_HAFNIUM), 124, y + 2);
            return;
        }
        arrow(26, mid, 30);
        small(M_COPPER, 12, mid - 6);
        arrow(56, mid, PACK_X - 3);
        small(M_FRAME + (l == PROCESSORS ? 2 : l - TRANSISTOR), 60, mid - 6);
        arrow(131, mid, PACK_X + M + 4);
        small(l == PROCESSORS ? M_PACKAGE : M_COMPOUND, 112, mid - 6);
        arrow(168, mid, 135 + M + 4);
        small(l == PROCESSORS ? M_ALUMINA : M_POLYMER, 171, mid - 6);
        if (l != PROCESSORS) {
            small(M_ALUMINA, 185, mid - 6);
        }
    }

    private void small(int material, int x, int y) {
        small(adv.sample(material), x, y);
        hover(x, y, 12, 12, adv.sample(material).getDisplayName());
    }

    // ------------------------------------------------------------------ a machine close up

    @Override
    String name(int s) {
        return s < NODES ? super.name(s) : Lang.tr(C + "op." + OPS[s - NODES]);
    }

    @Override
    boolean slow(int s) {
        return adv.info(P_SLOW) == adv.kindOf(s) && box.stageBusy[s] > 0;
    }

    /** It stands without what comes from outside; the frames, the dies and the compound come by themselves. */
    @Override
    boolean dry(int s) {
        int lack = adv.lacks(s), m = lack - LACK_MATERIAL;
        return box.stageCount[s] > 0 && lack >= 0 && (m < M_DIE || m == M_WAFER);
    }

    @Override
    String lack(int what) {
        return what >= LACK_MATERIAL ? adv.sample(what - LACK_MATERIAL).getDisplayName() : super.lack(what);
    }

    @Override
    void scene(int s, int x, int y, int w, int h, float t, boolean run, float p) {
        if (s < NODES) {
            super.scene(s, x, y, w, h, t, run, p);
        } else if (s < COMPOUND) {
            GuiSceneSC.rollingMill(x, y, w, h, t, run, p, 0xFFE28A42);
        } else if (s == COMPOUND) {
            GuiSceneSC.flask(x, y, w, h, t, run, 0xFFE6DCC8, 0xFFF0F0F0, 0xFF38383E, p);
        } else if (s == OXIDE) {
            GuiSceneSC.tubeFurnace(x, y, w, h, t, run, p, run ? box.stageBusy[s] : 0, true, true);
        } else if (s == CERAMIC) {
            GuiSceneSC.kiln(x, y, w, h, t, run, p, 0xFFF0F0F0, 0xFFD8CFC0);
        } else {
            GuiSceneSC.packager(x, y, w, h, t, run, p, s == PACK ? 3 : s == PACK + 1 ? 16 : 40, s == PACK + 1 ? 2 : s == PACK + 2 ? 4 : 1);
        }
    }

    @Override
    void corner() {
        int rate = adv.info(list.line, INFO_RATE);
        if (rate > 0) {
            right(Lang.tr(E + "rate", rate), SY + 104, GuiHoloSC.VALUE);
        }
    }

    // ------------------------------------------------------------------ the store

    @Override
    void storeBack(int x, int y) {
    }

    @Override
    boolean store() {
        gui.fit(Lang.tr(C + "in"), 13, SY + 4, 76, GuiHoloSC.LABEL);
        hover(13, SY + 3, 76, 10, Lang.tr(C + "in.help"));
        gui.fit(Lang.tr(C + "tools"), 92, SY + 4, 136, GuiHoloSC.LABEL);
        hover(92, SY + 3, 136, 10, Lang.tr(C + "tools.help"));
        gui.fit(Lang.tr(K + "out"), 233, SY + 4, 70, GuiHoloSC.LABEL);
        for (int i = 0; i < SPARE; i++) {
            if (te.getStackInSlot(i) == null) {                             // what the empty slot is for
                int x = box.slotX(i), y = box.slotY(i);
                gui.item(adv.sample(i), x, y);
                GL11.glDisable(GL11.GL_DEPTH_TEST);
                rect(x, y, 16, 16, 0xC00E1A26);
                GL11.glEnable(GL11.GL_DEPTH_TEST);
                hover(x, y, 16, 16, adv.sample(i).getDisplayName());
            }
        }
        rect(13, SY + 55, 294, 1, GuiHoloSC.CYAN_DIM);
        gui.fit(Lang.tr(C + "inside"), 13, SY + 60, 120, GuiHoloSC.LABEL);
        inside(0, "dies", M_DIE, adv.stock(M_DIE));
        inside(1, "compound", M_COMPOUND, adv.stock(M_COMPOUND));
        inside(2, "frames", M_FRAME, adv.stock(M_FRAME) + adv.stock(M_FRAME + 1) + adv.stock(M_FRAME + 2));
        for (int t = 0; t < TOOLS_ADV; t++) {
            if (worn(t)) {
                lines(Lang.tr(E + "worn", Lang.tr(E + "tool." + t)), 13, SY + 90, 212, SY + 99, GuiHoloSC.WARN);
                break;
            }
        }
        gui.fit(Lang.tr(C + "tanks"), 13, SY + 109, 290, GuiHoloSC.IDLE);
        return true;
    }

    private void inside(int i, String key, int material, int n) {
        int x = 13 + 70 * i, y = SY + 70;
        gui.item(adv.sample(material), x, y);
        gui.fit(GuiFactorySC.num(n), x + 18, y, 50, GuiHoloSC.VALUE);
        gui.fit(Lang.tr(C + "inside." + key), x + 18, y + 8, 50, GuiHoloSC.LABEL);
    }
}
