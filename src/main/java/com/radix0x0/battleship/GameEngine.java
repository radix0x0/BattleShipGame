package com.radix0x0.battleship;

import java.util.Objects;

/**
 * Coordinates game state, difficulty presets, torpedo budgets, win/loss detection,
 * and tactical accuracy statistics for BattleShipGame v2.
 */
public class GameEngine {

    public enum Difficulty {
        CADET("Cadet", 6, 18),
        COMMANDER("Commander", 8, 24),
        ADMIRAL("Admiral", 10, 30);

        private final String label;
        private final int gridSize;
        private final int torpedoBudget;

        Difficulty(String label, int gridSize, int torpedoBudget) {
            this.label = label;
            this.gridSize = gridSize;
            this.torpedoBudget = torpedoBudget;
        }

        public String getLabel() {
            return label;
        }

        public int getGridSize() {
            return gridSize;
        }

        public int getTorpedoBudget() {
            return torpedoBudget;
        }
    }

    public enum GameStatus {
        IN_PROGRESS,
        WON,
        LOST
    }

    public record TurnResult(
            Board.ShotResult shotResult,
            Ship affectedShip,
            int torpedoesRemaining,
            GameStatus gameStatus
    ) {
    }

    private final Difficulty difficulty;
    private final Board board;
    private int torpedoesRemaining;
    private int shotsFired;
    private int hits;
    private GameStatus status;

    /**
     * Starts a new game with the given difficulty and a randomly placed Vulcan fleet.
     */
    public GameEngine(Difficulty difficulty) {
        this(difficulty, createDefaultBoard(difficulty));
    }

    /**
     * Starts a new game with an explicit board (useful for deterministic testing).
     */
    public GameEngine(Difficulty difficulty, Board board) {
        this.difficulty = Objects.requireNonNull(difficulty, "Difficulty must not be null");
        this.board = Objects.requireNonNull(board, "Board must not be null");
        if (board.getSize() != difficulty.getGridSize()) {
            throw new IllegalArgumentException("Board size must match difficulty grid size");
        }
        this.torpedoesRemaining = difficulty.getTorpedoBudget();
        this.shotsFired = 0;
        this.hits = 0;
        this.status = GameStatus.IN_PROGRESS;
    }

    private static Board createDefaultBoard(Difficulty difficulty) {
        Board board = new Board(difficulty.getGridSize());
        board.placeDefaultFleet();
        return board;
    }

    /**
     * Fires a photon torpedo at the given coordinates and updates game state.
     * Re-targeting an already-fired cell does not consume a torpedo.
     */
    public TurnResult fireTorpedo(int row, int col) {
        if (status != GameStatus.IN_PROGRESS) {
            throw new IllegalStateException("Cannot fire torpedo after mission has ended");
        }

        Board.ShotResult shotResult = board.fire(row, col);
        if (shotResult == Board.ShotResult.ALREADY_FIRED) {
            return new TurnResult(shotResult, null, torpedoesRemaining, status);
        }

        shotsFired++;
        torpedoesRemaining--;
        if (shotResult == Board.ShotResult.HIT || shotResult == Board.ShotResult.SUNK) {
            hits++;
        }

        if (board.allShipsSunk()) {
            status = GameStatus.WON;
        } else if (torpedoesRemaining <= 0) {
            status = GameStatus.LOST;
        }

        Ship affectedShip = board.getShipAt(row, col).orElse(null);
        return new TurnResult(shotResult, affectedShip, torpedoesRemaining, status);
    }

    public Difficulty getDifficulty() {
        return difficulty;
    }

    public Board getBoard() {
        return board;
    }

    public int getTorpedoesRemaining() {
        return torpedoesRemaining;
    }

    public int getShotsFired() {
        return shotsFired;
    }

    public int getHits() {
        return hits;
    }

    public GameStatus getStatus() {
        return status;
    }

    public boolean isGameOver() {
        return status != GameStatus.IN_PROGRESS;
    }

    public double getAccuracyPercentage() {
        if (shotsFired == 0) {
            return 0.0;
        }
        return (hits * 100.0) / shotsFired;
    }
}
