import unittest

from propose_sarm_events import proposals


class SarmProposalTest(unittest.TestCase):
    def test_draft_only_produces_unverified_candidates(self):
        rows = [{"session_id": "s", "timestamp": i * 100, "posture": "QIYAM",
                 "label_source": "review_draft"} for i in range(130)]
        rows += [{"session_id": "s", "timestamp": 13000 + i * 100, "posture": "RUKU",
                  "label_source": "model_prediction"} for i in range(20)]
        result = proposals(rows, "test.jsonl")
        self.assertEqual([row["label"] for row in result["events"]], ["ST"])
        self.assertFalse(result["events"][0]["human_verified"])
        self.assertFalse(result["source_labels_verified"])

    def test_reviewed_postures_do_not_verify_event_boundaries(self):
        rows = [{"session_id": "s", "timestamp": i * 100, "posture": "RUKU",
                 "label_source": "human_reviewed", "human_reviewed": True} for i in range(130)]
        result = proposals(rows, "reviewed.jsonl")
        self.assertEqual(["STB"], [event["label"] for event in result["events"]])
        self.assertFalse(result["events"][0]["human_verified"])

    def test_disordered_timestamps_are_rejected(self):
        with self.assertRaises(ValueError):
            proposals([{"session_id": "s", "timestamp": 20}, {"session_id": "s", "timestamp": 10}], "x")


if __name__ == "__main__":
    unittest.main()
