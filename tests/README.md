# Visual model smoke test
Run from RiverCraft with JDK 17:
```sh
javac --release 17 -d test-out src/main/java/com/rivercraft/fishing/FishingMotion.java src/main/java/com/rivercraft/fishing/FishingVisual.java tests/VisualTest.java
java -cp test-out com.rivercraft.fishing.VisualTest
```
This checks bounded client prediction, not Forge compilation or in-game rendering.

## 7.3 campaign quest invariants
```sh
javac --release 17 -d test-out src/main/java/com/rivercraft/fishing/CampaignQuest.java tests/CampaignQuestTest.java
java -cp test-out com.rivercraft.fishing.CampaignQuestTest
```
Checks 30 stable quest IDs, chapter transitions, seven letter allocations, the watch order and all four unique portrait groups. It does not run Minecraft or exercise world events.

## 7.3 city and kraken resources
```sh
python tests/campaign_city_resources.py
```
Checks all 30 irregular house plots, island support, roof and street clearance, ocean building variants, and the editable 60×60 kraken source. It does not render the city or entity in Minecraft.

## Treasure reveal and distribution
```sh
javac --release 17 -d test-out src/main/java/com/rivercraft/fishing/TreasureRoll.java src/main/java/com/rivercraft/fishing/TreasureReveal.java tests/TreasureRollTest.java tests/TreasureRevealTest.java
java -cp test-out com.rivercraft.fishing.TreasureRollTest
java -cp test-out com.rivercraft.fishing.TreasureRevealTest
```
These are independent tests, not an in-game inventory or rendering test.

## Gallery bonus
```sh
javac --release 17 -d test-out src/main/java/com/rivercraft/fishing/GalleryBonus.java tests/GalleryBonusTest.java
java -cp test-out com.rivercraft.fishing.GalleryBonusTest
```
Tests the pure rate/radius/deduplication rules; actual world scanning and HUD require a Forge game test.

## 5.0 enchantment balance
```sh
javac --release 17 -d test-out src/main/java/com/rivercraft/fishing/{GalleryBonus,FishingBalance}.java tests/FishingBalanceTest.java
java -cp test-out FishingBalanceTest
```
Manual in-game checks: enchant each rod at table and anvil; compare wait speed with Lure III and gallery; confirm Mending repairs a damaged rod via catch XP orbs; cast Inferno into lava and water, cast ordinary rod into lava, remove lava during a fight; check bobber rendering and particles on client and dedicated server; check water-only chest eligibility and cooking recipes with and without Farmer's Delight. These manual checks have not been run.

## 6.0 void and boss rules
```sh
javac --release 17 -d test-out src/main/java/com/rivercraft/fishing/AbyssBalance.java tests/AbyssBalanceTest.java
java -cp test-out AbyssBalanceTest
```
Manual game checks (not run): cast a complete Abyss rod from an End island over void, on land, into water, and in another dimension; place a block below the anchored hook; check client bobber and server catch; verify all three bosses spawn only in the correct medium/dimension and only on dry solid ground, not on Peaceful or near an existing boss; verify health bar, phase, trophy, unload/reload and multiplayer; verify water-only chest eligibility and FD recipes.

## 6.2 gallery, relief and boss IDs
```sh
javac --release 17 -d test-out src/main/java/com/rivercraft/fishing/{GalleryBonus,FishingBalance,RelicBalance,PortraitLayout,TreasureRoll,TreasureReveal}.java tests/{GalleryBonusTest,FishingBalanceTest,RelicLayoutTest,TreasureRollTest,TreasureRevealTest}.java
java -cp test-out com.rivercraft.fishing.GalleryBonusTest
java -cp test-out FishingBalanceTest
java -cp test-out RelicLayoutTest
java -cp test-out com.rivercraft.fishing.TreasureRollTest
java -cp test-out com.rivercraft.fishing.TreasureRevealTest
```
Manual checks: summon all three wardens in a non-Peaceful world; verify health, bar, phase, trophies, persistence; wear hat in third person and with enchanted glint; resize each portrait in all four orientations, check image seams and glowing eyes at night, remove support, break one tile, attempt resize across chunk boundary; confirm only one bonus per portrait type. Not run in-game.

## 6.3 wait HUD layout
```sh
javac --release 17 -d test-out src/main/java/com/rivercraft/fishing/{GalleryBonus,WaitHudLayout}.java tests/WaitHudLayoutTest.java
java -cp test-out WaitHudLayoutTest
```
Manual: check all GUI scales, waiting/cast/bite, Russian and English, 1/8/16 unique portraits, enchanted gear, hat in third person and warden face in-game.

## 6.6 reaction checks
```sh
javac --release 17 -d test-out src/main/java/com/rivercraft/fishing/SkillCheck.java tests/SkillCheckTest.java
java -cp test-out com.rivercraft.fishing.SkillCheckTest
```
Manual game checks (not run): catch a strong fish, press attack inside/outside sector, let the timer expire, hold attack before a check, try multiple clicks, remap attack, verify no vanilla attack during the check, switch rods or dimension, test small GUI scales and multiplayer latency. Wear each armor piece individually and together in third person; inspect front/back, enchanted glint and amulet insertion. Test on both integrated and dedicated server.

## 7.1.6.1 Natural Islands

After `gradlew.bat build prepareRunGameTestServer`, run the terrain checks and render maps with JDK 17 in PowerShell:

```powershell
$forge = (Get-ChildItem build/fg_cache -Recurse -Filter '*mapped*.jar' | Select-Object -First 1).FullName
$deps = (Get-Content build/classpath/runGameTestServer_minecraftClasspath.txt) -split '[;\r\n]+' | Where-Object { $_ -and (Test-Path $_) }
$cp = (@('build/classes/java/main', $forge) + $deps) -join [IO.Path]::PathSeparator
$out = 'build/ocean-layout-test'
javac -proc:none -encoding UTF-8 --release 17 -cp $cp -d $out tests/OceanLayoutTest.java tests/OceanTerrainDiagnostics.java
java -cp "$out;$cp" com.rivercraft.fishing.OceanLayoutTest
java '-Djava.awt.headless=true' -cp "$out;$cp" com.rivercraft.fishing.OceanTerrainDiagnostics build/ocean-maps 7.1.6.1 1 42 20260808
```

The maps show the model before surface material and vegetation placement. Their seeds are inputs to `OceanLayout`; the game derives that input from the world seed through `rivercraft:island_seed`. Run the complete Forge suite in a fresh test directory with `gradlew.bat runGameTestServer -PrivercraftGameTestDir=build/natural-islands-test`.

## 7.2.7.1 Ship routes and collision plans

After `gradlew.bat classes prepareRunGameTestServer`, run the route test and generate plans with JDK 17. Use a Java argument file to keep the long Forge classpath out of the Windows command line.

```powershell
$forge = (Get-ChildItem build/fg_cache -Recurse -Filter '*mapped*.jar' | Select-Object -First 1).FullName
$deps = (Get-Content build/classpath/runGameTestServer_minecraftClasspath.txt) -split '[;\r\n]+' | Where-Object { $_ -and (Test-Path $_) }
$out = 'build/ship-route-test'
$cp = (@($out, 'build/classes/java/main', 'build/resources/main', $forge) + $deps) -join [IO.Path]::PathSeparator
$cp = $cp.Replace('\','/')
[void][IO.Directory]::CreateDirectory($out)
('"-cp"', ('"' + $cp + '"')) | Set-Content -Encoding ascii "$out/classpath.args"
javac -proc:none -encoding UTF-8 --release 17 "@$out/classpath.args" -d $out tests/forge/ShipRouteTest.java tools/art/collision-overhaul/ShipCollisionPreview.java
java "@$out/classpath.args" com.rivercraft.fishing.ShipRouteTest
java '-Djava.awt.headless=true' "@$out/classpath.args" com.rivercraft.fishing.ShipCollisionPreview tools/art/collision-overhaul
```

The route test samples standing positions and swept body volumes on each tier at eight headings. The `liveShipCollisions` and `shipInteractions` Forge GameTests also exercise vanilla movement, berth and ladder interactions, and motion while the ship turns.

## 7.2.7.1.1 Sustained wall contact

Use the same mapped Forge classpath and output directory as the route test.

```powershell
javac -proc:none -encoding UTF-8 --release 17 "@$out/classpath.args" -d $out tests/forge/ShipSmoothCollisionTest.java
java "@$out/classpath.args" com.rivercraft.fishing.ShipSmoothCollisionTest
```

`ShipSmoothCollisionTest` reproduces the former axis-sliced collision and tests 240 movement steps on fixed, translating and turning ships. The `sustainedWallContact` Forge GameTest runs the real server movement-packet handler for 240 ticks on both flagship decks and checks movement and position corrections.
