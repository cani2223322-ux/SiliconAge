package com.sc.inventory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import com.sc.Reference;
import com.sc.conduit.FluidFilterSC;
import com.sc.handler.FilterNetSC;
import com.sc.manual.Lang;

import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

/**
 * Fluid filter set-up screen (2026-12-02): the 5 fluid slots and the whitelist / blacklist switch
 * at the top, then a search box and the list of every fluid and gas in the game with the mod it
 * comes from - a click puts it in or takes it out - and the player's inventory for the buckets.
 */
public class GuiFluidFilterSC extends GuiContainer {

    private static final ResourceLocation SHEET = new ResourceLocation(Reference.ASSETS, "textures/gui/guiMachine.png");
    private static final int W = 176, H = 224;
    private static final int LIST_X = 8, LIST_Y = 58, LIST_W = 154, ROWS = 7, ROW_H = 11, BAR_X = 164;

    private final ContainerFluidFilterSC container;
    private final List<Entry> all = new ArrayList<Entry>();
    private final List<Entry> shown = new ArrayList<Entry>();
    private GuiTextField search;
    private int scroll;

    /** One fluid of the list. */
    private static final class Entry {
        final Fluid fluid;
        final String name, title, mod, key;

        Entry(Fluid fluid) {
            this.fluid = fluid;
            this.name = fluid.getName();
            this.title = FluidFilterSC.displayName(name);
            this.mod = FluidFilterSC.modName(fluid);
            this.key = (title + "\n" + name + "\n" + mod + "\n" + FluidFilterSC.ownerName(fluid)).toLowerCase(Locale.ROOT);
        }
    }

    public GuiFluidFilterSC(EntityPlayer player, int heldSlot) {
        super(new ContainerFluidFilterSC(player, heldSlot));
        this.container = (ContainerFluidFilterSC) inventorySlots;
        xSize = W;
        ySize = H;
        for (Fluid f : FluidRegistry.getRegisteredFluids().values()) {
            if (f != null) {
                all.add(new Entry(f));
            }
        }
        Collections.sort(all, new Comparator<Entry>() {
            @Override
            public int compare(Entry a, Entry b) {
                int byMod = a.mod.compareToIgnoreCase(b.mod);
                return byMod != 0 ? byMod : a.title.compareToIgnoreCase(b.title);
            }
        });
        shown.addAll(all);
    }

    @Override
    public void initGui() {
        super.initGui();
        buttonList.clear();
        buttonList.add(new TextFitSC.Button(ContainerFluidFilterSC.BTN_BLACKLIST, guiLeft + 102, guiTop + 19, 66, 16, ""));
        String text = search == null ? "" : search.getText();
        search = new GuiTextField(fontRendererObj, guiLeft + LIST_X + 1, guiTop + 42, W - 2 * LIST_X - 2, 12);
        search.setMaxStringLength(40);
        search.setText(text);
        refreshLabels();
    }

    private void refreshLabels() {
        ItemStack f = container.filter();
        if (f != null && !buttonList.isEmpty()) {
            ((GuiButton) buttonList.get(0)).displayString =
                    Lang.tr(FluidFilterSC.flag(f, FluidFilterSC.BLACKLIST) ? "sc.filter.blacklist" : "sc.filter.whitelist");
        }
    }

    private void refilter() {
        String q = search.getText().trim().toLowerCase(Locale.ROOT);
        shown.clear();
        for (Entry e : all) {
            if (q.isEmpty() || e.key.contains(q)) {
                shown.add(e);
            }
        }
        scroll = 0;
    }

    private int maxScroll() {
        return Math.max(0, shown.size() - ROWS);
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        if (container.filter() == null) {
            mc.thePlayer.closeScreen();
            return;
        }
        search.updateCursorCounter();
        refreshLabels();
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        mc.playerController.sendEnchantPacket(inventorySlots.windowId, button.id);
    }

    @Override
    protected void keyTyped(char c, int key) {
        if (search.textboxKeyTyped(c, key)) {
            refilter();
            return;
        }
        super.keyTyped(c, key);
    }

    @Override
    protected void mouseClicked(int mx, int my, int button) {
        super.mouseClicked(mx, my, button);
        search.mouseClicked(mx, my, button);
        if (button == 1 && inside(mx, my, guiLeft + LIST_X, guiTop + 42, W - 2 * LIST_X, 12)) {
            search.setText("");                // right click clears the search, as in NEI
            refilter();
        }
        Entry e = rowAt(mx, my);
        if (e != null && button == 0) {
            FilterNetSC.toggleFluid(e.name);
            mc.getSoundHandler().playSound(PositionedSoundRecord.func_147674_a(new ResourceLocation("gui.button.press"), 1.0F));
        }
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            scroll = Math.max(0, Math.min(maxScroll(), scroll + (wheel > 0 ? -1 : 1)));
        }
    }

    private static boolean inside(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }

    private Entry rowAt(int mx, int my) {
        if (!inside(mx, my, guiLeft + LIST_X, guiTop + LIST_Y, LIST_W, ROWS * ROW_H)) {
            return null;
        }
        int i = scroll + (my - guiTop - LIST_Y) / ROW_H;
        return i >= 0 && i < shown.size() ? shown.get(i) : null;
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        int x0 = guiLeft, y0 = guiTop, x1 = x0 + W, y1 = y0 + H;
        drawRect(x0, y0, x1, y1, 0xFFC6C6C6);
        drawRect(x0, y0, x1 - 2, y0 + 2, 0xFFFFFFFF);
        drawRect(x0, y0, x0 + 2, y1 - 2, 0xFFFFFFFF);
        drawRect(x1 - 2, y0 + 2, x1, y1, 0xFF373737);
        drawRect(x0 + 2, y1 - 2, x1, y1, 0xFF373737);
        GL11.glColor4f(1F, 1F, 1F, 1F);
        mc.getTextureManager().bindTexture(SHEET);
        for (int i = 0; i < FluidFilterSC.SLOTS; i++) {
            drawTexturedModalRect(guiLeft + ContainerFluidFilterSC.GHOST_X - 1 + i * 18, guiTop + ContainerFluidFilterSC.GHOST_Y - 1,
                    GuiGaugeSC.SPR_SLOT_U, GuiGaugeSC.SPR_SLOT_V, 18, 18);
        }
        for (int row = 0; row < 4; row++) {
            int y = guiTop + ContainerFluidFilterSC.INV_Y - 1 + (row < 3 ? row * 18 : 58);
            for (int col = 0; col < 9; col++) {
                drawTexturedModalRect(guiLeft + ContainerFluidFilterSC.INV_X - 1 + col * 18, y, GuiGaugeSC.SPR_SLOT_U, GuiGaugeSC.SPR_SLOT_V, 18, 18);
            }
        }
        // the filter's fluids in their slots
        ItemStack filter = container.filter();
        String[] names = FluidFilterSC.names(filter);
        for (int i = 0; i < names.length; i++) {
            Fluid f = names[i] == null ? null : FluidRegistry.getFluid(names[i]);
            if (f != null) {
                GuiGaugeSC.drawFluid(mc, guiLeft + ContainerFluidFilterSC.GHOST_X + i * 18, guiTop + ContainerFluidFilterSC.GHOST_Y,
                        16, 16, new FluidStack(f, 1000), 1000);
            } else if (names[i] != null) {          // a fluid no longer in the game: a red cross of a sort
                drawRect(guiLeft + ContainerFluidFilterSC.GHOST_X + i * 18, guiTop + ContainerFluidFilterSC.GHOST_Y,
                        guiLeft + ContainerFluidFilterSC.GHOST_X + i * 18 + 16, guiTop + ContainerFluidFilterSC.GHOST_Y + 16, 0xFF8B2020);
            }
        }
        GuiGaugeSC.bind(mc, SHEET);
        // the list: a dark panel, a row per fluid, the scroll bar
        int lx = guiLeft + LIST_X, ly = guiTop + LIST_Y;
        drawRect(lx - 1, ly - 1, guiLeft + BAR_X + 5, ly + ROWS * ROW_H + 1, 0xFF373737);
        drawRect(lx, ly, lx + LIST_W, ly + ROWS * ROW_H, 0xFF202020);
        for (int r = 0; r < ROWS && scroll + r < shown.size(); r++) {
            Entry e = shown.get(scroll + r);
            int y = ly + r * ROW_H;
            if (filter != null && FluidFilterSC.contains(filter, e.name)) {
                drawRect(lx, y, lx + LIST_W, y + ROW_H, 0xFF2E5A2E);
            }
            if (inside(mouseX, mouseY, lx, y, LIST_W, ROW_H)) {
                drawRect(lx, y, lx + LIST_W, y + ROW_H, 0x40FFFFFF);
            }
            GuiGaugeSC.drawFluid(mc, lx + 1, y + 1, 9, 9, new FluidStack(e.fluid, 1000), 1000);
        }
        GuiGaugeSC.bind(mc, SHEET);
        drawRect(guiLeft + BAR_X, ly, guiLeft + BAR_X + 4, ly + ROWS * ROW_H, 0xFF101010);
        if (maxScroll() > 0) {
            int track = ROWS * ROW_H, thumb = Math.max(8, track * ROWS / shown.size());
            int top = ly + (track - thumb) * scroll / maxScroll();
            drawRect(guiLeft + BAR_X, top, guiLeft + BAR_X + 4, top + thumb, 0xFFA0A0A0);
        }
        GL11.glColor4f(1F, 1F, 1F, 1F);
        search.drawTextBox();
        if (search.getText().isEmpty() && !search.isFocused()) {
            fontRendererObj.drawString(Lang.tr("sc.fluidfilter.search"), guiLeft + LIST_X + 4, guiTop + 44, 0x707070);
        }
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        ItemStack f = container.filter();
        TextFitSC.draw(fontRendererObj, f == null ? "" : f.getDisplayName(), 8, 6, xSize - 16, 0x404040, guiLeft, guiTop);
        for (int r = 0; r < ROWS && scroll + r < shown.size(); r++) {
            Entry e = shown.get(scroll + r);
            int y = LIST_Y + r * ROW_H + 2;
            int w = TextFitSC.draw(fontRendererObj, e.title, LIST_X + 12, y, 90, 0xFFFFFF, false, guiLeft, guiTop);
            int modX = LIST_X + 12 + Math.max(w, 0) + 4;
            TextFitSC.draw(fontRendererObj, e.mod, modX, y, LIST_X + LIST_W - 2 - modX, 0x8890A8, false, guiLeft, guiTop);
        }
        if (shown.isEmpty()) {
            TextFitSC.draw(fontRendererObj, Lang.tr("sc.fluidfilter.nothing"), LIST_X + 4, LIST_Y + 3, LIST_W - 8, 0x909090, guiLeft, guiTop);
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        TextFitSC.beginFrame();
        super.drawScreen(mouseX, mouseY, partialTicks);
        List<String> tip = tooltip(mouseX, mouseY);
        if (tip == null) {
            tip = TextFitSC.hoverAt(mouseX, mouseY);
        }
        if (tip != null) {
            drawHoveringText(GuiGaugeSC.wrapTooltip(fontRendererObj, tip, width), mouseX, mouseY, fontRendererObj);
        }
    }

    private List<String> tooltip(int mouseX, int mouseY) {
        List<String> tip = new ArrayList<String>();
        String[] names = FluidFilterSC.names(container.filter());
        for (int i = 0; i < FluidFilterSC.SLOTS; i++) {
            if (inside(mouseX, mouseY, guiLeft + ContainerFluidFilterSC.GHOST_X - 1 + i * 18, guiTop + ContainerFluidFilterSC.GHOST_Y - 1, 18, 18)) {
                if (names[i] != null) {
                    Fluid f = FluidRegistry.getFluid(names[i]);
                    tip.add(FluidFilterSC.displayName(names[i]));
                    tip.add("§9" + (f == null ? Lang.tr("sc.fluidfilter.gone") : FluidFilterSC.modName(f)));
                }
                tip.add("§7" + Lang.tr("sc.fluidfilter.slot.hint"));
                return tip;
            }
        }
        Entry e = rowAt(mouseX, mouseY);
        if (e != null) {
            tip.add(e.title);
            tip.add("§9" + e.mod);
            tip.add("§8" + e.name);
            tip.add("§7" + Lang.tr(FluidFilterSC.contains(container.filter(), e.name) ? "sc.fluidfilter.list.remove" : "sc.fluidfilter.list.add"));
            return tip;
        }
        GuiButton b = (GuiButton) buttonList.get(0);
        if (inside(mouseX, mouseY, b.xPosition, b.yPosition, b.width, b.height)) {
            tip.add(Lang.tr("sc.filter.tip.0"));
            return tip;
        }
        return null;
    }
}
