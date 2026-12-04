package com.sc.inventory;

import static com.sc.tileentity.FactoryLinesSC.*;

import java.util.ArrayList;
import java.util.List;

import com.sc.manual.Lang;
import com.sc.tileentity.FactoryLinesSC;
import com.sc.tileentity.TileEntityFactorySC;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.item.ItemStack;

/**
 * The improved plants' list of lines: a row each - the switch, the product, its speed, what holds it, the order, «Схема» - and the energy
 * under them. `line` - the one whose scheme is open.
 */
abstract class GuiFactoryListSC {

    static final String L = GuiFactoryViewSC.K + "line.";
    private static final int SY = GuiFactoryViewSC.SY, ROW_X = 12, ROW_Y = SY + 4, ROW_W = 296, BAR_W = 58, NAME_X = 52, ORDER_X = 184;
    private static final int B_FIRST = 100, B_KINDS = 4, B_SWITCH = 0, B_LESS = 1, B_MORE = 2, B_SCHEME = 3;

    private final GuiFactoryViewSC view;
    private final FactoryLinesSC te;
    /** The rows: how many, from one to the next, how tall; how wide the names are. */
    private final int lines, step, h, nameW;
    private final List<GuiButton> mine = new ArrayList<GuiButton>();
    /** The line shown (-1: the list), the tick it was opened on. */
    int line = -1;
    private int opened = -1;

    GuiFactoryListSC(GuiFactoryViewSC view, FactoryLinesSC te, int lines, int step, int h, int nameW) {
        this.view = view;
        this.te = te;
        this.lines = lines;
        this.step = step;
        this.h = h;
        this.nameW = nameW;
    }

    ItemStack icon(int l) {
        return null;
    }

    /** The product at (x, y), the row's top left; a row with no speed has its name in the middle. */
    void product(int l, int x, int y) {
        view.gui.item(icon(l), x, y + (h - 16) / 2);
    }

    abstract String name(int l);

    abstract String about(int l);

    abstract String speed(int l);

    abstract String state(int l);

    abstract String help(int l);

    abstract int colour(int l);

    boolean bright(int l) {
        return te.info(l, INFO_ON) != 0;
    }

    void buttons(int x, int y, List<GuiButton> to) {
        mine.clear();
        for (int l = 0; l < lines; l++) {
            int id = B_FIRST + l * B_KINDS, ry = y + ROW_Y + l * step;
            mine.add(new Switch(id + B_SWITCH, x + 15, ry + (h - 8) / 2));
            mine.add(new TextFitSC.Button(id + B_LESS, x + 247, ry + (h - 12) / 2, 13, 12, "-"));
            mine.add(new TextFitSC.Button(id + B_MORE, x + 261, ry + (h - 12) / 2, 13, 12, "+"));
            mine.add(new TextFitSC.Button(id + B_SCHEME, x + 276, ry + (h - 12) / 2, 30, 12, Lang.tr(L + "scheme")));
        }
        to.addAll(mine);
    }

    void refresh(boolean shown) {
        for (GuiButton b : mine) {
            int l = (b.id - B_FIRST) / B_KINDS, what = (b.id - B_FIRST) % B_KINDS;
            b.visible = shown && view.whole() && line < 0;
            b.enabled = what != B_LESS && what != B_MORE || te.info(l, INFO_ON) != 0 && (what == B_MORE || te.info(l, INFO_ORDER) > 0);
            if (b instanceof Switch) {
                ((Switch) b).on = te.info(l, INFO_ON) != 0;
            }
        }
    }

    boolean action(GuiButton b) {
        if (b.id < B_FIRST) {
            return false;
        }
        int l = (b.id - B_FIRST) / B_KINDS, what = (b.id - B_FIRST) % B_KINDS;
        if (what == B_SCHEME) {
            line = l;
            view.stage = view.row()[0];
            opened = view.clock;
        } else {
            view.gui.send(ContainerFactorySC.BTN_LINE + l * ContainerFactorySC.LINE_BTNS + (what > 0 && GuiScreen.isShiftKeyDown() ? what + 2 : what));
        }
        return true;
    }

    /** A click on the picture counts: the scheme is open and not by this very click. */
    boolean clickable() {
        return line >= 0 && opened != view.clock;
    }

    /** The line's switch: green with the knob at the right - on. */
    static final class Switch extends GuiButton {
        boolean on;

        Switch(int id, int x, int y) {
            super(id, x, y, 15, 8, "");
        }

        @Override
        public void drawButton(Minecraft mc, int mx, int my) {
            if (visible) {
                boolean over = mx >= xPosition && my >= yPosition && mx < xPosition + width && my < yPosition + height;
                GuiFactorySC.rect(xPosition, yPosition, width, height, over ? 0xFFFFFFFF : 0xFF000000);
                GuiFactorySC.rect(xPosition + 1, yPosition + 1, width - 2, height - 2, on ? 0xFF28703C : 0xFF3C424A);
                GuiFactorySC.rect(xPosition + (on ? 8 : 1), yPosition + 1, 6, 6, 0xFFD2DCE1);
            }
        }
    }

    void background(int x, int y) {
        for (int l = 0; l < lines && line < 0; l++) {
            GuiFactorySC.rect(x + ROW_X, y + ROW_Y + l * step, ROW_W, h, GuiHoloSC.CYAN_DIM);
            GuiFactorySC.rect(x + ROW_X + 1, y + ROW_Y + l * step + 1, ROW_W - 2, h - 2, 0xFF0A121C);
        }
    }

    void draw() {
        int stateX = NAME_X + nameW + 3, stateW = ORDER_X - 5 - stateX;
        for (int l = 0; l < lines; l++) {
            int y = ROW_Y + l * step;
            String speed = speed(l);
            product(l, 33, y);
            view.gui.fit(name(l), NAME_X, speed == null ? y + (h - 8) / 2 : y + 1, nameW, bright(l) ? GuiHoloSC.VALUE : GuiHoloSC.IDLE);
            if (speed != null) {
                view.gui.fit(speed, NAME_X, y + h / 2, nameW, GuiHoloSC.LABEL);
            }
            view.gui.fit(state(l), stateX, y + (h - 8) / 2, stateW, colour(l));
            view.hover(stateX, y + 2, stateW, 14, help(l));
            order(l, ORDER_X, y + 1);
            view.hover(ORDER_X, y + 1, 60, h - 2, orderHelp());
            view.hover(ROW_X + 2, y + 2, stateX - ROW_X - 5, h - 4, about(l));
        }
    }

    String orderHelp() {
        return Lang.tr(L + "order.help");
    }

    void order(int l, int x, int y) {
        int order = te.info(l, INFO_ORDER), made = Math.min(order, te.info(l, INFO_MADE));
        if (order == 0) {
            view.gui.fit(Lang.tr(L + "noorder"), x, y + 4, 60, GuiHoloSC.IDLE);
            return;
        }
        view.gui.fit(Lang.tr(L + "order", made, order), x, y, 60, GuiHoloSC.VALUE);
        GuiFactorySC.rect(x, y + 10, BAR_W, 3, 0xFF1A2A38);
        GuiFactorySC.rect(x, y + 10, (int) ((long) BAR_W * made / order), 3, GuiHoloSC.CYAN);
    }

    /** The bottom line: whether the energy is enough. */
    void power(int need, int income) {
        TileEntityFactorySC plant = view.te;
        String text;
        int colour = GuiHoloSC.WARN;
        if (plant.status() == TileEntityFactorySC.S_UNFORMED) {
            text = Lang.tr(GuiFactoryViewSC.K + "info.unformed");
            colour = GuiHoloSC.BAD;
        } else if (plant.count(TileEntityFactorySC.C_SOCKET) == 0) {
            text = Lang.tr(GuiFactoryViewSC.K + "info.nosocket");
        } else {
            boolean enough = income >= need || plant.getEnergyStored() > plant.getMaxEnergyStored() * 0.95;
            text = Lang.tr(L + (enough ? "power" : "power.less"), GuiFactorySC.num(need), GuiFactorySC.num(income));
            colour = enough ? GuiHoloSC.OK : GuiHoloSC.WARN;
        }
        view.gui.fit(text, ROW_X + 2, SY + GuiFactoryViewSC.SH - 12, ROW_W - 4, colour);
    }

    /** On the scheme: how long the materials last, `first` - the one that runs out first. */
    void left(String first) {
        int left = te.info(line, INFO_LEFT), x = 153;
        if (left >= 0 && te.info(line, INFO_RATE) > 0) {
            view.gui.fit(Lang.tr(L + "left", GuiFactorySC.duration(left), first), x, SY + GuiFactoryViewSC.SH - 15, GuiFactoryViewSC.RIGHT - x,
                    left < 600 ? GuiHoloSC.WARN : GuiHoloSC.LABEL);
        }
    }

    String backText() {
        return view.close() ? Lang.tr(L + "back") : view.whole() && line >= 0 ? Lang.tr(L + "all") : null;
    }
}
