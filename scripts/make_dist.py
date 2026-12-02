#!/usr/bin/env python3
"""Packs everything the lab machines need into dist/stage3-lab.zip (about 150 MB).

    mvn clean package -DskipTests
    python scripts/make_dist.py

The zip holds the four executable jars at the same paths as in the repository, the deployment
configurations, the workload (with the downloaded corpus, so the lab needs no Internet access),
the scripts and the documentation. Unzip it on each lab machine's LOCAL disk and run the commands
of docs/GUIA_LABORATORIO.md from the unzipped folder.
"""
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
JARS = ["coordinator/target/coordinator.jar", "gateway/target/gateway.jar", "worker/target/worker.jar", "tools/target/tools.jar"]
FOLDERS = ["deploy", "workload", "scripts", "docs"]
FILES = ["README.md"]


def main():
    missing = [jar for jar in JARS if not (ROOT / jar).exists()]
    if missing:
        sys.exit(f"Build first (mvn clean package -DskipTests); missing: {missing}")
    if not any((ROOT / "workload" / "corpus").glob("*.txt")):
        print("Warning: workload/corpus is empty; run 'java -jar tools/target/tools.jar fetch-corpus' to include the corpus")
    out = ROOT / "dist" / "stage3-lab.zip"
    out.parent.mkdir(exist_ok=True)
    with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as archive:
        for jar in JARS:
            archive.write(ROOT / jar, f"stage3/{jar}")
        for folder in FOLDERS:
            for path in (ROOT / folder).rglob("*"):
                if path.is_file() and "__pycache__" not in path.parts:
                    archive.write(path, f"stage3/{path.relative_to(ROOT).as_posix()}")
        for file in FILES:
            archive.write(ROOT / file, f"stage3/{file}")
    print(f"{out} ({out.stat().st_size / 1e6:.0f} MB)")


if __name__ == "__main__":
    main()
