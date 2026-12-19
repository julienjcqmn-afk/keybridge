# Keybridge

CDJ key → MIDI CC (user request 2026-12-18). Two forms, same logic:
- Mac app (Java 21, beat-link 8.0.0, CoreMIDI4J), built on GitHub (public repo julienjcqmn-afk/keybridge, macos-15-intel,
  self-test `--selftest`), `./publish.sh` → ~/projects/hub/site/keybridge (/hub/keybridge/, personal install line).
- Beat Link Trigger trigger: blt/*.clj → `python3 blt/make.py` → blt/Keybridge.bltx (CI checks it is up to date).
Defaults: key CC 20, scale CC 21, channel 1, key values spread over 0-127 (12 keys, from C; for Antares Auto-Tune Realtime in UAD, CCs assigned in its Preferences), major 0 / minor 1 (user said CC 20/21; values unconfirmed).
Keys.java and blt/setup.clj must parse the same way (Classic "Am"/"F#m" and Alphanumeric "8A").
Test locally with the maven:3.9-eclipse-temurin-21 image (volume keybridge-m2). Never tested against real CDJs here.
