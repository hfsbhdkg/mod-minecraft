package com.lettersurvival.game;

import com.lettersurvival.network.GameStatePacket;
import com.lettersurvival.network.ModNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

public class GameManager {
    private static final GameManager INSTANCE = new GameManager();

    // Timing constants (20 ticks = 1 second)
    // Full loop = 60 seconds (1200 ticks):
    // 3s spin + 1s reveal pause + 10s search + 10s vanished + 36s waiting = 60s exact cycle!
    public static final int SPIN_TICKS = 60;          // 3 seconds roulette animation
    public static final int REVEAL_PAUSE_TICKS = 20;  // 1 second pause before moving up
    public static final int SEARCH_TICKS = 200;       // 10 seconds to find a matching block
    public static final int VANISH_TICKS = 200;       // 10 seconds blocks stay vanished
    public static final int WAIT_TICKS = 720;         // 36 seconds wait -> next letter spawns every 60s

    private static final String DEFAULT_EN_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";

    private final WorldVanishManager vanishManager = new WorldVanishManager();
    private final Random random = new Random();

    private boolean running = false;
    private GamePhase phase = GamePhase.IDLE;
    private int phaseTicksRemaining = 0;
    private int phaseTotalTicks = 0;
    private char targetLetter = 'A';
    private long roundId = 0;

    // Localized block first-letter map synced from client language (falls back to English server-side)
    private final Map<ResourceLocation, Character> localizedBlockLetters = new HashMap<>();
    private String activeAlphabet = DEFAULT_EN_ALPHABET;
    private boolean hasClientLanguageSync = false;

    private GameManager() {
    }

    public static GameManager getInstance() {
        return INSTANCE;
    }

    public void updateLocalizedLetters(Map<ResourceLocation, Character> blockLetters, String alphabet) {
        if (blockLetters == null || blockLetters.isEmpty()) {
            return;
        }
        this.localizedBlockLetters.clear();
        this.localizedBlockLetters.putAll(blockLetters);
        if (alphabet != null && !alphabet.isEmpty()) {
            this.activeAlphabet = alphabet;
        }
        this.hasClientLanguageSync = true;
    }

    public boolean startGame(MinecraftServer server) {
        if (running) {
            return false;
        }
        if (!hasClientLanguageSync) {
            buildFallbackEnglishMap();
        }
        running = true;
        beginNewRound(server);
        return true;
    }

    public boolean endGame(MinecraftServer server) {
        if (!running) {
            return false;
        }
        running = false;
        if (vanishManager.hasActiveSnapshots()) {
            vanishManager.restoreAllBlocks(server, true);
        }
        phase = GamePhase.IDLE;
        phaseTicksRemaining = 0;
        phaseTotalTicks = 0;
        broadcastState();
        return true;
    }

    public void onServerStopping(MinecraftServer server) {
        if (vanishManager.hasActiveSnapshots()) {
            vanishManager.restoreAllBlocks(server, false);
        }
        running = false;
        phase = GamePhase.IDLE;
        phaseTicksRemaining = 0;
        phaseTotalTicks = 0;
    }

    public void onServerTick(MinecraftServer server) {
        if (!running) {
            return;
        }

        if (phaseTicksRemaining > 0) {
            phaseTicksRemaining--;
        }

        // Periodic sync every 10 ticks to keep clients accurately aligned
        if (phaseTicksRemaining > 0 && phaseTicksRemaining % 10 == 0) {
            broadcastState();
        }

        if (phaseTicksRemaining <= 0) {
            advancePhase(server);
        }
    }

    private void advancePhase(MinecraftServer server) {
        switch (phase) {
            case WAITING -> beginNewRound(server);
            case SPINNING -> {
                phase = GamePhase.REVEAL_PAUSE;
                phaseTotalTicks = REVEAL_PAUSE_TICKS;
                phaseTicksRemaining = REVEAL_PAUSE_TICKS;
                broadcastState();
            }
            case REVEAL_PAUSE -> {
                phase = GamePhase.SEARCHING;
                phaseTotalTicks = SEARCH_TICKS;
                phaseTicksRemaining = SEARCH_TICKS;
                broadcastState();
            }
            case SEARCHING -> {
                phase = GamePhase.VANISHED;
                phaseTotalTicks = VANISH_TICKS;
                phaseTicksRemaining = VANISH_TICKS;
                char currentTarget = this.targetLetter;
                vanishManager.vanishBlocksAroundPlayers(server, block -> doesBlockMatchLetter(block, currentTarget));
                broadcastState();
            }
            case VANISHED -> {
                vanishManager.restoreAllBlocks(server, true);
                phase = GamePhase.WAITING;
                phaseTotalTicks = WAIT_TICKS;
                phaseTicksRemaining = WAIT_TICKS;
                broadcastState();
            }
            case IDLE -> {
                running = false;
                broadcastState();
            }
        }
    }

    private void beginNewRound(MinecraftServer server) {
        roundId++;
        targetLetter = chooseFairLetterNearPlayers(server);
        phase = GamePhase.SPINNING;
        phaseTotalTicks = SPIN_TICKS;
        phaseTicksRemaining = SPIN_TICKS;
        broadcastState();
    }

    public void syncStateToPlayer(ServerPlayer player) {
        ModNetwork.sendToPlayer(player, createStatePacket());
    }

    private void broadcastState() {
        ModNetwork.sendToAll(createStatePacket());
    }

    private GameStatePacket createStatePacket() {
        return new GameStatePacket(
                phase,
                targetLetter,
                phaseTicksRemaining,
                phaseTotalTicks,
                activeAlphabet,
                roundId
        );
    }

    private char chooseFairLetterNearPlayers(MinecraftServer server) {
        Set<Character> nearbyLetters = new HashSet<>();

        // Sample blocks within ~32 blocks around alive players so the chosen letter is always winnable
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!player.isAlive() || player.isSpectator()) {
                continue;
            }
            ServerLevel level = player.serverLevel();
            BlockPos center = player.blockPosition();
            int radius = 32;
            int minX = center.getX() - radius;
            int maxX = center.getX() + radius;
            int minY = Math.max(level.getMinBuildHeight(), center.getY() - 16);
            int maxY = Math.min(level.getMaxBuildHeight() - 1, center.getY() + 16);
            int minZ = center.getZ() - radius;
            int maxZ = center.getZ() + radius;

            int minSection = level.getMinSection();

            for (int cx = minX >> 4; cx <= maxX >> 4; cx++) {
                for (int cz = minZ >> 4; cz <= maxZ >> 4; cz++) {
                    LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                    if (chunk == null) {
                        continue;
                    }
                    LevelChunkSection[] sections = chunk.getSections();
                    int startSec = Math.max(0, (minY >> 4) - minSection);
                    int endSec = Math.min(sections.length - 1, (maxY >> 4) - minSection);

                    for (int secIdx = startSec; secIdx <= endSec; secIdx++) {
                        LevelChunkSection section = sections[secIdx];
                        if (section == null || section.hasOnlyAir()) {
                            continue;
                        }
                        // Stride by 2 for ultra-fast sampling
                        for (int ly = 0; ly < 16; ly += 2) {
                            for (int lz = 0; lz < 16; lz += 2) {
                                for (int lx = 0; lx < 16; lx += 2) {
                                    BlockState state = section.getBlockState(lx, ly, lz);
                                    if (state.isAir()) {
                                        continue;
                                    }
                                    // Prefer blocks players can stand on or hold onto
                                    if (!state.getCollisionShape(level, BlockPos.ZERO).isEmpty() || !state.getFluidState().isEmpty()) {
                                        char first = getFirstLetterOfBlock(state.getBlock());
                                        if (first != 0) {
                                            nearbyLetters.add(first);
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (!nearbyLetters.isEmpty()) {
            List<Character> pool = new ArrayList<>(nearbyLetters);
            return pool.get(random.nextInt(pool.size()));
        }

        // Fallback: pick from all letters that exist on registered blocks
        Set<Character> allKnownLetters = new HashSet<>(localizedBlockLetters.values());
        if (!allKnownLetters.isEmpty()) {
            List<Character> pool = new ArrayList<>(allKnownLetters);
            return pool.get(random.nextInt(pool.size()));
        }

        return activeAlphabet.charAt(random.nextInt(activeAlphabet.length()));
    }

    public boolean doesBlockMatchLetter(Block block, char letter) {
        char blockLetter = getFirstLetterOfBlock(block);
        return blockLetter != 0 && blockLetter == normalizeLetter(letter);
    }

    public char getFirstLetterOfBlock(Block block) {
        ResourceLocation key = BuiltInRegistries.BLOCK.getKey(block);
        Character synced = localizedBlockLetters.get(key);
        if (synced != null) {
            return synced;
        }
        String name = Language.getInstance().getOrDefault(block.getDescriptionId());
        return extractFirstLetter(name);
    }

    private void buildFallbackEnglishMap() {
        localizedBlockLetters.clear();
        Language lang = Language.getInstance();
        for (Block block : BuiltInRegistries.BLOCK) {
            ResourceLocation key = BuiltInRegistries.BLOCK.getKey(block);
            String name = lang.getOrDefault(block.getDescriptionId());
            char first = extractFirstLetter(name);
            if (first != 0) {
                localizedBlockLetters.put(key, first);
            }
        }
        activeAlphabet = DEFAULT_EN_ALPHABET;
    }

    public static char extractFirstLetter(String text) {
        if (text == null || text.isEmpty()) {
            return 0;
        }
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isLetter(c)) {
                return normalizeLetter(c);
            }
        }
        return 0;
    }

    public static char normalizeLetter(char c) {
        char upper = Character.toUpperCase(c);
        if (upper == 'Ё') {
            return 'Е';
        }
        return upper;
    }
}
