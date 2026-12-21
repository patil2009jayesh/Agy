from pathlib import Path
import subprocess, tempfile, os, json

# Exercise real argv, env and status propagation via the same executable as the MCP bridge.
with tempfile.TemporaryDirectory() as temp:
    root=Path(temp)
    gh=root/'gh'
    gh.symlink_to(Path('.build/tests/device-mcp').resolve())
    native=root/'gh-full'
    native.write_text('''#!/bin/sh
test -z "$AGY_WORKSPACE_KEY" || exit 99
printf '%s\\n' "$@"
exit 23
''')
    native.chmod(0o700)
    env={'PATH':os.environ['PATH'],'AGY_GH_CLI':str(native),'GH_CONFIG_DIR':temp,
         'AGY_WORKSPACE_KEY':'test','AGY_LINKED_REPO':'1'}
    def check(*args):
        proc=subprocess.run([str(gh),*args],env=env,text=True,capture_output=True,timeout=5)
        assert proc.returncode==23 and proc.stdout.splitlines()==list(args),(args,proc)
    check('--version')
    check('auth','login','--web')
    check('repo','clone','demo/test')
    check('pr','create','--title','demo title','--draft')
    check('workflow','list')
    check('api','user')
    check('issue','list','--state','closed')
    check('repo','view','demo/test')
    (root/'hosts.yml').touch()
    check('repo','view')
    check('auth','status')
    print('PASS: native gh argv, workspace-key removal, authentication precedence and exit status')
