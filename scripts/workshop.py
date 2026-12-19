#!/usr/bin/env python3
"""Stage the optional Steam launcher. Never contacts Steam or edits an installation."""
import argparse
from hashlib import sha256
import io
from pathlib import Path
import re
import subprocess
import tempfile
from zipfile import ZipFile, ZipInfo, ZIP_DEFLATED

from package import DATE, MANIFEST, ROOT, VERSION, check_jar, require

MOD = 'YIALauncher'
BASE = 'Contents/mods/' + MOD + '/'
# Same extracted JAR in both reviewed portable downloads. Update with the release.
RELEASE = {'0.2.4': '522102429e0c11d91af9a2c9b6fb4061e8c877cd9c71382e26d7a5df6abffc3e'}
SOURCE = 'https://github.com/sum117/years-in-autumn-launcher'


def options(item):
    require(re.fullmatch(r'[1-9][0-9]{0,19}', item) and int(item) < 2**64, 'Invalid Workshop item ID')
    path = f'../../workshop/content/108600/{item}/mods/{MOD}/Start.jar'
    windows = (r'"C:\Windows\System32\conhost.exe" --headless .\jre64\bin\java.exe -Xmx32m -jar '
               + path.replace('/', '\\') + ' %command%')
    linux = ('/usr/bin/env -u JAVA_TOOL_OPTIONS -u _JAVA_OPTIONS -u JDK_JAVA_OPTIONS -u CLASSPATH '
             './projectzomboid/jre64/bin/java -Xmx32m -jar ' + path + ' %command%')
    return windows, linux


def description(item):
    lines = [
        f'[b]Years in Autumn launcher {VERSION}[/b] for Windows and native Linux, 64-bit.',
        'Optional. No need to enable this item in Mods. Subscribing alone does not change how the game starts.',
        'This runs community Java code when you press Play. Steam updates it with your subscriptions.',
        f'[url={SOURCE}]Source, credits and portable downloads[/url]',
        '[url=https://steamcommunity.com/sharedfiles/filedetails/?id=3837825868]YIA collection[/url]'
        ' | [url=https://discord.gg/hCEdeJwNzq]Register in Discord[/url]',
    ]
    if item:
        windows, linux = options(item)
        lines += [
            '', 'If setup showed "Wrong Steam application.", close YIA and the game, let Steam update this item, then retry Set up and join. Keep your Launch Options and leave the Steam files alone.',
            '', '[b]Set up once[/b]',
            '1. Subscribe to this item and the YIA collection. Wait for downloads. Run the regular game once and close it.',
            'Leave the server pack off in Mods. The game loads it when joining.',
            '2. Save any existing Project Zomboid launch options. Replace them with one whole line below.',
            'Steam Library → Project Zomboid → Properties → General → Launch Options',
            '', '[b]Windows preview[/b] (native Steam test pending, adjust C:\\Windows if needed)',
            '[code]' + windows + '[/code]', '[b]Linux[/b]', '[code]' + linux + '[/code]',
            '3. Press Play and select the default launch mode. Choose Set up and join to review the optimizer downloads.',
            '4. On 42.23.0, switch to Project Zomboid. If you see your saved account, select it and press Connect. Otherwise leave Server Password blank. Enter your YIA username and game password even if the fields are empty. Press Connect.',
            'If Server Invite fails, use Back or reopen through Tuned menu. Choose Multiplayer, then Add Server. Enter Years in Autumn, IP 66.51.99.128 and port 16261. Leave Server Password blank and save.',
            'Choose Add New Account under the server. Use your registered name and game password. Leave Use Steam Relay off. Save and press Connect.',
            'Normal game runs the original Steam command.',
            '', '[b]To undo[/b] Restore or clear Launch Options before unsubscribing.',
            'If the game and Workshop item are in different Steam libraries, use the portable download.',
        ]
    return '\n'.join(lines)


def bootstrap(classes, digest):
    stream = io.BytesIO()
    manifest = b'Manifest-Version: 1.0\r\nMain-Class: yia.workshop.Start\r\n\r\n'
    name = 'yia/workshop/Start.class'
    with ZipFile(stream, 'w') as out:
        for key, data in [(MANIFEST, manifest), (name, (classes/name).read_bytes()), ('YIA.sha256', digest.encode('ascii'))]:
            info = ZipInfo(key, DATE)
            info.external_attr = 0o100644 << 16
            out.writestr(info, data, ZIP_DEFLATED)
    return stream.getvalue()


def compile_start(classes):
    classes.mkdir(parents=True, exist_ok=True)
    subprocess.run(['javac', '--release', '17', '-encoding', 'UTF-8', '-proc:none',
                    '-d', classes, ROOT/'bootstrap/workshop/Start.java'], check=True)


def payload(launcher, item, visibility):
    require(visibility in ('private', 'unlisted', 'public'), 'Invalid visibility')
    require(item or visibility == 'private', 'Create a private item first to obtain its ID')
    digest = sha256(launcher).hexdigest()
    require(digest == RELEASE.get(VERSION), 'Use the unmodified YIA.jar from the matching portable release')
    check_jar(launcher)
    desc = description(item)
    metadata = ['version=1', 'id=' + item, 'title=Years in Autumn Launcher']
    metadata += ['description=' + line for line in desc.splitlines()]
    metadata += ['tags=Build 42;Multiplayer;QoL', 'visibility=' + visibility]
    mod = ['name=Years in Autumn Launcher', 'id=' + MOD, 'author=sum117', 'modversion=' + VERSION,
           'description=Optional Steam launcher. Leave this mod off. Follow the launch instructions on its Workshop page.']
    with tempfile.TemporaryDirectory() as tmp:
        classes = Path(tmp)
        compile_start(classes)
        start = bootstrap(classes, digest)
    files = {'workshop.txt': ('\n'.join(metadata) + '\n').encode(),
             'preview.png': (ROOT/'resources/art/badge.png').read_bytes(),
             BASE+'42/mod.info': ('\n'.join(mod) + '\n').encode(),
             BASE+'Start.jar': start, BASE+'YIA.jar': launcher}
    for name in ('LICENSE', 'CREDITS.md', 'third-party/barlowcondensed-OFL.txt', 'third-party/jollylodger-OFL.txt'):
        files[BASE+'common/'+name] = (ROOT/name).read_bytes()
    return files


def verify(folder, expected):
    require(folder.is_dir() and not folder.is_symlink(), 'Expected a real item directory')
    entries = list(folder.rglob('*'))
    require(not any(p.is_symlink() or not (p.is_dir() or p.is_file()) for p in entries), 'Unexpected link or special file')
    actual = {p.relative_to(folder).as_posix(): p for p in entries if p.is_file()}
    require(actual.keys() == expected.keys(), f'Unexpected or missing files: {sorted(actual.keys() ^ expected.keys())}')
    for key, data in expected.items():
        require(actual[key].stat().st_size == len(data) and actual[key].read_bytes() == data, 'Mismatch: ' + key)


def stage(output, files, item):
    # Never merge into an old upload or rewrite workshop.txt after Steam assigns an ID.
    output.mkdir(parents=True, exist_ok=False)
    tree = output/MOD
    for key, data in files.items():
        path = tree/key
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(data)
    verify(tree, files)
    (output/'SHA256SUMS').write_text(''.join(sha256(data).hexdigest()+'  '+MOD+'/'+key+'\n'
                                            for key, data in sorted(files.items())), encoding='ascii')
    if item:
        windows, linux = options(item)
        (output/'launch-options.txt').write_text(f'Windows\n{windows}\n\nLinux\n{linux}\n', encoding='ascii')
    return tree


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--launcher', type=Path, required=True, help='YIA.jar extracted from the portable release')
    parser.add_argument('--output', type=Path, required=True, help='New staging directory outside Steam')
    parser.add_argument('--id', default='', help='Assigned Steam Workshop ID. Leave out for private creation')
    parser.add_argument('--visibility', choices=['private', 'unlisted', 'public'], default='private')
    parser.add_argument('--download', type=Path, help='Compare a clean Steam download with the staged Contents')
    args = parser.parse_args()
    files = payload(args.launcher.read_bytes(), args.id, args.visibility)
    tree = stage(args.output, files, args.id)
    print('Verified local stage', tree)
    if args.download:
        verify(args.download, {key.removeprefix('Contents/'): data for key, data in files.items()
                               if key.startswith('Contents/')})
        print('Downloaded files match')


if __name__ == '__main__':
    main()
