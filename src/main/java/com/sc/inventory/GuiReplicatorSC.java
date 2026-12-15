package com.sc.inventory;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import com.sc.energy.Tier;
import com.sc.handler.ReplicatorNetSC;
import com.sc.machine.ReplicatorCatalogSC;
import com.sc.manual.Lang;
import com.sc.tileentity.TileEntityReplicatorSC;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

/**
 * Holo GUI for the Replicator XV: memory list with search & scrollbar, removable memory chip sync,
 * sample scanner (destroys sample), hologram preview with cost readout, replication progress & modes,
 * Singular Matter tank (64,000 mB), XV energy gauge with power/redstone/battery slot, and upgrades.
 */
@SideOnly(Side.CLIENT)
public class GuiReplicatorSC extends GuiContainer {

    private static final int W = 296, H = 256;
    private static final int HX = 7, HY = 21, HW = 226, HH = 142;
    private static final int LIST_X = 11, LIST_Y = 48, LIST_W = 90, ROW_H = 15, VISIBLE_ROWS = 6;
    private static final int SB_X = 102, SB_W = 5, SB_H = VISIBLE_ROWS * ROW_H - 2;
    private static final int TANK_X = 238, TANK_Y = 33, TANK_W = 18, TANK_H = 82;
    private static final int ENERGY_X = 264, ENERGY_W = 26, BTN_Y = 21, ENERGY_Y = 33, ENERGY_H = 82;
    private static final int INV_X = 67, INV_Y = 175;

    private static final int BTN_POWER = 1, BTN_REDSTONE = 2, BTN_BATTERY = 3;
    private static final int BTN_SCAN = 10, BTN_SINGLE = 11, BTN_LOOP = 12, BTN_STOP = 13;
    private static final int BTN_CHIP = 14, BTN_DELETE = 15;

    private final TileEntityReplicatorSC te;
    private final GuiPowerSC power;
    private final GuiBatterySlotSC battery;

    private GuiTextField searchField;
    private GuiButton btnScan, btnSingle, btnLoop, btnStop, btnChip, btnDelete;
    private final List<String> filteredKeys = new ArrayList<String>();
    private final List<ItemStack> filteredStacks = new ArrayList<ItemStack>();
    private String lastFilterQuery = null;
    private int lastFilterHash = 0;
    private int scroll, maxScroll;
    private boolean draggingScroll;

    public GuiReplicatorSC(InventoryPlayer inv, TileEntityReplicatorSC te) {
        super(new ContainerReplicatorSC(inv, te));
        this.te = te;
        this.xSize = W;
        this.ySize = H;
        this.power = new GuiPowerSC(te, BTN_POWER, BTN_REDSTONE, ENERGY_X, BTN_Y, ENERGY_W, ENERGY_Y, ENERGY_H);
        this.battery = new GuiBatterySlotSC(te, BTN_BATTERY, ENERGY_X, ENERGY_Y + ENERGY_H);
    }

    @Override
    @SuppressWarnings("unchecked")
    public void initGui() {
        super.initGui();
        Keyboard.enableRepeatEvents(true);
        buttonList.clear();
        power.addButtons(buttonList, guiLeft, guiTop);
        battery.addButton(buttonList, guiLeft, guiTop);

        btnChip = new TextFitSC.Button(BTN_CHIP, guiLeft + 34, guiTop + 143, 35, 16, Lang.tr("sc.replicator.btn.chip"));
        btnDelete = new TextFitSC.Button(BTN_DELETE, guiLeft + 71, guiTop + 143, 36, 16, Lang.tr("sc.replicator.btn.delete"));
        btnScan = new TextFitSC.Button(BTN_SCAN, guiLeft + 140, guiTop + 45, 86, 14, Lang.tr("sc.replicator.btn.scan"));
        btnSingle = new TextFitSC.Button(BTN_SINGLE, guiLeft + 116, guiTop + 143, 36, 16, Lang.tr("sc.replicator.btn.single"));
        btnLoop = new TextFitSC.Button(BTN_LOOP, guiLeft + 154, guiTop + 143, 38, 16, Lang.tr("sc.replicator.btn.loop"));
        btnStop = new TextFitSC.Button(BTN_STOP, guiLeft + 194, guiTop + 143, 34, 16, Lang.tr("sc.replicator.btn.stop"));
        buttonList.add(btnChip);
        buttonList.add(btnDelete);
        buttonList.add(btnScan);
        buttonList.add(btnSingle);
        buttonList.add(btnLoop);
        buttonList.add(btnStop);

        String oldSearch = searchField != null ? searchField.getText() : "";
        searchField = new GuiTextField(fontRendererObj, guiLeft + 11, guiTop + 34, 96, 11);
        searchField.setMaxStringLength(40);
        searchField.setText(oldSearch);
        refreshButtons();
    }

    @Override
    public void onGuiClosed() {
        super.onGuiClosed();
        Keyboard.enableRepeatEvents(false);
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        if (searchField != null) {
            searchField.updateCursorCounter();
        }
        refreshButtons();
    }

    private void refreshButtons() {
        if (btnScan == null) {
            return;
        }
        btnScan.enabled = te.canStartScan() && !te.isScanning();
        ItemStack chipStack = te.getStackInSlot(TileEntityReplicatorSC.SLOT_CHIP);
        btnChip.enabled = chipStack != null && chipStack.getItem() instanceof com.sc.item.ItemReplicatorChipSC;
        String sel = te.getSelectedKey();
        btnDelete.enabled = sel != null && sel.length() > 0 && te.getPatterns().contains(sel);

        int mode = te.getRunMode();
        btnSingle.displayString = (mode == TileEntityReplicatorSC.MODE_SINGLE ? "§a" : "") + Lang.tr("sc.replicator.btn.single");
        btnLoop.displayString = (mode == TileEntityReplicatorSC.MODE_LOOP ? "§a" : "") + Lang.tr("sc.replicator.btn.loop");
        btnStop.displayString = (mode == TileEntityReplicatorSC.MODE_STOP ? "§c" : "") + Lang.tr("sc.replicator.btn.stop");
    }

    private void rebuildFiltered() {
        String q = searchField != null ? searchField.getText().trim().toLowerCase(Locale.ROOT) : "";
        List<String> pats = te.getPatterns();
        int h = pats.hashCode();
        if (q.equals(lastFilterQuery) && h == lastFilterHash) {
            return;
        }
        lastFilterQuery = q;
        lastFilterHash = h;
        filteredKeys.clear();
        filteredStacks.clear();
        for (String key : pats) {
            ItemStack s = ReplicatorCatalogSC.stackFromKey(key);
            if (q.length() == 0) {
                filteredKeys.add(key);
                filteredStacks.add(s);
                continue;
            }
            String name = s != null ? s.getDisplayName().toLowerCase(Locale.ROOT) : key.toLowerCase(Locale.ROOT);
            if (name.indexOf(q) >= 0) {
                filteredKeys.add(key);
                filteredStacks.add(s);
            }
        }
        maxScroll = Math.max(0, filteredKeys.size() - VISIBLE_ROWS);
        if (scroll > maxScroll) {
            scroll = maxScroll;
        }
        if (scroll < 0) {
            scroll = 0;
        }
    }

    @Override
    protected void actionPerformed(GuiButton b) {
        if (!power.allowClick(b)) {
            return;
        }
        if (b.id == BTN_POWER) {
            ReplicatorNetSC.send(ReplicatorNetSC.ACT_POWER, 0, "");
        } else if (b.id == BTN_REDSTONE) {
            ReplicatorNetSC.send(ReplicatorNetSC.ACT_REDSTONE, 0, "");
        } else if (b.id == BTN_BATTERY) {
            ReplicatorNetSC.send(ReplicatorNetSC.ACT_BATTERY, 0, "");
        } else if (b.id == BTN_SCAN) {
            ReplicatorNetSC.send(ReplicatorNetSC.ACT_SCAN, 0, "");
        } else if (b.id == BTN_SINGLE) {
            ReplicatorNetSC.send(ReplicatorNetSC.ACT_MODE, TileEntityReplicatorSC.MODE_SINGLE, "");
        } else if (b.id == BTN_LOOP) {
            ReplicatorNetSC.send(ReplicatorNetSC.ACT_MODE, TileEntityReplicatorSC.MODE_LOOP, "");
        } else if (b.id == BTN_STOP) {
            ReplicatorNetSC.send(ReplicatorNetSC.ACT_MODE, TileEntityReplicatorSC.MODE_STOP, "");
        } else if (b.id == BTN_CHIP) {
            ReplicatorNetSC.send(ReplicatorNetSC.ACT_CHIP_SYNC, 0, "");
        } else if (b.id == BTN_DELETE) {
            String sel = te.getSelectedKey();
            if (sel != null && sel.length() > 0) {
                ReplicatorNetSC.send(ReplicatorNetSC.ACT_DELETE, 0, sel);
            }
        }
    }

    @Override
    protected void keyTyped(char c, int key) {
        if (searchField != null && searchField.isFocused()) {
            if (key == Keyboard.KEY_ESCAPE) {
                searchField.setFocused(false);
            } else {
                String before = searchField.getText();
                searchField.textboxKeyTyped(c, key);
                if (!before.equals(searchField.getText())) {
                    scroll = 0;
                }
            }
            return;
        }
        super.keyTyped(c, key);
    }

    private void scrollToMouseY(int localY) {
        if (maxScroll <= 0) {
            return;
        }
        int thumbH = Math.max(14, SB_H * VISIBLE_ROWS / Math.max(1, filteredKeys.size()));
        int range = Math.max(1, SB_H - thumbH);
        int rel = localY - LIST_Y - thumbH / 2;
        scroll = Math.max(0, Math.min(maxScroll, Math.round((float) rel * maxScroll / range)));
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int dw = Mouse.getEventDWheel();
        if (dw != 0 && maxScroll > 0) {
            int mx = Mouse.getEventX() * width / mc.displayWidth - guiLeft;
            int my = height - Mouse.getEventY() * height / mc.displayHeight - 1 - guiTop;
            if (mx >= HX && mx <= HX + 106 && my >= LIST_Y && my <= LIST_Y + VISIBLE_ROWS * ROW_H) {
                scroll = Math.max(0, Math.min(maxScroll, scroll + (dw > 0 ? -1 : 1)));
            }
        }
    }

    @Override
    protected void mouseClicked(int x, int y, int button) {
        int lx = x - guiLeft, ly = y - guiTop;
        if (searchField != null) {
            searchField.mouseClicked(x, y, button);
        }
        if (button == 0) {
            rebuildFiltered();
            if (maxScroll > 0 && lx >= SB_X - 1 && lx <= SB_X + SB_W + 1 && ly >= LIST_Y && ly < LIST_Y + SB_H) {
                draggingScroll = true;
                scrollToMouseY(ly);
                return;
            }
            int listW = maxScroll > 0 ? SB_X - 2 - LIST_X : LIST_W + 6;
            if (lx >= LIST_X && lx < LIST_X + listW && ly >= LIST_Y && ly < LIST_Y + VISIBLE_ROWS * ROW_H) {
                int idx = scroll + (ly - LIST_Y) / ROW_H;
                if (idx >= 0 && idx < filteredKeys.size()) {
                    String key = filteredKeys.get(idx);
                    ReplicatorNetSC.send(ReplicatorNetSC.ACT_SELECT, 0, key);
                    mc.getSoundHandler().playSound(PositionedSoundRecord.func_147674_a(
                            new ResourceLocation("gui.button.press"), 1.0F));
                    return;
                }
            }
        }
        super.mouseClicked(x, y, button);
    }

    @Override
    protected void mouseClickMove(int x, int y, int button, long time) {
        if (draggingScroll && button == 0) {
            scrollToMouseY(y - guiTop);
            return;
        }
        super.mouseClickMove(x, y, button, time);
    }

    @Override
    protected void mouseMovedOrUp(int x, int y, int button) {
        if (button >= 0) {
            draggingScroll = false;
        }
        super.mouseMovedOrUp(x, y, button);
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partial, int mouseX, int mouseY) {
        GL11.glColor4f(1F, 1F, 1F, 1F);
        int x = guiLeft, y = guiTop;

        // Classic beveled light-grey Minecraft window
        drawRect(x, y, x + W, y + H, 0xFFC6C6C6);
        drawRect(x, y, x + W - 1, y + 1, 0xFFFFFFFF);
        drawRect(x, y, x + 1, y + H - 1, 0xFFFFFFFF);
        drawRect(x + 1, y + H - 1, x + W, y + H, 0xFF555555);
        drawRect(x + W - 1, y + 1, x + W, y + H, 0xFF555555);

        // Top dark header strip
        drawRect(x + 4, y + 4, x + W - 4, y + 18, 0xFF1A222C);

        // Unified dark holo screen
        GuiHoloSC.screen(x + HX, y + HY, HW, HH);
        drawRect(x + 111, y + 24, x + 112, y + 160, 0xFF1E3A50);

        // Holo slot pockets
        GuiHoloSC.slot(x + 13, y + 143, te.getStackInSlot(TileEntityReplicatorSC.SLOT_CHIP) != null);
        GuiHoloSC.slot(x + 118, y + 41, te.isScanning());
        GuiHoloSC.slot(x + 208, y + 78, te.getStackInSlot(TileEntityReplicatorSC.SLOT_OUTPUT) != null);
        for (int i = 0; i < TileEntityReplicatorSC.UPGRADE_SLOTS; i++) {
            GuiHoloSC.slot(x + 118 + i * 20, y + 121, te.getStackInSlot(TileEntityReplicatorSC.FIRST_UPGRADE + i) != null);
        }

        // Hologram preview frame
        drawRect(x + 116, y + 72, x + 144, y + 100, 0xFF246E96);
        drawRect(x + 117, y + 73, x + 143, y + 99, 0xFF0A1420);
        // Subtle cyan floor grid inside hologram frame
        drawRect(x + 119, y + 94, x + 141, y + 95, 0xFF286C8A);
        drawRect(x + 122, y + 96, x + 138, y + 97, 0xFF1A465C);

        // Scan progress bar
        float scanFrac = te.isScanning() && te.getScanTotal() > 0 ? (float) te.getScanProgress() / te.getScanTotal() : 0F;
        GuiHoloSC.bar(x + 140, y + 61, 86, 4, scanFrac, 12, 0xFF55E6FF);

        // Replication progress bar
        float repFrac = te.getState() == TileEntityReplicatorSC.STATE_REPLICATE && te.getRepTotal() > 0
                ? (float) te.getRepProgress() / te.getRepTotal() : 0F;
        GuiHoloSC.bar(x + 118, y + 106, 108, 8, repFrac, 18, 0xFFC85AFF);

        // Singular Matter vertical tank gauge
        GuiGaugeSC.drawWell(x + TANK_X, y + TANK_Y, TANK_W, TANK_H);
        float smFrac = (float) te.getMatterAmount() / Math.max(1, te.getTankCapacity());
        GuiGaugeSC.drawVertical(x + TANK_X + 1, y + TANK_Y + 1, TANK_W - 2, TANK_H - 2, smFrac, 0xFFC85AFF);
        drawSlotWell(x + 239, y + 121);
        drawSlotWell(x + 239, y + 142);

        // Energy gauge + battery slot
        float euFrac = te.getMaxEnergyStored() > 0 ? (float) te.getEnergyStored() / te.getMaxEnergyStored() : 0F;
        GuiEnergyGaugeSC.draw(x + ENERGY_X, y + ENERGY_Y, ENERGY_W, ENERGY_H, euFrac);
        battery.draw(x, y, te.getStackInSlot(TileEntityReplicatorSC.SLOT_BATTERY));

        // Player inventory slots (9x3 + 9 hotbar)
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 9; c++) {
                drawSlotWell(x + INV_X + c * 18, y + INV_Y + r * 18);
            }
        }
        for (int c = 0; c < 9; c++) {
            drawSlotWell(x + INV_X + c * 18, y + INV_Y + 58);
        }
    }

    private void drawSlotWell(int sx, int sy) {
        drawRect(sx - 1, sy - 1, sx + 17, sy + 17, 0xFF373737);
        drawRect(sx, sy, sx + 17, sy + 17, 0xFFFFFFFF);
        drawRect(sx, sy, sx + 16, sy + 16, 0xFF8B8B8B);
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        // Header title & XV tier badge
        fontRendererObj.drawString(Lang.tr("tile.siliconage.replicator.name"), 8, 7, 0xFFFFFF);
        GuiGaugeSC.drawTierBadge(fontRendererObj, Tier.XV, W - 6, 7);

        // Left column: memory header & filtered scrollable pattern list
        rebuildFiltered();
        small(Lang.tr("sc.replicator.memory", te.getPatterns().size(), TileEntityReplicatorSC.MAX_PATTERNS), 11, 25, 96, GuiHoloSC.LABEL);
        int listW = maxScroll > 0 ? SB_X - 2 - LIST_X : LIST_W + 6;
        String sel = te.getSelectedKey();
        if (filteredKeys.isEmpty()) {
            small(Lang.tr("sc.replicator.memory.empty"), LIST_X + 2, LIST_Y + 8, listW - 4, GuiHoloSC.IDLE);
        } else {
            int count = Math.min(VISIBLE_ROWS, filteredKeys.size() - scroll);
            for (int i = 0; i < count; i++) {
                String key = filteredKeys.get(scroll + i);
                int ry = LIST_Y + i * ROW_H;
                boolean isSel = key.equals(sel);
                if (isSel) {
                    drawRect(LIST_X, ry, LIST_X + listW, ry + ROW_H - 1, 0xFF281C46);
                    drawRect(LIST_X, ry, LIST_X + listW, ry + 1, 0xFF9C5CFF);
                    drawRect(LIST_X, ry + ROW_H - 2, LIST_X + listW, ry + ROW_H - 1, 0xFF4CC6EE);
                }
                ItemStack st = filteredStacks.get(scroll + i);
                if (st != null) {
                    RenderHelper.enableGUIStandardItemLighting();
                    GL11.glPushMatrix();
                    GL11.glTranslatef(LIST_X + 1, ry + 1, 0F);
                    GL11.glScalef(0.75F, 0.75F, 1F);
                    itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), st, 0, 0);
                    GL11.glPopMatrix();
                    RenderHelper.disableStandardItemLighting();
                    GL11.glDisable(GL11.GL_LIGHTING);
                }
                String name = st != null ? st.getDisplayName() : key;
                small(name, LIST_X + 15, ry + 4, listW - 16, isSel ? 0xFFFFFFFF : GuiHoloSC.VALUE);
            }
        }
        // Scrollbar
        if (maxScroll > 0) {
            drawRect(SB_X, LIST_Y, SB_X + SB_W, LIST_Y + SB_H, 0xFF2D4C64);
            drawRect(SB_X + 1, LIST_Y + 1, SB_X + SB_W - 1, LIST_Y + SB_H - 1, 0xFF101C26);
            int thumbH = Math.max(14, SB_H * VISIBLE_ROWS / Math.max(1, filteredKeys.size()));
            int thumbY = LIST_Y + (SB_H - thumbH) * scroll / maxScroll;
            drawRect(SB_X + 1, thumbY + 1, SB_X + SB_W - 1, thumbY + thumbH - 1,
                    draggingScroll ? 0xFF7FD0FF : 0xFF4A7EA0);
        }

        // Center column: scanner & synthesis info
        small(Lang.tr("sc.replicator.scanner.head"), 116, 25, 114, GuiHoloSC.LABEL);
        small(Lang.tr("sc.replicator.scan.consume"), 140, 36, 88, GuiHoloSC.WARN);

        // Selected/active item hologram & cost readout
        String showKey = te.isScanning() ? te.getActiveKey() : sel;
        ItemStack preview = ReplicatorCatalogSC.stackFromKey(showKey);
        ReplicatorCatalogSC.Cost cost = ReplicatorCatalogSC.costOfKey(showKey);
        if (preview != null) {
            RenderHelper.enableGUIStandardItemLighting();
            itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), preview, 122, 77);
            RenderHelper.disableStandardItemLighting();
            GL11.glDisable(GL11.GL_LIGHTING);
        }
        if (cost != null) {
            int effTicks = te.effectiveTicks(cost.ticks);
            long effEu = te.effectiveEu(cost.eu);
            small(Lang.tr("sc.replicator.cost.sm", fmtInt(cost.matterMb)), 147, 73, 58, 0xFFD888FF);
            small(Lang.tr("sc.replicator.cost.eu", fmtEu(effEu)), 147, 82, 58, GuiHoloSC.VALUE);
            small(Lang.tr("sc.replicator.cost.time", String.format(Locale.ROOT, "%.1f", effTicks / 20.0F)), 147, 91, 58, GuiHoloSC.LABEL);
        } else {
            small(Lang.tr("sc.replicator.select.hint"), 147, 81, 58, GuiHoloSC.IDLE);
        }

        int pct = te.getProgressPct();
        if (te.getState() == TileEntityReplicatorSC.STATE_REPLICATE) {
            String ps = pct + "%";
            int pw = Math.round(fontRendererObj.getStringWidth(ps) * 0.625F);
            small(ps, 118 + (108 - pw) / 2, 108, 40, 0xFFFFFFFF);
        }

        small(Lang.tr("sc.replicator.upgrades"), 179, 126, 48, GuiHoloSC.LABEL);

        // Right strip labels
        fontRendererObj.drawString(Lang.tr("sc.replicator.sm.short"), 240, 23, 0x5A2078);
        fontRendererObj.drawString(Lang.tr("container.inventory"), INV_X, 165, 0x404040);

        GuiHoloSC.glint(HX, HY, HW, HH);
        power.drawGaugeOff(fontRendererObj);
        power.drawWarning(fontRendererObj, 114, 72, 116, guiLeft, guiTop);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        TextFitSC.beginFrame();
        super.drawScreen(mouseX, mouseY, partialTicks);
        if (searchField != null) {
            GL11.glDisable(GL11.GL_LIGHTING);
            searchField.drawTextBox();
        }
        int mx = mouseX - guiLeft, my = mouseY - guiTop;
        List<String> tip = power.tooltip(mx, my);
        if (tip == null) {
            tip = battery.tooltip(mx, my, te.getStackInSlot(TileEntityReplicatorSC.SLOT_BATTERY));
        }
        if (tip == null && GuiGaugeSC.isOver(TANK_X, TANK_Y, TANK_W, TANK_H, mx, my)) {
            tip = new ArrayList<String>();
            tip.add(Lang.tr("sc.replicator.sm.name"));
            tip.add("§d" + fmtInt(te.getMatterAmount()) + " / " + fmtInt(te.getTankCapacity()) + " mB");
        }
        if (tip == null && GuiGaugeSC.isOver(ENERGY_X, ENERGY_Y, ENERGY_W, ENERGY_H, mx, my)) {
            tip = new ArrayList<String>();
            tip.add(Lang.tr("sc.replicator.eu.name", fmtInt(te.getEnergyStored()), fmtInt(te.getMaxEnergyStored())));
            tip.add("§7" + Lang.tr("sc.replicator.tier.xv"));
        }
        if (tip == null && btnChip != null && GuiGaugeSC.isOver(34, 143, 35, 16, mx, my)) {
            tip = new ArrayList<String>();
            tip.add(Lang.tr("sc.replicator.btn.chip.tip"));
        }
        if (tip == null) {
            tip = TextFitSC.hoverAt(mouseX, mouseY);
        }
        if (tip != null) {
            drawHoveringText(GuiGaugeSC.wrapTooltip(fontRendererObj, tip, width), mouseX, mouseY, fontRendererObj);
        }
    }

    private void small(String text, int x, int y, int maxW, int color) {
        int sw = fontRendererObj.getStringWidth(text);
        float k = Math.max(0.45F, Math.min(0.625F, maxW / (float) Math.max(1, sw)));
        GL11.glPushMatrix();
        GL11.glTranslatef(x, y, 0F);
        GL11.glScalef(k, k, 1F);
        fontRendererObj.drawString(text, 0, 0, color);
        GL11.glPopMatrix();
        if (sw * k > maxW + 1) {
            TextFitSC.hover(guiLeft + x, guiTop + y, maxW, 7, text);
        }
    }

    private static String fmtInt(int v) {
        String s = String.valueOf(v);
        StringBuilder sb = new StringBuilder();
        int n = s.length();
        for (int i = 0; i < n; i++) {
            if (i > 0 && (n - i) % 3 == 0) {
                sb.append(' ');
            }
            sb.append(s.charAt(i));
        }
        return sb.toString();
    }

    private static String fmtEu(long eu) {
        if (eu >= 1000000L) {
            return String.format(Locale.ROOT, "%.1fM", eu / 1000000.0);
        }
        if (eu >= 1000L) {
            return String.format(Locale.ROOT, "%.0fk", eu / 1000.0);
        }
        return String.valueOf(eu);
    }
}
