package com.radix0x0.battleship;

import java.io.PrintStream;
import java.util.Scanner;

/**
 * Interactive command-line interface for USS Enterprise vs. Vulcan Fleet (Star Trek 2009).
 */
public class ConsoleUI {

    private final Scanner scanner;
    private final PrintStream out;
    private GameEngine.Difficulty currentDifficulty;

    public ConsoleUI(Scanner scanner, PrintStream out) {
        this.scanner = scanner;
        this.out = out;
        this.currentDifficulty = GameEngine.Difficulty.CADET;
    }

    /**
     * Runs the main interactive CLI menu loop.
     */
    public void run() {
        printBanner();
        boolean running = true;
        while (running) {
            printMainMenu();
            Integer choice = readIntInRange("Select command (1-4): ", 1, 4);
            if (choice == null) {
                break;
            }
            switch (choice) {
                case 1 -> playWithReplayLoop();
                case 2 -> printRules();
                case 3 -> selectDifficulty();
                case 4 -> {
                    out.println("USS Enterprise signing off. Live long and prosper.");
                    running = false;
                }
                default -> out.println("Invalid command.");
            }
        }
    }

    private void playWithReplayLoop() {
        boolean playAgain = true;
        while (playAgain) {
            playSingleMatch();
            playAgain = askYesNo("Engage another Vulcan fleet? (y/n): ");
        }
    }

    private void playSingleMatch() {
        GameEngine engine = new GameEngine(currentDifficulty);
        int gridSize = currentDifficulty.getGridSize();

        out.println();
        out.printf("=== MISSION START: %s (%dx%d Saturn Nebula Sector) ===%n",
                currentDifficulty.getLabel(), gridSize, gridSize);
        out.println("USS Enterprise (NCC-1701) hidden in Saturn dust. Eliminate the Vulcan fleet!");

        while (!engine.isGameOver()) {
            out.println();
            out.println(engine.getBoard().renderRadar(false));
            out.printf("Torpedoes: %d | Vulcan Ships Remaining: %d | Accuracy: %.1f%%%n",
                    engine.getTorpedoesRemaining(),
                    engine.getBoard().getRemainingShipsCount(),
                    engine.getAccuracyPercentage());

            int[] coords = readCoordinates(gridSize);
            if (coords == null) {
                out.println("Input stream closed. Aborting mission.");
                return;
            }

            GameEngine.TurnResult turn = engine.fireTorpedo(coords[0], coords[1]);
            announceTurnResult(turn);
        }

        printMissionSummary(engine);
    }

    private void announceTurnResult(GameEngine.TurnResult turn) {
        switch (turn.shotResult()) {
            case HIT -> out.printf(">> DIRECT HIT on %s!%n",
                    turn.affectedShip() != null ? turn.affectedShip().getName() : "Vulcan vessel");
            case SUNK -> out.printf(">> TARGET DESTROYED! %s has been neutralized!%n",
                    turn.affectedShip() != null ? turn.affectedShip().getName() : "Vulcan vessel");
            case MISS -> out.println(">> TORPEDO MISSED. Only Saturn dust at those coordinates.");
            case ALREADY_FIRED -> out.println(">> Sector already scanned. Choose fresh coordinates (no torpedo spent).");
        }
    }

    private void printMissionSummary(GameEngine engine) {
        out.println();
        out.println("=== FINAL TACTICAL RADAR ===");
        out.println(engine.getBoard().renderRadar(true));
        if (engine.getStatus() == GameEngine.GameStatus.WON) {
            out.println("VICTORY! The Vulcan fleet is neutralized. Humanity is saved!");
        } else {
            out.println("DEFEAT! Out of photon torpedoes. The Vulcan fleet detected the Enterprise.");
        }
        out.printf("Shots Fired: %d | Hits: %d | Accuracy: %.1f%% | Torpedoes Left: %d%n",
                engine.getShotsFired(),
                engine.getHits(),
                engine.getAccuracyPercentage(),
                engine.getTorpedoesRemaining());
        out.println();
    }

    private void printBanner() {
        out.println("==================================================================");
        out.println("       BATTLESHIP v2 :: USS ENTERPRISE vs. VULCAN FLEET");
        out.println("          Inspired by Star Trek (2009) - Saturn Nebula");
        out.println("==================================================================");
    }

    private void printMainMenu() {
        out.println();
        out.printf("--- MAIN BRIDGE MENU [Difficulty: %s (%dx%d, %d torpedoes)] ---%n",
                currentDifficulty.getLabel(),
                currentDifficulty.getGridSize(),
                currentDifficulty.getGridSize(),
                currentDifficulty.getTorpedoBudget());
        out.println("1. New Game");
        out.println("2. Rules & Tactical Legend");
        out.println("3. Difficulty");
        out.println("4. Quit");
    }

    private void printRules() {
        out.println();
        out.println("=== MISSION BRIEFING & RULES ===");
        out.println("1. Your ship is the USS Enterprise (NCC-1701), concealed in Saturn's dust.");
        out.println("2. Three Vulcan vessels lurk in the sector: Scout (2), Cruiser (3), Warbird (4).");
        out.println("3. Fire photon torpedoes by entering row and column coordinates (0-indexed).");
        out.println("4. Sink all Vulcan ships before your torpedo budget runs out.");
        out.println("5. Re-targeting an already-fired sector does not waste a torpedo.");
        out.println("Radar Legend: [~] Fog  [O] Miss  [X] Hit  [V] Revealed Vulcan Ship (end of game)");
    }

    private void selectDifficulty() {
        out.println();
        out.println("=== SELECT DIFFICULTY ===");
        GameEngine.Difficulty[] levels = GameEngine.Difficulty.values();
        for (int i = 0; i < levels.length; i++) {
            GameEngine.Difficulty d = levels[i];
            out.printf("%d. %s (%dx%d grid, %d torpedoes)%n",
                    i + 1, d.getLabel(), d.getGridSize(), d.getGridSize(), d.getTorpedoBudget());
        }
        Integer choice = readIntInRange("Select difficulty (1-" + levels.length + "): ", 1, levels.length);
        if (choice != null) {
            currentDifficulty = levels[choice - 1];
            out.printf("Difficulty set to %s.%n", currentDifficulty.getLabel());
        }
    }

    private int[] readCoordinates(int gridSize) {
        int maxCoord = gridSize - 1;
        while (true) {
            out.printf("Enter target coordinates [row col] (0-%d): ", maxCoord);
            if (!scanner.hasNextLine()) {
                return null;
            }
            String line = scanner.nextLine().trim();
            if (line.isEmpty()) {
                out.println("Empty input. Enter two numbers separated by space, e.g. '2 3'.");
                continue;
            }

            String[] tokens = line.split("\\s+");
            if (tokens.length == 2) {
                Integer row = parseCoord(tokens[0], maxCoord);
                Integer col = parseCoord(tokens[1], maxCoord);
                if (row != null && col != null) {
                    return new int[]{row, col};
                }
                out.printf("Invalid coordinates. Both row and col must be integers between 0 and %d.%n", maxCoord);
                continue;
            }

            if (tokens.length == 1) {
                Integer row = parseCoord(tokens[0], maxCoord);
                if (row == null) {
                    out.printf("Invalid row. Enter an integer between 0 and %d.%n", maxCoord);
                    continue;
                }
                Integer col = readIntInRange(
                        String.format("Enter column (0-%d): ", maxCoord), 0, maxCoord);
                if (col == null) {
                    return null;
                }
                return new int[]{row, col};
            }

            out.printf("Please enter at most two numbers (row and col between 0 and %d).%n", maxCoord);
        }
    }

    private Integer parseCoord(String token, int maxCoord) {
        try {
            int val = Integer.parseInt(token);
            return (val >= 0 && val <= maxCoord) ? val : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Integer readIntInRange(String prompt, int min, int max) {
        while (true) {
            out.print(prompt);
            if (!scanner.hasNextLine()) {
                return null;
            }
            String line = scanner.nextLine().trim();
            try {
                int value = Integer.parseInt(line);
                if (value >= min && value <= max) {
                    return value;
                }
                out.printf("Please enter a number between %d and %d.%n", min, max);
            } catch (NumberFormatException e) {
                out.printf("Invalid input '%s'. Please enter a whole number (%d-%d).%n", line, min, max);
            }
        }
    }

    private boolean askYesNo(String prompt) {
        while (true) {
            out.print(prompt);
            if (!scanner.hasNextLine()) {
                return false;
            }
            String line = scanner.nextLine().trim().toLowerCase();
            if (line.equals("y") || line.equals("yes")) {
                return true;
            }
            if (line.equals("n") || line.equals("no")) {
                return false;
            }
            out.println("Please enter 'y' or 'n'.");
        }
    }
}
