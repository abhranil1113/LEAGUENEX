import unittest
from ml.predict_and_evaluate import build_chronological_features, evaluate_models_chronologically


class TestPredictAndEvaluate(unittest.TestCase):
    def test_chronological_pre_match_features_and_draw_class(self):
        rows = []
        # 24 synthetic historical matches covering HOME_WIN (2), DRAW (1), AWAY_WIN (0)
        for i in range(24):
            if i % 3 == 0:
                h, a = 2, 0
            elif i % 3 == 1:
                h, a = 1, 1
            else:
                h, a = 0, 2
            rows.append((f"m{i}", "team-a", "team-b", h, a, f"2026-01-{i + 1:02d}T10:00:00Z"))

        X, y = build_chronological_features(rows)
        self.assertEqual(len(X), 24)
        self.assertEqual(set(y.tolist()), {0, 1, 2})
        # First match must have zero played games (strictly pre-match, no target leakage)
        self.assertEqual(X[0][6], 0.0)
        self.assertEqual(X[0][7], 0.0)
        # Second match has 1 played game each
        self.assertEqual(X[1][6], 1.0)
        self.assertEqual(X[1][7], 1.0)

        results, champion = evaluate_models_chronologically(X, y)
        self.assertIn(champion, {"XGBOOST", "RANDOM_FOREST"})
        self.assertEqual(len(results[champion]["cm"]), 3)

    def test_logistic_baseline_and_calibration_metrics(self):
        from ml.predict_and_evaluate import train_and_select_champion
        rows = []
        for i in range(30):
            if i % 3 == 0:
                h, a = 2, 0
            elif i % 3 == 1:
                h, a = 1, 1
            else:
                h, a = 0, 2
            rows.append((f"m{i}", "team-a", "team-b", h, a, f"2026-01-{i + 1:02d}T10:00:00Z"))
        X, y = build_chronological_features(rows)
        summary = train_and_select_champion(X, y, artifact_dir="ml/artifacts_test")
        self.assertIn(summary["champion"], {"LOGISTIC_REGRESSION", "RANDOM_FOREST", "XGBOOST"})
        self.assertIn("log_loss", summary["metrics"][summary["champion"]])
        self.assertIn("brier_score", summary["metrics"][summary["champion"]])


if __name__ == "__main__":
    unittest.main()
