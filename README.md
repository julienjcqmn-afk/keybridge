# Keybridge

Reads the key of the track on Pioneer CDJs (Pro DJ Link, via the Beat Link library) and sends it as MIDI CC:
key on CC 20, scale on CC 21 (adjustable). For Ableton and the plug-ins in it.

- `src/`: the Mac app (Java 21 + Swing, packaged with jpackage). `Keybridge --selftest` checks it without a window.
- `blt/`: the same as a Beat Link Trigger trigger. Edit the `.clj` files, then run `blt/make.py` to rebuild `Keybridge.bltx`.
- CI builds the app on macOS; `./publish.sh` puts it on the hub.

See LICENSE and THIRD-PARTY.txt.
