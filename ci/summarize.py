#!/usr/bin/env python3
"""자동 시험 결과 요약 (report.md)"""
import os
import sys

root = sys.argv[1]
print("# 깃털 배터리 자동 시험 결과\n")
b = os.path.join(root, "apks", "build.log")
apk = os.path.join(root, "apks", "feather-battery.apk")
print("- APK: %s" % ("%d bytes" % os.path.getsize(apk) if os.path.exists(apk) else "없음 (빌드 실패)"))
if os.path.exists(b) and not os.path.exists(apk):
    lines = open(b, encoding="utf-8", errors="replace").read().splitlines()
    err = [l for l in lines if "error:" in l or "FAILED" in l or "What went wrong" in l]
    print("\n## 빌드 오류\n```")
    print("\n".join(err[:60]))
    print("```")
for d in sorted(os.listdir(root)):
    if not d.startswith("test-api"):
        continue
    p = os.path.join(root, d)
    ver = ""
    vf = os.path.join(p, "android_version.txt")
    if os.path.exists(vf):
        ver = open(vf).read().strip()
    print("\n## %s (Android %s)\n```" % (d, ver))
    lf = os.path.join(p, "log.txt")
    if os.path.exists(lf):
        for l in open(lf, encoding="utf-8", errors="replace"):
            i = l.find(" T ")
            if i >= 0 or "tick " in l or "pairing" in l or "adb:" in l or "FeatherProbe" in l and "requested" in l:
                print(l.rstrip()[l.find(":", 30) + 1:][:1500] if i < 0 else l[i + 1:].rstrip()[:3000])
    print("```")
    for name in ("sign.txt", "pair.txt", "fatal.txt", "crash.txt"):
        f = os.path.join(p, name)
        if os.path.exists(f) and os.path.getsize(f) > 0:
            txt = open(f, encoding="utf-8", errors="replace").read().strip()
            if txt and not (name == "crash.txt" and txt.count("\n") < 2):
                print("\n### %s\n```\n%s\n```" % (name, txt[:4000]))
    mf = os.path.join(p, "monkey.txt")
    if os.path.exists(mf):
        t = open(mf, encoding="utf-8", errors="replace").read()
        print("\n- 무작위 터치: %s" % ("완료" if "Monkey finished" in t else "중단됨 (fatal.txt 확인)"))
