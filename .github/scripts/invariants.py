"""Validate the offline catalog, exported Room schema and Android privacy settings."""
import hashlib
import json
import sys
from pathlib import Path
import xml.etree.ElementTree as ET


def read(file):
    return json.loads(Path(file).read_text(encoding="utf-8"))


def data():
    assets = Path("app/src/main/assets")
    presets = read(assets / "addictions.json")
    stages = read(assets / "withdrawal_timelines.json")
    modules = read(assets / "workbook_modules.json")
    quotes = read(assets / "motivations.json")
    assert len({p["name"] for p in presets}) >= 30
    assert {p["category"] for p in presets} == {s["category"] for s in stages}
    assert len(stages) == 8 and all(s["phases"] for s in stages)
    assert len(modules) == 6 and all(len(m["exercises"]) == 4 for m in modules)
    assert len({q["text"] for q in quotes}) >= 120


def schema():
    expected = set(
        "Tracker Streak Review Urge Pledge Reason Photo Symptom Goal Answer Quote".split()
    )
    for version in (1, 2):
        db = read(f"app/schemas/foo.pilz.bettersober.data.room.AppDatabase/{version}.json")[
            "database"
        ]
        assert db["version"] == version
        assert {e["tableName"] for e in db["entities"]} == expected


def manifest():
    doc = ET.parse("app/src/main/AndroidManifest.xml")
    android = "{http://schemas.android.com/apk/res/android}"
    tools = "{http://schemas.android.com/tools}"
    app = doc.find("application")
    assert app.get(android + "allowBackup") == app.get(android + "usesCleartextTraffic") == "false"
    forbidden = {"android.permission.INTERNET", "android.permission.ACCESS_NETWORK_STATE"}
    assert not {p.get(android + "name") for p in doc.findall("uses-permission")
                if p.get(tools + "node") != "remove"} & forbidden
    network = ET.parse("app/src/main/res/xml/network_security_config.xml")
    assert network.find("domain-config") is None
    assert network.find("base-config").get("cleartextTrafficPermitted") == "false"


def wrapper():
    jar = Path("gradle/wrapper/gradle-wrapper.jar").read_bytes()
    digest = hashlib.sha256(jar).hexdigest()
    assert digest == "621008afc4f5d59357fcf06ffa644dd5aade5e091bdc363742710445f73cdaf8", (
        f"Unexpected gradle-wrapper.jar SHA-256: {digest}"
    )
    props = Path("gradle/wrapper/gradle-wrapper.properties").read_text(encoding="utf-8")
    entries = dict(
        line.split("=", 1)
        for line in props.splitlines()
        if line.strip() and not line.strip().startswith("#") and "=" in line
    )
    assert entries.get("validateDistributionUrl") == "true"
    sha = entries.get("distributionSha256Sum", "")
    assert len(sha) == 64 and all(c in "0123456789abcdef" for c in sha)


if __name__ == "__main__":
    checks = {"data": data, "schema": schema, "manifest": manifest, "wrapper": wrapper}
    for name in sys.argv[1:] or checks:
        checks[name]()
        print(f"{name} passed")
