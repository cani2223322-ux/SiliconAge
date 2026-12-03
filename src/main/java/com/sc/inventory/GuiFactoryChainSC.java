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
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;

/**
 * The plant's «Цепочка» tab (GuiFactorySC): the plant cut open - the casings, the hatches, the water pipe, the belt with what is being
 * processed and a machine for every stage; a click on a machine zooms to it (its own screen's scene, the queue, advice), «Весь завод» goes
 * back (GuiFactoryViewSC).
 */
final class GuiFactoryChainSC extends GuiFactoryViewSC {

    private static final int BOX_X = 16, BOX_Y = SY + 3, IN_X = BOX_X + 16, IN_Y = BOX_Y + 16, IN_W = 256, IN_H = 56, BELT_Y = BOX_Y + 68;
    private static final int STEP = 64, M_X = IN_X + 16, M_Y = BELT_Y - 34, M = 32;
    private static final int ITEM_GAP = 41;
    private static final int STAGES = TileEntityFactorySC.STAGES;
    private static final String[] KEYS = GuiFactorySC.STAGE_KEYS;
    private static final int[] ROW = {0, 1, 2, 3};

    /** What lies before each stage and [STAGES] - after the last. */
    private final ItemStack[] flow = new ItemStack[STAGES + 1];

    GuiFactoryChainSC(GuiFactorySC gui, ContainerFactorySC box, TileEntityFactorySC te) {
        super(gui, box, te);
    }

    @Override
    int[] row() {
        return ROW;
    }

    @Override
    int[] centre(int s) {
        return new int[]{M_X + s * STEP + M / 2, M_Y + M / 2};
    }

    @Override
    String name(int s) {
        return Lang.tr(K + "stage." + KEYS[s]);
    }

    @Override
    String names(int s) {
        return Lang.tr(K + "stage." + KEYS[s] + ".full");
    }

    @Override
    boolean slow(int s) {
        return s == box.slowStage;
    }

    @Override
    void scene(int s, int x, int y, int w, int h, float t, boolean run, float p) {
        if (s == TileEntityFactorySC.ST_CRUSH) {
            GuiSceneSC.crusher(x, y, w, h, t, run, p);
        } else if (s == TileEntityFactorySC.ST_WASH) {
            GuiSceneSC.washer(x, y, w, h, t, run, te.inTank().getFluidAmount() / (float) te.tankCapacity());
        } else if (s == TileEntityFactorySC.ST_SPIN) {
            GuiSceneSC.centrifuge(x, y, w, h, t, run, p, 0xFFB8A898);
        } else {
            furnace(s, x, y, w, h, t, run);
        }
    }

    @Override
    String advice(int s, int n, boolean dry, boolean slow, boolean run) {
        return s > te.last() ? past() : n == 0 ? Lang.tr(K + "skip." + KEYS[s]) : dry ? Lang.tr(K + "info.nowater") : slow ? Lang.tr(K + "slow.short")
                : run ? Lang.tr(K + "keepsup") : "";
    }

    @Override
    boolean adviceWarns(int s, int n) {
        return s > te.last() || n == 0;
    }

    @Override
    void corner() {
        left(152, 78);
        right(Lang.tr(K + "perf", box.perMinute), SY + 104, GuiHoloSC.VALUE);
    }

    /** The ore's way: what is worked on (or waits first in the inputs) and what every machine makes of it. */
    @Override
    void follow() {
        flow[0] = null;
        for (int i = 0; i < TileEntityFactorySC.IN_SLOTS && flow[0] == null && box.stageJob[0] == null; i++) {
            ItemStack s = te.getStackInSlot(i);
            flow[0] = TileEntityFactorySC.hasOrePrefix(s, "ore") ? s : null;
        }
        for (int s = 0; s < STAGES; s++) {
            flow[s] = box.stageJob[s] != null ? box.stageJob[s] : flow[s];
            made[s] = flow[s] != null && box.stageCount[s] > 0 ? te.resultOf(s, flow[s]) : null;
            flow[s + 1] = made[s] != null ? made[s] : flow[s];
        }
    }

    /** On the machine or its name plate in the whole picture. */
    @Override
    boolean over(int s, int x, int y) {
        return GuiGaugeSC.isOver(M_X + s * STEP - 14, M_Y - 1, 60, M + 18, x, y);
    }

    // ------------------------------------------------------------------ the whole plant

    @Override
    void picture(int mx, int my) {
        boolean itemHatch = te.count(TileEntityFactorySC.C_ITEM_HATCH) > 0, fluidHatch = te.count(TileEntityFactorySC.C_FLUID_HATCH) > 0,
                socket = te.count(TileEntityFactorySC.C_SOCKET) > 0;
        for (int i = 0; i < 18; i++) {
            part(i == 5 || i == 12 ? BlockFactorySC.VENT : BlockFactorySC.CASING, BOX_X + i * 16, BOX_Y);
            part(BlockFactorySC.CASING, BOX_X + i * 16, BOX_Y + 72);
        }
        for (int side = 0; side < 2; side++) {
            int x = BOX_X + side * 272;
            part(side == 0 && fluidHatch ? BlockFactorySC.FLUID_HATCH : side == 1 && socket ? BlockFactorySC.SOCKET : BlockFactorySC.CASING, x, BOX_Y + 16);
            part(BlockFactorySC.CASING, x, BOX_Y + 32);
            part(BlockFactorySC.CASING, x, BOX_Y + 40);
            part(itemHatch ? BlockFactorySC.ITEM_HATCH : BlockFactorySC.CASING, x, BOX_Y + 56);
        }
        rect(IN_X, IN_Y, IN_W, IN_H, 0xFF121A22);
        for (int i = 0; i < IN_W; i += 16) {
            rect(IN_X + i, IN_Y, 1, IN_H, 0xFF1A2530);
        }
        for (int j = 0; j < IN_H; j += 14) {
            rect(IN_X, IN_Y + j, IN_W, 1, 0xFF1A2530);
        }
        boolean lit = te.formed() && !te.off() && te.status() != TileEntityFactorySC.S_NO_ENERGY;
        for (int l = 0; l < 4; l++) {                                       // the lamps
            int lx = IN_X + 26 + l * STEP;
            rect(lx, IN_Y, 12, 1, lit ? 0xFFFFF0C0 : 0xFF3A4048);
            for (int q = 0; lit && q < 9; q++) {
                rect(lx - q, IN_Y + 1 + q, 12 + 2 * q, 1, (34 - q * 3) << 24 | 0xFFF0C4);
            }
        }
        boolean water = te.washWater();
        if (fluidHatch && box.stageCount[TileEntityFactorySC.ST_WASH] > 0) {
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
            machine(s, over(s, mx - gui.left(), my - gui.top()));
        }
        info();
        right(Lang.tr(K + "perf", box.perMinute), BOX_Y + 89, GuiHoloSC.VALUE);
        left(138, 98);
        right(Lang.tr(K + "bonus.short", Math.round(TileEntityFactorySC.BONUS * 100)), SY + 104, GuiHoloSC.OK);
    }

    /** What lies on the belt: every stretch carries what the next machine takes, behind the machines and inside the walls. */
    private void items() {
        boolean running = te.status() == TileEntityFactorySC.S_WORKING;
        if (!running && box.inWork == 0) {
            return;
        }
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
            if (flow[at] != null) {
                small(flow[at], IN_X + px, BELT_Y - 13);
            }
        }
        if (!moving()) {
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
        }
    }

    private void machine(int s, boolean over) {
        int x = M_X + s * STEP, n = box.stageCount[s];
        boolean run = running(s), dry = dry(s), slow = s == box.slowStage;
        int y = M_Y + (s == TileEntityFactorySC.ST_CRUSH && run && clock / 2 % 2 == 0 ? 1 : 0);
        boolean idle = n == 0 || s > te.last();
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
        rect(px, py, 60, 15, idle ? 0xFF2A3440 : over ? GuiHoloSC.CYAN : GuiHoloSC.CYAN_MID);
        rect(px + 1, py + 1, 58, 13, 0xFF0A121C);
        String name = dry ? Lang.tr(K + "st.nowater") : n == 0 ? Lang.tr(K + "nomachine")
                : Lang.tr(K + "stage." + KEYS[s]) + (n > 1 ? " x" + n : "");
        gui.fitC(name, px + 2, py + 1, 56, idle ? GuiHoloSC.IDLE : slow || dry ? GuiHoloSC.WARN : GuiHoloSC.VALUE);
        GuiHoloSC.bar(px + 5, py + 11, 50, 2, progress(s), 12, slow ? 0xFFFFB040 : GuiHoloSC.CYAN);
        if (over) {
            tip(s, n, slow);
        }
    }

    private void tip(int s, int n, boolean slow) {
        List<String> tip = new ArrayList<String>();
        tip.add(Lang.tr(K + "stage." + KEYS[s] + ".full") + ": " + n);
        tip.add(s > te.last() ? past() : n == 0 ? Lang.tr(K + "skip." + KEYS[s]) : Lang.tr(K + "busy", box.stageBusy[s], n));
        if (box.stageJob[s] != null) {
            tip.add(Lang.tr(K + "now", box.stageJob[s].getDisplayName(), box.stageProgress[s]));
        }
        if (slow) {
            tip.add(Lang.tr(K + "slow.help"));
        }
        tip.add("§8" + Lang.tr(K + "look"));
        TextFitSC.hover(gui.left() + M_X + s * STEP - 14, gui.top() + M_Y - 1, 60, M + 18, tip);
    }

    /** Why the ore doesn't get to this machine. */
    private String past() {
        return Lang.tr(K + "past", Lang.tr(K + "last." + KEYS[te.last()]));
    }

    /** One line: what stops or slows the plant, else its state. */
    private void info() {
        int st = te.status(), slow = box.slowStage, col = GuiHoloSC.WARN;
        String text;
        if (st == TileEntityFactorySC.S_UNFORMED) {
            text = Lang.tr(K + "info.unformed");
            col = GuiHoloSC.BAD;
        } else if (st == TileEntityFactorySC.S_OFF) {
            text = gui.statusText();
        } else if (st == TileEntityFactorySC.S_NO_ENERGY) {
            text = Lang.tr(K + (te.count(TileEntityFactorySC.C_SOCKET) > 0 ? "info.noenergy" : "info.nosocket"));
        } else if (st == TileEntityFactorySC.S_OUT_FULL) {
            text = Lang.tr(K + "info.outfull");
        } else if (dry(TileEntityFactorySC.ST_WASH) && st == TileEntityFactorySC.S_WORKING) {
            text = Lang.tr(K + "info.nowater");
        } else if (slow >= 0) {
            text = Lang.tr(K + "slow", Lang.tr(K + "stage." + KEYS[slow]), box.stageWait[slow]);
        } else {
            text = gui.statusText();
            col = gui.statusColour();
        }
        gui.fit(text, BOX_X, BOX_Y + 90, 210, col);
    }

    /** The line of this stage alone: the speed, the water, the by-products, what comes out. */
    @Override
    String own(int s) {
        if (s == TileEntityFactorySC.ST_WASH) {
            return waterText();
        }
        if (s == TileEntityFactorySC.ST_SPIN) {
            return Lang.tr(K + "byproducts", GuiFactorySC.num(box.byproducts));
        }
        if (s == TileEntityFactorySC.ST_SMELT) {
            return Lang.tr(K + "last." + KEYS[te.last()]);
        }
        return Lang.tr(K + "speed", GuiFactorySC.speed(te.upgradeCount(UpgradeType.OVERCLOCKER)));
    }

    /** A washer standing without water. */
    @Override
    boolean dry(int s) {
        return s == TileEntityFactorySC.ST_WASH && s <= te.last() && box.stageCount[s] > 0 && !te.washWater() && !running(s);
    }

    /** The stage's machine; the furnace's - an induction one when there is no electric one. */
    @Override
    MachineType type(int s) {
        if (s == TileEntityFactorySC.ST_CRUSH) {
            return MachineType.CRUSHER;
        }
        if (s == TileEntityFactorySC.ST_WASH) {
            return MachineType.ORE_WASHER;
        }
        if (s == TileEntityFactorySC.ST_SPIN) {
            return MachineType.CENTRIFUGE;
        }
        return furnaceType();
    }
}
