"""Trim free-exercise-db (The Unlicense) into the small asset Tandem ships.

Usage:
    python tools/trim_exercises.py path/to/exercises.json app/src/main/assets/exercises.json

Source: https://github.com/yuhonas/free-exercise-db (dist/exercises.json)

What it keeps:
- Bodyweight moves only ("body only" equipment).
- No heavy-lift categories (powerlifting, olympic weightlifting, strongman).
- No plyometrics or jumping names: jumping moves get a review by hand first.
- No entries with a blank force or mechanic: those need a manual check first.

What it drops: the photos (unknown origin) and the image paths.
"""

import json
import sys

HEAVY = {"powerlifting", "olympic weightlifting", "strongman", "plyometrics"}
JUMPY_WORDS = ("jump", "hop", "bound", "burpee", "sprint", "skip", "leap", "plyo", "box ")


def keep(ex: dict) -> bool:
    if ex.get("equipment") != "body only":
        return False
    if ex.get("category") in HEAVY:
        return False
    if not ex.get("force") or not ex.get("mechanic"):
        return False
    name = ex.get("name", "").lower()
    return not any(word in name for word in JUMPY_WORDS)


def trim(ex: dict) -> dict:
    return {
        "id": ex["id"],
        "name": ex["name"],
        "level": ex["level"],
        "category": ex["category"],
        "force": ex["force"],
        "mechanic": ex["mechanic"],
        "primaryMuscles": ex.get("primaryMuscles", []),
        "instructions": ex.get("instructions", []),
    }


def main() -> None:
    src, dst = sys.argv[1], sys.argv[2]
    with open(src, encoding="utf-8") as f:
        data = json.load(f)
    kept = sorted((trim(e) for e in data if keep(e)), key=lambda e: e["name"].lower())
    with open(dst, "w", encoding="utf-8") as f:
        json.dump(kept, f, ensure_ascii=False, separators=(",", ":"))
    print(f"kept {len(kept)} of {len(data)}")


if __name__ == "__main__":
    main()
