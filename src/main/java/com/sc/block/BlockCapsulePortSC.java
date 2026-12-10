package com.sc.block;

import com.sc.Reference;
import com.sc.init.ModCreativeTab;
import com.sc.tileentity.TileEntityCapsulePortSC;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

public class BlockCapsulePortSC extends Block {
    public BlockCapsulePortSC() {
        super(Material.iron);
        setBlockName(Reference.ASSETS + ".capsulePort");
        setBlockTextureName(Reference.ASSETS + ":capsulePort");
        setCreativeTab(ModCreativeTab.TAB);
        setHardness(5F);
        setResistance(30F);
        setStepSound(soundTypeMetal);
        setHarvestLevel("pickaxe", 1);
    }

    @Override
    public boolean hasTileEntity(int meta) {
        return true;
    }

    @Override
    public TileEntity createTileEntity(World world, int meta) {
        return new TileEntityCapsulePortSC();
    }
}
