"""Check update compatibility and keep the last two distinct DeX builds."""
import hashlib
import re
import shutil
import subprocess
import sys
import tempfile
import zipfile
from pathlib import Path

PACKAGE = "com.gizmolabs.openwhispr.dev"
# Public certificate fingerprint from the Expo development APK on the Fold.
SIGNER = "fac61745dc0903786fb9ede62a962b399f7348f0bb6f899b8332667591033b9c"


def digest(path):
    h = hashlib.sha256()
    with path.open("rb") as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            h.update(block)
    return h.hexdigest()


def verify(tools, apk):
    certs = subprocess.check_output(
        [tools / "apksigner", "verify", "--print-certs", apk], text=True
    )
    if re.findall(r"Signer #\d+ certificate SHA-256 digest: (\w+)", certs) != [SIGNER]:
        raise SystemExit(f"Unexpected signing certificate on {apk}. Keep the installed app.")
    info = subprocess.check_output([tools / "aapt", "dump", "badging", apk], text=True)
    package = re.search(r"^package: name='([^']+)' versionCode='(\d+)'", info, re.M)
    if not package or package[1] != PACKAGE or "application-label:'OpenWhispr DeX'" not in info:
        raise SystemExit(f"Unexpected Android package or app name in {apk}")
    with zipfile.ZipFile(apk) as archive:
        for file in ("assets/index.android.bundle", "lib/arm64-v8a/libreactnative.so",
                     "lib/arm64-v8a/libsherpa-onnx-jni.so", "lib/arm64-v8a/libmoonshine-jni.so",
                     "lib/arm64-v8a/librnllama.so"):
            if not archive.getinfo(file).file_size:
                raise SystemExit(f"Empty component in {apk}: {file}")
    return int(package[2])


def publish(tools, apk, output):
    current = output / "OpenWhispr-DeX.apk"
    previous = output / "OpenWhispr-DeX-previous.apk"
    version = verify(tools, apk)
    checksum = digest(apk)
    if current.exists() and version < verify(tools, current):
        raise SystemExit("Refusing to replace the current APK with a lower version code.")
    # Copy first. A failed build or insufficient space must leave the old APK intact.
    with tempfile.TemporaryDirectory(dir=output) as staging:
        new = Path(staging) / current.name
        if not current.exists() or checksum != digest(current):
            shutil.copyfile(apk, new)
            if digest(new) != checksum:
                raise SystemExit("Copy verification failed.")
            if current.exists():
                current.replace(previous)
            new.replace(current)
        sums = Path(staging) / "SHA256SUMS"
        sums.write_text("".join(f"{digest(f)}  {f.name}\n" for f in (current, previous) if f.exists()))
        sums.replace(output / sums.name)
    print(f"Verified {PACKAGE} (versionCode {version})\n{checksum}  {current}")


if __name__ == "__main__":
    publish(*map(Path, sys.argv[1:]))
