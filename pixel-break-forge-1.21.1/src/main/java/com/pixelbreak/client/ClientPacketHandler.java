package com.pixelbreak.client;

import com.pixelbreak.network.SyncPixelStatePacket;

public class ClientPacketHandler {
    public static void handleSync(SyncPixelStatePacket msg) {
        ClientPixelState.update(msg);
    }
}
