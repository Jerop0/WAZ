#!/usr/bin/env python3
"""Build app/src/main/res/raw/wa_chime.ogg, the app's own notification tone.

Two rising bell notes (A5, then E6), one and a half seconds in all: clear enough to be heard across a room, soft at
its start and end so it does not startle, and too short to distract. Made here from sine waves, so nobody else's
sound is used. Needs numpy and ffmpeg.

Usage: python3 tools/audio/build_chime.py
"""
import subprocess
from pathlib import Path

import numpy as np

RATE = 44100
SECONDS = 1.5
OUT = Path(__file__).resolve().parents[2] / "app/src/main/res/raw/wa_chime.ogg"
# (frequency, start) and the bell's partials: (multiple, loudness, how fast it fades)
NOTES = [(880.0, 0.0), (1318.51, 0.26)]
PARTIALS = [(1.0, 1.0, 3.2), (2.0, 0.42, 4.6), (3.0, 0.20, 6.5), (4.2, 0.08, 9.0)]


def chime() -> np.ndarray:
    t = np.arange(int(RATE * SECONDS)) / RATE
    out = np.zeros_like(t)
    for freq, start in NOTES:
        local = np.clip(t - start, 0, None)
        attack = np.clip(local / 0.008, 0, 1)
        for multiple, level, decay in PARTIALS:
            out += np.sin(2 * np.pi * freq * multiple * local) * level * np.exp(-decay * local) * attack * (t >= start)
    out *= np.clip((SECONDS - t) / 0.25, 0, 1)  # ends in silence, never with a click
    out = np.tanh(1.6 * out / np.abs(out).max())  # fuller at the same peak
    return 0.89 * out / np.abs(out).max()


if __name__ == "__main__":
    OUT.parent.mkdir(parents=True, exist_ok=True)
    pcm = (chime() * 32767).astype("<i2").tobytes()
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-f", "s16le", "-ar", str(RATE), "-ac", "1", "-i", "-",
                    "-c:a", "libvorbis", "-q:a", "6", "-map_metadata", "-1", str(OUT)], input=pcm, check=True)
    print(OUT.name, OUT.stat().st_size, "bytes")
