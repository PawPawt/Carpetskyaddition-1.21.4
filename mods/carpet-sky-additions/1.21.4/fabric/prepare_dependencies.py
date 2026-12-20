"""Fetch exact build inputs from their Modrinth releases. Python 3.9+ standard library."""
from pathlib import Path
import hashlib
import json
import urllib.request
import sys

def retrieve(entry, folder):
    name=entry["name"]
    if Path(name).name!=name or not entry["url"].startswith("https://cdn.modrinth.com/data/"):
        raise ValueError(name)
    dest=folder/name
    if dest.exists():
        if hashlib.sha256(dest.read_bytes()).hexdigest()!=entry["sha256"]:
            raise RuntimeError(f"Existing file differs from pinned version: {dest}")
        print("Checked",name)
        return
    req=urllib.request.Request(entry["url"],headers={"User-Agent":"CarpetSkyAdditions-localbuild/1.0"})
    with urllib.request.urlopen(req,timeout=45) as resp:
        data=resp.read()
    if hashlib.sha256(data).hexdigest()!=entry["sha256"]:
        raise ValueError(f"SHA-256 mismatch for {name}")
    with dest.open("xb") as out:
        out.write(data)
    print("Downloaded and verified",name)

if __name__=="__main__":
    base=Path(__file__).resolve().parent
    entries=json.loads((base/"dependencies.json").read_text(encoding="utf8"))
    folder=base/"libs"
    folder.mkdir(exist_ok=True)
    for entry in entries:
        if entry["modid"]!="fabric-api":
            retrieve(entry,folder)
