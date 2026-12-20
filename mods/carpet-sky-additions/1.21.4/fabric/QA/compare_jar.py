"""Compare a Carpet Sky Additions build to a reference JAR without executing either.

python QA/compare_jar.py reference.jar [candidate.jar] [--out report.json]
Exit codes: 0 = no missing declarations, 1 = missing material / invalid archive
content, 2 = usage error. A successful static check does not test game behavior.
"""
from __future__ import annotations

import argparse
import io
import json
import re
import struct
import sys
import zipfile
from collections import defaultdict
from pathlib import Path


class ClassFile:
    """Read only the constant pool and declared fields. Ignore Mojang/Yarn method names."""

    def __init__(self, blob):
        self.stream = io.BytesIO(blob)
        self.pool = {}
        self.fields = []
        self.strings = set()
        assert self.read(4) == bytes.fromhex("cafebabe"), "Invalid .class header"
        self.read(4)
        size, i, strings = self.u2(), 1, []
        payloads = {3: 4, 4: 4, 5: 8, 6: 8, 7: 2, 9: 4, 10: 4, 11: 4, 12: 4,
                    15: 3, 16: 2, 17: 4, 18: 4, 19: 2, 20: 2}
        while i < size:
            tag = self.read(1)[0]
            if tag == 1:
                self.pool[i] = self.read(self.u2()).decode("utf-8", "replace")
            elif tag == 8:
                strings.append(self.u2())
            else:
                self.read(payloads[tag])
            i += 2 if tag in (5, 6) else 1
        self.strings.update(self.pool[s] for s in strings)
        self.read(6)
        self.read(2 * self.u2())
        for _ in range(self.u2()):
            flags, name, desc = self.u2(), self.text(), self.text()
            annotations = set()
            for _ in range(self.u2()):
                kind = self.text()
                length = struct.unpack(">I", self.read(4))[0]
                if kind in ("RuntimeVisibleAnnotations", "RuntimeInvisibleAnnotations"):
                    for _ in range(self.u2()):
                        annotations.add(self.annotation())
                else:
                    self.read(length)
            self.fields.append((flags, name, desc, annotations))

    def read(self, n):
        data = self.stream.read(n)
        if len(data) != n:
            raise ValueError("Truncated class file")
        return data

    def u2(self):
        return struct.unpack(">H", self.read(2))[0]

    def text(self):
        return self.pool[self.u2()]

    def annotation(self):
        desc = self.text()
        for _ in range(self.u2()):
            self.u2()
            self.element()
        return desc

    def element(self):
        tag = self.read(1)
        if tag == b"@":
            self.annotation()
        elif tag == b"[":
            for _ in range(self.u2()):
                self.element()
        else:
            self.read(4 if tag == b"e" else 2)


# Only normalize registry directories. For example, "advancements/recipes/..."
# becomes "advancement/recipes/...", and the nested recipe group keeps its name.
REGISTRY = {"advancements": "advancement", "loot_tables": "loot_table",
            "functions": "function", "structures": "structure", "recipes": "recipe",
            "predicates": "predicate", "item_modifiers": "item_modifier"}
TAGS = {"items": "item", "blocks": "block", "entity_types": "entity_type",
        "fluids": "fluid", "functions": "function", "game_events": "game_event"}
DATA = re.compile(r"(?:(?:resourcepacks|datapacks)/([^/]+)/)?data/([^/]+)/([^/]+)/(.+)\.(json|nbt|mcfunction)")
PACK = re.compile(r"(?:resourcepacks|datapacks)/([^/]+)/pack\.mcmeta")
DIAGNOSTIC = {"mixins", "rule_labels", "translations", "code_classes"}


def inspect(path):
    entries, issues, formats = defaultdict(set), [], {}
    with zipfile.ZipFile(path) as jar:
        bad = jar.testzip()
        if bad:
            raise ValueError(f"Bad CRC: {bad}")
        names = set(jar.namelist())
        mod = json.loads(jar.read("fabric.mod.json"))
        for group, items in mod.get("entrypoints", {}).items():
            for entry in items:
                cls = entry if isinstance(entry, str) else entry["value"]
                if cls.split("::")[0].replace(".", "/") + ".class" not in names:
                    issues.append(f"Missing entrypoint class: {cls}")
                entries["entrypoints"].add(group)
        for obj in mod.get("mixins", []):
            spec = json.loads(jar.read(obj if isinstance(obj, str) else obj["config"]))
            for group in ("mixins", "client", "server"):
                for cls in spec.get(group, []):
                    filename = (spec["package"] + "." + cls).replace(".", "/") + ".class"
                    if filename not in names:
                        issues.append(f"Missing mixin class: {filename}")
                    entries["mixins"].add(cls.rsplit(".", 1)[-1])
        for name in sorted(names):
            if name.endswith(".class") and "$" not in name and not name.startswith("META-INF/"):
                stem = name.rsplit("/", 1)[-1][:-6]
                entries["code_classes"].add(stem)
                blob = jar.read(name)
                if not any(marker in blob for marker in (b"carpet/api/settings/Rule;",
                            b"carpet/settings/Rule;", b"autoconfig/ConfigData", b"brigadier/CommandDispatcher")):
                    continue
                cls = ClassFile(blob)
                is_config = "me/shedaniel/autoconfig/ConfigData" in cls.pool.values()
                for flags, field, desc, annotations in cls.fields:
                    if annotations & {"Lcarpet/api/settings/Rule;", "Lcarpet/settings/Rule;"}:
                        entries["rules"].add(field + ":" + desc)
                    if is_config and not flags & (0x8 | 0x80 | 0x1000):
                        entries["config"].add(field + ":" + desc)
                if b"brigadier/CommandDispatcher" in blob:
                    for literal in cls.strings & {"skyisland", "summontrader", "new", "join", "locate"}:
                        entries["commands" if literal in {"skyisland", "summontrader"}
                                else "skyisland_subcommands"].add(literal)
                continue
            if name.endswith(".json") and "/lang/" in name:
                entries["translations"].add(name.split("/", 2)[-1])
                if "/carpet/lang/" in name:
                    for key in json.loads(jar.read(name)):
                        if ".rule." in key and key.endswith(".desc"):
                            entries["rule_labels"].add(name.split("/")[-1][:5] + "/" + key.split(".")[-2])
                continue
            if m := PACK.fullmatch(name):
                entries["packs"].add(m[1])
                formats[m[1]] = json.loads(jar.read(name))["pack"]
                continue
            if not (m := DATA.fullmatch(name)):
                continue
            pack, namespace, category, resource_id, suffix = m.groups()
            category = REGISTRY.get(category, category)
            if category == "tags":
                group, _, item = resource_id.partition("/")
                resource_id = TAGS.get(group, group) + "/" + item
            key = f"{pack or 'base'}/{namespace}:{resource_id}"
            entries[category].add(key)
            data = jar.read(name)
            if not data.strip():
                issues.append("Empty resource: " + name)
            if suffix == "json":
                payload = json.loads(data)
                if category == "worldgen" and resource_id.startswith("world_preset/"):
                    for dimension, content in payload["dimensions"].items():
                        entries["generators"].add(dimension + "/" + content["generator"]["type"])
                if category == "advancement" and not payload.get("criteria"):
                    issues.append("Missing advancement criteria: " + name)
    return {"file": str(path), "id": mod["id"], "version": mod["version"],
            "depends": mod.get("depends", {}), "pack_metadata": formats, "issues": issues,
            "entries": {k: sorted(v) for k, v in sorted(entries.items())}}


def compare(reference, candidate):
    result = {"missing": {}, "added": {}, "review": {}, "issues": list(candidate["issues"])}
    if reference["id"] != candidate["id"]:
        result["issues"].append("Mod identifier changed. Review save/config compatibility.")
    for dependency in ("carpet", "cloth-config2"):
        if dependency in reference["depends"] and dependency not in candidate["depends"]:
            result["issues"].append("Dependency not declared: " + dependency)
    old, new = reference["entries"], candidate["entries"]
    for category in sorted(old.keys() | new.keys()):
        before, after = set(old.get(category, [])), set(new.get(category, []))
        if before - after:
            result["review" if category in DIAGNOSTIC else "missing"][category] = sorted(before - after)
        if after - before:
            result["added"][category] = sorted(after - before)
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("reference", type=Path)
    parser.add_argument("candidate", nargs="?", type=Path)
    parser.add_argument("--out", type=Path, help="Save full inventories and the comparison as UTF-8 JSON")
    args = parser.parse_args()
    report = {"reference": inspect(args.reference)}
    if args.candidate:
        report["candidate"] = inspect(args.candidate)
    for side, inventory in report.items():
        print(side, inventory["id"], inventory["version"])
        print("  " + ", ".join(f"{k}={len(v)}" for k, v in inventory["entries"].items()))
        print("  pack_format", {n: info.get("pack_format") for n, info in inventory["pack_metadata"].items()})
        for issue in inventory["issues"]:
            print("  ERROR", issue)
    failed = bool(report["reference"]["issues"])
    if "candidate" in report:
        diff = compare(report["reference"], report["candidate"])
        report["comparison"] = diff
        failed |= bool(diff["missing"] or diff["issues"])
        print(json.dumps(diff, indent=2, ensure_ascii=False))
    if args.out:
        if args.out.resolve() in (args.reference.resolve(), args.candidate and args.candidate.resolve()):
            parser.error("Output must not overwrite either input JAR")
        args.out.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print("Static inventory only. Verify behavior in Minecraft separately.")
    return int(failed)


if __name__ == "__main__":
    sys.exit(main())
