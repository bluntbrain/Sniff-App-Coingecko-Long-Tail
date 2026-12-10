#!/usr/bin/env python3
"""Takes real screenshots of the cirBTC result screen on an emulator.

Run by .github/workflows/verdict-screenshot.yml. It opens Sniff, types the cirBTC
address (Circle Wrapped BTC on Arc), runs a real check through the live proxy, and
saves the result screen: the verdict card, then the reasons under it.

It fails unless the screen says "Danger" and names both the pool-excluded top 10
concentration and the single big wallet. The words it read are written to the report.
"""
import os
import re
import subprocess
import time

from drive import OUT, SNIFF, dump, find, finish, log, shell, step, tap, texts, wait_for

CIRBTC = "0x171a4217b86a807a64eb94757db6849fb4bdbaa0"
TOP10 = "Top 10 wallets excluding identified pools:"
WALLET = "One wallet that isn't an identified pool holds"
lines = []


def note(text):
    lines.append(text)
    log(text)
    print(f"::notice title=Verdict screenshot::{text}", flush=True)


def capture(name):
    path = os.path.join(OUT, name)
    with open(path, "wb") as f:
        f.write(subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True, timeout=60).stdout)
    step(f"{name} saved", os.path.getsize(path) > 10000, f"{os.path.getsize(path)} bytes")


def set_address(address):
    """Clears the address box and types into it. The box is just left of its Paste button."""
    paste = wait_for(15, text="Paste")
    if paste is None:
        return False
    for _ in range(3):
        shell(f"input tap {max(paste[0] - 300, 80)} {(paste[1] + paste[3]) // 2}")
        time.sleep(1)
        shell("input keyevent 123")
        shell("input keyevent " + " ".join(["67"] * 70))
        time.sleep(1)
        for i in range(0, len(address), 6):
            shell(f"input text {address[i:i + 6]}")
            time.sleep(0.4)
        shell("input keyevent 111")
        time.sleep(1)
        if find(dump(), text=address):
            return True
    return False


def main():
    os.makedirs(OUT, exist_ok=True)
    shell("svc power stayon true")
    shell("input keyevent 82")
    shell("am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null")
    time.sleep(15)
    shell("cmd uimode night no")
    shell(f"am force-stop {SNIFF}")
    shell(f"am start -n {SNIFF}/.MainActivity")
    if wait_for(25, text="Skip") is not None:
        step("intro slides dismissed", tap(text="Skip", scroll=False))
    step("entry screen is up", wait_for(40, text="Token address") is not None)

    step("cirBTC address typed in full", set_address(CIRBTC))
    step("Check button tapped", tap(text="Check", scroll=False))
    step("verdict card shows", wait_for(90, text="SNIFF VERDICT") is not None)
    time.sleep(4)

    seen = texts()
    step('the verdict reads "Danger"', "Danger" in seen, " | ".join(seen)[:300])
    step('"Looks normal" is nowhere on the screen', not any("Looks normal" in t for t in seen))
    headline = next((t for t in seen if re.match(r"\d+ red flags? in \d+ of \d+ checks", t)), None)
    step("the line under the verdict counts the red flags and the checks", headline is not None)
    note(f"verdict: {'Danger' if 'Danger' in seen else 'not Danger'}")
    note(f"under the verdict: {headline}")
    capture("verdict-danger-cirbtc.png")

    # Scroll until both reasons are on one screen, then save that too.
    top10 = wallet = None
    for _ in range(8):
        seen = texts()
        top10 = next((t for t in seen if t.startswith(TOP10)), None)
        wallet = next((t for t in seen if t.startswith(WALLET)), None)
        if top10 and wallet:
            break
        shell("input swipe 540 1700 540 1100 400")
        time.sleep(1.5)
    step("a reason names the pool-excluded top 10 concentration", top10 is not None, top10 or "not found")
    step("a reason names the single big wallet", wallet is not None, wallet or "not found")
    note(f"reason: {top10}")
    note(f"reason: {wallet}")
    capture("verdict-danger-cirbtc-reasons.png")

    with open(os.path.join(OUT, "verdict-report.txt"), "w") as f:
        f.write(f"commit: {os.environ.get('GITHUB_SHA', 'unknown')}\n")
        f.write(f"token: cirBTC {CIRBTC} on arc, live data through the proxy\n")
        f.write("\n".join(lines) + "\n")
    finish()


if __name__ == "__main__":
    main()
