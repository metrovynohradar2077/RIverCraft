"""Validate the expedition's Minecraft 1.20.1 templates and cross-resource references."""
import gzip
import io
import json
from pathlib import Path
import struct
import unittest

RES = Path(__file__).resolve().parents[1] / "src/main/resources"
DATA = RES / "data/rivercraft"
SITES = ("tide_port", "watch_lighthouse", "nereida_wreck")


def resource(path):
    return json.loads((DATA / (path + ".json")).read_text())


def template(name):
    stream = io.BytesIO(gzip.decompress((DATA / f"structures/{name}.nbt").read_bytes()))

    def number(fmt):
        size = struct.calcsize(">" + fmt)
        return struct.unpack(">" + fmt, stream.read(size))[0]

    def string():
        return stream.read(number("H")).decode()

    def payload(kind):
        if kind in (1, 3, 4, 6):
            return number({1: "b", 3: "i", 4: "q", 6: "d"}[kind])
        if kind == 8:
            return string()
        if kind == 9:
            child, size = number("B"), number("i")
            return [payload(child) for _ in range(size)]
        if kind == 10:
            fields = {}
            while child := number("B"):
                key = string()
                fields[key] = payload(child)
            return fields
        raise ValueError(f"Unexpected NBT type {kind}")

    assert number("B") == 10 and string() == ""
    root = payload(10)
    assert not stream.read(1)
    return root


class Expedition(unittest.TestCase):
    def test_worldgen_and_maps(self):
        sites = resource("worldgen/structure_set/ocean_voyages")["structures"]
        self.assertEqual({s["structure"] for s in sites}, {"rivercraft:" + n for n in SITES})
        for name in SITES:
            site = resource("worldgen/structure/" + name)
            self.assertGreaterEqual(site["size"], 1)
            pool = resource("worldgen/template_pool/" + name)
            self.assertEqual(pool["elements"][0]["element"]["location"], site["start_pool"])
            chart = resource("loot_tables/voyage/" + name)["pools"][0]["entries"][0]
            target = chart["functions"][0]["destination"]
            self.assertIn("rivercraft:" + name, resource("tags/worldgen/structure/" + target.split(":")[1])["values"])
            structure = template(name)
            points = set()
            for block in structure["blocks"]:
                point = tuple(block["pos"])
                self.assertNotIn(point, points)
                points.add(point)
                self.assertTrue(all(0 <= v < size for v, size in zip(point, structure["size"])))
                self.assertTrue(0 <= block["state"] < len(structure["palette"]))

    def test_key_and_cargo(self):
        merchant = template(SITES[0])["entities"][0]["nbt"]
        self.assertIn("rc72_harbormaster", merchant["Tags"])
        offers = merchant["Offers"]["Recipes"]
        key = next(x["sell"] for x in offers if x["sell"]["id"] == "minecraft:tripwire_hook")
        key_name = json.loads(key["tag"]["display"]["Name"])["text"]
        chest = resource("loot_tables/voyage/locked_chest")["pools"][0]["entries"][0]
        self.assertIn(f'Lock:"{key_name}"', chest["functions"][0]["tag"])
        self.assertIn('LootTable:"rivercraft:voyage/cargo"', chest["functions"][0]["tag"])
        self.assertEqual(len(resource("loot_tables/voyage/cargo")["pools"]), 4)
        cargo = json.dumps(resource("loot_tables/voyage/cargo"))
        for material in ("drowned_gold", "siren_silk", "storm_salt", "leviathan_bone"):
            self.assertIn("rivercraft:" + material, cargo)
        wreck = template(SITES[2])
        self.assertIn("rc72_wreck", wreck["entities"][0]["nbt"]["Tags"])
        self.assertIn({"Name": "rivercraft:astral_water"}, wreck["palette"])

    def test_container_loot(self):
        expected = {
            "tide_port": {"rivercraft:voyage/port_supplies": 3},
            "watch_lighthouse": {"rivercraft:voyage/lighthouse_cache": 1},
            "nereida_wreck": {"rivercraft:voyage/wreck_cache": 1},
        }
        for name in SITES:
            found = {}
            for block in template(name)["blocks"]:
                nbt = block.get("nbt", {})
                table = nbt.get("LootTable")
                if table is None:
                    continue
                self.assertIn("LootTableSeed", nbt)
                self.assertTrue((DATA / ("loot_tables/" + table.split(":", 1)[1] + ".json")).exists(), table)
                found[table] = found.get(table, 0) + 1
            self.assertEqual(found, expected[name], name)

    def test_personal_quest(self):
        parent = None
        for stage, loot in zip(("ocean", "port", "lighthouse", "salvage"), (*SITES, "locked_chest")):
            adv = resource("advancements/voyage/" + stage)
            self.assertEqual(adv.get("parent"), parent)
            self.assertEqual(adv["rewards"]["loot"], ["rivercraft:voyage/" + loot])
            self.assertTrue((DATA / f"functions/voyage/{stage}.mcfunction").exists())
            if stage == "lighthouse":
                player = adv["criteria"]["visit"]["conditions"]["player"]
                self.assertNotIn("type_specific", player, "1.20.1 has no minecraft:player entity sub-predicate")
            parent = "rivercraft:voyage/" + stage
        self.assertEqual(adv["criteria"], {"landed": {"trigger": "minecraft:impossible"}})


if __name__ == "__main__":
    unittest.main()
