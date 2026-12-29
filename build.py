from pathlib import Path
import argparse, os, subprocess, zipfile, secrets, hashlib, tempfile, json, shutil, xml.etree.ElementTree as ET
root=Path(__file__).resolve().parent
parser=argparse.ArgumentParser()
parser.add_argument("--toolchain",type=Path)
parser.add_argument("--sdk",type=Path)
parser.add_argument("--jdk",type=Path)
a=parser.parse_args()
if a.toolchain:
    t=a.toolchain.resolve();jdk=next(t.glob("jdk/*/bin/javac.exe")).parent
    buildtools=next(t.glob("build-tools/*/aapt2.exe")).parent;androidjar=next(t.glob("platform/*/android.jar"))
else:
    sdk=a.sdk or Path(os.environ["ANDROID_SDK_ROOT"]);jdk=(a.jdk or Path(os.environ["JAVA_HOME"]))/"bin"
    buildtools=sorted((sdk/"build-tools").glob("*"),reverse=True)[0];androidjar=sdk/"platforms/android-35/android.jar"
src=root/"android";build=root/"build";build.mkdir(exist_ok=True)
work=Path(tempfile.mkdtemp(prefix="build-",dir=build))
classes=work/"classes";classes.mkdir();dex=work/"dex";dex.mkdir()
def run(*items):subprocess.run([str(x) for x in items],check=True)
test=work/"test";test.mkdir()
run(jdk/"javac.exe","-encoding","UTF-8","-d",test,src/"src/de/rollo/rookcompanion/PetModel.java",root/"test/PetModelTest.java")
run(jdk/"java.exe","-cp",test,"de.rollo.rookcompanion.PetModelTest")
run(jdk/"javac.exe","-encoding","UTF-8","-d",test,src/"src/de/rollo/rookcompanion/NotificationPolicy.java",src/"src/de/rollo/rookcompanion/UpdatePolicy.java",src/"src/de/rollo/rookcompanion/PcPairingPolicy.java",root/"test/IntegrationPolicyTest.java")
run(jdk/"java.exe","-ea","-cp",test,"de.rollo.rookcompanion.IntegrationPolicyTest")
run(jdk/"javac.exe","-encoding","UTF-8","-d",test,src/"src/de/rollo/rookcompanion/AttentionPolicy.java",root/"test/AttentionPolicyTest.java")
run(jdk/"java.exe","-ea","-cp",test,"de.rollo.rookcompanion.AttentionPolicyTest")
run(jdk/"javac.exe","-encoding","UTF-8","-d",test,src/"src/de/rollo/rookcompanion/GesturePolicy.java",src/"src/de/rollo/rookcompanion/PingFeedback.java",src/"src/de/rollo/rookcompanion/PingWaitPolicy.java",root/"test/GesturePolicyTest.java")
run(jdk/"java.exe","-ea","-cp",test,"de.rollo.rookcompanion.GesturePolicyTest")
run(jdk/"javac.exe","-encoding","UTF-8","-d",test,src/"src/de/rollo/rookcompanion/AppSwitchPolicy.java",root/"test/AppSwitchPolicyTest.java")
run(jdk/"java.exe","-ea","-cp",test,"de.rollo.rookcompanion.AppSwitchPolicyTest")
run(buildtools/"aapt2.exe","compile","--dir",src/"res","-o",work/"resources.zip")
run(buildtools/"aapt2.exe","link","-I",androidjar,"--manifest",src/"AndroidManifest.xml","-o",work/"unsigned.apk",work/"resources.zip")
run(jdk/"javac.exe","-encoding","UTF-8","-source","8","-target","8","-classpath",androidjar,"-d",classes,*list((src/"src").rglob("*.java")))
run(jdk/"java.exe","-cp",buildtools/"lib/d8.jar","com.android.tools.r8.D8","--min-api","26","--lib",androidjar,"--output",dex,*list(classes.rglob("*.class")))
with zipfile.ZipFile(work/"unsigned.apk","a",compression=zipfile.ZIP_DEFLATED) as z:
    for f in dex.glob("classes*.dex"):z.write(f,f.name)
    for name in ("LICENSE","NOTICE"):z.write(root/name,"META-INF/"+name)
run(buildtools/"zipalign.exe","-f","-p","4",work/"unsigned.apk",work/"aligned.apk")
sign=Path(os.environ["LOCALAPPDATA"])/"RookCompanion"/"signing";sign.mkdir(parents=True,exist_ok=True)
key=sign/"release.p12";pwfile=sign/"password.txt"
if key.exists()!=pwfile.exists():raise RuntimeError("Incomplete signing key; do not overwrite")
env=os.environ.copy()
if not key.exists():
    password=secrets.token_urlsafe(32);env["ROOK_SIGNING_PASSWORD"]=password
    subprocess.run([str(jdk/"keytool.exe"),"-genkeypair","-keystore",str(key),"-storetype","PKCS12","-alias","rook","-keyalg","RSA","-keysize","3072","-validity","10000","-dname","CN=Rook Companion Local Build","-storepass:env","ROOK_SIGNING_PASSWORD"],env=env,check=True)
    pwfile.write_text(password,encoding="utf-8")
else:env["ROOK_SIGNING_PASSWORD"]=pwfile.read_text(encoding="utf-8").strip()
apk=build/"Codex-Pet-Companion.apk";signer=[str(jdk/"java.exe"),"-jar",str(buildtools/"lib/apksigner.jar")]
subprocess.run(signer+["sign","--ks",str(key),"--ks-key-alias","rook","--ks-pass","env:ROOK_SIGNING_PASSWORD","--key-pass","env:ROOK_SIGNING_PASSWORD","--out",str(apk),str(work/"aligned.apk")],check=True,env=env)
run(*signer,"verify","--verbose",apk)
run(buildtools/"aapt2.exe","dump","badging",apk)
with zipfile.ZipFile(apk) as z:
    assert z.testzip() is None and "classes.dex" in z.namelist()
    for name in ("LICENSE","NOTICE"):assert z.read("META-INF/"+name)==(root/name).read_bytes()
    assert not any(n.startswith("assets/") or n.endswith(".webp") for n in z.namelist()),"No built-in art in distributable APK"
print("APK_READY",apk,apk.stat().st_size,"SHA256",hashlib.sha256(apk.read_bytes()).hexdigest())

manifest=ET.parse(src/"AndroidManifest.xml").getroot()
ns="{http://schemas.android.com/apk/res/android}"
(build/"update.json").write_text(json.dumps({"versionCode":int(manifest.attrib[ns+"versionCode"]),"versionName":manifest.attrib[ns+"versionName"],"size":apk.stat().st_size,"sha256":hashlib.sha256(apk.read_bytes()).hexdigest()},indent=2),encoding="utf-8")

# Older installed versions request the previous asset filename. Keep the two APKs identical.
shutil.copyfile(apk,build/"Rook-Companion.apk")
