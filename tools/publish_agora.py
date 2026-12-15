#!/usr/bin/env python3
"""
Publishes the current version of Εορτολόγιο (Eortologio) to the Agora app store
(private repo polemarxos/BoardGames-Android, "Applications" tab).

    python3 tools/publish_agora.py --store /path/to/BoardGames-Android --apk path/to/arm64.apk

Touches ONLY this app's files in the store repo:
  Eortologio.apk, Icons/Eortologio.png, Images/Eortologio/1-3.jpg,
  changelogs/Eortologio.json, sources/Eortologio-source.zip and its own entry in apps.json.
The first time only, it also adds one "New app: Εορτολόγιο" item to hub.json news (never for updates).
Pulls right before changing anything, then commits and pushes. Run it after the version is committed here
(the source zip is made from HEAD and includes keystore/release.jks, the signing key).
"""
import argparse, datetime, json, os, re, shutil, subprocess, sys, zipfile

ID = "Eortologio"
PACKAGE = "com.polemarxos.eortologio"
RAW = "https://raw.githubusercontent.com/polemarxos/BoardGames-Android/main"
HERE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MAX_APK = 100 * 1024 * 1024


def sh(*cmd, cwd=None):
    return subprocess.run(cmd, cwd=cwd, check=True, capture_output=True, text=True).stdout.strip()


def app_version():
    g = open(os.path.join(HERE, "app/build.gradle.kts"), encoding="utf-8").read()
    name = re.search(r'val appVersion = "([0-9.]+)"', g).group(1)
    code = int(re.search(r"val appVersionCode = (\d+)", g).group(1))
    return name, code


def changes():
    """CHANGES.md → [(version, [lines])], newest first."""
    out, cur = [], None
    for line in open(os.path.join(HERE, "CHANGES.md"), encoding="utf-8"):
        m = re.match(r"^## ([0-9.]+)", line)
        if m:
            cur = (m.group(1), []); out.append(cur)
        elif cur and line.startswith("- "):
            cur[1].append(line[2:].strip())
    return out


def apk_info(apk):
    """(packageName, versionCode, versionName) read from the APK itself."""
    aapt = shutil.which("aapt2") or "/opt/android-sdk/build-tools/36.0.0/aapt2"
    b = sh(aapt, "dump", "badging", apk).splitlines()[0]
    return (re.search(r"name='([^']+)'", b).group(1), int(re.search(r"versionCode='(\d+)'", b).group(1)),
            re.search(r"versionName='([^']+)'", b).group(1))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--store", required=True)
    ap.add_argument("--apk", required=True)
    ap.add_argument("--dry-run", action="store_true")
    a = ap.parse_args()
    store = os.path.abspath(a.store)

    name, code = app_version()
    pkg, apk_code, apk_name = apk_info(a.apk)
    if (pkg, apk_code, apk_name) != (PACKAGE, code, name):
        sys.exit(f"APK is {pkg} {apk_name} ({apk_code}), expected {PACKAGE} {name} ({code})")
    if os.path.getsize(a.apk) >= MAX_APK:
        sys.exit(f"APK is {os.path.getsize(a.apk) // 1048576} MB – the store allows less than 100 MB")
    if sh("git", "status", "--porcelain", cwd=HERE):
        sys.exit("Commit the app first: the source zip is made from HEAD")

    # Always pull right before changing the store repo.
    sh("git", "pull", "--ff-only", cwd=store)

    apps_path = os.path.join(store, "apps.json")
    raw = open(apps_path, encoding="utf-8").read()
    apps = json.loads(raw)
    apps_nl = "\n" if raw.endswith("\n") else ""   # keep the file's own ending (other chats may save it without one)
    if json.dumps(apps, indent=2, ensure_ascii=False) != raw.rstrip("\n"):
        sys.exit("apps.json is not in the expected format – not touching it")
    entry = next((x for x in apps if x.get("id") == ID), None)
    if entry is not None:
        if code != entry["versionCode"] + 1:
            sys.exit(f"versionCode must go up by exactly 1: store has {entry['versionCode']}, app has {code}")
        if entry["packageName"] != pkg:
            sys.exit("package name changed – never allowed")

    # Files
    shutil.copyfile(a.apk, os.path.join(store, f"{ID}.apk"))
    os.makedirs(os.path.join(store, "Icons"), exist_ok=True)
    shutil.copyfile(os.path.join(HERE, "store/icon-512.png"), os.path.join(store, "Icons", f"{ID}.png"))
    img_dir = os.path.join(store, "Images", ID)
    os.makedirs(img_dir, exist_ok=True)
    from PIL import Image
    for i in (1, 2, 3):
        Image.open(os.path.join(HERE, f"store/screenshots/{i}.png")).convert("RGB").save(
            os.path.join(img_dir, f"{i}.jpg"), quality=88)

    # Changelog: newest first; keep entries already published, add the new version on top.
    log_path = os.path.join(store, "changelogs", f"{ID}.json")
    log = json.load(open(log_path, encoding="utf-8")) if os.path.exists(log_path) else []
    known = {e["version"] for e in log}
    today = datetime.datetime.now(datetime.timezone(datetime.timedelta(hours=2))).strftime("%Y-%m-%d")
    new = [{"version": v, "date": today, "changes": c} for v, c in changes() if v not in known]
    if not any(e["version"] == name for e in new + log):
        sys.exit(f"CHANGES.md has no section for {name}")
    log = new + log
    with open(log_path, "w", encoding="utf-8") as f:
        json.dump(log, f, indent=1, ensure_ascii=False)
        f.write("\n")

    # Source zip (HEAD, includes the signing key in keystore/)
    os.makedirs(os.path.join(store, "sources"), exist_ok=True)
    zip_path = os.path.join(store, "sources", f"{ID}-source.zip")
    sh("git", "archive", "--format=zip", "-o", zip_path, "HEAD", cwd=HERE)
    with zipfile.ZipFile(zip_path) as z:
        if "keystore/release.jks" not in z.namelist():
            sys.exit("source zip is missing keystore/release.jks")

    # apps.json: only this app's entry
    listing = {
        "title": "Εορτολόγιο",
        "genre": "Ορθόδοξο εορτολόγιο & αγιολόγιο",
        "mode": "Offline",
        "description": "Ελληνικό ορθόδοξο εορτολόγιο για γιορτές και γενέθλια, με αγιολόγιο. Ποιοι γιορτάζουν σήμερα, ο άγιος της ημέρας "
                       "με σύντομο βίο και απολυτίκιο, νηστεία, σελήνη, ανατολή και δύση του ηλίου. Ημερολόγιο για κάθε χρονιά με τις "
                       "κινητές γιορτές, αναζήτηση ονομάτων (και Giorgos, Γιωργής…), ειδοποιήσεις για τις γιορτές και τα γενέθλια των "
                       "επαφών σου, ευχές με SMS, Viber ή WhatsApp, κάρτες ευχών και πέντε widgets. Χωρίς internet και χωρίς διαφημίσεις.",
    }
    if entry is None:
        apps.append({
            "id": ID,
            "title": listing["title"],
            "packageName": pkg,
            "versionCode": code,
            "versionName": name,
            "category": "apps",
            "genre": listing["genre"],
            "mode": listing["mode"],
            "description": listing["description"],
            "apkUrl": f"{RAW}/{ID}.apk",
            "changelogUrl": f"{RAW}/changelogs/{ID}.json",
            "iconUrl": f"{RAW}/Icons/{ID}.png",
            "images": [f"{RAW}/Images/{ID}/{i}.jpg" for i in (1, 2, 3)],
        })
    else:
        entry["versionCode"] = code
        entry["versionName"] = name
        entry.update(listing)  # this app's own listing text (name, genre, description)
    with open(apps_path, "w", encoding="utf-8") as f:
        f.write(json.dumps(apps, indent=2, ensure_ascii=False) + apps_nl)

    files = [f"{ID}.apk", f"Icons/{ID}.png", f"Images/{ID}", f"changelogs/{ID}.json", f"sources/{ID}-source.zip", "apps.json"]

    # News: ONLY the first time the app is added (one item ever, kind "new"). Never for updates.
    hub_path = os.path.join(store, "hub.json")
    hub_raw = open(hub_path, encoding="utf-8").read()
    hub = json.loads(hub_raw)
    news_id = "eortologio-new"
    if entry is None and not any(n.get("id") == news_id for n in hub.get("news", [])):
        hub_nl = "\n" if hub_raw.endswith("\n") else ""
        if json.dumps(hub, indent=2, ensure_ascii=False) != hub_raw.rstrip("\n"):
            sys.exit("hub.json is not in the expected format – not touching it")
        hub["news"].insert(0, {
            "id": news_id,
            "date": today,
            "title": "New app: Εορτολόγιο",
            "text": "Ελληνικό ορθόδοξο εορτολόγιο και αγιολόγιο: ποιοι γιορτάζουν κάθε μέρα, ο βίος του αγίου, νηστεία και κινητές "
                    "γιορτές για κάθε χρονιά. Σε ειδοποιεί όταν γιορτάζει ή έχει γενέθλια κάποιος από τις επαφές σου, για να στείλεις "
                    "ευχές με ένα πάτημα. Θα το βρεις στις Εφαρμογές.",
            "kind": "new",
        })
        with open(hub_path, "w", encoding="utf-8") as f:
            f.write(json.dumps(hub, indent=2, ensure_ascii=False) + hub_nl)
        files.append("hub.json")
    sh("git", "add", "--", *files, cwd=store)
    # Safety: nothing else may be staged.
    staged = sh("git", "diff", "--cached", "--name-only", cwd=store).splitlines()
    bad = [s for s in staged if s not in ("apps.json", "hub.json") and not s.startswith((f"{ID}.apk", f"Icons/{ID}.png", f"Images/{ID}/",
                                                                         f"changelogs/{ID}.json", f"sources/{ID}-source.zip"))]
    if bad:
        sys.exit(f"unexpected files staged: {bad}")
    diff = sh("git", "diff", "--cached", "--", "apps.json", "hub.json", cwd=store)
    print(f"Staged {len(staged)} files; apps.json diff lines: {len(diff.splitlines())}")
    if a.dry_run:
        print(diff[:3000])
        # Undo everything (only this app's paths were touched).
        sh("git", "reset", "-q", "--", *files, cwd=store)
        for j in ("apps.json", "hub.json"):
            sh("git", "checkout", "--", j, cwd=store)
        for p in files:
            if p not in ("apps.json", "hub.json") and not sh("git", "ls-files", "--", p, cwd=store):
                full = os.path.join(store, p)
                shutil.rmtree(full) if os.path.isdir(full) else os.remove(full)
            elif p not in ("apps.json", "hub.json"):
                sh("git", "checkout", "--", p, cwd=store)
        return
    sh("git", "commit", "-m", f"Eortologio {name}", cwd=store)
    sh("git", "push", cwd=store)
    print(f"Published Eortologio {name} ({code})")


if __name__ == "__main__":
    main()
