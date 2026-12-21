#!/usr/bin/env python3
"""Build and inspect the two portable player downloads without using any game files."""
import argparse
import gzip
import hashlib
import io
import os
from pathlib import Path
import re
import shutil
import subprocess
import tarfile
import tempfile
import zipfile

from build import BUILD, ROOT, compile_java, test_java

DEST = ROOT / 'dist'
VERSION = (ROOT / 'VERSION').read_text().strip()
DATE = (2026, 1, 1, 0, 0, 0)
EPOCH = 1767225600
APP = 'YearsInAutumn'
FILES = (
    'LICENSE', 'README.md', 'CREDITS.md', 'QUICKSTART.txt', 'docs/launcher.png', 'docs/settings.png', 'docs/verification.md', 'docs/workshop.md',
    'third-party/barlowcondensed-OFL.txt', 'third-party/jollylodger-OFL.txt'
)
ASSETS = {
    'art/autumn.png', 'art/badge.png', 'art/BarlowCondensed-SemiBold.ttf',
    'profiles/client.properties', 'profiles/tuned.properties', 'profiles/experimental.properties',
    'profiles/tuned.vmargs', 'profiles/packages.lock', 'profiles/reference.properties', 'profiles/loading.properties'
}
ASSETS.update('profiles/42.23.0/'+name for name in
              ('client.properties', 'packages.lock', 'reference.properties', 'loading.properties'))
MANIFEST = 'META-INF/MANIFEST.MF'
AGENT = {'Bridge', 'yia/PlainText', 'yia/TranslationMods', 'yia/LoadedLua', 'yia/JoinServer', 'yia/ModCompile', 'yia/ModFiles', 'yia/Pixels', 'yia/LoadingArt', 'yia/LuaSource', 'yia/ViewpointAudio', 'yia/ViewpointEvents', 'yia/WorkshopSource'}
TOOL = {'Merge', 'Tune', 'FastJoin', 'Check'}
UI = {'yia/launch/'+c for c in 'Fileset GameBuild GameFiles GameMemory GameProgress LoadingStats Preferences Install Main Packages Placement PlayerSettings Profile Progress Reference Session Settings Theme Window ZombieBuddy'.split()}


def require(condition, message):
    if not condition:
        raise RuntimeError(message)


def check_jar(raw, nested=False):
    with zipfile.ZipFile(io.BytesIO(raw)) as jar:
        files = set(jar.namelist())
        require(len(files) == len(jar.namelist()), 'Duplicate class or resource')
        allowed = AGENT if nested else TOOL | UI
        fixed = {MANIFEST} if nested else {MANIFEST, 'bridge.jar', *ASSETS}
        require(fixed <= files, 'Missing launcher resources')
        for entry in files-fixed:
            outer = entry.partition('$')[0].removesuffix('.class')
            require(outer in allowed and re.fullmatch(re.escape(outer)+r'(\$[a-zA-Z0-9_]+)*\.class', entry),
                    f'Unexpected file in launcher {entry}')
            require(jar.read(entry)[:4] == b'\xca\xfe\xba\xbe', f'Bad class {entry}')
        require(all(name+'.class' in files for name in allowed), 'Missing classes')
        if not nested:
            for path in ASSETS:
                require(jar.read(path) == (ROOT/'resources'/path).read_bytes(), f'Outdated asset {path}')
            check_jar(jar.read('bridge.jar'), True)


def executable(target):
    with tempfile.TemporaryDirectory(dir=BUILD) as tmp:
        work = Path(tmp)
        for src in ('go.mod','main.go','platform_linux.go','platform_windows.go','counters_windows.go'):
            shutil.copyfile(ROOT/'bootstrap'/src, work/src)
        env = dict(os.environ, GOOS=target, GOARCH='amd64', CGO_ENABLED='0', GOWORK='off',
                   GOFLAGS='', GOAMD64='v1')
        flags = '-s -w'
        name = 'YIA'
        if target == 'windows':
            name += '.exe'
            flags += ' -H=windowsgui'
            tool = (shutil.which('llvm-windres') or shutil.which('x86_64-w64-mingw32-windres')
                    or shutil.which('windres'))
            require(tool, 'Install LLVM windres or the MinGW-w64 64-bit resource compiler')
            subprocess.run(['java','-Djava.awt.headless=true',ROOT/'scripts/Icon.java',
                            ROOT/'resources/art/badge.png','YIA.ico'],cwd=work,check=True)
            src = (ROOT/'scripts/YIA.rc').read_text()
            src = src.replace('YIA_VERSION_NUM',VERSION.replace('.',',')+',0')
            src = src.replace('YIA_VERSION_TEXT','"'+VERSION+'"')
            (work/'YIA.rc').write_text(src)
            subprocess.run([tool,'-F','pe-x86-64','-i','YIA.rc','-o','badge_windows_amd64.syso','-O','coff'],
                           cwd=work,check=True)
        subprocess.run(['go','build','-trimpath','-buildvcs=false','-ldflags',flags,'-o',name,'.'],
                       cwd=work,check=True,env=env)
        payload = (work/name).read_bytes()
        require(payload.startswith(b'MZ' if target=='windows' else b'\x7fELF'), 'Wrong binary format')
        return name, payload


def pack(target, entries):
    windows = target == 'windows'
    name = f'YIA-{VERSION}-{target}-x64.' + ('zip' if windows else 'tar.gz')
    dest = DEST/name
    contents = {APP+'/'+path: data for path,data in sorted(entries.items())}
    if windows:
        with zipfile.ZipFile(dest,'w') as archive:
            for key,data in contents.items():
                info = zipfile.ZipInfo(key,DATE)
                info.create_system = 3
                info.external_attr = 0o100644 << 16
                archive.writestr(info,data,zipfile.ZIP_DEFLATED,compresslevel=9)
        with zipfile.ZipFile(dest) as archive:
            require({f:archive.read(f) for f in archive.namelist()} == contents, 'Bad Windows ZIP')
    else:
        with dest.open('wb') as f, gzip.GzipFile(filename='',mode='wb',fileobj=f,mtime=EPOCH) as gz:
            with tarfile.open(fileobj=gz,mode='w|',format=tarfile.USTAR_FORMAT) as archive:
                for key,data in contents.items():
                    info = tarfile.TarInfo(key)
                    info.mtime,info.size = EPOCH,len(data)
                    info.mode = 0o755 if key==APP+'/YIA' else 0o644
                    archive.addfile(info,io.BytesIO(data))
        with tarfile.open(dest,'r:gz') as archive:
            require(archive.getmember(APP+'/YIA').mode == 0o755, 'Lost execution permission')
            require({f.name:archive.extractfile(f).read() for f in archive} == contents, 'Bad Linux archive')
    return hashlib.sha256(dest.read_bytes()).hexdigest()+'  '+name+'\n'


def pack_diagnostics():
    """Keep the optional support tools separate from both game launchers."""
    name = 'YIA-Join-Tools-3.zip'
    dest = DEST/name
    files = {
        'Read-me-first.txt': 'README.md',
        'YIA-Join-Report.html': 'YIA-Join-Report.html',
        'YIA-Join-Sampler.ps1': 'YIA-Join-Sampler.ps1',
    }
    contents = {key:(ROOT/'diagnostics'/src).read_bytes() for key,src in files.items()}
    with zipfile.ZipFile(dest,'w') as archive:
        for key,data in contents.items():
            info = zipfile.ZipInfo(key,DATE)
            info.create_system = 3
            info.external_attr = 0o100644 << 16
            archive.writestr(info,data,zipfile.ZIP_DEFLATED,compresslevel=9)
    with zipfile.ZipFile(dest) as archive:
        require({f:archive.read(f) for f in archive.namelist()} == contents, 'Bad diagnostics ZIP')
    return hashlib.sha256(dest.read_bytes()).hexdigest()+'  '+name+'\n'


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--offline',action='store_true',help='Use cached, verified ASM files')
    parser.add_argument('--diagnostics-only',action='store_true',help='Package the two offline tools with Python alone')
    args = parser.parse_args()
    if args.diagnostics_only:
        DEST.mkdir(exist_ok=True)
        checksum = pack_diagnostics()
        (DEST/'YIA-Join-Tools-3.sha256').write_bytes(checksum.encode('ascii'))
        print(checksum,end='')
        return
    require(re.fullmatch(r'\d+\.\d+\.\d+',VERSION),'Use a three-part release number')
    compile_java(args.offline)
    test_java()
    subprocess.run(['go','test','./...'],cwd=ROOT/'bootstrap',check=True,env=dict(os.environ,GOWORK='off'))
    for platform in ['windows','linux']:
        subprocess.run(['go','vet','./...'],cwd=ROOT/'bootstrap',check=True,
                       env=dict(os.environ,GOOS=platform,GOARCH='amd64',CGO_ENABLED='0',GOWORK='off'))
    shared = {path:(ROOT/path).read_bytes() for path in FILES}
    goroot = Path(subprocess.check_output(['go','env','GOROOT'],text=True).strip())
    shared['third-party/go-LICENSE.txt'] = (goroot/'LICENSE').read_bytes()
    shared['third-party/go-PATENTS.txt'] = (goroot/'PATENTS').read_bytes()
    shared['YIA.jar'] = (BUILD/'YIA.jar').read_bytes()
    check_jar(shared['YIA.jar'])
    DEST.mkdir(exist_ok=True)
    checksums = ''
    for platform in ['windows','linux']:
        exe, content = executable(platform)
        checksums += pack(platform,{**shared,exe:content})
    checksums += pack_diagnostics()
    (DEST/'SHA256SUMS').write_bytes(checksums.encode('ascii'))
    print(checksums,end='')


if __name__ == '__main__':
    main()
