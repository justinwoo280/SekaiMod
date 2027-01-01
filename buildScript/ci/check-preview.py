"""Verify the unsigned preview matrix and emit a small CI evidence artifact."""

import hashlib
import json
import os
import struct
import subprocess
import xml.etree.ElementTree as ET
import zipfile
from pathlib import Path


ABIS = {"armeabi-v7a": (1, 40), "arm64-v8a": (2, 183), "x86": (1, 3), "x86_64": (2, 62)}
REPORT = Path("verification")


def command(*args):
    return subprocess.check_output(args, text=True).strip()


def sha256(data):
    return hashlib.sha256(data).hexdigest()


def require(ok, message):
    if not ok:
        raise ValueError(message)


def check_native(data, abi, version):
    elf_class, machine = ABIS[abi]
    require(data[:4] == b"\x7fELF" and data[4] == elf_class, f"bad ELF: {abi}")
    require(struct.unpack_from("<HH", data, 16) == (3, machine), f"wrong ABI: {abi}")
    require(version.encode() in data and b"JNI_OnLoad" in data, f"missing core version or JNI: {abi}")
    return sha256(data)


def check_artifacts(version):
    aar = Path("app/libs/libcore.aar")
    with zipfile.ZipFile(aar) as lib:
        require(lib.testzip() is None and lib.getinfo("classes.jar").file_size, "invalid libcore AAR")
        require({n for n in lib.namelist() if n.endswith(".so")} ==
                {f"jni/{abi}/libgojni.so" for abi in ABIS}, "incomplete AAR ABI matrix")
        native = {abi: check_native(lib.read(f"jni/{abi}/libgojni.so"), abi, version) for abi in ABIS}

    tools = Path(os.environ["ANDROID_HOME"]) / "build-tools/35.0.1"
    folder = Path("app/build/outputs/apk/preview/release")
    apks = list(folder.glob("*.apk"))
    require(len(apks) == len(ABIS) and not list(folder.glob("*.idsig")), "unexpected APK output")
    results = {}
    for path in apks:
        data = path.read_bytes()
        with zipfile.ZipFile(path) as apk:
            require(apk.testzip() is None, f"invalid APK: {path}")
            names = apk.namelist()
            libraries = [n for n in names if n.endswith("/libgojni.so")]
            require(len(libraries) == 1, f"expected one libgojni.so: {path}")
            abi = libraries[0].split("/")[1]
            require(abi in ABIS and abi not in results and abi in path.name, f"wrong split: {path}")
            require("classes.dex" in names and "AndroidManifest.xml" in names, f"incomplete APK: {path}")
            require("assets/licenses/sing-lwip/LICENSE" in names, f"missing native notices: {path}")
            require(not any(n.upper().startswith("META-INF/") and n.upper().endswith(
                (".SF", ".RSA", ".DSA", ".EC")) for n in names), f"v1 signature: {path}")
            require(data[apk.start_dir - 16:apk.start_dir] != b"APK Sig Block 42", f"APK signed: {path}")
            library = check_native(apk.read(libraries[0]), abi, version)
            require(library == native[abi], f"APK and AAR contain different native libraries: {abi}")
        signer = subprocess.run([tools / "apksigner", "verify", path], capture_output=True, text=True)
        require(signer.returncode == 1 and "DOES NOT VERIFY" in signer.stdout + signer.stderr,
                f"unexpected signature verification: {path}")
        package = command(tools / "aapt", "dump", "badging", path).splitlines()[0]
        require(package.startswith("package: name='moe.sekai.mod'"), package)
        results[abi] = dict(file=path.name, sha256=sha256(data), bytes=len(data), package=package,
                            jni=library, signed=False)
    return dict(aar=sha256(aar.read_bytes()), native=native, apks=results)


def check_tests():
    suites = list(Path("app/build/test-results/testPreviewReleaseUnitTest").glob("TEST-*.xml"))
    counts = {}
    for path in suites:
        result = ET.parse(path).getroot()
        require(all(int(result.get(k, 0)) == 0 for k in ("failures", "errors", "skipped")), path.name)
        counts[result.get("name")] = int(result.get("tests"))
    require(counts and all(counts.values()), "no Android unit tests")
    tests = {}
    for mode in ("core", "browser", "lwip", "race"):
        events = [json.loads(line) for line in (REPORT / f"{mode}.jsonl").read_text().splitlines()]
        failures = [e.get("Test", e.get("Package")) for e in events
                    if e["Action"] == "fail" or (e["Action"] == "skip" and "Test" in e)]
        tests[mode] = sum(e["Action"] == "pass" and "Test" in e for e in events)
        require(not failures and tests[mode], f"{mode}: failed or skipped: {failures}")
    return dict(kotlin=counts, go=tests)


if __name__ == "__main__":
    tag = command("git", "-C", "../sing-box", "describe", "--tags")
    result = dict(commit=command("git", "rev-parse", "HEAD"), tree=command("git", "rev-parse", "HEAD^{tree}"),
                  core=command("git", "-C", "../sing-box", "rev-parse", "HEAD"), tag=tag,
                  libneko=command("git", "-C", "../libneko", "rev-parse", "HEAD"),
                  toolchain=command("go", "version"), java=command("javac", "-version"),
                  tests=check_tests(), artifacts=check_artifacts(tag.removeprefix("v")))
    (REPORT / "result.json").write_text(json.dumps(result, indent=2) + "\n")
    print(result["commit"], result["core"], result["tests"], "verified four unsigned APKs")
