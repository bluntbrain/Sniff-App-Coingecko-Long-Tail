#!/usr/bin/env python3
"""Records the demo video: the real app, on an emulator, with Solana Mobile's mock wallet.

Run by .github/workflows/e2e-emulator.yml with mode "demo". It uses the same helpers as
drive.py and taps real buttons. Nothing is staged: token checks go through the live proxy
and the wallet approvals happen in the mock wallet. Setup that nobody needs to watch (the
screen lock, unlocking the wallet, dismissing the first-run slides) happens before the
recording starts, so the video opens on Sniff's entry screen.

What the video shows, in order:
  1. Sniff opens on the entry screen with the mascot.
  2. "Try an example (BONK)" runs a real check and the verdict card and reasons show.
  3. The result is scrolled to "Data by CoinGecko API".
  4. Explore: trending tokens, the chain filter, a switch to Ethereum.
  5. Wallet: connect in the mock wallet, then approve the sign-in message, and Sniff
     shows it is signed in.

Exit code 0 means every step was seen on screen while recording.
"""
import os
import subprocess
import time

import drive
from drive import SNIFF, WALLET, VERDICTS, dump, enter_pin_if_asked, find, finish, log, shell, shot, step, tap, texts, wait_for

VIDEO = "/sdcard/sniff-demo.mp4"
TIME_LIMIT = 175  # seconds. The hackathon allows up to 3 minutes; publishing adds a 1.5s held frame.
SIGNED_IN_HOLD = 6  # seconds the signed-in screen stays up before the recording stops
recorder = None
started = 0.0


def pause(seconds):
    """Holds a screen long enough for a person watching to read it."""
    time.sleep(seconds)


def start_recording():
    global recorder, started
    shell(f"rm -f {VIDEO}")
    recorder = subprocess.Popen(
        ["adb", "shell", "screenrecord", "--bit-rate", "6000000", "--time-limit", str(TIME_LIMIT), VIDEO],
        stdout=subprocess.DEVNULL,
        stderr=subprocess.DEVNULL,
    )
    started = time.time()
    time.sleep(2)
    log("recording started")


def stop_recording():
    """Sends SIGINT so screenrecord writes the end of the mp4, then waits for it to finish."""
    if recorder is None:
        return
    log(f"recording stops after about {time.time() - started:.0f}s")
    shell("pkill -2 screenrecord")
    try:
        recorder.wait(timeout=30)
    except subprocess.TimeoutExpired:
        recorder.kill()
    time.sleep(3)


def on_entry_screen(timeout):
    """True once the entry screen is up. "Try an example" is only on that screen."""
    return wait_for(timeout, contains="Try an example") is not None


def back_to_entry(tries=3):
    """Leaves a screen with the system back key, the way a person would, and checks it worked.

    An on-screen Back control can be scrolled out of view, so a tap on it can miss. The
    back key cannot. If the app is still on the old screen a few seconds later, the key is
    pressed again. It is never pressed once the entry screen is up, so it cannot close the app.
    """
    for attempt in range(1, tries + 1):
        shell("input keyevent 4")
        # Two looks a few seconds apart, so a slow emulator is not mistaken for a missed key.
        if on_entry_screen(4) or on_entry_screen(4):
            return True
        log(f"back key, try {attempt}: not on the entry screen yet. On screen: " + " | ".join(texts())[:200])
    return on_entry_screen(5)


def setup():
    """Everything nobody needs to watch. Not recorded."""
    shell(f"locksettings set-pin {drive.PIN}")
    shell("settings put secure show_ime_with_hard_keyboard 0")
    shell("svc power stayon true")
    shell("input keyevent 82")
    shell("am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null")
    time.sleep(20)
    dump()

    # Unlock the mock wallet for 15 minutes, as its README says to.
    shell(f"am start -n {WALLET}/.MainActivity")
    if wait_for(30, rid=f"{WALLET}:id/button") is None:
        shell(f"am start -n {WALLET}/.MainActivity")
    step("setup: mock wallet opens", wait_for(60, rid=f"{WALLET}:id/button") is not None)
    tap(rid=f"{WALLET}:id/button", scroll=False)
    step("setup: wallet unlocked with the screen lock", enter_pin_if_asked(15))
    time.sleep(2)

    # First launch shows the intro slides once. Dismiss them, then close the app so the
    # recording starts from a cold open on the entry screen.
    shell(f"am start -n {SNIFF}/.MainActivity")
    if wait_for(25, text="Skip") is not None:
        step("setup: intro slides dismissed", tap(text="Skip", scroll=False))
    step("setup: Sniff home reached", wait_for(40, text="Token address") is not None)
    shell(f"am force-stop {SNIFF}")
    shell(f"am force-stop {WALLET}")
    shell("input keyevent 3")  # home screen
    time.sleep(3)


def demo():
    # 1. Open Sniff on the entry screen.
    shell(f"am start -n {SNIFF}/.MainActivity")
    step("entry screen opens with the mascot", wait_for(40, text="Token address") is not None)
    shot("demo-entry")
    pause(3)

    # 2. One tap: a real check on the example token, through the live proxy.
    step("tap Try an example", tap(contains="Try an example", scroll=False))
    step("verdict card shows", wait_for(60, text="SNIFF VERDICT") is not None)
    seen = texts()
    verdict = next((v for v in VERDICTS if v in seen), None)
    step("verdict on screen", verdict is not None, verdict or "")
    shot("demo-verdict")
    pause(4)

    # 3. Scroll through the reasons, slowly, down to the attribution.
    found = False
    for _ in range(10):
        if find(dump(), text="Data by CoinGecko API"):
            found = True
            break
        shell("input swipe 540 1500 540 900 700")
        pause(2)
    step("result: Data by CoinGecko API on screen", found)
    shot("demo-result-attribution")
    pause(3)
    step("back to the entry screen", back_to_entry())
    pause(1)

    # 4. Explore, with the chain filter.
    step("open Explore", tap(text="Explore trending", scroll=False))
    step("Explore shows trending tokens", wait_for(40, contains="Trending on") is not None)
    step("Explore: Data by CoinGecko API on screen", wait_for(30, text="Data by CoinGecko API") is not None)
    shot("demo-explore")
    pause(3)
    step("pick Ethereum in the chain filter", tap(text="Ethereum", scroll=False))
    step("Explore shows Ethereum", wait_for(40, text="Trending on Ethereum") is not None)
    shot("demo-explore-ethereum")
    pause(3)
    shell("input swipe 540 1600 540 900 700")
    pause(2)
    shell("input swipe 540 900 540 1700 400")
    pause(1)
    step("leave Explore", back_to_entry())
    pause(1)

    # 5. Wallet: connect, then sign the sign-in message, in the mock wallet.
    step("open the wallet screen", tap(text="Connect wallet", scroll=False))
    step("wallet screen shows", wait_for(20, text="Connect your wallet") is not None)
    pause(2)
    step("tap Connect wallet", tap(text="Connect wallet"))
    step("mock wallet asks to connect", wait_for(40, rid=f"{WALLET}:id/btn_connect") is not None)
    step("wallet shows the Sniff identity", "Sniff" in " ".join(texts()))
    shot("demo-wallet-connect-request")
    pause(3)
    tap(rid=f"{WALLET}:id/btn_connect", scroll=False)
    enter_pin_if_asked(4)
    step("Sniff shows Wallet connected", wait_for(40, text="Wallet connected") is not None)
    shot("demo-connected")
    pause(3)

    step("tap Sign in with wallet", tap(text="Sign in with wallet"))
    step("mock wallet asks to sign", wait_for(40, rid=f"{WALLET}:id/btn_approve") is not None)
    seen = " ".join(texts())
    step("wallet shows the Sniff sign-in message", "Sniff wants you to sign in" in seen and "Nonce:" in seen)
    shot("demo-wallet-sign-request")
    # Long enough to read "Site: sniff.bluntbrain.com" on the sheet before approving.
    pause(4)
    tap(rid=f"{WALLET}:id/btn_approve", scroll=False)
    enter_pin_if_asked(4)
    step("Sniff shows You're signed in", wait_for(40, text="You're signed in") is not None)
    # The most important frame: the signature is back in Sniff. No screenshot here, so
    # nothing delays the hold. The recording stops right after it, on this screen.
    reached = time.time() - started
    pause(SIGNED_IN_HOLD)
    step(
        "the signed-in screen was held inside the recording",
        reached + SIGNED_IN_HOLD < TIME_LIMIT - 2,
        f"reached at {reached:.0f}s, held {SIGNED_IN_HOLD}s, limit {TIME_LIMIT}s",
    )


def main():
    os.makedirs(drive.OUT, exist_ok=True)
    setup()
    start_recording()
    try:
        demo()
    finally:
        # Runs on success, on a failed step (finish() exits) and on a driver error.
        stop_recording()
    finish()


if __name__ == "__main__":
    try:
        main()
    except SystemExit:
        raise
    except Exception as e:
        log(f"driver error: {e!r}")
        drive.results.append(("demo driver ran without errors", False, repr(e)))
        finish()
