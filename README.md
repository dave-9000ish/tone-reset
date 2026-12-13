# ToneReset

An Android (Kotlin + Jetpack Compose) sound-therapy app implementing **Acoustic Coordinated Reset (CR) Neuromodulation** and **Notched Pink Noise** for tonal tinnitus, with independent Left/Right pitch matching and per-tone loudness calibration.

## How It Works & Clinical Evidence

- **What it does:**
  - **Acoustic Coordinated Reset (CR) Neuromodulation** plays 4 pure tones bracketing your tinnitus pitch (`fT`) in randomized 3-ON / 2-OFF cycles (~1.5 Hz), designed to disrupt pathological neural synchrony in the auditory cortex.
  - **Notched Pink Noise** (inspired by Tailor-Made Notched Music Training / TMNMT) filters out a narrow band around `fT` so adjacent frequencies stimulate lateral inhibition.
- **Early positive pilot study (Tass et al., 2012 — *RESET*):** A small, single-blind proof-of-concept trial (*n* = 63) reported significant reductions in perceived loudness and Tinnitus Questionnaire scores alongside EEG changes (later refined mathematically with ERB spacing in Tass, Silchenko & Popelka, 2019).
- **Larger independent trial showing no effect (Hoare/Hall et al. — *RESET2*):** A larger, independent, double-blind UK NIHR randomized controlled trial found **no statistically significant difference** between active Acoustic CR and a placebo sound control at 12 weeks (*p* = 0.85).
- **Bottom line / Clinical consensus:** Systematic reviews and bodies such as NICE rate the overall evidence quality as **low / inconclusive**. The approach is safe and well-tolerated when played softly, and some individuals report relief, but clinical benefit is **unproven and potentially marginal** (or placebo-driven). Intended for **tonal** tinnitus only.

## Features

- **Acoustic CR Neuromodulation (`48 kHz` stereo float PCM):**
  - **Classic Tass (2012)** tone spacing (`0.766×`, `0.90×`, `1.10×`, `1.40× fT`) and **ERB Scale (2019)** symmetric `±1, ±2 ERB` spacing.
  - Randomized 4-tone permutations in a **3-ON / 2-OFF** cadence (configurable `1.0–2.0 Hz` cycle rate) with `15 ms` raised-cosine (Hann) fade-in/fade-out envelopes.
- **Notched Pink Noise:**
  - Independent Left/Right 7-stage pink noise generators with cascaded RBJ biquad band-stop (notch) filters centered on each ear's target frequency (`0.5` or `1.0` octave width).
- **Per-Ear Pitch Matching (`Tune`):**
  - **Guided A/B Pitch Match:** User-paced 2AFC pairwise comparison (`Tone 1` vs `Tone 2`, plus `"Right in between"` and `"Can't hear Tone 2"`), optional contralateral ear playback, blinded exact-octave check, and multi-pass repeatability averaging.
  - Manual logarithmic `200 Hz – 14,000 Hz` tuner with `±10 Hz / ±100 Hz` nudges, independent Left/Right isolation or linked pitch, dedicated audition loudness slider, and `½× / 1× / 2×` octave-confusion check.
- **Per-Tone Loudness Calibration (`Calibrate`):**
  - **Guided Loudness Calibration:** Two-stage flow for Left/Right centering across `f1–f4` and cross-tone equal-loudness balancing (`1 dB` / `2 dB` steps) while keeping L/R differentials locked.
  - Manual Left/Right dB trim (`-24 dB` to `+12 dB`) with per-tone auditioning, `Flat (0 dB)` and `Left HF Boost` presets, plus Notched Noise L/R balance.
- **Background Playback & Tracking (`Log`):**
  - `mediaPlayback` foreground service with ongoing notification controls, audio-focus handling, automatic pause on headphone disconnect, session timer, daily loudness/annoyance check-ins with a trend chart, and an optional **Objective Loudness Match (`dB SL`)** using the Henry & Meikle ascending threshold-to-match protocol.
- **Web Companion, Encrypted Sync & Anonymous Trial Study:**
  - Cross-platform web companion at [`https://tonereset.9000ish.uk`](https://tonereset.9000ish.uk).
  - **E2E Encrypted Sync:** Optional `TR-...` Sync Codes derive 256-bit `AES-GCM` keys via `HKDF-SHA256` on-device so encrypted vaults sync between Android and the web companion without exposing plaintext data to the server.
  - **Strictly Anonymous UK/EU Trial Study & Exports:** Optional opt-in contributes coarse (`100 Hz` bucketed, `day_offset`-only) outcome metrics to **Community Aggregate Outcomes** (with one-tap study deletion), alongside local JSON/CSV export via the Android Share Sheet.

## Building

Requires **Android SDK 35** (`minSdk = 26`, `targetSdk = 35`) and **JDK 17 or 21** (Gradle `8.11.1`, AGP `8.7.3`).

```bash
gradle testDebugUnitTest assembleDebug
```

## Disclaimer

ToneReset is a personal experimental sound-therapy tool, not a medical device. Keep listening volumes soft (just comfortably audible), and consult an audiologist or ENT specialist for sudden-onset, unilateral, or pulsatile tinnitus.
