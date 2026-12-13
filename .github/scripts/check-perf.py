"""Verify actual AGP outputs. Emit each finding on the check even without log access."""
from pathlib import Path
from zipfile import ZipFile
import sys
import re

failures = []


def check(condition, label):
    if not condition:
        failures.append(label)
    level = 'notice' if condition else 'error'
    print(f'::{level} title=Velocity::{label}', flush=True)


src = Path('app/src/perf/generated/baselineProfiles')
startup = (src / 'startup-prof.txt').read_text().splitlines()
check(startup and set(startup) <= set((src / 'baseline-prof.txt').read_text().splitlines()),
      'Startup rules are a subset of the baseline profile')
path = Path(sys.argv[1])
if not path.exists():
    sys.exit('::error::Missing perf APK. Found: ' + str(list(path.parent.glob('*.apk'))))
with ZipFile(path) as apk:
    for filename, magic in [('baseline.prof', b'pro\0'), ('baseline.profm', b'prm\0')]:
        name = 'assets/dexopt/' + filename
        data = apk.read(name) if name in apk.namelist() else b''
        check(data.startswith(magic) and len(data) > 16, f'{filename}: {len(data)} bytes, magic={data[:4]!r}')
    dex = apk.read('classes.dex')
    missing = [entry for entry in startup if entry.startswith('L') and entry.encode() not in dex]
    check(not missing, f'Startup descriptors missing from primary dex: {missing}')
    abis = {n.split('/')[1] for n in apk.namelist() if n.startswith('lib/') and n.endswith('.so')}
    check(abis == {'arm64-v8a'}, f'APK ABI: {abis}, size: {path.stat().st_size} bytes')
config_file = Path('app/build/outputs/mapping/perf/configuration.txt')
config = config_file.read_text() if config_file.exists() else ''
check('LlamaCppJni' in config, f'Merged R8 config: {len(config)} characters; requires llama JNI rules')
check('com.sun.jna.Callback' in config, 'Merged R8 config requires perf callback rules')
check(bool(config) and not re.search(r'^-dont(?:optimize|shrink)\s*$', config, re.M),
      'R8 shrinking and optimization enabled')
for module in ['llama-cpp', 'workspace']:
    modes = set()
    for cache in (Path(module) / '.cxx').glob('**/arm64-v8a/CMakeCache.txt'):
        modes.update(re.findall(r'^CMAKE_BUILD_TYPE:[^=]+=(.*)$', cache.read_text(), re.M))
    check(bool(modes) and modes <= {'Release', 'RelWithDebInfo'}, f'{module} ARM64 CMake modes: {modes}')
if failures:
    sys.exit(1)
