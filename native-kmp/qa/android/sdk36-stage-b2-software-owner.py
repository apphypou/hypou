"""Exact software-only host owner primitives derived from immutable fresh-process.py; no diagnostics or alternate accelerator branch."""
import os,re,subprocess,sys
from pathlib import Path
ENV_NAMES=("ADB_SERVER_SOCKET","ANDROID_ADB_SERVER_ADDRESS","ANDROID_ADB_SERVER_PORT")
def fixed_command(argv,timeout=10,maximum=65536):
    # These callers either inspect the owned daemon/device identity or accept
    # fixed guest enums; do not print payload/error text.
    try:
        p=subprocess.run(argv,stdin=subprocess.DEVNULL,stdout=subprocess.PIPE,stderr=subprocess.DEVNULL,timeout=timeout)
        if p.returncode or len(p.stdout)>maximum:return b""
        return p.stdout
    except (OSError,subprocess.SubprocessError): return b""
LAUNCH_ARGS=("-avd","hypou_native_qa","-port","5556","-accel","off","-no-window","-no-audio",
             "-no-snapshot","-gpu","swiftshader_indirect","-no-boot-anim","-camera-back","none","-camera-front","none")
HOST_HELDS=frozenset(("HELD_HOST_BIND_TRANSPORT","HELD_HOST_PROC","HELD_HOST_PARENT",
                       "HELD_HOST_ENGINE","HELD_HOST_ARGV","HELD_HOST_GENERATION"))
def host_snapshot(fields,exe,cmdline,root,shell_pid):
    # Pure check of the exact launched host process. The Android launcher
    # rewrites argv[0] to the selected engine then execs the same argv.
    # -no-window selects the SDK's canonical -headless engine.
    if len(fields)<20 or fields[1]!=str(shell_pid):return "HELD_HOST_PARENT"
    generation=fields[19]
    if not re.fullmatch(r"[1-9][0-9]{0,18}",generation):return "HELD_HOST_GENERATION"
    if exe not in (root/"emulator",root/"qemu/linux-x86_64/qemu-system-x86_64",
                   root/"qemu/linux-x86_64/qemu-system-x86_64-headless"):
        return "HELD_HOST_ENGINE"
    if not cmdline.endswith(b"\0") or len(cmdline)>4096:return "HELD_HOST_ARGV"
    args=cmdline[:-1].split(b"\0")
    # Exact absolute program identity as well as the complete launch flags.
    if not args or args[0]!=os.fsencode(str(exe)) or tuple(args[1:])!=tuple(map(os.fsencode,LAUNCH_ARGS)):
        return "HELD_HOST_ARGV"
    return generation
def host_binding(emulator_pid,shell_pid):
    try:
        os.kill(emulator_pid,0)
        proc=Path("/proc")/str(emulator_pid)
        stat=(proc/"stat").read_text(encoding="ascii")
        if not stat.startswith(str(emulator_pid)+" (") or ") " not in stat:return "HELD_HOST_PROC"
        fields=stat[stat.rfind(") ")+2:].split()
        exe=(proc/"exe").resolve(strict=True)
        root=Path(os.environ["ANDROID_HOME"]).resolve(strict=True)/"emulator"
        with (proc/"cmdline").open("rb") as f:cmdline=f.read(4097)
        return host_snapshot(fields,exe,cmdline,root,shell_pid)
    except (OSError,ValueError,KeyError):return "HELD_HOST_PROC"
if __name__=="__main__":
    if len(sys.argv)==4 and sys.argv[1]=="--bind":
        if not all(re.fullmatch(r"[1-9][0-9]{0,8}",x) for x in sys.argv[2:]):
            print("HELD_HOST_BIND_TRANSPORT")
        else:print(host_binding(int(sys.argv[2]),int(sys.argv[3])))
    else:raise SystemExit(1)
