#!/usr/bin/env python3
"""Build and inspect the fixture-only Android code-root used by instrumentation tests."""

import argparse
import hashlib
import json
import re
import shutil
import subprocess
import tempfile
import zipfile
from pathlib import Path


PLUGIN_ID = "dev.lsprivilege.hostfixture"
OPERATION = "META-INF/lsprivilege/operations/dev.lsprivilege.hostfixture_main_attack.json"
DESCRIPTOR = "META-INF/lsprivilege/operation-descriptors/dev.lsprivilege.hostfixture_main_attack.json"
FORBIDDEN = ("Lorg/lsposed/lsprivilege/plugin/api/", "Lkotlin/", "Lkotlinx/", "Landroidx/", "Landroid/")
D8_SYNTHETIC_CLASSES = {"Lcom/android/tools/r8/annotations/LambdaMethod;"}
FIXTURE_KSP_CLASSES = {
    "Lorg/lsposed/lsprivilege/generated/LSPrivilegeGeneratedOperationModule;",
    "Lorg/lsposed/lsprivilege/generated/LSPrivilegeGeneratedOperationRefs;",
}


def is_fixture_owned_class(descriptor: str) -> bool:
    """Accept fixture source classes and only this producer's two KSP products."""
    return descriptor.startswith("Ldev/lsprivilege/hostfixture/") or descriptor in FIXTURE_KSP_CLASSES


def digest(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def canonical(value: object) -> bytes:
    return json.dumps(value, ensure_ascii=False, sort_keys=True, separators=(",", ":")).encode()


def resolve_tool_commands(java_executable: str, d8_jar: str, dexdump: str, platform: str) -> tuple[list[str], str]:
    """Resolve the cross-platform D8 Java entry point and platform-specific dexdump binary."""
    normalized = platform.lower()
    if normalized not in {"windows", "linux", "macos"}:
        raise ValueError(f"unsupported host platform: {platform}")
    expected_suffix = ".exe" if normalized == "windows" else ""
    resolved_dexdump = str(Path(dexdump).parent / f"dexdump{expected_suffix}")
    resolved_d8 = [java_executable, "-cp", d8_jar, "com.android.tools.r8.D8"]
    return resolved_d8, resolved_dexdump


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--d8-java", required=True)
    parser.add_argument("--d8-jar", required=True)
    parser.add_argument("--dexdump", required=True)
    parser.add_argument("--platform", required=True, choices=("windows", "linux", "macos"))
    parser.add_argument("--fixture", required=True)
    parser.add_argument("--classpath", action="append", default=[])
    parser.add_argument("--output", required=True)
    parser.add_argument("--assets", required=True)
    args = parser.parse_args()
    d8_command, resolved_dexdump = resolve_tool_commands(args.d8_java, args.d8_jar, args.dexdump, args.platform)
    if Path(resolved_dexdump) != Path(args.dexdump):
        raise SystemExit(f"dexdump path does not match {args.platform} resolver: {args.dexdump}")
    fixture = Path(args.fixture)
    output = Path(args.output)
    output.parent.mkdir(parents=True, exist_ok=True)

    with zipfile.ZipFile(fixture) as source:
        names = set(source.namelist())
        fixture_class_entries = {name for name in names if name.endswith(".class")}
        expected_classes = {
            "L" + name.removesuffix(".class") + ";"
            for name in fixture_class_entries
            if is_fixture_owned_class("L" + name.removesuffix(".class") + ";")
        }
        generated_entries = {descriptor[1:-1] + ".class" for descriptor in FIXTURE_KSP_CLASSES}
        if not expected_classes or not generated_entries.issubset(fixture_class_entries) or OPERATION not in names or DESCRIPTOR not in names:
            raise SystemExit("fixture jar lacks owned classes or generated operation resources")
        resources = {name: source.read(name) for name in (OPERATION, DESCRIPTOR)}

    with tempfile.TemporaryDirectory(prefix="lsprivilege-host-fixture-d8-") as temporary:
        raw = Path(temporary) / "fixture-d8.jar"
        command = [*d8_command, "--min-api", "31", "--output", str(raw)]
        for entry in args.classpath:
            command.extend(("--classpath", entry))
        command.append(str(fixture))
        subprocess.run(command, check=True)
        with zipfile.ZipFile(raw) as dexed:
            dex = dexed.read("classes.dex")
        with zipfile.ZipFile(output, "w", zipfile.ZIP_DEFLATED) as merged:
            dex_entry = zipfile.ZipInfo("classes.dex", date_time=(1980, 1, 1, 0, 0, 0))
            dex_entry.compress_type = zipfile.ZIP_DEFLATED
            merged.writestr(dex_entry, dex)
            for name, value in resources.items():
                resource_entry = zipfile.ZipInfo(name, date_time=(1980, 1, 1, 0, 0, 0))
                resource_entry.compress_type = zipfile.ZIP_DEFLATED
                merged.writestr(resource_entry, value)

    dexdump = subprocess.run(
        [args.dexdump, "-d", str(output)], check=True, text=True, capture_output=True
    ).stdout
    actual_classes = set(re.findall(r"Class descriptor\s+: '([^']+)'", dexdump))
    fixture_classes = {value for value in actual_classes if is_fixture_owned_class(value)}
    if not expected_classes.issubset(fixture_classes):
        missing = sorted(expected_classes - actual_classes)
        raise SystemExit(f"fixture dex class closure mismatch missing={missing}")
    non_fixture = actual_classes - fixture_classes - D8_SYNTHETIC_CLASSES
    if non_fixture or any(value.startswith(FORBIDDEN) for value in actual_classes):
        raise SystemExit(f"fixture dex contains dependency classes: {sorted(non_fixture)}")

    code_bytes = output.read_bytes()
    code_digest = digest(code_bytes)
    operation = json.loads(resources[OPERATION])
    operation_descriptor = json.loads(resources[DESCRIPTOR])
    root_dispatch = next(
        item for item in operation_descriptor["operations"]
        if item["displayNameKey"] == "fixture.run"
    )
    manifest = {
        "format": {"major": 2, "minor": 0},
        "plugin": {"id": PLUGIN_ID, "versionCode": 1, "versionName": "Host fixture"},
        "target": {"platform": "ANDROID", "architecture": "ARM64", "minimumPlatformVersion": 31},
        "hostApi": {"major": 2, "minMinor": 0},
        "files": [{"path": "fixture-dex.jar", "sha256": code_digest}],
        "main": {
            "id": "main", "loading": "REQUIRED", "dependencies": [],
            "codeRoots": ["fixture-dex.jar"], "extensionPoints": [],
            "extensions": [
                {"point": "lsprivilege.consumer", "id": "fixture-consumer", "properties": {
                    "rootOperation": {
                        "contractId": operation_descriptor["contractId"],
                        "dispatchKey": root_dispatch["dispatchKey"],
                    },
                    "operationContracts": [operation_descriptor["contractId"]],
                    "inputAssemblerClass": f"{PLUGIN_ID}.HostFixtureConsumerAssembler",
                    "optionsFactoryClass": f"{PLUGIN_ID}.HostFixtureConsumerUiFactory"}},
                {"point": "lsprivilege.configurationSource", "id": "fixture-provider",
                 "implementationClass": f"{PLUGIN_ID}.HostFixtureSourceFactory", "properties": {
                    "outputKind": "CONFIGURATION", "configurationTypeId": {"owner": {"groupId": PLUGIN_ID, "pluginId": PLUGIN_ID}, "localId": "profile"},
                    "domains": ["HOST"]}},
                {"point": "lsprivilege.configurationRepository", "id": "profile",
                 "implementationClass": f"{PLUGIN_ID}.HostFixtureRepositoryFactory", "properties": {
                    "documentClass": f"{PLUGIN_ID}.HostFixtureProfile"}},
                operation,
            ],
            "nativeLibraries": [], "resources": [], "i18n": [],
        },
        "content": [],
    }
    manifest_bytes = canonical(manifest)
    manifest_digest = digest(manifest_bytes)
    profile = canonical({"value": "loaded-profile"})
    profile_digest = digest(profile)
    manifest_id = f"{PLUGIN_ID}:1:manifest.json"
    code_id = f"{PLUGIN_ID}:1:fixture-dex.jar"
    physical = {
        "format": 2, "hostApiMajor": 2, "hostApiMinor": 0, "kind": "CONSUMER_ROOT",
        "executionDomain": "HOST", "locale": "en-CA",
        "modules": [{"pluginId": PLUGIN_ID, "moduleId": "main"}],
        "files": [
            {"id": manifest_id, "pluginId": PLUGIN_ID, "relativePath": "manifest.json", "role": "MANIFEST",
             "size": len(manifest_bytes), "sha256": manifest_digest},
            {"id": code_id, "pluginId": PLUGIN_ID, "relativePath": "fixture-dex.jar", "role": "CODE",
             "size": len(code_bytes), "sha256": code_digest},
        ],
        "configurations": [{"fileId": "configuration:0", "recordId": "instrumentation-profile",
            "ownerGroupId": PLUGIN_ID, "ownerPluginId": PLUGIN_ID, "typeLocalId": "profile", "payloadDigest": profile_digest,
            "revision": 1, "valuePluginId": PLUGIN_ID, "valueModuleId": "main",
            "valueClassName": f"{PLUGIN_ID}.HostFixtureProfile"}],
        "artifacts": [],
    }
    asset = Path(args.assets) / "host-fixture-v2"
    if asset.exists():
        shutil.rmtree(asset)
    asset.mkdir(parents=True)
    (asset / "fixture-dex.jar").write_bytes(code_bytes)
    (asset / "manifest.json").write_bytes(manifest_bytes)
    (asset / "profile.json").write_bytes(profile)
    (asset / "physical.json").write_bytes(canonical(physical))
    (asset / "inspection.json").write_bytes(canonical({
        "classes": sorted(actual_classes), "codeSha256": code_digest,
        "manifestSha256": manifest_digest, "operationResource": OPERATION,
        "operationDescriptorResource": DESCRIPTOR,
    }))
    print(f"HOST_FIXTURE_ANDROID_ASSET=PASS CLASSES={len(actual_classes)} CODE_SHA256={code_digest}")


if __name__ == "__main__":
    main()
