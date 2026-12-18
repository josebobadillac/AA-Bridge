#!/usr/bin/env python3
"""Home simulator of the car screen (CarbitLink over Wi-Fi Direct), for GX3 Bridge.

The PC plays the car: it connects to the phone's TCP ports 10920/10921/10922
(through `adb forward`), speaks PXC and Mirror like the head unit does, pulls the
H.264 frames and shows them in ffplay. Touch and keys are typed on stdin.

Needs a DEBUG build on the phone, started in simulator mode:
    adb shell am start -n dev.jose.gx3bridge/dev.caraalink.MainActivity --es sim start

Formats come from docs/CarbitLink-Protocol.md and the phone-side code:
  PXC (10922):   <IIII cmd, total, cmd^total, extra> + body, little endian
  Mirror (10921): <HHI type, len, token> + body
  Data (10920):  car sends 0x72 "next frame"; phone answers int32 LE length + Annex-B H.264
"""
import argparse
import json
import socket
import struct
import subprocess
import sys
import threading
import time

PORTS = (10920, 10921, 10922)
HEARTBEAT = 0x70000000


def pxc(cmd, body=b"", extra=0):
    total = 16 + len(body)
    return struct.pack("<IIII", cmd, total, cmd ^ total, extra) + body


def req(typ, body=b"", token=0):
    return struct.pack("<HHI", typ, len(body), token) + body


def recv_exact(sock, n):
    buf = b""
    while len(buf) < n:
        chunk = sock.recv(n - len(buf))
        if not chunk:
            raise ConnectionError("phone closed the connection")
        buf += chunk
    return buf


class Sim:
    def __init__(self, a):
        self.a = a
        self.stop = threading.Event()
        self.ctrl = None
        self.ctrl_lock = threading.Lock()
        self.player = None
        self.frames = 0
        self.bytes = 0
        self.record = open(a.record, "wb") if a.record else None
        self.encode_w = a.width & ~15
        self.encode_h = a.height & ~15
        self.ctrl_replies = {}

    def log(self, *m):
        print(time.strftime("%H:%M:%S"), *m, flush=True)

    def connect(self, port):
        s = socket.create_connection(("127.0.0.1", port), timeout=10)
        s.settimeout(None)
        s.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
        return s

    # ---- PXC ----
    def pxc_main(self):
        s = self.connect(10922)
        s.sendall(pxc(0x10000))
        info = {
            "HUID": "gx3-sim", "HUName": "GX3-SIM", "carBrand": "Geely", "carModel": "GX3 Pro",
            "screenType": 0, "supportScreenMirroring": True, "supportScreenTouch": True,
        }
        s.sendall(pxc(0x10010, json.dumps(info).encode()))
        self.log("PXC main: sent CLIENT_INFO")
        threading.Thread(target=self.pxc_reader, args=(s, "main"), daemon=True).start()
        threading.Thread(target=self.beat, args=(s,), daemon=True).start()

    def pxc_p2c(self):
        s = self.connect(10922)
        s.sendall(pxc(0x20000))
        threading.Thread(target=self.pxc_reader, args=(s, "p2c"), daemon=True).start()

    def pxc_reader(self, s, name):
        try:
            while not self.stop.is_set():
                head = recv_exact(s, 16)
                cmd, total, chk, _ = struct.unpack("<IIII", head)
                if cmd ^ total != chk or total < 16:
                    self.log(f"PXC {name}: bad head")
                    return
                body = recv_exact(s, total - 16)
                if cmd in (HEARTBEAT, HEARTBEAT + 1):
                    continue
                self.log(f"PXC {name}: 0x{cmd:X} {body[:120]!r}")
        except (ConnectionError, OSError):
            self.log(f"PXC {name} closed")
            self.stop.set()

    def beat(self, s):
        while not self.stop.is_set():
            time.sleep(1)
            try:
                s.sendall(pxc(HEARTBEAT))
            except OSError:
                return

    # ---- Mirror control ----
    def mirror_ctrl(self):
        self.ctrl = self.connect(10921)
        threading.Thread(target=self.ctrl_reader, daemon=True).start()
        self.send(req(0x30))
        time.sleep(0.2)
        a = self.a
        body = struct.pack("<HHiiiHHi", a.width, a.height, 0, 2, 1, 0, 100, a.bitrate) + bytes([0, 0, 1 if a.width < a.height else 0, 0, 0, 0, 0, 0])
        self.send(req(0x10, body))
        time.sleep(0.5)
        self.send(req(0x70))
        threading.Thread(target=self.ctrl_beat, daemon=True).start()

    def send(self, data):
        with self.ctrl_lock:
            self.ctrl.sendall(data)

    def ctrl_beat(self):
        while not self.stop.is_set():
            time.sleep(1)
            try:
                self.send(req(0x40))
            except OSError:
                return

    def ctrl_reader(self):
        try:
            while not self.stop.is_set():
                typ, ln, _ = struct.unpack("<HHI", recv_exact(self.ctrl, 8))
                body = recv_exact(self.ctrl, ln)
                if typ == 0x41:
                    continue
                if typ == 0x11 and len(body) >= 8:
                    _, w, h = struct.unpack("<IHH", body[:8])
                    self.log(f"CONFIG_CAPTURE accepted, phone encodes {w}x{h}")
                    self.encode_w, self.encode_h = w, h
                elif typ == 0x71:
                    self.log("DATA_START ok, opening video stream")
                    threading.Thread(target=self.video, daemon=True).start()
                else:
                    self.log(f"ctrl 0x{typ:X} len={ln}")
        except (ConnectionError, OSError):
            self.log("mirror ctrl closed")
            self.stop.set()

    # ---- Video ----
    def start_player(self):
        if self.a.no_view:
            return
        cmd = ["ffplay", "-loglevel", "warning", "-fflags", "nobuffer", "-flags", "low_delay", "-framedrop",
               "-probesize", "32", "-analyzeduration", "0", "-f", "h264", "-window_title", "GX3 sim",
               "-x", str(self.a.window), "-i", "pipe:0"]
        self.player = subprocess.Popen(cmd, stdin=subprocess.PIPE)

    def video(self):
        s = self.connect(10920)
        self.start_player()
        last = time.time()
        try:
            while not self.stop.is_set():
                s.sendall(req(0x72))
                (n,) = struct.unpack("<i", recv_exact(s, 4))
                if n == 0:
                    time.sleep(0.01)
                    continue
                data = recv_exact(s, n)
                self.frames += 1
                self.bytes += n
                if self.record:
                    self.record.write(data)
                if self.player and self.player.stdin:
                    try:
                        self.player.stdin.write(data)
                        self.player.stdin.flush()
                    except (BrokenPipeError, OSError):
                        self.log("player closed")
                        self.stop.set()
                if time.time() - last >= 5:
                    dt = time.time() - last
                    self.log(f"video: {self.frames / dt:.1f} chunks/s {self.bytes * 8 / dt / 1000:.0f} kbps")
                    self.frames = self.bytes = 0
                    last = time.time()
        except (ConnectionError, OSError):
            self.log("video stream closed")
            self.stop.set()

    # ---- Input ----
    def touch(self, ev, x, y):
        self.send(req(0x20, struct.pack("<hhhhH", ev, x, y, 0, 0)))

    def command(self, line):
        p = line.split()
        if not p:
            return
        try:
            if p[0] == "tap" and len(p) == 3:
                x, y = int(p[1]), int(p[2])
                self.touch(2, x, y)
                time.sleep(0.06)
                self.touch(1, x, y)
            elif p[0] == "swipe" and len(p) == 5:
                x1, y1, x2, y2 = map(int, p[1:])
                self.touch(2, x1, y1)
                for i in range(1, 11):
                    time.sleep(0.02)
                    self.touch(3, x1 + (x2 - x1) * i // 10, y1 + (y2 - y1) * i // 10)
                self.touch(1, x2, y2)
            elif p[0] == "key" and len(p) == 2:
                self.send(req(0x20, struct.pack("<hhhhH", 4, 0, 0, 0, int(p[1]))))
            elif p[0] == "home":
                self.command("key 1042")
            elif p[0] == "back":
                self.command("key 1044")
            elif p[0] in ("quit", "exit"):
                self.stop.set()
            else:
                print("tap X Y | swipe X1 Y1 X2 Y2 | key CODE | home | back | quit")
        except OSError as e:
            self.log("send failed:", e)

    def run(self):
        self.mirror_ctrl_started = False
        self.pxc_main()
        self.pxc_p2c()
        time.sleep(0.5)
        self.mirror_ctrl()
        self.log(f"simulating a {self.a.width}x{self.a.height} car screen. Commands: tap X Y | swipe | key | home | back | quit")
        threading.Thread(target=self.stdin_loop, daemon=True).start()
        try:
            while not self.stop.is_set():
                time.sleep(0.2)
        except KeyboardInterrupt:
            pass
        if self.player:
            self.player.terminate()

    def stdin_loop(self):
        for line in sys.stdin:
            self.command(line)
            if self.stop.is_set():
                return


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--serial", help="adb serial, e.g. 192.168.100.129:37035")
    ap.add_argument("--width", type=int, default=1920, help="car screen width (see CONFIG_CAPTURE in the log of a real drive)")
    ap.add_argument("--height", type=int, default=720)
    ap.add_argument("--bitrate", type=int, default=4194304)
    ap.add_argument("--window", type=int, default=1280, help="ffplay window width")
    ap.add_argument("--record", help="save the raw H.264 stream to this file")
    ap.add_argument("--no-view", action="store_true", help="do not open ffplay")
    a = ap.parse_args()
    adb = ["adb"] + (["-s", a.serial] if a.serial else [])
    for p in PORTS:
        subprocess.run(adb + ["forward", f"tcp:{p}", f"tcp:{p}"], check=True, capture_output=True)
    try:
        Sim(a).run()
    finally:
        for p in PORTS:
            subprocess.run(adb + ["forward", "--remove", f"tcp:{p}"], capture_output=True)


if __name__ == "__main__":
    main()
