package com.sc.inventory;

import java.util.ArrayList;
import java.util.List;

import org.lwjgl.opengl.GL11;

import com.sc.block.BlockFactorySC;
import com.sc.block.BlockMachineSC;
import com.sc.machine.MachineType;
import com.sc.manual.Lang;
import com.sc.tileentity.TileEntityFactorySC;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;

/**
 * The plants' first tab (GuiFactorySC): a picture with machines, a click on one zooms to it - the machine's own scene, what it works on,
 * the queue, advice. The ordinary plant's picture - GuiFactoryChainSC, the improved one's - GuiFactoryLinesSC. Coordinates are the
 * window's own (the foreground layer).
 */
abstract class GuiFactoryViewSC {

    static final int SX = ContainerFactorySC.SCREEN_X, SY = ContainerFactorySC.SCREEN_Y, SW = ContainerFactorySC.SCREEN_W,
            SH = ContainerFactorySC.SCREEN_H, RIGHT = SX + SW - 9;
    private static final int TILE_X = 16, TILE_Y = SY + 5, TILE_H = 22, TILES_W = 296, TILE_GAP = 8, ZOOM = 6, FADE = 4;
    static final String K = "sc.gui.factory.";

    final GuiFactorySC gui;
    final ContainerFactorySC box;
    final TileEntityFactorySC te;
    /** The machine looked at; `in` - near it or on the way there, `zoom` - how far the picture has come (0: the whole plant, ZOOM: the machine). */
    int stage, clock, belt;
    private int zoom, fade;
    private boolean in;
    /** The frame's part of a tick (GuiFactorySC). */
    float partial;
    /** The improved plants' list of lines (null - the plant has one picture). */
    GuiFactoryListSC list;
    /** What each stage makes of its piece (null - passes it on). */
    final ItemStack[] made;

    GuiFactoryViewSC(GuiFactorySC gui, ContainerFactorySC box, TileEntityFactorySC te) {
        this.gui = gui;
        this.box = box;
        this.te = te;
        made = new ItemStack[te.stages()];
    }

    boolean whole() {
        return !in && zoom == 0;
    }

    boolean close() {
        return in && zoom == ZOOM;
    }

    boolean moving() {
        return !whole() && !close();
    }

    void tick() {
        clock++;
        belt += te.status() == TileEntityFactorySC.S_WORKING ? 1 : 0;
        fade = Math.max(0, fade - 1);
        if (moving()) {
            zoom += in ? 1 : -1;
            fade = close() ? FADE : 0;
        }
        follow();
    }

    /** The stages «Забрать» empties. */
    int[] taken() {
        return new int[]{stage};
    }

    /** Pieces there: worked on and waiting. */
    int held() {
        int n = 0;
        for (int s : taken()) {
            n += box.stageBusy[s] + box.stageWait[s];
        }
        return n;
    }

    void back() {
        if (list != null && whole()) {
            list.line = -1;
        } else {
            in = false;
        }
    }

    /** A click at (x, y) of the window. @return something was picked */
    boolean click(int x, int y) {
        if (list != null && !list.clickable()) {
            return false;
        }
        int[] row = row();
        int step = TILES_W / row.length;
        for (int i = 0; i < row.length; i++) {
            int s = row[i];
            if (whole() ? over(s, x, y) : close() && GuiGaugeSC.isOver(TILE_X + i * step, TILE_Y, step - TILE_GAP, TILE_H, x, y)) {
                stage = s;
                in = true;
                return true;
            }
        }
        return false;
    }

    void draw(int mx, int my) {
        GL11.glDisable(GL11.GL_DEPTH_TEST);                                 // the machines stand before the belt's items
        if (close()) {
            closeUp();
            if (fade > 0) {
                rect(SX + 2, SY + 2, SW - 4, SH - 4, (int) (255 * Math.max(0F, fade - partial) / FADE) << 24 | 0x060A10);
            }
        } else if (!moving()) {
            picture(mx, my);
        } else {
            float k = Math.max(0F, Math.min(1F, (zoom + (in ? partial : -partial)) / ZOOM));
            float z = 1 + 3 * k * k, cx = centre(stage)[0], cy = centre(stage)[1];
            scissor(SX + 2, SY + 2, SW - 4, SH - 4);
            GL11.glPushMatrix();
            GL11.glTranslatef(cx, cy, 0F);
            GL11.glScalef(z, z, 1F);
            GL11.glTranslatef(-cx, -cy, 0F);
            picture(-1, -1);
            GL11.glPopMatrix();
            rect(SX + 2, SY + 2, SW - 4, SH - 4, (int) (255 * k * k) << 24 | 0x060A10);
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
        }
        GL11.glEnable(GL11.GL_DEPTH_TEST);
    }

    // ------------------------------------------------------------------ one machine

    void closeUp() {
        int[] row = row();
        int step = TILES_W / row.length, w0 = step - TILE_GAP;
        for (int i = 0; i < row.length; i++) {
            int s = row[i], x = TILE_X + i * step;
            boolean on = s == stage, has = box.stageCount[s] > 0, wide = w0 >= 50;
            rect(x, TILE_Y, w0, TILE_H, on ? GuiHoloSC.CYAN : has ? GuiHoloSC.CYAN_DIM : 0xFF2A3440);
            rect(x + 1, TILE_Y + 1, w0 - 2, TILE_H - 2, on ? 0xFF14506E : 0xFF0A121C);
            int fx = wide ? x + 3 : x + (w0 - 16) / 2, fy = wide ? TILE_Y + 3 : TILE_Y + 2;
            face(type(s), fx, fy, 16);
            if (!has) {
                rect(fx, fy, 16, 16, 0xA00A121C);
            }
            if (wide) {
                gui.fit(name(s), x + 22, TILE_Y + 4, w0 - 24, has ? GuiHoloSC.VALUE : GuiHoloSC.IDLE);
            }
            GuiHoloSC.bar(wide ? x + 23 : x + 2, wide ? TILE_Y + 15 : TILE_Y + 19, wide ? w0 - 27 : w0 - 4, wide ? 3 : 2, progress(s), 9,
                    slow(s) ? 0xFFFFB040 : GuiHoloSC.CYAN);
            for (int k = 0; arrows() && i < row.length - 1 && k < 4; k++) {
                rect(x + w0 + 2 + k, TILE_Y + 7 + k, 1, 8 - 2 * k, belt / 5 % row.length == i ? GuiHoloSC.CYAN : GuiHoloSC.CYAN_DIM);
            }
            if (!wide) {
                hover(x, TILE_Y, w0, TILE_H, name(s));
            }
        }
        int s = stage, n = box.stageCount[s], wx = 16, wy = SY + 31;
        boolean run = running(s), slow = slow(s), dry = dry(s);
        for (int i = 0; i < 10; i++) {
            part(BlockFactorySC.CASING, wx + i * 16, wy);
            part(BlockFactorySC.CASING, wx + i * 16, wy + 48);
        }
        for (int j = 1; j < 3; j++) {
            part(BlockFactorySC.CASING, wx, wy + j * 16);
            part(BlockFactorySC.CASING, wx + 144, wy + j * 16);
        }
        rect(wx + 5, wy + 4, 150, 56, 0xFF04080C);
        rect(wx + 6, wy + 5, 148, 54, slow || dry ? 0xFFFFB040 : GuiHoloSC.CYAN_MID);
        int x = wx + 7, y = wy + 6, w = 146, h = 36;
        float t = run ? clock + partial : 0F, p = progress(s);
        if (n == 0) {
            rect(x, y, w, h, 0xFF0A1218);
            dashes(x + 4, y + 4, w - 8, h - 8);
            gui.fitC(Lang.tr(K + "nomachine"), x, y + 14, w, GuiHoloSC.IDLE);
        } else {
            scene(s, x, y, w, h, t, run, p);
        }
        rect(x, y + h, w, 16, 0xFF0A1218);
        rect(x + 24, y + h + 7, 98, 1, GuiHoloSC.CYAN_DIM);
        if (box.stageJob[s] != null) {
            rect(x + 24, y + h + 6, (int) (98 * p), 3, GuiHoloSC.CYAN);
            piece(s, x + 5, y + h + 2);
            product(s, x + 129, y + h + 2);
        }
        int lx = 184, lw = RIGHT - lx;
        String count = ": " + n + (n > 0 ? ", " + Lang.tr(K + "busy.short", box.stageBusy[s]) : "");
        gui.fit((Minecraft.getMinecraft().fontRenderer.getStringWidth(names(s) + count) > lw ? name(s) : names(s)) + count,
                lx, SY + 32, lw, run ? GuiHoloSC.OK : GuiHoloSC.LABEL);
        int ly = lines(box.stageJob[s] != null ? Lang.tr(K + "now.short", jobName(s)) : Lang.tr(K + "idle"),
                lx, SY + 43, lw, SY + 52, GuiHoloSC.VALUE) + 1;
        if (queues()) {
            gui.fit(Lang.tr(K + "queue", box.stageWait[s]), lx, ly, lw, slow ? GuiHoloSC.WARN : GuiHoloSC.LABEL);
            ly += 10;
        }
        ly = facts(s, lx, ly, lw);
        String advice = advice(s, n, dry, slow, run);
        lines(advice, lx, ly, lw, SY + 94, adviceWarns(s, n) || dry || slow ? GuiHoloSC.WARN : GuiHoloSC.OK);
        corner();
    }

    /** A wrapped text, its last line no lower than `last`. @return the y under it */
    int lines(String text, int x, int y, int w, int last, int colour) {
        for (Object o : Minecraft.getMinecraft().fontRenderer.listFormattedStringToWidth(text, w)) {
            if (y <= last) {
                gui.fit((String) o, x, y, w, colour);
                y += 9;
            }
        }
        return y;
    }

    /** The plant's furnace: an induction one when there is no electric one. */
    MachineType furnaceType() {
        return te.count(TileEntityFactorySC.C_FURNACE) == 0 && te.count(TileEntityFactorySC.C_INDUCTION) > 0
                ? MachineType.INDUCTION_FURNACE : MachineType.ELECTRIC_FURNACE;
    }

    // ------------------------------------------------------------------ what each plant says

    /** The machines of the picture, by stages. */
    abstract int[] row();

    abstract void picture(int mx, int my);

    /** A stage's machine on the picture: its middle; the mouse over it. */
    abstract int[] centre(int s);

    abstract boolean over(int s, int x, int y);

    abstract void follow();

    abstract MachineType type(int s);

    abstract String name(int s);

    abstract String names(int s);

    abstract boolean slow(int s);

    /** It stands without what it needs. */
    abstract boolean dry(int s);

    /** The machine's own picture at work. */
    void scene(int s, int x, int y, int w, int h, float t, boolean run, float p) {
        switch (type(s)) {
            case CRUSHER:
                GuiSceneSC.crusher(x, y, w, h, t, run, p);
                break;
            case ORE_WASHER:
                GuiSceneSC.washer(x, y, w, h, t, run, te.inTank().getFluidAmount() / (float) te.tankCapacity());
                break;
            case CENTRIFUGE:
                GuiSceneSC.centrifuge(x, y, w, h, t, run, p, 0xFFB8A898);
                break;
            case INDUCTION_FURNACE:
                GuiFurnaceSceneSC.crucibles(x, y, w, h, t, run ? 0.8F : 0.1F, new boolean[]{box.stageBusy[s] > 0, box.stageBusy[s] > 1});
                break;
            default:
                GuiFurnaceSceneSC.chamber(x, y, w, h, t, run);
                break;
        }
    }

    /** A machine's tooltip over its place on the picture; `idle` - why nothing comes to it (null - it works). */
    void tip(int s, String idle, int x, int y, int w, int h) {
        List<String> tip = new ArrayList<String>();
        tip.add(names(s) + ": " + box.stageCount[s]);
        tip.add(idle != null ? idle : Lang.tr(K + "busy", box.stageBusy[s], box.stageCount[s]));
        if (box.stageJob[s] != null) {
            tip.add(Lang.tr(K + "now", jobName(s), box.stageProgress[s]));
        }
        if (slow(s)) {
            tip.add(Lang.tr(K + "slow.help"));
        }
        tip.add("§8" + Lang.tr(K + "look"));
        TextFitSC.hover(gui.left() + x, gui.top() + y, w, h, tip);
    }

    /** The line of this stage alone. */
    String own(int s) {
        return "";
    }

    /** This stage's own lines at (x, y). @return the y under them */
    int facts(int s, int x, int y, int w) {
        gui.fit(own(s), x, y, w, GuiHoloSC.LABEL);
        return y + 10;
    }

    abstract String advice(int s, int n, boolean dry, boolean slow, boolean run);

    abstract boolean adviceWarns(int s, int n);

    /** The close-up's bottom right. */
    abstract void corner();

    /** What the machine works on: its name, its picture at (x, y). */
    String jobName(int s) {
        return box.stageJob[s].getDisplayName();
    }

    void piece(int s, int x, int y) {
        small(box.stageJob[s], x, y);
        hover(x - 1, y - 1, 14, 14, jobName(s));
    }

    /** Pieces wait for the machines. */
    boolean queues() {
        return true;
    }

    /** What the machine makes of its piece, at (x, y). */
    void product(int s, int x, int y) {
        ItemStack out = made[s] == null ? box.stageJob[s] : made[s];
        small(out, x, y);
        hover(x - 1, y - 1, 14, 14, out.getDisplayName());
    }

    /** The stages follow one another. */
    boolean arrows() {
        return true;
    }

    /** The bottom left button's caption (null - no button). */
    String backText() {
        return list != null ? list.backText() : close() ? Lang.tr(K + "back") : null;
    }

    /** Its own buttons on the window at (x, y); action - a click on one of them. */
    void buttons(int x, int y, List<GuiButton> to) {
        if (list != null) {
            list.buttons(x, y, to);
        }
    }

    /** Under the buttons; (x, y) - the window's corner. */
    void background(int x, int y) {
        if (list != null) {
            list.background(x, y);
        }
    }

    void refresh(boolean shown) {
        if (list != null) {
            list.refresh(shown);
        }
    }

    /** Its own «Склад» and tanks on «Люки»: under the slots at the window's corner (x, y), then over them. @return it has them */
    void storeBack(int x, int y) {
    }

    boolean store() {
        return false;
    }

    /** «Баки» (the Improved Chemical Plant only): the tanks under the texts, then the texts. */
    void tanksBack(int x, int y) {
    }

    void tanksFront() {
    }

    void hatchesBack(int x, int y) {
        GuiTankGaugeSC.drawCompact(Minecraft.getMinecraft(), x + 18, y + SY + 10, 14, 70, te.inTank().getFluid(), te.tankCapacity(), false);
        GuiTankGaugeSC.drawCompact(Minecraft.getMinecraft(), x + 48, y + SY + 10, 14, 70, te.outTank().getFluid(), te.tankCapacity(), false);
    }

    boolean hatchTanks() {
        return false;
    }

    /** Hatch row r has a button of its own instead of its wall. */
    boolean hatchButton(int r) {
        return false;
    }

    boolean action(GuiButton b) {
        return list != null && list.action(b);
    }

    /** The mouse wheel on the first tab: rows down (by > 0) or up. */
    void scroll(int by) {
    }

    // ------------------------------------------------------------------ pieces

    void left(int x, int w) {
        if (box.secondsLeft >= 0) {
            gui.fit(Lang.tr(K + "left") + " " + GuiFactorySC.duration(box.secondsLeft), x, SY + 104, w, GuiHoloSC.LABEL);
        }
    }

    /** A piece with its name. */
    void source(ItemStack s, int x, int y) {
        gui.item(s, x, y);
        hover(x, y, 16, 16, s.getDisplayName());
    }

    void small(ItemStack s, float x, int y) {
        GL11.glPushMatrix();
        GL11.glTranslatef(x, y, 0F);
        GL11.glScalef(0.75F, 0.75F, 1F);
        gui.item(s, 0, 0);
        GL11.glPopMatrix();
    }

    String waterText() {
        return Lang.tr(K + "water", GuiFactorySC.num(te.inTank().getFluidAmount()), GuiFactorySC.num(te.tankCapacity()));
    }

    boolean running(int s) {
        return box.stageBusy[s] > 0 && te.status() == TileEntityFactorySC.S_WORKING;
    }

    float progress(int s) {
        return box.stageJob[s] == null ? 0F : box.stageProgress[s] / 100F;
    }

    void part(int meta, int x, int y) {
        icon(te.wall().getIcon(2, meta), x, y, 16);
    }

    void face(MachineType t, int x, int y, int size) {
        icon(BlockMachineSC.blockFor(t).getIcon(3, BlockMachineSC.metaFor(t)), x, y, size);
    }

    void icon(IIcon i, int x, int y, int size) {
        if (i != null) {
            Minecraft.getMinecraft().getTextureManager().bindTexture(TextureMap.locationBlocksTexture);
            GL11.glColor4f(1F, 1F, 1F, 1F);
            gui.drawTexturedModelRectFromIcon(x, y, i, size, size);
        }
    }

    /** A machine of a scheme with its number; `bad` - it needs a look. */
    void counted(int s, int x, int y, int m, boolean over, boolean bad) {
        int n = box.stageCount[s];
        if (n == 0) {
            rect(x, y, m, m, 0xFF0E161E);
            dashes(x, y, m, m);
        } else {
            rect(x - 1, y - 1, m + 2, m + 2, over ? 0xFFFFFFFF : bad ? 0xFFFFB040 : running(s) ? GuiHoloSC.CYAN : GuiHoloSC.CYAN_DIM);
            face(type(s), x, y, m);
        }
        rect(x + m - 6, y + m - 7, 10, 9, 0xFF000000);
        gui.fitC("x" + n, x + m - 5, y + m - 6, 9, n == 0 ? GuiHoloSC.BAD : bad ? GuiHoloSC.WARN : GuiHoloSC.VALUE);
    }

    static void dashes(int x, int y, int w, int h) {
        for (int k = 0; k < w; k += 6) {
            rect(x + k, y, Math.min(3, w - k), 1, 0xFF2A4456);
            rect(x + k, y + h - 1, Math.min(3, w - k), 1, 0xFF2A4456);
        }
        for (int k = 0; k < h; k += 6) {
            rect(x, y + k, 1, Math.min(3, h - k), 0xFF2A4456);
            rect(x + w - 1, y + k, 1, Math.min(3, h - k), 0xFF2A4456);
        }
    }

    void right(String s, int y, int colour) {
        int w = Math.min(70, Minecraft.getMinecraft().fontRenderer.getStringWidth(s));
        gui.fit(s, RIGHT - w, y, w, colour);
    }

    void hover(int x, int y, int w, int h, String s) {
        TextFitSC.hover(gui.left() + x, gui.top() + y, w, h, s);
    }

    void scissor(int x, int y, int w, int h) {
        GuiGaugeSC.scissor(gui.left() + x, gui.top() + y, w, h);
    }

    static void rect(int x, int y, int w, int h, int c) {
        GuiFactorySC.rect(x, y, w, h, c);
    }
}
