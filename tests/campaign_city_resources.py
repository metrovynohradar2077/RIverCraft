"""Structural checks for the single campaign city and the sixty-block kraken."""
import json
import math
from pathlib import Path
import re
import unittest

ROOT = Path(__file__).resolve().parents[1]
CITY = ROOT / "src/main/java/com/rivercraft/fishing/CampaignCityBuilder.java"
SITES = ROOT / "src/main/java/com/rivercraft/fishing/CampaignCities.java"
WORLD = ROOT / "src/main/java/com/rivercraft/fishing/CampaignWorldData.java"
SCENES = ROOT / "src/main/java/com/rivercraft/fishing/CampaignScenes.java"
MODEL = ROOT / "blockbench_models/kraken.bbmodel"
ASSETS = ROOT / "src/main/resources/assets/rivercraft"
DATA = ROOT / "src/main/resources/data/rivercraft"


class CampaignCityResources(unittest.TestCase):
    def specs(self):
        pattern = r"new Spec\((-?\d+),(-?\d+),(\d+),(\d+),(\d+),Direction\.(NORTH|SOUTH|EAST|WEST),(\d+)\)"
        return [tuple(map(int, match[:5])) + (match[5], int(match[6]))
                for line in CITY.read_text(encoding="utf-8").splitlines()
                for match in re.findall(pattern, line)]

    def test_thirty_irregular_supported_houses(self):
        houses = self.specs()
        self.assertEqual(len(houses), 30)
        self.assertEqual(len({(h[0], h[1]) for h in houses}), 30)
        for x, z, hw, hd, floors, facing, style in houses:
            self.assertIn(floors, (2, 3))
            rx, rz = (hd + 1, hw + 1) if facing in ("EAST", "WEST") else (hw + 1, hd + 1)
            for dx in (-rx, rx):
                for dz in (-rz, rz):
                    ellipse = (x + dx) ** 2 / 76 ** 2 + (z + dz) ** 2 / 68 ** 2
                    self.assertLessEqual(ellipse, 1.0, f"Unsupported house at {x},{z}")

    def test_roofs_do_not_intersect(self):
        houses = self.specs()
        bounds = []
        for x, z, hw, hd, floors, facing, style in houses:
            rx, rz = (hd + 2, hw + 2) if facing in ("EAST", "WEST") else (hw + 2, hd + 2)
            bounds.append((x - rx, x + rx, z - rz, z + rz))
        for i, a in enumerate(bounds):
            for j in range(i):
                b = bounds[j]
                overlap_x = min(a[1], b[1]) - max(a[0], b[0])
                overlap_z = min(a[3], b[3]) - max(a[2], b[2])
                self.assertFalse(overlap_x > 0 and overlap_z > 0,
                                 f"Roof intersection between houses {j} and {i}: {overlap_x}x{overlap_z}")

    def test_main_lanes_clear_house_walls(self):
        for x, z, hw, hd, floors, facing, style in self.specs():
            rx, rz = (hd + 1, hw + 1) if facing in ("EAST", "WEST") else (hw + 1, hd + 1)
            for sample_x in range(x - rx, x + rx + 1):
                road_z = round(math.sin(sample_x * .075) * 5)
                self.assertTrue(z + rz < road_z - 3 or z - rz > road_z + 3,
                                f"Curved street crosses house at {x},{z}")
            for lane in (-31, 1, 34):
                for sample_z in range(z - rz, z + rz + 1):
                    road_x = lane + round(math.sin(sample_z * .09) * 3)
                    self.assertTrue(x + rx < road_x - 2 or x - rx > road_x + 2,
                                    f"Lane {lane} crosses house at {x},{z}")

    def test_ocean_building_variants(self):
        for family in ("astral", "tideworn_slate", "royal_marble"):
            for kind in ("stairs", "slab"):
                name = f"{family}_{kind}"
                blockstate = json.loads((ASSETS / f"blockstates/{name}.json").read_text(encoding="utf-8"))
                for entry in blockstate["variants"].values():
                    model = entry["model"].split(":", 1)[1]
                    self.assertTrue((ASSETS / f"models/{model}.json").exists(), model)
                recipe = json.loads((DATA / f"recipes/{name}.json").read_text(encoding="utf-8"))
                self.assertEqual(recipe["result"]["item"], f"rivercraft:{name}")
                self.assertNotIn("id", recipe["result"], "1.20.1 shaped results require item, not id")
                self.assertGreater(recipe["result"]["count"], 0)

    def test_every_story_site_gets_safe_decoration_upgrade(self):
        source = SITES.read_text(encoding="utf-8")
        self.assertIn('team.flags.add("city_decor_v1:"+city)', source)
        self.assertGreaterEqual(source.count("ensureDecorations(level,team,city)"), 2)
        for city in range(2, 7):
            self.assertIn(f"case {city}->", source, f"Missing decoration ensemble for site {city}")
        self.assertIn("CampaignCityBuilder.polishInteriors", source)
        self.assertIn("siteGround", source)
        self.assertIn("level.isEmptyBlock(pos)", source)

    def test_shared_city_sites_are_persistent(self):
        world = WORLD.read_text(encoding="utf-8")
        sites = SITES.read_text(encoding="utf-8")
        self.assertIn('tag.getList("CitySites",Tag.TAG_STRING)', world)
        self.assertIn('tag.put("CitySites",sites)', world)
        self.assertIn('hasCitySiteFlag(team,city,"built")', sites)
        self.assertIn('markCitySiteFlag(team,city,"decor_v1")', sites)
        self.assertIn('for(int city=1;city<7;city++)if(data.hasCitySiteFlag(team,city,"built"))return;', sites)

    def test_legacy_drowned_migration_is_one_shot(self):
        scenes = SCENES.read_text(encoding="utf-8")
        self.assertIn('q06b_surface_v1', scenes)
        self.assertIn('rivercraft_q06b', scenes)

    def test_all_crafting_results_use_1201_format(self):
        for path in (DATA / "recipes").rglob("*.json"):
            recipe = json.loads(path.read_text(encoding="utf-8"))
            if recipe.get("type") not in ("minecraft:crafting_shaped", "minecraft:crafting_shapeless"):
                continue
            self.assertIn("item", recipe["result"], path)
            self.assertNotIn("id", recipe["result"], path)

    def test_ground_lantern_does_not_replace_upper_floor(self):
        source = CITY.read_text(encoding="utf-8")
        self.assertIn("0,2,0,Blocks.LANTERN", source)
        self.assertNotIn("0,3,0,Blocks.LANTERN", source)
        self.assertIn("static void polishInteriors", source)

    def test_kraken_editable_source(self):
        model = json.loads(MODEL.read_text(encoding="utf-8"))
        self.assertEqual(model["resolution"], {"width": 512, "height": 512})
        elements = model["elements"]
        self.assertEqual(sum(e["name"].startswith("arm_") and e["name"].count("_") == 2 for e in elements), 8 * 16)
        self.assertEqual(sum(e["name"].startswith("eye_") for e in elements), 6)
        for axis in (0, 2):
            low = min(e["from"][axis] for e in elements)
            high = max(e["to"][axis] for e in elements)
            self.assertLessEqual(low, -29)
            self.assertLessEqual(high, 30)
        self.assertEqual(max(e["to"][1] for e in elements), 60)


if __name__ == "__main__":
    unittest.main()
