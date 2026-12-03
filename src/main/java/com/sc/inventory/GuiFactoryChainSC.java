package com.sc.inventory;

import java.util.ArrayList;
import java.util.List;

import org.lwjgl.opengl.GL11;

import com.sc.block.BlockFactorySC;
import com.sc.block.BlockMachineSC;
import com.sc.init.ModBlocks;
import com.sc.machine.MachineType;
import com.sc.machine.UpgradeType;
import com.sc.manual.Lang;
import com.sc.tileentity.TileEntityFactorySC;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraftforge.fluids.FluidStack;

/**
 * The plant's «Цепочка» tab (GuiFactorySC): the plant cut open - the casings, the hatches, the water pipe, the belt with what is being
 * processed and a machine for every stage; a click on a machine zooms to it (its own screen's scene, the queue, advice), «Весь завод» goes
 * back. Coordinates are the window's own (the foreground layer).
 */
final class GuiFactoryChainSC {

    private static final int SX = ContainerFactorySC.SCREEN_X, SY = ContainerFactorySC.SCREEN_Y, SW = ContainerFactorySC.SCREEN_W,
            SH = ContainerFactorySC.SCREEN_H, RIGHT = SX + SW - 9;
    private static final int BOX_X = 16, BOX_Y = SY + 3, IN_X = BOX_X + 16, IN_Y = BOX_Y + 16, IN_W = 256, IN_H = 56, BELT_Y = BOX_Y + 68;
    private static final int STEP = 64, M_X = IN_X + 16, M_Y = BELT_Y - 34, M = 32;
    private static final int TILE_X = 16, TILE_Y = SY + 5, TILE_W = 66, TILE_H = 22, TILE_STEP = 74;
    private static final int ITEM_GAP = 41, ZOOM = 6, FADE = 4;
    private static final int STAGES = TileEntityFactorySC.STAGES;
    private static final String K = "sc.gui.factory.";
    private static final String[] KEYS = GuiFactorySC.STAGE_KEYS;

    private final GuiFactorySC gui;
    private final ContainerFactorySC box;
    private final TileEntityFactorySC te;
    /** The machine looked at (-1: the whole plant), and the one the picture is moving to / from. */
    private int open = -1, zoomTo, zoomDir, zoomTicks, fade;
    private int clock, belt;
    private float partial;
    /** The recipes' results last looked up: a stage's input -> its output (forgotten once a second: the water, «До слитков»). */
    private final ItemStack[] lastIn = new ItemStack[STAGES], lastOut = new ItemStack[STAGES];

    GuiFactoryChainSC(GuiFactorySC gui, ContainerFactorySC box, TileEntityFactorySC te) {
        this.gui = gui;
        this.box = box;
        this.te = te;
    }

    boolean whole() {
        return open < 0 && zoomDir == 0;
    }

    boolean close() {
        return open >= 0 && zoomDir == 0;
    }

    boolean moving() {
        return zoomDir != 0;
    }

    void tick() {
        clock++;
        if (clock % 20 == 0) {
            java.util.Arrays.fill(lastIn, null);
        }
        belt += te.status() == TileEntityFactorySC.S_WORKING ? 1 : 0;
        fade = Math.max(0, fade - 1);
        if (zoomDir != 0 && ++zoomTicks >= ZOOM) {
            open = zoomDir > 0 ? zoomTo : -1;
            fade = zoomDir > 0 ? FADE : 0;
            zoomDir = 0;
        }
    }

    void back() {
        if (close()) {
            zoomTo = open;
            open = -1;
            zoomDir = -1;
            zoomTicks = 0;
        }
    }

    /** A click at (x, y) of the window. @return something was picked */
    boolean click(int x, int y) {
        if (moving()) {
            return false;
        }
        for (int s = 0; s < STAGES; s++) {
            if (open < 0 ? in(x, y, M_X + s * STEP - 14, M_Y - 1, 60, M + 18) : in(x, y, TILE_X + s * TILE_STEP, TILE_Y, TILE_W, TILE_H)) {
                if (open < 0) {
                    zoomTo = s;
                    zoomDir = 1;
                    zoomTicks = 0;
                } else {
                    open = s;
                }
                return true;
            }
        }
        return false;
    }

    private static boolean in(int x, int y, int bx, int by, int w, int h) {
        return x >= bx && x < bx + w && y >= by && y < by + h;
    }

    void draw(int mx, int my, float part) {
        partial = part;
        GL11.glDisable(GL11.GL_DEPTH_TEST);                                 // the machines stand before the belt's items
        if (close()) {
            closeUp();
            if (fade > 0) {
                rect(SX + 2, SY + 2, SW - 4, SH - 4, (int) (255 * Math.max(0F, fade - partial) / FADE) << 24 | 0x060A10);
            }
        } else if (!moving()) {
            plant(mx, my);
        } else {
            float k = Math.min(1F, (zoomTicks + partial) / ZOOM);
            k = zoomDir > 0 ? k : 1 - k;
            float z = 1 + 3 * k * k, cx = M_X + zoomTo * STEP + M / 2F, cy = M_Y + M / 2F;
            scissor(SX + 2, SY + 2, SW - 4, SH - 4);
            GL11.glPushMatrix();
            GL11.glTranslatef(cx, cy, 0F);
            GL11.glScalef(z, z, 1F);
            GL11.glTranslatef(-cx, -cy, 0F);
            plant(-1, -1);
            GL11.glPopMatrix();
            rect(SX + 2, SY + 2, SW - 4, SH - 4, (int) (255 * k * k) << 24 | 0x060A10);
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
        }
        GL11.glEnable(GL11.GL_DEPTH_TEST);
    }

    // ------------------------------------------------------------------ the whole plant

    private void plant(int mx, int my) {
        int itemHatches = 0, fluidHatches = 0;
        for (int i = 0; i < TileEntityFactorySC.CELLS; i++) {
            itemHatches += te.cell(i) == TileEntityFactorySC.C_ITEM_HATCH ? 1 : 0;
            fluidHatches += te.cell(i) == TileEntityFactorySC.C_FLUID_HATCH ? 1 : 0;
        }
        for (int i = 0; i < 18; i++) {
            part(i == 5 || i == 12 ? BlockFactorySC.VENT : BlockFactorySC.CASING, BOX_X + i * 16, BOX_Y);
            part(BlockFactorySC.CASING, BOX_X + i * 16, BOX_Y + 72);
        }
        for (int side = 0; side < 2; side++) {
            int x = BOX_X + side * 272;
            part(side == 0 && fluidHatches > 0 ? BlockFactorySC.FLUID_HATCH : BlockFactorySC.CASING, x, BOX_Y + 16);
            part(BlockFactorySC.CASING, x, BOX_Y + 32);
            part(BlockFactorySC.CASING, x, BOX_Y + 40);
            part(itemHatches > 0 ? BlockFactorySC.ITEM_HATCH : BlockFactorySC.CASING, x, BOX_Y + 56);
        }
        rect(IN_X, IN_Y, IN_W, IN_H, 0xFF121A22);
        for (int i = 0; i < IN_W; i += 16) {
            rect(IN_X + i, IN_Y, 1, IN_H, 0xFF1A2530);
        }
        for (int j = 0; j < IN_H; j += 14) {
            rect(IN_X, IN_Y + j, IN_W, 1, 0xFF1A2530);
        }
        boolean lit = te.formed() && te.status() != TileEntityFactorySC.S_NO_ENERGY;
        for (int l = 0; l < 4; l++) {                                       // the lamps
            int lx = IN_X + 26 + l * STEP;
            rect(lx, IN_Y, 12, 1, lit ? 0xFFFFF0C0 : 0xFF3A4048);
            for (int q = 0; lit && q < 9; q++) {
                rect(lx - q, IN_Y + 1 + q, 12 + 2 * q, 1, (34 - q * 3) << 24 | 0xFFF0C4);
            }
        }
        boolean water = te.washWater();
        if (fluidHatches > 0 && box.stageCount[TileEntityFactorySC.ST_WASH] > 0) {
            rect(IN_X, IN_Y + 6, 92, 3, 0xFF5A606A);                        // the water pipe to the washer
            rect(IN_X + 89, IN_Y + 6, 3, 16, 0xFF5A606A);
            for (int k = 0; water && k < 88; k += 8) {
                rect(IN_X + (k + belt / 2) % 88, IN_Y + 7, 3, 1, 0xFF7AB8FF);
            }
            rect(IN_X + 90, IN_Y + 8, 1, 14, water ? 0xFF3C82E6 : 0xFF2A3440);
            hover(IN_X, IN_Y + 4, 92, 7, waterText());
        }
        rect(IN_X, BELT_Y - 1, IN_W, 5, 0xFF12181E);
        rect(IN_X, BELT_Y - 1, IN_W, 1, 0xFF6A707A);
        for (int k = 0; k < IN_W; k += 8) {
            rect(IN_X + (k + belt / 2) % (IN_W - 1), BELT_Y + 1, 2, 2, 0xFF3A4654);
        }
        items();
        for (int s = 0; s < STAGES; s++) {
            machine(s, water, mx, my);
        }
        info(water);
        right(Lang.tr(K + "perf", box.perMinute), BOX_Y + 89, GuiHoloSC.VALUE);
        left();
        right(Lang.tr(K + "bonus.short", Math.round(TileEntityFactorySC.BONUS * 100)), SY + 104, GuiHoloSC.OK);
    }

    private void left() {
        if (box.secondsLeft >= 0) {
            gui.fit(Lang.tr(K + "left") + " " + GuiFactorySC.duration(box.secondsLeft), 138, SY + 104, 98, GuiHoloSC.LABEL);
        }
    }

    /** What lies on the belt: every stretch carries what the next machine takes, behind the machines and inside the walls. */
    private void items() {
        boolean running = te.status() == TileEntityFactorySC.S_WORKING;
        if (!running && box.inWork == 0) {
            return;
        }
        ItemStack[] on = flow();
        if (!moving()) {
            scissor(IN_X, IN_Y, IN_W, IN_H);
        }
        float shift = (belt + (running ? partial : 0F)) * 0.5F % ITEM_GAP;
        for (int k = -1; k * ITEM_GAP < IN_W; k++) {
            float px = k * ITEM_GAP + shift;
            int at = 0;
            while (at < STAGES && px + 6 > M_X - IN_X + M / 2 + at * STEP) {
                at++;
            }
            if (on[at] != null) {
                small(on[at], IN_X + px, BELT_Y - 13);
            }
        }
        if (!moving()) {
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
        }
    }

    private void small(ItemStack s, float x, int y) {
        GL11.glPushMatrix();
        GL11.glTranslatef(x, y, 0F);
        GL11.glScalef(0.75F, 0.75F, 1F);
        gui.item(s, 0, 0);
        GL11.glPopMatrix();
    }

    /** What goes into each stage, and [STAGES] - what comes out of the last. */
    private ItemStack[] flow() {
        ItemStack[] f = new ItemStack[STAGES + 1];
        for (int i = 0; i < TileEntityFactorySC.IN_SLOTS && f[0] == null; i++) {
            ItemStack s = te.getStackInSlot(i);
            f[0] = TileEntityFactorySC.hasOrePrefix(s, "ore") ? s : null;
        }
        for (int s = 0; s < STAGES; s++) {
            f[s] = box.stageJob[s] != null ? box.stageJob[s] : f[s];
            ItemStack r = box.stageCount[s] > 0 ? result(s, f[s]) : null;
            f[s + 1] = r != null ? r : f[s];
        }
        return f;
    }

    private ItemStack result(int s, ItemStack in) {
        if (in == null) {
            return null;
        }
        if (lastIn[s] == null || !lastIn[s].isItemEqual(in)) {
            lastIn[s] = in.copy();
            lastOut[s] = te.resultOf(s, in);
        }
        return lastOut[s];
    }

    private void machine(int s, boolean water, int mx, int my) {
        int x = M_X + s * STEP, n = box.stageCount[s];
        boolean run = running(s), dry = s == TileEntityFactorySC.ST_WASH && n > 0 && !water && !run, slow = s == box.slowStage;
        boolean over = in(mx - gui.left(), my - gui.top(), x - 14, M_Y - 1, 60, M + 18);
        int y = M_Y + (s == TileEntityFactorySC.ST_CRUSH && run && clock / 2 % 2 == 0 ? 1 : 0);
        if (n == 0) {
            rect(x, M_Y, M, M, 0xFF0E161E);
            dashes(x, M_Y, M, M);
        } else {
            rect(x - 1, y - 1, M + 2, M + 2, over ? 0xFFFFFFFF : slow || dry ? 0xFFFFB040 : 0xFF0A0E14);
            face(type(s), x, y, M);
        }
        float t = clock + partial;
        for (int i = 0; run && i < 7; i++) {                                // chips, spray, the spin, sparks
            if (s == TileEntityFactorySC.ST_CRUSH) {
                rect(x + 6 + i * 9 % 21, M_Y + 30 + (int) ((t * 0.7F + i * 2.3F) % 5), 1, 1, 0xFFD8C8A8);
            } else if (s == TileEntityFactorySC.ST_WASH) {
                rect(x + 3 + i * 11 % 27, M_Y - 1 - (int) ((t * 0.5F + i * 3) % 9), 1, 2, 0xFF7AB8FF);
            } else if (s == TileEntityFactorySC.ST_SPIN) {
                double a = t * 0.46 + i * 0.9;
                rect(x + 16 + (int) (19 * Math.cos(a)), M_Y + 15 + (int) (6 * Math.sin(a)), 2, 1, 0xFF6EE6FF);
            } else {
                rect(x + 5 + i * 4, M_Y - 2 - (int) ((t * 0.7F + i * 4) % 10), 1, 2, 0xC0FFA040);
            }
        }
        int px = x - 14, py = BOX_Y + 73;                                   // the name plate on the floor casings
        rect(px, py, 60, 15, n == 0 ? 0xFF2A3440 : over ? GuiHoloSC.CYAN : GuiHoloSC.CYAN_MID);
        rect(px + 1, py + 1, 58, 13, 0xFF0A121C);
        String name = dry ? Lang.tr(K + "st.nowater") : n == 0 ? Lang.tr(K + "nomachine")
                : Lang.tr(K + "stage." + KEYS[s]) + (n > 1 ? " x" + n : "");
        gui.fitC(name, px + 2, py + 1, 56, n == 0 ? GuiHoloSC.IDLE : slow || dry ? GuiHoloSC.WARN : GuiHoloSC.VALUE);
        GuiHoloSC.bar(px + 5, py + 11, 50, 2, progress(s), 12, slow ? 0xFFFFB040 : GuiHoloSC.CYAN);
        List<String> tip = new ArrayList<String>();
        tip.add(Lang.tr(K + "stage." + KEYS[s] + ".full") + ": " + n);
        tip.add(n == 0 ? Lang.tr(K + "skip." + KEYS[s]) : Lang.tr(K + "busy", box.stageBusy[s], n));
        if (box.stageJob[s] != null) {
            tip.add(Lang.tr(K + "now", box.stageJob[s].getDisplayName(), box.stageProgress[s]));
        }
        if (slow) {
            tip.add(Lang.tr(K + "slow.help"));
        }
        tip.add("§8" + Lang.tr(K + "look"));
        TextFitSC.hover(gui.left() + px, gui.top() + M_Y - 1, 60, M + 18, tip);
    }

    /** One line: what stops or slows the plant, else its state. */
    private void info(boolean water) {
        int st = te.status(), slow = box.slowStage, col = GuiHoloSC.WARN;
        String text;
        if (st == TileEntityFactorySC.S_UNFORMED) {
            text = Lang.tr(K + "info.unformed");
            col = GuiHoloSC.BAD;
        } else if (st == TileEntityFactorySC.S_NO_ENERGY) {
            text = Lang.tr(K + "info.noenergy");
        } else if (st == TileEntityFactorySC.S_OUT_FULL) {
            text = Lang.tr(K + "info.outfull");
        } else if (box.stageCount[TileEntityFactorySC.ST_WASH] > 0 && !water && st == TileEntityFactorySC.S_WORKING) {
            text = Lang.tr(K + "info.nowater");
        } else if (slow >= 0 && slow < STAGES) {
            text = Lang.tr(K + "slow", Lang.tr(K + "stage." + KEYS[slow]), box.stageWait[slow]);
        } else {
            text = gui.statusText();
            col = gui.statusColour();
        }
        gui.fit(text, BOX_X, BOX_Y + 90, 210, col);
    }

    // ------------------------------------------------------------------ one machine

    private void closeUp() {
        for (int s = 0; s < STAGES; s++) {
            int x = TILE_X + s * TILE_STEP;
            boolean on = s == open, has = box.stageCount[s] > 0;
            rect(x, TILE_Y, TILE_W, TILE_H, on ? GuiHoloSC.CYAN : has ? GuiHoloSC.CYAN_DIM : 0xFF2A3440);
            rect(x + 1, TILE_Y + 1, TILE_W - 2, TILE_H - 2, on ? 0xFF14506E : 0xFF0A121C);
            face(type(s), x + 3, TILE_Y + 3, 16);
            if (!has) {
                rect(x + 3, TILE_Y + 3, 16, 16, 0xA00A121C);
            }
            gui.fit(Lang.tr(K + "stage." + KEYS[s]), x + 22, TILE_Y + 4, 42, has ? GuiHoloSC.VALUE : GuiHoloSC.IDLE);
            GuiHoloSC.bar(x + 23, TILE_Y + 15, 39, 3, progress(s), 9, s == box.slowStage ? 0xFFFFB040 : GuiHoloSC.CYAN);
            for (int k = 0; s < STAGES - 1 && k < 4; k++) {
                rect(x + TILE_W + 2 + k, TILE_Y + 7 + k, 1, 8 - 2 * k, belt / 5 % 4 == s ? GuiHoloSC.CYAN : GuiHoloSC.CYAN_DIM);
            }
        }
        int s = open, n = box.stageCount[s], wx = 16, wy = SY + 31;
        boolean run = running(s), slow = s == box.slowStage, dry = s == TileEntityFactorySC.ST_WASH && n > 0 && !te.washWater();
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
        } else if (s == TileEntityFactorySC.ST_CRUSH) {
            GuiSceneSC.crusher(x, y, w, h, t, run, p);
        } else if (s == TileEntityFactorySC.ST_WASH) {
            GuiSceneSC.washer(x, y, w, h, t, run, te.inTank().getFluidAmount() / (float) te.tankCapacity());
        } else if (s == TileEntityFactorySC.ST_SPIN) {
            GuiSceneSC.centrifuge(x, y, w, h, t, run, p, 0xFFB8A898);
        } else if (type(s) == MachineType.INDUCTION_FURNACE) {
            GuiFurnaceSceneSC.crucibles(x, y, w, h, t, run ? 0.8F : 0.1F, new boolean[]{box.stageBusy[s] > 0, box.stageBusy[s] > 1});
        } else {
            GuiFurnaceSceneSC.chamber(x, y, w, h, t, run);
        }
        rect(x, y + h, w, 16, 0xFF0A1218);
        rect(x + 24, y + h + 7, 98, 1, GuiHoloSC.CYAN_DIM);
        if (box.stageJob[s] != null) {
            ItemStack out = result(s, box.stageJob[s]);
            out = out == null ? box.stageJob[s] : out;
            rect(x + 24, y + h + 6, (int) (98 * p), 3, GuiHoloSC.CYAN);
            small(box.stageJob[s], x + 5, y + h + 2);
            small(out, x + 129, y + h + 2);
            hover(x + 4, y + h + 1, 14, 14, box.stageJob[s].getDisplayName());
            hover(x + 128, y + h + 1, 14, 14, out.getDisplayName());
        }
        int lx = 184, lw = RIGHT - lx;
        gui.fit(Lang.tr(K + "stage." + KEYS[s] + ".full") + ": " + n + (n > 0 ? ", " + Lang.tr(K + "busy.short", box.stageBusy[s]) : ""),
                lx, SY + 32, lw, run ? GuiHoloSC.OK : GuiHoloSC.LABEL);
        int ly = lines(box.stageJob[s] != null ? Lang.tr(K + "now.short", box.stageJob[s].getDisplayName()) : Lang.tr(K + "idle"),
                lx, SY + 43, lw, SY + 52, GuiHoloSC.VALUE) + 1;
        gui.fit(Lang.tr(K + "queue", box.stageWait[s]), lx, ly, lw, slow ? GuiHoloSC.WARN : GuiHoloSC.LABEL);
        gui.fit(own(s), lx, ly + 10, lw, GuiHoloSC.LABEL);
        String advice = n == 0 ? Lang.tr(K + "skip." + KEYS[s]) : dry ? Lang.tr(K + "info.nowater") : slow ? Lang.tr(K + "slow.short")
                : run ? Lang.tr(K + "keepsup") : "";
        lines(advice, lx, ly + 20, lw, SY + 94, n == 0 || dry || slow ? GuiHoloSC.WARN : GuiHoloSC.OK);
        left();
        right(Lang.tr(K + "perf", box.perMinute), SY + 104, GuiHoloSC.VALUE);
    }

    /** A wrapped text, its last line no lower than `last`. @return the y under it */
    private int lines(String text, int x, int y, int w, int last, int colour) {
        for (Object o : Minecraft.getMinecraft().fontRenderer.listFormattedStringToWidth(text, w)) {
            if (y <= last) {
                gui.fit((String) o, x, y, w, colour);
                y += 9;
            }
        }
        return y;
    }

    /** The line of this stage alone: the speed, the water, the by-products, what comes out. */
    private String own(int s) {
        if (s == TileEntityFactorySC.ST_WASH) {
            return waterText();
        }
        if (s == TileEntityFactorySC.ST_SPIN) {
            return Lang.tr(K + "byproducts", GuiFactorySC.num(box.byproducts));
        }
        if (s == TileEntityFactorySC.ST_SMELT) {
            return Lang.tr(te.toIngots() ? K + "out.ingots" : K + "out.dust");
        }
        return Lang.tr(K + "speed", String.format(java.util.Locale.ROOT, "%.1f", Math.pow(1 / 0.7, te.upgradeCount(UpgradeType.OVERCLOCKER))));
    }

    private String waterText() {
        FluidStack f = te.inTank().getFluid();
        return Lang.tr(K + "water", GuiFactorySC.num(f == null ? 0 : f.amount), GuiFactorySC.num(te.tankCapacity()));
    }

    // ------------------------------------------------------------------ pieces

    private boolean running(int s) {
        return box.stageBusy[s] > 0 && te.status() == TileEntityFactorySC.S_WORKING;
    }

    private float progress(int s) {
        return box.stageJob[s] == null ? 0F : box.stageProgress[s] / 100F;
    }

    /** The stage's machine; the furnace's - an induction one when there is no electric one. */
    private MachineType type(int s) {
        if (s == TileEntityFactorySC.ST_CRUSH) {
            return MachineType.CRUSHER;
        }
        if (s == TileEntityFactorySC.ST_WASH) {
            return MachineType.ORE_WASHER;
        }
        if (s == TileEntityFactorySC.ST_SPIN) {
            return MachineType.CENTRIFUGE;
        }
        boolean induction = false;
        for (int i = 0; i < TileEntityFactorySC.CELLS; i++) {
            if (te.cell(i) == TileEntityFactorySC.C_FURNACE) {
                return MachineType.ELECTRIC_FURNACE;
            }
            induction |= te.cell(i) == TileEntityFactorySC.C_INDUCTION;
        }
        return induction ? MachineType.INDUCTION_FURNACE : MachineType.ELECTRIC_FURNACE;
    }

    private void part(int meta, int x, int y) {
        icon(ModBlocks.factory.getIcon(2, meta), x, y, 16);
    }

    private void face(MachineType t, int x, int y, int size) {
        icon(BlockMachineSC.blockFor(t).getIcon(3, BlockMachineSC.metaFor(t)), x, y, size);
    }

    private void icon(IIcon i, int x, int y, int size) {
        if (i != null) {
            Minecraft.getMinecraft().getTextureManager().bindTexture(TextureMap.locationBlocksTexture);
            GL11.glColor4f(1F, 1F, 1F, 1F);
            gui.drawTexturedModelRectFromIcon(x, y, i, size, size);
        }
    }

    private static void dashes(int x, int y, int w, int h) {
        for (int k = 0; k < w; k += 6) {
            rect(x + k, y, Math.min(3, w - k), 1, 0xFF2A4456);
            rect(x + k, y + h - 1, Math.min(3, w - k), 1, 0xFF2A4456);
        }
        for (int k = 0; k < h; k += 6) {
            rect(x, y + k, 1, Math.min(3, h - k), 0xFF2A4456);
            rect(x + w - 1, y + k, 1, Math.min(3, h - k), 0xFF2A4456);
        }
    }

    private void right(String s, int y, int colour) {
        int w = Math.min(70, Minecraft.getMinecraft().fontRenderer.getStringWidth(s));
        gui.fit(s, RIGHT - w, y, w, colour);
    }

    private void hover(int x, int y, int w, int h, String s) {
        TextFitSC.hover(gui.left() + x, gui.top() + y, w, h, s);
    }

    /** Only (x, y, w, h) of the window is drawn until GL_SCISSOR_TEST goes off. */
    private void scissor(int x, int y, int w, int h) {
        Minecraft mc = Minecraft.getMinecraft();
        int k = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight).getScaleFactor();
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor((gui.left() + x) * k, mc.displayHeight - (gui.top() + y + h) * k, w * k, h * k);
    }

    private static void rect(int x, int y, int w, int h, int c) {
        GuiFactorySC.rect(x, y, w, h, c);
    }
}
