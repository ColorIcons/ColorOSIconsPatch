import hashlib
import json
import tempfile
import unittest
import zipfile
from pathlib import Path
from unittest.mock import patch

import package_module


class PackageModuleTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.source = Path(self.temp.name) / "module"
        self.source.mkdir()
        for name in package_module.REQUIRED_FILES:
            content = "id=ColorOSIconsPatch\nversion=2.3.4\nversionCode=23\nmoduleApi=1\n" if name == "module.prop" else f"# {name}\n"
            (self.source / name).write_text(content, encoding="utf-8")
        self.output = Path(self.temp.name) / "out"

    def run_build(self, tag="v2.3.4"):
        with patch.object(package_module, "SOURCE", self.source):
            package_module.build(tag, self.output)

    def test_zip_hash_and_metadata(self):
        self.run_build()
        zip_path = self.output / "ColorOSIconsPatch-2.3.4.zip"
        with zipfile.ZipFile(zip_path) as archive:
            self.assertEqual(set(archive.namelist()), set(package_module.REQUIRED_FILES))
            for name in package_module.REQUIRED_FILES:
                self.assertEqual(archive.read(name), (self.source / name).read_bytes())
        digest = hashlib.sha256(zip_path.read_bytes()).hexdigest()
        self.assertEqual((self.output / f"{zip_path.name}.sha256").read_text(), f"{digest}  {zip_path.name}\n")
        metadata = json.loads((self.output / "module.json").read_text())
        self.assertEqual(metadata, {
            "version": "2.3.4", "versionCode": 23, "moduleApi": 1,
            "downloadUrl": "https://github.com/ColorIcons/ColorOSIconsPatch/releases/download/v2.3.4/ColorOSIconsPatch-2.3.4.zip",
            "sha256": digest,
        })

    def test_invalid_properties_are_rejected(self):
        for key, value in (("id", "wrong"), ("version", "bad"), ("versionCode", "0"), ("moduleApi", "2")):
            with self.subTest(key=key):
                prop = self.source / "module.prop"
                original = prop.read_text()
                prop.write_text(original.replace({"id": "ColorOSIconsPatch", "version": "2.3.4", "versionCode": "23", "moduleApi": "1"}[key], value, 1))
                with patch.object(package_module, "SOURCE", self.source), self.assertRaises(ValueError):
                    package_module.build("dev", self.output)
                prop.write_text(original)

    def test_missing_source_is_rejected(self):
        (self.source / "action.sh").unlink()
        with patch.object(package_module, "SOURCE", self.source), self.assertRaises(ValueError):
            package_module.build("dev", self.output)


if __name__ == "__main__":
    unittest.main()
