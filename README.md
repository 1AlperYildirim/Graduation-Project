# Kensai — Post-Earthquake Survival & Rescue App

Kensai is an Android app that turns a phone into a survival and rescue-coordination
device for the period right after an earthquake, when cellular networks and internet
access are typically unavailable.

This repo contains the **Android client**. The companion AI navigation backend lives in
a separate repo: **[kensai-server](../kensai-server)**.

## Features

- **Hardware hub pairing** — connects to a custom BLE hub over a self-designed GATT
  protocol (telemetry, SOS, status, messaging characteristics)
- **Offline mesh fallback** — Wi-Fi Direct phone-to-phone relay used when the hub is
  unreachable, forwarding messages to the nearest working hub
- **NFC medical ID** — tap-to-share encrypted medical info (blood type, allergies)
  between rescuers and survivors, no internet required
- **Acoustic Sonar** — inaudible FMCW chirp + Goertzel/STFT analysis via the phone's
  mic/speaker to detect breathing of an unconscious person
- **Audio Triangulation** — stereo TDOA (cross-correlation) to estimate the direction
  of a scream, whistle, or clap from a trapped victim
- **Entombment Detector** — multi-sensor fusion (motion, light, GPS, barometer) to
  flag a likely buried/trapped state
- **SOS button**, family safe-status tracking, and safe-zone/assembly-point navigation
  (pulls routes from the Kensai navigation server)

## Tech Stack

Kotlin · Jetpack Compose · Android Bluetooth LE (GATT) · Wi-Fi P2P (Wi-Fi Direct) ·
NFC/NDEF

## Hardware

The app is designed to pair with a custom Kensai hardware hub (ESP32 + GPS + barometer
+ seismic sensor + IMU). Hub firmware is **not** part of this repository.

## Setup

1. Open in Android Studio (Kotlin, Jetpack Compose).
2. Required runtime permissions: `BLUETOOTH_SCAN`, `BLUETOOTH_CONNECT`,
   `ACCESS_FINE_LOCATION`, `RECORD_AUDIO`, NFC.
3. Point the navigation-request calls at your running instance of
   [kensai-server](../kensai-server) (see that repo for the `/analyze` endpoint URL).

## Status / Roadmap

A few features are scaffolded but not fully wired end-to-end yet:

- **Voice-command control** — command list/data model and a help screen exist; no
  speech-recognition engine is connected yet.
- **Seismic Morse-code transceiver** — the tap-out/detect logic (vibrator TX,
  accelerometer RX) is implemented as a standalone class but not yet linked into the
  app's UI flow.

## License

Graduation project, Bilkent University — Computer Engineering."# Graduation-Project" 
