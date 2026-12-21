package com.radix0x0.battleship;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.SourceDataLine;

/**
 * Lightweight zero-dependency procedural synthesizer for retro arcade SFX
 * and a looping sci-fi space tune, rendered via javax.sound.sampled.
 * Degrades silently when no audio device is available.
 */
public class SoundEngine implements AutoCloseable {

    public enum AudioMode {
        FULL("SFX+BGM"),
        SFX_ONLY("SFX ONLY"),
        MUTED("MUTED");

        private final String label;

        AudioMode(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }

        public AudioMode next() {
            return switch (this) {
                case FULL -> SFX_ONLY;
                case SFX_ONLY -> MUTED;
                case MUTED -> FULL;
            };
        }
    }

    private enum Wave {
        SINE,
        SQUARE,
        TRIANGLE,
        NOISE
    }

    private static final class Voice {
        final Wave wave;
        final double startFreq;
        final double endFreq;
        final double durationSec;
        final double volume;
        final double delaySec;
        double elapsedSec = 0.0;
        double phase = 0.0;

        Voice(Wave wave, double startFreq, double endFreq, double durationSec, double volume, double delaySec) {
            this.wave = wave;
            this.startFreq = startFreq;
            this.endFreq = endFreq;
            this.durationSec = durationSec;
            this.volume = volume;
            this.delaySec = delaySec;
        }

        double nextSample(double dt, Random rng) {
            elapsedSec += dt;
            if (elapsedSec < delaySec) {
                return 0.0;
            }
            double activeTime = elapsedSec - delaySec;
            if (activeTime >= durationSec) {
                return 0.0;
            }
            double t = activeTime / durationSec;
            // Smooth attack and exponential decay envelope
            double env = (activeTime < 0.004 ? activeTime / 0.004 : 1.0) * (1.0 - t) * (1.0 - t * 0.3);
            double freq = startFreq + (endFreq - startFreq) * t;
            phase += freq * dt;
            double frac = phase - Math.floor(phase);

            double raw = switch (wave) {
                case SINE -> Math.sin(2.0 * Math.PI * frac);
                case SQUARE -> frac < 0.5 ? 0.65 : -0.65;
                case TRIANGLE -> 4.0 * Math.abs(frac - 0.5) - 1.0;
                case NOISE -> rng.nextDouble() * 2.0 - 1.0;
            };
            return raw * env * volume;
        }

        boolean isFinished() {
            return elapsedSec >= delaySec + durationSec;
        }
    }

    private static final float SAMPLE_RATE = 22050f;
    private static final int CHUNK_SAMPLES = 441; // ~20ms per mix buffer

    // Catchy sci-fi space arcade progression (MIDI-like Hz values)
    private static final double[] BASS_LINE = {
            110.00, 110.00, 130.81, 110.00, // A2, A2, C3, A2
            98.00,  98.00,  123.47, 98.00,  // G2, G2, B2, G2
            87.31,  87.31,  110.00, 87.31,  // F2, F2, A2, F2
            82.41,  98.00,  110.00, 123.47  // E2, G2, A2, B2
    };
    private static final double[] ARP_LEAD = {
            440.00, 523.25, 659.25, 523.25,
            392.00, 493.88, 587.33, 493.88,
            349.23, 440.00, 523.25, 440.00,
            329.63, 392.00, 493.88, 659.25
    };

    private final List<Voice> voices = new ArrayList<>();
    private final Object lock = new Object();
    private final Random rng = new Random();

    private volatile AudioMode mode = AudioMode.FULL;
    private volatile boolean musicActive = false;
    private volatile boolean running = true;
    private volatile boolean available = false;

    private SourceDataLine line;
    private Thread mixerThread;

    public SoundEngine() {
        initAudioLine();
    }

    private void initAudioLine() {
        AudioFormat format = new AudioFormat(SAMPLE_RATE, 16, 1, true, false);
        try {
            line = AudioSystem.getSourceDataLine(format);
            line.open(format, CHUNK_SAMPLES * 4);
            line.start();
            available = true;

            mixerThread = new Thread(this::mixLoop, "battleship-audio");
            mixerThread.setDaemon(true);
            mixerThread.start();
        } catch (LineUnavailableException | IllegalArgumentException | SecurityException e) {
            available = false;
            line = null;
        }
    }

    public boolean isAvailable() {
        return available;
    }

    public AudioMode getMode() {
        return mode;
    }

    public AudioMode cycleMode() {
        mode = mode.next();
        if (mode == AudioMode.MUTED) {
            synchronized (lock) {
                voices.clear();
            }
        }
        return mode;
    }

    public void setMusicActive(boolean active) {
        this.musicActive = active;
    }

    public void playLaser() {
        if (!canPlaySfx()) return;
        addVoice(new Voice(Wave.SQUARE, 980, 260, 0.11, 0.14, 0.0));
        addVoice(new Voice(Wave.SINE, 1320, 420, 0.09, 0.10, 0.0));
    }

    public void playSpread() {
        if (!canPlaySfx()) return;
        addVoice(new Voice(Wave.SQUARE, 1180, 220, 0.16, 0.14, 0.0));
        addVoice(new Voice(Wave.SQUARE, 880, 180, 0.18, 0.12, 0.025));
        addVoice(new Voice(Wave.SINE, 1560, 360, 0.14, 0.10, 0.04));
    }

    public void playEnemyHit() {
        if (!canPlaySfx()) return;
        addVoice(new Voice(Wave.NOISE, 400, 120, 0.08, 0.16, 0.0));
        addVoice(new Voice(Wave.TRIANGLE, 280, 110, 0.10, 0.18, 0.0));
    }

    public void playExplosion() {
        if (!canPlaySfx()) return;
        addVoice(new Voice(Wave.NOISE, 300, 60, 0.36, 0.24, 0.0));
        addVoice(new Voice(Wave.TRIANGLE, 170, 48, 0.32, 0.22, 0.0));
        addVoice(new Voice(Wave.SQUARE, 110, 42, 0.22, 0.10, 0.04));
    }

    public void playPlayerHit() {
        if (!canPlaySfx()) return;
        addVoice(new Voice(Wave.SQUARE, 210, 75, 0.18, 0.22, 0.0));
        addVoice(new Voice(Wave.NOISE, 220, 90, 0.16, 0.20, 0.0));
    }

    public void playShield() {
        if (!canPlaySfx()) return;
        addVoice(new Voice(Wave.SINE, 320, 780, 0.22, 0.14, 0.0));
        addVoice(new Voice(Wave.TRIANGLE, 640, 1040, 0.18, 0.08, 0.04));
    }

    public void playPowerUp() {
        if (!canPlaySfx()) return;
        addVoice(new Voice(Wave.TRIANGLE, 523.25, 523.25, 0.08, 0.16, 0.0));
        addVoice(new Voice(Wave.TRIANGLE, 659.25, 659.25, 0.08, 0.16, 0.06));
        addVoice(new Voice(Wave.TRIANGLE, 783.99, 783.99, 0.10, 0.16, 0.12));
        addVoice(new Voice(Wave.SINE, 1046.50, 1046.50, 0.16, 0.15, 0.18));
    }

    public void playWaveClear() {
        if (!canPlaySfx()) return;
        addVoice(new Voice(Wave.SQUARE, 440.00, 440.00, 0.12, 0.12, 0.0));
        addVoice(new Voice(Wave.SQUARE, 554.37, 554.37, 0.12, 0.12, 0.10));
        addVoice(new Voice(Wave.SQUARE, 659.25, 659.25, 0.14, 0.13, 0.20));
        addVoice(new Voice(Wave.SINE, 880.00, 880.00, 0.32, 0.16, 0.30));
    }

    public void playGameOver() {
        if (!canPlaySfx()) return;
        addVoice(new Voice(Wave.SQUARE, 392.00, 349.23, 0.22, 0.14, 0.0));
        addVoice(new Voice(Wave.SQUARE, 329.63, 261.63, 0.26, 0.14, 0.20));
        addVoice(new Voice(Wave.TRIANGLE, 220.00, 110.00, 0.48, 0.20, 0.42));
    }

    private boolean canPlaySfx() {
        return available && mode != AudioMode.MUTED;
    }

    private void addVoice(Voice v) {
        synchronized (lock) {
            if (voices.size() < 24) {
                voices.add(v);
            }
        }
    }

    private void mixLoop() {
        final double dt = 1.0 / SAMPLE_RATE;
        final byte[] pcm = new byte[CHUNK_SAMPLES * 2];
        double bassPhase = 0.0;
        double arpPhase = 0.0;
        double stepTimer = 0.0;
        int stepIndex = 0;
        final double stepDuration = 0.20; // 150 BPM eighth-note pulse

        while (running) {
            for (int i = 0; i < CHUNK_SAMPLES; i++) {
                double sample = 0.0;

                // Looping sci-fi synth bass & soft arpeggio
                if (mode == AudioMode.FULL && musicActive) {
                    stepTimer += dt;
                    if (stepTimer >= stepDuration) {
                        stepTimer -= stepDuration;
                        stepIndex = (stepIndex + 1) % BASS_LINE.length;
                    }
                    double noteT = stepTimer / stepDuration;
                    double bassEnv = Math.max(0.0, 1.0 - noteT * 0.75);
                    double arpEnv = Math.max(0.0, 1.0 - noteT * 1.15);

                    bassPhase += BASS_LINE[stepIndex] * dt;
                    arpPhase += ARP_LEAD[stepIndex] * dt;

                    double bFrac = bassPhase - Math.floor(bassPhase);
                    double aFrac = arpPhase - Math.floor(arpPhase);

                    double bass = (4.0 * Math.abs(bFrac - 0.5) - 1.0) * bassEnv * 0.065;
                    double arp = Math.sin(2.0 * Math.PI * aFrac) * arpEnv * 0.032;
                    sample += bass + arp;
                }

                // Mix active SFX voices
                synchronized (lock) {
                    Iterator<Voice> it = voices.iterator();
                    while (it.hasNext()) {
                        Voice v = it.next();
                        sample += v.nextSample(dt, rng);
                        if (v.isFinished()) {
                            it.remove();
                        }
                    }
                }

                // Soft clip to prevent harsh distortion
                if (sample > 0.95) sample = 0.95;
                if (sample < -0.95) sample = -0.95;
                short val = (short) (sample * 32767);
                pcm[i * 2] = (byte) (val & 0xFF);
                pcm[i * 2 + 1] = (byte) ((val >>> 8) & 0xFF);
            }

            if (line != null && line.isOpen()) {
                line.write(pcm, 0, pcm.length);
            }
        }
    }

    @Override
    public void close() {
        running = false;
        if (mixerThread != null) {
            try {
                mixerThread.join(250);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
        if (line != null) {
            try {
                line.stop();
                line.flush();
                line.close();
            } catch (Exception ignored) {
                // Best-effort cleanup
            }
            line = null;
        }
        available = false;
    }
}
