package com.lettersurvival.game;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.phys.Vec3;

public class SafeRescueHandler {
    private static final int FALLBACK_SPIRAL_RADIUS = 8;

    public static void rescueAllPlayers(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            rescuePlayerIfTrapped(player);
        }
    }

    public static void rescuePlayerIfTrapped(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator()) {
            return;
        }

        ServerLevel level = player.serverLevel();
        BlockPos feetPos = player.blockPosition();
        BlockPos headPos = feetPos.above();

        boolean trapped = isBlocking(level, feetPos) || isBlocking(level, headPos);
        if (!trapped) {
            return;
        }

        BlockPos safeSurface = findSurfaceAbove(level, feetPos);

        player.teleportTo(
                level,
                safeSurface.getX() + 0.5,
                safeSurface.getY(),
                safeSurface.getZ() + 0.5,
                player.getYRot(),
                player.getXRot()
        );
        player.setDeltaMovement(Vec3.ZERO);
        player.hurtMarked = true;
        player.resetFallDistance();
        player.displayClientMessage(
                Component.literal("§e[Letter Survival] §fВас телепортировало на поверхность!"),
                true
        );
    }

    private static BlockPos findSurfaceAbove(ServerLevel level, BlockPos startFeet) {
        boolean hasCeiling = level.dimensionType().hasCeiling();
        int minSearchY = Math.max(level.getMinBuildHeight() + 1, startFeet.getY() + 1);
        int maxSearchY = hasCeiling
                ? Math.min(level.getLogicalHeight() - 3, level.getMaxBuildHeight() - 3)
                : level.getMaxBuildHeight() - 2;

        // 1. Try the player's exact (X, Z) column from the surface downward to land directly above on the surface
        BlockPos direct = findHighestSafeSpotInColumn(level, startFeet.getX(), startFeet.getZ(), minSearchY, maxSearchY);
        if (direct != null) {
            return direct;
        }

        // 2. If exact column has lava on the surface or solid blocks to build limit, check nearby columns
        for (int r = 1; r <= FALLBACK_SPIRAL_RADIUS; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.abs(dx) != r && Math.abs(dz) != r) {
                        continue;
                    }
                    BlockPos nearby = findHighestSafeSpotInColumn(
                            level,
                            startFeet.getX() + dx,
                            startFeet.getZ() + dz,
                            minSearchY,
                            maxSearchY
                    );
                    if (nearby != null) {
                        return nearby;
                    }
                }
            }
        }

        // 3. Ultimate fallback: top of the world in open air above the player
        int fallbackY = hasCeiling
                ? Math.min(level.getLogicalHeight() - 2, level.getMaxBuildHeight() - 2)
                : level.getMaxBuildHeight();
        return new BlockPos(startFeet.getX(), Math.max(minSearchY, fallbackY), startFeet.getZ());
    }

    private static BlockPos findHighestSafeSpotInColumn(ServerLevel level, int x, int z, int minY, int maxY) {
        BlockPos.MutableBlockPos belowPos = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos feetPos = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos headPos = new BlockPos.MutableBlockPos();

        for (int y = maxY; y >= minY; y--) {
            feetPos.set(x, y, z);
            headPos.set(x, y + 1, z);
            belowPos.set(x, y - 1, z);

            if (isBlocking(level, feetPos) || isBlocking(level, headPos)) {
                continue;
            }
            if (isLava(level, feetPos) || isLava(level, headPos) || isLava(level, belowPos)) {
                continue;
            }

            boolean solidFloor = isBlocking(level, belowPos);
            boolean safeWaterSurface = !level.getFluidState(belowPos).isEmpty()
                    && level.getFluidState(feetPos).isEmpty();

            if (solidFloor || safeWaterSurface) {
                return feetPos.immutable();
            }
        }
        return null;
    }

    private static boolean isBlocking(ServerLevel level, BlockPos pos) {
        if (pos.getY() < level.getMinBuildHeight() || pos.getY() >= level.getMaxBuildHeight()) {
            return false;
        }
        return !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    private static boolean isLava(ServerLevel level, BlockPos pos) {
        if (pos.getY() < level.getMinBuildHeight() || pos.getY() >= level.getMaxBuildHeight()) {
            return false;
        }
        return level.getFluidState(pos).is(FluidTags.LAVA);
    }
}
