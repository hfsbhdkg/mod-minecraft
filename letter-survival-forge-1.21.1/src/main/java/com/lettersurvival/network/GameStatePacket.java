package com.lettersurvival.network;

import com.lettersurvival.client.ClientPacketHandler;
import com.lettersurvival.game.GamePhase;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraftforge.fml.DistExecutor;

public class GameStatePacket {
    public final GamePhase phase;
    public final char targetLetter;
    public final int phaseTicksRemaining;
    public final int phaseTotalTicks;
    public final String alphabet;
    public final long roundId;

    public GameStatePacket(
            GamePhase phase,
            char targetLetter,
            int phaseTicksRemaining,
            int phaseTotalTicks,
            String alphabet,
            long roundId
    ) {
        this.phase = phase;
        this.targetLetter = targetLetter;
        this.phaseTicksRemaining = phaseTicksRemaining;
        this.phaseTotalTicks = phaseTotalTicks;
        this.alphabet = alphabet != null ? alphabet : "";
        this.roundId = roundId;
    }

    public static void encode(GameStatePacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.phase.getId());
        buf.writeChar(msg.targetLetter);
        buf.writeVarInt(msg.phaseTicksRemaining);
        buf.writeVarInt(msg.phaseTotalTicks);
        buf.writeUtf(msg.alphabet, 128);
        buf.writeVarLong(msg.roundId);
    }

    public static GameStatePacket decode(FriendlyByteBuf buf) {
        GamePhase phase = GamePhase.byId(buf.readVarInt());
        char targetLetter = buf.readChar();
        int ticksRemaining = buf.readVarInt();
        int totalTicks = buf.readVarInt();
        String alphabet = buf.readUtf(128);
        long roundId = buf.readVarLong();
        return new GameStatePacket(phase, targetLetter, ticksRemaining, totalTicks, alphabet, roundId);
    }

    public static void handle(GameStatePacket msg, CustomPayloadEvent.Context ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPacketHandler.handleGameState(msg));
        ctx.setPacketHandled(true);
    }
}
