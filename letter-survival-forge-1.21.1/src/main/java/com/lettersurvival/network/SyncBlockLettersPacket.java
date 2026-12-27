package com.lettersurvival.network;

import com.lettersurvival.game.GameManager;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.network.CustomPayloadEvent;

import java.util.HashMap;
import java.util.Map;

public class SyncBlockLettersPacket {
    public final Map<ResourceLocation, Character> blockLetters;
    public final String alphabet;

    public SyncBlockLettersPacket(Map<ResourceLocation, Character> blockLetters, String alphabet) {
        this.blockLetters = blockLetters;
        this.alphabet = alphabet != null ? alphabet : "";
    }

    public static void encode(SyncBlockLettersPacket msg, FriendlyByteBuf buf) {
        buf.writeUtf(msg.alphabet, 128);
        buf.writeVarInt(msg.blockLetters.size());
        for (Map.Entry<ResourceLocation, Character> entry : msg.blockLetters.entrySet()) {
            buf.writeResourceLocation(entry.getKey());
            buf.writeChar(entry.getValue());
        }
    }

    public static SyncBlockLettersPacket decode(FriendlyByteBuf buf) {
        String alphabet = buf.readUtf(128);
        int size = buf.readVarInt();
        Map<ResourceLocation, Character> map = new HashMap<>(Math.min(size, 8192));
        for (int i = 0; i < size; i++) {
            ResourceLocation key = buf.readResourceLocation();
            char letter = buf.readChar();
            map.put(key, letter);
        }
        return new SyncBlockLettersPacket(map, alphabet);
    }

    public static void handle(SyncBlockLettersPacket msg, CustomPayloadEvent.Context ctx) {
        ServerPlayer sender = ctx.getSender();
        if (sender != null) {
            GameManager.getInstance().updateLocalizedLetters(msg.blockLetters, msg.alphabet);
        }
        ctx.setPacketHandled(true);
    }
}
