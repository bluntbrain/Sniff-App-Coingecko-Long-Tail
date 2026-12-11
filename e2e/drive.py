#!/usr/bin/env python3
"""Drives Sniff and the Solana Mobile mock wallet on an emulator with adb.

Run by .github/workflows/e2e-emulator.yml. It taps real buttons, like a person would,
and saves a screenshot after every step. It uses no keys and no secrets: the wallet
makes its own throwaway keypair on the emulator, and Sniff talks to the public proxy.

Exit code 0 means every step below was seen on screen. Anything else is a failure.
"""
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

OUT = os.environ.get("E2E_OUT", "e2e-out")
SNIFF = "app.sniff.seeker"
WALLET = "com.solana.mwallet"
PIN = "1234"
TOKENS = [
    ("wrapped-sol", "So11111111111111111111111111111111111111112"),
    # The app's example token (Example.ADDRESS): Claudia on Solana.
    ("claudia", "2j5SaS7xy776qCBpyPQbZjyQSAtKiFgrwjfErthnW2ZM"),
]
VERDICTS = ["Pass", "Caution", "Danger"]

step_no = 0
results = []


def adb(*args, check=False, timeout=60):
    proc = subprocess.run(["adb", *args], capture_output=True, text=True, timeout=timeout)
    if check and proc.returncode != 0:
        raise RuntimeError(f"adb {' '.join(args)} failed: {proc.stderr.strip()}")
    return proc.stdout


def shell(cmd, **kw):
    return adb("shell", cmd, **kw)


def log(msg):
    print(f"[e2e] {msg}", flush=True)


def shot(name):
    global step_no
    step_no += 1
    # Artifact uploads reject some characters in file names, such as a colon.
    safe = re.sub(r"[^A-Za-z0-9._-]+", "-", name).strip("-")
    path = os.path.join(OUT, f"{step_no:02d}-{safe}.png")
    with open(path, "wb") as f:
        f.write(subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True, timeout=60).stdout)
    log(f"screenshot {path}")


def dump():
    """Returns the visible UI nodes as (text, content-desc, resource-id, bounds)."""
    for _ in range(4):
        shell("uiautomator dump /sdcard/ui.xml >/dev/null 2>&1")
        xml = adb("exec-out", "cat", "/sdcard/ui.xml")
        try:
            root = ET.fromstring(xml)
        except ET.ParseError:
            time.sleep(1)
            continue
        nodes = []
        for n in root.iter("node"):
            m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", n.get("bounds", ""))
            if not m:
                continue
            x1, y1, x2, y2 = map(int, m.groups())
            nodes.append((n.get("text", ""), n.get("content-desc", ""), n.get("resource-id", ""), (x1, y1, x2, y2)))
        # A slow emulator sometimes shows "... isn't responding". Tap Wait and look again.
        if any("isn't responding" in t for t, _, _, _ in nodes):
            wait = next((b for t, _, _, b in nodes if t == "Wait"), None)
            log("dismissing an \"isn't responding\" dialog")
            if wait:
                tap_bounds(wait)
            else:
                shell("input keyevent 4")
            time.sleep(3)
            continue
        return nodes
    return []


def texts(nodes=None):
    nodes = dump() if nodes is None else nodes
    return [t for n in nodes for t in (n[0], n[1]) if t]


def find(nodes, text=None, rid=None, contains=None, desc=None):
    for t, d, r, b in nodes:
        if b[2] <= b[0] or b[3] <= b[1]:
            continue
        if rid and r == rid:
            return b
        if desc and d == desc:
            return b
        if text and (t == text or d == text):
            return b
        if contains and (contains in t or contains in d):
            return b
    return None


def wait_for(timeout=30, **what):
    end = time.time() + timeout
    while time.time() < end:
        nodes = dump()
        b = find(nodes, **what)
        if b:
            return b
        time.sleep(1)
    return None


def tap_bounds(b):
    shell(f"input tap {(b[0] + b[2]) // 2} {(b[1] + b[3]) // 2}")


def tap(timeout=30, scroll=True, **what):
    """Taps a node. Scrolls down a little if it is not on screen yet."""
    end = time.time() + timeout
    swipes = 0
    while time.time() < end:
        b = find(dump(), **what)
        if b:
            tap_bounds(b)
            return True
        if scroll and swipes < 4:
            shell("input swipe 540 1500 540 900 200")
            swipes += 1
        time.sleep(1)
    return False


def step(name, ok, detail=""):
    results.append((name, ok, detail))
    log(f"{'PASS' if ok else 'FAIL'}  {name}  {detail}")
    if not ok:
        shot(f"FAILED-{name.replace(' ', '-')}")
        log("on screen: " + " | ".join(texts())[:1500])
        finish()


def finish():
    with open(os.path.join(OUT, "summary.txt"), "w") as f:
        for name, ok, detail in results:
            f.write(f"{'PASS' if ok else 'FAIL'}  {name}  {detail}\n")
    failed = [r for r in results if not r[1]]
    log("SUMMARY: " + ("all steps passed" if not failed else f"FAILED at: {failed[0][0]}"))
    sys.exit(1 if failed else 0)


def enter_pin_if_asked(wait=8):
    """The mock wallet unlocks with the screen lock. Types the test PIN if a prompt is up."""
    end = time.time() + wait
    while time.time() < end:
        nodes = dump()
        joined = " ".join(texts(nodes))
        if "Log in to" in joined or "PIN" in joined or "Use PIN" in joined:
            use_pin = find(nodes, text="Use PIN")
            if use_pin:
                tap_bounds(use_pin)
                time.sleep(1)
            shot("pin-prompt")
            shell(f"input text {PIN}")
            shell("input keyevent 66")
            time.sleep(2)
            return True
        time.sleep(1)
    return False


def main():
    os.makedirs(OUT, exist_ok=True)

    # Test-only device setup. A screen lock is needed because the mock wallet keeps its
    # key behind it. No animations and no soft keyboard make taps predictable.
    shell(f"locksettings set-pin {PIN}")
    shell("settings put secure show_ime_with_hard_keyboard 0")
    shell("svc power stayon true")
    shell("input keyevent 82")
    shell("am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null")

    # Give a freshly booted emulator time to settle before the first tap.
    time.sleep(20)
    dump()

    # 1. Unlock the mock wallet for 15 minutes, as its README says to.
    shell(f"am start -n {WALLET}/.MainActivity")
    if wait_for(30, rid=f"{WALLET}:id/button") is None:
        shell(f"am start -n {WALLET}/.MainActivity")
    step("mock wallet opens", wait_for(60, rid=f"{WALLET}:id/button") is not None)
    shot("wallet-home")
    tap(rid=f"{WALLET}:id/button", scroll=False)
    step("wallet asks for the screen lock", enter_pin_if_asked(15))
    time.sleep(2)
    shot("wallet-after-authenticate")

    # 2. Sniff home.
    shell(f"am start -n {SNIFF}/.MainActivity")
    # First launch shows the onboarding slides. Skip them.
    if wait_for(25, text="Skip") is not None:
        shot("sniff-onboarding")
        step("skip onboarding", tap(text="Skip", scroll=False))
    step("Sniff home opens", wait_for(40, text="Token address") is not None)
    shot("sniff-home")

    # 3. Connect the wallet.
    step("open wallet screen", tap(text="Connect wallet", scroll=False))
    step("wallet screen shows", wait_for(20, text="Connect your wallet") is not None)
    shot("sniff-wallet-screen")
    step("tap Connect wallet", tap(text="Connect wallet"))
    step("mock wallet asks to connect", wait_for(40, rid=f"{WALLET}:id/btn_connect") is not None)
    shot("wallet-connect-request")
    seen = " ".join(texts())
    step("wallet shows the Sniff identity", "Sniff" in seen, "")
    tap(rid=f"{WALLET}:id/btn_connect", scroll=False)
    enter_pin_if_asked(4)
    step("Sniff shows Wallet connected", wait_for(40, text="Wallet connected") is not None)
    shot("sniff-connected")

    # 4. Sign the sign-in message.
    step("tap Sign in with wallet", tap(text="Sign in with wallet"))
    step("mock wallet asks to sign", wait_for(40, rid=f"{WALLET}:id/btn_approve") is not None)
    shot("wallet-sign-request")
    seen = " ".join(texts())
    step("wallet shows the Sniff sign-in message", "Sniff wants you to sign in" in seen and "Nonce:" in seen)
    tap(rid=f"{WALLET}:id/btn_approve", scroll=False)
    enter_pin_if_asked(4)
    step("Sniff shows You're signed in", wait_for(40, text="You're signed in") is not None)
    shot("sniff-signed-in")

    # 5. Back to home. The wallet button now shows the short address.
    step("back to home", tap(text="Back", scroll=False))
    step("home shows again", wait_for(20, text="Token address") is not None)
    shot("sniff-home-connected")

    # 6. Check real tokens through the live proxy.
    for name, address in TOKENS:
        wait_for(20, text="Token address")
        nodes = dump()
        target = find(nodes, text="Paste the address here") or find(nodes, desc="Token address")
        step(f"{name}: address field found", target is not None)
        tap_bounds(target)
        time.sleep(1)
        step(f"{name}: full address typed", type_address(address))
        shell("input keyevent 111")  # ESC: hides a soft keyboard if one came up
        time.sleep(1)
        shot(f"{name}-address-typed")
        step(f"{name}: tap Check", tap(text="Check"))
        step(f"{name}: result screen shows", wait_for(60, text="SNIFF VERDICT") is not None)
        seen = texts()
        verdict = next((v for v in VERDICTS if v in seen), None)
        step(f"{name}: verdict on screen", verdict is not None, verdict or "")
        step(f"{name}: CoinGecko attribution on screen", wait_scroll_for("Data by CoinGecko API"))
        shell("input swipe 540 900 540 1700 200")
        time.sleep(1)
        shot(f"{name}-result-top")
        shell("input swipe 540 1600 540 600 300")
        time.sleep(1)
        shot(f"{name}-result-bottom")
        step(f"{name}: back to home", tap(text="Check another token"))
        step(f"{name}: home shows again", wait_for(20, text="Token address") is not None)

    # 7. Share to check: send text with a link, the way another app's share sheet would.
    shared = f"look at this https://example.com/solana/tokens/{TOKENS[-1][1]}"
    shell(f"am start -a android.intent.action.SEND -t text/plain -n {SNIFF}/.MainActivity --es android.intent.extra.TEXT '{shared}'")
    step("share: result screen shows", wait_for(60, text="SNIFF VERDICT") is not None)
    shot("share-result")

    finish()


def type_address(address):
    """Types in short pieces and checks the box shows every character. Retries if not."""
    for _ in range(3):
        for i in range(0, len(address), 6):
            shell(f"input text {address[i:i + 6]}")
            time.sleep(0.4)
        time.sleep(1)
        if find(dump(), text=address):
            return True
        log("typed text did not match, clearing and retrying: " + " | ".join(texts())[:300])
        shell("input keyevent 123")  # move to the end
        shell("input keyevent " + " ".join(["67"] * 70))  # delete everything
        time.sleep(1)
    return False


def wait_scroll_for(text):
    for _ in range(12):
        if find(dump(), text=text):
            return True
        shell("input swipe 540 1500 540 800 200")
        time.sleep(1)
    return False


if __name__ == "__main__":
    try:
        main()
    except SystemExit:
        raise
    except Exception as e:  # keep the evidence even if the driver itself breaks
        log(f"driver error: {e!r}")
        try:
            shot("driver-error")
        except Exception:
            pass
        results.append(("driver ran without errors", False, repr(e)))
        finish()
