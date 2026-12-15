import importlib.util
import unittest
from pathlib import Path

SCRIPT = Path(__file__).with_name("build_host_fixture_android_asset.py")
SPEC = importlib.util.spec_from_file_location("host_fixture_asset_builder", SCRIPT)
MODULE = importlib.util.module_from_spec(SPEC)
assert SPEC and SPEC.loader
SPEC.loader.exec_module(MODULE)


class HostToolResolverTest(unittest.TestCase):
    def test_windows_uses_java_d8_jar_and_dexdump_exe(self):
        command, dexdump = MODULE.resolve_tool_commands(
            "C:/jdk/bin/java.exe",
            "C:/android/build-tools/37.0.0/lib/d8.jar",
            "C:/android/build-tools/37.0.0/dexdump",
            "windows",
        )
        self.assertEqual(
            ["C:/jdk/bin/java.exe", "-cp", "C:/android/build-tools/37.0.0/lib/d8.jar", "com.android.tools.r8.D8"],
            command,
        )
        self.assertEqual("C:/android/build-tools/37.0.0/dexdump.exe", dexdump)

    def test_linux_uses_java_d8_jar_and_unix_dexdump(self):
        command, dexdump = MODULE.resolve_tool_commands(
            "/usr/lib/jvm/bin/java",
            "/opt/android/build-tools/37.0.0/lib/d8.jar",
            "/opt/android/build-tools/37.0.0/dexdump.exe",
            "linux",
        )
        self.assertEqual("com.android.tools.r8.D8", command[-1])
        self.assertEqual("/opt/android/build-tools/37.0.0/dexdump", dexdump)

    def test_macos_uses_java_d8_jar_and_unix_dexdump(self):
        command, dexdump = MODULE.resolve_tool_commands(
            "/Library/Java/bin/java",
            "/Users/dev/Android/build-tools/37.0.0/lib/d8.jar",
            "/Users/dev/Android/build-tools/37.0.0/dexdump.exe",
            "macos",
        )
        self.assertEqual("com.android.tools.r8.D8", command[-1])
        self.assertEqual("/Users/dev/Android/build-tools/37.0.0/dexdump", dexdump)

    def test_unknown_platform_fails_closed(self):
        with self.assertRaises(ValueError):
            MODULE.resolve_tool_commands("java", "d8.jar", "dexdump", "freebsd")

    def test_only_exact_host_fixture_ksp_classes_are_fixture_owned(self):
        self.assertTrue(
            MODULE.is_fixture_owned_class(
                "Lorg/lsposed/lsprivilege/generated/LSPrivilegeGeneratedOperationModule;",
            ),
        )
        self.assertTrue(
            MODULE.is_fixture_owned_class(
                "Lorg/lsposed/lsprivilege/generated/LSPrivilegeGeneratedOperationRefs;",
            ),
        )
        self.assertFalse(MODULE.is_fixture_owned_class("Lorg/lsposed/lsprivilege/generated/UnrelatedClass;"))


if __name__ == "__main__":
    unittest.main()
