package com.lettersurvival.game;

import com.lettersurvival.LetterSurvivalMod;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Clearable;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

public class WorldVanishManager {
    // 100x100x100 cube centered around each player: [-50, +49] on X, Y, Z
    public static final int HALF_MIN = 50;
    public static final int HALF_MAX = 49;

    private static final EnumSet<Heightmap.Types> ALL_HEIGHTMAPS = EnumSet.of(
            Heightmap.Types.MOTION_BLOCKING,
            Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
            Heightmap.Types.OCEAN_FLOOR,
            Heightmap.Types.WORLD_SURFACE
    );

    private final Map<ResourceKey<Level>, DimensionSnapshot> activeSnapshots = new HashMap<>();

    public boolean hasActiveSnapshots() {
        return !activeSnapshots.isEmpty();
    }

    public void vanishBlocksAroundPlayers(MinecraftServer server, Predicate<Block> keepBlockPredicate) {
        if (!activeSnapshots.isEmpty()) {
            restoreAllBlocks(server, false);
        }

        // Group active players by dimension
        Map<ServerLevel, List<ServerPlayer>> playersByLevel = new HashMap<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!player.isAlive() || player.isSpectator()) {
                continue;
            }
            playersByLevel.computeIfAbsent(player.serverLevel(), k -> new ArrayList<>()).add(player);
        }

        BlockState airState = Blocks.AIR.defaultBlockState();
        BlockPos.MutableBlockPos mutablePos = new BlockPos.MutableBlockPos();

        for (Map.Entry<ServerLevel, List<ServerPlayer>> entry : playersByLevel.entrySet()) {
            ServerLevel level = entry.getKey();
            List<ServerPlayer> players = entry.getValue();

            DimensionSnapshot snapshot = new DimensionSnapshot();
            LongOpenHashSet processedPositions = new LongOpenHashSet(65536);

            int minBuildY = level.getMinBuildHeight();
            int maxBuildY = level.getMaxBuildHeight() - 1;
            int minSection = level.getMinSection();

            for (ServerPlayer player : players) {
                BlockPos center = player.blockPosition();
                int minX = center.getX() - HALF_MIN;
                int maxX = center.getX() + HALF_MAX;
                int minY = Math.max(minBuildY, center.getY() - HALF_MIN);
                int maxY = Math.min(maxBuildY, center.getY() + HALF_MAX);
                int minZ = center.getZ() - HALF_MIN;
                int maxZ = center.getZ() + HALF_MAX;

                int minCX = minX >> 4;
                int maxCX = maxX >> 4;
                int minCZ = minZ >> 4;
                int maxCZ = maxZ >> 4;

                for (int cx = minCX; cx <= maxCX; cx++) {
                    int chunkBaseX = cx << 4;
                    int lxStart = Math.max(0, minX - chunkBaseX);
                    int lxEnd = Math.min(15, maxX - chunkBaseX);

                    for (int cz = minCZ; cz <= maxCZ; cz++) {
                        LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                        if (chunk == null) {
                            continue;
                        }

                        int chunkBaseZ = cz << 4;
                        int lzStart = Math.max(0, minZ - chunkBaseZ);
                        int lzEnd = Math.min(15, maxZ - chunkBaseZ);

                        LevelChunkSection[] sections = chunk.getSections();
                        int startSecIdx = Math.max(0, (minY >> 4) - minSection);
                        int endSecIdx = Math.min(sections.length - 1, (maxY >> 4) - minSection);

                        boolean chunkModified = false;

                        for (int secIdx = startSecIdx; secIdx <= endSecIdx; secIdx++) {
                            LevelChunkSection section = sections[secIdx];
                            if (section == null || section.hasOnlyAir()) {
                                continue;
                            }

                            int sectionBaseY = (secIdx + minSection) << 4;
                            int lyStart = Math.max(0, minY - sectionBaseY);
                            int lyEnd = Math.min(15, maxY - sectionBaseY);

                            for (int ly = lyStart; ly <= lyEnd; ly++) {
                                int wy = sectionBaseY + ly;
                                for (int lz = lzStart; lz <= lzEnd; lz++) {
                                    int wz = chunkBaseZ + lz;
                                    for (int lx = lxStart; lx <= lxEnd; lx++) {
                                        BlockState state = section.getBlockState(lx, ly, lz);
                                        if (state.isAir()) {
                                            continue;
                                        }
                                        if (keepBlockPredicate.test(state.getBlock())) {
                                            continue;
                                        }

                                        int wx = chunkBaseX + lx;
                                        long packedPos = BlockPos.asLong(wx, wy, wz);
                                        if (!processedPositions.add(packedPos)) {
                                            continue;
                                        }

                                        snapshot.positions.add(packedPos);
                                        snapshot.states.add(state);

                                        if (state.hasBlockEntity()) {
                                            mutablePos.set(wx, wy, wz);
                                            BlockEntity be = chunk.getBlockEntity(mutablePos);
                                            if (be != null) {
                                                CompoundTag tag = be.saveWithFullMetadata(level.registryAccess());
                                                snapshot.blockEntityTags.put(packedPos, tag);
                                                if (be instanceof Clearable clearable) {
                                                    clearable.clearContent();
                                                }
                                                chunk.removeBlockEntity(mutablePos);
                                            }
                                        }

                                        section.setBlockState(lx, ly, lz, airState, false);
                                        chunkModified = true;
                                    }
                                }
                            }
                        }

                        if (chunkModified) {
                            snapshot.affectedChunks.add(chunk.getPos());
                        }
                    }
                }
            }

            if (!snapshot.positions.isEmpty()) {
                syncAffectedChunks(level, snapshot.affectedChunks);
                activeSnapshots.put(level.dimension(), snapshot);
                LetterSurvivalMod.LOGGER.debug(
                        "Vanished {} blocks across {} chunks in {}",
                        snapshot.positions.size(),
                        snapshot.affectedChunks.size(),
                        level.dimension().location()
                );
            }
        }
    }

    public void restoreAllBlocks(MinecraftServer server, boolean rescuePlayers) {
        if (activeSnapshots.isEmpty()) {
            return;
        }

        for (Map.Entry<ResourceKey<Level>, DimensionSnapshot> entry : activeSnapshots.entrySet()) {
            ServerLevel level = server.getLevel(entry.getKey());
            if (level == null) {
                continue;
            }

            DimensionSnapshot snapshot = entry.getValue();
            int minSection = level.getMinSection();

            int lastCX = Integer.MIN_VALUE;
            int lastCZ = Integer.MIN_VALUE;
            LevelChunk cachedChunk = null;

            int count = snapshot.positions.size();
            for (int i = 0; i < count; i++) {
                long packedPos = snapshot.positions.getLong(i);
                int wx = BlockPos.getX(packedPos);
                int wy = BlockPos.getY(packedPos);
                int wz = BlockPos.getZ(packedPos);

                int cx = wx >> 4;
                int cz = wz >> 4;
                if (cachedChunk == null || cx != lastCX || cz != lastCZ) {
                    cachedChunk = level.getChunk(cx, cz);
                    lastCX = cx;
                    lastCZ = cz;
                }

                LevelChunkSection[] sections = cachedChunk.getSections();
                int secIdx = (wy >> 4) - minSection;
                if (secIdx < 0 || secIdx >= sections.length) {
                    continue;
                }

                BlockState savedState = snapshot.states.get(i);
                sections[secIdx].setBlockState(wx & 15, wy & 15, wz & 15, savedState, false);

                CompoundTag beTag = snapshot.blockEntityTags.get(packedPos);
                if (beTag != null) {
                    BlockPos pos = new BlockPos(wx, wy, wz);
                    BlockEntity restored = BlockEntity.loadStatic(pos, savedState, beTag, level.registryAccess());
                    if (restored != null) {
                        cachedChunk.setBlockEntity(restored);
                    }
                }
            }

            syncAffectedChunks(level, snapshot.affectedChunks);
            LetterSurvivalMod.LOGGER.debug(
                    "Restored {} blocks across {} chunks in {}",
                    count,
                    snapshot.affectedChunks.size(),
                    level.dimension().location()
            );
        }

        activeSnapshots.clear();

        if (rescuePlayers) {
            SafeRescueHandler.rescueAllPlayers(server);
        }
    }

    private void syncAffectedChunks(ServerLevel level, Set<ChunkPos> affectedChunks) {
        for (ChunkPos chunkPos : affectedChunks) {
            LevelChunk chunk = level.getChunkSource().getChunkNow(chunkPos.x, chunkPos.z);
            if (chunk == null) {
                continue;
            }
            Heightmap.primeHeightmaps(chunk, ALL_HEIGHTMAPS);
            chunk.setUnsaved(true);

            ClientboundLevelChunkWithLightPacket packet = new ClientboundLevelChunkWithLightPacket(
                    chunk,
                    level.getLightEngine(),
                    null,
                    null
            );
            for (ServerPlayer trackingPlayer : level.getChunkSource().chunkMap.getPlayers(chunkPos, false)) {
                trackingPlayer.connection.send(packet);
            }
        }
    }

    private static class DimensionSnapshot {
        final LongArrayList positions = new LongArrayList(65536);
        final List<BlockState> states = new ArrayList<>(65536);
        final Long2ObjectOpenHashMap<CompoundTag> blockEntityTags = new Long2ObjectOpenHashMap<>();
        final Set<ChunkPos> affectedChunks = new HashSet<>();
    }
}
