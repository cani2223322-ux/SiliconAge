package com.sc.inventory;

import java.util.ArrayList;
import java.util.List;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import com.sc.block.BlockFactorySC;
import com.sc.block.BlockMachineSC;
import com.sc.client.FactoryHighlightSC;
import com.sc.energy.Tier;
import com.sc.init.ModBlocks;
import com.sc.machine.MachineType;
import com.sc.manual.Lang;
import com.sc.tileentity.TileEntityFactorySC;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

/**
 * The Ore Processing Plant controller's screen (2026-12-03): a wide steel window in the machines' style, four tabs - «Цепочка» (the
 * inputs, the chain of machines with their state and progress, water, by-products, the throughput, «До слитков / До пыли», the plant's
 * bonus), «Склад» (the inputs and outputs, what is in work, the counters, «Выгрузить всё в люки», «Сортировать», the filter slots),
 * «Люки» (the two tanks, the hatches with their mode and «Показать»), «Постройка» (the box layer by layer, the wrong blocks red, the
 * checklist, «Подсветить в мире»). The energy gauge stands right of the screen on every tab.
 */
public class GuiFactorySC extends GuiContainer {

    private static final int W = ContainerFactorySC.W, H = ContainerFactorySC.H;
    private static final int SX = ContainerFactorySC.SCREEN_X, SY = ContainerFactorySC.SCREEN_Y, SW = ContainerFactorySC.SCREEN_W,
            SH = ContainerFactorySC.SCREEN_H, SR = SX + SW - 4;
    private static final int TAB_Y = 19, TAB_H = 17, TAB_W = 74;
    private static final int GAUGE_X = 318, GAUGE_Y = SY, GAUGE_W = 34, GAUGE_H = 100;
    private static final int MID_X = 76, MID_W = ContainerFactorySC.OUT_X - 6 - MID_X;
    private static final int CARD_W = 34, CARD_GAP = (MID_W - 4 * CARD_W) / 3, CARD_Y = 46, CARD_H = 52;
    private static final int ROW_Y = 58, ROW_H = 12, ROWS = 6;
    private static final int GRID_X = 16, GRID_Y = 58, CELL = 18;

    private static final int B_TAB = 0, B_MODE = 10, B_UNLOAD = 11, B_SORT = 12, B_LIGHT = 13, B_LAYER = 14, B_ROW = 20;
    private static final int PANEL = 0xFFB9C1CC, TITLE_BAR = 0xFF2E3642;
    private static final MachineType[] STAGE_ICON = {MachineType.CRUSHER, MachineType.ORE_WASHER, MachineType.CENTRIFUGE,
            MachineType.ELECTRIC_FURNACE};

    private final ContainerFactorySC box;
    private final TileEntityFactorySC te;
    private int layer = 1;
    private final List<GuiButton> chainButtons = new ArrayList<GuiButton>(), storeButtons = new ArrayList<GuiButton>(),
            hatchButtons = new ArrayList<GuiButton>(), buildButtons = new ArrayList<GuiButton>();
    private TextFitSC.Tab[] tabs;
    private GuiButton modeButton;

    public GuiFactorySC(InventoryPlayer inv, TileEntityFactorySC te) {
        super(new ContainerFactorySC(inv, te));
        this.box = (ContainerFactorySC) inventorySlots;
        this.te = te;
        xSize = W;
        ySize = H;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void initGui() {
        super.initGui();
        buttonList.clear();
        chainButtons.clear();
        storeButtons.clear();
        hatchButtons.clear();
        buildButtons.clear();
        int x = guiLeft, y = guiTop;
        ItemStack[] icons = {BlockMachineSC.stackOf(MachineType.CRUSHER, 1), new ItemStack(net.minecraft.init.Blocks.chest),
                new ItemStack(ModBlocks.factory, 1, BlockFactorySC.ITEM_HATCH), new ItemStack(ModBlocks.factory, 1, BlockFactorySC.CASING)};
        String[] names = {"chain", "store", "hatches", "build"};
        tabs = new TextFitSC.Tab[ContainerFactorySC.TABS];
        for (int i = 0; i < tabs.length; i++) {
            String n = Lang.tr("sc.gui.factory.tab." + names[i]);
            tabs[i] = new TextFitSC.Tab(B_TAB + i, x + 8 + i * (TAB_W + 2), y + TAB_Y, TAB_W, TAB_H, icons[i], n, n);
            buttonList.add(tabs[i]);
        }
        modeButton = add(chainButtons, new TextFitSC.Button(B_MODE, x + 14, y + SY + SH - 19, 116, 14, ""));
        add(storeButtons, new TextFitSC.Button(B_UNLOAD, x + MID_X, y + 84, MID_W, 14, Lang.tr("sc.gui.factory.unload")));
        add(storeButtons, new TextFitSC.Button(B_SORT, x + MID_X, y + 100, MID_W, 14, Lang.tr("sc.gui.factory.sort")));
        String[] modes = {Lang.tr("sc.gui.factory.mode.auto"), Lang.tr("sc.gui.factory.mode.in"), Lang.tr("sc.gui.factory.mode.out")};
        for (int r = 0; r < ROWS; r++) {
            int ry = y + ROW_Y + r * ROW_H;
            for (int m = 0; m < 3; m++) {
                add(hatchButtons, new TextFitSC.Button(B_ROW + r * 4 + m, x + 196 + m * 28, ry, 27, 11, modes[m]));
            }
            add(hatchButtons, new TextFitSC.Button(B_ROW + r * 4 + 3, x + 281, ry, SR - 281, 11, Lang.tr("sc.gui.factory.show")));
        }
        for (int l = 0; l < 3; l++) {
            add(buildButtons, new TextFitSC.Button(B_LAYER + l, x + GRID_X + l * 20, y + SY + 6, 18, 12, String.valueOf(l + 1)));
        }
        add(buildButtons, new TextFitSC.Button(B_LIGHT, x + 118, y + SY + SH - 18, SR - 118, 14, Lang.tr("sc.gui.factory.light")));
        refreshButtons();
    }

    @SuppressWarnings("unchecked")
    private GuiButton add(List<GuiButton> group, GuiButton b) {
        group.add(b);
        buttonList.add(b);
        return b;
    }

    private void refreshButtons() {
        int tab = box.tab();
        for (int i = 0; i < tabs.length; i++) {
            tabs[i].enabled = i != tab;
        }
        show(chainButtons, tab == ContainerFactorySC.TAB_CHAIN);
        show(storeButtons, tab == ContainerFactorySC.TAB_STORE);
        show(buildButtons, tab == ContainerFactorySC.TAB_BUILD);
        int shown = Math.min(box.hatchCount, ROWS);
        for (GuiButton b : hatchButtons) {
            int r = (b.id - B_ROW) / 4, m = (b.id - B_ROW) % 4;
            b.visible = tab == ContainerFactorySC.TAB_HATCHES && r < shown;
            b.enabled = m == 3 || box.hatches[r][4] != m;
        }
        modeButton.displayString = Lang.tr(te.toIngots() ? "sc.gui.factory.toIngots" : "sc.gui.factory.toDust");
        for (GuiButton b : buildButtons) {
            if (b.id >= B_LAYER && b.id < B_LAYER + 3) {
                b.enabled = b.id - B_LAYER != layer;
            }
        }
    }

    private static void show(List<GuiButton> group, boolean on) {
        for (GuiButton b : group) {
            b.visible = on;
        }
    }

    @Override
    protected void actionPerformed(GuiButton b) {
        if (b.id >= B_TAB && b.id < B_TAB + ContainerFactorySC.TABS) {
            box.setTab(b.id - B_TAB);
        } else if (b.id == B_MODE) {
            send(ContainerFactorySC.BTN_MODE);
        } else if (b.id == B_UNLOAD) {
            send(ContainerFactorySC.BTN_UNLOAD);
        } else if (b.id == B_SORT) {
            send(ContainerFactorySC.BTN_SORT);
        } else if (b.id >= B_LAYER && b.id < B_LAYER + 3) {
            layer = b.id - B_LAYER;
        } else if (b.id == B_LIGHT) {
            lightProblems();
        } else if (b.id >= B_ROW) {
            int r = (b.id - B_ROW) / 4, m = (b.id - B_ROW) % 4;
            if (m == 3) {
                int[] h = box.hatches[r];
                FactoryHighlightSC.set(new int[][]{{h[0], h[1], h[2]}}, 0xFF40C8FF, 200);
                mc.thePlayer.closeScreen();
            } else {
                send(ContainerFactorySC.BTN_HATCH + r * 3 + m);
            }
        }
        refreshButtons();
    }

    private void send(int id) {
        mc.playerController.sendEnchantPacket(inventorySlots.windowId, id);
    }

    /** «Подсветить в мире»: the wrong blocks red; a formed plant - its hatches and controller blue. Then the screen closes. */
    private void lightProblems() {
        List<int[]> at = new ArrayList<int[]>();
        boolean bad = false;
        for (int b = 0; b < TileEntityFactorySC.SY; b++) {
            for (int c = 0; c < TileEntityFactorySC.SZ; c++) {
                for (int a = 0; a < TileEntityFactorySC.SX; a++) {
                    if ((te.cell(TileEntityFactorySC.cellIndex(a, b, c)) & TileEntityFactorySC.BAD) != 0) {
                        at.add(te.world(a, b, c));
                        bad = true;
                    }
                }
            }
        }
        if (!bad) {
            for (int b = 0; b < TileEntityFactorySC.SY; b++) {
                for (int c = 0; c < TileEntityFactorySC.SZ; c++) {
                    for (int a = 0; a < TileEntityFactorySC.SX; a++) {
                        int code = te.cell(TileEntityFactorySC.cellIndex(a, b, c));
                        if (code == TileEntityFactorySC.C_CONTROLLER || code == TileEntityFactorySC.C_ITEM_HATCH
                                || code == TileEntityFactorySC.C_FLUID_HATCH) {
                            at.add(te.world(a, b, c));
                        }
                    }
                }
            }
        }
        FactoryHighlightSC.set(at.toArray(new int[at.size()][]), bad ? 0xFFFF3030 : 0xFF40C8FF, 200);
        mc.thePlayer.closeScreen();
    }

    // ------------------------------------------------------------------ the background: window, tabs, screen, gauge, pockets

    @Override
    protected void drawGuiContainerBackgroundLayer(float partial, int mx, int my) {
        refreshButtons();
        int x = guiLeft, y = guiTop;
        rect(x, y, W, H, 0xFF1E2024);
        rect(x + 1, y + 1, W - 2, H - 2, PANEL);
        rect(x + 1, y + 1, W - 3, 1, 0xFFECF0F6);
        rect(x + 1, y + 1, 1, H - 3, 0xFFE2E8F0);
        rect(x + 2, y + H - 2, W - 3, 1, 0xFF6E747E);
        rect(x + W - 2, y + 2, 1, H - 3, 0xFF767C86);
        rect(x + 3, y + 3, W - 6, 1, 0xFF6E747E);
        rect(x + 4, y + 4, W - 8, 11, TITLE_BAR);
        rect(x + 4, y + 15, W - 8, 1, 0xFFF0F2F6);
        // the active tab joins the screen
        int t = box.tab();
        rect(x + 8 + t * (TAB_W + 2) - 1, y + TAB_Y - 1, TAB_W + 2, SY - TAB_Y + 2, 0xFF2A3A4C);
        GuiHoloSC.screen(x + SX, y + SY, SW, SH);
        // the gauge
        float level = te.getMaxEnergyStored() <= 0 ? 0F : te.getEnergyStored() / (float) te.getMaxEnergyStored();
        GuiEnergyGaugeSC.draw(x + GAUGE_X, y + GAUGE_Y, GAUGE_W, GAUGE_H, level);
        rect(x + 7, y + 163, W - 14, 1, 0xFF5A606A);
        rect(x + 7, y + 164, W - 14, 1, 0xFFF0F2F6);
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 9; c++) {
                GuiBigSC.pocket(x + ContainerFactorySC.INV_X + c * 18, y + ContainerFactorySC.INV_Y + r * 18);
            }
        }
        for (int c = 0; c < 9; c++) {
            GuiBigSC.pocket(x + ContainerFactorySC.INV_X + c * 18, y + ContainerFactorySC.HOTBAR_Y);
        }
        if (t == ContainerFactorySC.TAB_CHAIN || t == ContainerFactorySC.TAB_STORE) {
            for (int i = 0; i < 9; i++) {
                GuiHoloSC.slot(x + ContainerFactorySC.IN_X + (i % 3) * 18, y + ContainerFactorySC.IN_Y + (i / 3) * 18, false);
            }
            for (int i = 0; i < 12; i++) {
                GuiHoloSC.slot(x + ContainerFactorySC.OUT_X + (i % 4) * 18, y + ContainerFactorySC.OUT_Y + (i / 4) * 18,
                        te.getStackInSlot(TileEntityFactorySC.FIRST_OUT + i) != null);
            }
        }
        if (t == ContainerFactorySC.TAB_CHAIN) {
            chainBack(x, y);
        } else if (t == ContainerFactorySC.TAB_STORE) {
            for (int i = 0; i < 3; i++) {
                GuiHoloSC.slot(x + ContainerFactorySC.FILTER_X + i * 18, y + ContainerFactorySC.FILTER_Y, false);
            }
        } else if (t == ContainerFactorySC.TAB_HATCHES) {
            GuiTankGaugeSC.drawCompact(mc, x + 18, y + SY + 10, 14, 70, te.inTank().getFluid(), TileEntityFactorySC.TANK, false);
            GuiTankGaugeSC.drawCompact(mc, x + 48, y + SY + 10, 14, 70, te.outTank().getFluid(), TileEntityFactorySC.TANK, false);
            for (int r = 0; r < Math.min(box.hatchCount, ROWS); r++) {
                if (r % 2 == 0) {
                    rect(x + 78, y + ROW_Y + r * ROW_H - 1, SR - 78, ROW_H, 0x30486080);
                }
            }
        } else {
            buildBack(x, y);
        }
        GuiHoloSC.glint(x + SX, y + SY, SW, SH);
        GL11.glColor4f(1F, 1F, 1F, 1F);
    }

    /** The chain: four cards with arrows between, the water bar. */
    private void chainBack(int x, int y) {
        for (int s = 0; s < TileEntityFactorySC.STAGES; s++) {
            int cx = x + MID_X + s * (CARD_W + CARD_GAP), cy = y + CARD_Y;
            boolean has = box.stageCount[s] > 0, busy = box.stageBusy[s] > 0;
            int frame = !has ? 0xFF2A3440 : busy ? GuiHoloSC.CYAN : GuiHoloSC.CYAN_DIM;
            rect(cx, cy, CARD_W, CARD_H, frame);
            rect(cx + 1, cy + 1, CARD_W - 2, CARD_H - 2, 0xFF0A121C);
            if (has) {
                GuiHoloSC.bar(cx + 3, cy + CARD_H - 7, CARD_W - 6, 3, box.stageProgress[s] / 100F, 8, busy ? GuiHoloSC.CYAN : 0xFF3A4A5A);
            }
            if (s < 3) {
                int ax = cx + CARD_W + 1, ay = cy + 23;
                for (int k = 0; k < 3; k++) {
                    rect(ax + k, ay - 2 + k, 1, 5 - 2 * k, has ? GuiHoloSC.CYAN_MID : 0xFF2A3440);
                }
            }
        }
        FluidStack w = te.inTank().getFluid();
        GuiHoloSC.bar(x + MID_X, y + 113, MID_W, 4, w == null ? 0F : w.amount / (float) TileEntityFactorySC.TANK, 24, 0xFF3C82E6);
    }

    /** The build: the chosen layer's 5 x 5 cells, the controller's wall at the bottom. */
    private void buildBack(int x, int y) {
        for (int c = 0; c < TileEntityFactorySC.SZ; c++) {
            for (int a = 0; a < TileEntityFactorySC.SX; a++) {
                int px = x + GRID_X + a * CELL, py = y + GRID_Y + (TileEntityFactorySC.SZ - 1 - c) * CELL;
                int code = te.cell(TileEntityFactorySC.cellIndex(TileEntityFactorySC.SX - 1 - a, layer, c));
                boolean bad = (code & TileEntityFactorySC.BAD) != 0;
                rect(px - 1, py - 1, CELL, CELL, bad ? 0xFFE03C3C : GuiHoloSC.CYAN_DIM);
                rect(px, py, CELL - 2, CELL - 2, bad ? 0xFF3A0E0E : 0xFF0E1A26);
            }
        }
    }

    // ------------------------------------------------------------------ the foreground: texts and icons

    @Override
    protected void drawGuiContainerForegroundLayer(int mx, int my) {
        fit(Lang.tr("sc.gui.factory.title"), 8, 5, W - 50, GuiGaugeSC.TITLE_COLOR);
        GuiGaugeSC.drawTierBadge(fontRendererObj, Tier.MV, W - 6, 5);
        // the gauge's caption under it and its tooltip
        fitC(shortEu(te.getEnergyStored()), GAUGE_X - 2, GAUGE_Y + GAUGE_H + 3, GAUGE_W + 4, 0x404040);
        fitC(box.euPerTick + " EU/t", GAUGE_X - 2, GAUGE_Y + GAUGE_H + 12, GAUGE_W + 4, 0x404040);
        TextFitSC.hover(guiLeft + GAUGE_X, guiTop + GAUGE_Y, GAUGE_W, GAUGE_H,
                Lang.tr("sc.gui.factory.energy", num(te.getEnergyStored()), num(te.getMaxEnergyStored()), box.euPerTick));
        fit(Lang.tr("sc.gui.factory.inventory"), ContainerFactorySC.INV_X, ContainerFactorySC.INV_Y - 11, 160, 0x404040);
        switch (box.tab()) {
            case ContainerFactorySC.TAB_CHAIN:
                chainFront(mx, my);
                break;
            case ContainerFactorySC.TAB_STORE:
                storeFront();
                break;
            case ContainerFactorySC.TAB_HATCHES:
                hatchesFront();
                break;
            default:
                buildFront();
                break;
        }
    }

    private void slotsCaptions() {
        fit(Lang.tr("sc.gui.factory.in"), ContainerFactorySC.IN_X, SY + 6, 54, GuiHoloSC.LABEL);
        fit(Lang.tr("sc.gui.factory.out"), ContainerFactorySC.OUT_X, SY + 6, 72, GuiHoloSC.LABEL);
    }

    private void chainFront(int mx, int my) {
        slotsCaptions();
        String[] keys = {"crush", "wash", "spin", "smelt"};
        boolean water = te.inTank().getFluid() != null && te.inTank().getFluid().amount >= 1000;
        for (int s = 0; s < TileEntityFactorySC.STAGES; s++) {
            int cx = MID_X + s * (CARD_W + CARD_GAP), cy = CARD_Y;
            int n = box.stageCount[s];
            fitC(Lang.tr("sc.gui.factory.stage." + keys[s]), cx + 1, cy + 3, CARD_W - 2, n > 0 ? GuiHoloSC.VALUE : GuiHoloSC.IDLE);
            item(BlockMachineSC.stackOf(STAGE_ICON[s], 1), cx + (CARD_W - 16) / 2, cy + 13);
            if (n > 1) {
                fontRendererObj.drawStringWithShadow("x" + n, cx + CARD_W - 2 - fontRendererObj.getStringWidth("x" + n), cy + 22, 0xFFFFFF);
            }
            String state;
            int col;
            if (n == 0) {
                state = Lang.tr("sc.gui.factory.st.none");
                col = GuiHoloSC.IDLE;
            } else if (box.stageBusy[s] > 0) {
                state = Lang.tr("sc.gui.factory.st.work");
                col = GuiHoloSC.OK;
            } else if (s == TileEntityFactorySC.ST_WASH && !water) {
                state = Lang.tr("sc.gui.factory.st.nowater");
                col = GuiHoloSC.WARN;
            } else {
                state = Lang.tr("sc.gui.factory.st.wait");
                col = GuiHoloSC.LABEL;
            }
            fitC(state, cx + 1, cy + 32, CARD_W - 2, col);
            ItemStack job = box.stageJob[s];
            List<String> tip = new ArrayList<String>();
            tip.add(Lang.tr("sc.gui.factory.stage." + keys[s] + ".full") + ": " + n);
            tip.add(n == 0 ? Lang.tr("sc.gui.factory.skip." + keys[s]) : Lang.tr("sc.gui.factory.busy", box.stageBusy[s], n));
            if (job != null) {
                tip.add(Lang.tr("sc.gui.factory.now", job.getDisplayName(), box.stageProgress[s]));
            }
            TextFitSC.hover(guiLeft + cx, guiTop + cy, CARD_W, CARD_H, tip);
        }
        FluidStack w = te.inTank().getFluid();
        fit(Lang.tr("sc.gui.factory.water", num(w == null ? 0 : w.amount), num(TileEntityFactorySC.TANK)), MID_X, 104, MID_W, GuiHoloSC.LABEL);
        fit(Lang.tr("sc.gui.factory.byproducts", num(box.byproducts)), MID_X, 122, MID_W, GuiHoloSC.IDLE);
        fit(Lang.tr("sc.gui.factory.perf", box.perMinute), ContainerFactorySC.OUT_X, 114, SR - ContainerFactorySC.OUT_X, GuiHoloSC.VALUE);
        fit(statusText(), ContainerFactorySC.OUT_X, 124, SR - ContainerFactorySC.OUT_X, statusColour());
        fit(Lang.tr("sc.gui.factory.bonus", Math.round(TileEntityFactorySC.BONUS * 100)), 136, SY + SH - 15, SR - 136, GuiHoloSC.OK);
    }

    private void storeFront() {
        slotsCaptions();
        int y = SY + 8;
        fit(Lang.tr("sc.gui.factory.inwork", box.inWork, TileEntityFactorySC.WORK_LIMIT), MID_X, y, MID_W, GuiHoloSC.VALUE);
        fit(Lang.tr("sc.gui.factory.processed", num(box.processed)), MID_X, y + 10, MID_W, GuiHoloSC.LABEL);
        fit(Lang.tr("sc.gui.factory.byproducts", num(box.byproducts)), MID_X, y + 20, MID_W, GuiHoloSC.LABEL);
        fit(statusText(), MID_X, y + 30, MID_W, statusColour());
        fit(Lang.tr("sc.gui.factory.filter"), 16, ContainerFactorySC.FILTER_Y + 4, ContainerFactorySC.FILTER_X - 20, GuiHoloSC.LABEL);
        TextFitSC.help(fontRendererObj, ContainerFactorySC.FILTER_X + 3 * 18 + 3, ContainerFactorySC.FILTER_Y + 4,
                Lang.tr("sc.gui.factory.filter.help"), guiLeft, guiTop);
        fit(Lang.tr("sc.gui.factory.unload.help"), 16, SY + SH - 12, SR - 16, GuiHoloSC.IDLE);
    }

    private void hatchesFront() {
        FluidStack in = te.inTank().getFluid(), out = te.outTank().getFluid();
        fitC(Lang.tr("sc.gui.factory.tankIn"), 10, SY + 84, 30, GuiHoloSC.LABEL);
        fitC(Lang.tr("sc.gui.factory.tankOut"), 40, SY + 84, 30, GuiHoloSC.LABEL);
        fitC(num(in == null ? 0 : in.amount), 10, SY + 94, 30, GuiHoloSC.VALUE);
        fitC(num(out == null ? 0 : out.amount), 40, SY + 94, 30, GuiHoloSC.VALUE);
        TextFitSC.hover(guiLeft + 18, guiTop + SY + 10, 14, 70, GuiGaugeSC.fluidLabel(in, TileEntityFactorySC.TANK));
        TextFitSC.hover(guiLeft + 48, guiTop + SY + 10, 14, 70, GuiGaugeSC.fluidLabel(out, TileEntityFactorySC.TANK));
        fit(Lang.tr("sc.gui.factory.col.hatch"), 82, SY + 8, 46, GuiHoloSC.LABEL);
        fit(Lang.tr("sc.gui.factory.col.pos"), 130, SY + 8, 62, GuiHoloSC.LABEL);
        fit(Lang.tr("sc.gui.factory.col.mode"), 196, SY + 8, 82, GuiHoloSC.LABEL);
        if (box.hatchCount == 0) {
            fit(Lang.tr("sc.gui.factory.nohatches"), 82, ROW_Y + 2, SR - 82, GuiHoloSC.WARN);
        }
        for (int r = 0; r < Math.min(box.hatchCount, ROWS); r++) {
            int[] h = box.hatches[r];
            int ry = ROW_Y + r * ROW_H + 2;
            fit(Lang.tr(h[3] == 0 ? "sc.gui.factory.hatch.items" : "sc.gui.factory.hatch.fluids"), 82, ry, 46, GuiHoloSC.VALUE);
            fit(h[0] + " " + h[1] + " " + h[2], 130, ry, 62, GuiHoloSC.VALUE);
        }
        if (box.hatchCount > ROWS) {
            fit(Lang.tr("sc.gui.factory.more", box.hatchCount - ROWS), 82, ROW_Y + ROWS * ROW_H + 1, SR - 82, GuiHoloSC.IDLE);
        }
        fit(Lang.tr("sc.gui.factory.power", box.parts, box.euPerTick), 82, SY + SH - 11, SR - 82, box.euPerTick > 0 ? GuiHoloSC.OK : GuiHoloSC.IDLE);
    }

    private void buildFront() {
        for (int c = 0; c < TileEntityFactorySC.SZ; c++) {
            for (int a = 0; a < TileEntityFactorySC.SX; a++) {
                int px = GRID_X + a * CELL, py = GRID_Y + (TileEntityFactorySC.SZ - 1 - c) * CELL;
                int code = te.cell(TileEntityFactorySC.cellIndex(TileEntityFactorySC.SX - 1 - a, layer, c));
                ItemStack icon = iconOf(code & ~TileEntityFactorySC.BAD);
                if (icon != null) {
                    item(icon, px, py);
                }
                if ((code & TileEntityFactorySC.BAD) != 0) {
                    fontRendererObj.drawStringWithShadow("!", px + 6, py + 4, 0xFF5050);
                }
                TextFitSC.hover(guiLeft + px, guiTop + py, 16, 16, cellName(code));
            }
        }
        fitC(Lang.tr("sc.gui.factory.front"), GRID_X - 2, GRID_Y + 5 * CELL + 1, 5 * CELL, GuiHoloSC.IDLE);
        fit(Lang.tr("sc.gui.factory.layer"), GRID_X + 62, SY + 8, 40, GuiHoloSC.LABEL);
        // the checklist
        int lx = 118, ly = SY + 6;
        int items = 0, fluids = 0;
        for (int i = 0; i < TileEntityFactorySC.CELLS; i++) {
            int code = te.cell(i);
            items += code == TileEntityFactorySC.C_ITEM_HATCH ? 1 : 0;
            fluids += code == TileEntityFactorySC.C_FLUID_HATCH ? 1 : 0;
        }
        int p = te.problems();
        ly = check(lx, ly, (p & TileEntityFactorySC.P_FRAME) == 0, true, Lang.tr("sc.gui.factory.ck.frame"));
        ly = check(lx, ly, (p & TileEntityFactorySC.P_INSIDE) == 0, true, Lang.tr("sc.gui.factory.ck.inside"));
        String[] keys = {"crush", "wash", "spin", "smelt"};
        for (int s = 0; s < TileEntityFactorySC.STAGES; s++) {
            int n = box.stageCount[s];
            ly = check(lx, ly, n > 0, s == 0, Lang.tr("sc.gui.factory.stage." + keys[s] + ".full") + ": " + n
                    + (n == 0 && s > 0 ? " - " + Lang.tr("sc.gui.factory.skip") : ""));
        }
        ly = check(lx, ly, items > 0, false, Lang.tr("sc.gui.factory.ck.items", items));
        ly = check(lx, ly, fluids > 0, false, Lang.tr("sc.gui.factory.ck.fluids", fluids));
        ly = check(lx, ly, box.euPerTick > 0 || te.getEnergyStored() > 0, false, Lang.tr("sc.gui.factory.ck.energy"));
        if (te.formed()) {
            fit(Lang.tr("sc.gui.factory.formed"), lx, ly + 1, SR - lx, GuiHoloSC.OK);
        } else if (te.badCount() > 0) {
            int[] at = te.badAt();
            fit(Lang.tr("sc.gui.factory.bad", te.badCount(), at[0], at[1], at[2]), lx, ly + 1, SR - lx, GuiHoloSC.BAD);
        } else {
            fit(Lang.tr("sc.gui.factory.needCrusher"), lx, ly + 1, SR - lx, GuiHoloSC.BAD);
        }
    }

    /** A checklist line with its lamp: green - ok, red - required and missing, grey - optional and missing. */
    private int check(int x, int y, boolean ok, boolean required, String text) {
        int lamp = ok ? 0xFF5AE66E : required ? 0xFFFF5A50 : 0xFF5A6A7A;
        rect(x, y + 1, 6, 6, 0xFF04080C);
        rect(x + 1, y + 2, 4, 4, lamp);
        fit(text, x + 10, y, SR - x - 10, ok ? GuiHoloSC.VALUE : required ? GuiHoloSC.BAD : GuiHoloSC.IDLE);
        return y + 9;
    }

    private static ItemStack iconOf(int code) {
        switch (code) {
            case TileEntityFactorySC.C_CASING:
                return new ItemStack(ModBlocks.factory, 1, BlockFactorySC.CASING);
            case TileEntityFactorySC.C_VENT:
                return new ItemStack(ModBlocks.factory, 1, BlockFactorySC.VENT);
            case TileEntityFactorySC.C_CONTROLLER:
                return new ItemStack(ModBlocks.factory, 1, BlockFactorySC.CONTROLLER);
            case TileEntityFactorySC.C_ITEM_HATCH:
                return new ItemStack(ModBlocks.factory, 1, BlockFactorySC.ITEM_HATCH);
            case TileEntityFactorySC.C_FLUID_HATCH:
                return new ItemStack(ModBlocks.factory, 1, BlockFactorySC.FLUID_HATCH);
            case TileEntityFactorySC.C_CRUSHER:
                return BlockMachineSC.stackOf(MachineType.CRUSHER, 1);
            case TileEntityFactorySC.C_WASHER:
                return BlockMachineSC.stackOf(MachineType.ORE_WASHER, 1);
            case TileEntityFactorySC.C_CENTRIFUGE:
                return BlockMachineSC.stackOf(MachineType.CENTRIFUGE, 1);
            case TileEntityFactorySC.C_FURNACE:
                return BlockMachineSC.stackOf(MachineType.ELECTRIC_FURNACE, 1);
            case TileEntityFactorySC.C_INDUCTION:
                return BlockMachineSC.stackOf(MachineType.INDUCTION_FURNACE, 1);
            default:
                return null;
        }
    }

    private static String cellName(int code) {
        boolean bad = (code & TileEntityFactorySC.BAD) != 0;
        int c = code & ~TileEntityFactorySC.BAD;
        String what = c == TileEntityFactorySC.C_AIR ? Lang.tr("sc.gui.factory.cell.air")
                : c == TileEntityFactorySC.C_WRONG ? Lang.tr("sc.gui.factory.cell.wrong") : iconOf(c).getDisplayName();
        return bad ? Lang.tr("sc.gui.factory.cell.bad", what) : what;
    }

    private String statusText() {
        String[] keys = {"unformed", "idle", "working", "noenergy", "outfull"};
        int s = te.status();
        return Lang.tr("sc.gui.factory.status." + keys[s >= 0 && s < keys.length ? s : 0]);
    }

    private int statusColour() {
        int s = te.status();
        return s == TileEntityFactorySC.S_WORKING ? GuiHoloSC.OK : s == TileEntityFactorySC.S_IDLE ? GuiHoloSC.LABEL
                : s == TileEntityFactorySC.S_UNFORMED ? GuiHoloSC.BAD : GuiHoloSC.WARN;
    }

    @Override
    public void drawScreen(int mx, int my, float partial) {
        TextFitSC.beginFrame();
        super.drawScreen(mx, my, partial);
        List<String> tip = TextFitSC.hoverAt(mx, my);
        if (tip != null) {
            drawHoveringText(GuiGaugeSC.wrapTooltip(fontRendererObj, tip, width), mx, my, fontRendererObj);
        }
    }

    private void item(ItemStack s, int x, int y) {
        if (s == null) {
            return;
        }
        RenderHelper.enableGUIStandardItemLighting();
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), s, x, y);
        RenderHelper.disableStandardItemLighting();
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL12.GL_RESCALE_NORMAL);
        GL11.glColor4f(1F, 1F, 1F, 1F);
    }

    private void fit(String text, int x, int y, int w, int colour) {
        TextFitSC.draw(fontRendererObj, text, x, y, w, colour, guiLeft, guiTop);
    }

    private void fitC(String text, int x, int y, int w, int colour) {
        TextFitSC.drawCentered(fontRendererObj, text, x, y, w, colour, false, guiLeft, guiTop);
    }

    private static void rect(int x, int y, int w, int h, int c) {
        if (w > 0 && h > 0) {
            drawRect(x, y, x + w, y + h, c);
        }
    }

    private static String num(long v) {
        String s = com.sc.bridge.BridgeMathSC.group(v);
        return "ru".equals(Lang.trOr("sc.book.lang", "en")) ? s : s.replace(' ', ',');
    }

    private static String shortEu(int eu) {
        return eu >= 10000 ? (eu / 1000) + "k" : String.valueOf(eu);
    }
}
