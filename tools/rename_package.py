#!/usr/bin/env python3
"""Rename the app package in one step.  Usage: python3 tools/rename_package.py com.yourname.hisaab
Do this BEFORE the first upload to Google Play: the package name can never change afterwards.
Changes: applicationId, namespace, every package/import line, shortcuts, and the source folders."""
import os, re, shutil, sys

OLD = "com.example.financeapp"
if len(sys.argv) != 2 or not re.fullmatch(r"[a-z][a-z0-9_]*(\.[a-z][a-z0-9_]*){2,}", sys.argv[1]):
    sys.exit("Give a package like com.yourname.hisaab (lowercase letters, digits, underscores; at least 3 parts).")
NEW = sys.argv[1]
if NEW == OLD:
    sys.exit("That is already the package name.")
if NEW.startswith("com.example") or NEW.startswith("com.android") or NEW.startswith("com.google"):
    sys.exit("Google Play rejects com.example, com.android and com.google. Pick your own.")

root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
textext = (".kt", ".kts", ".xml", ".md", ".pro", ".txt", ".html")
for dp, dn, fn in os.walk(root):
    dn[:] = [d for d in dn if d not in (".git", ".gradle", "build", ".idea")]
    for f in fn:
        if f.endswith(textext):
            p = os.path.join(dp, f)
            s = open(p, encoding="utf-8").read()
            if OLD in s:
                open(p, "w", encoding="utf-8").write(s.replace(OLD, NEW))

oldp, newp = OLD.split("."), NEW.split(".")
for base in ("app/src/main/java", "app/src/test/java"):
    src = os.path.join(root, base, *oldp)
    if not os.path.isdir(src):
        continue
    dst = os.path.join(root, base, *newp)
    os.makedirs(dst, exist_ok=True)
    for f in os.listdir(src):
        shutil.move(os.path.join(src, f), os.path.join(dst, f))
    # remove now-empty old folders
    d = src
    while d != os.path.join(root, base):
        if os.path.isdir(d) and not os.listdir(d):
            os.rmdir(d)
        d = os.path.dirname(d)
print("Done. Now: File > Sync Project with Gradle Files, then Build > Clean Project.")
