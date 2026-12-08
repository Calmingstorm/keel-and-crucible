"""Check sound subtitles against the translations shipped in a release jar."""

import json
import sys
import unittest
from zipfile import Path, ZipFile


class SoundSubtitleTest(unittest.TestCase):
    def test_bundled_translations(self):
        with ZipFile(self.jar_path) as jar:
            assets = Path(jar, "assets/gtceu/")
            sounds = json.loads((assets / "sounds.json").read_text(encoding="utf-8"))
            subtitles = {event["subtitle"] for event in sounds.values() if "subtitle" in event}
            self.assertTrue(subtitles, "No sound events declare subtitles")

            languages = sorted((p for p in (assets / "lang").iterdir() if p.name.endswith(".json")), key=lambda p: p.name)
            self.assertIn("en_us.json", [p.name for p in languages])
            for language in languages:
                with self.subTest(language=language.name[:-len(".json")]):
                    translations = json.loads(language.read_text(encoding="utf-8"))
                    missing = sorted(key for key in subtitles if not translations.get(key))
                    self.assertFalse(missing, "Missing subtitles: " + ", ".join(missing))


if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit("Usage: python3 tools/test-sound-subtitles.py <one release jar>")
    SoundSubtitleTest.jar_path = sys.argv.pop()
    unittest.main()
