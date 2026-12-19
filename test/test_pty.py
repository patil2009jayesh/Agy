"""Exercise the production helper with an interactive host shell."""
import os, select, struct, subprocess, time

def send(data):
    p.stdin.write(struct.pack(">I",len(data))+data)
    p.stdin.flush()

def wait_for(needle):
    data = b""
    end = time.monotonic()+6
    while needle not in data:
        if not select.select([p.stdout],[],[],max(0,end-time.monotonic()))[0]:
            raise AssertionError(data)
        block = os.read(p.stdout.fileno(),16384)
        if not block: raise AssertionError(data)
        data += block
    return data

p=subprocess.Popen([".build/tests/pty","80","24","/bin/sh","-i"], stdin=subprocess.PIPE,
                   stdout=subprocess.PIPE, stderr=subprocess.STDOUT,env=dict(os.environ,PS1="ready> ",TERM="xterm-256color"))
try:
    wait_for(b"ready> ")
    send(b"test -t 0 && test -t 1 && test -t 2 && stty size\r")
    wait_for(b"24 80\r\n")
    p.stdin.write(struct.pack(">IHH",0,53,17));p.stdin.flush()
    send(b"stty size\r");wait_for(b"17 53\r\n")
    send(b"printf '\\033[32mok\\033[0m\\n'\r");wait_for(b"\x1b[32mok\x1b[0m")
    send(b"sleep 15\r");time.sleep(.15);send(b"\x03");wait_for(b"ready> ")
    send(b"exit 0\r")
    assert p.wait(timeout=4)==0
    print("PASS: controlling PTY, tty descriptors, resize, ANSI, Ctrl+C, exit")
finally:
    if p.poll() is None:p.terminate()
    p.wait(timeout=3)
