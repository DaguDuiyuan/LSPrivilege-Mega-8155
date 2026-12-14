#!/usr/bin/env python3
"""Manually remove repository files whose names end in `` space + number``.

Run manually from the repository root with:

    python3 tools/engineering/cleanup_space_number_files.py --dry-run
    python3 tools/engineering/cleanup_space_number_files.py

The scan includes hidden, ignored, build, and Git metadata paths. It never follows
directory symlinks and never removes directories. Deletion is intentional and
only occurs when this script is explicitly run without ``--dry-run``.
"""

from __future__ import annotations

import argparse
from dataclasses import dataclass
import os
from pathlib import Path
import re
import subprocess
import sys
from typing import Callable


GARBAGE_BASENAME = re.compile(r" [0-9]+(?:\.[^.\s]+)*$")


@dataclass(frozen=True)
class CleanupResult:
    scanned_entries: int
    matched_files: int
    deleted_files: int
    failures: int


def is_garbage_basename(name: str) -> bool:
    """Return whether a basename ends with a space-number suffix."""
    return GARBAGE_BASENAME.search(name) is not None


def git_worktree_root(path: Path) -> Path:
    """Resolve the Git worktree root containing *path*, or raise ValueError."""
    candidate = path.expanduser().resolve(strict=True)
    if not candidate.is_dir():
        raise ValueError(f"root is not a directory: {candidate}")
    try:
        result = subprocess.run(
            ["git", "-C", os.fspath(candidate), "rev-parse", "--show-toplevel"],
            check=True,
            stdout=subprocess.PIPE,
            stderr=subprocess.PIPE,
            text=True,
        )
    except (OSError, subprocess.CalledProcessError) as error:
        detail = getattr(error, "stderr", "") or str(error)
        raise ValueError(f"root is not inside a Git worktree: {candidate}: {detail.strip()}") from error
    return Path(result.stdout.strip()).resolve(strict=True)


def validate_root(root: Path) -> Path:
    """Require *root* to be exactly a safe Git worktree root."""
    resolved = root.expanduser().resolve(strict=True)
    if not resolved.is_dir():
        raise ValueError(f"root is not a directory: {resolved}")
    if resolved == Path(resolved.anchor):
        raise ValueError("refusing to scan a filesystem root")
    home = Path.home().resolve(strict=True)
    if resolved == home:
        raise ValueError("refusing to scan the home directory")
    worktree = git_worktree_root(resolved)
    if resolved != worktree:
        raise ValueError(f"root must be the Git worktree root ({worktree}), got {resolved}")
    return resolved


def cleanup(
    root: Path,
    *,
    dry_run: bool = False,
    verbose: bool = False,
    emit: Callable[[str], None] = print,
) -> CleanupResult:
    """Scan the full worktree and optionally unlink matching files/symlinks."""
    scanned = 0
    matched = 0
    deleted = 0
    failures = 0
    pending = [root]

    while pending:
        directory = pending.pop()
        try:
            with os.scandir(directory) as entries:
                for entry in entries:
                    scanned += 1
                    path = Path(entry.path)
                    try:
                        if entry.is_symlink():
                            # Do not descend into a directory symlink. A dangling
                            # link or a link to a file is itself safe to unlink.
                            if entry.is_dir(follow_symlinks=True):
                                continue
                            eligible_file = True
                        elif entry.is_dir(follow_symlinks=False):
                            pending.append(path)
                            continue
                        else:
                            eligible_file = entry.is_file(follow_symlinks=False)

                        if not eligible_file or not is_garbage_basename(entry.name):
                            continue

                        matched += 1
                        if verbose:
                            action = "would delete" if dry_run else "deleting"
                            emit(f"{action}: {path}")
                        if not dry_run:
                            try:
                                path.unlink()
                                deleted += 1
                            except OSError as error:
                                failures += 1
                                emit(f"failed to delete {path}: {error}")
                    except OSError as error:
                        failures += 1
                        emit(f"failed to inspect {path}: {error}")
        except OSError as error:
            failures += 1
            emit(f"failed to scan {directory}: {error}")

    emit(
        "cleanup summary: "
        f"scanned={scanned} matched={matched} deleted={deleted} failures={failures} "
        f"mode={'dry-run' if dry_run else 'delete'}"
    )
    return CleanupResult(scanned, matched, deleted, failures)


def default_worktree_root() -> Path:
    """Resolve the repository containing this script, independent of cwd."""
    script_directory = Path(__file__).resolve().parent
    return git_worktree_root(script_directory)


def parse_root(value: str) -> Path:
    if not value.strip():
        raise argparse.ArgumentTypeError("root path must not be empty")
    return Path(value)


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(
        description="Manually remove repository files whose names end in space plus number.",
        formatter_class=argparse.RawDescriptionHelpFormatter,
        epilog=(
            "Run manually from the repository root:\n"
            "  python3 tools/engineering/cleanup_space_number_files.py --dry-run\n"
            "  python3 tools/engineering/cleanup_space_number_files.py\n\n"
            "The scan includes hidden, ignored, build, and Git metadata paths. It does not follow\n"
            "directory symlinks or remove directories. Without --dry-run, matching files and\n"
            "file symlinks are deleted."
        ),
    )
    parser.add_argument(
        "--root",
        type=parse_root,
        help="Git worktree root to scan (defaults to this script's repository)",
    )
    parser.add_argument(
        "--dry-run",
        action="store_true",
        help="report matching file counts without deleting anything",
    )
    parser.add_argument("--verbose", action="store_true", help="print every matching path")
    arguments = parser.parse_args(argv)

    try:
        requested_root = arguments.root or default_worktree_root()
        root = validate_root(requested_root)
    except (OSError, ValueError) as error:
        print(f"cleanup refused: {error}", file=sys.stderr)
        return 2

    result = cleanup(root, dry_run=arguments.dry_run, verbose=arguments.verbose)
    return 1 if result.failures else 0


if __name__ == "__main__":
    raise SystemExit(main())
