import io
import unittest
import zipfile
from native_dependencies import audit_discord_bridge

BRIDGE = b'Lorg/levimc/launcher/core/discord/DiscordPresenceNative;'
FACADE = b'Lorg/levimc/launcher/core/discord/DiscordPresence;'

class AuditTests(unittest.TestCase):
    def audit(self, *dex):
        stream = io.BytesIO()
        with zipfile.ZipFile(stream, 'w') as apk:
            for i, data in enumerate(dex, 1):
                apk.writestr('classes.dex' if i == 1 else f'classes{i}.dex', data)
        with zipfile.ZipFile(stream) as apk:
            audit_discord_bridge(apk)

    def test_inert_classes_allowed(self):
        self.audit(BRIDGE, FACADE)

    def test_missing_bridge_rejected(self):
        with self.assertRaises(ValueError):
            self.audit(FACADE)

    def test_other_discord_class_rejected(self):
        with self.assertRaises(ValueError):
            self.audit(BRIDGE + FACADE + b'Lorg/levimc/launcher/core/discord/Engine;')

    def test_sdk_rejected(self):
        with self.assertRaises(ValueError):
            self.audit(BRIDGE + FACADE, b'Lcom/discord/socialsdk/Client;')

    def test_firebase_rejected(self):
        with self.assertRaises(ValueError):
            self.audit(BRIDGE + FACADE, b'Lcom/google/firebase/FirebaseApp;')

    def test_encoders_allowed(self):
        self.audit(BRIDGE + FACADE, b'Lcom/google/firebase/encoders/DataEncoder;')

if __name__ == '__main__':
    unittest.main()
