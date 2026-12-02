package com.sc.handler;

import com.sc.inventory.ContainerFluidFilterSC;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;

/**
 * Client -> server (2026-12-02): a click in the fluid filter screen's list of fluids - the fluid's
 * registry name (it doesn't fit the vanilla button packet's one byte). The server only acts while
 * the player has the fluid filter screen open; the name must be a registered fluid.
 */
public final class FilterNetSC {

    public static final SimpleNetworkWrapper CHANNEL = NetworkRegistry.INSTANCE.newSimpleChannel("SiliconAgeFilter");
    private static final int MAX_NAME = 256;

    private FilterNetSC() {
    }

    public static void init() {
        CHANNEL.registerMessage(Handler.class, Message.class, 0, Side.SERVER);
    }

    public static void toggleFluid(String name) {
        CHANNEL.sendToServer(new Message(name));
    }

    public static class Message implements IMessage {
        public String name;

        public Message() {
        }

        public Message(String name) {
            this.name = name;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            name = ByteBufUtils.readUTF8String(buf);
        }

        @Override
        public void toBytes(ByteBuf buf) {
            ByteBufUtils.writeUTF8String(buf, name);
        }
    }

    public static class Handler implements IMessageHandler<Message, IMessage> {
        @Override
        public IMessage onMessage(Message msg, MessageContext ctx) {
            EntityPlayerMP p = ctx.getServerHandler().playerEntity;
            if (msg.name == null || msg.name.length() > MAX_NAME || !(p.openContainer instanceof ContainerFluidFilterSC)) {
                return null;
            }
            ((ContainerFluidFilterSC) p.openContainer).toggle(msg.name);
            return null;
        }
    }
}
