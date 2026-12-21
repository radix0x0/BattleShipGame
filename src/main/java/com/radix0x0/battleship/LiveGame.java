package com.radix0x0.battleship;

import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * Real-time arcade terminal mode for BattleShipGame v2.
 * Pilot the USS Enterprise through Saturn's nebula, dodge Vulcan plasma fire,
 * weave through ring boulders, grab power-ups, and sink the patrolling Vulcan fleet!
 */
public class LiveGame {

    // Playfield dimensions (fits cleanly inside an 80x24 terminal alongside the HUD)
    private static final int WIDTH = 38;
    private static final int HEIGHT = 18;
    private static final long FRAME_MS = 50L; // 20 FPS

    // ANSI escape codes
    private static final String ESC = "\033";
    private static final String RESET = ESC + "[0m";
    private static final String BOLD = ESC + "[1m";
    private static final String DIM = ESC + "[2m";
    private static final String ALT_SCREEN_ON = ESC + "[?1049h";
    private static final String ALT_SCREEN_OFF = ESC + "[?1049l";
    private static final String CURSOR_HIDE = ESC + "[?25l";
    private static final String CURSOR_SHOW = ESC + "[?25h";
    private static final String CURSOR_HOME = ESC + "[H";
    private static final String CLEAR_SCREEN = ESC + "[2J";
    private static final String CLEAR_TO_EOL = ESC + "[K";

    private static final String CYAN = ESC + "[96m";
    private static final String BLUE = ESC + "[94m";
    private static final String GREEN = ESC + "[92m";
    private static final String YELLOW = ESC + "[93m";
    private static final String RED = ESC + "[91m";
    private static final String MAGENTA = ESC + "[95m";
    private static final String WHITE = ESC + "[97m";
    private static final String GRAY = ESC + "[90m";
    private static final String BG_RED = ESC + "[41m";

    private enum ScreenState {
        TITLE,
        PLAYING,
        WAVE_CLEAR,
        GAME_OVER
    }

    private enum Direction {
        UP(0, -1, '▲'),
        DOWN(0, 1, '▼'),
        LEFT(-1, 0, '◄'),
        RIGHT(1, 0, '►');

        final int dx;
        final int dy;
        final char glyph;

        Direction(int dx, int dy, char glyph) {
            this.dx = dx;
            this.dy = dy;
            this.glyph = glyph;
        }
    }

    private enum PowerUpType {
        HULL("+", GREEN, "HULL REPAIR"),
        SPREAD("✶", YELLOW, "SPREAD CHARGE"),
        SHIELD("◎", CYAN, "PHASE SHIELD");

        final String symbol;
        final String color;
        final String label;

        PowerUpType(String symbol, String color, String label) {
            this.symbol = symbol;
            this.color = color;
            this.label = label;
        }
    }

    private static final class EnemyShip {
        final String name;
        final int size;
        final boolean horizontal;
        final String color;
        final int moveEveryTicks;
        final int fireBaseCooldown;
        final int scoreValue;

        int x;
        int y;
        int dir; // +1 or -1
        final boolean[] hit;
        int moveTimer;
        int fireTimer;
        int flashTicks;

        EnemyShip(String name, int size, boolean horizontal, String color,
                  int moveEveryTicks, int fireBaseCooldown, int scoreValue,
                  int x, int y, int dir, int initialFireTimer) {
            this.name = name;
            this.size = size;
            this.horizontal = horizontal;
            this.color = color;
            this.moveEveryTicks = moveEveryTicks;
            this.fireBaseCooldown = fireBaseCooldown;
            this.scoreValue = scoreValue;
            this.x = x;
            this.y = y;
            this.dir = dir;
            this.hit = new boolean[size];
            this.moveTimer = moveEveryTicks;
            this.fireTimer = initialFireTimer;
            this.flashTicks = 0;
        }

        boolean occupies(int px, int py) {
            return segmentAt(px, py) >= 0;
        }

        int segmentAt(int px, int py) {
            for (int i = 0; i < size; i++) {
                int sx = horizontal ? x + i : x;
                int sy = horizontal ? y : y + i;
                if (sx == px && sy == py) {
                    return i;
                }
            }
            return -1;
        }

        int hitCount() {
            int count = 0;
            for (boolean b : hit) {
                if (b) count++;
            }
            return count;
        }

        boolean isSunk() {
            return hitCount() >= size;
        }

        char glyphForSegment(int i) {
            if (hit[i]) return '╳';
            if (horizontal) {
                if (size == 2) {
                    if (dir >= 0) return i == 0 ? '═' : '▷';
                    return i == 0 ? '◁' : '═';
                }
                if (size == 3) {
                    if (i == 0) return '◁';
                    if (i == 2) return '▷';
                    return '╬';
                }
                // Warbird (4)
                if (i == 0) return '◁';
                if (i == 3) return '▷';
                if (dir >= 0) return i == 2 ? '◆' : '═';
                return i == 1 ? '◆' : '═';
            } else {
                if (size == 2) {
                    return i == 0 ? '△' : '▽';
                }
                if (size == 3) {
                    if (i == 0) return '△';
                    if (i == 2) return '▽';
                    return '╬';
                }
                // Vertical Warbird (4)
                if (i == 0) return '△';
                if (i == 3) return '▽';
                if (dir >= 0) return i == 2 ? '◆' : '║';
                return i == 1 ? '◆' : '║';
            }
        }
    }

    private static final class Projectile {
        int x;
        int y;
        final int dx;
        final int dy;
        final boolean fromPlayer;
        int tickCounter;
        final int moveEveryTicks;

        Projectile(int x, int y, int dx, int dy, boolean fromPlayer, int moveEveryTicks) {
            this.x = x;
            this.y = y;
            this.dx = dx;
            this.dy = dy;
            this.fromPlayer = fromPlayer;
            this.moveEveryTicks = moveEveryTicks;
            this.tickCounter = 0;
        }
    }

    private static final class Explosion {
        final int x;
        final int y;
        final int maxAge;
        int age;

        Explosion(int x, int y, int maxAge) {
            this.x = x;
            this.y = y;
            this.maxAge = maxAge;
            this.age = 0;
        }
    }

    private static final class PowerUp {
        final int x;
        final int y;
        final PowerUpType type;
        int ttlTicks;

        PowerUp(int x, int y, PowerUpType type, int ttlTicks) {
            this.x = x;
            this.y = y;
            this.type = type;
            this.ttlTicks = ttlTicks;
        }
    }

    private final InputStream in;
    private final PrintStream out;
    private final Random random = new Random();
    private final SoundEngine sound = new SoundEngine();

    private String savedStty;
    private boolean rawModeEnabled = false;
    private boolean running = true;
    private boolean paused = false;

    private ScreenState screenState = ScreenState.TITLE;
    private GameEngine.Difficulty difficulty = GameEngine.Difficulty.COMMANDER;

    // Player state
    private int playerX;
    private int playerY;
    private int trailX = -1;
    private int trailY = -1;
    private int trailTicks = 0;
    private Direction playerDir = Direction.UP;
    private int hull;
    private int maxHull;
    private int fireCooldown = 0;
    private int shieldTicks = 0;
    private int shieldCooldown = 0;
    private int hurtFlashTicks = 0;
    private int spreadCharge = 50; // 0..100

    // Match telemetry
    private int score = 0;
    private int highScore = 0;
    private int wave = 1;
    private int combo = 0;
    private int comboTimer = 0;
    private int tick = 0;
    private int waveClearTimer = 0;
    private int shipsSunkTotal = 0;
    private int shotsFired = 0;
    private int shotsHit = 0;
    private int powerUpSpawnTimer = 180;
    private String statusBanner = "ARROW/WASD Move  SPACE Fire  F Spread  E Shield";
    private int statusBannerTicks = 120;

    // World objects
    private final boolean[][] boulders = new boolean[HEIGHT][WIDTH];
    private final char[][] starfield = new char[HEIGHT][WIDTH];
    private final List<EnemyShip> enemies = new ArrayList<>();
    private final List<Projectile> projectiles = new ArrayList<>();
    private final List<Explosion> explosions = new ArrayList<>();
    private final List<PowerUp> powerUps = new ArrayList<>();

    public LiveGame(InputStream in, PrintStream out) {
        this.in = in;
        this.out = out;
        initStarfield();
    }

    public void run() {
        Thread shutdownHook = new Thread(this::restoreTerminal);
        Runtime.getRuntime().addShutdownHook(shutdownHook);
        try {
            enableRawMode();
            out.print(ALT_SCREEN_ON + CURSOR_HIDE + CLEAR_SCREEN);
            out.flush();

            while (running) {
                long frameStart = System.currentTimeMillis();
                handleInput();

                if (screenState == ScreenState.PLAYING && !paused) {
                    sound.setMusicActive(true);
                    updateGame();
                } else {
                    sound.setMusicActive(false);
                    if (screenState == ScreenState.WAVE_CLEAR) {
                        updateWaveClear();
                    }
                }

                render();
                tick++;

                long elapsed = System.currentTimeMillis() - frameStart;
                long sleepMs = FRAME_MS - elapsed;
                if (sleepMs > 0) {
                    try {
                        Thread.sleep(sleepMs);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
        } finally {
            try {
                Runtime.getRuntime().removeShutdownHook(shutdownHook);
            } catch (IllegalStateException ignored) {
                // JVM is already shutting down
            }
            restoreTerminal();
        }
    }

    private void enableRawMode() {
        try {
            Process saveProc = new ProcessBuilder("sh", "-c", "stty -g < /dev/tty").start();
            byte[] savedBytes = saveProc.getInputStream().readAllBytes();
            if (saveProc.waitFor() == 0) {
                String s = new String(savedBytes).trim();
                if (!s.isEmpty()) {
                    savedStty = s;
                }
            }
            Process rawProc = new ProcessBuilder("sh", "-c", "stty -icanon -echo min 0 time 0 < /dev/tty")
                    .inheritIO()
                    .start();
            if (rawProc.waitFor() == 0) {
                rawModeEnabled = true;
            }
        } catch (IOException | InterruptedException ignored) {
            if (ignored instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private void restoreTerminal() {
        sound.close();
        out.print(RESET + CURSOR_SHOW + ALT_SCREEN_OFF);
        out.flush();
        if (rawModeEnabled) {
            String cmd = (savedStty != null && !savedStty.isEmpty())
                    ? "stty " + savedStty + " < /dev/tty"
                    : "stty sane < /dev/tty";
            try {
                new ProcessBuilder("sh", "-c", cmd).inheritIO().start().waitFor();
            } catch (IOException | InterruptedException ignored) {
                if (ignored instanceof InterruptedException) {
                    Thread.currentThread().interrupt();
                }
            }
            rawModeEnabled = false;
        }
    }

    private void initStarfield() {
        for (int y = 0; y < HEIGHT; y++) {
            for (int x = 0; x < WIDTH; x++) {
                int roll = random.nextInt(100);
                if (roll < 3) starfield[y][x] = '.';
                else if (roll < 5) starfield[y][x] = '·';
                else starfield[y][x] = ' ';
            }
        }
    }

    private void startNewMatch() {
        score = 0;
        wave = 1;
        combo = 0;
        comboTimer = 0;
        shipsSunkTotal = 0;
        shotsFired = 0;
        shotsHit = 0;
        paused = false;

        maxHull = switch (difficulty) {
            case CADET -> 120;
            case COMMANDER -> 100;
            case ADMIRAL -> 80;
        };
        hull = maxHull;
        spreadCharge = 100;
        shieldTicks = 30;
        shieldCooldown = 0;
        hurtFlashTicks = 0;
        fireCooldown = 0;

        startWave(1);
    }

    private void startWave(int waveNum) {
        this.wave = waveNum;
        projectiles.clear();
        explosions.clear();
        powerUps.clear();
        enemies.clear();

        // Clear boulders and place Saturn ring obstacles (leaving center safe)
        for (int y = 0; y < HEIGHT; y++) {
            for (int x = 0; x < WIDTH; x++) {
                boulders[y][x] = false;
            }
        }
        int boulderCount = 6 + Math.min(waveNum, 4) * 2;
        for (int i = 0; i < boulderCount; i++) {
            int bx = 2 + random.nextInt(WIDTH - 4);
            int by = 4 + random.nextInt(HEIGHT - 8);
            if (Math.abs(bx - WIDTH / 2) <= 4 && by >= HEIGHT - 5) continue;
            boulders[by][bx] = true;
        }

        // Place player near bottom center
        playerX = WIDTH / 2;
        playerY = HEIGHT - 2;
        playerDir = Direction.UP;
        boulders[playerY][playerX] = false;
        shieldTicks = Math.max(shieldTicks, 25);

        int speedBonus = Math.min(waveNum - 1, 4);
        int baseFire = switch (difficulty) {
            case CADET -> 58;
            case COMMANDER -> 44;
            case ADMIRAL -> 32;
        };
        int fireFloor = Math.max(14, baseFire - speedBonus * 5);

        // Spawn Vulcan Fleet (Scout, Cruiser, Warbird + extra ships on higher waves)
        spawnEnemy("Vulcan Warbird", 4, true, MAGENTA, Math.max(5, 11 - speedBonus), fireFloor, 400, 1);
        spawnEnemy("Vulcan Cruiser", 3, true, YELLOW, Math.max(4, 9 - speedBonus), fireFloor + 8, 250, 3);
        spawnEnemy("Vulcan Scout", 2, true, GREEN, Math.max(3, 6 - speedBonus), fireFloor + 14, 150, 5);
        if (waveNum >= 2 || difficulty == GameEngine.Difficulty.ADMIRAL) {
            spawnEnemy("Vulcan Scout", 2, false, GREEN, Math.max(3, 6 - speedBonus), fireFloor + 16, 150, 7);
        }
        if (waveNum >= 3) {
            spawnEnemy("Vulcan Cruiser", 3, true, YELLOW, Math.max(4, 8 - speedBonus), fireFloor + 6, 250, 2);
        }

        powerUpSpawnTimer = 160;
        screenState = ScreenState.PLAYING;
        setBanner("SECTOR " + waveNum + " — ENGAGE VULCAN FLEET!", 70);
    }

    private void spawnEnemy(String name, int size, boolean horizontal, String color,
                            int moveEveryTicks, int fireCooldown, int scoreValue, int preferredRow) {
        for (int attempt = 0; attempt < 80; attempt++) {
            int sx = horizontal ? 1 + random.nextInt(Math.max(1, WIDTH - size - 2)) : 1 + random.nextInt(WIDTH - 2);
            int sy = horizontal ? Math.min(HEIGHT - 6, Math.max(1, preferredRow + (attempt > 20 ? random.nextInt(6) : 0)))
                    : 1 + random.nextInt(Math.max(1, HEIGHT - size - 6));

            boolean blocked = false;
            for (int i = 0; i < size; i++) {
                int cx = horizontal ? sx + i : sx;
                int cy = horizontal ? sy : sy + i;
                if (boulders[cy][cx]) {
                    blocked = true;
                    break;
                }
                for (EnemyShip existing : enemies) {
                    if (existing.occupies(cx, cy)) {
                        blocked = true;
                        break;
                    }
                }
                if (blocked) break;
            }
            if (!blocked) {
                int dir = random.nextBoolean() ? 1 : -1;
                int initialFire = 25 + random.nextInt(Math.max(10, fireCooldown));
                enemies.add(new EnemyShip(name, size, horizontal, color, moveEveryTicks, fireCooldown,
                        scoreValue, sx, sy, dir, initialFire));
                return;
            }
        }
    }

    private void handleInput() {
        try {
            while (in.available() > 0) {
                int ch = in.read();
                if (ch == -1) {
                    running = false;
                    return;
                }

                if (ch == 27) { // ESC or ANSI arrow sequence
                    if (in.available() > 0) {
                        int next = in.read();
                        if (next == '[' && in.available() > 0) {
                            int arrow = in.read();
                            switch (arrow) {
                                case 'A' -> onMoveInput(Direction.UP);
                                case 'B' -> onMoveInput(Direction.DOWN);
                                case 'C' -> onMoveInput(Direction.RIGHT);
                                case 'D' -> onMoveInput(Direction.LEFT);
                                default -> {
                                }
                            }
                        }
                    } else {
                        // Standalone ESC quits
                        running = false;
                        return;
                    }
                    continue;
                }

                char c = Character.toLowerCase((char) ch);
                if (c == 'q') {
                    running = false;
                    return;
                }

                if (c == 'm') {
                    SoundEngine.AudioMode newMode = sound.cycleMode();
                    setBanner("AUDIO: " + newMode.getLabel(), 35);
                    continue;
                }

                if (screenState == ScreenState.TITLE) {
                    switch (c) {
                        case '1' -> difficulty = GameEngine.Difficulty.CADET;
                        case '2' -> difficulty = GameEngine.Difficulty.COMMANDER;
                        case '3' -> difficulty = GameEngine.Difficulty.ADMIRAL;
                        case ' ', '\n', '\r' -> startNewMatch();
                        default -> {
                        }
                    }
                    continue;
                }

                if (screenState == ScreenState.GAME_OVER) {
                    if (c == 'r' || c == ' ' || c == '\n' || c == '\r') {
                        startNewMatch();
                    }
                    continue;
                }

                if (c == 'p') {
                    paused = !paused;
                    continue;
                }

                if (paused) continue;

                switch (c) {
                    case 'w' -> onMoveInput(Direction.UP);
                    case 's' -> onMoveInput(Direction.DOWN);
                    case 'a' -> onMoveInput(Direction.LEFT);
                    case 'd' -> onMoveInput(Direction.RIGHT);
                    case ' ', '\n', '\r' -> firePlayerTorpedo();
                    case 'f' -> fireSpreadBlast();
                    case 'e' -> activateShield();
                    default -> {
                    }
                }
            }
        } catch (IOException e) {
            running = false;
        }
    }

    private void onMoveInput(Direction dir) {
        if (screenState != ScreenState.PLAYING || paused) return;
        playerDir = dir;
        int nx = playerX + dir.dx;
        int ny = playerY + dir.dy;
        if (nx >= 0 && nx < WIDTH && ny >= 0 && ny < HEIGHT && !boulders[ny][nx]) {
            boolean hitEnemy = false;
            for (EnemyShip e : enemies) {
                if (e.occupies(nx, ny)) {
                    hitEnemy = true;
                    break;
                }
            }
            if (hitEnemy) {
                damagePlayer(15, "COLLISION WITH VULCAN HULL!");
            } else {
                trailX = playerX;
                trailY = playerY;
                trailTicks = 4;
                playerX = nx;
                playerY = ny;
                collectPowerUpAt(nx, ny);
            }
        }
    }

    private void firePlayerTorpedo() {
        if (screenState != ScreenState.PLAYING || fireCooldown > 0) return;
        int tx = playerX + playerDir.dx;
        int ty = playerY + playerDir.dy;
        if (tx >= 0 && tx < WIDTH && ty >= 0 && ty < HEIGHT) {
            projectiles.add(new Projectile(tx, ty, playerDir.dx, playerDir.dy, true, 1));
            shotsFired++;
            fireCooldown = 3;
            sound.playLaser();
        }
    }

    private void fireSpreadBlast() {
        if (screenState != ScreenState.PLAYING) return;
        if (spreadCharge < 100) {
            setBanner("SPREAD NOT CHARGED (" + spreadCharge + "%)", 30);
            return;
        }
        spreadCharge = 0;
        fireCooldown = 4;
        int[][] offsets = switch (playerDir) {
            case UP, DOWN -> new int[][]{{-1, playerDir.dy}, {0, playerDir.dy}, {1, playerDir.dy}};
            case LEFT, RIGHT -> new int[][]{{playerDir.dx, -1}, {playerDir.dx, 0}, {playerDir.dx, 1}};
        };
        for (int[] off : offsets) {
            int tx = playerX + off[0];
            int ty = playerY + off[1];
            if (tx >= 0 && tx < WIDTH && ty >= 0 && ty < HEIGHT) {
                projectiles.add(new Projectile(tx, ty, playerDir.dx, playerDir.dy, true, 1));
                shotsFired++;
            }
        }
        setBanner("PHOTON SPREAD FIRED!", 35);
        sound.playSpread();
    }

    private void activateShield() {
        if (screenState != ScreenState.PLAYING) return;
        if (shieldCooldown > 0) {
            setBanner("SHIELD RECHARGING...", 25);
            return;
        }
        shieldTicks = 45;
        shieldCooldown = 140;
        setBanner("PHASE SHIELD ONLINE!", 35);
        sound.playShield();
    }

    private void updateGame() {
        if (fireCooldown > 0) fireCooldown--;
        if (trailTicks > 0) trailTicks--;
        if (shieldTicks > 0) shieldTicks--;
        if (shieldCooldown > 0) shieldCooldown--;
        if (hurtFlashTicks > 0) hurtFlashTicks--;
        if (statusBannerTicks > 0) statusBannerTicks--;
        if (comboTimer > 0) {
            comboTimer--;
            if (comboTimer == 0) combo = 0;
        }
        if (tick % 8 == 0 && spreadCharge < 100) {
            spreadCharge = Math.min(100, spreadCharge + 2);
        }

        // Move and fire Vulcan ships
        for (EnemyShip enemy : enemies) {
            if (enemy.flashTicks > 0) enemy.flashTicks--;

            enemy.moveTimer--;
            if (enemy.moveTimer <= 0) {
                enemy.moveTimer = enemy.moveEveryTicks;
                moveEnemy(enemy);
            }

            enemy.fireTimer--;
            if (enemy.fireTimer <= 0) {
                enemy.fireTimer = Math.max(12, enemy.fireBaseCooldown + random.nextInt(16));
                enemyFirePlasma(enemy);
            }
        }

        // Move projectiles and resolve collisions
        updateProjectiles();

        // Remove sunk ships and spawn explosions
        Iterator<EnemyShip> enemyIt = enemies.iterator();
        while (enemyIt.hasNext()) {
            EnemyShip enemy = enemyIt.next();
            if (enemy.isSunk()) {
                for (int i = 0; i < enemy.size; i++) {
                    int sx = enemy.horizontal ? enemy.x + i : enemy.x;
                    int sy = enemy.horizontal ? enemy.y : enemy.y + i;
                    explosions.add(new Explosion(sx, sy, 10 + random.nextInt(5)));
                }
                combo++;
                comboTimer = 90;
                int bonus = enemy.scoreValue * Math.min(combo, 5);
                score += bonus;
                highScore = Math.max(highScore, score);
                shipsSunkTotal++;
                spreadCharge = Math.min(100, spreadCharge + 25);
                setBanner(enemy.name.toUpperCase() + " DESTROYED! +" + bonus + (combo > 1 ? " (x" + Math.min(combo, 5) + ")" : ""), 55);
                sound.playExplosion();
                enemyIt.remove();
            }
        }

        // Check wave clear
        if (enemies.isEmpty()) {
            int waveBonus = 500 * wave;
            score += waveBonus;
            highScore = Math.max(highScore, score);
            screenState = ScreenState.WAVE_CLEAR;
            waveClearTimer = 50;
            setBanner("SECTOR " + wave + " CLEARED! +" + waveBonus + " BONUS", 50);
            sound.playWaveClear();
            return;
        }

        // Update explosions
        Iterator<Explosion> expIt = explosions.iterator();
        while (expIt.hasNext()) {
            Explosion exp = expIt.next();
            exp.age++;
            if (exp.age >= exp.maxAge) expIt.remove();
        }

        // Power-up spawning and TTL
        powerUpSpawnTimer--;
        if (powerUpSpawnTimer <= 0 && powerUps.size() < 2) {
            spawnPowerUp();
            powerUpSpawnTimer = 180 + random.nextInt(120);
        }
        Iterator<PowerUp> puIt = powerUps.iterator();
        while (puIt.hasNext()) {
            PowerUp pu = puIt.next();
            pu.ttlTicks--;
            if (pu.ttlTicks <= 0) puIt.remove();
        }
    }

    private void updateWaveClear() {
        Iterator<Explosion> expIt = explosions.iterator();
        while (expIt.hasNext()) {
            Explosion exp = expIt.next();
            exp.age++;
            if (exp.age >= exp.maxAge) expIt.remove();
        }
        waveClearTimer--;
        if (waveClearTimer <= 0) {
            startWave(wave + 1);
        }
    }

    private void moveEnemy(EnemyShip enemy) {
        int nextX = enemy.horizontal ? enemy.x + enemy.dir : enemy.x;
        int nextY = enemy.horizontal ? enemy.y : enemy.y + enemy.dir;
        if (canEnemyOccupy(enemy, nextX, nextY)) {
            enemy.x = nextX;
            enemy.y = nextY;
        } else {
            enemy.dir = -enemy.dir;
            int revX = enemy.horizontal ? enemy.x + enemy.dir : enemy.x;
            int revY = enemy.horizontal ? enemy.y : enemy.y + enemy.dir;
            if (canEnemyOccupy(enemy, revX, revY)) {
                enemy.x = revX;
                enemy.y = revY;
            }
        }
    }

    private boolean canEnemyOccupy(EnemyShip self, int startX, int startY) {
        for (int i = 0; i < self.size; i++) {
            int cx = self.horizontal ? startX + i : startX;
            int cy = self.horizontal ? startY : startY + i;
            if (cx < 0 || cx >= WIDTH || cy < 0 || cy >= HEIGHT) return false;
            if (boulders[cy][cx]) return false;
            if (cx == playerX && cy == playerY) return false;
            for (EnemyShip other : enemies) {
                if (other != self && other.occupies(cx, cy)) return false;
            }
        }
        return true;
    }

    private void enemyFirePlasma(EnemyShip enemy) {
        int seg = random.nextInt(enemy.size);
        int sx = enemy.horizontal ? enemy.x + seg : enemy.x;
        int sy = enemy.horizontal ? enemy.y : enemy.y + seg;

        int dx = 0;
        int dy = 1;
        if (Math.abs(playerY - sy) >= Math.abs(playerX - sx)) {
            dy = (playerY >= sy) ? 1 : -1;
        } else {
            dx = (playerX >= sx) ? 1 : -1;
            dy = 0;
        }

        int px = sx + dx;
        int py = sy + dy;
        if (px >= 0 && px < WIDTH && py >= 0 && py < HEIGHT && !boulders[py][px]) {
            projectiles.add(new Projectile(px, py, dx, dy, false, 2));
        }
    }

    private void updateProjectiles() {
        Iterator<Projectile> it = projectiles.iterator();
        while (it.hasNext()) {
            Projectile p = it.next();
            if (checkProjectileHit(p)) {
                it.remove();
                continue;
            }

            p.tickCounter++;
            if (p.tickCounter < p.moveEveryTicks) {
                continue;
            }
            p.tickCounter = 0;

            p.x += p.dx;
            p.y += p.dy;

            if (p.x < 0 || p.x >= WIDTH || p.y < 0 || p.y >= HEIGHT) {
                it.remove();
                continue;
            }

            if (checkProjectileHit(p)) {
                it.remove();
            }
        }
    }

    private boolean checkProjectileHit(Projectile p) {
        if (p.x < 0 || p.x >= WIDTH || p.y < 0 || p.y >= HEIGHT) {
            return true;
        }
        if (boulders[p.y][p.x]) {
            explosions.add(new Explosion(p.x, p.y, 4));
            return true;
        }

        if (p.fromPlayer) {
            for (EnemyShip enemy : enemies) {
                int seg = enemy.segmentAt(p.x, p.y);
                if (seg >= 0) {
                    shotsHit++;
                    if (!enemy.hit[seg]) {
                        enemy.hit[seg] = true;
                        score += 50;
                        spreadCharge = Math.min(100, spreadCharge + 8);
                    } else {
                        // Repeated hit on a damaged segment still chips through to finish it off
                        score += 15;
                    }
                    highScore = Math.max(highScore, score);
                    enemy.flashTicks = 4;
                    explosions.add(new Explosion(p.x, p.y, 6));
                    sound.playEnemyHit();
                    return true;
                }
            }
        } else {
            if (p.x == playerX && p.y == playerY) {
                damagePlayer(20, "HIT BY VULCAN PLASMA!");
                return true;
            }
        }
        return false;
    }

    private void damagePlayer(int amount, String reason) {
        if (shieldTicks > 0) {
            explosions.add(new Explosion(playerX, playerY, 4));
            setBanner("SHIELD DEFLECTED PLASMA!", 25);
            return;
        }
        hull = Math.max(0, hull - amount);
        hurtFlashTicks = 6;
        shieldTicks = 12; // brief i-frames
        combo = 0;
        explosions.add(new Explosion(playerX, playerY, 8));
        setBanner(reason + " (-" + amount + " HULL)", 40);
        if (hull <= 0) {
            screenState = ScreenState.GAME_OVER;
            highScore = Math.max(highScore, score);
            sound.playGameOver();
        } else {
            sound.playPlayerHit();
        }
    }

    private void spawnPowerUp() {
        for (int attempt = 0; attempt < 40; attempt++) {
            int px = 1 + random.nextInt(WIDTH - 2);
            int py = 2 + random.nextInt(HEIGHT - 4);
            if (boulders[py][px] || (px == playerX && py == playerY)) continue;
            PowerUpType[] types = PowerUpType.values();
            PowerUpType type = types[random.nextInt(types.length)];
            powerUps.add(new PowerUp(px, py, type, 220));
            return;
        }
    }

    private void collectPowerUpAt(int x, int y) {
        Iterator<PowerUp> it = powerUps.iterator();
        while (it.hasNext()) {
            PowerUp pu = it.next();
            if (pu.x == x && pu.y == y) {
                switch (pu.type) {
                    case HULL -> hull = Math.min(maxHull, hull + 25);
                    case SPREAD -> spreadCharge = 100;
                    case SHIELD -> {
                        shieldTicks = 60;
                        shieldCooldown = 0;
                    }
                }
                score += 75;
                highScore = Math.max(highScore, score);
                setBanner("COLLECTED " + pu.type.label + "! (+75)", 40);
                sound.playPowerUp();
                it.remove();
            }
        }
    }

    private void setBanner(String text, int durationTicks) {
        this.statusBanner = text;
        this.statusBannerTicks = durationTicks;
    }

    private void bell() {
        out.print('\u0007');
    }

    private void render() {
        StringBuilder sb = new StringBuilder(4096);
        sb.append(CURSOR_HOME);

        // Header line
        sb.append(BOLD).append(CYAN)
                .append("  ★ BATTLESHIP v2 ARCADE  ")
                .append(RESET).append(GRAY).append("—  ")
                .append(YELLOW).append("USS Enterprise vs. Vulcan Fleet")
                .append(RESET).append(CLEAR_TO_EOL).append("\r\n");

        if (screenState == ScreenState.TITLE) {
            renderTitleScreen(sb);
            out.print(sb);
            out.flush();
            return;
        }

        // Top border
        sb.append(BLUE).append("┌").append("─".repeat(WIDTH)).append("┐").append(RESET)
                .append("  ").append(BOLD).append(WHITE).append("TACTICAL HUD").append(RESET)
                .append(CLEAR_TO_EOL).append("\r\n");

        // Build cell buffer for fast clean rendering
        String[][] grid = new String[HEIGHT][WIDTH];
        for (int y = 0; y < HEIGHT; y++) {
            for (int x = 0; x < WIDTH; x++) {
                if (boulders[y][x]) {
                    grid[y][x] = ((x + y) % 3 == 0 ? WHITE + "▒" : GRAY + "▓") + RESET;
                } else if (starfield[y][x] != ' ') {
                    grid[y][x] = ((x + y + tick / 10) % 7 == 0 ? CYAN : GRAY) + starfield[y][x] + RESET;
                } else {
                    grid[y][x] = " ";
                }
            }
        }

        // Enterprise thruster trail
        if (trailTicks > 0 && trailX >= 0 && trailY >= 0 && !boulders[trailY][trailX]) {
            grid[trailY][trailX] = CYAN + "∘" + RESET;
        }

        // Power-ups
        for (PowerUp pu : powerUps) {
            if (pu.ttlTicks > 40 || (tick / 3) % 2 == 0) {
                grid[pu.y][pu.x] = BOLD + pu.type.color + pu.type.symbol + RESET;
            }
        }

        // Enemy Vulcan fleet
        for (EnemyShip enemy : enemies) {
            for (int i = 0; i < enemy.size; i++) {
                int sx = enemy.horizontal ? enemy.x + i : enemy.x;
                int sy = enemy.horizontal ? enemy.y : enemy.y + i;
                String col = enemy.flashTicks > 0 ? (BOLD + WHITE)
                        : (enemy.hit[i] ? (BOLD + RED) : (BOLD + enemy.color));
                grid[sy][sx] = col + enemy.glyphForSegment(i) + RESET;
            }
        }

        // Projectiles
        for (Projectile p : projectiles) {
            if (p.fromPlayer) {
                grid[p.y][p.x] = BOLD + YELLOW + '●' + RESET;
            } else {
                grid[p.y][p.x] = BOLD + ((tick / 2) % 2 == 0 ? RED : MAGENTA) + '¤' + RESET;
            }
        }

        // Player Enterprise
        if (hull > 0) {
            String pColor = hurtFlashTicks > 0 ? (BG_RED + WHITE)
                    : (shieldTicks > 0 && (tick / 2) % 2 == 0 ? (BOLD + GREEN) : (BOLD + CYAN));
            grid[playerY][playerX] = pColor + playerDir.glyph + RESET;
        }

        // Explosions on top
        for (Explosion exp : explosions) {
            String glyph = switch (exp.age / 2) {
                case 0 -> BOLD + WHITE + "✹" + RESET;
                case 1 -> BOLD + YELLOW + "✦" + RESET;
                case 2 -> BOLD + RED + "✳" + RESET;
                default -> GRAY + "·" + RESET;
            };
            grid[exp.y][exp.x] = glyph;
        }

        // Render rows + side HUD
        String[] hudLines = buildHudLines();
        for (int y = 0; y < HEIGHT; y++) {
            sb.append(BLUE).append("│").append(RESET);
            for (int x = 0; x < WIDTH; x++) {
                sb.append(grid[y][x]);
            }
            sb.append(BLUE).append("│").append(RESET);
            if (y < hudLines.length) {
                sb.append("  ").append(hudLines[y]);
            }
            sb.append(CLEAR_TO_EOL).append("\r\n");
        }

        // Bottom border
        sb.append(BLUE).append("└").append("─".repeat(WIDTH)).append("┘").append(RESET)
                .append(CLEAR_TO_EOL).append("\r\n");

        // Status banner line
        String bannerColor = paused ? YELLOW
                : (screenState == ScreenState.GAME_OVER ? RED
                : (screenState == ScreenState.WAVE_CLEAR ? GREEN : CYAN));
        String bannerText = paused ? "PAUSED — Press P to resume"
                : (screenState == ScreenState.GAME_OVER
                ? "SHIP DESTROYED! Press R to play again or Q to quit"
                : (statusBannerTicks > 0 ? statusBanner : "ARROW/WASD Move  SPACE Fire  F Spread  E Shield  Q Quit"));
        sb.append(" ").append(BOLD).append(bannerColor).append(bannerText).append(RESET)
                .append(CLEAR_TO_EOL).append("\r\n");

        out.print(sb);
        out.flush();
    }

    private String[] buildHudLines() {
        double accuracy = shotsFired == 0 ? 0.0 : (shotsHit * 100.0 / shotsFired);
        String hullBar = renderBar(hull, maxHull, 10, hull > maxHull * 0.4 ? GREEN : RED);
        String spreadBar = renderBar(spreadCharge, 100, 10, spreadCharge >= 100 ? YELLOW : BLUE);
        String shieldText = shieldTicks > 0 ? (GREEN + "ACTIVE (" + shieldTicks + ")")
                : (shieldCooldown > 0 ? (GRAY + "WAIT " + (shieldCooldown / 20 + 1) + "s") : (CYAN + "READY [E]"));

        String audioText = !sound.isAvailable() ? (GRAY + "N/A")
                : (sound.getMode() == SoundEngine.AudioMode.MUTED ? (RED + sound.getMode().getLabel())
                : (GREEN + sound.getMode().getLabel()));

        return new String[]{
                GRAY + "──────────────────────────" + RESET,
                WHITE + "SCORE  " + BOLD + YELLOW + score + RESET,
                WHITE + "BEST   " + GRAY + highScore + RESET,
                WHITE + "SECTOR " + BOLD + CYAN + wave + RESET + GRAY + "  [" + difficulty.getLabel() + "]" + RESET,
                WHITE + "COMBO  " + (combo > 1 ? BOLD + MAGENTA + "x" + Math.min(combo, 5) : GRAY + "x1") + RESET,
                GRAY + "──────────────────────────" + RESET,
                WHITE + "HULL   " + hullBar + " " + hull + "%",
                WHITE + "SPREAD " + spreadBar + (spreadCharge >= 100 ? YELLOW + " [F]" : GRAY + " " + spreadCharge + "%") + RESET,
                WHITE + "SHIELD " + shieldText + RESET,
                WHITE + "AUDIO  " + audioText + GRAY + " [M]" + RESET,
                GRAY + "──────────────────────────" + RESET,
                WHITE + "FLEET  " + BOLD + RED + enemies.size() + " left" + RESET + GRAY + " (sunk " + shipsSunkTotal + ")" + RESET,
                WHITE + "AIM    " + CYAN + String.format("%.0f%%", accuracy) + RESET + GRAY + " (" + shotsHit + "/" + shotsFired + ")" + RESET,
                GRAY + "──────────────────────────" + RESET,
                BOLD + WHITE + "CONTROLS" + RESET,
                GRAY + "Arrows/WASD : Fly  M:Audio" + RESET,
                GRAY + "SPACE : Fire  F : Spread" + RESET,
                GRAY + "E : Shield  P:Pause Q:Quit" + RESET
        };
    }

    private String renderBar(int value, int max, int width, String color) {
        int filled = max <= 0 ? 0 : Math.max(0, Math.min(width, (value * width) / max));
        return color + "█".repeat(filled) + GRAY + "░".repeat(width - filled) + RESET;
    }

    private void renderTitleScreen(StringBuilder sb) {
        sb.append(BLUE).append("┌").append("─".repeat(66)).append("┐").append(RESET).append(CLEAR_TO_EOL).append("\r\n");
        String[] art = {
                "",
                CYAN + BOLD + "      ╔╗ ┌─┐┌┬┐┌┬┐┬  ┌─┐┌─┐┬ ┬┬┌─┐   ┬  ┬┌─┐" + RESET,
                CYAN + BOLD + "      ╠╩╗├─┤ │  │ │  ├┤ └─┐├─┤│├─┘   └┐┌┘┌─┘" + RESET,
                CYAN + BOLD + "      ╚═╝┴ ┴ ┴  ┴ ┴─┘└─┘└─┘┴ ┴┴┴      └┘ └─┘" + RESET,
                YELLOW + "            LIVE TERMINAL ARCADE EDITION" + RESET,
                "",
                WHITE + "   Pilot the " + CYAN + BOLD + "USS Enterprise" + RESET + WHITE + " in real time through Saturn's nebula." + RESET,
                WHITE + "   Dodge Vulcan plasma, weave past ring boulders, grab power-ups," + RESET,
                WHITE + "   and destroy patrolling " + GREEN + "Scout" + WHITE + ", " + YELLOW + "Cruiser" + WHITE + ", and " + MAGENTA + "Warbird" + WHITE + " ships!" + RESET,
                "",
                BOLD + WHITE + "   SELECT DIFFICULTY:" + RESET,
                formatDifficultyOption('1', GameEngine.Difficulty.CADET, "120 Hull • Relaxed Vulcan fire"),
                formatDifficultyOption('2', GameEngine.Difficulty.COMMANDER, "100 Hull • Balanced arcade pace"),
                formatDifficultyOption('3', GameEngine.Difficulty.ADMIRAL, " 80 Hull • Intense fleet assault"),
                "",
                BOLD + GREEN + "   ▶ Press SPACE or ENTER to Launch!     " + GRAY + "(Q to quit)" + RESET,
                "",
                GRAY + "   Power-ups: " + GREEN + "+ Hull  " + YELLOW + "✶ Full Spread  " + CYAN + "◎ Phase Shield" + RESET,
                ""
        };
        for (String line : art) {
            sb.append(BLUE).append("│").append(RESET).append(line)
                    .append(CLEAR_TO_EOL).append("\r\n");
        }
        sb.append(BLUE).append("└").append("─".repeat(66)).append("┘").append(RESET).append(CLEAR_TO_EOL).append("\r\n");
        sb.append(GRAY).append("  Tip: run with --classic for the original turn-based radar mode.").append(RESET)
                .append(CLEAR_TO_EOL).append("\r\n");
    }

    private String formatDifficultyOption(char key, GameEngine.Difficulty d, String desc) {
        boolean selected = difficulty == d;
        String marker = selected ? (BOLD + YELLOW + "  ▸ ") : "    ";
        String nameCol = selected ? (BOLD + WHITE) : GRAY;
        return marker + "[" + key + "] " + nameCol + String.format("%-10s", d.getLabel()) + RESET
                + GRAY + "  " + desc + RESET;
    }
}
