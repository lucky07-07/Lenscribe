"""Protocol-only fixtures. No device, physical sound or inference."""
from contextlib import redirect_stdout
from io import StringIO
import json
from pathlib import Path
from tempfile import TemporaryDirectory
from types import SimpleNamespace
import unittest
from unittest.mock import Mock, patch

from evaluation.acoustic import play, report


class Protocol(unittest.TestCase):
    def simulate(self, events):
        def command(argv, **kwargs):
            def answer(text):
                return SimpleNamespace(stdout=text.encode(), returncode=0)
            if argv[3] == 'logcat':
                return answer('\n'.join(f'{sec}.510 111 111 I RecallTrial: {msg}' for sec, msg in events))
            return answer({'pidof': '111', 'am': 'Status: ok', 'date': '100', 'cmd': 'idle'}[argv[4]])

        args = SimpleNamespace(adb='stub', device='stub', phase3=False, sha='abc')
        self.stream = Mock()
        self.stream.return_value.write.return_value = False
        with TemporaryDirectory() as tmp, patch.object(play, 'DATA', Path(tmp)), \
                patch.object(play.subprocess, 'run', side_effect=command), redirect_stdout(StringIO()):
            play.run(args, {}, bytes(24001), self.stream)
            return json.loads(next(Path(tmp).glob('*.json')).read_text())

    def test_discard_prior_consent(self):
        with self.assertRaisesRegex(RuntimeError, 'MIC_PERMISSION_NEEDED'):
            self.simulate([(98,'READY_AUTOMATIC'), (99,'ARMED'), (101,'READY_AUTOMATIC'),
                           (102,'MIC_PERMISSION_NEEDED')])
        self.stream.assert_not_called()

    def test_reject_text(self):
        with self.assertRaisesRegex(ValueError, 'Rejected nonnumeric'):
            self.simulate([(101,'READY_AUTOMATIC'), (102,'ARMED'), (103,'CAPTURING'),
                           (105,'METRICS {"text":"discard"}')])
        self.stream.return_value.close.assert_called_once()

    def test_single_playback(self):
        data = self.simulate([(101,'READY_AUTOMATIC'), (102,'ARMED'), (102,'ARMED'),
                              (103,'CAPTURING'), (104,'METRICS {"mode":0}')])
        self.assertEqual(data['playback_underflow'], 0)
        self.stream.assert_called_once()
        self.assertEqual(self.stream.return_value.write.call_count, 3)

    def test_reporting(self):
        self.assertEqual(report.ratio(2,0), 'unavailable')
        self.assertEqual(report.ratio(3,2), '3/2 (150.0%)')
        self.assertEqual(report.mean(0,0), 'unavailable')
        with self.assertRaisesRegex(ValueError, 'frame'):
            report.render(dict(matched_ms=100, miss_ms=20, confused_ms=0, ref_ms=100))
