"""Prepare only dependency inputs. Never retry tests, lint or assembly."""
import hashlib
import http.client
import os
import re
import shutil
import socket
import subprocess
import sys
import time
import urllib.error
import urllib.request
from email.utils import parsedate_to_datetime
from pathlib import Path

TRANSIENT = {408, 429, 500, 502, 503, 504}
NETWORK = (TimeoutError, ConnectionError, socket.gaierror, http.client.IncompleteRead)
ROOT = Path("org/robolectric/android-all-instrumented")


def backoff(attempt, error, header=None):
    if attempt >= 4:
        raise error
    delay = 5 * 2 ** (attempt - 1)
    if header:
        try:
            seconds = int(header) if header.isdigit() else parsedate_to_datetime(header).timestamp() - time.time()
            delay = max(delay, seconds)
        except (ValueError, TypeError, OverflowError):
            pass
    if delay > 180:
        raise RuntimeError("Retry-After exceeds preparation budget") from error
    print(f"{error}. Retry {attempt}/3 in {delay:.1f}s", flush=True)
    time.sleep(delay)


def checksum(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def runtimes():
    # API 30 and 34 tests, plus Robolectric 4.14.1's API 35 resources.
    for line in Path(__file__).with_name("robolectric.sha256").read_text().splitlines():
        expected, name = line.split()
        dest = Path.home() / ".m2/repository" / ROOT / name
        if dest.is_file() and checksum(dest) == expected:
            print(f"Verified cache hit {name}")
            continue
        print(f"Cache miss or invalid digest. Downloading {name}", flush=True)
        dest.parent.mkdir(parents=True, exist_ok=True)
        temp = dest.with_suffix(".part")
        for attempt in range(1, 5):
            try:
                url = f"https://repo.maven.apache.org/maven2/{ROOT}/{name}"
                with urllib.request.urlopen(url, timeout=90) as response, temp.open("wb") as out:
                    shutil.copyfileobj(response, out)
                    if response.length:
                        raise http.client.IncompleteRead(b"")
                if checksum(temp) != expected:
                    raise RuntimeError(f"SHA-256 mismatch for {name}")
                temp.replace(dest)
                print(f"Verified download {name}")
                break
            except urllib.error.HTTPError as exc:
                if exc.code not in TRANSIENT:
                    raise
                backoff(attempt, exc, exc.headers.get("Retry-After"))
            except urllib.error.URLError as exc:
                if not isinstance(exc.reason, NETWORK):
                    raise
                backoff(attempt, exc)
            except NETWORK as exc:
                backoff(attempt, exc)
            finally:
                temp.unlink(missing_ok=True)


def gradle():
    log = Path(os.environ["RUNNER_TEMP"]) / "prism-regression/tasks.log"
    command = ["./gradlew", "-I", ".github/ci/prepare.gradle",
               ":app:prepareRegressionDependencies", ":app:tasks", "--all",
               "--no-daemon", "--stacktrace"]
    modules = Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle")) / "caches/modules-2/files-2.1"
    native = modules / "org.robolectric/nativeruntime-dist-compat/1.0.16"
    print("Gradle native runtime cache", "hit" if any(native.glob("*/*.jar")) else "miss", flush=True)
    before = set(modules.glob("*/*/*/*/*"))
    for attempt in range(1, 5):
        with log.open("w") as stream:
            result = subprocess.run(command, stdout=stream, stderr=subprocess.STDOUT)
        output = log.read_text()
        if result.returncode == 0:
            added = set(modules.glob("*/*/*/*/*")) - before
            print(f"Gradle cached {len(added)} new dependency files")
            for line in output.splitlines():
                if line.startswith("Resolved "):
                    print(line)
            return
        print(output[-4000:], flush=True)
        # Gradle normally exposes only the status, not the response headers.
        codes = re.findall(r"(?i)(?:status code[: ]+|HTTP/\S+ )(\d{3})", output)
        if not (any(int(code) in TRANSIENT for code in codes) or
                re.search(r"UnknownHostException|SocketTimeoutException|Connection reset|"
                          r"Connection refused|Read timed out|Connect timed out", output)):
            sys.exit(result.returncode)
        header = re.search(r"(?im)^\s*Retry-After:\s*(.+)$", output)
        backoff(attempt, RuntimeError(f"Transient Gradle resolution failure {codes}"),
                header[1] if header else None)


if __name__ == "__main__":
    {"runtimes": runtimes, "gradle": gradle}[sys.argv[1]]()
