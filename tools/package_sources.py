"""Package the editable RiverCraft source tree without build caches or local JDKs."""
from pathlib import Path
import zipfile

ROOT = Path(__file__).resolve().parents[1]
TARGET = ROOT.parent / "RiverCraft-7.3-sources.zip"
TEMP = TARGET.with_suffix(".zip.tmp")
DIRECTORIES = ("src", "tests", "tools", "blockbench_models", "gradle")
ROOT_FILES = (
    "AGENTS.md", "GUIDE_RU.md", "README_RU.md", "CHANGELOG_2.0.md",
    "build.gradle", "settings.gradle", "gradle.properties", "gradlew", "gradlew.bat",
    "build-java17.bat", "build-linux.sh", "build-windows.bat", "build-windows.ps1",
)

files = [ROOT / name for name in ROOT_FILES]
for directory in DIRECTORIES:
    files.extend(path for path in (ROOT / directory).rglob("*")
                 if path.is_file() and "__pycache__" not in path.parts and path.suffix != ".pyc")

with zipfile.ZipFile(TEMP, "w", zipfile.ZIP_DEFLATED, compresslevel=6) as archive:
    for path in sorted(files):
        if path.exists():
            archive.write(path, Path("RiverCraft") / path.relative_to(ROOT))
TEMP.replace(TARGET)

with zipfile.ZipFile(TARGET) as archive:
    names = set(archive.namelist())
    required = {
        "RiverCraft/src/main/java/com/rivercraft/fishing/CampaignCityBuilder.java",
        "RiverCraft/tools/generate_city_assets.py",
        "RiverCraft/tests/campaign_city_resources.py",
        "RiverCraft/blockbench_models/kraken.bbmodel",
    }
    missing = required - names
    if missing:
        raise RuntimeError(f"Missing source entries: {sorted(missing)}")
print(f"Packaged {len(files)} source files into {TARGET.name}")
