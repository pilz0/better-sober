"""Validate the offline catalog, exported Room schema and Android privacy settings."""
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
    db = read("app/schemas/foo.pilz.bettersober.data.room.AppDatabase/1.json")["database"]
    assert db["version"] == 1
    assert {e["tableName"] for e in db["entities"]} == set(
        "Tracker Streak Review Urge Pledge Reason Photo Symptom Goal Answer Quote".split()
    )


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


if __name__ == "__main__":
    checks = {"data": data, "schema": schema, "manifest": manifest}
    for name in sys.argv[1:] or checks:
        checks[name]()
        print(f"{name} passed")
