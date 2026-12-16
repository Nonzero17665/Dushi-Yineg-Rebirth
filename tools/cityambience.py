#!/usr/bin/env python3
"""Programmatic city ambience loop for the city dimension.

Generates a seamless 20 s loop: low traffic rumble, a soft mid-band hum and a few
distant traffic swells, plus two very quiet horn blips.  Only numpy + ffmpeg are
needed.  The OGG is consumed by the client; the server only registers the sound
event.

Run:  python tools/cityambience.py
"""
from __future__ import annotations

import shutil
import subprocess
import wave
from pathlib import Path

import numpy as np

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "src/main/resources/assets/dushiyineng/sounds"
WORK = ROOT / "build/sound-work"
SR = 44100
DURATION = 20.0
RNG = np.random.default_rng(20261216)


def filtered_noise(seconds: float, low: float, high: float, seed: int) -> np.ndarray:
    """Periodic band-limited noise: generated in the frequency domain so the
    first and last sample line up and the loop has no seam."""
    n = int(SR * seconds)
    rng = np.random.default_rng(seed)
    spectrum = np.fft.rfft(rng.standard_normal(n))
    freqs = np.fft.rfftfreq(n, 1.0 / SR)
    band = (freqs >= low) & (freqs <= high)
    spectrum[~band] = 0.0
    # soft band edges to avoid ringing
    for edge, width in ((low, 40.0), (high, 120.0)):
        if edge > 0:
            ramp = np.clip(1.0 - np.abs(freqs - edge) / width, 0.0, 1.0)
            spectrum = np.where(band, spectrum * ramp, spectrum)
    out = np.fft.irfft(spectrum, n)
    return out / (np.max(np.abs(out)) or 1.0)


def swell(seconds: float, envelope: np.ndarray, low: float, high: float, seed: int) -> np.ndarray:
    n = int(SR * seconds)
    env = np.zeros(n)
    env[:len(envelope)] = envelope[:n]
    return filtered_noise(seconds, low, high, seed) * env


def smooth_swell(seconds: float, start: float, length: float, peak: float = 1.0) -> np.ndarray:
    n = int(SR * seconds)
    env = np.zeros(n)
    s0 = int(start * SR)
    ln = min(n - s0, int(length * SR))
    if ln <= 0:
        return env
    t = np.linspace(0.0, 1.0, ln)
    env[s0:s0 + ln] = peak * np.sin(np.pi * t) ** 2
    return env


def horn(seconds: float, start: float, length: float, notes: tuple[float, ...], gain: float) -> np.ndarray:
    n = int(SR * seconds)
    out = np.zeros(n)
    s0 = int(start * SR)
    ln = min(n - s0, int(length * SR))
    if ln <= 0:
        return out
    t = np.arange(ln) / SR
    t /= max(1e-6, length)
    env = np.sin(np.pi * t) ** 2
    for i, freq in enumerate(notes):
        # second note starts slightly later for a two-tone horn
        offset = int(SR * length * (0.22 * i))
        part = np.zeros(ln)
        seg = ln - offset
        if seg <= 0:
            continue
        tt = np.arange(seg) / SR
        wave_ = 0.55 * np.sin(2 * np.pi * freq * tt) + 0.25 * np.sin(2 * np.pi * freq * 2 * tt)
        part[offset:] = wave_
        out[s0:s0 + ln] += part * env * gain
    return out


def main() -> None:
    ffmpeg = shutil.which("ffmpeg")
    if not ffmpeg:
        raise SystemExit("ffmpeg not found in PATH")
    OUT.mkdir(parents=True, exist_ok=True)
    WORK.mkdir(parents=True, exist_ok=True)

    seconds = DURATION
    # low rumble: traffic far away
    rumble = filtered_noise(seconds, 35.0, 210.0, 1)
    t = np.arange(int(SR * seconds)) / SR
    # slow breathing, periodic over the 20 s loop
    rumble *= 0.22 + 0.08 * np.sin(2 * np.pi * t / seconds * 2.0)
    # mid band "city air"
    air = filtered_noise(seconds, 240.0, 1100.0, 2) * (0.035 + 0.012 * np.sin(2 * np.pi * t / seconds * 3.0))
    # three distant traffic swells (windowed; exactly zero at the loop seam)
    traffic = (swell(seconds, smooth_swell(seconds, 2.0, 5.0, 1.0), 180.0, 900.0, 3)
               + swell(seconds, smooth_swell(seconds, 9.5, 4.0, 0.8), 160.0, 800.0, 4)
               + swell(seconds, smooth_swell(seconds, 15.0, 3.5, 0.7), 200.0, 950.0, 5)) * 0.075
    # two very quiet two-tone horn blips, mixed low into the distance
    horn_audio = horn(seconds, 5.4, 0.42, (311.0, 370.0), 0.045)
    horn_audio += horn(seconds, 16.4, 0.34, (294.0, 349.0), 0.035)

    mono = rumble + air + traffic + horn_audio
    mono = mono / (np.max(np.abs(mono)) or 1.0) * 0.72

    # subtle stereo width: decorrelate the upper layers slightly
    left = mono + 0.03 * filtered_noise(seconds, 300.0, 1400.0, 11)
    right = mono + 0.03 * filtered_noise(seconds, 300.0, 1400.0, 12)
    stereo = np.stack([left, right], axis=1)
    stereo = np.clip(stereo, -1.0, 1.0)
    stereo = (stereo * 32767.0).astype("<i2")
    wav = WORK / "city_ambience.wav"
    with wave.open(str(wav), "wb") as handle:
        handle.setnchannels(2)
        handle.setsampwidth(2)
        handle.setframerate(SR)
        handle.writeframes(stereo.tobytes())
    ogg = OUT / "city_ambience.ogg"
    subprocess.run([ffmpeg, "-y", "-loglevel", "error", "-i", str(wav),
                    "-c:a", "libvorbis", "-q:a", "4", str(ogg)], check=True)
    print(f"city_ambience: {seconds:.0f}s  {ogg.stat().st_size / 1024:.1f} KB")


if __name__ == "__main__":
    main()
