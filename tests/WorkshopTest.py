"""Offline checks for the Workshop package. Run with Python on a Linux JDK host."""
import os
from pathlib import Path, PureWindowsPath
import shlex
import shutil
import subprocess
import sys
import tempfile
import unittest
from zipfile import ZipFile

sys.path.insert(0, str(Path(__file__).resolve().parents[1]/'scripts'))
import workshop as ws

ITEM = '1234567890'  # Local fixture only


class Metadata(unittest.TestCase):
    def test_paths(self):
        windows, linux = ws.options(ITEM)
        for line in (windows, linux):
            self.assertEqual(line.count('%command%'), 1)
            self.assertTrue(line.endswith(' %command%'))
            self.assertIn('[code]'+line+'[/code]', ws.description(ITEM))
        self.assertIn(r'.\jre64\bin\java.exe', windows)
        self.assertIn('./projectzomboid/jre64/bin/java', linux)
        win_path = PureWindowsPath(windows.split(' -jar ')[1].split()[0]).as_posix()
        self.assertEqual(win_path, shlex.split(linux)[-2])
        self.assertEqual(win_path, f'../../workshop/content/108600/{ITEM}/mods/YIALauncher/Start.jar')
        self.assertNotIn('%command%', ws.description(''))
        for bad in ('', '0', '01', '1 & cmd', '../5', '5\n', str(2**64)):
            with self.assertRaises(RuntimeError):
                ws.options(bad)

    def test_bad_release(self):
        with self.assertRaisesRegex(RuntimeError, 'private'):
            ws.payload(b'', '', 'public')
        with self.assertRaisesRegex(RuntimeError, 'unmodified'):
            ws.payload(b'incomplete', ITEM, 'private')

    def test_stage(self):
        with tempfile.TemporaryDirectory() as tmp:
            output = Path(tmp)/'output'
            expected = {'Contents/mods/example/file': b'abc'}
            tree = ws.stage(output, expected, '')
            self.assertFalse((output/'launch-options.txt').exists())
            with self.assertRaises(FileExistsError):
                ws.stage(output, expected, ITEM)
            extra = tree/'extra'
            extra.write_bytes(b'unexpected')
            with self.assertRaises(RuntimeError):
                ws.verify(tree, expected)
            extra.unlink()
            entry = tree/next(iter(expected))
            entry.write_bytes(b'bad')
            with self.assertRaises(RuntimeError):
                ws.verify(tree, expected)
            entry.unlink()
            entry.symlink_to(output/'SHA256SUMS')
            with self.assertRaises(RuntimeError):
                ws.verify(tree, expected)


class Handoff(unittest.TestCase):
    def test_steam(self):
        with tempfile.TemporaryDirectory(prefix='YIA library & spaces ') as tmp:
            root = Path(tmp)
            classes = root/'classes'
            ws.compile_start(classes)
            subprocess.run(['javac', '--release', '17', '-proc:none', '-cp', classes, '-d', classes,
                            ws.ROOT/'bootstrap/workshop/test/Fixture.java'], check=True)
            game = root/'steamapps/common/ProjectZomboid'
            game.mkdir(parents=True)
            home = game/'projectzomboid'
            (home/'jre64/bin').mkdir(parents=True)
            java = os.environ.get('TEST_JAVA') or shutil.which('java')
            (home/'jre64/bin/java').symlink_to(Path(java).resolve())
            (home/'projectzomboid.jar').touch()
            target = game/'projectzomboid.sh'
            target.write_text('#!/bin/sh\nprintf "%s\\n" "$@" > normal\nexit 19\n')
            target.chmod(0o700)
            wrapper = root/'steam-launch-wrapper'
            wrapper.write_text('#!/bin/sh\nshift 3\nexec "$@"\n')
            wrapper.chmod(0o700)
            folder = root/f'steamapps/workshop/content/108600/{ITEM}/mods/{ws.MOD}'
            folder.mkdir(parents=True)
            app = folder/'YIA.jar'
            with ZipFile(app, 'w') as jar:
                jar.writestr(ws.MANIFEST, 'Manifest-Version: 1.0\r\nMain-Class: yia.workshop.Fixture\r\n\r\n')
                jar.write(classes/'yia/workshop/Fixture.class', 'yia/workshop/Fixture.class')
                jar.write(classes/'yia/workshop/Start.class', 'yia/workshop/Start.class')
            start = folder/'Start.jar'
            start.write_bytes(ws.bootstrap(classes, ws.sha256(app.read_bytes()).hexdigest()))
            with ZipFile(start) as jar:
                self.assertEqual(set(jar.namelist()), {ws.MANIFEST, 'yia/workshop/Start.class', 'YIA.sha256'})

            command = shlex.split(ws.options(ITEM)[1])[:-1]
            def launch(args, code, expected, appid='108600'):
                env = dict(os.environ, SteamAppId=appid, SteamGameId='', DISPLAY='', FIXTURE_CODE=str(code),
                           JAVA_TOOL_OPTIONS='-invalidOption', CLASSPATH='unwanted')
                result = subprocess.run([*command, *args], cwd=game, env=env, capture_output=True, timeout=45)
                self.assertEqual(result.returncode, expected, result.stderr.decode())

            ui, normal = game/'ui', game/'normal'
            launch([target], 0, 1, '999')
            launch(['%command%'], 0, 1)
            launch(['/bin/false', target], 0, 1)
            self.assertFalse(ui.exists())
            launch([target], 0, 0)
            self.assertEqual(ui.read_text(), str(home))
            launch([target], 1, 1)
            self.assertFalse(normal.exists())
            args = ['two words', 'a & b', '--prepare', '$HOME', 'x;y', '100%']
            launch([wrapper, '--', 'AppId=108600', '--', target, *args], 42, 19)
            self.assertEqual(normal.read_text().splitlines(), args)
            ui.unlink()
            normal.unlink()
            app.write_bytes(b'incomplete update')
            launch([target], 42, 1)
            self.assertFalse(ui.exists() or normal.exists())


if __name__ == '__main__':
    unittest.main()
