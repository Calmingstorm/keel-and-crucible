import hashlib
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

import pinned_inputs


class PinnedInputTests(unittest.TestCase):
    def test_verify_without_file_digest_and_reject_tampering(self):
        payload = bytes(range(256)) * 5000
        expected = hashlib.sha256(payload).hexdigest()
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / 'artifact.jar'
            path.write_bytes(payload)
            with patch.dict(pinned_inputs.PINS, {'fixture': {'sha256': expected}}):
                with patch.object(hashlib, 'file_digest', None, create=True):
                    self.assertEqual(pinned_inputs.verify('fixture', path), expected)
                    path.write_bytes(payload + b'changed')
                    with self.assertRaisesRegex(ValueError, 'unapproved fixture SHA-256'):
                        pinned_inputs.verify('fixture', path)
