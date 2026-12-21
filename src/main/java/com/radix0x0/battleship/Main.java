package com.radix0x0.battleship;

import java.util.Scanner;

/**
 * Entry point for BattleShipGame v2.
 */
public class Main {

    public static void main(String[] args) {
        try (Scanner scanner = new Scanner(System.in)) {
            ConsoleUI ui = new ConsoleUI(scanner, System.out);
            ui.run();
        }
    }
}
