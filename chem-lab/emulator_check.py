#!/usr/bin/env python3
"""Build and smoke-test the Chem Lab debug app on an Android emulator."""

import argparse
from dataclasses import dataclass
import os
from pathlib import Path
import re
import shlex
import shutil
import subprocess
import sys
import time


ROOT = Path(__file__).resolve().parent
APK = ROOT / "app/build/outputs/apk/debug/app-debug.apk"
TEST_APK = ROOT / "app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk"
ACTIVITY = "com.jvengine.chemlab/.MainActivity"
TEST_RUNNER = "com.jvengine.chemlab.test/androidx.test.runner.AndroidJUnitRunner"
EMULATOR_SERIAL = re.compile(r"emulator-[0-9]+")


class WorkflowError(Exception):
    pass


@dataclass(frozen=True)
class Device:
    serial: str
    state: str
    transport_id: str | None


def sdk_tool(name, directory):
    for variable in ("ANDROID_HOME", "ANDROID_SDK_ROOT"):
        root = os.environ.get(variable)
        if root:
            path = shutil.which(str(Path(root).expanduser().resolve() / directory / name))
            if path:
                return path
    path = shutil.which(name)
    if path:
        return str(Path(path).resolve())
    raise WorkflowError(f"{name} not found. Set ANDROID_HOME or add {directory} to PATH.")


def run(argv, *, capture=False, timeout=None):
    try:
        result = subprocess.run(
            argv, cwd=ROOT, check=True, text=True, capture_output=capture, timeout=timeout
        )
    except subprocess.CalledProcessError as exc:
        details = "\n".join(part.strip() for part in (exc.stdout, exc.stderr) if part)
        raise WorkflowError(
            f"{shlex.join(argv)} failed (exit {exc.returncode})"
            + (f":\n{details}" if details else "")
        ) from exc
    except subprocess.TimeoutExpired as exc:
        raise WorkflowError(f"Timed out running {shlex.join(argv)}") from exc
    return result.stdout if capture else None


def emulators(adb, *, timeout=15):
    devices = {}
    for line in run([adb, "devices", "-l"], capture=True, timeout=timeout).splitlines():
        fields = line.split()
        if len(fields) < 2 or not EMULATOR_SERIAL.fullmatch(fields[0]):
            continue
        serial, state, *metadata = fields
        transport = next(
            (field.removeprefix("transport_id:") for field in metadata
             if re.fullmatch(r"transport_id:[0-9]+", field)),
            None,
        )
        if serial in devices:
            raise WorkflowError(f"adb listed {serial} more than once.")
        devices[serial] = Device(serial, state, transport)
    return devices


def select_connected(devices, serial):
    if serial:
        if serial not in devices:
            raise WorkflowError(f"{serial} is not listed by adb.")
        return serial
    if len(devices) != 1:
        names = ", ".join(sorted(devices))
        if names:
            raise WorkflowError(f"Multiple emulators found ({names}); choose --serial.")
        raise WorkflowError("No emulator found; start one or specify --avd NAME.")
    return next(iter(devices))


def wait_for_boot(adb, serial, *, avd, previous, process, deadline):
    def time_left():
        remaining = deadline - time.monotonic()
        if remaining <= 0:
            raise WorkflowError(f"Timed out waiting for {serial or avd} to boot.")
        return min(remaining, 15)

    while True:
        timeout = time_left()
        if process is not None and (status := process.poll()) is not None:
            raise WorkflowError(f"Emulator for {avd} exited with status {status}.")

        devices = emulators(adb, timeout=timeout)
        target = devices.get(serial)
        if avd:
            candidates = []
            for name in sorted(devices.keys() - previous):
                device = devices[name]
                if device.state != "device":
                    continue
                reply = run([adb, "-s", name, "emu", "avd", "name"],
                            capture=True, timeout=time_left())
                lines = reply.strip().splitlines()
                if len(lines) != 2 or lines[1] != "OK":
                    raise WorkflowError(f"Could not verify the AVD name for {name}: {reply.strip()}")
                if lines[0] == avd:
                    candidates.append(device)
            if len(candidates) > 1:
                raise WorkflowError(f"More than one new emulator reports AVD {avd}.")
            target = candidates[0] if candidates else None

        if target and target.state not in ("device", "offline"):
            raise WorkflowError(f"{target.serial} is in adb state {target.state!r}.")
        if target and target.state == "device":
            if not target.transport_id:
                raise WorkflowError(f"{target.serial} has no adb transport ID; update Platform-Tools.")
            # Pin the live transport so a reconnect cannot redirect installation or launch.
            command = [adb, "-t", target.transport_id, "shell", "getprop"]
            def prop(name):
                return run([*command, name], capture=True, timeout=time_left()).strip()

            if prop("ro.kernel.qemu") != "1" and prop("ro.boot.qemu") != "1":
                raise WorkflowError(f"{target.serial} does not report that it is an emulator.")
            if prop("sys.boot_completed") == "1":
                time_left()
                if process is not None and process.poll() is not None:
                    raise WorkflowError(f"Emulator for {avd} exited before deployment.")
                return target

        time.sleep(min(1, time_left()))


def install_apk(command, apk, *, test_only=False):
    flags = ["-r", "-t"] if test_only else ["-r"]
    output = run([*command, "install", *flags, str(apk)], capture=True, timeout=120)
    if "Success" not in output.splitlines():
        raise WorkflowError(f"adb did not confirm APK installation for {apk}:\n{output.strip()}")


def run_instrumentation(command):
    output = run([*command, "shell", "am", "instrument", "-w", "-r", TEST_RUNNER],
                 capture=True, timeout=300)
    lines = [line.strip() for line in output.splitlines() if line.strip()]
    summaries = [line for line in lines if re.fullmatch(r"OK \([0-9]+ tests?\)", line)]
    failure = any(
        line in {"FAILURES!!!", "INSTRUMENTATION_STATUS_CODE: -1", "INSTRUMENTATION_STATUS_CODE: -2"}
        or line.startswith(("INSTRUMENTATION_FAILED", "INSTRUMENTATION_ABORTED",
                            "INSTRUMENTATION_RESULT: shortMsg=", "INSTRUMENTATION_RESULT: longMsg="))
        for line in lines
    )
    # ADB can return zero even when the runner crashes, fails, or finds no tests.
    if (failure or lines[-1:] != ["INSTRUMENTATION_CODE: -1"]
            or len(summaries) != 1 or not re.fullmatch(r"OK \([1-9][0-9]* tests?\)", summaries[0])):
        raise WorkflowError(f"Android instrumentation did not confirm a passing, nonempty suite:\n"
                            f"{output.strip()}")
    print(f"Android instrumentation: {summaries[0]}")


def launch_activity(command):
    output = run([*command, "shell", "am", "start", "-W", "-n", ACTIVITY],
                 capture=True, timeout=120)
    if "Status: ok" not in output.splitlines():
        raise WorkflowError(f"Android did not confirm activity launch:\n{output.strip()}")
    print(output.strip())


def stop_started_emulator(process):
    if process.poll() is None:
        process.terminate()
        try:
            process.wait(timeout=5)
        except subprocess.TimeoutExpired:
            process.kill()
            process.wait(timeout=5)


def workflow(args):
    if os.name != "posix":
        raise WorkflowError("Run this CLI on Linux or macOS with a local Android SDK.")
    adb = sdk_tool("adb", "platform-tools")
    emulator = None
    if args.avd:
        emulator = sdk_tool("emulator", "emulator")
        available = run([emulator, "-list-avds"], capture=True, timeout=15).splitlines()
        if args.avd not in available:
            names = ", ".join(available) or "none"
            raise WorkflowError(f"AVD {args.avd!r} not found. Available AVDs: {names}.")
    else:
        args.serial = select_connected(emulators(adb), args.serial)

    run([str(ROOT / "gradlew"), ":app:testDebugUnitTest", ":app:lintDebug",
         ":app:assembleDebug", ":app:assembleDebugAndroidTest"])
    for apk in (APK, TEST_APK):
        if not apk.is_file():
            raise WorkflowError(f"Required APK not found at {apk}.")

    previous = set(emulators(adb)) if args.avd else set()
    process = None
    success = False
    deadline = time.monotonic() + args.boot_timeout
    try:
        if args.avd:
            command = [emulator, "-avd", args.avd]
            if args.headless:
                command.extend(["-no-window", "-no-audio"])
            process = subprocess.Popen(command, cwd=ROOT, stdin=subprocess.DEVNULL,
                                       start_new_session=True)
        device = wait_for_boot(adb, args.serial, avd=args.avd, previous=previous,
                               process=process, deadline=deadline)
        print(f"Installing debug app and test APKs on {device.serial}.", flush=True)
        command = [adb, "-t", device.transport_id]
        install_apk(command, APK)
        install_apk(command, TEST_APK, test_only=True)
        run_instrumentation(command)
        launch_activity(command)
        success = True
        print(f"Debug unit tests, lint, app and test builds, instrumentation, "
              f"and activity launch passed on {device.serial}.")
    finally:
        if process is not None and not success:
            try:
                stop_started_emulator(process)
            except (OSError, subprocess.TimeoutExpired) as exc:
                print(f"Warning: could not stop the AVD started by this run: {exc}", file=sys.stderr)


def parse_args(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    target = parser.add_mutually_exclusive_group()
    target.add_argument("--serial", help="use a connected emulator-NNNN")
    target.add_argument("--avd", help="start a new instance of this installed AVD")
    parser.add_argument("--headless", action="store_true", help="start an AVD without a window or audio")
    parser.add_argument("--boot-timeout", type=int, default=180, metavar="SECONDS",
                        help="maximum boot wait (default: %(default)s seconds)")
    args = parser.parse_args(argv)
    if args.serial is not None and not EMULATOR_SERIAL.fullmatch(args.serial):
        parser.error("--serial must be an emulator-NNNN adb serial")
    if args.avd is not None and not re.fullmatch(r"[a-zA-Z0-9_.][a-zA-Z0-9_.-]*", args.avd):
        parser.error("--avd must be an AVD name, not a path or emulator option")
    if args.headless and not args.avd:
        parser.error("--headless requires --avd")
    if args.boot_timeout <= 0:
        parser.error("--boot-timeout must be positive")
    return args


def main(argv=None):
    try:
        workflow(parse_args(argv))
    except (WorkflowError, OSError) as exc:
        print(f"Error: {exc}", file=sys.stderr)
        return 1
    except KeyboardInterrupt:
        print("Interrupted.", file=sys.stderr)
        return 130
    return 0


if __name__ == "__main__":
    sys.exit(main())
