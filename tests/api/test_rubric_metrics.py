"""仅验算统计公式，合成行不作为上线准确率证据。"""
from io import StringIO
from unittest import TestCase
from scripts.evaluate_rubric import evaluate, PREDICTIONS, LABELS


def report(predictions, labels):
    return evaluate(StringIO(','.join(PREDICTIONS) + '\n' + predictions),
                    StringIO(','.join(LABELS) + '\n' + labels))


class RubricMetricsTest(TestCase):
    def test_metrics_are_grouped_and_exact_at_threshold(self):
        rows = report('a,SHORT,10,6,54,60,5\nb,SHORT,10.00,5.5,54,60,5.5\nc,SHORT,5,0,55,60,',
                      'c,5,BLIND,NO\na,5,BLIND,NO\nb,7.5,ARBITRATED,NO')
        self.assertEqual(2, len(rows))
        self.assertEqual(1, rows[0]['false_fail'])
        self.assertIsNone(rows[0]['modification_rate'])
        self.assertEqual(dict(kind='SHORT', full_score=10, samples=2, mae=1.5, bias=-0.5,
                              false_pass=1, false_fail=1, signed=2, changed=1, modification_rate=0.5), rows[1])

    def test_unreliable_or_incomplete_samples_are_rejected(self):
        answer = 'a,SHORT,2,1,4,6,'
        label = 'a,2,BLIND,NO'
        for bad in ['a,2,BLIND,YES', 'a,1,SIGNED,NO', 'a,3,BLIND,NO', 'a,NaN,BLIND,NO',
                    'other,2,BLIND,NO', label + '\n' + label, '', 'a,2,BLIND,NO,extra']:
            with self.subTest(bad=bad), self.assertRaises(ValueError):
                report(answer, bad)
        for bad in [answer + '\n' + answer, answer + '2.005', answer + '3', 'a,SHORT,0,0,4,6,']:
            with self.subTest(bad=bad), self.assertRaises(ValueError):
                report(bad, label)
