package com.sc.nei;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.lwjgl.opengl.GL11;

import com.sc.inventory.GuiHoloSC;
import com.sc.machine.MachineType;
import com.sc.manual.Lang;

import codechicken.lib.gui.GuiDraw;
import codechicken.nei.NEIServerUtils;
import codechicken.nei.PositionedStack;
import codechicken.nei.recipe.TemplateRecipeHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

/**
 * 2026-12-08: NEI pages of the machines with no recipe list - the Electric Water Pump and the Plantation Controller (their
 * work is a branch of its own in TileEntityMachineSC). One page each: what goes in, the machine, what comes out, the
 * energy and the reference book's text about it. R on what it makes, U on the machine or what it takes opens it.
 * One subclass per machine: NEI 1.0.5 drops a second handler of the same class (MachineHandlersSC).
 */
public abstract class InfoMachineHandlerSC extends TemplateRecipeHandler {

    private static final int W = 166, H = 124, SLOT_Y = 8, MACHINE_X = 75, TEXT_Y = 34;
    private final MachineType type;

    protected InfoMachineHandlerSC(MachineType type) {
        this.type = type;
    }

    MachineType getMachineType() {
        return type;
    }

    /** What the machine takes (shown left of it). */
    protected abstract List<ItemStack> inputs();

    /** What it gives (shown right of it). */
    protected abstract List<ItemStack> outputs();

    /** Whether R on this stack is about something the machine makes. */
    protected boolean makes(ItemStack result) {
        for (ItemStack o : outputs()) {
            if (NEIServerUtils.areStacksSameTypeCrafting(o, result)) {
                return true;
            }
        }
        return false;
    }

    /** Whether U on this stack is about something the machine takes. */
    protected boolean takes(ItemStack ingredient) {
        for (ItemStack i : inputs()) {
            if (NEIServerUtils.areStacksSameTypeCrafting(i, ingredient)) {
                return true;
            }
        }
        return false;
    }

    private String ownId() {
        return "sc.machine." + type.name();
    }

    @Override
    public String getRecipeName() {
        return type.localizedName();
    }

    @Override
    public String getGuiTexture() {
        return "textures/gui/container/furnace.png";
    }

    @Override
    public String getOverlayIdentifier() {
        return ownId();
    }

    @Override
    public int recipiesPerPage() {
        return 1;
    }

    @Override
    public List<Class<? extends GuiContainer>> getRecipeTransferRectGuis() {
        return new ArrayList<Class<? extends GuiContainer>>();
    }

    @Override
    public void loadCraftingRecipes(String outputId, Object... results) {
        if (ownId().equals(outputId)) {
            arecipes.add(new CachedInfo());
        } else {
            super.loadCraftingRecipes(outputId, results);
        }
    }

    @Override
    public void loadCraftingRecipes(ItemStack result) {
        if (result != null && makes(result)) {
            arecipes.add(new CachedInfo());
        }
    }

    @Override
    public void loadUsageRecipes(ItemStack ingredient) {
        if (ingredient != null && (NEIServerUtils.areStacksSameTypeCrafting(ingredient, MachineRecipeHandlerSC.machineStack(type))
                || takes(ingredient))) {
            arecipes.add(new CachedInfo());
        }
    }

    @Override
    public void drawBackground(int recipe) {
        GL11.glColor4f(1F, 1F, 1F, 1F);
        GuiHoloSC.screen(0, 0, W, H);
        CachedInfo r = (CachedInfo) arecipes.get(recipe);
        for (PositionedStack p : r.in) {
            GuiHoloSC.slot(p.relx, p.rely, false);
        }
        GuiHoloSC.slot(MACHINE_X, SLOT_Y, true);
        for (PositionedStack p : r.out) {
            GuiHoloSC.slot(p.relx, p.rely, true);
        }
        GL11.glColor4f(1F, 1F, 1F, 1F);
    }

    @Override
    public void drawExtras(int recipe) {
        FontRenderer f = Minecraft.getMinecraft().fontRenderer;
        GuiDraw.drawString(">", MACHINE_X - 9, SLOT_Y + 4, GuiHoloSC.LABEL, false);
        GuiDraw.drawString(">", MACHINE_X + 21, SLOT_Y + 4, GuiHoloSC.LABEL, false);
        GuiDraw.drawString(Lang.tr("sc.nei.info.cost", type.tier.name(), type.euPerTick), 6, TEXT_Y - 8, GuiHoloSC.VALUE, false);
        float k = 0.75F;
        @SuppressWarnings("unchecked")
        List<String> lines = f.listFormattedStringToWidth(
                Lang.tr("sc.manual.machine." + type.name().toLowerCase(Locale.ROOT)), (int) ((W - 12) / k));
        GL11.glPushMatrix();
        GL11.glTranslatef(6F, TEXT_Y + 2F, 0F);
        GL11.glScalef(k, k, 1F);
        int max = (int) ((H - TEXT_Y - 6) / (10 * k));
        for (int i = 0; i < lines.size() && i < max; i++) {
            GuiDraw.drawString(lines.get(i), 0, i * 10, GuiHoloSC.LABEL, false);
        }
        GL11.glPopMatrix();
        GuiHoloSC.glint(0, 0, W, H);
        GL11.glColor4f(1F, 1F, 1F, 1F);
    }

    /** The page: the inputs left of the machine, the outputs right of it. */
    public class CachedInfo extends CachedRecipe {
        final List<PositionedStack> in = new ArrayList<PositionedStack>(), out = new ArrayList<PositionedStack>();
        final List<PositionedStack> others = new ArrayList<PositionedStack>();

        CachedInfo() {
            List<ItemStack> ins = inputs(), outs = outputs();
            for (int i = 0; i < ins.size(); i++) {
                in.add(new PositionedStack(ins.get(i), MACHINE_X - 14 - 18 * (ins.size() - i), SLOT_Y));
            }
            for (int i = 0; i < outs.size(); i++) {
                out.add(new PositionedStack(outs.get(i), MACHINE_X + 32 + 18 * i, SLOT_Y));
            }
            others.add(new PositionedStack(MachineRecipeHandlerSC.machineStack(type), MACHINE_X, SLOT_Y));
            others.addAll(out.subList(Math.min(1, out.size()), out.size()));
        }

        @Override
        public PositionedStack getResult() {
            return out.isEmpty() ? null : out.get(0);
        }

        @Override
        public List<PositionedStack> getIngredients() {
            return in;
        }

        @Override
        public List<PositionedStack> getOtherStacks() {
            return others;
        }
    }

    // ---- the machines ----

    /** Electric Water Pump: water sources beside it -> water into its neighbours. */
    public static class WaterPump extends InfoMachineHandlerSC {
        public WaterPump() {
            super(MachineType.WATER_PUMP);
        }

        private static ItemStack water() {
            return com.sc.item.ItemFluidDropSC.stackOf(FluidRegistry.WATER);
        }

        @Override
        protected List<ItemStack> inputs() {
            List<ItemStack> l = new ArrayList<ItemStack>();
            l.add(new ItemStack(Items.water_bucket));
            return l;
        }

        @Override
        protected List<ItemStack> outputs() {
            List<ItemStack> l = new ArrayList<ItemStack>();
            ItemStack w = water();
            l.add(w != null ? w : new ItemStack(Items.water_bucket));
            return l;
        }

        @Override
        protected boolean makes(ItemStack result) {
            FluidStack fs = MachineRecipeHandlerSC.fluidFor(result);
            return fs != null && fs.getFluid() == FluidRegistry.WATER;
        }

        @Override
        protected boolean takes(ItemStack ingredient) {
            return false;   // water is used everywhere: U on it would only add noise; U on the pump opens the page
        }
    }

    /** Plantation Controller: hevea saplings and bone meal -> latex, saplings, with the felling module logs. */
    public static class Plantation extends InfoMachineHandlerSC {
        public Plantation() {
            super(MachineType.PLANTATION);
        }

        @Override
        protected List<ItemStack> inputs() {
            List<ItemStack> l = new ArrayList<ItemStack>();
            l.add(new ItemStack(com.sc.init.ModBlocks.heveaSapling));
            l.add(new ItemStack(Items.dye, 1, 15));
            return l;
        }

        @Override
        protected List<ItemStack> outputs() {
            List<ItemStack> l = new ArrayList<ItemStack>();
            l.add(new ItemStack(com.sc.init.ModItems.latex));
            l.add(new ItemStack(com.sc.init.ModBlocks.heveaSapling));
            l.add(new ItemStack(com.sc.init.ModBlocks.heveaLog));
            return l;
        }

        @Override
        protected boolean takes(ItemStack ingredient) {
            // bone meal goes into every farm: only the hevea sapling (and the controller itself) open the page
            return NEIServerUtils.areStacksSameTypeCrafting(ingredient, new ItemStack(com.sc.init.ModBlocks.heveaSapling));
        }
    }
}
