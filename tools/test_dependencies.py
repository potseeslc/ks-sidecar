import hashlib
import io
import tempfile
import unittest
import urllib.error
from pathlib import Path
from unittest.mock import patch
import plugin_dependencies as deps

class DependenciesTest(unittest.TestCase):
    def test_retry_bounded(self):
        error = urllib.error.HTTPError('https://example.invalid',429,'limited',{'Retry-After':'999'},io.BytesIO())
        with patch.object(deps.urllib.request,'urlopen',side_effect=error) as fetch, patch.object(deps.time,'sleep') as sleep:
            with self.assertRaises(urllib.error.HTTPError): deps.download('test.jar')
            self.assertEqual(fetch.call_count,3)
            self.assertEqual(sleep.call_args_list, [((30,),), ((30,),)])
    def test_permanent_error_not_retried(self):
        error = urllib.error.HTTPError('https://example.invalid',404,'missing',{},io.BytesIO())
        with patch.object(deps.urllib.request,'urlopen',side_effect=error) as fetch, patch.object(deps.time,'sleep') as sleep:
            with self.assertRaises(urllib.error.HTTPError): deps.download('test.jar')
            self.assertEqual(fetch.call_count,1);sleep.assert_not_called()
    def test_cached_checksum_verified(self):
        with tempfile.TemporaryDirectory() as tmp:
            path=Path(tmp);(path/'test.jar').write_bytes(b'corrupt')
            with patch.object(deps,'DEPENDENCIES',(('test.jar',hashlib.sha256(b'correct').hexdigest()),)), patch.object(deps,'download') as fetch:
                with self.assertRaises(ValueError):deps.dependencies(path)
                fetch.assert_not_called()
    def test_valid_cache_no_network(self):
        with tempfile.TemporaryDirectory() as tmp:
            path=Path(tmp);(path/'test.jar').write_bytes(b'correct')
            with patch.object(deps,'DEPENDENCIES',(('test.jar',hashlib.sha256(b'correct').hexdigest()),)), patch.object(deps,'download') as fetch:
                self.assertEqual(deps.dependencies(path),[path/'test.jar']);fetch.assert_not_called()
