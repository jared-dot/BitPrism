"""Stage the updater manifest only after the persistent signer has been verified."""
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import sys

apk = Path(sys.argv[1])
if os.environ['SIGNING_MODE'] != 'release':
    sys.exit('Persistent signing required')
tools = Path(os.environ['ANDROID_HOME']) / 'build-tools/36.0.0'
badging = subprocess.check_output([tools / 'aapt', 'dump', 'badging', apk], text=True)
package, code, version = re.search(r"package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'", badging).groups()
if package != 'com.jared.prismglass' or apk.name != f'BitPrism-v{version}.apk':
    sys.exit('Package or version mismatch')
report = subprocess.check_output([tools / 'apksigner', 'verify', '--print-certs', apk], text=True)
signers = re.findall(r'^Signer #\d+ certificate SHA-256 digest: ([0-9a-f]{64})$', report, re.M)
if signers != [sys.argv[2]]:
    sys.exit('Unexpected signing certificate')
metadata = dict(asset=apk.name, versionCode=int(code), packageId=package,
                sha256=hashlib.sha256(apk.read_bytes()).hexdigest(), signingSha256=signers)
apk.with_name('bitprism-release.json').write_text(json.dumps(metadata, indent=2) + '\n')
print('Verified release metadata for', apk.name, 'versionCode', code)
