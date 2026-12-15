package com.sc.handler;

import com.sc.inventory.ContainerReplicatorSC;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;

public class ReplicatorNetSC {

    public static final SimpleNetworkWrapper CHANNEL = NetworkRegistry.INSTANCE.newSimpleChannel("SiliconAgeRepl");

    public static final int ACT_POWER = 0;
    public static final int ACT_REDSTONE = 1;
    public static final int ACT_BATTERY = 2;
    public static final int ACT_SCAN = 3;
    public static final int ACT_MODE = 4;
    public static final int ACT_SELECT = 5;
    public static final int ACT_DELETE = 6;
    public static final int ACT_CHIP_SYNC = 7;

    private static boolean registered = false;

    public static void init() {
        if (registered) {
            return;
        }
        registered = true;
        CHANNEL.registerMessage(Handler.class, Message.class, 0, Side.SERVER);
    }

    public static void send(int action, int arg, String str) {
        CHANNEL.sendToServer(new Message(action, arg, str));
    }

    public static class Message implements IMessage {

        public int action;
        public int arg;
        public String str = "";

        public Message() {
        }

        public Message(int action, int arg, String str) {
            this.action = action;
            this.arg = arg;
            this.str = str == null ? "" : str;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            if (buf.readableBytes() < 8) {
                action = -1;
                arg = 0;
                str = "";
                return;
            }
            action = buf.readInt();
            arg = buf.readInt();
            if (buf.readableBytes() <= 0) {
                str = "";
                return;
            }
            String s = ByteBufUtils.readUTF8String(buf);
            if (s == null || s.length() > 64) {
                action = -1;
                str = "";
                return;
            }
            str = s;
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(action);
            buf.writeInt(arg);
            ByteBufUtils.writeUTF8String(buf, str == null ? "" : str);
        }
    }

    public static class Handler implements IMessageHandler<Message, IMessage> {

        @Override
        public IMessage onMessage(Message msg, MessageContext ctx) {
            if (msg == null) {
                return null;
            }
            EntityPlayerMP player = null;
            if (ctx != null && ctx.getServerHandler() != null) {
                player = ctx.getServerHandler().playerEntity;
            }
            if (player == null) {
                return null;
            }
            apply(player, msg.action, msg.arg, msg.str);
            return null;
        }
    }

    public static void apply(EntityPlayer player, int action, int arg, String str) {
        if (player == null || action < ACT_POWER || action > ACT_CHIP_SYNC) {
            return;
        }
        if (str != null && str.length() > 64) {
            return;
        }
        if (player.openContainer instanceof ContainerReplicatorSC) {
            ContainerReplicatorSC container = (ContainerReplicatorSC) player.openContainer;
            if (!container.canInteractWith(player)) {
                return;
            }
            container.handleAction(action, arg, str == null ? "" : str);
        }
    }
}
