#!/usr/bin/env python
# -*- coding: utf-8 -*-
"""纯命令行构建脚本：aapt2 -> javac -> d8 -> zipalign -> apksigner（无需 Gradle）。
工程目录含中文，aapt2 在中文路径下会报错，所以统一复制到 ASCII 临时目录里构建。
"""
import os, shutil, subprocess, sys, zipfile, glob, tempfile

ROOT = os.path.dirname(os.path.abspath(__file__))
SDK = os.environ.get("ANDROID_SDK", 'D:/Android/Sdk')
BT = os.path.join(SDK, "build-tools", "33.0.2")
ANDROID_JAR = os.path.join(SDK, "platforms", "android-33", "android.jar")
AAPT2 = os.path.join(BT, "aapt2.exe")
ZIPALIGN = os.path.join(BT, "zipalign.exe")
D8_JAR = os.path.join(BT, "lib", "d8.jar")
APKSIGNER_JAR = os.path.join(BT, "lib", "apksigner.jar")
KS_SRC = os.environ.get("KEYSTORE_PATH", os.path.join(ROOT, "..", "keystore", "release.jks"))
KS_PASS = os.environ.get("KEYSTORE_PASS", "CHANGE_ME")
KS_ALIAS = os.environ.get("KEYSTORE_ALIAS", "release")

OUT_DIR = os.path.join(ROOT, "dist")
APK_NAME = "AndroidCarCarPlayUltra_v4.1.apk"

WORK = os.path.join(tempfile.gettempdir(), "pillmask_build")


def run(cmd, **kw):
    print("[cmd]", " ".join(str(c) for c in cmd))
    r = subprocess.run(cmd, **kw)
    if r.returncode != 0:
        raise SystemExit("FAILED rc=%s: %s" % (r.returncode, cmd))
    return r


def main():
    if os.path.isdir(WORK):
        shutil.rmtree(WORK)
    os.makedirs(WORK)
    shutil.copytree(os.path.join(ROOT, "res"), os.path.join(WORK, "res"))
    shutil.copytree(os.path.join(ROOT, "src"), os.path.join(WORK, "src"))
    shutil.copy2(os.path.join(ROOT, "AndroidManifest.xml"), os.path.join(WORK, "AndroidManifest.xml"))
    shutil.copy2(KS_SRC, os.path.join(WORK, "sign.jks"))
    ks = os.path.join(WORK, "sign.jks")

    os.makedirs(os.path.join(WORK, "gen"))
    os.makedirs(os.path.join(WORK, "classes"))
    os.makedirs(os.path.join(WORK, "dex"))
    os.makedirs(OUT_DIR, exist_ok=True)

    # 1) aapt2 compile / link
    res_zip = os.path.join(WORK, "res.zip")
    run([AAPT2, "compile", "--dir", os.path.join(WORK, "res"), "-o", res_zip])
    unsigned = os.path.join(WORK, "unsigned.apk")
    run([AAPT2, "link", "-o", unsigned, "-I", ANDROID_JAR,
         "--manifest", os.path.join(WORK, "AndroidManifest.xml"),
         "--java", os.path.join(WORK, "gen"),
         "--min-sdk-version", "28", "--target-sdk-version", "30",
         "--version-code", "6", "--version-name", "4.1", "--auto-add-overlay",
         res_zip])

    # 2) javac
    sources = glob.glob(os.path.join(WORK, "src", "**", "*.java"), recursive=True) + \
              glob.glob(os.path.join(WORK, "gen", "**", "*.java"), recursive=True)
    src_list = os.path.join(WORK, "sources.txt")
    with open(src_list, "w", encoding="utf-8") as f:
        for s in sources:
            f.write(s.replace("\\", "/") + "\n")
    run(["javac", "-encoding", "UTF-8", "-source", "1.8", "-target", "1.8",
         "-classpath", ANDROID_JAR, "-d", os.path.join(WORK, "classes"), "@" + src_list],
        stderr=subprocess.STDOUT)

    # 3) d8 -> classes.dex
    classes = glob.glob(os.path.join(WORK, "classes", "**", "*.class"), recursive=True)
    dex_dir = os.path.join(WORK, "dex")
    run(["java", "-cp", D8_JAR, "com.android.tools.r8.D8", "--release",
         "--lib", ANDROID_JAR, "--min-api", "28", "--output", dex_dir] + classes)
    classes_dex = os.path.join(dex_dir, "classes.dex")
    if not os.path.isfile(classes_dex):
        raise SystemExit("classes.dex not generated")

    # 4) 把 classes.dex 塞进 apk（保留原条目的压缩方式：resources.arsc 必须 STORED，否则 targetSdk>=30 拒装）
    unaligned = os.path.join(WORK, "unaligned.apk")
    with zipfile.ZipFile(unsigned, "r") as zin, zipfile.ZipFile(unaligned, "w") as zout:
        for info in zin.infolist():
            data = zin.read(info.filename)
            zi = zipfile.ZipInfo(info.filename, date_time=info.date_time)
            zi.compress_type = info.compress_type
            zi.external_attr = info.external_attr
            zi.internal_attr = info.internal_attr
            zi.create_system = info.create_system
            zout.writestr(zi, data)
        zout.write(classes_dex, "classes.dex", compress_type=zipfile.ZIP_DEFLATED)

    # 5) zipalign
    aligned = os.path.join(WORK, "aligned.apk")
    run([ZIPALIGN, "-f", "4", unaligned, aligned])

    # 6) apksigner (v1+v2)
    out_apk = os.path.join(OUT_DIR, APK_NAME)
    if os.path.exists(out_apk):
        os.remove(out_apk)
    run(["java", "-jar", APKSIGNER_JAR, "sign",
         "--ks", ks, "--ks-type", "PKCS12",
         "--ks-pass", "pass:" + KS_PASS,
         "--ks-key-alias", KS_ALIAS,
         "--key-pass", "pass:" + KS_PASS,
         "--min-sdk-version", "28",
         "--v1-signing-enabled", "true", "--v2-signing-enabled", "true",
         "--out", out_apk, aligned])
    run(["java", "-jar", APKSIGNER_JAR, "verify", "--print-certs", out_apk])
    print("BUILD OK ->", out_apk, os.path.getsize(out_apk), "bytes")


if __name__ == "__main__":
    main()
