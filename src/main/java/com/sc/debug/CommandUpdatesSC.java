package com.sc.debug;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentText;
import net.minecraft.world.IWorldAccess;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

/**
 * /scupdates start | stop [n] - which blocks the server re-sends to the players most often (2026-12-05, a base's FPS).
 * Every World.markBlockForUpdate (a block set, or a tile asking for its description packet) is a chunk section the
 * client rebuilds; a block doing it every tick costs the client frames. start listens on every loaded world, stop
 * prints the top n positions (block, tile class, updates a second) to the chat and the log ([SC-UPD]).
 */
public class CommandUpdatesSC extends CommandBase {

    private static Counter counter;
    private static long startedMs;

    @Override
    public String getCommandName() {
        return "scupdates";
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/scupdates start | stop [top]";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 2;
    }

    @Override
    public boolean canCommandSenderUseCommand(ICommandSender sender) {
        return sender.canCommandSenderUseCommand(getRequiredPermissionLevel(), getCommandName());
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        String op = args.length > 0 ? args[0] : "";
        if ("start".equals(op)) {
            detach();
            counter = new Counter();
            for (WorldServer w : MinecraftServer.getServer().worldServers) {
                w.addWorldAccess(counter.forWorld(w));
            }
            startedMs = System.currentTimeMillis();
            sender.addChatMessage(new ChatComponentText("[SC-UPD] counting block updates; /scupdates stop to see them"));
        } else if ("stop".equals(op)) {
            if (counter == null) {
                sender.addChatMessage(new ChatComponentText("[SC-UPD] not running: /scupdates start"));
                return;
            }
            Counter c = counter;
            detach();
            double secs = Math.max(1, System.currentTimeMillis() - startedMs) / 1000D;
            int top = args.length > 1 ? Math.max(1, Math.min(200, parseInt(sender, args[1]))) : 20;
            report(sender, c, secs, top);
        } else {
            sender.addChatMessage(new ChatComponentText(getCommandUsage(sender)));
        }
    }

    private static void detach() {
        if (counter == null) {
            return;
        }
        for (Map.Entry<World, Listener> e : counter.listeners.entrySet()) {
            e.getKey().removeWorldAccess(e.getValue());
        }
        counter = null;
    }

    private static void report(ICommandSender sender, Counter c, double secs, int top) {
        List<Map.Entry<String, int[]>> all = new ArrayList<Map.Entry<String, int[]>>(c.counts.entrySet());
        Collections.sort(all, new Comparator<Map.Entry<String, int[]>>() {
            public int compare(Map.Entry<String, int[]> a, Map.Entry<String, int[]> b) {
                return b.getValue()[0] - a.getValue()[0];
            }
        });
        // by kind too: the same block / tile class summed over its positions
        Map<String, int[]> kinds = new HashMap<String, int[]>();
        for (Map.Entry<String, int[]> e : all) {
            String kind = c.kinds.get(e.getKey());
            int[] k = kinds.get(kind);
            if (k == null) {
                kinds.put(kind, k = new int[2]);
            }
            k[0] += e.getValue()[0];
            k[1]++;
        }
        List<Map.Entry<String, int[]>> byKind = new ArrayList<Map.Entry<String, int[]>>(kinds.entrySet());
        Collections.sort(byKind, new Comparator<Map.Entry<String, int[]>>() {
            public int compare(Map.Entry<String, int[]> a, Map.Entry<String, int[]> b) {
                return b.getValue()[0] - a.getValue()[0];
            }
        });
        say(sender, String.format("[SC-UPD] %.0f s: %d updates at %d positions (%.1f/s)", secs, c.total, all.size(), c.total / secs));
        for (int i = 0; i < Math.min(top, byKind.size()); i++) {
            Map.Entry<String, int[]> e = byKind.get(i);
            say(sender, String.format("[SC-UPD] kind %.1f/s at %d positions: %s", e.getValue()[0] / secs, e.getValue()[1], e.getKey()));
        }
        for (int i = 0; i < Math.min(top, all.size()); i++) {
            Map.Entry<String, int[]> e = all.get(i);
            say(sender, String.format("[SC-UPD] pos %.1f/s %s %s", e.getValue()[0] / secs, e.getKey(), c.kinds.get(e.getKey())));
        }
    }

    private static void say(ICommandSender sender, String s) {
        System.out.println(s);
        sender.addChatMessage(new ChatComponentText(s));
    }

    private static final class Counter {
        final Map<World, Listener> listeners = new HashMap<World, Listener>();
        final Map<String, int[]> counts = new HashMap<String, int[]>();
        final Map<String, String> kinds = new HashMap<String, String>();
        long total;

        Listener forWorld(World w) {
            Listener l = new Listener(this, w);
            listeners.put(w, l);
            return l;
        }

        void hit(World w, int x, int y, int z) {
            total++;
            String key = w.provider.dimensionId + ":" + x + "," + y + "," + z;
            int[] n = counts.get(key);
            if (n == null) {
                counts.put(key, n = new int[1]);
                Block b = w.getBlock(x, y, z);
                TileEntity te = w.getTileEntity(x, y, z);
                kinds.put(key, Block.blockRegistry.getNameForObject(b) + ":" + w.getBlockMetadata(x, y, z)
                        + (te == null ? "" : " " + te.getClass().getSimpleName()));
            }
            n[0]++;
        }
    }

    private static final class Listener implements IWorldAccess {
        final Counter c;
        final World w;

        Listener(Counter c, World w) {
            this.c = c;
            this.w = w;
        }

        public void markBlockForUpdate(int x, int y, int z) {
            c.hit(w, x, y, z);
        }

        public void markBlockForRenderUpdate(int x, int y, int z) {
        }

        public void markBlockRangeForRenderUpdate(int x0, int y0, int z0, int x1, int y1, int z1) {
        }

        public void playSound(String sound, double x, double y, double z, float volume, float pitch) {
        }

        public void playSoundToNearExcept(EntityPlayer p, String sound, double x, double y, double z, float volume, float pitch) {
        }

        public void spawnParticle(String name, double x, double y, double z, double vx, double vy, double vz) {
        }

        public void onEntityCreate(Entity e) {
        }

        public void onEntityDestroy(Entity e) {
        }

        public void playRecord(String record, int x, int y, int z) {
        }

        public void broadcastSound(int id, int x, int y, int z, int data) {
        }

        public void playAuxSFX(EntityPlayer p, int id, int x, int y, int z, int data) {
        }

        public void destroyBlockPartially(int id, int x, int y, int z, int progress) {
        }

        public void onStaticEntitiesChanged() {
        }
    }
}
