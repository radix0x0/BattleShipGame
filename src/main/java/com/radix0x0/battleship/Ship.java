package com.radix0x0.battleship;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Represents a Vulcan vessel on the tactical radar grid.
 */
public class Ship {

    /**
     * Immutable 0-indexed grid coordinate.
     */
    public record Coordinate(int row, int col) {
    }

    private final String name;
    private final int size;
    private final List<Coordinate> coordinates;
    private final Set<Coordinate> hitCoordinates;

    /**
     * Creates a ship with the given name, size, and occupied coordinates.
     *
     * @param name        the vessel's class/name (e.g., "Vulcan Scout")
     * @param size        the length of the vessel in grid cells
     * @param coordinates the exact coordinates occupied by the vessel
     */
    public Ship(String name, int size, List<Coordinate> coordinates) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Ship name must not be blank");
        }
        if (size <= 0) {
            throw new IllegalArgumentException("Ship size must be positive");
        }
        Objects.requireNonNull(coordinates, "Coordinates must not be null");
        if (coordinates.size() != size) {
            throw new IllegalArgumentException("Coordinate count must match ship size");
        }
        this.name = name;
        this.size = size;
        this.coordinates = List.copyOf(coordinates);
        this.hitCoordinates = new HashSet<>();
    }

    public String getName() {
        return name;
    }

    public int getSize() {
        return size;
    }

    public int getHits() {
        return hitCoordinates.size();
    }

    public boolean isSunk() {
        return hitCoordinates.size() >= size;
    }

    public List<Coordinate> getCoordinates() {
        return Collections.unmodifiableList(coordinates);
    }

    public boolean occupies(Coordinate coordinate) {
        return coordinates.contains(coordinate);
    }

    /**
     * Records a hit on the specified coordinate if this ship occupies it.
     *
     * @param coordinate the targeted grid coordinate
     * @return {@code true} if this was a new hit on the ship, {@code false} otherwise
     */
    public boolean recordHit(Coordinate coordinate) {
        if (!occupies(coordinate)) {
            return false;
        }
        return hitCoordinates.add(coordinate);
    }
}
