package com.lettersurvival.game;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public class SafeRescueHandler {
    // Maximum upward distance to teleport player onto safe ground above
    public static final int MAX_SURFACE_TELEPORT_HEIGHT = 12;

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

        // 1. Check if there is safe ground within a short distance upward
        BlockPos safeSurface = findNearbySurfaceAbove(level, feetPos);
        if (safeSurface != null) {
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
            return;
        }

        // 2. Player is deep underground -> excavate a 2x2x2 pocket around them (excluding bedrock, chests, etc.)
        int startX = (player.getX() - feetPos.getX()) >= 0.5 ? feetPos.getX() : feetPos.getX() - 1;
        int startZ = (player.getZ() - feetPos.getZ()) >= 0.5 ? feetPos.getZ() : feetPos.getZ() - 1;
        int startY = Math.max(level.getMinBuildHeight() + 1, feetPos.getY());

        for (int dx = 0; dx < 2; dx++) {
            for (int dy = 0; dy < 2; dy++) {
                for (int dz = 0; dz < 2; dz++) {
                    BlockPos pos = new BlockPos(startX + dx, startY + dy, startZ + dz);
                    if (pos.getY() < level.getMinBuildHeight() || pos.getY() >= level.getMaxBuildHeight()) {
                        continue;
                    }
                    BlockState state = level.getBlockState(pos);
                    if (!isProtectedBlock(level, pos, state)) {
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                    }
                }
            }
        }

        // If the exact column the player is in still contains a protected block (e.g. chest/bedrock), nudge to a clear column in the 2x2x2
        if (isBlocking(level, feetPos) || isBlocking(level, headPos)) {
            outer:
            for (int dx = 0; dx < 2; dx++) {
                for (int dz = 0; dz < 2; dz++) {
                    BlockPos colFeet = new BlockPos(startX + dx, startY, startZ + dz);
                    if (!isBlocking(level, colFeet) && !isBlocking(level, colFeet.above())) {
                        player.teleportTo(
                                level,
                                colFeet.getX() + 0.5,
                                colFeet.getY(),
                                colFeet.getZ() + 0.5,
                                player.getYRot(),
                                player.getXRot()
                        );
                        break outer;
                    }
                }
            }
        }

        player.setDeltaMovement(Vec3.ZERO);
        player.hurtMarked = true;
        player.resetFallDistance();
        player.displayClientMessage(
                Component.literal("§e[Letter Survival] §fВокруг вас выкопана безопасная зона 2×2×2!"),
                true
        );
    }

    private static BlockPos findNearbySurfaceAbove(ServerLevel level, BlockPos startFeet) {
        int maxY = level.getMaxBuildHeight() - 2;
        for (int dy = 1; dy <= MAX_SURFACE_TELEPORT_HEIGHT; dy++) {
            BlockPos candidate = startFeet.above(dy);
            if (candidate.getY() > maxY) {
                break;
            }
            if (isBlocking(level, candidate.below())
                    && !isBlocking(level, candidate)
                    && !isBlocking(level, candidate.above())
                    && !level.getFluidState(candidate).is(FluidTags.LAVA)
                    && !level.getFluidState(candidate.above()).is(FluidTags.LAVA)) {
                return candidate;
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

    private static boolean isProtectedBlock(ServerLevel level, BlockPos pos, BlockState state) {
        if (state.isAir()) {
            return true;
        }
        // Unbreakable blocks: bedrock, end portal frame, barrier, command blocks, etc.
        if (state.getDestroySpeed(level, pos) < 0.0F) {
            return true;
        }
        // All block entities: chests, barrels, shulker boxes, furnaces, spawners, beacons, signs, hoppers, ender chests, vaults, etc.
        if (state.hasBlockEntity()) {
            return true;
        }
        // Extra special blocks
        if (state.is(Blocks.END_PORTAL)
                || state.is(Blocks.NETHER_PORTAL)
                || state.is(Blocks.REINFORCED_DEEPSLATE)) {
            return true;
        }
        return false;
    }
}
