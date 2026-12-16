#!/usr/bin/env python3
"""Manually remove repository files whose names end in `` space + number``.

Run manually from the repository root with:

    python3 tools/engineering/cleanup_space_number_files.py --dry-run
    python3 tools/engineering/cleanup_space_number_files.py

The scan includes hidden, ignored, and build paths, but skips Git metadata and
``node_modules`` owner boundaries. It never follows symlinks or removes
directories. Deletion is intentional and only occurs when this script is
explicitly run without ``--dry-run``.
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


GARBAGE_BASENAME = re.compile(r"^.+ [0-9]+(?:\..+)?$")


@dataclass(frozen=True)
class CleanupResult:
    scanned_entries: int
    matched_files: int
    deleted_files: int
    blocked_directories: int
    failures: int


def is_garbage_basename(name: str) -> bool:
    """Return whether a basename ends with a space-number suffix."""
    return GARBAGE_BASENAME.fullmatch(name) is not None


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
    """Inventory the worktree, then optionally unlink matching files/symlinks."""
    scanned = 0
    deleted = 0
    failures = 0
    pending = [root]
    candidates: list[Path] = []
    blocked: list[Path] = []

    while pending:
        directory = pending.pop()
        try:
            with os.scandir(directory) as entries:
                for entry in entries:
                    scanned += 1
                    path = Path(entry.path)
                    try:
                        if entry.name in {".git", "node_modules"}:
                            continue
                        if entry.is_symlink():
                            if is_garbage_basename(entry.name):
                                candidates.append(path)
                            continue
                        elif entry.is_dir(follow_symlinks=False):
                            if is_garbage_basename(entry.name):
                                blocked.append(path)
                            else:
                                pending.append(path)
                            continue
                        elif entry.is_file(follow_symlinks=False) and is_garbage_basename(entry.name):
                            candidates.append(path)
                    except OSError as error:
                        failures += 1
                        emit(f"failed to inspect {path}: {error}")
        except OSError as error:
            failures += 1
            emit(f"failed to scan {directory}: {error}")

    for path in blocked:
        emit(f"blocked matching directory: {path}")

    if not blocked and not failures:
        for path in candidates:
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

    matched = len(candidates) + len(blocked)
    emit(
        "cleanup summary: "
        f"scanned={scanned} matched={matched} deleted={deleted} "
        f"blocked_directories={len(blocked)} failures={failures} "
        f"mode={'dry-run' if dry_run else 'delete'}"
    )
    return CleanupResult(scanned, matched, deleted, len(blocked), failures)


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
            "The scan includes hidden, ignored, and build paths, but skips .git and node_modules.\n"
            "It does not follow symlinks or remove directories. Without --dry-run, matching files\n"
            "and symlinks are deleted; a matching real directory blocks all deletion."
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
    return 1 if result.failures or result.blocked_directories else 0


if __name__ == "__main__":
    raise SystemExit(main())
