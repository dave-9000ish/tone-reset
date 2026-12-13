# ToneReset

An Android (Kotlin + Jetpack Compose) sound-therapy app implementing **Acoustic Coordinated Reset (CR) Neuromodulation** and **Notched Pink Noise** for tonal tinnitus, with independent Left/Right pitch matching and per-tone loudness calibration.

## Features

- **Acoustic CR Neuromodulation (`48 kHz` stereo float PCM):**
  - **Classic Tass (2012)** tone spacing (`0.766×`, `0.90×`, `1.10×`, `1.40× fT`) and **ERB Scale (2019)** symmetric `±1, ±2 ERB` spacing.
  - Randomized 4-tone permutations in a **3-ON / 2-OFF** cadence (configurable `1.0–2.0 Hz` cycle rate) with `15 ms` raised-cosine (Hann) fade-in/fade-out envelopes.
- **Notched Pink Noise:**
  - Independent Left/Right 7-stage pink noise generators with cascaded RBJ biquad band-stop (notch) filters centered on each ear's target frequency (`0.5` or `1.0` octave width).
- **Per-Ear Pitch Matching (`Tune`):**
  - Logarithmic `200 Hz – 14,000 Hz` tuner with `±10 Hz / ±100 Hz` nudges, independent Left/Right isolation or linked pitch, dedicated audition loudness slider, and `½× / 1× / 2×` octave-confusion check.
- **Per-Tone Loudness Calibration (`Calibrate`):**
  - Independent Left/Right dB trim (`-24 dB` to `+12 dB`) for each of `f1–f4` with per-tone auditioning, `Flat (0 dB)` and `Left HF Boost` presets, plus Notched Noise L/R balance.
- **Background Playback & Tracking (`Log`):**
  - `mediaPlayback` foreground service with ongoing notification controls, audio-focus handling, automatic pause on headphone disconnect, session timer, and daily loudness/annoyance check-ins with a trend chart.

## Building

Requires **Android SDK 35** (`minSdk = 26`, `targetSdk = 35`) and **JDK 17 or 21** (Gradle `8.11.1`, AGP `8.7.3`).

```bash
gradle testDebugUnitTest assembleDebug
```

## Disclaimer

ToneReset is a personal experimental sound-therapy tool, not a medical device. Keep listening volumes soft (just comfortably audible), and consult an audiologist or ENT specialist for sudden-onset, unilateral, or pulsatile tinnitus.
