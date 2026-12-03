#!/usr/bin/env python3
"""
Black-box Edifier Bluetooth HCI snoop decoder for QuietFlow.
Supports both Classic RFCOMM (AA/BB EC ... plaintext or XOR 0xA5) and BLE ATT (CID 0x0004).
"""

import argparse
import base64
import collections
import datetime
import pathlib
import struct
import subprocess
import sys


BTSNOOP_EPOCH_OFFSET_US = 0x00DCDDB30F2F8000
DEVICE_LOG_PATH = "/data/misc/bluetooth/logs/btsnoop_hci.log"


def run_adb(args: list[str], binary: bool = False) -> bytes | str:
    proc = subprocess.run(
        ["adb", *args],
        check=True,
        stdout=subprocess.PIPE,
        stderr=subprocess.PIPE,
    )
    return proc.stdout if binary else proc.stdout.decode("utf-8", errors="replace").strip()


def set_snoop_mode(mode: str) -> None:
    run_adb(["shell", "su", "-c", f"setprop persist.bluetooth.btsnooplogmode {mode}"])
    actual = run_adb(["shell", "su", "-c", "getprop persist.bluetooth.btsnooplogmode"])
    print(f"persist.bluetooth.btsnooplogmode = {actual}")
    if mode == "full":
        print("Toggle phone Bluetooth OFF/ON once so the stack begins recording into btsnoop_hci.log.")


def pull_snoop_log(output_path: pathlib.Path) -> pathlib.Path:
    raw_b64 = run_adb(
        ["exec-out", "su", "-c", f"base64 {DEVICE_LOG_PATH}"],
        binary=True,
    )
    decoded = base64.b64decode(raw_b64)
    output_path.write_bytes(decoded)
    print(f"Pulled {len(decoded)} bytes -> {output_path}")
    return output_path


def extract_rfcomm_payload(l2cap_payload: bytes) -> bytes | None:
    if len(l2cap_payload) < 5:
        return None
    ctrl = l2cap_payload[1]
    if (ctrl & 0xEF) != 0xEF:  # UIH frame
        return None
    has_credits = ctrl == 0xFF
    len_byte = l2cap_payload[2]
    hdr_len = (3 if (len_byte & 1) else 4) + (1 if has_credits else 0)
    if len(l2cap_payload) <= hdr_len + 1:
        return None
    return l2cap_payload[hdr_len:-1]


def decode_edifier_rfcomm_raw(frame: bytes):
    if len(frame) < 6 or frame[0] not in (0xAA, 0xBB) or frame[1] != 0xEC:
        return None
    cmd = frame[2]
    plen = struct.unpack(">H", frame[3:5])[0]
    if 5 + plen >= len(frame):
        return None
    csum = frame[5 + plen]
    ok = csum == (sum(frame[: 5 + plen]) & 0xFF)
    raw = frame[5 : 5 + plen]
    return cmd, ok, raw


def detect_xor_key(records: list[tuple[int, str, int, bool, bytes]]) -> int:
    for _, _, cmd, ok, raw in records:
        if not ok or not raw:
            continue
        if cmd == 0xC9:
            try:
                t_plain = raw.decode("utf-8")
                if t_plain.isprintable():
                    return 0x00
            except Exception:
                pass
            try:
                t_xor = bytes(b ^ 0xA5 for b in raw).decode("utf-8")
                if t_xor.isprintable():
                    return 0xA5
            except Exception:
                pass
        if cmd == 0xD8:
            if raw[0] in (0xC0, 0x01):
                return 0x00
            if (raw[0] ^ 0xA5) == 0xC1:
                return 0xA5
        if cmd in (0xCC, 0xC1):
            if raw[0] == 0x10:
                return 0x00
            if (raw[0] ^ 0xA5) == 0x10:
                return 0xA5
    return 0xA5


def parse_btsnoop(path: pathlib.Path, show_ble: bool, xor_override: int | None) -> None:
    data = path.read_bytes()
    if not data.startswith(b"btsnoop\x00"):
        raise ValueError(f"Not a valid btsnoop file: {path}")

    off = 16
    idx = 0
    rfcomm_records: list[tuple[int, str, str, int, bool, bytes]] = []
    ble_records: list[tuple[int, str, str, int, int, bytes]] = []

    while off + 24 <= len(data):
        _, inc_len, flags, _, ts_us = struct.unpack(">IIIIQ", data[off : off + 24])
        off += 24
        pkt = data[off : off + inc_len]
        off += inc_len
        idx += 1
        if not pkt or pkt[0] != 0x02 or len(pkt) < 9:
            continue

        direction = "RX" if (flags & 1) else "TX"
        unix_ts = (ts_us - BTSNOOP_EPOCH_OFFSET_US) / 1e6
        tstr = datetime.datetime.fromtimestamp(unix_ts).strftime("%H:%M:%S.%f")[:-3]

        l2cap = pkt[5:]
        if len(l2cap) < 4:
            continue
        _, cid = struct.unpack("<HH", l2cap[:4])
        payload = l2cap[4:]

        if cid == 0x0004 and show_ble and len(payload) >= 3:
            opcode = payload[0]
            if opcode in (0x12, 0x52, 0x1B, 0x1D):
                att_handle = struct.unpack("<H", payload[1:3])[0]
                ble_records.append((idx, tstr, direction, opcode, att_handle, payload[3:]))
            continue

        if cid >= 0x0040:
            rfcomm_frame = extract_rfcomm_payload(payload)
            if rfcomm_frame is None:
                continue
            decoded = decode_edifier_rfcomm_raw(rfcomm_frame)
            if decoded is None:
                continue
            cmd, ok, raw = decoded
            rfcomm_records.append((idx, tstr, direction, cmd, ok, raw))

    xor_key = (
        xor_override
        if xor_override is not None
        else detect_xor_key([(i, d, c, o, r) for i, _, d, c, o, r in rfcomm_records])
    )
    print(f"Detected/selected RFCOMM payload XOR key: 0x{xor_key:02X}")

    rfcomm_summary: dict[int, list[tuple[str, bool, str]]] = collections.defaultdict(list)
    ble_summary: dict[tuple[int, int], list[str]] = collections.defaultdict(list)

    for i, tstr, direction, cmd, ok, raw in rfcomm_records:
        dec = bytes(b ^ xor_key for b in raw)
        rfcomm_summary[cmd].append((direction, ok, dec.hex()))
        txt = ""
        try:
            t = dec.decode("utf-8")
            if t and t.isprintable():
                txt = f" {t!r}"
        except Exception:
            pass
        print(
            f"#{i:04d} {tstr} {direction} [RFCOMM] CMD=0x{cmd:02X} ok={ok} len={len(dec):2d} dec={dec.hex()}{txt}"
        )

    for i, tstr, direction, opcode, att_handle, val in ble_records:
        ble_summary[(att_handle, opcode)].append(val.hex())
        print(
            f"#{i:04d} {tstr} {direction} [BLE-ATT op=0x{opcode:02X} h=0x{att_handle:04X}] {val.hex()}"
        )

    print("\n=== RFCOMM CMD Summary ===")
    if not rfcomm_summary:
        print("(none)")
    for cmd in sorted(rfcomm_summary):
        seen = []
        for item in rfcomm_summary[cmd]:
            if item not in seen:
                seen.append(item)
        formatted = ", ".join(f"{d}({'ok' if ok else 'BAD'}):{hx}" for d, ok, hx in seen)
        print(f"CMD 0x{cmd:02X} ({len(rfcomm_summary[cmd]):2d}x): {formatted}")

    if show_ble and ble_summary:
        print("\n=== BLE ATT Summary ===")
        for (h, op), vals in sorted(ble_summary.items()):
            uniq = list(dict.fromkeys(vals))[:8]
            print(f"Handle 0x{h:04X} op=0x{op:02X} ({len(vals)}x): {', '.join(uniq)}")


def main() -> int:
    parser = argparse.ArgumentParser(description="QuietFlow black-box HCI snoop decoder")
    parser.add_argument("file", nargs="?", type=pathlib.Path, help="Local btsnoop_hci.log to parse")
    parser.add_argument("--pull", action="store_true", help="Pull btsnoop_hci.log from rooted ADB device first")
    parser.add_argument("--out", type=pathlib.Path, default=pathlib.Path("btsnoop_hci.log"), help="Output path for --pull")
    parser.add_argument("--enable-snoop", action="store_true", help="Set persist.bluetooth.btsnooplogmode=full")
    parser.add_argument("--disable-snoop", action="store_true", help="Set persist.bluetooth.btsnooplogmode=disabled")
    parser.add_argument("--no-ble", action="store_true", help="Hide BLE ATT packets")
    parser.add_argument("--xor", type=lambda x: int(x, 0), default=None, help="Override XOR key (e.g. 0x00 or 0xA5)")
    args = parser.parse_args()

    if args.enable_snoop:
        set_snoop_mode("full")
        if not args.pull and not args.file:
            return 0
    if args.disable_snoop:
        set_snoop_mode("disabled")
        if not args.pull and not args.file:
            return 0

    target = args.file
    if args.pull:
        target = pull_snoop_log(args.out)
    if target is None:
        parser.print_help()
        return 1
    if not target.exists():
        print(f"File not found: {target}", file=sys.stderr)
        return 1

    parse_btsnoop(target, show_ble=not args.no_ble, xor_override=args.xor)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
