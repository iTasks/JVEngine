import contextlib
import io
import subprocess
import unittest
from unittest.mock import Mock, call, patch

import emulator_check as cli


PASSING_INSTRUMENTATION = (
    "INSTRUMENTATION_STATUS: test=compositionRoundTrip\n"
    "INSTRUMENTATION_STATUS_CODE: 0\n"
    "INSTRUMENTATION_RESULT: stream=\n\n"
    "Time: 0.42\n\n"
    "OK (1 test)\n\n"
    "INSTRUMENTATION_CODE: -1\n"
)


class DeviceSelectionTests(unittest.TestCase):
    @patch.object(cli, "run")
    def test_only_emulator_serials_are_candidates(self, run):
        run.return_value = (
            "List of devices attached\n"
            "PHONE123 device usb:1-1 transport_id:1\n"
            "192.168.1.1:5555 device transport_id:2\n"
            "emulator-5554 offline transport_id:3\n"
            "emulator-5556 device product:sdk_phone transport_id:4\n"
        )
        devices = cli.emulators("adb")
        self.assertEqual(list(devices), ["emulator-5554", "emulator-5556"])
        self.assertEqual(devices["emulator-5556"].transport_id, "4")
        with self.assertRaisesRegex(cli.WorkflowError, "Multiple emulators"):
            cli.select_connected(devices, None)
        with self.assertRaisesRegex(cli.WorkflowError, "not listed"):
            cli.select_connected(devices, "emulator-5558")
        self.assertEqual(cli.select_connected(devices, "emulator-5556"), "emulator-5556")

    def test_rejects_non_emulator_serial_and_conflicting_arguments(self):
        for argv in (["--serial", "PHONE123"], ["--serial", "emulator-5554", "--avd", "Pixel"]):
            with self.subTest(argv=argv), contextlib.redirect_stderr(io.StringIO()):
                with self.assertRaises(SystemExit) as exc:
                    cli.parse_args(argv)
                self.assertEqual(exc.exception.code, 2)


class WorkflowTests(unittest.TestCase):
    @patch.object(cli.time, "monotonic", return_value=0)
    @patch.object(cli.time, "sleep")
    @patch.object(cli, "run")
    def test_waits_until_requested_new_avd_can_boot(self, run, sleep, _clock):
        snapshot = (
            "List of devices attached\n"
            "emulator-5554 device transport_id:1\n"
            "emulator-5556 device transport_id:2\n"
            "emulator-5558 device transport_id:3\n"
        )
        run.side_effect = [
            snapshot, "Other\nOK", "Pixel\nOK", "1", "",
            snapshot, "Other\nOK", "Pixel\nOK", "1", "1",
        ]
        process = Mock()
        process.poll.return_value = None
        device = cli.wait_for_boot("adb", None, avd="Pixel", previous={"emulator-5554"},
                                   process=process, deadline=25)
        self.assertEqual(device, cli.Device("emulator-5558", "device", "3"))
        sleep.assert_called_once_with(1)
        self.assertNotIn(
            call(["adb", "-s", "emulator-5554", "emu", "avd", "name"],
                 capture=True, timeout=15),
            run.call_args_list,
        )
        self.assertEqual(run.call_args.args[0],
                         ["adb", "-t", "3", "shell", "getprop", "sys.boot_completed"])

    @patch.object(cli.time, "monotonic", side_effect=[0, 0.2, 1])
    @patch.object(cli.time, "sleep")
    @patch.object(cli, "emulators")
    def test_offline_emulator_times_out(self, emulators, sleep, _clock):
        emulators.return_value = {"emulator-5554": cli.Device("emulator-5554", "offline", "1")}
        with self.assertRaisesRegex(cli.WorkflowError, "Timed out waiting"):
            cli.wait_for_boot("adb", "emulator-5554", avd=None, previous=set(),
                              process=None, deadline=1)
        emulators.assert_called_once_with("adb", timeout=1)
        sleep.assert_called_once_with(0.8)

    @patch.object(cli.time, "monotonic", return_value=0)
    @patch.object(cli, "run")
    def test_rejects_an_emulator_like_serial_without_qemu_properties(self, run, _clock):
        run.side_effect = ["emulator-5554 device transport_id:4", "", ""]
        with self.assertRaisesRegex(cli.WorkflowError, "does not report that it is an emulator"):
            cli.wait_for_boot("adb", "emulator-5554", avd=None, previous=set(),
                              process=None, deadline=25)
        self.assertEqual(run.call_count, 3)

    @patch.object(cli, "run", return_value="Failure [INSTALL_FAILED_VERSION_DOWNGRADE]\n")
    def test_adb_install_must_confirm_success(self, run):
        with self.assertRaisesRegex(cli.WorkflowError, "did not confirm APK installation"):
            cli.install_apk(["adb", "-t", "5"], cli.APK)
        run.assert_called_once_with(["adb", "-t", "5", "install", "-r", str(cli.APK)],
                                    capture=True, timeout=120)

    @patch.object(cli, "run", return_value="Error type 3\n")
    def test_activity_launch_needs_an_ok_status_even_if_adb_exited_zero(self, run):
        with self.assertRaisesRegex(cli.WorkflowError, "did not confirm activity launch"):
            cli.launch_activity(["adb", "-t", "5"])
        self.assertEqual(run.call_args.args[0], [
            "adb", "-t", "5", "shell", "am", "start", "-W", "-n",
            "com.jvengine.chemlab/.MainActivity",
        ])

    @patch.object(cli, "run", return_value=PASSING_INSTRUMENTATION.replace("1 test", "2 tests"))
    def test_reports_passing_instrumentation_count(self, run):
        with contextlib.redirect_stdout(io.StringIO()) as stdout:
            cli.run_instrumentation(["adb", "-t", "5"])
        self.assertIn("OK (2 tests)", stdout.getvalue())

    @patch.object(cli, "run")
    def test_rejects_unsuccessful_instrumentation_even_when_adb_exits_zero(self, run):
        for output in (
            "OK (0 tests)\nINSTRUMENTATION_CODE: -1\n",
            "INSTRUMENTATION_CODE: -1\n",
            "OK (1 test)\n",
            "OK (1 test)\nINSTRUMENTATION_CODE: 0\n",
            "FAILURES!!!\nTests run: 1, Failures: 1\nINSTRUMENTATION_CODE: -1\n",
            "INSTRUMENTATION_STATUS_CODE: -2\n" + PASSING_INSTRUMENTATION,
            "INSTRUMENTATION_RESULT: shortMsg=Process crashed.\nINSTRUMENTATION_CODE: 0\n",
        ):
            with self.subTest(output=output):
                run.return_value = output
                with self.assertRaisesRegex(cli.WorkflowError, "passing, nonempty suite"):
                    cli.run_instrumentation(["adb", "-t", "5"])

    @patch.object(cli, "sdk_tool", return_value="adb")
    @patch.object(cli, "wait_for_boot")
    @patch.object(cli.subprocess, "run")
    def test_gradle_failure_stops_before_emulator_deployment(self, run, boot, _sdk_tool):
        def commands(argv, **kwargs):
            if argv[0] == "adb":
                return subprocess.CompletedProcess(argv, 0, "emulator-5554 device transport_id:1\n")
            raise subprocess.CalledProcessError(1, argv)

        run.side_effect = commands
        with contextlib.redirect_stderr(io.StringIO()) as stderr:
            self.assertEqual(cli.main([]), 1)
        self.assertIn("failed (exit 1)", stderr.getvalue())
        self.assertEqual(run.call_args.args[0], [
            str(cli.ROOT / "gradlew"), ":app:testDebugUnitTest", ":app:lintDebug",
            ":app:assembleDebug", ":app:assembleDebugAndroidTest",
        ])
        boot.assert_not_called()

    @patch.object(cli, "sdk_tool", side_effect=["adb", "emulator"])
    @patch.object(cli, "run")
    @patch.object(cli, "APK")
    @patch.object(cli, "TEST_APK")
    @patch.object(cli.subprocess, "Popen")
    def test_started_avd_is_stopped_on_failure_but_left_running_on_success(
        self, popen, test_apk, apk, run, sdk_tool
    ):
        for instrumentation_output, status in (
            (PASSING_INSTRUMENTATION, 0), ("OK (0 tests)\nINSTRUMENTATION_CODE: -1\n", 1)
        ):
            with self.subTest(status=status):
                sdk_tool.side_effect = ["adb", "emulator"]
                run.reset_mock()
                run.side_effect = [
                    "Pixel\n", None, "", "emulator-5554 device transport_id:5\n",
                    "Pixel\nOK\n", "1\n", "1\n", "Success\n", "Success\n",
                    instrumentation_output, "Status: ok\n",
                ]
                process = popen.return_value = Mock()
                process.poll.return_value = None
                apk.is_file.return_value = True
                test_apk.is_file.return_value = True
                with contextlib.redirect_stderr(io.StringIO()), contextlib.redirect_stdout(io.StringIO()):
                    self.assertEqual(cli.main(["--avd", "Pixel", "--headless"]), status)
                self.assertEqual(popen.call_args.args[0], [
                    "emulator", "-avd", "Pixel", "-no-window", "-no-audio",
                ])
                command = ["adb", "-t", "5"]
                expected = [
                    [*command, "install", "-r", str(apk)],
                    [*command, "install", "-r", "-t", str(test_apk)],
                    [*command, "shell", "am", "instrument", "-w", "-r",
                     "com.jvengine.chemlab.test/androidx.test.runner.AndroidJUnitRunner"],
                ]
                if status:
                    process.terminate.assert_called_once_with()
                    process.wait.assert_called_once_with(timeout=5)
                else:
                    process.terminate.assert_not_called()
                    expected.append([*command, "shell", "am", "start", "-W", "-n", cli.ACTIVITY])
                self.assertEqual([invocation.args[0] for invocation in run.call_args_list[7:]], expected)


if __name__ == "__main__":
    unittest.main()
