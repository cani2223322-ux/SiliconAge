package com.sc.inventory;

import java.util.List;

import org.lwjgl.opengl.GL11;

import com.sc.manual.Lang;
import com.sc.tileentity.TileEntityLivestockSC;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Slot;

/**
 * The Livestock Controller's screen (GuiBigSC's layout, the user's mockup of 2026-12-05): the status on top, the three modes,
 * the feed (and in the sheep mode the shears) and the output on the left; the herd limit, the count in the zone, the zone's
 * offsets, «В центр» and «Показать зону» on the right; the zone's size and corners beside the module row; the power switch and
 * the gauge on the right.
 */
public class GuiLivestockSC extends GuiContainer {

    private final TileEntityLivestockSC te;
    private GuiPowerSC power;
    /** The right column: its left edge, the − / + buttons' x. */
    private static final int RX = 138, MINUS_X = 166, PLUS_X = 194, BTN = 12, BTN_H = 10;
    private static final int LIMIT_Y = 47, ZONE_Y = 59, OFF_Y = 70, OFF_STEP = 11, CTRL_Y = 104;
    /** «Откорм»: the switch (left, under the feed), the litter row (in place of the count line), the count line (left, under the switch). */
    private static final int FATTEN_X = 14, FATTEN_Y = 96, FATTEN_W = 54, LITTER_Y = 57, COUNT_Y = 107;
    private static final String[] AXES = {"X", "Y", "Z"};

    public GuiLivestockSC(InventoryPlayer inv, TileEntityLivestockSC te) {
        super(new ContainerLivestockSC(inv, te));
        this.te = te;
        xSize = GuiBigSC.W;
        ySize = GuiBigSC.H;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void initGui() {
        super.initGui();
        buttonList.clear();
        power = new GuiPowerSC(te, ContainerLivestockSC.BTN_POWER, ContainerLivestockSC.BTN_REDSTONE);
        power.addButtons(buttonList, guiLeft, guiTop);
        int x = guiLeft, y = guiTop;
        for (int m = 0; m < TileEntityLivestockSC.MODES; m++) {
            buttonList.add(new GuiFieldGeneratorSC.HoloButton(ContainerLivestockSC.BTN_MODE + m, x + 12 + m * 49, y + 34, 47, 10, ""));
        }
        buttonList.add(new GuiFieldGeneratorSC.HoloButton(ContainerLivestockSC.BTN_LIMIT_DOWN, x + MINUS_X, y + LIMIT_Y, BTN, BTN_H, "-"));
        buttonList.add(new GuiFieldGeneratorSC.HoloButton(ContainerLivestockSC.BTN_LIMIT_UP, x + PLUS_X, y + LIMIT_Y, BTN, BTN_H, "+"));
        for (int a = 0; a < 3; a++) {
            int by = y + OFF_Y + a * OFF_STEP;
            buttonList.add(new GuiFieldGeneratorSC.HoloButton(ContainerLivestockSC.BTN_OFFSET + a * 2, x + MINUS_X, by, BTN, BTN_H, "-"));
            buttonList.add(new GuiFieldGeneratorSC.HoloButton(ContainerLivestockSC.BTN_OFFSET + a * 2 + 1, x + PLUS_X, by, BTN, BTN_H, "+"));
        }
        // «Откорм» (2026-12-06): the switch under the feed (where the sheep's shears go - not for sheep), the litter in the zone row
        buttonList.add(new GuiFieldGeneratorSC.HoloButton(ContainerLivestockSC.BTN_FATTEN, x + FATTEN_X, y + FATTEN_Y, FATTEN_W, 10, ""));
        buttonList.add(new GuiFieldGeneratorSC.HoloButton(ContainerLivestockSC.BTN_LITTER_DOWN, x + MINUS_X, y + LITTER_Y, BTN, BTN_H, "-"));
        buttonList.add(new GuiFieldGeneratorSC.HoloButton(ContainerLivestockSC.BTN_LITTER_UP, x + PLUS_X, y + LITTER_Y, BTN, BTN_H, "+"));
        buttonList.add(new GuiFieldGeneratorSC.HoloButton(ContainerLivestockSC.BTN_CENTRE, x + RX, y + CTRL_Y, 33, 10, ""));
        buttonList.add(new GuiFieldGeneratorSC.HoloButton(ContainerLivestockSC.BTN_SHOW, x + RX + 35, y + CTRL_Y, 33, 10, ""));
        refresh();
    }

    private void refresh() {
        for (Object o : buttonList) {
            GuiButton b = (GuiButton) o;
            int m = b.id - ContainerLivestockSC.BTN_MODE;
            if (m >= 0 && m < TileEntityLivestockSC.MODES) {
                b.displayString = (te.getMode() == m ? "§a" : "§7") + Lang.tr("sc.livestock.mode." + m);
            } else if (b.id == ContainerLivestockSC.BTN_CENTRE) {
                b.displayString = Lang.tr("sc.livestock.btn.centre");
            } else if (b.id == ContainerLivestockSC.BTN_SHOW) {
                b.displayString = (te.isShowing() ? "§a" : "") + Lang.tr("sc.livestock.btn.show");
            } else if (b.id == ContainerLivestockSC.BTN_FATTEN) {
                b.visible = te.getMode() != TileEntityLivestockSC.MODE_SHEEP;
                b.displayString = (te.isFatten() ? "§a" : "§7") + Lang.tr(te.isFatten() ? "sc.livestock.btn.fatten" : "sc.livestock.btn.limitmode");
            } else if (b.id == ContainerLivestockSC.BTN_LITTER_DOWN || b.id == ContainerLivestockSC.BTN_LITTER_UP) {
                b.visible = te.fattening();
            }
        }
        // the shears slot: only in the sheep mode
        Slot shears = (Slot) inventorySlots.inventorySlots.get(TileEntityLivestockSC.SHEARS_SLOT);
        boolean sheep = te.getMode() == TileEntityLivestockSC.MODE_SHEEP;
        shears.xDisplayPosition = sheep ? ContainerLivestockSC.SHEARS_X : ContainerLivestockSC.HIDDEN;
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
        GuiBigSC.window(x, y, true, TileEntityLivestockSC.UPGRADE_SLOTS);
        GuiHoloSC.screen(x + GuiBigSC.SCREEN_X, y + GuiBigSC.SCREEN_Y, GuiBigSC.SCREEN_W, GuiBigSC.SCREEN_H);
        for (int i = 0; i < TileEntityLivestockSC.FEED_SLOTS; i++) {
            GuiHoloSC.slot(x + ContainerLivestockSC.FEED_X + (i % 3) * 18, y + ContainerLivestockSC.FEED_Y + (i / 3) * 18, false);
        }
        if (te.getMode() == TileEntityLivestockSC.MODE_SHEEP) {
            GuiHoloSC.slot(x + ContainerLivestockSC.SHEARS_X, y + ContainerLivestockSC.SHEARS_Y,
                    te.getStackInSlot(TileEntityLivestockSC.SHEARS_SLOT) != null);
        }
        for (int i = 0; i < TileEntityLivestockSC.OUT_SLOTS; i++) {
            GuiHoloSC.slot(x + ContainerLivestockSC.OUT_X + (i % 3) * 18, y + ContainerLivestockSC.OUT_Y + (i / 3) * 18,
                    te.getStackInSlot(TileEntityLivestockSC.FIRST_OUT + i) != null);
        }
        rect(x + RX - 4, y + 47, 1, 66, 0xFF1E3444);              // the right column's divider
        int limit = te.ceiling(), n = te.getInZone();              // the herd bar: how full the pen is («Откорм»: herd + young)
        GuiHoloSC.bar(x + RX, y + ZONE_Y + 9, 68, 1, Math.min(1F, n / (float) Math.max(1, limit)), 20,
                n > limit ? 0xFFFFB040 : 0xFF5AE66E);
        GuiEnergyGaugeSC.draw(x + GuiBigSC.GAUGE_X, y + GuiPowerSC.GAUGE_Y, GuiBigSC.GAUGE_W, GuiPowerSC.GAUGE_H,
                (float) te.getEnergyStored() / Math.max(1, te.getMaxEnergyStored()));
        GuiHoloSC.glint(x + GuiBigSC.SCREEN_X, y + GuiBigSC.SCREEN_Y, GuiBigSC.SCREEN_W, GuiBigSC.SCREEN_H);
        GL11.glColor4f(1F, 1F, 1F, 1F);
    }

    private static void rect(int x, int y, int w, int h, int c) {
        drawRect(x, y, x + w, y + h, c);
    }

    // ------------------------------------------------------------------ texts

    private void fit(String text, int x, int y, int maxW, int color) {
        TextFitSC.draw(fontRendererObj, text, x, y, maxW, color, guiLeft, guiTop);
    }

    private void centred(String text, int x, int y, int w, int color) {
        fontRendererObj.drawString(text, x + (w - fontRendererObj.getStringWidth(text)) / 2, y, color);
    }

    private String statusText(int st) {
        if (st == TileEntityLivestockSC.ST_NO_FEED) {
            return Lang.tr("sc.livestock.status.1", Lang.tr("sc.livestock.feed." + te.getMode()));
        }
        return Lang.tr("sc.livestock.status." + st);
    }

    private static int statusColor(int st) {
        switch (st) {
            case TileEntityLivestockSC.ST_READY:
            case TileEntityLivestockSC.ST_WORKING: return GuiHoloSC.OK;
            case TileEntityLivestockSC.ST_OFF: return GuiHoloSC.IDLE;
            default: return GuiHoloSC.WARN;
        }
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        fit(Lang.tr("tile.siliconage.livestock.name"), 8, 5, GuiBigSC.titleRoom(fontRendererObj, te.getTier()), GuiGaugeSC.TITLE_COLOR);
        GuiGaugeSC.drawTierBadge(fontRendererObj, te.getTier(), GuiBigSC.W - 6, 3);
        GuiBigSC.labels(fontRendererObj, Lang.tr("sc.gui.upgrades"), Lang.tr("container.inventory"));
        int cap = GuiHoloSC.CYAN & 0xFFFFFF, c = GuiHoloSC.VALUE, dim = GuiHoloSC.LABEL, st = te.getStatus();
        String caption = Lang.tr("sc.livestock.cap");
        fontRendererObj.drawString(caption, 12, 24, cap);
        int cw = fontRendererObj.getStringWidth(caption);
        fit(statusText(st), 16 + cw, 24, 206 - 16 - cw - 2, statusColor(st));
        // left: the slots' captions
        fit(Lang.tr("sc.livestock.feed"), ContainerLivestockSC.FEED_X, 47, 54, dim);
        fit(Lang.tr("sc.livestock.out"), ContainerLivestockSC.OUT_X, 47, 54, dim);
        if (te.getMode() == TileEntityLivestockSC.MODE_SHEEP) {
            fit(Lang.tr("sc.livestock.shears"), ContainerLivestockSC.SHEARS_X + 20, ContainerLivestockSC.SHEARS_Y + 4, 40, dim);
        }
        // right: the limit, the count, the offsets
        boolean fat = te.fattening();
        fit(Lang.tr(fat ? "sc.livestock.herd" : "sc.livestock.limit"), RX, LIMIT_Y + 1, 26, dim);
        centred(String.valueOf(te.getLimit()), MINUS_X + BTN, LIMIT_Y + 1, PLUS_X - MINUS_X - BTN, c);
        int n = te.getInZone();
        if (fat) {
            // «Откорм»: the litter where the count was; the count - adults and young - under the switch on the left
            fit(Lang.tr("sc.livestock.litter"), RX, LITTER_Y + 1, 26, dim);
            centred(String.valueOf(te.getLitter()), MINUS_X + BTN, LITTER_Y + 1, PLUS_X - MINUS_X - BTN, c);
            fit(Lang.tr("sc.livestock.count", n - te.getYoung(), te.getYoung()), FATTEN_X, COUNT_Y, 56, n > te.ceiling() ? GuiHoloSC.WARN : c);
        } else {
            fit(Lang.tr("sc.livestock.inzone", n, te.getLimit()), RX, ZONE_Y, 68, n > te.getLimit() ? GuiHoloSC.WARN : c);
        }
        for (int a = 0; a < 3; a++) {
            int oy = OFF_Y + a * OFF_STEP, v = te.getOffset(a);
            fit(Lang.tr("sc.livestock.offset", AXES[a]), RX, oy + 1, 26, dim);
            centred((v > 0 ? "+" : "") + v, MINUS_X + BTN, oy + 1, PLUS_X - MINUS_X - BTN, v == 0 ? GuiHoloSC.IDLE : c);
        }
        // beside the module row: the zone
        int[] z = te.zone();
        int tx = GuiBigSC.UPG_TEXT_X, tw = GuiBigSC.UPG_TEXT_W;
        fit(Lang.tr("sc.livestock.zone", te.zoneSize(), te.zoneSize(), TileEntityLivestockSC.ZONE_DY * 2 + 1), tx, GuiBigSC.UPG_Y - 5, tw, 0x404040);
        fit(Lang.tr("sc.livestock.from", z[0], z[1], z[2]), tx, GuiBigSC.UPG_Y + 4, tw, 0x505864);
        fit(Lang.tr("sc.livestock.to", z[3], z[4], z[5]), tx, GuiBigSC.UPG_Y + 13, tw, 0x505864);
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
                if (mx >= b.xPosition - guiLeft && my >= b.yPosition - guiTop && mx < b.xPosition - guiLeft + b.width
                        && my < b.yPosition - guiTop + b.height) {
                    if (!b.visible) {
                        continue;
                    }
                    String key = b.id == ContainerLivestockSC.BTN_SHOW ? "sc.livestock.tip.show"
                            : b.id == ContainerLivestockSC.BTN_FATTEN ? "sc.livestock.tip.fatten"
                            : b.id == ContainerLivestockSC.BTN_LITTER_DOWN || b.id == ContainerLivestockSC.BTN_LITTER_UP ? "sc.livestock.tip.litter"
                            : b.id == ContainerLivestockSC.BTN_CENTRE ? "sc.livestock.tip.centre"
                            : b.id >= ContainerLivestockSC.BTN_MODE && b.id < ContainerLivestockSC.BTN_MODE + TileEntityLivestockSC.MODES
                            ? "sc.livestock.tip.mode." + (b.id - ContainerLivestockSC.BTN_MODE) : null;
                    if (key != null) {
                        tip = new java.util.ArrayList<String>();
                        tip.add(Lang.tr(key, TileEntityLivestockSC.SHOW_TICKS / 20));
                    }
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
