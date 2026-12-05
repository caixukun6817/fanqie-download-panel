#!/usr/bin/env python3
"""Directly compile current MembershipValues.java with small controlled JVM fixtures.

No Gradle/APK build, Android, framework injection, ads, server access or device action.
Only the production source path is passed to javac: no copied/reimplemented conversion logic.
Temporary .class files stay under tests/local-membership and are cleaned after execution.
The report belongs to analysis/local-membership-0.2.6; older release reports are untouched.
"""
from __future__ import annotations

import argparse
import base64
from datetime import datetime, timezone
import hashlib
import json
from pathlib import Path
import shutil
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "app/src/main/java/dev/dsh/fanqie/panel/MembershipValues.java"
FIXTURES = ROOT / "tests/local-membership"
REPORT = ROOT / "analysis/local-membership-0.2.6/membership-logic-checks.json"
LIMITATIONS = [
    "Pure Java controlled-fixture checks; not Android platform or a real host APK runtime.",
    "The actual selected MembershipValues.java is compiled directly and is not rewritten or copied into a substitute implementation.",
    "Model/enum fixtures match confirmed public constructor/field shapes and enum values; host serialization, obfuscation, native bodies and actual class loading are not exercised.",
    "Time is supplied deterministically to production methods; this is not a real clock-change or device time-zone test.",
    "No LSPosed/API102 hook installation or hit, account lifecycle integration, cached UI revocation, actual ad suppression, payment, server entitlement, network or device behavior is tested.",
    "No Gradle/APK build, signing, installation or release artifact validation occurs.",
]


def sha(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--source", type=Path, default=SOURCE,
                        help="Java source to compile directly; defaults to live production source")
    args = parser.parse_args()
    source = args.source.resolve()
    fixtures = sorted(FIXTURES.rglob("*.java"))
    before = source.read_bytes()
    report = {
        "schema_version": 1,
        "generated_at_utc": datetime.now(timezone.utc).isoformat(),
        "kind": "pure Java controlled-fixture membership value checks",
        "source": str(source),
        "default_live_production_source": source == SOURCE.resolve(),
        "source_sha256": sha(before),
        "source_compiled_directly": True,
        "conversion_logic_copied_or_reimplemented": False,
        "runner_sha256": sha(Path(__file__).read_bytes()),
        "fixture_sha256": {str(p.relative_to(ROOT)): sha(p.read_bytes()) for p in fixtures},
        "fixture_file_count": len(fixtures),
        "limitations": LIMITATIONS,
        "apk_build_used": False,
        "android_runtime_used": False,
        "framework_runtime_used": False,
        "network_used": False,
        "device_used": False,
        "cases": [],
    }
    javac, java = shutil.which("javac"), shutil.which("java")
    report["toolchain"] = {}
    total = None
    try:
        if not javac or not java:
            raise RuntimeError("javac and java must already exist; no toolchain is downloaded")
        if len(fixtures) != 3:
            raise RuntimeError("expected exactly model, enum, and harness fixture Java files")
        for name, binary in (("javac", javac), ("java", java)):
            version = subprocess.run([binary, "-version"], text=True, stdout=subprocess.PIPE,
                                     stderr=subprocess.STDOUT, timeout=10)
            report["toolchain"][name] = {"exit_code": version.returncode, "output": version.stdout.strip()}
            if version.returncode:
                raise RuntimeError(name + " version probe failed")
        with tempfile.TemporaryDirectory(prefix=".jvm-check-", dir=FIXTURES) as temporary:
            work = Path(temporary).resolve()
            # Verify the generated absolute cleanup target before TemporaryDirectory removes it.
            if work.parent != FIXTURES.resolve():
                raise RuntimeError("unexpected temporary cleanup directory")
            classes = work / "classes"
            classes.mkdir()
            command = [javac, "--release", "17", "-proc:none", "-implicit:none", "-encoding", "UTF-8",
                       "-d", str(classes), str(source), *(str(p) for p in fixtures)]
            compilation = subprocess.run(command, text=True, stdout=subprocess.PIPE,
                                         stderr=subprocess.STDOUT, timeout=45)
            report["compile"] = {"exit_code": compilation.returncode, "output": compilation.stdout,
                                 "java_release": 17, "direct_production_source_argument": str(source)}
            if compilation.returncode == 0:
                execution = subprocess.run([java, "-Djava.io.tmpdir=" + str(work), "-cp", str(classes),
                                           "dev.dsh.fanqie.panel.MembershipValuesHarness"],
                                          text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, timeout=30)
                report["execution"] = {"exit_code": execution.returncode, "output": execution.stdout}
                for line in execution.stdout.splitlines():
                    fields = line.split("\t")
                    if fields[0] == "CASE" and len(fields) == 4:
                        if fields[2] not in ("PASS", "FAIL"):
                            raise RuntimeError("unknown case result")
                        report["cases"].append({"id": fields[1], "passed": fields[2] == "PASS",
                                                "detail": base64.b64decode(fields[3], validate=True).decode("utf-8")})
                    elif fields[0] == "TOTAL" and len(fields) == 3:
                        if total is not None:
                            raise RuntimeError("duplicate totals")
                        total = (int(fields[1]), int(fields[2]))
    except (OSError, RuntimeError, ValueError, subprocess.TimeoutExpired) as error:
        report["runner_error"] = str(error)
    report["source_unmodified_during_check"] = source.read_bytes() == before
    report["source_sha256_after"] = sha(source.read_bytes())
    report["passed_cases"] = sum(case["passed"] for case in report["cases"])
    report["failed_cases"] = len(report["cases"]) - report["passed_cases"]
    report["case_count"] = len(report["cases"])
    identifiers = [case["id"] for case in report["cases"]]
    report["execution_completed"] = (bool(identifiers) and len(identifiers) == len(set(identifiers))
                                     and total == (report["passed_cases"], report["failed_cases"]))
    report["passed"] = (report.get("compile", {}).get("exit_code") == 0
                        and report.get("execution", {}).get("exit_code") == 0
                        and report["execution_completed"] and report["failed_cases"] == 0
                        and report["source_unmodified_during_check"] and "runner_error" not in report)
    report["runner_exit_code"] = 0 if report["passed"] else 1
    if REPORT.exists():
        prior = json.loads(REPORT.read_text(encoding="utf-8"))
        report["prior_runs"] = prior.get("prior_runs", []) + [
            {key: value for key, value in prior.items() if key != "prior_runs"}
        ]
    REPORT.parent.mkdir(parents=True, exist_ok=True)
    REPORT.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({key: report.get(key) for key in (
        "passed", "case_count", "passed_cases", "failed_cases", "source_sha256",
        "source_unmodified_during_check", "runner_exit_code")}, ensure_ascii=False, indent=2))
    print("compile_exit_code=" + str(report.get("compile", {}).get("exit_code")))
    print("execution_exit_code=" + str(report.get("execution", {}).get("exit_code")))
    print("report=" + str(REPORT))
    for case in report["cases"]:
        if not case["passed"]:
            print("FAIL " + case["id"] + "\n" + case["detail"])
    if report.get("compile", {}).get("exit_code") not in (None, 0):
        print(report["compile"]["output"])
    if "runner_error" in report:
        print("RUNNER ERROR: " + report["runner_error"])
    return report["runner_exit_code"]


if __name__ == "__main__":
    raise SystemExit(main())
