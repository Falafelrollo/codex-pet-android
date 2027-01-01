"""Run all JVM-only Android policy tests without creating a key or APK."""
import argparse
import os
from pathlib import Path
import subprocess
import tempfile

root=Path(__file__).resolve().parents[1]
src=root/"android/src/de/rollo/rookcompanion"
parser=argparse.ArgumentParser()
parser.add_argument("--jdk-bin",type=Path,help="Directory containing java and javac")
args=parser.parse_args()
def executable(name):
    if args.jdk_bin is None:
        return name
    return str(args.jdk_bin/(name+".exe" if os.name=="nt" else name))

policies=["PetModel","PetVisibilityPolicy","NotificationPolicy","UpdatePolicy","PcPairingPolicy","AttentionPolicy",
          "GesturePolicy","PingFeedback","PingWaitPolicy","ResyncPolicy","PcUpdateWaitPolicy","AppSwitchPolicy","UpdateSession"]
tests=sorted((root/"test").glob("*Test.java"))
with tempfile.TemporaryDirectory(prefix="rook-java-tests-") as work:
    subprocess.run([executable("javac"),"-encoding","UTF-8","-d",work,
                    *(str(src/(name+".java")) for name in policies),*(str(p) for p in tests)],check=True)
    for test in tests:
        subprocess.run([executable("java"),"-ea","-cp",work,"de.rollo.rookcompanion."+test.stem],check=True)
print(f"{len(tests)} Java test programs passed")
