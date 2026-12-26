#!/usr/bin/env python3
"""Read filtered Android btsnoop metadata, without printing any report payload."""
import collections
import statistics
import struct
import sys

for path in sys.argv[1:]:
    raw = open(path, "rb").read()
    if raw[:8] != b"btsnoop\0":
        raise ValueError("invalid btsnoop header")
    offset = 16
    notifications = collections.defaultdict(list)
    print(path)
    while offset + 24 <= len(raw):
        original, included, flags, dropped, stamp = struct.unpack_from(">IIIIQ", raw, offset)
        offset += 24
        packet = raw[offset:offset+included]
        offset += included
        if len(packet) >= 14 and packet[:3] == b"\x01\x13\x20":
            handle, minimum, maximum, latency, timeout = struct.unpack_from("<HHHHH", packet, 4)
            print(f"HCI request handle={handle}: range={minimum*1.25}-{maximum*1.25}ms latency={latency} timeout={timeout*10}ms")
        elif len(packet) >= 13 and packet[:2] == b"\x04\x3e" and packet[3] == 3:
            status, handle, interval, latency, timeout = struct.unpack_from("<BHHHH",packet,4)
            print(f"HCI update handle={handle}: interval={interval*1.25}ms latency={latency} timeout={timeout*10}ms status={status}")
        elif len(packet) >= 12 and packet[0] == 2 and flags & 1:
            header, acl_length = struct.unpack_from("<HH", packet, 1)
            l2length, cid = struct.unpack_from("<HH", packet, 5)
            if cid == 4 and (header >> 12) & 3 in (0, 2) and packet[9] == 0x1b:
                attribute = struct.unpack_from("<H", packet, 10)[0]
                key = (header & 4095, attribute, l2length - 3, len(packet)-12)
                notifications[key].append(stamp)
    for (handle, attribute, declared, logged), times in notifications.items():
        if len(times) < 10:
            continue
        gaps = [(b-a)/1000 for a,b in zip(times,times[1:])]
        print(f"ATT notification handle={handle} attr=0x{attribute:04x} length={declared} logged={logged} count={len(times)} "
              f"median={statistics.median(gaps):.3f}ms <2ms={sum(x<2 for x in gaps)} >=40ms={sum(x>=40 for x in gaps)}")
