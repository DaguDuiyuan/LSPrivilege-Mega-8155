"""Tests for the manually invoked repository garbage-file cleaner."""

from __future__ import annotations

import importlib.util
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest import mock
from contextlib import redirect_stderr, redirect_stdout
from io import StringIO


REPO = Path(__file__).resolve().parents[2]
SCRIPT = REPO / "tools/engineering/cleanup_space_number_files.py"
SPEC = importlib.util.spec_from_file_location("cleanup_space_number_files", SCRIPT)
assert SPEC and SPEC.loader
cleaner = importlib.util.module_from_spec(SPEC)
sys.modules[SPEC.name] = cleaner
SPEC.loader.exec_module(cleaner)


class GarbageBasenameTests(unittest.TestCase):
    def test_accepts_number_suffix_and_one_or_more_extensions(self):
        for name in (
            "File 2.kt",
            "archive 12.tar.gz",
            "index 2",
            ".git-index 4",
            "profile 003.json",
            "File 2..kt",
            "File 2.kt.bak ",
        ):
            with self.subTest(name=name):
                self.assertTrue(cleaner.is_garbage_basename(name))

    def test_rejects_names_without_exact_suffix(self):
        for name in (
            "File2.kt",
            "File 2.",
            "File 2 .kt",
            "File x.kt",
            "File 2x.kt",
            " 2",
            "normal.kt",
        ):
            with self.subTest(name=name):
                self.assertFalse(cleaner.is_garbage_basename(name))


class CleanupTests(unittest.TestCase):
    def setUp(self):
        self.temporary = tempfile.TemporaryDirectory(prefix="space-number-cleaner-")
        self.addCleanup(self.temporary.cleanup)
        self.root = Path(self.temporary.name)
        subprocess.run(["git", "init", "--quiet", os.fspath(self.root)], check=True)

    def make_file(self, relative: str, contents: str = "x") -> Path:
        path = self.root / relative
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(contents)
        return path

    def test_dry_run_includes_hidden_and_ignored_but_skips_external_owners(self):
        ignored = self.make_file("build/output 3.jar")
        hidden = self.make_file(".hidden/cache 2")
        git_metadata = self.make_file(".git/test-object 5")
        dependency = self.make_file("node_modules/package/cache 7.js")
        (self.root / ".gitignore").write_text("build/\n")
        output = []

        result = cleaner.cleanup(self.root, dry_run=True, emit=output.append)

        self.assertEqual(2, result.matched_files)
        self.assertEqual(0, result.deleted_files)
        self.assertEqual(0, result.blocked_directories)
        self.assertEqual(0, result.failures)
        self.assertTrue(ignored.exists())
        self.assertTrue(hidden.exists())
        self.assertTrue(git_metadata.exists())
        self.assertTrue(dependency.exists())
        self.assertIn("scanned=", output[-1])
        self.assertIn("matched=2", output[-1])
        self.assertIn("deleted=0", output[-1])

    def test_default_mode_deletes_matching_files_but_keeps_normal_files(self):
        garbage = self.make_file("folder/archive 2.tar.gz")
        normal = self.make_file("folder/archive.tar.gz")

        result = cleaner.cleanup(self.root, emit=lambda _line: None)

        self.assertFalse(garbage.exists())
        self.assertTrue(normal.exists())
        self.assertEqual(1, result.matched_files)
        self.assertEqual(1, result.deleted_files)
        self.assertEqual(0, result.blocked_directories)
        self.assertEqual(0, result.failures)

    def test_matching_directory_blocks_all_deletion(self):
        directory = self.root / "cache 2"
        directory.mkdir()
        (directory / "normal.txt").write_text("x")
        candidate = self.make_file("output 3.jar")

        result = cleaner.cleanup(self.root, emit=lambda _line: None)

        self.assertTrue(directory.is_dir())
        self.assertTrue((directory / "normal.txt").exists())
        self.assertTrue(candidate.exists())
        self.assertEqual(2, result.matched_files)
        self.assertEqual(0, result.deleted_files)
        self.assertEqual(1, result.blocked_directories)

    def test_matching_symlinks_are_removed_without_following_targets(self):
        target = self.make_file("target.txt")
        file_link = self.root / "file link 2.txt"
        file_link.symlink_to(target)
        outside = Path(self.temporary.name).parent / f"outside-{self.root.name}"
        outside.mkdir()
        self.addCleanup(lambda: outside.rmdir() if outside.exists() else None)
        outside_file = outside / "nested 9.txt"
        outside_file.write_text("external")
        self.addCleanup(lambda: outside_file.unlink(missing_ok=True))
        directory_link = self.root / "external 2"
        directory_link.symlink_to(outside, target_is_directory=True)

        result = cleaner.cleanup(self.root, emit=lambda _line: None)

        self.assertFalse(file_link.exists())
        self.assertFalse(directory_link.exists())
        self.assertTrue(outside_file.exists())
        self.assertEqual(2, result.matched_files)
        self.assertEqual(2, result.deleted_files)
        self.assertEqual(0, result.blocked_directories)

    def test_scan_failure_is_counted_and_returns_nonzero_cli_status(self):
        output = []
        with mock.patch.object(cleaner.os, "scandir", side_effect=PermissionError("denied")):
            result = cleaner.cleanup(self.root, dry_run=True, emit=output.append)
            with redirect_stdout(StringIO()), redirect_stderr(StringIO()):
                exit_status = cleaner.main(["--root", os.fspath(self.root), "--dry-run"])

        self.assertEqual(1, result.failures)
        self.assertTrue(any("failed to scan" in line for line in output))
        self.assertEqual(1, exit_status)

    def test_delete_failure_is_reported(self):
        candidate = self.make_file("output 4.jar")
        output = []
        original_unlink = Path.unlink

        def fail_candidate(path: Path, *args, **kwargs):
            if path == candidate:
                raise PermissionError("denied")
            return original_unlink(path, *args, **kwargs)

        with mock.patch.object(Path, "unlink", fail_candidate):
            result = cleaner.cleanup(self.root, emit=output.append)

        self.assertTrue(candidate.exists())
        self.assertEqual(1, result.matched_files)
        self.assertEqual(0, result.deleted_files)
        self.assertEqual(1, result.failures)
        self.assertTrue(any("failed to delete" in line for line in output))

    def test_root_must_be_the_git_worktree_root_and_not_broad(self):
        child = self.root / "nested"
        child.mkdir()
        self.assertEqual(self.root.resolve(), cleaner.validate_root(self.root))
        with self.assertRaises(ValueError):
            cleaner.validate_root(child)
        with self.assertRaises(ValueError):
            cleaner.validate_root(Path(self.root.anchor))
        with self.assertRaises(cleaner.argparse.ArgumentTypeError):
            cleaner.parse_root("   ")


if __name__ == "__main__":
    unittest.main()
