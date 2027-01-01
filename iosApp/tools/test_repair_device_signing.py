"""Exercise local config repair with command fixtures; actual signing needs Xcode."""
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import unittest


class DeviceSigningRepairTests(unittest.TestCase):
    def setUp(self):
        self.directory = tempfile.TemporaryDirectory()
        self.addCleanup(self.directory.cleanup)
        self.root = Path(self.directory.name)
        (self.root / 'tools').mkdir()
        (self.root / 'Config').mkdir()
        (self.root / 'iosApp.xcodeproj').mkdir()
        self.script = self.root / 'tools/repair-device-signing.sh'
        shutil.copyfile(Path(__file__).with_name(self.script.name), self.script)
        check = Path(__file__).with_name('check-embedded-signing.sh')
        shutil.copyfile(check, self.script.with_name(check.name))
        self.local = self.root / 'Config/Local.xcconfig'
        self.local.write_text('PRAYER_PUSH_BACKEND_URL = preserved-value\n')
        binaries = self.root / 'bin'
        binaries.mkdir()
        self.environment = dict(os.environ, PATH=str(binaries) + os.pathsep + os.environ['PATH'])
        self.command(binaries, 'xcodebuild', """
import json, os, pathlib, sys
if 'build' in sys.argv:
    assert sys.argv[sys.argv.index('-destination') + 1] == 'generic/platform=iOS'
    assert sys.argv[sys.argv.index('-configuration') + 1] == 'Debug'
    assert sys.argv[sys.argv.index('-scheme') + 1] == 'iosApp'
    data = pathlib.Path(sys.argv[sys.argv.index('-derivedDataPath') + 1])
    app = data / 'Build/Products/Debug-iphoneos/iosApp.app'
    for child in ['PlugIns/PrayerLiveActivityExtension.appex', 'PlugIns/PrayerWidgetExtension.appex',
                  'Frameworks/llama.framework']:
        if os.environ.get('DEENLY_SKIP_CHILD') != child:
            (app / child).mkdir(parents=True)
    sys.exit(1 if os.environ.get('DEENLY_TEST_BUILD_FAIL') else 0)
if '-alltargets' not in sys.argv and os.environ.get('DEENLY_TEST_BUILD_SETTINGS_FAIL'):
    print('private-build-setting-marker', file=sys.stderr)
    sys.exit(1)
if '-alltargets' not in sys.argv:
    rows = [
        {'target': 'PrayerWidgetExtension', 'buildSettings': {'DEVELOPMENT_TEAM': 'OTHERTEAM1'}},
        {'target': 'iosApp', 'buildSettings': {'DEVELOPMENT_TEAM': 'A1B2C3D4E5'}}
    ]
else:
    rows = [{'target': name, 'buildSettings': {
        'DEVELOPMENT_TEAM': os.environ.get('DEENLY_TEST_EXPECTED_TEAM', 'A1B2C3D4E5'),
        'CODE_SIGN_IDENTITY': 'Apple Development', 'CODE_SIGN_STYLE': 'Automatic',
        'CODE_SIGNING_ALLOWED': 'YES', 'CODE_SIGNING_REQUIRED': 'YES'
    }} for name in ['iosApp', 'PrayerLiveActivityExtension', 'PrayerWidgetExtension']]
    if os.environ.get('DEENLY_TEST_ADHOC'):
        rows[-1]['buildSettings']['CODE_SIGN_IDENTITY'] = '-'
    if os.environ.get('DEENLY_TEST_WRONG_TEAM'):
        rows[-1]['buildSettings']['DEVELOPMENT_TEAM'] = 'OTHERTEAM1'
    if os.environ.get('DEENLY_TEST_IDENTITY'):
        for row in rows:
            row['buildSettings']['EXPANDED_CODE_SIGN_IDENTITY'] = 'A' * 40
        rows[-1]['buildSettings']['EXPANDED_CODE_SIGN_IDENTITY'] = os.environ['DEENLY_TEST_IDENTITY']
    if os.environ.get('DEENLY_TEST_DIFFERENT_NAMES'):
        rows[0]['buildSettings']['CODE_SIGN_IDENTITY'] = 'Apple Development: First'
        rows[1]['buildSettings']['CODE_SIGN_IDENTITY'] = 'Apple Development: Second'
    if os.environ.get('DEENLY_TEST_MISSING_EXTENSION'):
        rows.pop()
print(json.dumps(rows))
""")
        self.command(binaries, 'codesign', """
import os, pathlib, sys
assert sys.argv[1] == '-d'
prefix = sys.argv[2].split('=', 1)[1]
name = pathlib.Path(sys.argv[-1]).name
if name == os.environ.get('DEENLY_UNSIGNED'):
    sys.exit(1)
pathlib.Path(prefix + '0').write_bytes(b'other' if name == os.environ.get('DEENLY_MISMATCH') else b'app')
""")
        self.command(binaries, 'xcodegen', """
import json, os, pathlib, sys
pathlib.Path('generation.json').write_text(json.dumps(sys.argv[1:]))
sys.exit(1 if os.environ.get('DEENLY_TEST_GENERATION_FAIL') else 0)
""")

    def command(self, directory, name, body):
        path = directory / name
        path.write_text('#!' + sys.executable + '\n' + body)
        path.chmod(0o755)

    def run_repair(self, *arguments):
        return subprocess.run(['bash', str(self.script), *arguments], env=self.environment,
                              capture_output=True, text=True)

    def test_reuses_parent_team_and_overrides_adhoc_debug_settings(self):
        self.local.write_text('CODE_SIGN_IDENTITY = -\nCODE_SIGNING_ALLOWED = NO\n')
        result = self.run_repair()
        self.assertEqual(0, result.returncode, result.stderr)
        text = self.local.read_text()
        self.assertIn('DEVELOPMENT_TEAM[config=Debug][sdk=iphoneos*] = A1B2C3D4E5', text)
        self.assertNotIn('OTHERTEAM1', text)
        self.assertIn('resolved Debug signing settings verified', result.stdout)
        self.assertIn('CODE_SIGN_IDENTITY[config=Debug][sdk=iphoneos*] = Apple Development', text)
        self.assertIn('CODE_SIGNING_ALLOWED[config=Debug][sdk=iphoneos*] = YES', text)
        self.assertEqual(['generate', '--spec', 'project.yml'],
                         json.loads((self.root / 'generation.json').read_text()))

    def test_preserves_local_settings_and_is_idempotent(self):
        original = ('PRAYER_PUSH_BACKEND_URL = preserved-value\n'
                    'PROVISIONING_PROFILE_SPECIFIER[config=Release] = Production profile\n')
        self.local.write_text(original)
        self.assertEqual(0, self.run_repair().returncode)
        first = self.local.read_text()
        self.assertIn(original, first)
        self.assertEqual(0, self.run_repair().returncode)
        self.assertEqual(first, self.local.read_text())

    def test_explicit_team_works_without_an_existing_project(self):
        (self.root / 'iosApp.xcodeproj').rmdir()
        self.environment['DEENLY_TEST_BUILD_SETTINGS_FAIL'] = '1'
        self.environment['DEENLY_TEST_EXPECTED_TEAM'] = 'Z9Y8X7W6V5'
        result = self.run_repair('Z9Y8X7W6V5')
        self.assertEqual(0, result.returncode, result.stderr)
        self.assertIn('= Z9Y8X7W6V5', self.local.read_text())

    def test_invalid_team_changes_nothing(self):
        before = self.local.read_bytes()
        result = self.run_repair('not-a-team')
        self.assertNotEqual(0, result.returncode)
        self.assertEqual(before, self.local.read_bytes())
        self.assertFalse((self.root / 'generation.json').exists())

    def test_build_settings_failure_changes_nothing_and_withholds_raw_output(self):
        before = self.local.read_bytes()
        self.environment['DEENLY_TEST_BUILD_SETTINGS_FAIL'] = '1'
        result = self.run_repair()
        self.assertNotEqual(0, result.returncode)
        self.assertEqual(before, self.local.read_bytes())
        self.assertNotIn('private-build-setting-marker', result.stdout + result.stderr)
        self.assertFalse((self.root / 'generation.json').exists())

    def test_incomplete_local_block_is_preserved_for_manual_repair(self):
        self.local.write_text('// BEGIN DEENLY DEBUG DEVICE SIGNING\n')
        before = self.local.read_bytes()
        self.assertNotEqual(0, self.run_repair().returncode)
        self.assertEqual(before, self.local.read_bytes())

    def test_generation_failure_does_not_claim_success(self):
        self.environment['DEENLY_TEST_GENERATION_FAIL'] = '1'
        result = self.run_repair()
        self.assertNotEqual(0, result.returncode)
        self.assertNotIn('Project regenerated.', result.stdout)

    def test_adhoc_extension_fails_resolved_settings_check(self):
        self.environment['DEENLY_TEST_ADHOC'] = '1'
        result = self.run_repair()
        self.assertNotEqual(0, result.returncode)
        self.assertIn('FAIL: PrayerWidgetExtension: identity=ad hoc', result.stdout)
        self.assertNotIn('signing settings verified', result.stdout)

    def test_extension_team_mismatch_fails_resolved_settings_check(self):
        self.environment['DEENLY_TEST_WRONG_TEAM'] = '1'
        result = self.run_repair()
        self.assertNotEqual(0, result.returncode)
        self.assertIn('team matches=False', result.stdout)
        self.assertNotIn('signing settings verified', result.stdout)

    def test_missing_extension_is_not_treated_as_success(self):
        self.environment['DEENLY_TEST_MISSING_EXTENSION'] = '1'
        result = self.run_repair()
        self.assertNotEqual(0, result.returncode)
        self.assertIn('FAIL: PrayerWidgetExtension: missing', result.stdout)


    def test_same_team_but_different_certificates_fail(self):
        self.environment['DEENLY_TEST_IDENTITY'] = 'B' * 40
        result = self.run_repair()
        self.assertNotEqual(0, result.returncode)
        self.assertIn('FAIL: PrayerWidgetExtension', result.stdout)
        self.assertIn('certificate=mismatch', result.stdout)
        self.assertNotIn('B' * 40, result.stdout)

    def test_matching_certificate_accepts_case_differences(self):
        self.environment['DEENLY_TEST_IDENTITY'] = 'a' * 40
        result = self.run_repair()
        self.assertEqual(0, result.returncode, result.stderr)
        self.assertEqual(3, result.stdout.count('certificate=match'))

    def test_expanded_adhoc_identity_fails_even_with_generic_label(self):
        self.environment['DEENLY_TEST_IDENTITY'] = '-'
        result = self.run_repair()
        self.assertNotEqual(0, result.returncode)
        self.assertIn('certificate=ad hoc', result.stdout)

    def test_different_explicit_development_names_fail_without_hashes(self):
        self.environment['DEENLY_TEST_DIFFERENT_NAMES'] = '1'
        result = self.run_repair()
        self.assertNotEqual(0, result.returncode)
        self.assertIn('FAIL: PrayerLiveActivityExtension', result.stdout)
        self.assertNotIn('Second', result.stdout)

    def test_fresh_device_build_compares_embedded_certificates(self):
        result = self.run_repair('--verify-build')
        self.assertEqual(0, result.returncode, result.stderr)
        self.assertIn('certificate=unresolved', result.stdout)
        self.assertIn('use the parent certificate', result.stdout)

    def test_device_build_rejects_different_framework_and_unsigned_extension(self):
        self.environment['DEENLY_UNSIGNED'] = 'PrayerWidgetExtension.appex'
        self.environment['DEENLY_MISMATCH'] = 'llama.framework'
        result = self.run_repair('--verify-build')
        self.assertNotEqual(0, result.returncode)
        self.assertIn('llama.framework (different certificate)', result.stdout)
        self.assertIn('PrayerWidgetExtension.appex (unsigned', result.stdout)

    def test_incomplete_device_build_fails(self):
        self.environment['DEENLY_SKIP_CHILD'] = 'PlugIns/PrayerLiveActivityExtension.appex'
        result = self.run_repair('--verify-build')
        self.assertNotEqual(0, result.returncode)
        self.assertIn('Missing embedded extension', result.stderr)

    def test_xcode_failure_stops_before_certificate_check(self):
        self.environment['DEENLY_TEST_BUILD_FAIL'] = '1'
        result = self.run_repair('--verify-build')
        self.assertNotEqual(0, result.returncode)
        self.assertNotIn('use the parent certificate', result.stdout)


if __name__ == '__main__':
    unittest.main()
