import unittest
from resumo import summary
class SummaryTest(unittest.TestCase):
    def test_keep_one_per_source_and_record(self):
        def row(ref, source):
            return dict(ref=ref, source=source, id="sample")
        def scan(*refs):
            return dict(mode="manual",result="ok",versionRefs=refs)
        counts, groups = summary(dict(schema=1,versions=[row(1,"A"),row(2,"A"),row(3,"B")],
                                      attempts=[scan(1),scan(1),scan(2,3)]))
        self.assertEqual(counts["manual","ok"],3)
        self.assertEqual(len(groups),2)
        self.assertEqual(groups["A"]["sample"]["ref"],2)
    def test_no_entries(self):
        counts, groups = summary(dict(schema=1,versions=[],attempts=[]))
        self.assertFalse(groups)
        self.assertFalse(counts)
