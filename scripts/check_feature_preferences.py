#!/usr/bin/env python3
"""Compile unmodified FeaturePreferences.java with controlled Android JVM fixtures.

No Gradle, APK, device, LSPosed runtime, real filesystem preferences or actual upgrade.
The archived baseline runs the SAME harness; its expected behavioral failures are
negative controls, not compile failures. An optional compatibility source must pass.
The default source is live production code; use --source with an archive to reproduce
historical revisions. All .class output lives in a temporary dir.
"""
from __future__ import annotations

import argparse
import base64
import hashlib
import json
from pathlib import Path
import shutil
import subprocess
import tarfile
import tempfile
from datetime import datetime, timezone

ROOT = Path(__file__).resolve().parents[1]
RELATIVE_SOURCE = Path("app/src/main/java/dev/dsh/fanqie/panel/FeaturePreferences.java")
FIXTURES = ROOT / "tests/feature-preferences"
REGRESSION_CASES = (
    "notify_failure_keeps_committed_true",
    "query_failure_then_retry_restores_true",
)
LIMITATIONS = [
    "Android APIs are controllable JVM stubs, not Android platform implementations.",
    "The real, unmodified FeaturePreferences.java executes on a JVM; its production single-thread IO executor is real.",
    "Handler delays use virtual time; IO/main rendezvous use bounded conditions/latches, not real 14-second retry sleeps.",
    "Preference memory/durable maps are fixtures. Resetting confirmed and reloading the fixture map simulates state reconstruction, not an Android process restart, real disk durability, or package upgrade.",
    "Provider responses/notifications are simulated. Binder IPC, process death, stopped packages, package visibility, framework/OEM behavior and filesystem permissions are not verified.",
    "No Android/LSPosed runtime, device upgrade, APK installation, UI, download speed, or release-build validation is performed by this script.",
]


def digest(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def load_source(path: Path) -> bytes:
    if path.is_dir():
        path = path / RELATIVE_SOURCE
    if path.name.endswith((".tar.gz", ".tgz", ".tar")):
        with tarfile.open(path, "r:*") as archive:
            matches = [m for m in archive.getmembers()
                       if m.isfile() and m.name.removeprefix("./") == str(RELATIVE_SOURCE)]
            if len(matches) != 1:
                raise ValueError(f"expected exactly one archived source: {path}")
            return archive.extractfile(matches[0]).read()
    return path.read_bytes()


def run_revision(label: str, origin: Path, source: bytes, javac: str, java: str) -> dict:
    result = {"label": label, "origin": str(origin), "source_sha256": digest(source),
              "source_copied_without_edits": True, "cases": []}
    with tempfile.TemporaryDirectory(prefix="feature-preferences-jvm-") as temporary:
        work = Path(temporary)
        staged = work / "src/dev/dsh/fanqie/panel/FeaturePreferences.java"
        staged.parent.mkdir(parents=True)
        staged.write_bytes(source)
        classes = work / "classes"
        classes.mkdir()
        fixture_files = sorted(FIXTURES.rglob("*.java"))
        command = [javac, "--release", "17", "-encoding", "UTF-8", "-d", str(classes),
                   str(staged), *(str(path) for path in fixture_files)]
        compilation = subprocess.run(command, text=True, stdout=subprocess.PIPE,
                                     stderr=subprocess.STDOUT, timeout=45)
        result["compile"] = {"exit_code": compilation.returncode, "output": compilation.stdout,
                             "release": 17, "fixture_file_count": len(fixture_files)}
        if compilation.returncode:
            result.update(passed=0, failed=0, execution_completed=False)
            return result
        execution = subprocess.run([java, "-cp", str(classes),
                                    "dev.dsh.fanqie.panel.FeaturePreferencesHarness"],
                                   text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
                                   timeout=45)
        result["execution"] = {"exit_code": execution.returncode, "output": execution.stdout}
        totals = None
        for line in execution.stdout.splitlines():
            fields = line.split("\t")
            if fields[0] == "CASE" and len(fields) == 4:
                result["cases"].append({"id": fields[1], "passed": fields[2] == "PASS",
                                        "detail": base64.b64decode(fields[3]).decode("utf-8")})
            elif fields[0] == "META" and len(fields) == 3:
                result.setdefault("api", {})[fields[1]] = fields[2] == "true"
            elif fields[0] == "FEATURE" and len(fields) == 3:
                result.setdefault("registered_features", {})[fields[1]] = fields[2] == "true"
            elif fields[0] == "TOTAL" and len(fields) == 3:
                totals = (int(fields[1]), int(fields[2]))
        result["passed"] = sum(case["passed"] for case in result["cases"])
        result["failed"] = len(result["cases"]) - result["passed"]
        result["execution_completed"] = totals == (result["passed"], result["failed"]) and bool(result["cases"])
    return result


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--source", type=Path, default=ROOT / RELATIVE_SOURCE,
                        help="Source file, project directory, or tar archive containing the source")
    parser.add_argument("--baseline", type=Path,
                        default=ROOT / "analysis/upgrade-state-0.2.5/before.tar.gz")
    parser.add_argument("--compatibility-source", type=Path,
                        help="Optional older source/archive required to pass the same applicable scenarios")
    parser.add_argument("--require-feature", action="append", default=[],
                        help="Require this registered key in the current source; repeat for multiple keys")
    parser.add_argument("--output", type=Path,
                        default=ROOT / "analysis/local-membership-0.2.6/feature-logic-checks.json")
    args = parser.parse_args()
    javac, java = shutil.which("javac"), shutil.which("java")
    if not javac or not java:
        parser.error("javac and java must already be installed; this script does not install toolchains")
    current_bytes, old_bytes = load_source(args.source), load_source(args.baseline)
    compatibility_bytes = load_source(args.compatibility_source) if args.compatibility_source else None
    prior_runs = []
    if args.output.is_file():
        prior = json.loads(args.output.read_text(encoding="utf-8"))
        prior_runs = prior.get("prior_failed_runs", [])
        if not prior.get("passed", False):
            prior_runs.append({
                "generated_at_utc": prior.get("generated_at_utc"),
                "source_sha256": prior.get("current", {}).get("source_sha256"),
                "current_passed": prior.get("current", {}).get("passed"),
                "current_failed": prior.get("current", {}).get("failed"),
                "failed_cases": [case for case in prior.get("current", {}).get("cases", []) if not case["passed"]],
                "resolution": "Previous failed result retained for review; consult its failed-case details and the final source/fixture hashes. This runner does not infer a cause or claim a fixture-only correction.",
            })
    report = {
        "schema_version": 2,
        "generated_at_utc": datetime.now(timezone.utc).isoformat(),
        "kind": "JVM logic checks with controlled Android stubs",
        "membership_hooks_executed": False,
        "real_membership_or_ad_removal_verified": False,
        "limitations": LIMITATIONS,
        "prior_failed_runs": prior_runs,
        "toolchain": {name: subprocess.run([executable, "-version"], text=True, stdout=subprocess.PIPE,
                                          stderr=subprocess.STDOUT, check=True).stdout.strip()
                      for name, executable in (("javac", javac), ("java", java))},
        "fixture_sha256": {str(path.relative_to(ROOT)): digest(path.read_bytes())
                           for path in sorted(FIXTURES.rglob("*.java"))},
        "runner_sha256": digest(Path(__file__).read_bytes()),
    }
    current = run_revision("current", args.source, current_bytes, javac, java)
    baseline = run_revision("archived_negative_control", args.baseline, old_bytes, javac, java)
    report["current"], report["baseline"] = current, baseline
    report["production_source_unmodified_during_check"] = load_source(args.source) == current_bytes
    report["required_features"] = {
        key: key in current.get("registered_features", {}) for key in args.require_feature
    }
    compatibility = None
    if compatibility_bytes is not None:
        compatibility = run_revision("archived_compatibility", args.compatibility_source,
                                     compatibility_bytes, javac, java)
        report["compatibility"] = compatibility
        report["compatibility_source_unmodified_during_check"] = (
            load_source(args.compatibility_source) == compatibility_bytes
        )
    report["compatibility_passed"] = compatibility is None or (
        compatibility["compile"]["exit_code"] == 0 and compatibility["execution_completed"]
        and compatibility["failed"] == 0 and compatibility["execution"]["exit_code"] == 0
        and report["compatibility_source_unmodified_during_check"]
    )
    current_cases = {case["id"]: case for case in current["cases"]}
    old_cases = {case["id"]: case for case in baseline["cases"]}
    report["regression_controls"] = [
        {"id": name, "current_passed": current_cases.get(name, {}).get("passed"),
         "baseline_behavior_failed": old_cases.get(name, {}).get("passed") is False,
         "confirmed": current_cases.get(name, {}).get("passed") is True
                      and old_cases.get(name, {}).get("passed") is False
                      and baseline["compile"]["exit_code"] == 0
                      and baseline["execution_completed"]}
        for name in REGRESSION_CASES
    ]
    report["baseline_api_compatibility"] = (
        "A dynamic Callback proxy compiles and executes against both APIs. The old interface lacks "
        "onUnavailable; its actual false callbacks, missing recovery and notify rollback are observed "
        "as behavioral failures. No production-source adaptation or compile-error-only evidence is used."
    )
    report["passed"] = (current["compile"]["exit_code"] == 0 and current["execution_completed"]
                        and current["failed"] == 0 and current["execution"]["exit_code"] == 0
                        and report["production_source_unmodified_during_check"]
                        and report["compatibility_passed"] and all(report["required_features"].values())
                        and all(control["confirmed"] for control in report["regression_controls"]))
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({"passed": report["passed"], "current_passed": current["passed"],
                      "current_failed": current["failed"], "baseline_passed": baseline["passed"],
                      "baseline_failed": baseline["failed"], "regression_controls": report["regression_controls"],
                      "compatibility_passed": compatibility["passed"] if compatibility else None,
                      "compatibility_failed": compatibility["failed"] if compatibility else None,
                      "registered_features": current.get("registered_features", {}),
                      "required_features": report["required_features"],
                      "output": str(args.output)}, ensure_ascii=False, indent=2))
    for revision in (current, baseline, *([compatibility] if compatibility else [])):
        if revision["compile"]["exit_code"]:
            print(revision["label"] + " COMPILE ERROR:\n" + revision["compile"]["output"])
        elif revision is not baseline:
            for case in revision["cases"]:
                if not case["passed"]:
                    print(revision["label"] + " FAILURE " + case["id"] + ": " + case["detail"])
    return 0 if report["passed"] else 1


if __name__ == "__main__":
    raise SystemExit(main())
