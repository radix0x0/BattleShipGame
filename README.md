<div align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="./assets/banner-dark.svg">
    <source media="(prefers-color-scheme: light)" srcset="./assets/banner-light.svg">
    <img alt="BattleShipGame v2" src="./assets/banner-dark.svg" width="100%">
  </picture>
</div>

# BattleShipGame v2 - USS Enterprise vs. Vulcan Fleet

[![Java CI](https://github.com/radix0x0/BattleShipGame/actions/workflows/ci.yml/badge.svg)](https://github.com/radix0x0/BattleShipGame/actions/workflows/ci.yml)
[![License: GPL v3](https://img.shields.io/badge/license-GPL--3.0-blue)](LICENSE)


## Live v2 Tactical Radar Preview

<p align="center">
  <img src="./assets/demo-preview.svg" alt="BattleShipGame v2 - Live v2 Tactical Radar Preview" width="100%">
</p>

## Backstory

**Inspired by [Star Trek (2009)](https://en.wikipedia.org/wiki/Star_Trek_(film)).**

<p align="center">
  <img src="Image/startrek.jpg" alt="Star Trek 2009" width="280">
</p>

> Your ship is the **USS Enterprise (NCC-1701)**, concealed in the rings of Saturn's dust.
> Ahead lies a concealed **Vulcan Fleet** - a Scout, Cruiser, and Warbird.
> Neutralize every Vulcan vessel with your photon torpedoes before your torpedo budget runs dry and they lock onto your position.

You can watch the iconic scene that inspired this game [here](https://www.youtube.com/watch?v=zlGRNRAL148).

---

## Gameplay

BattleShipGame v2 is a modular, zero-dependency Java CLI game with:
- **ASCII Tactical Radar**: Live fog-of-war grid (`~` Fog, `O` Miss, `X` Hit, `V` Revealed Ship on mission end)
- **Non-overlapping Vulcan Fleet**: `Vulcan Scout` (2), `Vulcan Cruiser` (3), and `Vulcan Warbird` (4)
- **Difficulty Modes**:
 - **Cadet**: `6x6` sector, `18` photon torpedoes
 - **Commander**: `8x8` sector, `24` photon torpedoes
 - **Admiral**: `10x10` sector, `30` photon torpedoes
- **Mission Telemetry**: Live torpedo counter, remaining Vulcan ships, and shot accuracy percentage
- **Resilient CLI**: Interactive menu (`New Game`, `Rules`, `Difficulty`, `Quit`), replay loop, and full input validation

---

## Build, Run & Test

Requires **Java 17+**.

### Compile
```bash
javac -d out src/main/java/com/radix0x0/battleship/*.java
```

### Run the Game
```bash
java -cp out com.radix0x0.battleship.Main
java -cp out com.radix0x0.battleship.Main --version
```

### Compile & Run Unit Tests
```bash
javac -d out src/main/java/com/radix0x0/battleship/*.java src/test/java/com/radix0x0/battleship/*.java
java -ea -cp out com.radix0x0.battleship.GameEngineTest
```

---

## Project Structure

```text
src/
├── main/java/com/radix0x0/battleship/
│   ├── Ship.java        # Vulcan vessel model (name, size, hits, sunk status, coordinates)
│   ├── Board.java       # Configurable tactical grid, fleet placement, shot firing, ASCII radar
│   ├── GameEngine.java  # Difficulty modes, torpedo budget, win/loss state, accuracy stats
│   ├── ConsoleUI.java   # Interactive CLI menu, input validation, replay loop
│   └── Main.java        # Application entry point
└── test/java/com/radix0x0/battleship/
    └── GameEngineTest.java  # Pure-Java unit test suite (run with java -ea)
```

---

## Contributing

Please check out [Contributing.md](Contributing.md) to see how you can contribute to this project.

## License

This project is licensed under the GNU General Public License v3.0 - see [LICENSE](LICENSE) for details.
