package com.lettersurvival.client;

import com.lettersurvival.game.GamePhase;
import com.lettersurvival.network.GameStatePacket;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

public class ClientGameState {
    private static GamePhase phase = GamePhase.IDLE;
    private static char targetLetter = 'А';
    private static int phaseTicksRemaining = 0;
    private static int phaseTotalTicks = 0;
    private static String alphabet = "АБВГДЕЖЗИЙКЛМНОПРСТУФХЦЧШЩЭЮЯ";
    private static long roundId = 0;

    // Client-side smooth animation timestamps (ms)
    private static long phaseStartMillis = 0;
    private static long lastSyncMillis = 0;
    private static int lastSpinStepIndex = -1;
    private static int lastCountdownSecond = -1;

    public static void handlePacket(GameStatePacket msg) {
        GamePhase previousPhase = phase;
        long previousRound = roundId;

        phase = msg.phase;
        targetLetter = msg.targetLetter;
        phaseTicksRemaining = msg.phaseTicksRemaining;
        phaseTotalTicks = msg.phaseTotalTicks;
        if (msg.alphabet != null && !msg.alphabet.isEmpty()) {
            alphabet = msg.alphabet;
        }
        roundId = msg.roundId;

        long now = Util.getMillis();
        lastSyncMillis = now;

        boolean phaseChanged = (previousPhase != phase) || (previousRound != roundId);
        if (phaseChanged) {
            long elapsedTicks = Math.max(0, phaseTotalTicks - phaseTicksRemaining);
            phaseStartMillis = now - (elapsedTicks * 50L);
            lastSpinStepIndex = -1;
            lastCountdownSecond = -1;

            // Play phase transition sounds
            switch (phase) {
                case REVEAL_PAUSE -> playSound(SoundEvents.PLAYER_LEVELUP, 1.3F, 0.7F);
                case SEARCHING -> playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.1F, 0.65F);
                case VANISHED -> playSound(SoundEvents.ENDERMAN_TELEPORT, 0.65F, 0.9F);
                case WAITING -> {
                    if (previousPhase == GamePhase.VANISHED) {
                        playSound(SoundEvents.BEACON_ACTIVATE, 1.15F, 0.75F);
                    }
                }
                default -> {}
            }
        }
    }

    public static void reset() {
        phase = GamePhase.IDLE;
        phaseTicksRemaining = 0;
        phaseTotalTicks = 0;
        lastSpinStepIndex = -1;
        lastCountdownSecond = -1;
    }

    public static void onClientTick() {
        if (phase == GamePhase.IDLE) {
            return;
        }
        if (phaseTicksRemaining > 0) {
            phaseTicksRemaining--;
        }

        // Urgent countdown ticks for last 3 seconds of SEARCHING
        if (phase == GamePhase.SEARCHING) {
            int sec = (int) Math.ceil(phaseTicksRemaining / 20.0);
            if (sec >= 1 && sec <= 3 && sec != lastCountdownSecond) {
                lastCountdownSecond = sec;
                playSound(SoundEvents.NOTE_BLOCK_PLING.value(), 0.9F + (3 - sec) * 0.25F, 0.7F);
            }
        }
    }

    public static void notifySpinStep(int stepIndex) {
        if (stepIndex != lastSpinStepIndex) {
            lastSpinStepIndex = stepIndex;
            playSound(SoundEvents.WOODEN_BUTTON_CLICK_ON, 1.35F, 0.45F);
        }
    }

    private static void playSound(SoundEvent sound, float pitch, float volume) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
        }
    }

    public static GamePhase getPhase() {
        return phase;
    }

    public static char getTargetLetter() {
        return targetLetter;
    }

    public static String getAlphabet() {
        return alphabet;
    }

    public static long getRoundId() {
        return roundId;
    }

    public static float getPhaseElapsedMillis() {
        return (float) Math.max(0, Util.getMillis() - phaseStartMillis);
    }

    public static float getPhaseDurationMillis() {
        return Math.max(1.0F, phaseTotalTicks * 50.0F);
    }

    public static float getPhaseProgress() {
        return Math.min(1.0F, Math.max(0.0F, getPhaseElapsedMillis() / getPhaseDurationMillis()));
    }

    public static float getRemainingSeconds() {
        long msSinceSync = Math.max(0, Util.getMillis() - lastSyncMillis);
        float remainingMs = Math.max(0.0F, phaseTicksRemaining * 50.0F - (msSinceSync % 50L));
        return remainingMs / 1000.0F;
    }
}
