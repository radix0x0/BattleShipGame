package com.radix0x0.battleship;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Random;

/**
 * Represents the Saturn Nebula tactical grid for a Vulcan fleet encounter.
 */
public class Board {

    public enum ShotResult {
        HIT,
        MISS,
        ALREADY_FIRED,
        SUNK
    }

    public enum CellState {
        FOG('~'),
        MISS('O'),
        HIT('X');

        private final char symbol;

        CellState(char symbol) {
            this.symbol = symbol;
        }

        public char getSymbol() {
            return symbol;
        }
    }

    public record ShipSpec(String name, int size) {
    }

    public static final List<ShipSpec> DEFAULT_VULCAN_FLEET = List.of(
            new ShipSpec("Vulcan Scout", 2),
            new ShipSpec("Vulcan Cruiser", 3),
            new ShipSpec("Vulcan Warbird", 4)
    );

    private static final int MAX_PLACEMENT_ATTEMPTS = 500;

    private final int size;
    private final CellState[][] radarGrid;
    private final Ship[][] shipGrid;
    private final List<Ship> fleet;
    private final Random random;

    /**
     * Creates a tactical board of the given dimension.
     *
     * @param size grid width and height (must be between 5 and 26)
     */
    public Board(int size) {
        this(size, new Random());
    }

    /**
     * Creates a tactical board with a caller-supplied {@link Random} instance.
     */
    public Board(int size, Random random) {
        if (size < 5 || size > 26) {
            throw new IllegalArgumentException("Board size must be between 5 and 26");
        }
        this.size = size;
        this.radarGrid = new CellState[size][size];
        this.shipGrid = new Ship[size][size];
        this.fleet = new ArrayList<>();
        this.random = random;
        for (int r = 0; r < size; r++) {
            for (int c = 0; c < size; c++) {
                radarGrid[r][c] = CellState.FOG;
            }
        }
    }

    public int getSize() {
        return size;
    }

    public boolean isInBounds(int row, int col) {
        return row >= 0 && row < size && col >= 0 && col < size;
    }

    public CellState getCellState(int row, int col) {
        validateBounds(row, col);
        return radarGrid[row][col];
    }

    public Optional<Ship> getShipAt(int row, int col) {
        validateBounds(row, col);
        return Optional.ofNullable(shipGrid[row][col]);
    }

    public List<Ship> getFleet() {
        return Collections.unmodifiableList(fleet);
    }

    public int getRemainingShipsCount() {
        int remaining = 0;
        for (Ship ship : fleet) {
            if (!ship.isSunk()) {
                remaining++;
            }
        }
        return remaining;
    }

    public boolean allShipsSunk() {
        return !fleet.isEmpty() && getRemainingShipsCount() == 0;
    }

    /**
     * Randomly places the default Vulcan fleet without overlap.
     */
    public void placeDefaultFleet() {
        placeFleetRandomly(DEFAULT_VULCAN_FLEET);
    }

    /**
     * Randomly places all specified ships on the board without overlap.
     */
    public void placeFleetRandomly(List<ShipSpec> specs) {
        for (ShipSpec spec : specs) {
            boolean placed = false;
            for (int attempt = 0; attempt < MAX_PLACEMENT_ATTEMPTS; attempt++) {
                boolean horizontal = random.nextBoolean();
                int row = random.nextInt(size);
                int col = random.nextInt(size);
                if (placeShip(spec.name(), spec.size(), row, col, horizontal)) {
                    placed = true;
                    break;
                }
            }
            if (!placed) {
                throw new IllegalStateException("Failed to place ship: " + spec.name());
            }
        }
    }

    /**
     * Attempts to place a ship at the given origin and orientation.
     *
     * @return {@code true} if placement succeeded, {@code false} if out of bounds or overlapping
     */
    public boolean placeShip(String name, int shipSize, int startRow, int startCol, boolean horizontal) {
        List<Ship.Coordinate> coords = new ArrayList<>(shipSize);
        for (int i = 0; i < shipSize; i++) {
            int r = horizontal ? startRow : startRow + i;
            int c = horizontal ? startCol + i : startCol;
            if (!isInBounds(r, c) || shipGrid[r][c] != null) {
                return false;
            }
            coords.add(new Ship.Coordinate(r, c));
        }

        Ship ship = new Ship(name, shipSize, coords);
        for (Ship.Coordinate coord : coords) {
            shipGrid[coord.row()][coord.col()] = ship;
        }
        fleet.add(ship);
        return true;
    }

    /**
     * Fires a photon torpedo at the specified coordinates.
     *
     * @return the {@link ShotResult} of the torpedo strike
     */
    public ShotResult fire(int row, int col) {
        validateBounds(row, col);
        if (radarGrid[row][col] != CellState.FOG) {
            return ShotResult.ALREADY_FIRED;
        }

        Ship target = shipGrid[row][col];
        if (target == null) {
            radarGrid[row][col] = CellState.MISS;
            return ShotResult.MISS;
        }

        radarGrid[row][col] = CellState.HIT;
        target.recordHit(new Ship.Coordinate(row, col));
        return target.isSunk() ? ShotResult.SUNK : ShotResult.HIT;
    }

    /**
     * Renders the tactical radar grid as an ASCII table.
     *
     * @param revealShips if {@code true}, unhit ship cells are displayed as {@code V}
     * @return formatted ASCII radar string
     */
    public String renderRadar(boolean revealShips) {
        StringBuilder sb = new StringBuilder();
        sb.append("    ");
        for (int col = 0; col < size; col++) {
            sb.append(String.format("%-3d", col));
        }
        sb.append(System.lineSeparator());

        sb.append("   +");
        sb.append("---".repeat(size));
        sb.append(System.lineSeparator());

        for (int row = 0; row < size; row++) {
            sb.append(String.format("%2d |", row));
            for (int col = 0; col < size; col++) {
                char symbol = radarGrid[row][col].getSymbol();
                if (revealShips && radarGrid[row][col] == CellState.FOG && shipGrid[row][col] != null) {
                    symbol = 'V';
                }
                sb.append(' ').append(symbol).append(' ');
            }
            sb.append(System.lineSeparator());
        }
        return sb.toString();
    }

    private void validateBounds(int row, int col) {
        if (!isInBounds(row, col)) {
            throw new IllegalArgumentException(
                    String.format("Coordinates (%d, %d) out of bounds for %dx%d grid", row, col, size, size));
        }
    }
}
