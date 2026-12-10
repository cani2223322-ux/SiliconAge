package com.sc.debug;

import com.sc.block.BlockFactorySC;
import com.sc.block.BlockMachineSC;
import com.sc.init.ModBlocks;
import com.sc.machine.MachineType;
import com.sc.tileentity.TileEntityFactorySC;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;

/** Isolated Forge world regression, enabled with -Dsc.worldtest.factoryheight=true. */
public final class WorldTestFactoryHeightSC {
    private static final int Y = 150, Z = 80;
    private boolean done;

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        World w = DimensionManager.getWorld(0);
        if (done || event.phase != TickEvent.Phase.END || w == null) return;
        done = true;
        BlockFactorySC[] blocks = {ModBlocks.factoryAdv, ModBlocks.factoryElecAdv, ModBlocks.factoryChemAdv,
                ModBlocks.factory, ModBlocks.factoryElec, ModBlocks.factoryChem};
        WorldTestChunksSC chunks = new WorldTestChunksSC();
        chunks.hold(w, 8992, Z - 8, 9104, Z + 16);
        try {
            for (int i = 0; i < blocks.length; i++) {
                int x = 9000 + i * 16;
                boolean improved = i < 3;
                int side = improved ? 7 : 5;
                w.setBlock(x + 2, Y + 1, Z, blocks[i], BlockFactorySC.CONTROLLER, 2);
                TileEntityFactorySC plant = (TileEntityFactorySC) w.getTileEntity(x + 2, Y + 1, Z);
                plant.setFacing(2);
                for (int height : new int[]{3, 4, 5, 6, 3}) {
                    build(w, blocks[i], plant, x, side, height);
                    plant.scanForTest();
                    boolean valid = height <= (improved ? 5 : 3);
                    boolean ok = plant.formed() == valid;
                    if (valid) {
                        int[] pos = plant.local(x + side - 2, Y + height - 2, Z + side - 2);
                        int code = plant.cell(plant.cellIndex(pos[0], pos[1], pos[2]));
                        NBTTagCompound nbt = new NBTTagCompound();
                        plant.writeToNBT(nbt);
                        TileEntityFactorySC copy = (TileEntityFactorySC) blocks[i].createTileEntity(w, BlockFactorySC.CONTROLLER);
                        copy.readFromNBT(nbt);
                        ok &= plant.height() == height && copy.height() == height
                                && plant.machineAt(code) == first(plant)
                                && plant.owns(x + 2, Y + height - 1, Z + 2)
                                && plant.count(code) == 2;
                        w.setBlockToAir(x + 2, Y + height - 1, Z + 2);
                        plant.scanForTest();
                        ok &= !plant.formed();
                    }
                    System.out.println("[FACTORY-HEIGHT] " + (ok ? "PASS " : "FAIL ") + plant.getClass().getSimpleName() + " height " + height);
                }
            }
        } finally {
            chunks.releaseAll();
        }
    }

    private static MachineType first(TileEntityFactorySC plant) {
        return plant.kinds() == 0 ? MachineType.CRUSHER : plant.kind(0);
    }

    private static void build(World w, BlockFactorySC block, TileEntityFactorySC plant, int x, int side, int height) {
        for (int a = 0; a < side; a++) for (int c = 0; c < side; c++) for (int b = 0; b < 6; b++) {
            if (a == 2 && b == 1 && c == 0) continue;
            if (b < height && (a == 0 || c == 0 || a == side - 1 || c == side - 1 || b == 0 || b == height - 1)) {
                w.setBlock(x + a, Y + b, Z + c, block, BlockFactorySC.CASING, 2);
            } else {
                w.setBlockToAir(x + a, Y + b, Z + c);
            }
        }
        int inner = side - 2;
        for (int k = 0; k < Math.max(1, plant.kinds()); k++) {
            MachineType t = k == 0 ? first(plant) : plant.kind(k);
            w.setBlock(x + 1 + k % inner, Y + 1, Z + 1 + k / inner, BlockMachineSC.blockFor(t), BlockMachineSC.metaFor(t), 2);
        }
        MachineType t = first(plant);
        w.setBlock(x + inner, Y + height - 2, Z + inner, BlockMachineSC.blockFor(t), BlockMachineSC.metaFor(t), 2);
    }
}
