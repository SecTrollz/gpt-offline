#!/usr/bin/env python3
"""Offline, read-only Android diagnostics for Termux. No AI-generated execution."""
import argparse
import datetime
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import tempfile

VERSION = "1.0"
STATE = Path.home() / ".local/state/gpt-device"
PROPS = (
    "ro.product.manufacturer", "ro.product.model", "ro.product.device",
    "ro.boot.revision", "ro.build.fingerprint", "ro.build.display.id",
    "ro.build.version.release", "ro.build.version.sdk", "ro.build.version.security_patch",
    "ro.build.type", "ro.build.tags", "ro.boot.verifiedbootstate",
    "ro.boot.vbmeta.device_state", "ro.boot.flash.locked", "ro.debuggable",
)
PACKAGES = ("com.google.android.gms", "com.android.vending", "com.android.chrome",
            "com.motorola.securevault")
PAGES = {
    "credentials": "android.settings.SETTINGS",
    "security": "android.settings.SECURITY_SETTINGS",
    "accounts": "android.settings.SYNC_SETTINGS",
    "time": "android.settings.DATE_SETTINGS",
    "device": "android.settings.DEVICE_INFO_SETTINGS",
    "storage": "android.settings.INTERNAL_STORAGE_SETTINGS",
    "wifi": "android.settings.WIFI_SETTINGS",
    "updates": "android.settings.SYSTEM_UPDATE_SETTINGS",
}
GUIDES = {
    "passkeys": [
        "Open Settings and search for Passwords, passkeys and autofill. Confirm your intended provider.",
        "Confirm screen lock is enabled; do not change or remove it just to troubleshoot.",
        "In the provider, check the correct account and profile. Confirm whether a passkey is missing from the provider or only from a site's sign-in chooser.",
        "Check the affected site/account's own passkey list from a session you trust. For Google: https://myaccount.google.com/signinoptions/passkeys",
        "If using synced credentials, verify account access and sync. Use normal account recovery or create a replacement passkey after signing in legitimately.",
        "Retain existing recovery factors. Never clear credential-provider or Play Services data as a first-line repair.",
    ],
    "firmware": [
        "Compare model, device codename, build fingerprint and security patch with official Motorola support for your exact model and carrier.",
        "The boot revision field alone is not an OS release classification; a green locked boot state is useful evidence, not independent attestation.",
        "Use the built-in system update screen for supported updates. Back up first before any OEM repair procedure.",
    ],
    "profiles": [
        "Confirm you are using the intended personal profile and account. A separate private or work profile may have its own credentials.",
        "Review device management in Settings. A profile owner alone does not establish device-wide administration or unauthorized control.",
        "If a policy appears unexpected, document it and verify its purpose with the relevant administrator or Motorola before changing it.",
    ],
    "network": [
        "Check airplane mode, Wi-Fi, automatic time, private DNS and proxy settings.",
        "Check the affected service using normal connectivity. Local offline diagnostics cannot confirm account synchronization.",
        "Review any VPN or administrator restrictions in Settings; do not remove security controls just to test sign-in.",
    ],
    "resources": [
        "Check available storage; remove only files you recognize and have backed up if additional space is needed.",
        "Close unnecessary foreground apps and allow the device to cool before running large local models.",
    ],
}

def invoke(argv):
    try:
        result = subprocess.run(argv, stdin=subprocess.DEVNULL, capture_output=True,
                                text=True, errors="replace", timeout=5, check=False)
    except (OSError, subprocess.TimeoutExpired):
        return "unavailable", ""
    out = result.stdout.strip()
    if result.returncode or re.search(r"Permission Denial|SecurityException|Permission denied|Error:", out + "\n" + result.stderr, re.I):
        return "unavailable", ""
    return "observed", out

def limited(value, default="unknown"):
    # Drop control characters and bound output; never emit raw dumps.
    return re.sub(r"[^\x20-\x7e]", "", value)[:300] or default

class Reader:
    def __init__(self, serial=None):
        self.serial = serial
        if serial and not re.fullmatch(r"(?:localhost|127\.0\.0\.1):[1-9][0-9]{0,4}", serial):
            raise ValueError("Only an already-connected loopback ADB target is accepted.")
        if serial and int(serial.rsplit(":", 1)[1]) > 65535:
            raise ValueError("Invalid ADB port.")
        if serial:
            status, value = invoke(["adb", "-s", serial, "get-state"])
            if status != "observed" or value != "device":
                raise ValueError("The selected local ADB transport is not authorized and connected.")

    def read(self, *args):
        if self.serial:
            return invoke(["adb", "-s", self.serial, "shell", *args])
        return invoke(["/system/bin/" + args[0], *args[1:]])

    def prop(self, name):
        status, value = self.read("getprop", name)
        return limited(value) if status == "observed" else "unknown"

    def setting(self, namespace, key, user=None):
        args = ["settings"]
        if user is not None:
            args += ["--user", str(user)]
        status, value = self.read(*args, "get", namespace, key)
        return limited(value) if status == "observed" else "unknown"

def package_status(reader, package, user):
    status, out = reader.read("pm", "list", "packages", "--user", str(user), package)
    if status != "observed":
        return "unknown"
    if "package:" + package not in out.splitlines():
        return "not visible in selected profile"
    status, disabled = reader.read("pm", "list", "packages", "-d", "--user", str(user), package)
    if status != "observed":
        return "visible; enabled state unknown"
    return "disabled" if "package:" + package in disabled.splitlines() else "visible; not listed disabled"

def collect(reader):
    props = {p: reader.prop(p) for p in PROPS}
    if reader.serial:
        status, out = reader.read("am", "get-current-user")
        user = int(out) if status == "observed" and out.isdigit() else None
    else:
        user = os.getuid() // 100000 if Path("/system/bin/getprop").is_file() else None
    settings = {
        k: reader.setting("global", k) for k in
        ("airplane_mode_on", "auto_time", "auto_time_zone", "private_dns_mode")
    }
    proxy = reader.setting("global", "http_proxy")
    settings["http_proxy"] = ("unknown" if proxy == "unknown" else
                              "not configured" if proxy in ("null", "", ":0") else "configured")
    settings["autofill_service"] = (
        reader.setting("secure", "autofill_service", user) if user is not None else "unknown"
    )
    # Autofill is not necessarily the selected Credential Manager provider.
    packages = ({p: package_status(reader, p, user) for p in PACKAGES}
                if user is not None else {p: "unknown" for p in PACKAGES})
    status, users = reader.read("pm", "list", "users")
    ids = sorted({int(x) for x in re.findall(r"UserInfo\{(\d+):", users)}) if status == "observed" else []
    status, owners = reader.read("dpm", "list-owners")
    owner_lines = [line for line in owners.splitlines()
                   if re.search(r"ProfileOwner|DeviceOwner|ManagedProfileOwner", line)] if status == "observed" else []
    if status == "observed" and owner_lines:
        owner_summary = "owner entries reported: " + str(len(owner_lines))
    elif status == "observed" and re.search(r"\b0 owners?\b|no owners", owners, re.I):
        owner_summary = "no owners reported"
    elif status == "observed" and re.search(r"\b[1-9]\d* owners?\b", owners, re.I):
        owner_summary = "one or more owners reported; type not established"
    else:
        owner_summary = "unknown"
    disk = shutil.disk_usage(Path.home())
    return {
        "version": VERSION, "time": datetime.datetime.now().astimezone().isoformat(),
        "transport": "authorized loopback ADB" if reader.serial else "local Termux",
        "firmware": props, "profile": {"current_user": user, "visible_user_ids": ids or "unknown",
                                      "owner_status": owner_summary},
        "packages": packages, "settings": settings,
        "resources": {"termux_home_free_MiB": disk.free // 1048576},
    }

def findings(report):
    p, s, packages = report["firmware"], report["settings"], report["packages"]
    notes = []
    revision = p["ro.boot.revision"]
    if revision != "unknown":
        notes.append("Boot revision %s is not proof of a prerelease OS." % revision)
    boot, lock = p["ro.boot.verifiedbootstate"], p["ro.boot.vbmeta.device_state"]
    if boot == "green" and lock == "locked":
        notes.append("Reported boot state is green and locked. No independent attestation performed.")
    elif boot in ("yellow", "orange", "red") or lock == "unlocked":
        notes.append("Boot state differs from green/locked. Verify firmware through official support.")
    else:
        notes.append("Boot integrity state could not be fully established.")
    if p["ro.build.type"] in ("eng", "userdebug") or p["ro.build.tags"] == "test-keys":
        notes.append("Build reports a development/test marker; verify with official support.")
    if s["auto_time"] == "0":
        notes.append("Automatic time is disabled; verify clock accuracy.")
    if s["airplane_mode_on"] == "1":
        notes.append("Airplane mode is enabled; account-side sync may be unavailable.")
    if packages["com.google.android.gms"] == "disabled":
        notes.append("Google Play Services is reported disabled for the selected profile.")
    if s["autofill_service"] not in ("unknown", "null"):
        notes.append("An autofill component is reported; check the actual passkey provider in Settings.")
    ids = report["profile"]["visible_user_ids"]
    if isinstance(ids, list) and len(ids) > 1:
        notes.append("Multiple visible Android users/profiles; this does not establish unauthorized management.")
    if report["resources"]["termux_home_free_MiB"] < 1024:
        notes.append("Less than 1 GiB free on the filesystem containing Termux home.")
    notes.append("Passkey inventory, private-key health, account sync and server-side registration are not verified.")
    return notes

def categories(issue):
    issue = issue.lower()
    groups = {
        "passkeys": r"passkey|credential|sign.in|login|password|account|fingerprint|auth",
        "firmware": r"pvt|firmware|boot|software|\bos\b|build|patch|update",
        "profiles": r"profile|vault|management|mdm|owner|work|private space",
        "network": r"network|wifi|wi-fi|dns|proxy|vpn|sync|internet|connection",
        "resources": r"battery|storage|slow|performance|memory|thermal|heat|space",
    }
    selected = [name for name, pattern in groups.items() if re.search(pattern, issue)]
    if "passkeys" in selected:
        selected = list(dict.fromkeys(selected + ["profiles", "network"]))
    return selected or list(GUIDES)

def save_report(report):
    if STATE.is_symlink():
        raise ValueError("Refusing symlinked report directory.")
    STATE.mkdir(mode=0o700, parents=True, exist_ok=True)
    if STATE.stat().st_mode & 0o077:
        raise ValueError("Report directory is not private.")
    fd, name = tempfile.mkstemp(prefix="snapshot-", suffix=".json", dir=STATE)
    with os.fdopen(fd, "w") as f:
        json.dump(report, f, indent=2)
    return name

def compare(old, new):
    # Compare operational fields, not timestamps or free storage fluctuations.
    changes = []
    for section in ("firmware", "profile", "packages", "settings"):
        previous = old.get(section, {})
        if not isinstance(previous, dict):
            continue
        for k, v in new[section].items():
            if k in previous and previous[k] != v:
                # Never print untrusted strings from an imported baseline.
                changes.append(f"{section}.{k}: changed")
    return changes

def install():
    prefix = os.environ.get("PREFIX")
    if not prefix or not Path("/system/bin/getprop").exists():
        raise ValueError("Installation is intended for Termux on Android. Run directly with Python otherwise.")
    target = Path(prefix) / "bin/gpt-device"
    source = Path(__file__).read_bytes()
    content = ("#!" + sys.executable + "\n").encode() + source.split(b"\n", 1)[1]
    if target.is_symlink() or target.exists():
        if target.is_file() and not target.is_symlink() and target.read_bytes() == content:
            print("Already installed:", target)
            return
        raise ValueError("A different gpt-device already exists; no files changed.")
    # The entry point uses the running Python interpreter in its shebang.
    with target.open("xb") as f:
        os.fchmod(f.fileno(), 0o700)
        f.write(content)
    print("Installed", target, "- existing gpt launcher unchanged.")

def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--install", action="store_true", help="Install separate gpt-device command.")
    sub = parser.add_subparsers(dest="command")
    diag = sub.add_parser("diagnose", help="Collect fixed diagnostics and give targeted repair guidance.")
    diag.add_argument("issue", nargs="*", help="Describe the issue; text is not uploaded or saved.")
    diag.add_argument("--adb-local", metavar="LOOPBACK:PORT", help="Use an existing authorized local ADB connection for read-only queries.")
    diag.add_argument("--save", action="store_true", help="Save a private metadata snapshot for later comparison.")
    diag.add_argument("--compare", type=Path, help="Compare against an earlier snapshot.")
    pages = sub.add_parser("open", help="Open a standard Android settings page; no settings are changed.")
    pages.add_argument("page", choices=tuple(PAGES))
    args = parser.parse_args(argv)
    if args.install:
        install()
        return 0
    if args.command == "open":
        status, _ = invoke(["/system/bin/am", "start", "-a", PAGES[args.page]])
        if status != "observed":
            print("Could not open page. Open Android Settings manually.")
            return 1
        if args.page == "credentials":
            print("In Settings, search for Passwords, passkeys and autofill.")
        return 0
    if args.command != "diagnose":
        parser.print_help()
        return 0
    if not args.adb_local and not Path("/system/bin/getprop").is_file():
        raise ValueError("Android environment not detected. Run in Termux on your Motorola.")
    report = collect(Reader(args.adb_local))
    print(json.dumps(report, indent=2))
    print("\nFINDINGS")
    for note in findings(report):
        print("-", note)
    print("\nREPAIR GUIDANCE")
    for group in categories(" ".join(args.issue)):
        print("\n" + group.upper())
        for i, step in enumerate(GUIDES[group], 1):
            print(f"{i}. {step}")
    if args.compare:
        if args.compare.stat().st_size > 65536:
            raise ValueError("Baseline exceeds size limit.")
        old = json.loads(args.compare.read_text())
        if not isinstance(old, dict):
            raise ValueError("Baseline must be a JSON object.")
        print("\nCHANGES")
        print("\n".join(compare(old, report)) or "No differences in compared fields.")
    if args.save:
        print("\nPrivate snapshot:", save_report(report))
    return 0

if __name__ == "__main__":
    try:
        sys.exit(main())
    except (ValueError, OSError) as exc:
        print("gpt-device:", exc, file=sys.stderr)
        sys.exit(1)
