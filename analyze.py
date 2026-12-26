#!/usr/bin/env python3
"""Summarize getevent -lt output from the verified touchpad node."""
import re
import statistics
import sys

for path in sys.argv[1:]:
    times = []
    contiguous = []
    previous = None
    active = set()
    slot = 0
    dirty = reset = False
    starts = ends = drops = buttons = 0
    for line in open(path):
        match = re.match(r"\[\s*([\d.]+)\]\s+(\S+)\s+(\S+)\s+(\S+)", line)
        if not match:
            continue
        timestamp, event, code, value = match.groups()
        now = float(timestamp)
        if event == "EV_ABS":
            if code == "ABS_MT_SLOT":
                slot = int(value, 16)
            elif code == "ABS_MT_TRACKING_ID":
                reset = True
                if value == "ffffffff":
                    active.discard(slot)
                    ends += 1
                else:
                    active.add(slot)
                    starts += 1
            elif code in ("ABS_MT_POSITION_X", "ABS_MT_POSITION_Y"):
                dirty = True
        elif event == "EV_KEY" and code in ("BTN_LEFT", "BTN_MOUSE", "BTN_RIGHT"):
            buttons += 1
        elif code == "SYN_DROPPED":
            drops += 1
            previous = None
            active.clear()
            dirty = False
        elif code == "SYN_REPORT":
            if reset or len(active) != 1:
                previous = None
            if dirty:
                times.append(now)
                if len(active) == 1:
                    if previous is not None:
                        contiguous.append((now - previous) * 1000)
                    previous = now
            dirty = reset = False
    gaps = [(b-a)*1000 for a,b in zip(times,times[1:])]
    print(path)
    print(f"movement frames={len(times)} tracking starts/ends={starts}/{ends} buttons={buttons} drops={drops}")
    if times:
        print(f"first-to-last moving frame={times[-1]-times[0]:.3f}s")
    for label, values in (("all adjacent movement", gaps), ("same single-contact movement", contiguous)):
        if values:
            print(f"{label}: n={len(values)}, median={statistics.median(values):.3f}ms, "
                  f"<2ms={sum(x < 2 for x in values)}, >=40ms={sum(x >= 40 for x in values)}, "
                  f"maximum={max(values):.3f}ms")
