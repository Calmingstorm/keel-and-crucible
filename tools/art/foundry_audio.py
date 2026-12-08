"""Independent, sample-free foundry effects. Optional authoring tool, not a build step.

Run from the repository root with Python 3, NumPy and ffmpeg/libvorbis.
Each specification is (Vorbis rate, PCM frames, voice, pitch, repetition Hz).
Only timing and playback format were retained from the retired recordings.
"""

from pathlib import Path
import subprocess
import zlib

import numpy as np

SOUNDS = Path("src/main/resources/assets/gtceu/sounds")
SPEC = {
    "arc": (48000, 144921, "electric", 85, 7),
    "assembler": (44100, 89522, "ratchet", 216, 4),
    "bath": (44100, 160707, "water", 300, 6),
    "boiler": (44100, 141138, "steam", 115, 1.7),
    "centrifuge": (44100, 88772, "rotor", 166, 4.5),
    "chainsaw": (48000, 51913, "rasp", 114, 11),
    "chemical": (44100, 177889, "water", 460, 9),
    "combustion": (44100, 25805, "engine", 69, 9),
    "compressor": (44100, 70201, "engine", 84, 4),
    "computation": (96000, 369498, "logic", 364, 6),
    "cooling": (44100, 139689, "steam", 170, 3),
    "cut": (48000, 167468, "rasp", 410, 2.6),
    "drill": (48000, 53602, "rotor", 329, 12),
    "electrolyzer": (44100, 17170, "electric", 210, 5),
    "file": (44100, 39710, "rasp", 490, 2),
    "fire": (48000, 77430, "steam", 60, 6),
    "forge_hammer": (44100, 29023, "strike", 157, 1),
    "furnace": (44100, 87155, "steam", 74, 1.3),
    "jet_engine": (44100, 8823, "rotor", 540, 4),
    "macerator": (44100, 38291, "rasp", 126, 9),
    "metal_pipe": (48000, 72975, "strike", 372, 1),
    "miner": (48000, 148930, "ratchet", 89, 3.7),
    "mixer": (44100, 62118, "rotor", 121, 2.7),
    "mortar": (44100, 51812, "rasp", 190, 2.5),
    "motor": (44100, 64704, "rotor", 89, 5),
    "plunger": (44100, 27498, "water", 122, 3.6),
    "portable_scanner": (44100, 14232, "logic", 655, 9),
    "portal_closing": (48000, 33953, "fall", 590, 1),
    "portal_opening": (48000, 44209, "rise", 236, 1),
    "pump": (44100, 64027, "water", 187, 2.2),
    "replicator": (48000, 70121, "logic", 246, 4),
    "saw": (44100, 33007, "rasp", 176, 2.4),
    "science": (48000, 48100, "logic", 575, 4.5),
    "screwdriver": (44100, 19823, "ratchet", 445, 7),
    "soft_hammer": (44100, 6656, "strike", 96, 1),
    "spray_can": (48000, 6164, "steam", 380, 2),
    "sus": (44100, 1826952, "night_shift", 97, 1),
    "turbine": (44100, 81220, "rotor", 193, 6.5),
    "wirecutter": (44100, 8188, "ratchet", 590, 8),
    "wrench": (44100, 17872, "ratchet", 316, 7),
}


def render(name, rate, frames, voice, pitch, speed):
    t = np.arange(frames) / rate
    u = t * rate / frames
    tau = 2 * np.pi
    rng = np.random.default_rng(zlib.crc32(name.encode()))
    noise = rng.standard_normal(frames)
    air = np.convolve(noise, np.ones(15) / 5, "same")
    spin = tau * pitch * t + 0.55 * np.sin(tau * speed * t)
    pulse = (1 + np.cos(tau * speed * t)) * 0.5
    carrier = np.sin(spin) + 0.31 * np.sin(2 * spin) + 0.12 * np.sin(4 * spin)
    if voice == "rotor":
        a = carrier * (0.45 + 0.35 * pulse) + air * 0.09
    elif voice == "engine":
        a = (0.6 * carrier + air * 0.35) * (0.22 + pulse**3)
    elif voice == "electric":
        a = (0.3 * np.sin(2 * spin) + 0.35 * noise + 0.24 * np.sign(np.sin(spin))) * (0.1 + pulse**7)
    elif voice == "rasp":
        a = (air * 0.5 + 0.3 * np.sin(spin + 1.2 * np.sin(3.6 * spin))) * (0.15 + pulse)
    elif voice == "steam":
        a = air * (0.35 + 0.23 * pulse) + carrier * 0.13
    elif voice == "water":
        a = air * 0.09 + 0.7 * np.sin(spin + 6 * np.sin(tau * speed * t)) * pulse**5
    elif voice == "ratchet":
        dt = np.remainder(t * speed, 1) / speed
        a = np.exp(-dt * 37) * (carrier + 0.7 * air)
    elif voice == "strike":
        a = sum(
            np.sin(tau * pitch * ratio * t) * w * np.exp(-t * decay)
            for ratio, w, decay in [(1, 0.8, 5), (2.71, 0.52, 9), (4.12, 0.3, 14), (7.23, 0.2, 25)]
        )
        a += 0.6 * air * np.exp(-t * 55)
    elif voice == "logic":
        freq = pitch * np.take([1.0, 1.41, 1.12, 1.79, 1.33], (t * speed).astype(int) % 5)
        a = np.sin(tau * np.cumsum(freq) / rate) * (0.1 + pulse**2) + air * 0.04
    elif voice in ("rise", "fall"):
        freq = pitch * (1 + (1.9 * u if voice == "rise" else -0.8 * u))
        phase = tau * np.cumsum(freq) / rate
        a = np.sin(phase + 0.8 * np.sin(2.31 * phase)) * np.sin(np.pi * u) + air * 0.13
    elif voice == "night_shift":
        # A dock at night: ventilation comes up, the hoist passes, a signal echoes, machinery winds down.
        a = air * 0.10 + carrier * 0.24 * (1 - np.cos(tau * u))
        for onset in (3.1, 7.7, 8.2, 16.6, 21.1, 31.3, 36.8):
            dt = np.maximum(0, t - onset)
            a += (
                (dt > 0)
                * np.exp(-dt * 2.2)
                * (0.35 * np.sin(tau * 287 * dt) + 0.15 * np.sin(tau * 793 * dt))
            )
        a += np.sin(spin * 1.73 + 13 * np.sin(tau * u)) * 0.18 * np.sin(np.pi * u) ** 6
        a *= np.minimum(1, t / 1.3) * np.minimum(1, (1 - u) * 14)
    else:
        raise ValueError(voice)
    a *= np.minimum(1, t / 0.006) * np.minimum(1, (frames / rate - t) / 0.012)
    gain = min(0.65 / np.max(np.abs(a)), 0.15 / np.sqrt(np.mean(a * a)))
    return (a * gain).astype("<f4").tobytes()


if __name__ == "__main__":
    for name, spec in SPEC.items():
        subprocess.run(
            [
                "ffmpeg",
                "-loglevel",
                "error",
                "-y",
                "-f",
                "f32le",
                "-ar",
                str(spec[0]),
                "-ac",
                "1",
                "-i",
                "pipe:0",
                "-map_metadata",
                "-1",
                "-c:a",
                "libvorbis",
                "-q:a",
                "4",
                "-fflags",
                "+bitexact",
                "-flags:a",
                "+bitexact",
                str(SOUNDS / (name + ".ogg")),
            ],
            input=render(name, *spec),
            check=True,
        )
