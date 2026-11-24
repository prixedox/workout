"""Builds app/src/main/assets/exercises.json from free-exercise-db (The Unlicense, public domain).

Usage: python3 tools/build-exercise-library.py
Images are not bundled; the app downloads them from the same pinned commit on first view.
"""
import json
import urllib.request

COMMIT = "f00c92c7dcf1216a928a52c3706c7ce8e2f71ed5"
SOURCE = f"https://raw.githubusercontent.com/yuhonas/free-exercise-db/{COMMIT}/dist/exercises.json"

with urllib.request.urlopen(SOURCE) as response:
    exercises = json.load(response)

library = [
    {
        "id": e["id"],
        "name": e["name"],
        "muscles": e["primaryMuscles"],
        "equipment": e["equipment"] or "other",
        "steps": e["instructions"],
        "images": e["images"],
    }
    for e in exercises
]
library.sort(key=lambda e: e["name"].lower())
assert len({e["id"] for e in library}) == len(library), "duplicate exercise ids"

with open("app/src/main/assets/exercises.json", "w") as out:
    json.dump({"commit": COMMIT, "exercises": library}, out, ensure_ascii=False, separators=(",", ":"))
print(f"{len(library)} exercises")
