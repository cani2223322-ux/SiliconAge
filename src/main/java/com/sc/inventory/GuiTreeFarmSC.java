package com.sc.inventory;

import java.util.List;

import org.lwjgl.opengl.GL11;

import com.sc.manual.Lang;
import com.sc.tileentity.TileEntityTreeFarmSC;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.entity.player.InventoryPlayer;

/**
 * The Tree Farm's screen (GuiBigSC's layout, as the Autofarm's): the status on top, the three planting modes, «Поле» / «Деревья»
 * and «Показать»; the saplings, the fertiliser and the output on the left; on the right one of two pages - the seven kinds (a pick,
 * the stripes' kinds or the shares) or the field (the offsets, «В центр»); the field's size and the trees beside the module row.
 */
public class GuiTreeFarmSC extends GuiContainer {

    private final TileEntityTreeFarmSC te;
    private GuiPowerSC power;
    private static final int RX = 138, MINUS_X = 166, PLUS_X = 194, BTN = 12, BTN_H = 9;
    private static final int LIST_Y = 45, ROW = 9;
    /** The page switch never goes to the server: the page is the screen's own. */
    private static final int BTN_PAGE = 900;
    private static final String[] AXES = {"X", "Y", "Z"};
    /** false: the kinds; true: the field. */
    private boolean fieldPage;

    public GuiTreeFarmSC(InventoryPlayer inv, TileEntityTreeFarmSC te) {
        super(new ContainerTreeFarmSC(inv, te));
        this.te = te;
        xSize = GuiBigSC.W;
        ySize = GuiBigSC.H;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void initGui() {
        super.initGui();
        buttonList.clear();
        power = new GuiPowerSC(te, ContainerTreeFarmSC.BTN_POWER, ContainerTreeFarmSC.BTN_REDSTONE);
        power.addButtons(buttonList, guiLeft, guiTop);
        int x = guiLeft, y = guiTop;
        for (int m = 0; m < TileEntityTreeFarmSC.MODES; m++) {
            buttonList.add(new GuiFieldGeneratorSC.HoloButton(ContainerTreeFarmSC.BTN_MODE + m, x + 12 + m * 42, y + 34, 40, 10, ""));
        }
        buttonList.add(new GuiFieldGeneratorSC.HoloButton(BTN_PAGE, x + RX, y + 34, 33, 10, ""));
        buttonList.add(new GuiFieldGeneratorSC.HoloButton(ContainerTreeFarmSC.BTN_SHOW, x + RX + 35, y + 34, 33, 10, ""));
        for (int t = 0; t < TileEntityTreeFarmSC.TREES; t++) {
            int by = y + LIST_Y + t * ROW;
            buttonList.add(new GuiFieldGeneratorSC.HoloButton(ContainerTreeFarmSC.BTN_TREE + t, x + RX, by, 68, BTN_H, ""));
            buttonList.add(new GuiFieldGeneratorSC.HoloButton(ContainerTreeFarmSC.BTN_SHARE + t * 2, x + MINUS_X, by, BTN, BTN_H, "-"));
            buttonList.add(new GuiFieldGeneratorSC.HoloButton(ContainerTreeFarmSC.BTN_SHARE + t * 2 + 1, x + PLUS_X, by, BTN, BTN_H, "+"));
        }
        for (int a = 0; a < 3; a++) {
            int by = y + LIST_Y + a * ROW;
            buttonList.add(new GuiFieldGeneratorSC.HoloButton(ContainerTreeFarmSC.BTN_OFFSET + a * 2, x + MINUS_X, by, BTN, BTN_H, "-"));
            buttonList.add(new GuiFieldGeneratorSC.HoloButton(ContainerTreeFarmSC.BTN_OFFSET + a * 2 + 1, x + PLUS_X, by, BTN, BTN_H, "+"));
        }
        buttonList.add(new GuiFieldGeneratorSC.HoloButton(ContainerTreeFarmSC.BTN_CENTRE, x + RX, y + LIST_Y + 3 * ROW + 3, 68, BTN_H + 1, ""));
        refresh();
    }

    private static boolean between(int id, int from, int n) {
        return id >= from && id < from + n;
    }

    private void refresh() {
        boolean shares = te.getMode() == TileEntityTreeFarmSC.MODE_SHARES;
        for (Object o : buttonList) {
            GuiButton b = (GuiButton) o;
            int id = b.id;
            if (between(id, ContainerTreeFarmSC.BTN_MODE, TileEntityTreeFarmSC.MODES)) {
                int m = id - ContainerTreeFarmSC.BTN_MODE;
                b.displayString = (te.getMode() == m ? "§a" : "§7") + Lang.tr("sc.autofarm.mode." + m);
            } else if (between(id, ContainerTreeFarmSC.BTN_TREE, TileEntityTreeFarmSC.TREES)) {
                int t = id - ContainerTreeFarmSC.BTN_TREE;
                b.visible = !fieldPage && !shares;
                boolean lit = te.getMode() == TileEntityTreeFarmSC.MODE_STRIPES ? te.inStripes(t) : te.getTree() == t;
                b.displayString = (lit ? "§a" : "§7") + Lang.tr("sc.treefarm.tree." + t);
            } else if (between(id, ContainerTreeFarmSC.BTN_SHARE, TileEntityTreeFarmSC.TREES * 2)) {
                b.visible = !fieldPage && shares;
            } else if (between(id, ContainerTreeFarmSC.BTN_OFFSET, 6) || id == ContainerTreeFarmSC.BTN_CENTRE) {
                b.visible = fieldPage;
                if (id == ContainerTreeFarmSC.BTN_CENTRE) {
                    b.displayString = Lang.tr("sc.livestock.btn.centre");
                }
            } else if (id == BTN_PAGE) {
                b.displayString = Lang.tr(fieldPage ? "sc.treefarm.btn.trees" : "sc.treefarm.btn.field");
            } else if (id == ContainerTreeFarmSC.BTN_SHOW) {
                b.displayString = (te.isShowing() ? "§a" : "") + Lang.tr("sc.livestock.btn.show");
            }
        }
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        refresh();
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == BTN_PAGE) {
            fieldPage = !fieldPage;
            refresh();
            return;
        }
        if (power.allowClick(button)) {
            mc.playerController.sendEnchantPacket(inventorySlots.windowId, button.id);
        }
    }

    // ------------------------------------------------------------------ background

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        int x = guiLeft, y = guiTop;
        GuiBigSC.window(x, y, true, TileEntityTreeFarmSC.UPGRADE_SLOTS);
        GuiHoloSC.screen(x + GuiBigSC.SCREEN_X, y + GuiBigSC.SCREEN_Y, GuiBigSC.SCREEN_W, GuiBigSC.SCREEN_H);
        for (int i = 0; i < TileEntityTreeFarmSC.SAPLING_SLOTS; i++) {
            GuiHoloSC.slot(x + ContainerTreeFarmSC.SEED_X + (i % 3) * 18, y + ContainerTreeFarmSC.SEED_Y + (i / 3) * 18, false);
        }
        for (int i = 0; i < TileEntityTreeFarmSC.FERT_SLOTS; i++) {
            GuiHoloSC.slot(x + ContainerTreeFarmSC.FERT_X + i * 18, y + ContainerTreeFarmSC.FERT_Y,
                    te.getStackInSlot(TileEntityTreeFarmSC.FIRST_FERT + i) != null);
        }
        for (int i = 0; i < TileEntityTreeFarmSC.OUT_SLOTS; i++) {
            GuiHoloSC.slot(x + ContainerTreeFarmSC.OUT_X + (i % 3) * 18, y + ContainerTreeFarmSC.OUT_Y + (i / 3) * 18,
                    te.getStackInSlot(TileEntityTreeFarmSC.FIRST_OUT + i) != null);
        }
        drawRect(x + RX - 4, y + 47, x + RX - 3, y + 113, 0xFF1E3444);
        GuiEnergyGaugeSC.draw(x + GuiBigSC.GAUGE_X, y + GuiPowerSC.GAUGE_Y, GuiBigSC.GAUGE_W, GuiPowerSC.GAUGE_H,
                (float) te.getEnergyStored() / Math.max(1, te.getMaxEnergyStored()));
        GuiHoloSC.glint(x + GuiBigSC.SCREEN_X, y + GuiBigSC.SCREEN_Y, GuiBigSC.SCREEN_W, GuiBigSC.SCREEN_H);
        GL11.glColor4f(1F, 1F, 1F, 1F);
    }

    // ------------------------------------------------------------------ texts

    private void fit(String text, int x, int y, int maxW, int color) {
        TextFitSC.draw(fontRendererObj, text, x, y, maxW, color, guiLeft, guiTop);
    }

    private void centred(String text, int x, int y, int w, int color) {
        fontRendererObj.drawString(text, x + (w - fontRendererObj.getStringWidth(text)) / 2, y, color);
    }

    private String statusText(int st) {
        if (st == TileEntityTreeFarmSC.ST_NO_SAPLINGS) {
            return Lang.tr("sc.treefarm.status.1", Lang.tr("sc.treefarm.sapling." + te.getMissing()));
        }
        return Lang.tr("sc.treefarm.status." + st);
    }

    private static int statusColor(int st) {
        switch (st) {
            case TileEntityTreeFarmSC.ST_READY:
            case TileEntityTreeFarmSC.ST_WORKING: return GuiHoloSC.OK;
            case TileEntityTreeFarmSC.ST_OFF: return GuiHoloSC.IDLE;
            default: return GuiHoloSC.WARN;
        }
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        fit(Lang.tr("tile.siliconage.treefarm.name"), 8, 5, GuiBigSC.titleRoom(fontRendererObj, te.getTier()), GuiGaugeSC.TITLE_COLOR);
        GuiGaugeSC.drawTierBadge(fontRendererObj, te.getTier(), GuiBigSC.W - 6, 3);
        GuiBigSC.labels(fontRendererObj, Lang.tr("sc.gui.upgrades"), Lang.tr("container.inventory"));
        int cap = GuiHoloSC.CYAN & 0xFFFFFF, c = GuiHoloSC.VALUE, dim = GuiHoloSC.LABEL, st = te.getStatus();
        String caption = Lang.tr("sc.treefarm.cap");
        fontRendererObj.drawString(caption, 12, 24, cap);
        int cw = fontRendererObj.getStringWidth(caption);
        fit(statusText(st), 16 + cw, 24, 206 - 16 - cw - 2, statusColor(st));
        fit(Lang.tr("sc.treefarm.saplings"), ContainerTreeFarmSC.SEED_X, 47, 54, dim);
        fit(Lang.tr("sc.livestock.out"), ContainerTreeFarmSC.OUT_X, 47, 54, dim);
        fit(Lang.tr("sc.autofarm.fert"), ContainerTreeFarmSC.FERT_X + 38, ContainerTreeFarmSC.FERT_Y + 4, 22, dim);
        if (fieldPage) {
            for (int a = 0; a < 3; a++) {
                int oy = LIST_Y + a * ROW, v = te.getOffset(a);
                fit(Lang.tr("sc.livestock.offset", AXES[a]), RX, oy + 1, 26, dim);
                centred((v > 0 ? "+" : "") + v, MINUS_X + BTN, oy + 1, PLUS_X - MINUS_X - BTN, v == 0 ? GuiHoloSC.IDLE : c);
            }
            int ty = LIST_Y + 3 * ROW + 17;
            fit(Lang.tr(te.shears() ? "sc.treefarm.shears.on" : "sc.treefarm.shears.off"), RX, ty, 68, te.shears() ? c : GuiHoloSC.IDLE);
            fit(Lang.tr(te.taps() ? "sc.treefarm.tap.on" : "sc.treefarm.tap.off"), RX, ty + 10, 68, te.taps() ? c : GuiHoloSC.IDLE);
        } else if (te.getMode() == TileEntityTreeFarmSC.MODE_SHARES) {
            for (int k = 0; k < TileEntityTreeFarmSC.TREES; k++) {
                int ry = LIST_Y + k * ROW, v = te.getShare(k);
                fit(Lang.tr("sc.treefarm.tree." + k), RX, ry + 1, 26, dim);
                centred(v * 10 + "%", MINUS_X + BTN, ry + 1, PLUS_X - MINUS_X - BTN, v == 0 ? GuiHoloSC.IDLE : c);
            }
        }
        int tx = GuiBigSC.UPG_TEXT_X, tw = GuiBigSC.UPG_TEXT_W;
        fit(Lang.tr("sc.treefarm.zone", te.zoneSize(), te.zoneSize(), TileEntityTreeFarmSC.HEIGHT), tx, GuiBigSC.UPG_Y - 5, tw, 0x404040);
        fit(Lang.tr("sc.treefarm.count", te.getPlanted()), tx, GuiBigSC.UPG_Y + 4, tw, 0x505864);
        int[] z = te.zone();
        fit(Lang.tr("sc.livestock.from", z[0], z[1], z[2]), tx, GuiBigSC.UPG_Y + 13, tw, 0x505864);
        power.drawGaugeOff(fontRendererObj);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        TextFitSC.beginFrame();
        super.drawScreen(mouseX, mouseY, partialTicks);
        int mx = mouseX - guiLeft, my = mouseY - guiTop;
        List<String> tip = power.tooltip(mx, my);
        if (tip == null && GuiGaugeSC.isOver(GuiBigSC.GAUGE_X, GuiPowerSC.GAUGE_Y, GuiBigSC.GAUGE_W, GuiPowerSC.GAUGE_H, mx, my)) {
            tip = new java.util.ArrayList<String>();
            tip.add(Lang.tr("sc.gui.energy"));
            tip.add(te.getEnergyStored() + " / " + te.getMaxEnergyStored() + " EU");
        }
        if (tip == null) {
            for (Object o : buttonList) {
                GuiButton b = (GuiButton) o;
                if (!b.visible || mx < b.xPosition - guiLeft || my < b.yPosition - guiTop || mx >= b.xPosition - guiLeft + b.width
                        || my >= b.yPosition - guiTop + b.height) {
                    continue;
                }
                String key = b.id == ContainerTreeFarmSC.BTN_SHOW ? "sc.livestock.tip.show"
                        : b.id == ContainerTreeFarmSC.BTN_CENTRE ? "sc.livestock.tip.centre"
                        : b.id == BTN_PAGE ? "sc.treefarm.tip.page"
                        : between(b.id, ContainerTreeFarmSC.BTN_MODE, TileEntityTreeFarmSC.MODES)
                        ? "sc.treefarm.tip.mode." + (b.id - ContainerTreeFarmSC.BTN_MODE)
                        : between(b.id, ContainerTreeFarmSC.BTN_TREE, TileEntityTreeFarmSC.TREES)
                        ? (b.id - ContainerTreeFarmSC.BTN_TREE == TileEntityTreeFarmSC.T_RUBBER ? "sc.treefarm.tip.rubber"
                        : b.id - ContainerTreeFarmSC.BTN_TREE == TileEntityTreeFarmSC.T_DARK_OAK ? "sc.treefarm.tip.darkoak"
                        : "sc.treefarm.tip.tree." + (te.getMode() == TileEntityTreeFarmSC.MODE_STRIPES ? 1 : 0)) : null;
                if (key != null) {
                    tip = new java.util.ArrayList<String>();
                    tip.add(Lang.tr(key, TileEntityTreeFarmSC.SHOW_TICKS / 20));
                }
            }
        }
        if (tip == null) {
            tip = TextFitSC.hoverAt(mouseX, mouseY);
        }
        if (tip != null) {
            drawHoveringText(GuiGaugeSC.wrapTooltip(fontRendererObj, tip, width), mouseX, mouseY, fontRendererObj);
        }
    }
}
