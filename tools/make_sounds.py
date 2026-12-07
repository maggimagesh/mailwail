"""Builds MailWail's alarm sounds from scratch (no samples, no licences needed).

Run: python3 tools/make_sounds.py   (needs numpy). Writes app/src/main/res/raw/*.wav
Each sound is a short clip that loops seamlessly while the alarm rings.
"""
import os
import wave
import numpy as np

RATE = 22050
OUT = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "res", "raw")


def write(name, samples):
    samples = samples / max(1e-9, np.max(np.abs(samples))) * 0.92
    data = (samples * 32767).astype("<i2").tobytes()
    with wave.open(os.path.join(OUT, name + ".wav"), "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(RATE)
        w.writeframes(data)


def tone(freq_curve, harmonics=(1.0, 0.5, 0.3, 0.2)):
    phase = 2 * np.pi * np.cumsum(freq_curve) / RATE
    return sum(a * np.sin((i + 1) * phase) for i, a in enumerate(harmonics))


def fade(x, ms=8):
    n = int(RATE * ms / 1000)
    env = np.ones_like(x)
    env[:n] = np.linspace(0, 1, n)
    env[-n:] = np.linspace(1, 0, n)
    return x * env


def siren():
    # Two full up-and-down sweeps between 650 and 1450 Hz; ends where it starts so it loops cleanly.
    t = np.arange(int(RATE * 3.0)) / RATE
    f = 1050 - 400 * np.cos(2 * np.pi * t / 1.5)
    return tone(f)


def air_horn():
    # Three loud pulses of a detuned chord, then a short gap.
    parts = []
    for dur, gap in ((0.45, 0.12), (0.45, 0.12), (1.1, 0.5)):
        n = int(RATE * dur)
        t = np.arange(n) / RATE
        chord = sum(np.sign(np.sin(2 * np.pi * f * t)) * 0.35 + np.sin(2 * np.pi * f * t)
                    for f in (349.0, 440.0, 523.0, 524.5))
        parts.append(fade(chord, 15))
        parts.append(np.zeros(int(RATE * gap)))
    return np.concatenate(parts)


def rooster():
    # A synthetic "cock-a-doodle-doo": four notes with rising and falling glides.
    notes = [(0.16, 900, 1150), (0.14, 1150, 1000), (0.22, 1000, 1350), (0.75, 1350, 820)]
    parts = []
    for dur, f0, f1 in notes:
        n = int(RATE * dur)
        f = np.linspace(f0, f1, n)
        vib = 1 + 0.03 * np.sin(2 * np.pi * 28 * np.arange(n) / RATE)
        parts.append(fade(tone(f * vib, (1.0, 0.7, 0.45, 0.3, 0.2)), 12))
        parts.append(np.zeros(int(RATE * 0.03)))
    parts.append(np.zeros(int(RATE * 0.9)))
    return np.concatenate(parts)


if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    write("siren", siren())
    write("air_horn", air_horn())
    write("rooster", rooster())
    print("wrote", sorted(os.listdir(OUT)))
