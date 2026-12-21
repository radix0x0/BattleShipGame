package com.radix0x0.battleship;

import java.util.Scanner;

/**
 * Entry point for BattleShipGame v2.
 */
public class Main {

    public static final String VERSION = "2.0.0";

    public static void main(String[] args) {
        if (args.length > 0) {
            if ("--version".equals(args[0]) || "-v".equals(args[0])) {
                System.out.println("BattleShipGame v" + VERSION);
                return;
            }
            if ("--classic".equals(args[0]) || "-c".equals(args[0])) {
                runClassic();
                return;
            }
            if ("--live".equals(args[0]) || "-l".equals(args[0])) {
                new LiveGame(System.in, System.out).run();
                return;
            }
        }
        if (System.console() != null) {
            new LiveGame(System.in, System.out).run();
        } else {
            runClassic();
        }
    }

    private static void runClassic() {
        try (Scanner scanner = new Scanner(System.in)) {
            ConsoleUI ui = new ConsoleUI(scanner, System.out);
            ui.run();
        }
    }
}
