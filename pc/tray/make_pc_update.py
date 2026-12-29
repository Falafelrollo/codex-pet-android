"""Build a signed PC update bundle using only this project's existing release key."""
import argparse
import base64
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import tempfile

root=Path(__file__).resolve().parents[2]
parser=argparse.ArgumentParser()
parser.add_argument("--jdk-bin",required=True,type=Path)
parser.add_argument("--version",required=True,type=int)
args=parser.parse_args()
if not 1<=args.version<=1000000:
    raise SystemExit("Invalid PC channel version.")
version_text=(root/"pc/tray/Channel.cs").read_text(encoding="utf-8")
version=int(re.search(r"BundledVersion=(\d+)",version_text).group(1))
if version!=args.version:
    raise SystemExit("Bundle version must equal the source's declared PC version.")
keydir=Path(os.environ["LOCALAPPDATA"])/"RookCompanion"/"signing"
key=keydir/"release.p12"
password=(keydir/"password.txt").read_text(encoding="utf-8").strip()
if not key.is_file() or not password:
    raise SystemExit("Existing project release key required; never create or replace it here.")
pub_source=(root/"pc/tray/ReleaseKey.cs").read_text(encoding="utf-8")
public=base64.b64decode(re.search(r'CertificateBase64\s*=\s*"([^"]+)"',pub_source).group(1),validate=True)
def digest(data):return hashlib.sha256(data).hexdigest()
def compact(value):return json.dumps(value,sort_keys=True,separators=(",",":"),ensure_ascii=True).encode("utf-8")
files={name:(root/"pc"/name).read_bytes() for name in ("status_bridge.py","dot_status_watcher.ps1","dot_ping.ps1")}
bundle=compact({name:base64.b64encode(data).decode("ascii") for name,data in files.items()})
payload=compact({"channel":"rook-companion-pc-v1","version":version,"bundleSize":len(bundle),"bundleSha256":digest(bundle),"files":{name:digest(data) for name,data in files.items()}})
out=root/"build/tray"
out.mkdir(parents=True,exist_ok=True)
with tempfile.TemporaryDirectory(prefix="rook-pc-sign-") as work:
    work=Path(work)
    (work/"payload").write_bytes(payload)
    (work/"public.der").write_bytes(public)
    subprocess.run([str(args.jdk_bin/"javac.exe"),"-d",str(work),str(root/"pc/tray/SignManifest.java")],check=True)
    env=os.environ.copy()
    env["ROOK_SIGNING_PASSWORD"]=password
    subprocess.run([str(args.jdk_bin/"java.exe"),"-cp",str(work),"SignManifest",str(key),str(work/"payload"),str(work/"signature"),str(work/"public.der")],check=True,env=env)
    manifest=compact({"payload":base64.b64encode(payload).decode("ascii"),"signature":base64.b64encode((work/"signature").read_bytes()).decode("ascii")})
(out/"Rook-PC-Update.json").write_bytes(bundle)
(out/"pc-update.json").write_bytes(manifest)
print(f"PC_BUNDLE_READY version={version} size={len(bundle)} sha256={digest(bundle)}")
print(f"PC_MANIFEST_READY size={len(manifest)} sha256={digest(manifest)}")
