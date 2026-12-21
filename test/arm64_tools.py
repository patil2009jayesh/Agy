"""Run the packaged command set offline against an Android 9 ARM64 linker and Bionic."""
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import zipfile

qemu=Path(sys.argv[1]).resolve()
system=Path(sys.argv[2]).resolve()
apk=Path(sys.argv[3])
assert (system/'bin/linker64').is_file()
with tempfile.TemporaryDirectory() as path, zipfile.ZipFile(apk) as package:
    root=Path(path)
    (root/'system').symlink_to(system)
    for folder in ('bin','lib','native','home','empty','project'):
        (root/folder).mkdir()
    entries=package.read('assets/commands/map.txt').decode().splitlines()
    for entry in entries:
        kind,link,filename=entry.split()
        dst=root/'native'/filename
        dst.write_bytes(package.read('lib/arm64-v8a/'+filename))
        dst.chmod(0o755)
        (root/kind/link).symlink_to(dst)
    def execute(*args,stdin=''):
        command=[str(qemu),'-L',str(root)]
        env={'LD_LIBRARY_PATH':str(root/'lib')+':'+str(system/'lib64'),
             'GIT_EXEC_PATH':str(root/'bin'),'GIT_CONFIG_NOSYSTEM':'1',
             'GIT_ATTR_NOSYSTEM':'1','GIT_TEMPLATE_DIR':str(root/'empty'),
             'HOME':str(root/'home'),'PATH':str(root/'bin')+':/system/bin','TMPDIR':str(root/'home')}
        for key,value in env.items():command+=['-E',key+'='+value]
        command+=[str(root/'bin'/args[0]),*args[1:]]
        run=subprocess.run(command,text=True,input=stdin,capture_output=True,cwd=root/'project',timeout=12)
        if run.returncode:raise AssertionError((args,run.stderr,run.stdout[:200]))
        return run.stdout
    for cmd in ('gh-full','git','bash','rg','jq','curl','make','tree','less'):
        print(execute(cmd,'--version').splitlines()[0])
    assert 'clone' in execute('gh-full','repo','--help')
    assert 'push' in execute('git-remote-http','origin','https://github.com/demo/sample.git',stdin='capabilities\n\n')
    print('BusyBox applets',len(execute('busybox','--list').splitlines()))
    execute('busybox','mkdir','-p','Download/agy/project/gta','Download/agy/projects/gta')
    execute('busybox','mv','Download/agy/project/gta','Download/agy/project/old gta')
    execute('busybox','rmdir','Download/agy/project/old gta','Download/agy/project')
    assert (root/'project/Download/agy/projects/gta').is_dir()
    assert not (root/'project/Download/agy/project').exists()
    execute('git','init','-b','main')
    execute('bash','--noprofile','--norc','-c','echo "project file" > main.txt')
    execute('git','add','main.txt')
    execute('git','-c','user.name=Test','-c','user.email=test@example.org','-c','gc.auto=0','commit','-m','first')
    assert 'first' in execute('git','log','--oneline')
    execute('git','switch','-c','feature')
    assert execute('git','status','-sb').strip()=='## feature'
    assert 'project file' in execute('rg','file','main.txt')
    assert execute('jq','.answer',stdin='{"answer":42}').strip()=='42'
    execute('zip','source.zip','main.txt')
    assert 'project file' in execute('unzip','-p','source.zip','main.txt')
    print('PASS: APK native programs on ARM64 Android Bionic, offline Git history, search, JSON and ZIP')
