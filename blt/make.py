#!/usr/bin/env python3
"""Builds blt/Keybridge.bltx (a Beat Link Trigger trigger export) from the .clj files next to it."""
from pathlib import Path

here = Path(__file__).parent

def edn(s: str) -> str:
    return '"' + s.replace("\\", "\\\\").replace('"', '\\"').replace("\n", "\\n") + '"'

exprs = {k: (here / f"{k}.clj").read_text() for k in ("setup", "tracked", "activation")}
out = f"""{{:beat-link-trigger-export "8.0.0",
 :item {{:comment "Keybridge: key to MIDI CC 20 (key) and CC 21 (scale)",
        :players #beat_link_trigger.util.PlayerChoice{{:number 0}},
        :outputs #beat_link_trigger.util.MidiChoice{{:full-name "CoreMIDI4J - IAC Driver Bus 1"}},
        :message "Custom",
        :note 1,
        :channel 1,
        :enabled "Always",
        :send true,
        :bar true,
        :start "Start",
        :start-stop false,
        :stop true,
        :expressions {{:setup {edn(exprs["setup"])},
                      :tracked {edn(exprs["tracked"])},
                      :activation {edn(exprs["activation"])}}}}}}}
"""
(here / "Keybridge.bltx").write_text(out)
print("wrote", here / "Keybridge.bltx")
