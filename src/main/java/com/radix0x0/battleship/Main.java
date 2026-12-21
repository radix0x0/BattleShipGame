package com.radix0x0.battleship;

import java.util.Scanner;

/**
 * Entry point for BattleShipGame v2.
 */
public class Main {

    public static final String VERSION = "2.0.0";

    public static void main(String[] args) {
        if (args.length > 0 && ("--version".equals(args[0]) || "-v".equals(args[0]))) {
            System.out.println("BattleShipGame v" + VERSION);
            return;
        }
        try (Scanner scanner = new Scanner(System.in)) {
            ConsoleUI ui = new ConsoleUI(scanner, System.out);
            ui.run();
        }
    }
}
