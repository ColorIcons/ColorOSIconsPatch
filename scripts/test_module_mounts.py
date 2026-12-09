import os
import shutil
import subprocess
import tempfile
import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
MODULE = ROOT / "app/src/main/assets/module"
FIXED_PATHS = ("/data/adb", "/my_product", "/my_stock", "/data/oplus")
SCRIPTS = ("post-fs-data.sh", "post-mount.sh", "mount-icons.sh", "uninstall.sh", "service.sh", "boot-completed.sh")


class ModuleMountsTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.mod = self.root / "module"
        self.mod.mkdir()
        for name in SCRIPTS:
            text = (MODULE / name).read_text(encoding="utf-8")
            for original in FIXED_PATHS:
                text = text.replace(original, str(self.root / original.lstrip("/")))
            (self.mod / name).write_text(text, encoding="utf-8")
        self.bin = self.root / "bin"
        self.bin.mkdir()
        self.log = self.root / "calls.log"
        self.log.write_text("", encoding="utf-8")
        self._fake("getprop", 'if [ "$1" = ro.build.version.release ]; then echo "${RELEASE:-15}"; else echo "${SDK:-35}"; fi')
        self._fake("readlink", 'echo "${METAMODULE_TARGET:-nomount}"')
        self._fake("awk", 'printf "awk %s\\n" "$*" >> "$CALL_LOG"; exit 1')
        self._fake("mount", 'printf "mount %s\\n" "$*" >> "$CALL_LOG"; exit 0')
        self._fake("umount", 'printf "umount %s\\n" "$*" >> "$CALL_LOG"; exit 0')
        self._fake("mountpoint", 'printf "mountpoint %s\\n" "$*" >> "$CALL_LOG"; exit 0')

    def _fake(self, name, body):
        path = self.bin / name
        path.write_text("#!/bin/sh\n" + body + "\n", encoding="utf-8")
        path.chmod(0o755)

    def run_script(self, name, sdk="35"):
        env = os.environ.copy()
        env.update(PATH=f"{self.bin}:{env['PATH']}", CALL_LOG=str(self.log), SDK=sdk, RELEASE=sdk)
        return subprocess.run(["sh", str(self.mod / name)], env=env, text=True,
                              stdout=subprocess.PIPE, stderr=subprocess.PIPE, check=False)

    def calls(self):
        return self.log.read_text(encoding="utf-8").splitlines()

    def add_source(self):
        source = self.root / "data/adb/ColorOSIconsPatch/uxicons"
        source.mkdir(parents=True)
        return source

    def add_targets(self, sdk):
        paths = (["my_product/media/theme/uxicons/hdpi", "data/oplus/uxicons"] if int(sdk) >= 36 else
                 [f"my_stock/media/theme/uxicons/{density}" for density in ("xhdpi", "xxhdpi", "xxxhdpi")])
        targets = [self.root / path for path in paths]
        for target in targets:
            target.mkdir(parents=True)
        return targets

    def test_sdk_35_and_36_select_expected_targets(self):
        self.add_source()
        for release, sdk in (("15", "35"), ("16", "36")):
            with self.subTest(release=release):
                self.log.write_text("")
                targets = self.add_targets(sdk)
                env = os.environ.copy()
                env.update(PATH=f"{self.bin}:{env['PATH']}", CALL_LOG=str(self.log), RELEASE=release)
                result = subprocess.run(["sh", str(self.mod / "mount-icons.sh")], env=env, text=True,
                                        stdout=subprocess.PIPE, stderr=subprocess.PIPE, check=False)
                self.assertEqual(result.returncode, 0, result.stderr)
                mounts = [line for line in self.calls() if line.startswith("mount ")]
                self.assertEqual(len(mounts), len(targets))
                self.assertEqual({line.split()[-1] for line in mounts}, {str(p) for p in targets})

    def test_missing_target_fails_without_mounting_that_target(self):
        self.add_source()
        targets = self.add_targets("36")
        targets[0].rmdir()
        result = self.run_script("mount-icons.sh", "36")
        self.assertNotEqual(result.returncode, 0)
        self.assertFalse(any(line.startswith("mount ") and line.endswith(str(targets[0])) for line in self.calls()))
        self.assertEqual(sum(line.startswith("mount ") for line in self.calls()), 1)

    def test_does_not_bind_source_to_itself(self):
        source = self.add_source()
        targets = self.add_targets("36")
        target = targets[0]
        target.rmdir()
        shutil.rmtree(source)
        target.symlink_to(source.parent / source.name)
        source.mkdir()
        # A symlink resolving to the same directory exercises the shell -ef identity check.
        result = self.run_script("mount-icons.sh", "36")
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertFalse(any(line.startswith("mount ") and line.endswith(str(target)) for line in self.calls()))

    def test_metamodule_defers_post_fs_to_post_mount(self):
        self.add_source()
        self.add_targets("36")
        metamodule = self.root / "data/adb/metamodule"
        metamodule.parent.mkdir(parents=True, exist_ok=True)
        metamodule.symlink_to(self.root)
        env = os.environ.copy()
        env.update(PATH=f"{self.bin}:{env['PATH']}", CALL_LOG=str(self.log), RELEASE="16", SDK="36", METAMODULE_TARGET="modules/meta-magic_mount-rs")
        self.assertEqual(subprocess.run(["sh", str(self.mod / "post-fs-data.sh")], env=env).returncode, 0)
        self.assertEqual(self.calls(), [])
        self.assertEqual(subprocess.run(["sh", str(self.mod / "post-mount.sh")], env=env).returncode, 0)
        self.assertEqual(sum(line.startswith("mount ") for line in self.calls()), 2)

    def test_nomount_runs_boot_completed_after_metamount(self):
        self.add_source()
        self.add_targets("35")
        metamodule = self.root / "data/adb/metamodule"
        metamodule.parent.mkdir(parents=True, exist_ok=True)
        metamodule.symlink_to(self.root / "data/adb/modules/nomount")
        env = os.environ.copy()
        env.update(PATH=f"{self.bin}:{env['PATH']}", CALL_LOG=str(self.log), RELEASE="15", SDK="35", METAMODULE_TARGET="modules/nomount")
        self.assertEqual(subprocess.run(["sh", str(self.mod / "post-fs-data.sh")], env=env).returncode, 0)
        self.assertEqual(self.calls(), [])
        self.assertEqual(subprocess.run(["sh", str(self.mod / "service.sh")], env=env).returncode, 0)
        self.assertEqual(self.calls(), [])
        self.assertEqual(subprocess.run(["sh", str(self.mod / "boot-completed.sh")], env=env).returncode, 0)
        self.assertEqual(sum(line.startswith("mount ") for line in self.calls()), 3)

    def test_no_metamodule_post_fs_runs_mount_and_post_mount_is_noop(self):
        self.add_source()
        self.add_targets("36")
        self.assertEqual(self.run_script("post-fs-data.sh", "36").returncode, 0)
        self.assertEqual(sum(line.startswith("mount ") for line in self.calls()), 2)
        self.assertEqual(self.run_script("post-mount.sh", "36").returncode, 0)
        self.assertEqual(sum(line.startswith("mount ") for line in self.calls()), 2)

    def test_uninstall_does_not_umount_unrelated_targets(self):
        source = self.add_source()
        targets = self.add_targets("36")
        # Symlink identity simulates a bind of our own source, without mounting anything.
        targets[0].rmdir()
        targets[0].symlink_to(source)
        result = self.run_script("uninstall.sh")
        self.assertEqual(result.returncode, 0, result.stderr)
        umounts = [line for line in self.calls() if line.startswith("umount ")]
        self.assertEqual(umounts, [])


if __name__ == "__main__":
    unittest.main()
