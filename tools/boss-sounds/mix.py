"""Mixes the sounds of a boss from recorded samples.

Run: blender -b --factory-startup --python mix.py -- <boss> <folder with the unpacked sample packs>

<boss> is a file next to this one, such as twins.py. It has POOLS, lists of recordings of one kind, and SOUNDS with a
recipe for every sound: name: (level, variants, room, layers). A layer is (start in seconds, level, pool, speed, options):
low and high cut the pitch range, long ends it after that many seconds, slow lets it begin softly, back plays it
backwards, and keep leaves the quiet beginning of a recording in place. Blender only reads and writes the audio files.
The sounds are mono, so that Minecraft places them in the world, and other bosses keep theirs in sounds.json.
"""
import importlib.util
import json
import sys
import zlib
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

import aud
import numpy as np

RATE = 44100
HERE = Path(__file__).resolve().parent
OUT = HERE.parents[1] / "src/main/pack/assets/aether"
BOSS, PACKS = sys.argv[sys.argv.index("--") + 1], Path(sys.argv[sys.argv.index("--") + 2])
spec = importlib.util.spec_from_file_location("recipe", HERE / f"{BOSS}.py")
recipe = importlib.util.module_from_spec(spec)
spec.loader.exec_module(recipe)


def limited(wave, low, high):
    spectrum, pitch = np.fft.rfft(wave), np.fft.rfftfreq(len(wave), 1 / RATE)
    return np.fft.irfft(spectrum / np.sqrt(1 + (low / np.maximum(pitch, 1)) ** 6) / np.sqrt(1 + (pitch / high) ** 6), len(wave))


def sample(name):
    """The recording without the silence around it, at full level."""
    folder, file = name.split("/", 1)
    found = [p for p in sorted((PACKS / folder).rglob("*")) if p.stem == file and "__MACOSX" not in p.parts and p.suffix in (".ogg", ".wav", ".mp3", ".flac")]
    if not found:
        raise SystemExit(f"{name} is missing in {PACKS}")
    sound = aud.Sound.file(str(found[0]))
    wave = np.asarray(sound.data(), float).mean(1)
    wave = np.interp(np.arange(0, len(wave) - 1, sound.specs[0] / RATE), np.arange(len(wave)), wave)
    wave -= wave.mean()
    level = np.convolve(np.abs(wave), np.ones(200) / 200, "same")
    loud = np.flatnonzero(level > level.max() * .03)
    wave = wave[max(0, loud[0] - 60):loud[-1] + 400]
    return wave / np.abs(wave).max()


def layer(name, speed, low=40, high=11000, long=None, slow=.0015, back=False, keep=False):
    wave = SAMPLES[name]
    if back:
        wave = wave[::-1]
    elif slow < .02 and not keep:
        # Recordings build up slowly, but a blow has to be heard in its own moment.
        peak = int(np.argmax(np.convolve(np.abs(wave), np.ones(300) / 300, "same")))
        wave, slow = wave[max(0, peak - int(.09 * RATE * speed)):], .012 if peak > .09 * RATE * speed else slow
    # A faster recording folds its highest tones down, so they go first.
    wave = np.interp(np.arange(0, len(wave) - 1, speed), np.arange(len(wave)), limited(wave, 20, 20000 / max(1, speed)))
    wave = limited(wave, low, high)
    if long:
        wave = wave[-int(long * RATE):].copy() if back else wave[:int(long * RATE)].copy()
        if not back:
            end = max(1, int(len(wave) * .5))
            wave[-end:] *= np.cos(np.linspace(0, np.pi / 2, end)) ** 2
    begin = min(len(wave), int(slow * RATE))
    wave[:begin] *= np.linspace(0, 1, begin)
    end = min(len(wave), 500)
    wave[-end:] *= np.linspace(1, 0, end)
    return wave / max(1e-6, np.abs(wave).max())


def room(wave, share):
    """A hall, so that the layers sound like one place."""
    if not share:
        return wave
    long = int(RATE * (.4 + share * 2.2))
    tail = np.random.default_rng(7).normal(size=long) * np.exp(-np.arange(long) / RATE / (.1 + share * .5))
    tail = limited(tail, 150, 3200)
    size = len(wave) + long
    wet = np.fft.irfft(np.fft.rfft(wave, size) * np.fft.rfft(tail, size), size)
    return np.concatenate([wave, np.zeros(long)]) + wet / np.abs(wet).max() * np.abs(wave).max() * share


def mixed(name, variant, layers, share):
    chance = np.random.default_rng(zlib.crc32(f"{name}{variant}".encode()))
    waves = []
    for start, level, pool, speed, options in layers:
        names = recipe.POOLS[pool]
        wave = layer(names[variant % len(names)], speed * chance.uniform(.96, 1.04), **options)
        waves.append((int(start * RATE), wave * level * chance.uniform(.9, 1.08)))
    result = np.zeros(max(start + len(wave) for start, wave in waves))
    for start, wave in waves:
        result[start:start + len(wave)] += wave
    result = room(result, share)
    # A soft limit keeps single peaks from making the rest quiet.
    result = np.tanh(result / np.abs(result).max() * 1.6)
    result = result[:np.flatnonzero(np.abs(result) > .004)[-1] + 1]
    end = min(len(result), 1500)
    result[-end:] *= np.linspace(1, 0, end)
    return result


def loudness(wave):
    """The level of the loudest 80 milliseconds, with less weight on tones the ear hardly notices."""
    window = int(RATE * .08)
    return np.sqrt(np.convolve(limited(wave, 220, 9000) ** 2, np.ones(window) / window, "same").max())


def build(name):
    target, variants, share, layers = recipe.SOUNDS[name]
    entries = []
    for variant in range(variants):
        wave = mixed(name, variant, layers, share)
        # Equally loud variants: by what is heard, not by the highest peak.
        wave *= min(target * .38 / loudness(wave), .89 / np.abs(wave).max())
        file = f"{BOSS}/{name}_{variant + 1}" if variants > 1 else f"{BOSS}/{name}"
        path = OUT / f"sounds/{file}.ogg"
        path.parent.mkdir(parents=True, exist_ok=True)
        aud.Sound.buffer(wave.astype(np.float32).reshape(-1, 1), RATE).write(
            str(path), RATE, aud.CHANNELS_MONO, aud.FORMAT_S16, aud.CONTAINER_OGG, aud.CODEC_VORBIS, 96000, 4096)
        entries.append({"name": "aether:" + file})
        print(f"{file}: {len(wave) / RATE:.2f} s, begins to be loud at {np.argmax(np.abs(wave)) / RATE:.2f} s")
    return f"{BOSS}.{name.replace('/', '.')}", {"sounds": entries}


with ThreadPoolExecutor(6) as pool:
    names = sorted({name for names in recipe.POOLS.values() for name in names})
    SAMPLES = dict(zip(names, pool.map(sample, names)))
    events = dict(pool.map(build, recipe.SOUNDS))
index = OUT / "sounds.json"
others = {k: v for k, v in json.loads(index.read_text("utf8")).items() if not k.startswith(BOSS + ".")} if index.exists() else {}
index.write_text(json.dumps(dict(sorted({**others, **events}.items())), indent=1) + "\n", encoding="utf-8", newline="\n")
