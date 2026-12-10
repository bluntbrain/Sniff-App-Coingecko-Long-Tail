#!/usr/bin/env python3
"""Takes real screenshots of Sniff's entry screen on an emulator, status bar and all.

Run by .github/workflows/entry-screenshot.yml. It opens the app, dismisses the first-run
slides, and saves one screencap in the light theme and one in the dark theme. It also
reads the screen size, the density and the status bar height from the emulator, and
checks that the header ("Sniff" and "Connect wallet") starts below the status bar.

Exit code 0 means both screenshots were taken and the header was below the status bar.
"""
import os
import re
import subprocess
import time

import drive
from drive import OUT, SNIFF, find, dump, finish, log, shell, step, tap, wait_for

facts = []


def fact(name, value):
    facts.append(f"{name}: {value}")
    log(f"{name}: {value}")
    # A notice shows on the run page without downloading anything.
    print(f"::notice title=Entry screenshot::{name}: {value}", flush=True)


def status_bar_bottom():
    """The bottom edge of the status bar in pixels, as the window manager reports it."""
    out = shell("dumpsys window")
    m = re.search(r"statusBars\s+m?[Ff]rame=\[0,0\]\[\d+,(\d+)\]", out)
    return int(m.group(1)) if m else None


def capture(name):
    path = os.path.join(OUT, name)
    with open(path, "wb") as f:
        f.write(subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True, timeout=60).stdout)
    step(f"{name} saved", os.path.getsize(path) > 10000, f"{os.path.getsize(path)} bytes")


def open_entry(theme):
    shell(f"am force-stop {SNIFF}")
    shell(f"cmd uimode night {'yes' if theme == 'dark' else 'no'}")
    time.sleep(2)
    shell(f"am start -n {SNIFF}/.MainActivity")
    if theme == "light" and wait_for(25, text="Skip") is not None:
        step("intro slides dismissed", tap(text="Skip", scroll=False))
    step(f"{theme}: entry screen is up", wait_for(40, text="Token address") is not None)
    time.sleep(4)  # let the first frame of the mascot settle


def main():
    os.makedirs(OUT, exist_ok=True)
    shell("svc power stayon true")
    shell("input keyevent 82")
    shell("am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null")
    time.sleep(15)

    size = re.search(r"(\d+)x(\d+)", shell("wm size"))
    density = re.search(r"(\d+)", shell("wm density"))
    dpi = int(density.group(1)) if density else 0
    fact("screen size (px)", f"{size.group(1)}x{size.group(2)}" if size else "unknown")
    fact("density (dpi)", dpi or "unknown")
    if size and dpi:
        fact("screen size (dp)", f"{int(size.group(1)) * 160 // dpi}x{int(size.group(2)) * 160 // dpi}")
    cutout = [l.strip() for l in shell("dumpsys display").splitlines() if "cutout" in l.lower()]
    fact("display cutout", cutout[0][:300] if cutout else "none reported")

    for theme in ("light", "dark"):
        open_entry(theme)
        bar = status_bar_bottom()
        nodes = dump()
        title = find(nodes, text="Sniff")
        wallet = find(nodes, text="Connect wallet")
        if theme == "light":
            fact("status bar height (px)", bar if bar is not None else "unknown")
            if bar is not None and dpi:
                fact("status bar height (dp)", round(bar * 160 / dpi, 1))
        fact(f"{theme}: header top (px)", f"Sniff {title[1] if title else '?'}, Connect wallet {wallet[1] if wallet else '?'}")
        step(
            f"{theme}: header starts below the status bar",
            bar is not None and title is not None and wallet is not None and title[1] >= bar and wallet[1] >= bar,
            f"status bar ends at {bar}px",
        )
        capture(f"entry-emulator-{theme}.png")

    shell("cmd uimode night no")
    with open(os.path.join(OUT, "entry-report.txt"), "w") as f:
        f.write(f"commit: {os.environ.get('GITHUB_SHA', 'unknown')}\n")
        f.write("\n".join(facts) + "\n")
    finish()


if __name__ == "__main__":
    main()
