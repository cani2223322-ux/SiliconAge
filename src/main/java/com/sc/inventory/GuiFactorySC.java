package com.sc.inventory;

import java.util.ArrayList;
import java.util.List;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import com.sc.block.BlockFactorySC;
import com.sc.block.BlockMachineSC;
import com.sc.client.FactoryHighlightSC;
import com.sc.init.ModBlocks;
import com.sc.init.ModItems;
import com.sc.machine.MachineType;
import com.sc.machine.UpgradeType;
import com.sc.manual.Lang;
import com.sc.tileentity.FactoryLinesSC;
import com.sc.tileentity.TileEntityFactoryAdvSC;
import com.sc.tileentity.TileEntityFactoryChemAdvSC;
import com.sc.tileentity.TileEntityFactoryChemSC;
import com.sc.tileentity.TileEntityFactoryElecAdvSC;
import com.sc.tileentity.TileEntityFactoryElecSC;
import com.sc.tileentity.TileEntityFactorySC;
import com.sc.util.Material;
import com.sc.util.SiliconMaterial;

import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.FluidStack;

/**
 * The Ore Processing Plant controller's screen (2026-12-03): a wide steel window in the machines' style, five tabs - «Цепочка»
 * (GuiFactoryChainSC: the plant cut open, a click on a machine - that machine), «Склад» (the inputs and outputs, the counters, «Выгрузить в сундуки», «Сортировать», the filter slots),
 * «Люки» (the two tanks, the hatches with their wall, mode and «Показать»), «Модули» (the module slots and what they give), «Постройка» (the box layer by layer, the wrong blocks red, the
 * checklist, «Подсветить в мире»). The energy gauge and the switch are on every tab.
 */
public class GuiFactorySC extends GuiContainer {

    private static final int W = ContainerFactorySC.W, H = ContainerFactorySC.H;
    private static final int SX = ContainerFactorySC.SCREEN_X, SY = ContainerFactorySC.SCREEN_Y, SW = ContainerFactorySC.SCREEN_W,
            SH = ContainerFactorySC.SCREEN_H, SR = SX + SW - 4;
    private static final int TAB_Y = 19, TAB_H = 17, TAB_W = 59, TAB_W_SIX = 49;
    private static final int GAUGE_X = 318, GAUGE_Y = SY, GAUGE_W = 34, GAUGE_H = 100;
    private static final int MID_X = 76, MID_W = ContainerFactorySC.OUT_X - 6 - MID_X;
    private static final int POWER_X = ContainerFactorySC.INV_X + 170, POWER_W = W - 8 - POWER_X;
    static final int ROW_Y = 58, ROW_H = 12, ROWS = 6;
    private static final int GRID_X = 16, GRID_Y = 57;

    private static final int B_TAB = 0, B_MODE = 10, B_UNLOAD = 11, B_SORT = 12, B_LIGHT = 13, B_LAYER = 1000, B_BACK = 17, B_POWER = 18, B_TAKE = 19, B_ROW = 20;
    static final String[] STAGE_KEYS = {"crush", "wash", "spin", "smelt"};
    private static final String[] STATUS_KEYS = {"unformed", "idle", "working", "noenergy", "outfull", "off"};

    private final ContainerFactorySC box;
    private final TileEntityFactorySC te;
    private final GuiFactoryViewSC chain;
    /** An Electronics Plant (null - another one); the plant's ending of the text keys. */
    private final TileEntityFactoryElecSC elec;
    private final String plant;
    /** The Improved Electronics Plant. */
    private final boolean chips;
    /** The Chemical Plant. */
    private final boolean chem;
    /** The Improved Chemical Plant. */
    private final boolean chemAdv;
    /** The layer picked on the «Постройка» tab; -1 - none yet: the first wrong block's, else the machines' one. */
    private int layer = -1;
    /** The box's side; a cell's size on the «Постройка» tab. */
    private final int n, cell;
    private final List<GuiButton> storeButtons = new ArrayList<GuiButton>(),
            hatchButtons = new ArrayList<GuiButton>(), buildButtons = new ArrayList<GuiButton>();
    private TextFitSC.Tab[] tabs;
    /** The tabs' width: the Improved Chemical Plant has a sixth one, «Баки». */
    private int tabW = TAB_W;
    private GuiButton modeButton, backButton, takeButton, powerButton;

    public GuiFactorySC(InventoryPlayer inv, TileEntityFactorySC te) {
        super(new ContainerFactorySC(inv, te));
        this.box = (ContainerFactorySC) inventorySlots;
        this.te = te;
        elec = te instanceof TileEntityFactoryElecSC ? (TileEntityFactoryElecSC) te : null;
        chips = te instanceof TileEntityFactoryElecAdvSC;
        chem = te instanceof TileEntityFactoryChemSC;
        chemAdv = te instanceof TileEntityFactoryChemAdvSC;
        plant = chemAdv ? ".chemAdv" : chem ? ".chem" : chips ? ".elecAdv" : elec != null ? ".elec" : te.advanced() ? ".adv" : "";
        this.chain = chemAdv ? new GuiFactoryChemAdvSC(this, box, (TileEntityFactoryChemAdvSC) te) : chem ? new GuiFactoryChemSC(this, box, (TileEntityFactoryChemSC) te) : chips ? new GuiFactoryElecAdvSC(this, box, (TileEntityFactoryElecAdvSC) te) : elec != null ? new GuiFactoryElecSC(this, box, elec) : te instanceof TileEntityFactoryAdvSC
                ? new GuiFactoryLinesSC(this, box, (TileEntityFactoryAdvSC) te) : new GuiFactoryChainSC(this, box, te);
        n = te.side();
        cell = 91 / n;
        xSize = W;
        ySize = H;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void initGui() {
        super.initGui();
        buttonList.clear();
        storeButtons.clear();
        hatchButtons.clear();
        buildButtons.clear();
        int x = guiLeft, y = guiTop;
        ItemStack[] icons = {elec != null ? ModItems.siliconMaterial.stackOf(chips ? SiliconMaterial.CONTROLLER : SiliconMaterial.DIE)
                : te.advanced() ? ModItems.ingot.stackOf(Material.TITANIUM) : BlockMachineSC.stackOf(chem || chemAdv ? MachineType.CHEM_REACTOR : MachineType.CRUSHER, 1), new ItemStack(net.minecraft.init.Blocks.chest),
                new ItemStack(te.wall(), 1, BlockFactorySC.ITEM_HATCH), module(UpgradeType.OVERCLOCKER),
                new ItemStack(te.wall(), 1, BlockFactorySC.CASING), new ItemStack(com.sc.init.ModBlocks.tankSC)};
        String[] names = {chemAdv ? "substances" : te instanceof FactoryLinesSC ? "lines" : "chain", "store", "hatches", "modules", "build", "tanks"};
        tabs = new TextFitSC.Tab[chemAdv ? ContainerFactorySC.TABS + 1 : ContainerFactorySC.TABS];
        tabW = chemAdv ? TAB_W_SIX : TAB_W;
        for (int i = 0; i < tabs.length; i++) {
            String n = Lang.tr("sc.gui.factory.tab." + names[i]);
            tabs[i] = new TextFitSC.Tab(B_TAB + i, x + 8 + i * (tabW + 2), y + TAB_Y, tabW, TAB_H, icons[i], n, n);
            buttonList.add(tabs[i]);
        }
        buttonList.add(modeButton = new TextFitSC.Button(B_MODE, x + 14, y + SY + SH - 19, 116, 14, ""));
        buttonList.add(backButton = new TextFitSC.Button(B_BACK, x + 14, y + SY + SH - 19, 66, 14, Lang.tr("sc.gui.factory.back")));
        buttonList.add(takeButton = new TextFitSC.Button(B_TAKE, x + 82, y + SY + SH - 19, 66, 14, ""));
        buttonList.add(powerButton = new TextFitSC.Button(B_POWER, x + POWER_X, y + ContainerFactorySC.INV_Y - 1, POWER_W, 18, ""));
        int bx = chips ? 233 : elec != null ? 163 : MID_X, by = chips ? 101 : elec != null ? 52 : 84, bw = chips ? 72 : elec != null ? 64 : MID_W;
        add(storeButtons, new TextFitSC.Button(B_UNLOAD, x + bx, y + by, bw, 14, Lang.tr("sc.gui.factory.unload" + (elec != null ? ".elec" : ""))));
        add(storeButtons, new TextFitSC.Button(B_SORT, x + bx, y + by + 17, bw, 14, Lang.tr("sc.gui.factory.sort")));
        String[] modes = {Lang.tr("sc.gui.factory.mode.auto"), Lang.tr("sc.gui.factory.mode.in"), Lang.tr("sc.gui.factory.mode.out")};
        for (int r = 0; r < ROWS; r++) {
            int ry = y + ROW_Y + r * ROW_H;
            for (int m = 0; m < 3; m++) {
                add(hatchButtons, new TextFitSC.Choice(B_ROW + r * 4 + m, x + 196 + m * 28, ry, 27, 11, modes[m]));
            }
            add(hatchButtons, new TextFitSC.Button(B_ROW + r * 4 + 3, x + 281, ry, SR - 281, 11, Lang.tr("sc.gui.factory.show")));
        }
        for (int l = 0; l < te.maxHeight(); l++) {
            add(buildButtons, new TextFitSC.Choice(B_LAYER + l, x + GRID_X + l * 20, y + SY + 6, 18, 12, String.valueOf(l + 1)));
        }
        add(buildButtons, new TextFitSC.Button(B_LIGHT, x + 118, y + SY + SH - 18, SR - 118, 14, Lang.tr("sc.gui.factory.light")));
        chain.buttons(x, y, buttonList);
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
        String back = tab == ContainerFactorySC.TAB_CHAIN ? chain.backText() : null;
        modeButton.visible = tab == ContainerFactorySC.TAB_CHAIN && chain.whole() && plant.isEmpty();
        backButton.visible = back != null;
        takeButton.visible = back != null && chain.taken().length > 0;
        backButton.displayString = back == null ? "" : back;
        takeButton.enabled = chain.held() > 0;
        takeButton.displayString = Lang.tr("sc.gui.factory.take", chain.held());
        powerButton.displayString = Lang.tr(te.off() ? "sc.gui.factory.turnOn" : "sc.gui.factory.turnOff");
        show(storeButtons, tab == ContainerFactorySC.TAB_STORE && !chem && !chemAdv);
        show(buildButtons, tab == ContainerFactorySC.TAB_BUILD);
        int shown = Math.min(box.hatchCount, ROWS);
        for (GuiButton b : hatchButtons) {
            int r = (b.id - B_ROW) / 4, m = (b.id - B_ROW) % 4;
            b.visible = tab == ContainerFactorySC.TAB_HATCHES && r < shown;
            b.enabled = m == 3 || box.hatches[r][4] != m;
        }
        modeButton.displayString = Lang.tr("sc.gui.factory.last." + STAGE_KEYS[te.last()]);
        chain.refresh(tab == ContainerFactorySC.TAB_CHAIN);
        for (GuiButton b : buildButtons) {
            if (b.id >= B_LAYER && b.id < B_LAYER + te.maxHeight()) {
                b.visible = tab == ContainerFactorySC.TAB_BUILD && b.id - B_LAYER < te.height();
                b.enabled = b.id - B_LAYER != layer();
            }
        }
    }

    private int layer() {
        return layer >= 0 ? Math.min(layer, te.height() - 1) : te.badCount() > 0 ? Math.max(0, Math.min(te.height() - 1, te.badAt()[1] - te.yCoord + 1)) : 1;
    }

    private static void show(List<GuiButton> group, boolean on) {
        for (GuiButton b : group) {
            b.visible = on;
        }
    }

    @Override
    protected void actionPerformed(GuiButton b) {
        if (b.id >= B_TAB && b.id < B_TAB + tabs.length) {
            box.setTab(b.id - B_TAB);
        } else if (b.id >= B_LAYER && b.id < B_LAYER + te.height()) {
            layer = b.id - B_LAYER;
        } else if (chain.action(b)) {
            refreshButtons();
        } else if (b.id == B_BACK) {
            chain.back();
        } else if (b.id == B_MODE) {
            send(ContainerFactorySC.BTN_MODE);
        } else if (b.id == B_TAKE) {
            for (int s : chain.taken()) {
                send(ContainerFactorySC.BTN_TAKE + s);
            }
        } else if (b.id == B_POWER) {
            send(ContainerFactorySC.BTN_POWER);
        } else if (b.id == B_UNLOAD) {
            send(ContainerFactorySC.BTN_UNLOAD);
        } else if (b.id == B_SORT) {
            send(ContainerFactorySC.BTN_SORT);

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

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = org.lwjgl.input.Mouse.getEventDWheel();
        if (wheel != 0 && box.tab() == ContainerFactorySC.TAB_CHAIN) {
            chain.scroll(wheel > 0 ? -1 : 1);
            refreshButtons();
        }
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        if (box.tab() == ContainerFactorySC.TAB_CHAIN) {
            chain.tick();
        }
        refreshButtons();
    }

    @Override
    protected void mouseClicked(int mx, int my, int button) {
        boolean chainTab = box.tab() == ContainerFactorySC.TAB_CHAIN;
        super.mouseClicked(mx, my, button);
        if (chainTab && button == 0 && mc.thePlayer.inventory.getItemStack() == null && chain.click(mx - guiLeft, my - guiTop)) {
            mc.getSoundHandler().playSound(PositionedSoundRecord.func_147674_a(new ResourceLocation("gui.button.press"), 1F));
            refreshButtons();
        }
    }

    int left() {
        return guiLeft;
    }

    int top() {
        return guiTop;
    }

    void send(int id) {
        mc.playerController.sendEnchantPacket(inventorySlots.windowId, id);
    }

    /** «Подсветить в мире»: the wrong blocks red; a formed plant - its hatches, sockets and controller blue. Then the screen closes. */
    private void lightProblems() {
        List<int[]> at = new ArrayList<int[]>();
        boolean bad = false;
        for (int b = 0; b < te.height(); b++) {
            for (int c = 0; c < n; c++) {
                for (int a = 0; a < n; a++) {
                    if ((te.cell(te.cellIndex(a, b, c)) & TileEntityFactorySC.BAD) != 0) {
                        at.add(te.world(a, b, c));
                        bad = true;
                    }
                }
            }
        }
        if (!bad) {
            for (int b = 0; b < te.height(); b++) {
                for (int c = 0; c < n; c++) {
                    for (int a = 0; a < n; a++) {
                        int code = te.cell(te.cellIndex(a, b, c));
                        if (code == TileEntityFactorySC.C_CONTROLLER || code == TileEntityFactorySC.C_ITEM_HATCH
                                || code == TileEntityFactorySC.C_FLUID_HATCH || code == TileEntityFactorySC.C_SOCKET) {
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
        int x = guiLeft, y = guiTop;
        chain.partial = partial;
        GuiBigSC.frame(x, y, W, H);
        // the active tab joins the screen
        int t = box.tab();
        rect(x + 8 + t * (tabW + 2) - 1, y + TAB_Y - 1, tabW + 2, SY - TAB_Y + 2, 0xFF2A3A4C);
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
        if (t == ContainerFactorySC.TAB_STORE) {
            chain.storeBack(x, y);
            slots(x, y, 0, TileEntityFactorySC.FIRST_UPGRADE);
            slots(x, y, TileEntityFactorySC.SLOTS, te.getSizeInventory());
        } else if (t == ContainerFactorySC.TAB_CHAIN) {
            chain.background(x, y);
        } else if (t == ContainerFactorySC.TAB_MODULES) {
            slots(x, y, TileEntityFactorySC.FIRST_UPGRADE, TileEntityFactorySC.SLOTS);
        } else if (t == ContainerFactorySC.TAB_HATCHES) {
            chain.hatchesBack(x, y);
            for (int r = 0; r < Math.min(box.hatchCount, ROWS); r++) {
                if (r % 2 == 0) {
                    rect(x + 78, y + ROW_Y + r * ROW_H - 1, SR - 78, ROW_H, 0x30486080);
                }
            }
        } else if (t == ContainerFactorySC.TAB_TANKS) {
            chain.tanksBack(x, y);
        } else if (t == ContainerFactorySC.TAB_BUILD) {
            buildBack(x, y);
        }
        GuiHoloSC.glint(x + SX, y + SY, SW, SH);
        GL11.glColor4f(1F, 1F, 1F, 1F);
    }

    private void slots(int x, int y, int from, int to) {
        for (int i = from; i < to; i++) {
            GuiHoloSC.slot(x + box.slotX(i), y + box.slotY(i), false);
        }
    }

    /** The build: the chosen layer's 5 x 5 cells, the controller's wall at the bottom. */
    private void buildBack(int x, int y) {
        for (int c = 0; c < n; c++) {
            for (int a = 0; a < n; a++) {
                int px = x + GRID_X + a * cell, py = y + GRID_Y + (n - 1 - c) * cell;
                int code = te.cell(te.cellIndex(a, layer(), c));
                boolean bad = (code & TileEntityFactorySC.BAD) != 0;
                rect(px - 1, py - 1, cell, cell, bad ? 0xFFE03C3C : GuiHoloSC.CYAN_DIM);
                rect(px, py, cell - 2, cell - 2, bad ? 0xFF3A0E0E : 0xFF0E1A26);
            }
        }
    }

    // ------------------------------------------------------------------ the foreground: texts and icons

    @Override
    protected void drawGuiContainerForegroundLayer(int mx, int my) {
        fit(Lang.tr("sc.gui.factory.title" + plant), 8, 5, W - 50, GuiGaugeSC.TITLE_COLOR);
        GuiGaugeSC.drawTierBadge(fontRendererObj, te.getTier(), W - 6, 5);
        // the gauge's caption under it and its tooltip
        fitC(shortEu(te.getEnergyStored()), GAUGE_X - 2, GAUGE_Y + GAUGE_H + 3, GAUGE_W + 4, 0x404040);
        fitC(box.euPerTick + " EU/t", GAUGE_X - 2, GAUGE_Y + GAUGE_H + 12, GAUGE_W + 4, 0x404040);
        TextFitSC.hover(guiLeft + GAUGE_X, guiTop + GAUGE_Y, GAUGE_W, GAUGE_H,
                Lang.tr("sc.gui.factory.energy", num(te.getEnergyStored()), num(te.getMaxEnergyStored()), box.euPerTick));
        fit(Lang.tr("sc.gui.factory.inventory"), ContainerFactorySC.INV_X, ContainerFactorySC.INV_Y - 11, 160, 0x404040);
        fit(statusText(), POWER_X, ContainerFactorySC.INV_Y - 11, POWER_W, 0x404040);
        switch (box.tab()) {
            case ContainerFactorySC.TAB_CHAIN:
                chain.draw(mx, my);
                break;
            case ContainerFactorySC.TAB_STORE:
                storeFront();
                break;
            case ContainerFactorySC.TAB_HATCHES:
                hatchesFront();
                break;
            case ContainerFactorySC.TAB_MODULES:
                modulesFront();
                break;
            case ContainerFactorySC.TAB_TANKS:
                chain.tanksFront();
                break;
            default:
                buildFront();
                break;
        }
    }

    static String duration(int s) {
        return s < 60 ? Lang.tr("sc.gui.factory.left.sec", s) : s < 5400 ? Lang.tr("sc.gui.factory.left.min", (s + 30) / 60)
                : Lang.tr("sc.gui.factory.left.hour", (s + 1800) / 3600);
    }

    private void storeFront() {
        if (chain.store()) {
            return;
        }
        fit(Lang.tr("sc.gui.factory.in"), ContainerFactorySC.IN_X, SY + 6, 54, GuiHoloSC.LABEL);
        fit(Lang.tr("sc.gui.factory.out"), ContainerFactorySC.OUT_X, SY + 6, 72, GuiHoloSC.LABEL);
        int y = SY + 8;
        fit(Lang.tr("sc.gui.factory.inwork", box.inWork), MID_X, y, MID_W, GuiHoloSC.VALUE);
        fit(Lang.tr("sc.gui.factory.processed", num(box.processed)), MID_X, y + 10, MID_W, GuiHoloSC.LABEL);
        fit(Lang.tr("sc.gui.factory.byproducts", num(box.byproducts)), MID_X, y + 20, MID_W, GuiHoloSC.LABEL);
        List<String> tip = new ArrayList<String>();
        tip.add(Lang.tr("sc.gui.factory.byproducts.help"));
        for (ItemStack k : box.byKinds) {
            if (k != null) {
                tip.add(k.getDisplayName() + ": " + num(k.stackSize));
            }
        }
        TextFitSC.hover(guiLeft + MID_X, guiTop + y + 19, MID_W, 10, tip);
        fit(statusText(), MID_X, y + 30, MID_W, statusColour());
        int reagents = te.getSizeInventory() - TileEntityFactorySC.SLOTS;
        if (reagents == 0) {
            fit(Lang.tr("sc.gui.factory.filter"), 16, ContainerFactorySC.FILTER_Y + 4, ContainerFactorySC.FILTER_X - 20, GuiHoloSC.LABEL);
        } else {
            int labelY = ContainerFactorySC.FILTER_Y + 19;
            int mgX = ContainerFactorySC.REAGENT_X + (TileEntityFactoryAdvSC.FIRST_MAGNESIUM - TileEntityFactorySC.SLOTS) * 18;
            fit(Lang.tr("sc.gui.factory.reagents"), ContainerFactorySC.REAGENT_X, labelY, mgX - ContainerFactorySC.REAGENT_X - 3, GuiHoloSC.LABEL);
            int filterLabelX = ContainerFactorySC.FILTER_X + 40;
            fit(Lang.tr("sc.gui.factory.magnesium"), mgX, labelY, filterLabelX - mgX - 3, GuiHoloSC.LABEL);
            TextFitSC.hover(guiLeft + ContainerFactorySC.REAGENT_X, guiTop + labelY, mgX - ContainerFactorySC.REAGENT_X, 10,
                    Lang.tr("sc.gui.factory.reagents.help"));
            TextFitSC.hover(guiLeft + mgX, guiTop + labelY, filterLabelX - mgX, 10, Lang.tr("sc.gui.factory.magnesium.help"));
            fit(Lang.tr("sc.gui.factory.filter"), filterLabelX, labelY, 100, GuiHoloSC.LABEL);
        }
        TextFitSC.help(fontRendererObj, ContainerFactorySC.FILTER_X + TileEntityFactorySC.FILTER_SLOTS * 18 + 2, ContainerFactorySC.FILTER_Y + 4,
                Lang.tr("sc.gui.factory.filter.help"), guiLeft, guiTop);
        fit(Lang.tr("sc.gui.factory.unload.help"), 16, SY + SH - 11, SR - 16, GuiHoloSC.IDLE);
    }

    private void twoTanks() {
        FluidStack in = te.inTank().getFluid(), out = te.outTank().getFluid();
        fitC(Lang.tr("sc.gui.factory.tankIn"), 10, SY + 84, 30, GuiHoloSC.LABEL);
        fitC(Lang.tr("sc.gui.factory.tankOut"), 40, SY + 84, 30, GuiHoloSC.LABEL);
        fitC(num(in == null ? 0 : in.amount), 10, SY + 94, 30, GuiHoloSC.VALUE);
        fitC(num(out == null ? 0 : out.amount), 40, SY + 94, 30, GuiHoloSC.VALUE);
        TextFitSC.hover(guiLeft + 18, guiTop + SY + 10, 14, 70, GuiGaugeSC.fluidLabel(in, te.tankCapacity()));
        TextFitSC.hover(guiLeft + 48, guiTop + SY + 10, 14, 70, GuiGaugeSC.fluidLabel(out, te.tankCapacity()));
    }

    private void hatchesFront() {
        if (!chain.hatchTanks()) {
            twoTanks();
        }
        fit(Lang.tr("sc.gui.factory.col.hatch"), 82, SY + 8, 46, GuiHoloSC.LABEL);
        fit(Lang.tr("sc.gui.factory.col.pos" + (chem || chemAdv ? plant : "")), 130, SY + 8, 62, GuiHoloSC.LABEL);
        fit(Lang.tr("sc.gui.factory.col.mode"), 196, SY + 8, 82, GuiHoloSC.LABEL);
        if (box.hatchCount == 0) {
            fit(Lang.tr("sc.gui.factory.nohatches"), 82, ROW_Y + 2, SR - 82, GuiHoloSC.WARN);
        }
        for (int r = 0; r < Math.min(box.hatchCount, ROWS); r++) {
            int[] h = box.hatches[r];
            int ry = ROW_Y + r * ROW_H + 2;
            fit(Lang.tr(h[3] == 0 ? "sc.gui.factory.hatch.items" : "sc.gui.factory.hatch.fluids"), 82, ry, 46, GuiHoloSC.VALUE);
            int[] l = te.local(h[0], h[1], h[2]);
            if (!chain.hatchButton(r)) {
                fit(wall(l), 130, ry, 62, GuiHoloSC.VALUE);
            }
            List<String> tip = new ArrayList<String>();
            tip.add(wall(l));
            if (l[1] == 1 || l[2] == 0 || l[2] == n - 1 || l[0] == 0 || l[0] == n - 1) {
                tip.add(Lang.tr("sc.gui.factory.row." + Math.max(0, Math.min(2, l[1]))));
            }
            tip.add(Lang.tr("sc.gui.factory.pos", h[0], h[1], h[2]));
            TextFitSC.hover(guiLeft + 82, guiTop + ry - 1, chain.hatchButton(r) ? 46 : 110, ROW_H, tip);
        }
        if (box.hatchCount > ROWS) {
            fit(Lang.tr("sc.gui.factory.more", box.hatchCount - ROWS), 82, ROW_Y + ROWS * ROW_H + 1, SR - 82, GuiHoloSC.IDLE);
        }
        int sockets = te.count(TileEntityFactorySC.C_SOCKET);
        fit(Lang.tr("sc.gui.factory.power", sockets, box.euPerTick), 82, SY + SH - 11, SR - 82,
                sockets == 0 ? GuiHoloSC.WARN : box.euPerTick > 0 ? GuiHoloSC.OK : GuiHoloSC.IDLE);
    }

    /** Which wall of the box (a, b, c) is in, looking at the controller. */
    private String wall(int[] l) {
        return Lang.tr("sc.gui.factory.wall." + (l[2] <= 0 ? "front" : l[2] >= n - 1 ? "back" : l[0] <= 0 ? "left"
                : l[0] >= n - 1 ? "right" : l[1] > 1 ? "top" : "bottom"));
    }

    private static ItemStack module(UpgradeType t) {
        return new ItemStack(ModItems.upgrade, 1, t.ordinal());
    }

    /** The module slots and, row by row, what the plant has from them. */
    private void modulesFront() {
        fit(Lang.tr("sc.gui.factory.modules"), ContainerFactorySC.MODULE_X - 4, SY + 6, 50, GuiHoloSC.LABEL);
        TextFitSC.help(fontRendererObj, ContainerFactorySC.MODULE_X + 13, ContainerFactorySC.MODULE_Y + 40,
                Lang.tr("sc.gui.factory.modules.help"), guiLeft, guiTop);
        int over = te.upgradeCount(UpgradeType.OVERCLOCKER), eject = te.upgradeCount(UpgradeType.EJECTOR),
                pull = te.upgradeCount(UpgradeType.PULLER), tank = te.upgradeCount(UpgradeType.TANK_EXTENSION),
                store = te.upgradeCount(UpgradeType.ENERGY_STORAGE);
        boolean any = te.acceptsAnyVoltage(), volt = any || te.upgradeCount(UpgradeType.TRANSFORMER) > 0;
        String yes = Lang.tr("sc.gui.factory.m.on"), no = Lang.tr("sc.gui.factory.m.off");
        moduleRow(0, UpgradeType.OVERCLOCKER, over > 0, Lang.tr("sc.gui.factory.m.over",
                speed(over), String.format(java.util.Locale.ROOT, "%.1f", Math.pow(1.6, over))));
        moduleRow(1, any ? UpgradeType.UNIVERSAL_TRANSFORMER : UpgradeType.TRANSFORMER, volt, any ? Lang.tr("sc.gui.factory.m.any")
                : Lang.tr("sc.gui.factory.m.volt", te.inputTier().name(), num(te.inputTier().getVoltage())));
        moduleRow(2, UpgradeType.ENERGY_STORAGE, store > 0, Lang.tr("sc.gui.factory.m.buffer", num(te.getMaxEnergyStored())));
        moduleRow(3, UpgradeType.TANK_EXTENSION, tank > 0, Lang.tr("sc.gui.factory.m.tank", num(te.tankCapacity())));
        moduleRow(4, UpgradeType.EJECTOR, eject > 0, Lang.tr("sc.gui.factory.m.eject", eject > 0 ? yes : no));
        moduleRow(5, UpgradeType.PULLER, pull > 0, Lang.tr("sc.gui.factory.m.pull", pull > 0 ? yes : no));
    }

    /** How many times faster `over` overclockers make a machine. */
    static String speed(int over) {
        return String.format(java.util.Locale.ROOT, "%.1f", Math.pow(1 / 0.7, over));
    }

    private void moduleRow(int r, UpgradeType t, boolean on, String text) {
        int y = SY + 7 + r * 18;
        item(module(t), 78, y);
        fit(text, 99, y + 4, SR - 99, on ? GuiHoloSC.OK : GuiHoloSC.LABEL);
        List<String> tip = new ArrayList<String>();
        tip.add(module(t).getDisplayName());
        tip.add(Lang.tr("sc.gui.factory.m.tip." + t.name().toLowerCase(java.util.Locale.ROOT)));
        TextFitSC.hover(guiLeft + 78, guiTop + y, SR - 78, 17, tip);
    }

    private void buildFront() {
        for (int c = 0; c < n; c++) {
            for (int a = 0; a < n; a++) {
                int px = GRID_X + a * cell, py = GRID_Y + (n - 1 - c) * cell;
                int code = te.cell(te.cellIndex(a, layer(), c));
                ItemStack icon = iconOf(code & ~TileEntityFactorySC.BAD);
                if (icon != null) {
                    GL11.glPushMatrix();
                    GL11.glTranslatef(px, py, 0F);
                    GL11.glScalef((cell - 2) / 16F, (cell - 2) / 16F, 1F);
                    item(icon, 0, 0);
                    GL11.glPopMatrix();
                }
                if ((code & TileEntityFactorySC.BAD) != 0) {
                    fontRendererObj.drawStringWithShadow("!", px + cell / 2 - 3, py + cell / 2 - 5, 0xFF5050);
                }
                TextFitSC.hover(guiLeft + px, guiTop + py, cell - 2, cell - 2, cellName(code));
            }
        }
        fitC(Lang.tr("sc.gui.factory.front"), GRID_X - 2, GRID_Y + n * cell, n * cell, GuiHoloSC.IDLE);
        if (te.height() == TileEntityFactorySC.SY) {
            fit(Lang.tr("sc.gui.factory.layer"), GRID_X + 62, SY + 8, 40, GuiHoloSC.LABEL);
        }
        // the checklist
        int lx = 118, ly = SY + 6;
        int items = te.count(TileEntityFactorySC.C_ITEM_HATCH), fluids = te.count(TileEntityFactorySC.C_FLUID_HATCH),
                sockets = te.count(TileEntityFactorySC.C_SOCKET);
        int p = te.problems();
        ly = check(lx, ly, (p & TileEntityFactorySC.P_FRAME) == 0, true, Lang.tr("sc.gui.factory.ck.frame" + plant));
        ly = check(lx, ly, (p & TileEntityFactorySC.P_INSIDE) == 0, true, Lang.tr("sc.gui.factory.ck.inside"));
        if (te.kinds() > 0) {
            int missing = missing(true), spare = missing(false), all = te.kinds();
            ly = check(lx, ly, missing < 0, true, missing < 0 ? spare < 0 ? Lang.tr("sc.gui.factory.elec.ck.machines", all)
                    : Lang.tr("sc.gui.factory.elec.ck.without", machineName(spare)) : Lang.tr("sc.gui.factory.elec.ck.missing", machineName(missing)));
        } else if (te.advanced()) {
            ly = kinds(lx, ly);
        } else {
            for (int s = 0; s < TileEntityFactorySC.STAGES; s++) {
                int there = box.stageCount[s];
                ly = check(lx, ly, there > 0, s == 0, Lang.tr("sc.gui.factory.stage." + STAGE_KEYS[s] + ".full") + ": " + there
                        + (there == 0 && s > 0 ? " - " + Lang.tr("sc.gui.factory.skip") : ""));
            }
        }
        ly = check(lx, ly, items > 0, false, Lang.tr("sc.gui.factory.ck.items", items));
        ly = check(lx, ly, fluids > 0, false, Lang.tr("sc.gui.factory.ck.fluids", fluids));
        ly = check(lx, ly, sockets > 0, false, Lang.tr("sc.gui.factory.ck.sockets", sockets));
        if (elec != null) {
            int need = elec.info(TileEntityFactoryElecSC.I_SINKS), there = te.count(TileEntityFactorySC.C_RADIATOR);
            check(lx, ly, SR - lx, there >= need ? 0xFF5AE66E : 0xFFFFB040, there >= need ? GuiHoloSC.VALUE : GuiHoloSC.WARN,
                    Lang.tr("sc.gui.factory.elec.sinks", there, need));
            ly = te.formed() && there < need ? chain.lines(Lang.tr("sc.gui.factory.elec.hot"), lx + 10, ly + 10, SR - lx - 10, SY + 80, GuiHoloSC.WARN) : ly + 9;
        }
        if (te.formed()) {
            fit(Lang.tr("sc.gui.factory.formed"), lx, ly + 1, SR - lx, GuiHoloSC.OK);
        } else if (te.badCount() > 0) {
            int[] at = te.badAt();
            fit(Lang.tr("sc.gui.factory.bad", te.badCount(), at[0], at[1], at[2]), lx, ly + 1, SR - lx, GuiHoloSC.BAD);
        } else {
            fit(te.kinds() > 0 ? Lang.tr("sc.gui.factory.elec.ck.missing", machineName(Math.max(0, missing(true)))) : Lang.tr("sc.gui.factory.needCrusher"), lx, ly + 1, SR - lx, GuiHoloSC.BAD);
        }
    }

    /** The first kind of machines the plant lacks (-1: none); `required` - of those it can't do without. */
    private int missing(boolean required) {
        int k = 0;
        while (k < te.kinds() && (te.machines(k) > 0 || required && !te.required(k))) {
            k++;
        }
        return k < te.kinds() ? k : -1;
    }

    private String machineName(int kind) {
        return BlockMachineSC.stackOf(te.kind(kind), 1).getDisplayName();
    }

    /** The improved plant's machines in two columns. */
    private int kinds(int x, int y) {
        int w = (SR - x) / 2;
        for (int k = 0; k < TileEntityFactoryAdvSC.KINDS; k++) {
            int there = te.count(TileEntityFactoryAdvSC.codeOf(k)) + (k == TileEntityFactoryAdvSC.K_FURNACE ? te.count(TileEntityFactorySC.C_INDUCTION) : 0);
            check(x + k % 2 * w, y + k / 2 * 9, w, there > 0, k == 0, Lang.tr("sc.gui.factory.line.kind." + k) + ": " + there);
        }
        return y + (TileEntityFactoryAdvSC.KINDS + 1) / 2 * 9;
    }

    /** A checklist line with its lamp: green - ok, red - required and missing, grey - optional and missing. */
    private int check(int x, int y, boolean ok, boolean required, String text) {
        return check(x, y, SR - x, ok, required, text);
    }

    private int check(int x, int y, int w, boolean ok, boolean required, String text) {
        return check(x, y, w, ok ? 0xFF5AE66E : required ? 0xFFFF5A50 : 0xFF5A6A7A, ok ? GuiHoloSC.VALUE : required ? GuiHoloSC.BAD : GuiHoloSC.IDLE, text);
    }

    private int check(int x, int y, int w, int lamp, int colour, String text) {
        rect(x, y + 1, 6, 6, 0xFF04080C);
        rect(x + 1, y + 2, 4, 4, lamp);
        fit(text, x + 10, y, w - 12, colour);
        return y + 9;
    }

    private ItemStack iconOf(int code) {
        switch (code) {
            case TileEntityFactorySC.C_CASING:
                return new ItemStack(te.wall(), 1, BlockFactorySC.CASING);
            case TileEntityFactorySC.C_VENT:
                return new ItemStack(te.wall(), 1, BlockFactorySC.VENT);
            case TileEntityFactorySC.C_CONTROLLER:
                return new ItemStack(te.wall(), 1, BlockFactorySC.CONTROLLER);
            case TileEntityFactorySC.C_ITEM_HATCH:
                return new ItemStack(te.wall(), 1, BlockFactorySC.ITEM_HATCH);
            case TileEntityFactorySC.C_FLUID_HATCH:
                return new ItemStack(te.wall(), 1, BlockFactorySC.FLUID_HATCH);
            case TileEntityFactorySC.C_SOCKET:
                return new ItemStack(te.wall(), 1, BlockFactorySC.SOCKET);
            case TileEntityFactorySC.C_RADIATOR:
                return new ItemStack(te.wall(), 1, BlockFactorySC.RADIATOR);
            case TileEntityFactorySC.C_DISPOSAL:
                return new ItemStack(ModBlocks.disposalTank);
            default:
                MachineType t = te.machineAt(code);
                return t == null ? null : BlockMachineSC.stackOf(t, 1);
        }
    }

    private String cellName(int code) {
        boolean bad = (code & TileEntityFactorySC.BAD) != 0;
        int c = code & ~TileEntityFactorySC.BAD;
        String what = c == TileEntityFactorySC.C_AIR ? Lang.tr("sc.gui.factory.cell.air")
                : c == TileEntityFactorySC.C_WRONG ? Lang.tr("sc.gui.factory.cell.wrong") : iconOf(c).getDisplayName();
        return bad ? Lang.tr("sc.gui.factory.cell.bad", what) : what;
    }

    String statusText() {
        int s = te.status();
        if (s == TileEntityFactorySC.S_IDLE && chem) {
            return Lang.tr("sc.gui.factory.status.idle.chem");
        }
        if (s == TileEntityFactorySC.S_IDLE && elec != null) {
            return Lang.tr(elec.ordered() ? "sc.gui.factory.elec.done" : "sc.gui.factory.status.idle.elec");
        }
        return Lang.tr("sc.gui.factory.status." + STATUS_KEYS[s >= 0 && s < STATUS_KEYS.length ? s : 0]);
    }

    int statusColour() {
        int s = te.status();
        return s == TileEntityFactorySC.S_WORKING ? GuiHoloSC.OK : s == TileEntityFactorySC.S_IDLE ? GuiHoloSC.LABEL
                : s == TileEntityFactorySC.S_UNFORMED ? GuiHoloSC.BAD : GuiHoloSC.WARN;
    }

    @Override
    public void drawScreen(int mx, int my, float partial) {
        TextFitSC.beginFrame();
        super.drawScreen(mx, my, partial);
        if (modeButton.visible) {
            TextFitSC.hover(modeButton.xPosition, modeButton.yPosition, 116, 14, Lang.tr("sc.gui.factory.last.help"));
        }
        if (takeButton.visible) {
            TextFitSC.hover(takeButton.xPosition, takeButton.yPosition, 66, 14, Lang.tr("sc.gui.factory.take.help"));
        }
        List<String> tip = TextFitSC.hoverAt(mx, my);
        if (tip != null && !(box.tab() == ContainerFactorySC.TAB_CHAIN && chain.moving())) {
            drawHoveringText(GuiGaugeSC.wrapTooltip(fontRendererObj, tip, width), mx, my, fontRendererObj);
        }
    }

    void item(ItemStack s, int x, int y) {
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

    void fit(String text, int x, int y, int w, int colour) {
        TextFitSC.draw(fontRendererObj, text, x, y, w, colour, guiLeft, guiTop);
    }

    void fitC(String text, int x, int y, int w, int colour) {
        TextFitSC.drawCentered(fontRendererObj, text, x, y, w, colour, false, guiLeft, guiTop);
    }

    static void rect(int x, int y, int w, int h, int c) {
        if (w > 0 && h > 0) {
            drawRect(x, y, x + w, y + h, c);
        }
    }

    static String num(long v) {
        String s = com.sc.bridge.BridgeMathSC.group(v);
        return "ru".equals(Lang.trOr("sc.book.lang", "en")) ? s : s.replace(' ', ',');
    }

    private static String shortEu(int eu) {
        return eu >= 10000 ? (eu / 1000) + "k" : String.valueOf(eu);
    }
}
