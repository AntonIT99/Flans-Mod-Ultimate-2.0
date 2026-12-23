#!/usr/bin/env python3
"""Start a server made by make_server.py, run a few commands once it is ready, stop it and report.

Usage: run_server.py <root> --java <java.exe> [--command list --command reload] [--timeout 420]
The console goes to <root>/console.txt. Exits with 1 unless the server got ready and stopped cleanly.
"""
import argparse
import glob
import os
import subprocess
import sys
import threading
import time


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("root")
    parser.add_argument("--java", required=True)
    parser.add_argument("--memory", default="8G")
    parser.add_argument("--timeout", type=int, default=420)
    parser.add_argument("--command", action="append")
    args = parser.parse_args()
    launch = glob.glob(glob.escape(args.root) + "/libraries/net/*/*forge/*/win_args.txt")
    if len(launch) != 1:
        sys.exit(f"Expected one win_args.txt, found {launch}")
    server = subprocess.Popen([args.java, "-Xmx" + args.memory, "@" + os.path.relpath(launch[0], args.root).replace("\\", "/"), "nogui"],
                              cwd=args.root, stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, encoding="utf-8", errors="replace")
    start, ready = time.time(), threading.Event()

    def read():
        with open(os.path.join(args.root, "console.txt"), "w", encoding="utf-8") as console:
            for line in server.stdout:
                console.write(line)
                console.flush()
                if "Done (" in line:
                    print(f"Ready after {time.time() - start:.0f} s", flush=True)
                    ready.set()

    threading.Thread(target=read, daemon=True).start()
    while not ready.is_set() and server.poll() is None and time.time() - start < args.timeout:
        time.sleep(1)
    if ready.is_set():
        for command in args.command or ["list", "reload"]:
            server.stdin.write(command + "\n")
            server.stdin.flush()
            time.sleep(12)
        server.stdin.write("stop\n")
        server.stdin.flush()
    try:
        code = server.wait(90)
    except subprocess.TimeoutExpired:
        server.kill()
        sys.exit("The server did not stop and was killed")
    print("Exit code", code)
    sys.exit(0 if ready.is_set() and code == 0 else 1)


if __name__ == "__main__":
    main()
