#!/usr/bin/env python3
"""Build only launcher code and its own assets. The game is unnecessary for a source build."""
import argparse
import hashlib
import os
from pathlib import Path
import shutil
import subprocess
from urllib.request import urlopen
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo

ROOT = Path(__file__).resolve().parents[1]
BUILD = ROOT / 'build'
CACHE = ROOT / '.cache'
SOURCES = ROOT / 'src'


def run(argv, **kwargs):
    subprocess.run(list(map(str, argv)), cwd=ROOT, check=True, **kwargs)


def dependencies(offline):
    result = []
    CACHE.mkdir(exist_ok=True)
    for line in (ROOT / 'resources/profiles/packages.lock').read_text().splitlines():
        if not line.endswith('.jar'):
            continue
        expected, size, url = line.split()
        dest = CACHE / url.split('/')[-1]
        if dest.is_file():
            data = dest.read_bytes()
        elif offline:
            raise SystemExit(f'Missing build dependency {dest.name}')
        else:
            with urlopen(url, timeout=30) as response:
                data = response.read(int(size)+1)
        if len(data) != int(size) or hashlib.sha256(data).hexdigest() != expected:
            raise SystemExit(f'Wrong SHA-256 or size for {dest.name}')
        if not dest.exists():
            dest.write_bytes(data)
        result.append(dest)
    assert len(result) == 2
    return result


def jar(name, contents, attributes):
    manifest = ['Manifest-Version: 1.0'] + [f'{k}: {v}' for k, v in attributes.items()] + ['', '']
    entries = {'META-INF/MANIFEST.MF': '\r\n'.join(manifest).encode(), **contents}
    with ZipFile(BUILD / name, 'w') as archive:
        for filename, content in entries.items():
            info = ZipInfo(filename, date_time=(2026, 1, 1, 0, 0, 0))
            info.compress_type = ZIP_DEFLATED
            info.external_attr = 0o100644 << 16
            archive.writestr(info, content)


def collect(directory):
    return {p.relative_to(directory).as_posix(): p.read_bytes() for p in sorted(directory.rglob('*')) if p.is_file()}


def compile_java(offline):
    deps = dependencies(offline)
    classes, agent = BUILD / 'classes', BUILD / 'agent'
    for folder in [classes, agent]:
        if folder.exists():
            shutil.rmtree(folder)
        folder.mkdir(parents=True)
    compiler = ['javac', '--release', '17', '-encoding', 'UTF-8', '-proc:none']
    run([*compiler, '-d', agent, *sorted((SOURCES / 'bridge').rglob('*.java'))])
    jar('bridge.jar', collect(agent), {'Premain-Class': 'Bridge', 'Can-Retransform-Classes': 'true'})
    run([*compiler, '-cp', os.pathsep.join(map(str, [agent, *deps])), '-d', classes,
         *sorted((SOURCES / 'launcher').rglob('*.java')), *sorted((SOURCES / 'setup').rglob('*.java'))])
    jar('YIA.jar', {**collect(classes), **collect(ROOT / 'resources'), 'bridge.jar': (BUILD / 'bridge.jar').read_bytes()},
        {'Main-Class': 'yia.launch.Main', 'Implementation-Version': (ROOT/'VERSION').read_text().strip()})


def test_java():
    tests = BUILD / 'tests'
    if tests.exists():
        shutil.rmtree(tests)
    tests.mkdir()
    cp = os.pathsep.join(map(str, [BUILD / 'YIA.jar', BUILD / 'agent', tests, *dependencies(True)]))
    run(['javac', '--release', '17', '-encoding', 'UTF-8', '-proc:none', '-cp', cp, '-d', tests,
         *sorted((ROOT / 'tests').rglob('*.java'))])
    for test in ['BridgeTest', 'FileIndexTest', 'LookupTest', 'PlainTextTest', 'yia.PngTest', 'yia.LuaSourceTest', 'yia.ViewpointEventsTest', 'yia.DefinitionTest', 'yia.launch.LauncherTest']:
        run(['java', '-ea', '-Djava.awt.headless=true', '-cp', cp, test])


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--offline', action='store_true')
    parser.add_argument('--test', action='store_true')
    args = parser.parse_args()
    compile_java(args.offline)
    if args.test:
        test_java()


if __name__ == '__main__':
    main()
