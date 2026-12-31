#!/usr/bin/env python3
"""Builds the demo flight asset from the owner's private flight library.

    python3 tools/demo/build_demo.py <library folder> <out.zip> [seconds between points, default 3]

Reads every IGC file under the library's year folders and writes one zip of thinned IGC files:
  - fixes without a position (0,0) or marked invalid (V) are dropped;
  - a recording is trimmed to its moving part (a minute or two of standing still kept either side), so a vario left on
    after landing does not add hours;
  - one fix is kept every N seconds (3 is the most the app's landing rule allows: it wants 20 fixes a minute);
  - the header is reduced to the date, the pilot name shown in the app and the logger type; the
    security record (G) is dropped, since a thinned file is no longer the signed original.
Nothing else from the library goes into the app. Run by hand when the library changes; the zip is
committed as app/src/main/assets/demo/flights.zip.
"""
import datetime, glob, math, os, sys, zipfile

PILOT = "Aninder Singh"
MOVE_MS = 3.0        # metres a second over MOVE_WIN seconds counts as moving
MOVE_WIN = 10
PAD_BEFORE = 60      # seconds kept before the first movement
PAD_AFTER = 120      # and after the last: the app calls a landing after 60 s of standing still
MIN_SPAN = 150       # seconds of moving part (padding included); shorter is not a flight
MIN_FIXES = 30       # and at least this many fixes after thinning (the app's own import rule)
GAP_S = 1800         # a pause this long with no movement ends the flight part


def parse(path):
    date = None
    fixes = []  # (second of recording, lat, lon, line)
    day = 0
    last = None
    for raw in open(path, encoding="latin-1"):
        line = raw.strip()
        if line.startswith("HFDTE") and date is None:
            digits = "".join(ch for ch in line[5:] if ch.isdigit())[:6]
            date = digits
        if not line.startswith("B") or len(line) < 35:
            continue
        try:
            t = int(line[1:3]) * 3600 + int(line[3:5]) * 60 + int(line[5:7])
            lat = int(line[7:9]) + int(line[9:14]) / 60000.0
            lon = int(line[15:18]) + int(line[18:23]) / 60000.0
        except ValueError:
            continue
        if line[14] == "S": lat = -lat
        if line[23] == "W": lon = -lon
        if line[24] != "A" or (abs(lat) < 1e-6 and abs(lon) < 1e-6):
            continue
        if last is not None and t + day * 86400 < last - 43200:
            day += 1  # past midnight UTC
        t += day * 86400
        if last is not None and t <= last:
            continue
        last = t
        fixes.append((t, lat, lon, line[:35]))
    return date, fixes


def dist(a, b):
    x = math.radians(b[2] - a[2]) * math.cos(math.radians((a[1] + b[1]) / 2))
    y = math.radians(b[1] - a[1])
    return 6371000.0 * math.hypot(x, y)


def moving_part(fixes):
    """The longest stretch of movement, pauses under GAP_S joined, with a little standing still kept either side."""
    moving = []
    j = 0
    for i in range(len(fixes)):
        while fixes[i][0] - fixes[j][0] > MOVE_WIN: j += 1
        dt = fixes[i][0] - fixes[j][0]
        if dt >= MOVE_WIN // 2 and dist(fixes[j], fixes[i]) / dt >= MOVE_MS:
            moving.append(fixes[i][0])
    if not moving: return []
    runs = [[moving[0], moving[0]]]
    for t in moving[1:]:
        if t - runs[-1][1] > GAP_S: runs.append([t, t])
        else: runs[-1][1] = t
    a, b = max(runs, key=lambda r: r[1] - r[0])
    return [f for f in fixes if a - PAD_BEFORE <= f[0] <= b + PAD_AFTER]


def thin(fixes, step):
    out = []
    nxt = None
    for f in fixes:
        if nxt is None or f[0] >= nxt:
            out.append(f)
            nxt = f[0] + step
    if out and out[-1] is not fixes[-1]: out.append(fixes[-1])
    return out


def main():
    lib, out = sys.argv[1], sys.argv[2]
    step = int(sys.argv[3]) if len(sys.argv) > 3 else 3
    # Newest first: the app adds them in this order, so the latest flights show first.
    files = sorted(glob.glob(os.path.join(lib, "20*", "*.igc")), reverse=True)
    kept = 0; hours = 0.0; points = 0; skipped = []
    seen = set()
    entries = []
    for path in files:
        date, fixes = parse(path)
        part = moving_part(fixes) if date else []
        t = thin(part, step)
        if not part or part[-1][0] - part[0][0] < MIN_SPAN or len(t) < MIN_FIXES:
            skipped.append(os.path.basename(path)); continue
        # The date line is the day of the first fix kept (a trimmed recording may start a day later).
        dd, mm, yy = int(date[0:2]), int(date[2:4]), int(date[4:6])
        day = datetime.date(2000 + yy, mm, dd) + datetime.timedelta(days=t[0][0] // 86400)
        name = "%s-%s.igc" % (day.strftime("%Y%m%d"), t[0][3][1:7])
        if name in seen: skipped.append(os.path.basename(path) + " (same start)"); continue
        seen.add(name)
        head = ["AXGD000 Garud demo", "HFDTE%s" % day.strftime("%d%m%y"), "HFPLTPILOTINCHARGE:" + PILOT,
                "HFGTYGLIDERTYPE:", "HFFTYFRTYPE:MipFly vario, thinned for the Garud demo"]
        body = [f[3] for f in t]
        entries.append((name, "\r\n".join(head + body) + "\r\n"))
        kept += 1; points += len(t); hours += (t[-1][0] - t[0][0]) / 3600.0
    # count.txt first, so the app can say "120 of 367" while it reads the rest.
    with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as z:
        for name, text in [("count.txt", str(kept))] + entries:
            info = zipfile.ZipInfo(name, (1980, 1, 1, 0, 0, 0))  # fixed date: the same input gives the same zip
            info.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(info, text, compresslevel=9)
    print("flights %d, hours %.0f, points %d, zip %.1f MB, skipped %d" % (kept, hours, points, os.path.getsize(out) / 1e6, len(skipped)))
    for s in skipped: print("  skipped", s)


if __name__ == "__main__":
    main()
