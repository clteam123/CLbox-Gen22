#!/usr/bin/env python3
import json
import pathlib
import re
import sys
import xml.etree.ElementTree as ET

ROOT = pathlib.Path(__file__).resolve().parents[1]
ASSETS = ROOT / "app/src/main/assets"

def load(name):
    return json.loads((ASSETS / name).read_text(encoding="utf-8"))

iut = load("iut_links_original.json")
luna = load("luna_links_original.json")
catalog = load("link_catalog.json")

assert len(iut) == 78, f"expected 78 IUT links, got {len(iut)}"
assert len(luna) == 110, f"expected 110 Luna links, got {len(luna)}"
assert len(catalog) == 104, f"expected 104 merged links, got {len(catalog)}"
assert len({x["url"] for x in catalog}) == len(catalog), "catalog contains duplicate URLs"
assert {x["url"] for x in iut}.issubset({x["url"] for x in luna}), "IUT URL set is not contained in Luna"
for item in catalog:
    assert item["name"].strip()
    assert item["url"].startswith(("https://", "http://"))
    assert item["category"]
    assert isinstance(item["sources"], list)

manifest = ET.parse(ROOT / "app/src/main/AndroidManifest.xml").getroot()
android = "{http://schemas.android.com/apk/res/android}"
application = manifest.find("application")
assert application is not None
assert application.get(android + "label") == "CLbox"
activities = application.findall("activity")
assert any(a.get(android + "name") == ".MainActivity" for a in activities)

gradle = (ROOT / "app/build.gradle.kts").read_text(encoding="utf-8")
assert 'versionName = "2.2.0"' in gradle
assert "minSdk = 23" in gradle
assert "compileSdk = 35" in gradle
assert 'versionCode = 220' in gradle
assert 'buildConfigField("String", "XTC_SHARE_APP_KEY"' in gradle
assert 'buildConfigField("boolean", "XTC_SHARE_SDK_PRESENT"' in gradle
assert 'implementation("androidx.core:core:1.15.0")' in gradle

file_paths = ET.parse(ROOT / "app/src/main/res/xml/file_paths.xml").getroot()
assert file_paths.find("cache-path") is not None

main = (ROOT / "app/src/main/java/cn/clbox/toolbox/MainActivity.kt").read_text(encoding="utf-8")
required = [
    "buildLinks", "buildScore", "buildMusic", "buildApps",
    "backupDisplayProfile", "restoreDisplayProfile",
    "setRotation", "toggleSystemSetting", "buildAdbTools",
    "handleSwipe", "buildTouchTest", "shareInstalledApk", "copyText",
    "buildPowerTools", "buildWifiAdbTools", "buildActivityManager",
    "buildPacketCapture", "buildHttpTools", "buildOfficialShareInfo",
    "openOfficialWeichatForPoints"
]
for token in required:
    assert token in main, f"missing feature hook: {token}"

print("CLbox project verification passed")
print(f"IUT links: {len(iut)} | Luna links: {len(luna)} | unique: {len(catalog)}")
print("Manifest, Gradle version settings and core feature hooks: OK")

crypto = ROOT / "app/src/main/java/cn/clbox/toolbox/core/CryptoBox.kt"
assert crypto.exists() and "AES/GCM/NoPadding" in crypto.read_text(encoding="utf-8")
official = ROOT / "app/src/main/java/cn/clbox/toolbox/core/OfficialXtcShareGateway.kt"
assert official.exists() and "sendRequestToXTC" in official.read_text(encoding="utf-8")
workflow = ROOT / ".github/workflows/android.yml"
assert workflow.exists() and "XTC_SHARE_APP_KEY" in workflow.read_text(encoding="utf-8")
assert (ROOT / "docs/GITHUB_MOBILE_BUILD.md").exists()
assert (ROOT / "docs/OFFICIAL_SHARE_INTEGRATION.md").exists()
assert (ROOT / "app/libs/README.md").exists()
assert "XTC_SHARE_APP_KEY" in (ROOT / ".github/workflows/android.yml").read_text(encoding="utf-8")
print("Gen 2 advanced modules and official SDK bridge: OK")

assert "积分红包辅助" in main
assert "手动发送积分红包" in main
points_doc = ROOT / "docs/POINTS_ASSISTANT.md"
assert points_doc.exists()
assert "不提供" in points_doc.read_text(encoding="utf-8")
print("Gen 2.1 points assistant and safe handoff: OK")

# Check every enum page has a renderer and an exhaustive title branch.
screens = set(re.findall(r"[A-Z][A-Z_]+", re.search(r"enum class Screen\s*\{([^}]+)\}", main, re.S).group(1)))
titles = set(re.findall(r"Screen\.([A-Z_]+)\s*->", main.split("private fun screenTitle")[1].split("private fun buildBottomNavigation")[0]))
renderers = set(re.findall(r"Screen\.([A-Z_]+)\s*->", main.split("private fun render()")[1].split("private fun updateSystemGestureExclusion")[0]))
assert screens == titles == renderers, (screens-titles, screens-renderers)
for path in ROOT.glob("app/src/main/res/**/*.xml"):
    ET.parse(path)
assert "CLBOX_KEYSTORE_PATH" in gradle
assert "testDebugUnitTest" in workflow.read_text(encoding="utf-8")
assert 'buildNetworkTools' in main and 'buildStorageTools' in main
print(f"All {len(screens)} pages have renderer and title; XML, CI and signing configuration checks passed.")
