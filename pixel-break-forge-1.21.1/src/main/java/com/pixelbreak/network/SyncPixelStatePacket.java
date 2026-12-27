package com.pixelbreak.network;

import com.pixelbreak.client.ClientPacketHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraftforge.fml.DistExecutor;

public class SyncPixelStatePacket {
    public final int blocksBroken;
    public final double pixelStep;
    public final boolean fullScreenMode;
    public final boolean showHud;

    public SyncPixelStatePacket(int blocksBroken, double pixelStep, boolean fullScreenMode, boolean showHud) {
        this.blocksBroken = blocksBroken;
        this.pixelStep = pixelStep;
        this.fullScreenMode = fullScreenMode;
        this.showHud = showHud;
    }

    public static void encode(SyncPixelStatePacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.blocksBroken);
        buf.writeDouble(msg.pixelStep);
        buf.writeBoolean(msg.fullScreenMode);
        buf.writeBoolean(msg.showHud);
    }

    public static SyncPixelStatePacket decode(FriendlyByteBuf buf) {
        int blocksBroken = buf.readVarInt();
        double pixelStep = buf.readDouble();
        boolean fullScreenMode = buf.readBoolean();
        boolean showHud = buf.readBoolean();
        return new SyncPixelStatePacket(blocksBroken, pixelStep, fullScreenMode, showHud);
    }

    public static void handle(SyncPixelStatePacket msg, CustomPayloadEvent.Context ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPacketHandler.handleSync(msg));
        ctx.setPacketHandled(true);
    }
}
