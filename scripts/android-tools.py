#!/usr/bin/env python3
"""Build a relocatable Android ARM64 command set from SHA-256 pinned Termux packages."""
import hashlib
import re
import shutil
import subprocess
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
CACHE = ROOT / '.build/termux'
LIB = ROOT / '.build/cli/lib/arm64-v8a'
ASSET = ROOT / '.build/assets/commands'
CACHE.mkdir(exist_ok=True, parents=True)
LIB.mkdir(exist_ok=True, parents=True)
ASSET.mkdir(exist_ok=True, parents=True)
SNAPSHOT = 'cb0e05f859dbd21a7f30bd898b26926a38af5ac6'
LOCK = ROOT / 'scripts/android-tools.lock'
NOTICE = ASSET / 'NOTICES.txt'
BASE = 'https://packages.termux.dev/apt/termux-main/'
COMMANDS = {
    'gh-full': ('gh', 'bin/gh'), 'git': ('git', 'bin/git'),
    'git-remote-http': ('git', 'libexec/git-core/git-remote-http'),
    'rg': ('ripgrep','bin/rg'),
}
for command in ['bash','busybox','curl','jq','tree','unzip','zip','less','make']:
    COMMANDS[command]=(command, 'bin/'+command)
SYSTEM = {'libc.so','libdl.so','libm.so','liblog.so'}
PREFIX = Path('data/data/com.termux/files/usr')
licenses = {'GPL-2.0':'GPL-2','GPL-3.0':'GPL-3','LGPL-2.1':'LGPL-2.1',
            'MPL-2.0':'MPL-2.0','Apache-2.0':'Apache-2.0'}
notices = ['Android CLI programs from Termux. These run as independent processes.',
           'Sources and build recipes (including upstream tarball URLs, checksums and patches):',
           'https://github.com/termux/termux-packages/tree/'+SNAPSHOT+'/packages',
           'Packaging changes: git and make use /system/bin/sh in place of the Termux shell path.']
libraries = {}
packages = {}
mappings = []
def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()

def fetch(name, digest, remote, dest):
    deb = CACHE / (name+'.deb')
    if not deb.exists() or sha(deb)!=digest:
        subprocess.run(['curl','--fail','-sSL','--retry','2','--proto','=https',
                        '--proto-redir','=https',BASE+remote,'-o',str(deb)], check=True)
    if sha(deb)!=digest:
        raise SystemExit('Wrong SHA-256 for '+name)
    subprocess.run(['dpkg-deb','-x',str(deb),str(dest)], check=True)
    root = dest/PREFIX
    packages[name]=root
    notices.append('\n'+name+' • '+BASE+remote)
    for file in sorted((root/'share/doc').glob('*/*')):
        if not file.name.lower().startswith(('copyright','license')): continue
        if file.is_symlink():
            label=file.readlink().stem
            notices.append(label)
        elif file.is_file():
            notices.append(file.read_text(errors='replace'))
    for file in (root/'lib').glob('lib*.so*'):
        if file.is_file(): libraries[file.name]=file

def add(file, name, kind):
    elf=subprocess.check_output(['readelf','-hldW',str(file)],text=True)
    if 'AArch64' not in elf or 'DYN ' not in elf:
        raise SystemExit('Expected ARM64 ELF '+name)
    for row in elf.splitlines():
        if row.strip().startswith('LOAD ') and int(row.split()[-1],16)<16384:
            raise SystemExit('Unaligned 16K segment: '+name)
    dest='libax_'+name.replace('.','_')+'.so'
    data=file.read_bytes()
    if name in ('git','git-remote-http','make'):
        # Git's shell helpers and Make recipes need the Android system shell.
        old=b'/data/data/com.termux/files/usr/bin/sh\0'
        data=data.replace(old,b'/system/bin/sh\0'.ljust(len(old),b'\0'))
    (LIB/dest).write_bytes(data)
    (LIB/dest).chmod(0o755)
    mappings.append((kind,name,dest))
    for dependency in re.findall(r'Shared library: \[(.*?)\]',elf):
        if dependency not in SYSTEM and dependency not in added:
            added.add(dependency)
            add(libraries[dependency],dependency,'lib')

with tempfile.TemporaryDirectory(dir=CACHE) as temp:
    for line in LOCK.read_text().splitlines():
        pkg,digest,url=line.split()
        fetch(pkg,digest,url,Path(temp)/pkg)
    added=set()
    for label,(pkg,relative) in COMMANDS.items():
        add(packages[pkg]/relative,label,'bin')
    shutil.copyfile(packages['ca-certificates']/'etc/tls/cert.pem', ASSET/'cert.pem')
    shutil.copyfile(packages['ncurses']/'share/terminfo/x/xterm-256color',ASSET/'xterm-256color')

for label,filename in licenses.items():
    notices.append(label+'\n'+(Path('/usr/share/common-licenses')/filename).read_text())
NOTICE.write_text('\n'.join(notices))
(ASSET/'map.txt').write_text(''.join(' '.join(row)+'\n' for row in mappings))
(ROOT/'.build/cli/files.txt').write_text(''.join('lib/arm64-v8a/'+row[2]+'\n' for row in mappings))
print('Verified',len(COMMANDS),'ARM64 executables and',len(added),'shared libraries')
