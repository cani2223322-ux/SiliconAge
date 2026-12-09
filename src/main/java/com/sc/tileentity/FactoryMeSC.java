package com.sc.tileentity;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;

/**
 * A plant an ME network can run (2026-12-09, for the AE2 addon's Factory Gateway): its lines (what it makes), their switches, its stock of
 * each, taking a product out, and its materials to top up. The plant works the same with or without it - the gateway only reads, switches
 * lines, takes products and brings materials (water through fillInput). Lines may produce items or fluids.
 */
public interface FactoryMeSC {

    /** The plant's lines (a product each). */
    int meLines();

    /** The line's item product, or null for a fluid line. */
    ItemStack meLineItem(int line);

    /** An ME request can keep an item line working past its local order limit. */
    void meRequestLine(int line, boolean requested);

    /** Fluids the gateway may top up. */
    Fluid[] meFeedFluids();

    /** Room for a material in the input slots used by the gateway. */
    int meInputRoom(ItemStack sample);
    Fluid meLineFluid(int line);

    boolean meLineOn(int line);

    void meSetLineOn(int line, boolean on);

    /** What the plant holds of the line's product in items or mB. */
    int meStock(int line);

    /** Takes up to `amount` items or mB of the line's product - what may go out (the chains inside keep theirs); @return what was (or would be) taken. */
    int meTake(int line, int amount, boolean doTake);

    /** The materials the plant's store takes: how many, one sample each, how many it holds. */
    int meMaterials();

    ItemStack meMaterial(int m);

    /** Everything that goes in for the material, the main one first (2026-12-09: lithium dust, then crushed spodumene). */
    ItemStack[] meMaterialVariants(int m);

    int meMaterialStock(int m);

    /** Puts what fits of `s` into the store (s.stackSize goes down by it). */
    void meOffer(ItemStack s);

    /** The plant stands formed and isn't switched off. */
    boolean meWorking();
}
