package com.sc.inventory;

import java.util.List;

import org.lwjgl.opengl.GL11;

import com.sc.manual.Lang;
import com.sc.tileentity.TileEntityAutofarmSC;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.entity.player.InventoryPlayer;

/**
 * The Autofarm's screen (GuiBigSC's layout, as the Livestock Controller's): the status on top, the three planting modes and
 * «В центр» / «Показать»; the seeds, the fertiliser and the output on the left; the crops (a pick, the stripes' crops or the
 * shares) and the zone's offsets on the right; the field's size, the water and the planted cells beside the module row.
 */
public class GuiAutofarmSC extends GuiContainer {

    private final TileEntityAutofarmSC te;
    private GuiPowerSC power;
    private static final int RX = 138, MINUS_X = 166, PLUS_X = 194, BTN = 12, BTN_H = 9;
    private static final int CROP_Y = 45, ROW = 9, OFF_Y = 85;
    private static final String[] AXES = {"X", "Y", "Z"};

    public GuiAutofarmSC(InventoryPlayer inv, TileEntityAutofarmSC te) {
        super(new ContainerAutofarmSC(inv, te));
        this.te = te;
        xSize = GuiBigSC.W;
        ySize = GuiBigSC.H;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void initGui() {
        super.initGui();
        buttonList.clear();
        power = new GuiPowerSC(te, ContainerAutofarmSC.BTN_POWER, ContainerAutofarmSC.BTN_REDSTONE);
        power.addButtons(buttonList, guiLeft, guiTop);
        int x = guiLeft, y = guiTop;
        for (int m = 0; m < TileEntityAutofarmSC.MODES; m++) {
            buttonList.add(new GuiFieldGeneratorSC.HoloButton(ContainerAutofarmSC.BTN_MODE + m, x + 12 + m * 42, y + 34, 40, 10, ""));
        }
        buttonList.add(new GuiFieldGeneratorSC.HoloButton(ContainerAutofarmSC.BTN_CENTRE, x + RX, y + 34, 33, 10, ""));
        buttonList.add(new GuiFieldGeneratorSC.HoloButton(ContainerAutofarmSC.BTN_SHOW, x + RX + 35, y + 34, 33, 10, ""));
        for (int c = 0; c < TileEntityAutofarmSC.CROPS; c++) {
            int by = y + CROP_Y + c * ROW;
            buttonList.add(new GuiFieldGeneratorSC.HoloButton(ContainerAutofarmSC.BTN_CROP + c, x + RX, by, 68, BTN_H, ""));
            buttonList.add(new GuiFieldGeneratorSC.HoloButton(ContainerAutofarmSC.BTN_SHARE + c * 2, x + MINUS_X, by, BTN, BTN_H, "-"));
            buttonList.add(new GuiFieldGeneratorSC.HoloButton(ContainerAutofarmSC.BTN_SHARE + c * 2 + 1, x + PLUS_X, by, BTN, BTN_H, "+"));
        }
        for (int a = 0; a < 3; a++) {
            int by = y + OFF_Y + a * ROW;
            buttonList.add(new GuiFieldGeneratorSC.HoloButton(ContainerAutofarmSC.BTN_OFFSET + a * 2, x + MINUS_X, by, BTN, BTN_H, "-"));
            buttonList.add(new GuiFieldGeneratorSC.HoloButton(ContainerAutofarmSC.BTN_OFFSET + a * 2 + 1, x + PLUS_X, by, BTN, BTN_H, "+"));
        }
        refresh();
    }

    private void refresh() {
        boolean shares = te.getMode() == TileEntityAutofarmSC.MODE_SHARES;
        for (Object o : buttonList) {
            GuiButton b = (GuiButton) o;
            int m = b.id - ContainerAutofarmSC.BTN_MODE, c = b.id - ContainerAutofarmSC.BTN_CROP, s = b.id - ContainerAutofarmSC.BTN_SHARE;
            if (m >= 0 && m < TileEntityAutofarmSC.MODES) {
                b.displayString = (te.getMode() == m ? "§a" : "§7") + Lang.tr("sc.autofarm.mode." + m);
            } else if (c >= 0 && c < TileEntityAutofarmSC.CROPS) {
                b.visible = !shares;
                boolean lit = te.getMode() == TileEntityAutofarmSC.MODE_STRIPES ? te.inStripes(c) : te.getCrop() == c;
                b.displayString = (lit ? "§a" : "§7") + Lang.tr("sc.autofarm.crop." + c);
            } else if (s >= 0 && s < TileEntityAutofarmSC.CROPS * 2) {
                b.visible = shares;
            } else if (b.id == ContainerAutofarmSC.BTN_CENTRE) {
                b.displayString = Lang.tr("sc.livestock.btn.centre");
            } else if (b.id == ContainerAutofarmSC.BTN_SHOW) {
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
        if (power.allowClick(button)) {
            mc.playerController.sendEnchantPacket(inventorySlots.windowId, button.id);
        }
    }

    // ------------------------------------------------------------------ background

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        int x = guiLeft, y = guiTop;
        GuiBigSC.window(x, y, true, TileEntityAutofarmSC.UPGRADE_SLOTS);
        GuiHoloSC.screen(x + GuiBigSC.SCREEN_X, y + GuiBigSC.SCREEN_Y, GuiBigSC.SCREEN_W, GuiBigSC.SCREEN_H);
        for (int i = 0; i < TileEntityAutofarmSC.SEED_SLOTS; i++) {
            GuiHoloSC.slot(x + ContainerAutofarmSC.SEED_X + (i % 3) * 18, y + ContainerAutofarmSC.SEED_Y + (i / 3) * 18, false);
        }
        for (int i = 0; i < TileEntityAutofarmSC.FERT_SLOTS; i++) {
            GuiHoloSC.slot(x + ContainerAutofarmSC.FERT_X + i * 18, y + ContainerAutofarmSC.FERT_Y,
                    te.getStackInSlot(TileEntityAutofarmSC.FIRST_FERT + i) != null);
        }
        for (int i = 0; i < TileEntityAutofarmSC.OUT_SLOTS; i++) {
            GuiHoloSC.slot(x + ContainerAutofarmSC.OUT_X + (i % 3) * 18, y + ContainerAutofarmSC.OUT_Y + (i / 3) * 18,
                    te.getStackInSlot(TileEntityAutofarmSC.FIRST_OUT + i) != null);
        }
        drawRect(x + RX - 4, y + 47, x + RX - 3, y + 113, 0xFF1E3444);
        drawRect(x + RX, y + OFF_Y - 3, x + RX + 68, y + OFF_Y - 2, 0xFF1E3444);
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
        if (st == TileEntityAutofarmSC.ST_NO_SEEDS) {
            return Lang.tr("sc.autofarm.status.1", Lang.tr("sc.autofarm.seed." + te.getMissing()));
        }
        return Lang.tr("sc.autofarm.status." + st);
    }

    private static int statusColor(int st) {
        switch (st) {
            case TileEntityAutofarmSC.ST_READY:
            case TileEntityAutofarmSC.ST_WORKING: return GuiHoloSC.OK;
            case TileEntityAutofarmSC.ST_OFF: return GuiHoloSC.IDLE;
            default: return GuiHoloSC.WARN;
        }
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        fit(Lang.tr("tile.siliconage.autofarm.name"), 8, 5, GuiBigSC.titleRoom(fontRendererObj, te.getTier()), GuiGaugeSC.TITLE_COLOR);
        GuiGaugeSC.drawTierBadge(fontRendererObj, te.getTier(), GuiBigSC.W - 6, 3);
        GuiBigSC.labels(fontRendererObj, Lang.tr("sc.gui.upgrades"), Lang.tr("container.inventory"));
        int cap = GuiHoloSC.CYAN & 0xFFFFFF, c = GuiHoloSC.VALUE, dim = GuiHoloSC.LABEL, st = te.getStatus();
        String caption = Lang.tr("sc.autofarm.cap");
        fontRendererObj.drawString(caption, 12, 24, cap);
        int cw = fontRendererObj.getStringWidth(caption);
        fit(statusText(st), 16 + cw, 24, 206 - 16 - cw - 2, statusColor(st));
        fit(Lang.tr("sc.autofarm.seeds"), ContainerAutofarmSC.SEED_X, 47, 54, dim);
        fit(Lang.tr("sc.livestock.out"), ContainerAutofarmSC.OUT_X, 47, 54, dim);
        fit(Lang.tr("sc.autofarm.fert"), ContainerAutofarmSC.FERT_X + 38, ContainerAutofarmSC.FERT_Y + 4, 22, dim);
        if (te.getMode() == TileEntityAutofarmSC.MODE_SHARES) {
            for (int k = 0; k < TileEntityAutofarmSC.CROPS; k++) {
                int ry = CROP_Y + k * ROW, v = te.getShare(k);
                fit(Lang.tr("sc.autofarm.crop." + k), RX, ry + 1, 26, dim);
                centred(v * 10 + "%", MINUS_X + BTN, ry + 1, PLUS_X - MINUS_X - BTN, v == 0 ? GuiHoloSC.IDLE : c);
            }
        }
        for (int a = 0; a < 3; a++) {
            int oy = OFF_Y + a * ROW, v = te.getOffset(a);
            fit(Lang.tr("sc.livestock.offset", AXES[a]), RX, oy + 1, 26, dim);
            centred((v > 0 ? "+" : "") + v, MINUS_X + BTN, oy + 1, PLUS_X - MINUS_X - BTN, v == 0 ? GuiHoloSC.IDLE : c);
        }
        int tx = GuiBigSC.UPG_TEXT_X, tw = GuiBigSC.UPG_TEXT_W;
        fit(Lang.tr("sc.autofarm.zone", te.zoneSize(), te.zoneSize(), te.getPlanted()), tx, GuiBigSC.UPG_Y - 5, tw, 0x404040);
        int w = te.getWater();
        fit(Lang.tr("sc.autofarm.water", w, TileEntityAutofarmSC.TANK), tx, GuiBigSC.UPG_Y + 4, tw,
                w < TileEntityAutofarmSC.WATER_MB ? 0x905020 : 0x505864);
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
                String key = b.id == ContainerAutofarmSC.BTN_SHOW ? "sc.livestock.tip.show"
                        : b.id == ContainerAutofarmSC.BTN_CENTRE ? "sc.livestock.tip.centre"
                        : b.id >= ContainerAutofarmSC.BTN_MODE && b.id < ContainerAutofarmSC.BTN_MODE + TileEntityAutofarmSC.MODES
                        ? "sc.autofarm.tip.mode." + (b.id - ContainerAutofarmSC.BTN_MODE)
                        : b.id >= ContainerAutofarmSC.BTN_CROP && b.id < ContainerAutofarmSC.BTN_CROP + TileEntityAutofarmSC.CROPS
                        ? "sc.autofarm.tip.crop." + (te.getMode() == TileEntityAutofarmSC.MODE_STRIPES ? 1 : 0) : null;
                if (key != null) {
                    tip = new java.util.ArrayList<String>();
                    tip.add(Lang.tr(key, TileEntityAutofarmSC.SHOW_TICKS / 20));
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
