package com.pixelbreak.client;

import com.pixelbreak.data.PlayerPixelData;
import com.pixelbreak.network.SyncPixelStatePacket;

public class ClientPixelState {
    public static final int MIN_RESOLUTION = 2;

    private static int blocksBroken = 0;
    private static double pixelStep = PlayerPixelData.DEFAULT_PIXEL_STEP;
    private static boolean fullScreenMode = true;
    private static boolean showHud = true;

    private static int lastEffectiveWidth = 0;
    private static int lastEffectiveHeight = 0;

    public static void update(SyncPixelStatePacket msg) {
        blocksBroken = Math.max(0, msg.blocksBroken);
        pixelStep = msg.pixelStep;
        fullScreenMode = msg.fullScreenMode;
        showHud = msg.showHud;
    }

    public static void reset() {
        blocksBroken = 0;
        pixelStep = PlayerPixelData.DEFAULT_PIXEL_STEP;
        fullScreenMode = true;
        showHud = true;
        lastEffectiveWidth = 0;
        lastEffectiveHeight = 0;
    }

    public static int getBlocksBroken() {
        return blocksBroken;
    }

    public static double getPixelStep() {
        return pixelStep;
    }

    public static boolean isFullScreenMode() {
        return fullScreenMode;
    }

    public static boolean isShowHud() {
        return showHud;
    }

    public static double getPixelScale() {
        if (blocksBroken <= 0) {
            return 1.0;
        }
        return 1.0 + (blocksBroken * pixelStep);
    }

    public static int computeTargetWidth(int mainWidth) {
        if (blocksBroken <= 0) {
            return mainWidth;
        }
        return Math.max(MIN_RESOLUTION, Math.min(mainWidth, (int) Math.round(mainWidth / getPixelScale())));
    }

    public static int computeTargetHeight(int mainHeight) {
        if (blocksBroken <= 0) {
            return mainHeight;
        }
        return Math.max(MIN_RESOLUTION, Math.min(mainHeight, (int) Math.round(mainHeight / getPixelScale())));
    }

    public static void setLastEffectiveResolution(int w, int h) {
        lastEffectiveWidth = w;
        lastEffectiveHeight = h;
    }

    public static int getLastEffectiveWidth() {
        return lastEffectiveWidth;
    }

    public static int getLastEffectiveHeight() {
        return lastEffectiveHeight;
    }
}
