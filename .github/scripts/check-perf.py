"""Inspect actual AGP outputs, not just build flags."""
from pathlib import Path
from zipfile import ZipFile
import sys

src = Path('app/src/perf')
startup = (src / 'startup-prof.txt').read_text().splitlines()
assert startup and set(startup) <= set((src / 'baseline-prof.txt').read_text().splitlines())
with ZipFile(sys.argv[1]) as apk:
    for filename, magic in [('baseline.prof', b'pro\0'), ('baseline.profm', b'prm\0')]:
        data = apk.read('assets/dexopt/' + filename)
        assert data.startswith(magic) and len(data) > 16, filename
        print(filename, len(data), 'bytes')
    dex = apk.read('classes.dex')
    for entry in startup:
        if entry.startswith('L'):
            assert entry.encode() in dex, f'{entry} not found in primary dex'
    assert {n.split('/')[1] for n in apk.namelist() if n.startswith('lib/') and n.endswith('.so')} == {'arm64-v8a'}
config = Path('app/build/outputs/mapping/perf/configuration.txt').read_text()
assert 'LlamaCppJni' in config and 'com.sun.jna.Callback' in config
assert '-dontoptimize' not in config.splitlines() and '-dontshrink' not in config.splitlines()
print('Verified perf R8 configuration and primary dex startup classes')
