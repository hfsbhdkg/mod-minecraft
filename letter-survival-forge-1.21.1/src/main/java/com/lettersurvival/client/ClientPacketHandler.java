package com.lettersurvival.client;

import com.lettersurvival.network.GameStatePacket;

public class ClientPacketHandler {
    public static void handleGameState(GameStatePacket msg) {
        ClientGameState.handlePacket(msg);
    }
}
