package com.radix0x0.battleship;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Random;
import java.util.Scanner;

/**
 * Pure-Java unit tests for BattleShipGame v2.
 * Run with assertions enabled: {@code java -ea -cp out com.radix0x0.battleship.GameEngineTest}
 */
public class GameEngineTest {

    private static int testsPassed = 0;

    public static void main(String[] args) {
        testShipHitAndSunkTracking();
        testBoardRandomFleetPlacementNonOverlapping();
        testBoardShotResultsAndRadarRendering();
        testBoardOutOfBoundsThrows();
        testGameEngineWinAndAccuracy();
        testGameEngineLossWhenTorpedoesExhausted();
        testGameEngineAlreadyFiredDoesNotConsumeTorpedo();
        testConsoleUiHandlesInvalidInputAndMenuFlow();

        System.out.printf("All %d BattleShipGame v2 tests passed!%n", testsPassed);
    }

    private static void testShipHitAndSunkTracking() {
        Ship ship = new Ship("Vulcan Scout", 2, List.of(
                new Ship.Coordinate(1, 1),
                new Ship.Coordinate(1, 2)
        ));

        assertFalse(ship.isSunk(), "New ship should not be sunk");
        assertEquals(0, ship.getHits(), "New ship should have 0 hits");

        assertTrue(ship.recordHit(new Ship.Coordinate(1, 1)), "First hit should register");
        assertFalse(ship.recordHit(new Ship.Coordinate(1, 1)), "Duplicate hit on same cell should return false");
        assertEquals(1, ship.getHits(), "Duplicate hit must not increment hit count");
        assertFalse(ship.isSunk(), "Ship of size 2 should not be sunk after 1 hit");

        assertTrue(ship.recordHit(new Ship.Coordinate(1, 2)), "Second cell hit should register");
        assertTrue(ship.isSunk(), "Ship should be sunk after all cells hit");
        assertEquals(2, ship.getHits(), "Ship should have 2 hits");

        testsPassed++;
    }

    private static void testBoardRandomFleetPlacementNonOverlapping() {
        for (GameEngine.Difficulty difficulty : GameEngine.Difficulty.values()) {
            Board board = new Board(difficulty.getGridSize(), new Random(42));
            board.placeDefaultFleet();

            assertEquals(3, board.getFleet().size(), "Default Vulcan fleet should have 3 ships");
            int occupiedCells = 0;
            for (int r = 0; r < board.getSize(); r++) {
                for (int c = 0; c < board.getSize(); c++) {
                    if (board.getShipAt(r, c).isPresent()) {
                        occupiedCells++;
                    }
                }
            }
            assertEquals(9, occupiedCells, "2 + 3 + 4 = 9 unique cells should be occupied");
        }
        testsPassed++;
    }

    private static void testBoardShotResultsAndRadarRendering() {
        Board board = new Board(6);
        assertTrue(board.placeShip("Vulcan Scout", 2, 0, 0, true), "Ship placement should succeed");
        assertFalse(board.placeShip("Overlap", 2, 0, 1, false), "Overlapping placement should fail");

        assertEquals(Board.ShotResult.MISS, board.fire(5, 5), "Empty cell should be MISS");
        assertEquals(Board.ShotResult.ALREADY_FIRED, board.fire(5, 5), "Re-firing miss should be ALREADY_FIRED");
        assertEquals(Board.ShotResult.HIT, board.fire(0, 0), "First ship cell should be HIT");
        assertEquals(Board.ShotResult.ALREADY_FIRED, board.fire(0, 0), "Re-firing hit should be ALREADY_FIRED");
        assertEquals(Board.ShotResult.SUNK, board.fire(0, 1), "Final ship cell should be SUNK");

        String hiddenRadar = board.renderRadar(false);
        assertTrue(hiddenRadar.contains("~"), "Radar should show fog (~)");
        assertTrue(hiddenRadar.contains("O"), "Radar should show miss (O)");
        assertTrue(hiddenRadar.contains("X"), "Radar should show hit (X)");

        Board revealBoard = new Board(6);
        revealBoard.placeShip("Vulcan Scout", 2, 2, 2, true);
        String revealedRadar = revealBoard.renderRadar(true);
        assertTrue(revealedRadar.contains("V"), "Revealed radar should show unhit ship (V)");

        testsPassed++;
    }

    private static void testBoardOutOfBoundsThrows() {
        Board board = new Board(6);
        boolean threw = false;
        try {
            board.fire(-1, 0);
        } catch (IllegalArgumentException expected) {
            threw = true;
        }
        assertTrue(threw, "Negative row should throw IllegalArgumentException");

        threw = false;
        try {
            board.fire(0, 6);
        } catch (IllegalArgumentException expected) {
            threw = true;
        }
        assertTrue(threw, "Column >= size should throw IllegalArgumentException");

        testsPassed++;
    }

    private static void testGameEngineWinAndAccuracy() {
        Board board = new Board(6);
        board.placeShip("Vulcan Scout", 2, 0, 0, true);
        GameEngine engine = new GameEngine(GameEngine.Difficulty.CADET, board);

        GameEngine.TurnResult miss = engine.fireTorpedo(4, 4);
        assertEquals(Board.ShotResult.MISS, miss.shotResult(), "Should be miss");
        assertEquals(17, miss.torpedoesRemaining(), "Torpedoes should decrement");
        assertEquals(GameEngine.GameStatus.IN_PROGRESS, miss.gameStatus(), "Game should continue");

        GameEngine.TurnResult hit = engine.fireTorpedo(0, 0);
        assertEquals(Board.ShotResult.HIT, hit.shotResult(), "Should be hit");
        assertEquals(GameEngine.GameStatus.IN_PROGRESS, hit.gameStatus(), "Game should continue");

        GameEngine.TurnResult sunk = engine.fireTorpedo(0, 1);
        assertEquals(Board.ShotResult.SUNK, sunk.shotResult(), "Should sink ship");
        assertEquals(GameEngine.GameStatus.WON, sunk.gameStatus(), "All ships sunk should win");
        assertTrue(engine.isGameOver(), "Game should be over");
        assertEquals(3, engine.getShotsFired(), "3 shots should be recorded");
        assertEquals(2, engine.getHits(), "2 hits should be recorded");
        assertTrue(Math.abs(engine.getAccuracyPercentage() - 66.6666667) < 0.01, "Accuracy should be ~66.7%");

        boolean threwAfterWin = false;
        try {
            engine.fireTorpedo(1, 1);
        } catch (IllegalStateException expected) {
            threwAfterWin = true;
        }
        assertTrue(threwAfterWin, "Firing after game over should throw IllegalStateException");

        testsPassed++;
    }

    private static void testGameEngineLossWhenTorpedoesExhausted() {
        Board board = new Board(6);
        board.placeShip("Vulcan Scout", 2, 0, 0, true);
        GameEngine engine = new GameEngine(GameEngine.Difficulty.CADET, board);

        int fired = 0;
        for (int r = 1; r < 6 && !engine.isGameOver(); r++) {
            for (int c = 0; c < 6 && !engine.isGameOver(); c++) {
                engine.fireTorpedo(r, c);
                fired++;
            }
        }

        assertEquals(18, fired, "Cadet mode should allow exactly 18 torpedoes");
        assertEquals(0, engine.getTorpedoesRemaining(), "0 torpedoes should remain");
        assertEquals(GameEngine.GameStatus.LOST, engine.getStatus(), "Game should be LOST");

        testsPassed++;
    }

    private static void testGameEngineAlreadyFiredDoesNotConsumeTorpedo() {
        Board board = new Board(6);
        board.placeShip("Vulcan Scout", 2, 0, 0, true);
        GameEngine engine = new GameEngine(GameEngine.Difficulty.CADET, board);

        engine.fireTorpedo(3, 3);
        assertEquals(17, engine.getTorpedoesRemaining(), "First shot should consume 1 torpedo");

        GameEngine.TurnResult repeat = engine.fireTorpedo(3, 3);
        assertEquals(Board.ShotResult.ALREADY_FIRED, repeat.shotResult(), "Repeat shot should be ALREADY_FIRED");
        assertEquals(17, engine.getTorpedoesRemaining(), "Repeat shot must NOT consume a torpedo");
        assertEquals(1, engine.getShotsFired(), "Repeat shot must NOT increment shotsFired");

        testsPassed++;
    }

    private static void testConsoleUiHandlesInvalidInputAndMenuFlow() {
        String simulatedInput = String.join("\n",
                "abc",   // invalid menu input
                "9",     // out-of-bounds menu input
                "2",     // Rules
                "3",     // Difficulty
                "xyz",   // invalid difficulty
                "2",     // Commander
                "4"      // Quit
        ) + "\n";

        ByteArrayOutputStream outputBuffer = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(outputBuffer, true, StandardCharsets.UTF_8);
        try (Scanner scanner = new Scanner(simulatedInput)) {
            ConsoleUI ui = new ConsoleUI(scanner, out);
            ui.run();
        }

        String output = outputBuffer.toString(StandardCharsets.UTF_8);
        assertTrue(output.contains("MISSION BRIEFING & RULES"), "Rules should be printed");
        assertTrue(output.contains("Difficulty set to Commander"), "Difficulty should switch to Commander");
        assertTrue(output.contains("Live long and prosper"), "Clean exit message should be printed");

        testsPassed++;
    }

    private static void assertTrue(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static void assertFalse(boolean condition, String message) {
        if (condition) {
            throw new AssertionError(message);
        }
    }

    private static void assertEquals(int expected, int actual, String message) {
        if (expected != actual) {
            throw new AssertionError(message + " (expected=" + expected + ", actual=" + actual + ")");
        }
    }

    private static void assertEquals(Object expected, Object actual, String message) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(message + " (expected=" + expected + ", actual=" + actual + ")");
        }
    }
}
