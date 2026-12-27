package com.lettersurvival.game;

public enum GamePhase {
    IDLE(0),
    WAITING(1),
    SPINNING(2),
    REVEAL_PAUSE(3),
    SEARCHING(4),
    VANISHED(5);

    private final int id;

    GamePhase(int id) {
        this.id = id;
    }

    public int getId() {
        return id;
    }

    public static GamePhase byId(int id) {
        for (GamePhase phase : values()) {
            if (phase.id == id) {
                return phase;
            }
        }
        return IDLE;
    }
}
