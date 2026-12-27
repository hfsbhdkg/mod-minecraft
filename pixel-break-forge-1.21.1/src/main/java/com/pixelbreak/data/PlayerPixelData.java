package com.pixelbreak.data;

import com.pixelbreak.network.ModNetwork;
import com.pixelbreak.network.SyncPixelStatePacket;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

public class PlayerPixelData {
    private static final String ROOT_TAG = "pixelbreak_data";
    private static final String KEY_BLOCKS = "blocks_broken";
    private static final String KEY_STEP = "pixel_step";
    private static final String KEY_FULL_SCREEN = "full_screen";
    private static final String KEY_SHOW_HUD = "show_hud";

    public static final double DEFAULT_PIXEL_STEP = 0.5;
    public static final double MIN_PIXEL_STEP = 0.05;
    public static final double MAX_PIXEL_STEP = 20.0;

    private static CompoundTag getOrCreateTag(Player player) {
        CompoundTag persistent = player.getPersistentData();
        if (!persistent.contains(ROOT_TAG, CompoundTag.TAG_COMPOUND)) {
            CompoundTag data = new CompoundTag();
            data.putInt(KEY_BLOCKS, 0);
            data.putDouble(KEY_STEP, DEFAULT_PIXEL_STEP);
            data.putBoolean(KEY_FULL_SCREEN, true);
            data.putBoolean(KEY_SHOW_HUD, true);
            persistent.put(ROOT_TAG, data);
        }
        return persistent.getCompound(ROOT_TAG);
    }

    public static int getBlocksBroken(Player player) {
        return Math.max(0, getOrCreateTag(player).getInt(KEY_BLOCKS));
    }

    public static void setBlocksBroken(Player player, int count) {
        getOrCreateTag(player).putInt(KEY_BLOCKS, Math.max(0, count));
    }

    public static int incrementBlocksBroken(Player player) {
        int next = getBlocksBroken(player) + 1;
        setBlocksBroken(player, next);
        return next;
    }

    public static double getPixelStep(Player player) {
        CompoundTag tag = getOrCreateTag(player);
        if (!tag.contains(KEY_STEP)) {
            return DEFAULT_PIXEL_STEP;
        }
        return clampStep(tag.getDouble(KEY_STEP));
    }

    public static void setPixelStep(Player player, double step) {
        getOrCreateTag(player).putDouble(KEY_STEP, clampStep(step));
    }

    public static boolean isFullScreenMode(Player player) {
        CompoundTag tag = getOrCreateTag(player);
        return !tag.contains(KEY_FULL_SCREEN) || tag.getBoolean(KEY_FULL_SCREEN);
    }

    public static void setFullScreenMode(Player player, boolean fullScreen) {
        getOrCreateTag(player).putBoolean(KEY_FULL_SCREEN, fullScreen);
    }

    public static boolean isShowHud(Player player) {
        CompoundTag tag = getOrCreateTag(player);
        return !tag.contains(KEY_SHOW_HUD) || tag.getBoolean(KEY_SHOW_HUD);
    }

    public static void setShowHud(Player player, boolean showHud) {
        getOrCreateTag(player).putBoolean(KEY_SHOW_HUD, showHud);
    }

    public static void copyData(Player original, Player target) {
        CompoundTag origPersistent = original.getPersistentData();
        if (origPersistent.contains(ROOT_TAG, CompoundTag.TAG_COMPOUND)) {
            target.getPersistentData().put(ROOT_TAG, origPersistent.getCompound(ROOT_TAG).copy());
        }
    }

    public static void syncToPlayer(ServerPlayer player) {
        ModNetwork.sendToPlayer(player, new SyncPixelStatePacket(
                getBlocksBroken(player),
                getPixelStep(player),
                isFullScreenMode(player),
                isShowHud(player)
        ));
    }

    private static double clampStep(double step) {
        if (Double.isNaN(step) || Double.isInfinite(step)) {
            return DEFAULT_PIXEL_STEP;
        }
        return Math.max(MIN_PIXEL_STEP, Math.min(MAX_PIXEL_STEP, step));
    }
}
