#!/usr/bin/env python3
"""End-to-end pass: every screen and state of Sniff, in the light and the dark theme.

Run by .github/workflows/e2e-full.yml on an emulator, with Solana Mobile's mock wallet.
It taps the real app. Token checks go through the live proxy, so verdicts are whatever
the live data gives today. Nothing is staged and no check is skipped to get a pass.

For each theme it clears the app's data and then covers:
  the first-run slides, the entry screen, loading, a verdict from the example token,
  Explore, a "Caution" and a "Danger" verdict found by checking trending tokens,
  a bad address, a Bitcoin address (a chain Sniff cannot check), an address the proxy
  answers with an error (404), no network, then the wallet: connect, sign, signed in,
  disconnect.

After every screenshot it checks that the app did not crash and the screen is not blank.
Unlike drive.py it does not stop at the first failure: it writes down what failed, goes
on with the next part, and exits 1 at the end if anything failed.

It writes report.md: a plain list of what works and what does not, with file names.
"""
import os
import subprocess
import sys
import time

from PIL import Image

import drive
from drive import OUT, WALLET, adb, dump, enter_pin_if_asked, find, log, shell, tap, tap_bounds, texts, wait_for, wait_scroll_for

SNIFF = os.environ.get("SNIFF_PACKAGE", drive.SNIFF)
SNIFF_ACTIVITY = f"{SNIFF}/app.sniff.seeker.MainActivity"

# The app's example token (Example.ADDRESS in the app). Claudia on Solana. An example, not a recommendation.
EXAMPLE = "2j5SaS7xy776qCBpyPQbZjyQSAtKiFgrwjfErthnW2ZM"
EXAMPLE_NAME = "CLAUDIA"
# Tokens that passed on 10 December 2026. Live data moves, so each is only a candidate.
PASS_CANDIDATES = [
    ("TripleT", "J8PSdNP3QewKq2Z1JJJFDMaqF7KcaiJhR7gbr5KZpump"),
    ("TWO", "7jHGjfwer6d7eMjvPuHJdxpRxsQk7TDZ7BxVyHEFpump"),
]
BAD_ADDRESS = "hello123"
BITCOIN_ADDRESS = "bc1qxy2kgdygjrsqtzq2n0yrf2493p83kkfjhx0wlh"
# The System Program: a real Solana address that is not a token. The proxy answers 404.
NOT_A_TOKEN = "11111111111111111111111111111111"
ATTRIBUTION = "Data by CoinGecko API"
MAX_TRENDING_CHECKS = 14

results = []  # (theme, name, ok, detail, file)
theme = "setup"
shot_no = 0


class Stop(Exception):
    """This part cannot go on. The next part still runs."""


def record(name, ok, detail="", file=""):
    results.append((theme, name, ok, detail, file))
    log(f"{'PASS' if ok else 'FAIL'}  [{theme}] {name}  {detail}  {file}")
    if not ok:
        print(f"::error title=E2E {theme}::{name}. {detail}", flush=True)
    return ok


def need(name, ok, detail="", file=""):
    """A check the rest of this part depends on."""
    if not record(name, ok, detail, file):
        if not file:
            capture(f"FAILED-{name}", checked=False)
        log("on screen: " + " | ".join(texts())[:1200])
        raise Stop(name)


def capture(name, checked=True):
    """Saves a screenshot, then checks for a crash and a blank screen. Returns the file name."""
    global shot_no
    shot_no += 1
    safe = "".join(c if c.isalnum() or c in "._-" else "-" for c in name).strip("-")
    file = f"{theme}-{shot_no:02d}-{safe}.png"
    path = os.path.join(OUT, file)
    with open(path, "wb") as f:
        f.write(subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True, timeout=60).stdout)
    log(f"screenshot {file}")
    if checked:
        check_not_blank(name, path, file)
        check_no_crash(name, file)
    return file


def check_not_blank(name, path, file):
    """A blank screen is one flat colour. A real screen has text, so it has many colours."""
    try:
        small = Image.open(path).convert("RGB").resize((108, 240))
        colours = len(set(small.getdata()))
    except Exception as e:  # an unreadable screenshot is a failure too
        record(f"{name}: screenshot can be read", False, str(e), file)
        return
    if colours < 12:
        record(f"{name}: screen is not blank", False, f"only {colours} colours on screen", file)


def check_no_crash(name, file=""):
    """Reads Android's crash log. Any crash of Sniff fails loudly and restarts the app."""
    crash = adb("logcat", "-b", "crash", "-d")
    if SNIFF in crash:
        with open(os.path.join(OUT, "crashes.txt"), "a") as f:
            f.write(f"--- [{theme}] at {name}\n{crash}\n")
        adb("logcat", "-b", "crash", "-c")
        record(f"{name}: app did not crash", False, "crash trace is in crashes.txt", file)
        shell(f"am start -n {SNIFF_ACTIVITY}")
        time.sleep(5)
        raise Stop("crash")
    if not shell(f"pidof {SNIFF}").strip():
        record(f"{name}: app is still running", False, "no Sniff process", file)
        shell(f"am start -n {SNIFF_ACTIVITY}")
        time.sleep(5)
        raise Stop("app not running")


def verdict_on_screen():
    """The verdict headline: exactly "Pass", "Caution" or "Danger". Reason labels are in capitals."""
    seen = texts()
    for v in ("Danger", "Pass", "Caution"):
        if v in seen:
            return v
    return None


def on_entry(timeout=6):
    return wait_for(timeout, contains="Try an example") is not None


def go_to_entry():
    """Back key until the entry screen is up. Never pressed on the entry screen itself."""
    for _ in range(5):
        if on_entry(4):
            return True
        shell("input keyevent 4")
    return on_entry(6)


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
        shell("input keyevent 111")  # hides a soft keyboard if one came up
        time.sleep(1)
        if find(dump(), text=address):
            return True
    return False


def check_address(address):
    need(f"address typed in full: {address[:10]}", set_address(address))
    need("Check button tapped", tap(text="Check", scroll=False))


def attribution_here(what):
    """CoinGecko's credit must be on any screen that shows its data. Scrolls a result to find it."""
    ok = wait_scroll_for(ATTRIBUTION)
    file = capture(f"{what}-attribution")
    record(f"{what}: Data by CoinGecko API is visible", ok, file=file)


def unlock_wallet():
    """The mock wallet keeps its key behind the screen lock and stays unlocked 15 minutes."""
    shell(f"am start -n {WALLET}/.MainActivity")
    if wait_for(30, rid=f"{WALLET}:id/button") is None:
        shell(f"am start -n {WALLET}/.MainActivity")
    need("mock wallet opens", wait_for(60, rid=f"{WALLET}:id/button") is not None)
    tap(rid=f"{WALLET}:id/button", scroll=False)
    enter_pin_if_asked(15)
    time.sleep(2)
    shell(f"am force-stop {WALLET}")


def part(name, fn):
    """Runs one part. A failure inside it is written down and the next part still runs."""
    log(f"--- [{theme}] {name}")
    try:
        fn()
    except Stop as e:
        log(f"[{theme}] {name} stopped at: {e}")
    except Exception as e:  # a bug in this script must not hide as a pass
        record(f"{name}: test script ran", False, f"{type(e).__name__}: {e}")


def first_run():
    shell(f"am force-stop {SNIFF}")
    shell(f"pm clear {SNIFF}")
    shell(f"cmd uimode night {'yes' if theme == 'dark' else 'no'}")
    time.sleep(2)
    shell(f"am start -n {SNIFF_ACTIVITY}")
    need("app opens on the first-run slides", wait_for(40, text="Skip") is not None)
    record("first-run slides", True, file=capture("onboarding"))
    need("Skip leaves the slides", tap(text="Skip", scroll=False))
    need("entry screen opens", wait_for(40, text="Token address") is not None)
    time.sleep(3)
    file = capture("entry")
    record("entry screen", True, file=file)
    record("entry: Data by CoinGecko API is visible", find(dump(), text=ATTRIBUTION) is not None, file=file)


def happy_check():
    need("on the entry screen", go_to_entry())
    # Slow the emulator's network a little so the loading state stays up long enough to see.
    adb("emu", "network", "delay", "800")
    try:
        check_address(EXAMPLE)
        time.sleep(0.3)
        file = capture("loading")
        seen = " ".join(texts())
        record("loading state (Sniffing…)", "Sniffing" in seen, "" if "Sniffing" in seen else "the check finished before the loading text could be read", file)
    finally:
        adb("emu", "network", "delay", "none")
    need("verdict card shows for the example token", wait_for(90, text="SNIFF VERDICT") is not None)
    verdict = verdict_on_screen()
    file = capture("verdict-example")
    record(f"verdict for {EXAMPLE_NAME} from live data", verdict is not None, verdict or "no verdict text", file)
    attribution_here("verdict-example")
    need("back key returns to the entry screen", go_to_entry())

    # A pass needs every main check to run clear on live data, so a few tokens are tried in turn.
    tried = [f"{EXAMPLE_NAME}: {verdict}"]
    passed = verdict == "Pass"
    if passed:
        record("verdict pass (Pass)", True, EXAMPLE_NAME, file)
    for name, address in PASS_CANDIDATES:
        if passed:
            break
        check_address(address)
        if wait_for(90, text="SNIFF VERDICT") is None:
            tried.append(f"{name}: no verdict card")
        else:
            got = verdict_on_screen()
            tried.append(f"{name}: {got}")
            if got == "Pass":
                passed = True
                record("verdict pass (Pass)", True, name, capture("verdict-pass"))
                attribution_here("verdict-pass")
        need("back key returns to the entry screen", go_to_entry())
    if not passed:
        record("verdict pass (Pass)", False, "no token tried gave a pass today: " + "; ".join(tried))


def explore_and_verdicts():
    need("on the entry screen", go_to_entry())
    need("Explore opens", tap(text="Explore trending", scroll=False))
    need("Explore shows trending tokens", wait_for(60, contains="Trending on") is not None)
    time.sleep(3)
    file = capture("explore")
    record("Explore", True, file=file)
    record("Explore: Data by CoinGecko API is visible", wait_for(20, text=ATTRIBUTION) is not None, file=file)

    # Check trending tokens until a Caution and a Danger verdict have been seen.
    wanted = {"Caution": "verdict-caution", "Danger": "verdict-danger"}
    seen_verdicts = []
    tried = set()
    checks = 0
    for chain in (None, "Ethereum", "Base"):
        if not wanted or checks >= MAX_TRENDING_CHECKS:
            break
        if chain:
            shell("input swipe 540 900 540 1900 300")  # back to the top, where the filter is
            time.sleep(1)
            if not tap(text=chain, scroll=False, timeout=10):
                continue
            if wait_for(60, text=f"Trending on {chain}") is None:
                record(f"Explore: chain filter switches to {chain}", False, file=capture(f"explore-{chain}-FAILED"))
                continue
            time.sleep(2)
            record(f"Explore: chain filter switches to {chain}", True, file=capture(f"explore-{chain.lower()}"))
        swipes = 0
        while wanted and checks < MAX_TRENDING_CHECKS:
            rows = [(t, b) for t, _, _, b in dump() if " · " in t and 500 < b[1] and b[3] < 2200 and t not in tried]
            if not rows:
                if swipes >= 3:
                    break
                shell("input swipe 540 1700 540 900 400")
                swipes += 1
                time.sleep(1)
                continue
            label, bounds = rows[0]
            tried.add(label)
            checks += 1
            tap_bounds(bounds)
            if wait_for(75, text="SNIFF VERDICT") is None:
                capture(f"trending-{checks}-no-verdict")
                seen_verdicts.append(f"{label}: no verdict card")
            else:
                verdict = verdict_on_screen()
                seen_verdicts.append(f"{label}: {verdict}")
                if verdict in wanted:
                    name = wanted.pop(verdict)
                    shell("input swipe 540 900 540 1900 300")
                    time.sleep(1)
                    record(f"{name} ({verdict})", True, label, capture(name))
                    attribution_here(name)
                else:
                    check_no_crash(f"trending check {checks}")
            shell("input keyevent 4")
            if wait_for(15, contains="Trending on") is None:
                if on_entry(3):
                    tap(text="Explore trending", scroll=False)
                wait_for(40, contains="Trending on")
    log("trending checks: " + "; ".join(seen_verdicts))
    for verdict, name in wanted.items():
        record(f"{name} ({verdict})", False, f"none of {checks} trending tokens checked today gave this verdict: " + "; ".join(seen_verdicts))
    need("back key leaves Explore", go_to_entry())


def expect_problem(name, address, title):
    need("on the entry screen", go_to_entry())
    check_address(address)
    ok = wait_for(45, text=title) is not None
    file = capture(name)
    record(f'{name}: shows "{title}"', ok, "" if ok else "on screen: " + " | ".join(texts())[:300], file)


def unhappy_paths():
    part("bad address", lambda: expect_problem("error-bad-address", BAD_ADDRESS, "That doesn't look like a token address"))
    part("unsupported chain", lambda: expect_problem("error-unsupported-chain-bitcoin", BITCOIN_ADDRESS, "That's a Bitcoin wallet address"))
    part("proxy error", lambda: expect_problem("error-proxy-404-not-a-token", NOT_A_TOKEN, "Sniff couldn't find that token"))

    def offline():
        shell("svc wifi disable")
        shell("svc data disable")
        time.sleep(6)
        try:
            expect_problem("error-no-network", EXAMPLE, "Can't reach the internet")
        finally:
            shell("svc wifi enable")
            shell("svc data enable")
            time.sleep(20)

    part("no network", offline)


def wallet_flow():
    unlock_wallet()
    shell(f"am start -n {SNIFF_ACTIVITY}")
    need("on the entry screen", go_to_entry())
    need("wallet screen opens", tap(text="Connect wallet", scroll=False))
    need("wallet screen shows Connect your wallet", wait_for(30, text="Connect your wallet") is not None)
    record("wallet connect screen", True, file=capture("wallet-connect"))
    need("Connect wallet tapped", tap(text="Connect wallet"))
    need("mock wallet asks to connect", wait_for(60, rid=f"{WALLET}:id/btn_connect") is not None)
    file = capture("wallet-connect-request", checked=False)
    record("wallet's connect sheet names Sniff", "Sniff" in " ".join(texts()), file=file)
    tap(rid=f"{WALLET}:id/btn_connect", scroll=False)
    enter_pin_if_asked(4)
    need("Sniff shows Wallet connected", wait_for(60, text="Wallet connected") is not None)
    record("wallet connected", True, file=capture("wallet-connected"))

    need("Sign in with wallet tapped", tap(text="Sign in with wallet"))
    need("mock wallet asks to sign", wait_for(60, rid=f"{WALLET}:id/btn_approve") is not None)
    seen = " ".join(texts())
    file = capture("sign-prompt", checked=False)
    record("sign prompt shows the Sniff sign-in message", "Sniff wants you to sign in" in seen and "Nonce:" in seen, file=file)
    tap(rid=f"{WALLET}:id/btn_approve", scroll=False)
    enter_pin_if_asked(4)
    need("Sniff shows You're signed in", wait_for(60, text="You're signed in") is not None)
    record("signed in", True, file=capture("signed-in"))

    need("Disconnect tapped", tap(text="Disconnect"))
    need("Sniff shows Connect your wallet again", wait_for(40, text="Connect your wallet") is not None)
    shell("input swipe 540 900 540 1900 300")
    time.sleep(1)
    record("disconnected", True, file=capture("disconnected"))
    need("back key returns to the entry screen", go_to_entry())


def write_report():
    passed = [r for r in results if r[2]]
    failed = [r for r in results if not r[2]]
    lines = [
        "# Sniff end-to-end pass on an emulator",
        "",
        f"- commit: {os.environ.get('GITHUB_SHA', 'unknown')}",
        f"- run: {os.environ.get('GITHUB_SERVER_URL', 'https://github.com')}/{os.environ.get('GITHUB_REPOSITORY', '')}/actions/runs/{os.environ.get('GITHUB_RUN_ID', '')}",
        f"- app installed: {os.environ.get('E2E_APK_KIND', 'unknown')}, SHA-256 {os.environ.get('E2E_APK_SHA256', 'unknown')}",
        "- installed clean: the app was uninstalled first, and its data is cleared before each theme",
        "- emulator: API 34, Pixel 6 profile, 1080x2400. Token checks use the live proxy.",
        f"- result: {len(passed)} checks passed, {len(failed)} failed",
        "",
        "## Does not work",
        "",
    ]
    lines += [f"- [{t}] {n}{': ' + d if d else ''}{' (' + f + ')' if f else ''}" for t, n, _, d, f in failed] or ["- nothing failed"]
    lines += ["", "## Works", ""]
    lines += [f"- [{t}] {n}{': ' + d if d else ''}{' (' + f + ')' if f else ''}" for t, n, _, d, f in passed]
    lines += [
        "",
        "## Not covered by this run",
        "",
        "- The proxy answering 5xx or 429. The app only talks to the live proxy, and the run cannot make it fail on demand. The proxy-error case here is a real 404.",
        "- Pasting from the clipboard. The address is typed with adb, which the Paste button does not see.",
        "- Scanning a QR code with the camera.",
        "- A real phone, and a real wallet app. The wallet here is Solana Mobile's mock wallet.",
        "",
    ]
    with open(os.path.join(OUT, "report.md"), "w") as f:
        f.write("\n".join(lines))
    print("\n".join(lines), flush=True)
    summary = os.environ.get("GITHUB_STEP_SUMMARY")
    if summary:
        with open(summary, "a") as f:
            f.write("\n".join(lines))
    return not failed


def main():
    global theme, shot_no
    os.makedirs(OUT, exist_ok=True)
    shell(f"locksettings set-pin {drive.PIN}")
    shell("settings put secure show_ime_with_hard_keyboard 0")
    shell("svc power stayon true")
    shell("input keyevent 82")
    shell("am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null")
    time.sleep(20)
    dump()
    adb("logcat", "-b", "crash", "-c")

    for theme in ("light", "dark"):
        shot_no = 0
        part("first run and entry", first_run)
        part("example check", happy_check)
        part("Explore and verdicts", explore_and_verdicts)
        unhappy_paths()
        part("wallet", wallet_flow)

    shell("cmd uimode night no")
    sys.exit(0 if write_report() else 1)


if __name__ == "__main__":
    main()
