"""Regression checks for the exact JNI-bridge allowance."""
import io
import unittest
import zipfile

from native_dependencies import audit_discord_bridge

BRIDGE = b'Lorg/levimc/launcher/core/discord/DiscordPresenceNative;'
PRESENCE = b'Lorg/levimc/launcher/core/discord/DiscordPresence;'
SDK = b'Lcom/discord/socialsdk/Client;'


class DiscordBridgeAuditTests(unittest.TestCase):
    def check(self, *dex):
        stream = io.BytesIO()
        with zipfile.ZipFile(stream, 'w') as apk:
            for i, data in enumerate(dex, 1):
                apk.writestr('classes.dex' if i == 1 else f'classes{i}.dex', data)
        with zipfile.ZipFile(stream) as apk:
            audit_discord_bridge(apk)

    def test_bridge_only(self):
        self.check(b'dex\0' + BRIDGE)

    def test_missing_bridge(self):
        with self.assertRaisesRegex(ValueError, 'Missing Discord JNI'):
            self.check(b'dex\0')

    def test_presence_still_forbidden(self):
        with self.assertRaisesRegex(ValueError, 'Unexpected Discord Java'):
            self.check(BRIDGE + b'\0' + PRESENCE)

    def test_sdk_still_forbidden_in_other_dex(self):
        with self.assertRaisesRegex(ValueError, 'Unexpected Discord Java'):
            self.check(BRIDGE, SDK)

    def test_other_discord_class_still_forbidden(self):
        with self.assertRaisesRegex(ValueError, 'Unexpected Discord Java'):
            self.check(BRIDGE, b'Lorg/levimc/launcher/core/discord/Other;')


if __name__ == '__main__':
    unittest.main()
