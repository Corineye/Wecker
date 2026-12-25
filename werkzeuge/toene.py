"""Erzeugt die eingebauten Wecktöne (eigene Klänge, keine fremden Samples).

Aufruf: python3 werkzeuge/toene.py   (braucht numpy und ffmpeg)
"""
import pathlib
import subprocess

import numpy as np

SR = 44100
ZIEL = pathlib.Path(__file__).resolve().parent.parent / "app/src/main/res/raw"


def hz(note):
    return 440.0 * 2 ** ((note - 69) / 12)


def klang(f, dauer, teiltoene, anschlag=0.004):
    t = np.arange(int(SR * dauer)) / SR
    y = sum(a * np.exp(-t * d) * np.sin(2 * np.pi * f * m * t) for m, a, d in teiltoene)
    return y * np.minimum(1, t / anschlag) * np.minimum(1, (dauer - t) / 0.02)


GLOCKE = [(1, 1, 1.6), (2.0, .5, 2.4), (2.76, .35, 3.5), (5.4, .18, 6), (0.5, .3, 1.2)]
HOLZ = [(1, 1, 7), (3.93, .35, 16), (9.2, .1, 30)]
WEICH = [(1, 1, 1.1), (2, .22, 1.8), (3, .08, 2.6)]


def stueck(laenge, noten, teiltoene, dauer, anschlag=0.004):
    """Setzt Noten in eine Schleife; Ausklänge laufen am Anfang weiter (nahtlos)."""
    n = int(SR * laenge)
    y = np.zeros(n)
    for zeit, note, laut in noten:
        k = laut * klang(hz(note), dauer, teiltoene, anschlag)
        idx = (int(zeit * SR) + np.arange(len(k))) % n
        np.add.at(y, idx, k)
    return y


def piep(laenge, zeiten, f, dauer):
    y = np.zeros(int(SR * laenge))
    t = np.arange(int(SR * dauer)) / SR
    huelle = np.minimum(1, np.minimum(t, dauer - t) / 0.004)
    k = huelle * sum(np.sin(2 * np.pi * f * m * t) / m for m in (1, 3, 5))
    for z in zeiten:
        i = int(z * SR)
        y[i:i + len(k)] += k
    return y


def speichern(name, y):
    y = np.tanh(1.3 * y / np.abs(y).max()) / np.tanh(1.3) * 0.9
    ZIEL.mkdir(parents=True, exist_ok=True)
    subprocess.run(
        ["ffmpeg", "-y", "-loglevel", "error", "-f", "s16le", "-ar", str(SR), "-ac", "1", "-i", "-",
         "-c:a", "libvorbis", "-q:a", "4", "-map_metadata", "-1", str(ZIEL / f"{name}.ogg")],
        input=(y * 32767).astype("<i2").tobytes(), check=True)


speichern("ton_klassisch", piep(1.0, [0, .125, .25, .375], 2048, .07))
speichern("ton_glocken", stueck(
    6.4, [(0, 72, 1), (.8, 76, .8), (1.6, 79, .8), (2.4, 84, .9), (3.2, 79, .7), (4.0, 76, .7), (4.8, 74, .8)],
    GLOCKE, 3.2))
speichern("ton_holz", stueck(
    3.2, [(0, 69, 1), (.2, 72, .7), (.4, 76, .8), (.8, 81, 1), (1.2, 76, .7), (1.6, 67, 1), (1.8, 71, .7),
          (2.0, 74, .8), (2.4, 79, 1), (2.8, 74, .7)], HOLZ, .8))
speichern("ton_sanft", stueck(
    9.6, [(0, 60, .8), (.1, 67, .6), (1.6, 72, .6), (2.4, 76, .5), (3.2, 57, .8), (3.3, 64, .6), (4.8, 72, .6),
          (5.6, 74, .5), (6.4, 53, .8), (6.5, 60, .6), (8.0, 69, .6), (8.8, 67, .5)], WEICH, 4.0, .05))
speichern("ton_dringend", piep(1.2, [0, .1, .2, .6, .7, .8], 1480, .06) + piep(1.2, [.05, .15, .25, .65, .75, .85], 1976, .05))
