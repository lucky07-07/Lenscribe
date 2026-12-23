import unittest
from evaluation.score import score

class Metrics(unittest.TestCase):
    def test_insertions(self):
        self.assertEqual(score(dict(word_ref=4,word_sub=2,word_del=1,word_ins=2))['word_error_rate'],1.25)
    def test_no_positives(self):
        self.assertIsNone(score(dict(action_tp=0,action_fp=0,action_fn=3))['action_precision'])
    def test_false_positive(self):
        self.assertEqual(score(dict(decision_tp=2,decision_fp=2,decision_fn=0)),dict(decision_precision=.5,decision_recall=1))
    def test_bad_count(self):
        with self.assertRaises(ValueError):score(dict(owner_correct=9,owner_total=7))
    def test_der(self):
        self.assertEqual(score(dict(speech_ms=4000,miss_ms=1000,false_alarm_ms=100,confusion_ms=300))['der'],.35)
