"""
LEAGUENEX ML Pipeline (Leak-Free, Chronological Evaluation):
Uses ONLY pre-match historical team rolling statistics to train/evaluate XGBoost & RandomForest
for supervised match outcome prediction, and KMeans for unsupervised player clustering.
Never fabricates synthetic data when real historical matches are insufficient.
"""
import json
import os
import uuid
import matplotlib.pyplot as plt
import seaborn as sns
import numpy as np
import psycopg2
from sklearn.cluster import KMeans
from sklearn.ensemble import RandomForestClassifier
from sklearn.metrics import accuracy_score, confusion_matrix, f1_score, precision_score, recall_score
from xgboost import XGBClassifier


def build_chronological_features(rows):
    """Build strictly pre-match rolling features with 3-class target: 0=AWAY_WIN, 1=DRAW, 2=HOME_WIN."""
    team_stats = {}
    X_list, y_list = [], []
    for _match_id, home_id, away_id, h_score, a_score, _ in rows:
        hs = team_stats.get(home_id, {"played": 0, "wins": 0, "draws": 0, "gd": 0})
        aws = team_stats.get(away_id, {"played": 0, "wins": 0, "draws": 0, "gd": 0})

        h_wr = hs["wins"] / hs["played"] if hs["played"] > 0 else 0.33
        a_wr = aws["wins"] / aws["played"] if aws["played"] > 0 else 0.33
        h_dr = hs["draws"] / hs["played"] if hs["played"] > 0 else 0.33
        a_dr = aws["draws"] / aws["played"] if aws["played"] > 0 else 0.33
        h_avg_gd = hs["gd"] / hs["played"] if hs["played"] > 0 else 0.0
        a_avg_gd = aws["gd"] / aws["played"] if aws["played"] > 0 else 0.0

        # Strictly pre-match features
        X_list.append([h_wr, a_wr, h_dr, a_dr, h_avg_gd, a_avg_gd, hs["played"], aws["played"]])
        if h_score > a_score:
            y_list.append(2)  # HOME_WIN
        elif h_score == a_score:
            y_list.append(1)  # DRAW
        else:
            y_list.append(0)  # AWAY_WIN

        # Update rolling stats AFTER recording pre-match features (no target leakage)
        hs["played"] += 1
        aws["played"] += 1
        hs["gd"] += (h_score - a_score)
        aws["gd"] += (a_score - h_score)
        if h_score > a_score:
            hs["wins"] += 1
        elif a_score > h_score:
            aws["wins"] += 1
        else:
            hs["draws"] += 1
            aws["draws"] += 1
        team_stats[home_id] = hs
        team_stats[away_id] = aws

    return np.array(X_list, dtype=float), np.array(y_list, dtype=int)


def evaluate_models_chronologically(X, y):
    split_idx = int(len(X) * 0.75)
    X_train, X_test = X[:split_idx], X[split_idx:]
    y_train, y_test = y[:split_idx], y[split_idx:]

    models = {
        "XGBOOST": XGBClassifier(n_estimators=100, max_depth=4, learning_rate=0.08, eval_metric="mlogloss", random_state=42),
        "RANDOM_FOREST": RandomForestClassifier(n_estimators=150, max_depth=6, random_state=42),
    }

    results = {}
    for name, model in models.items():
        model.fit(X_train, y_train)
        preds = model.predict(X_test)
        results[name] = {
            "precision": float(precision_score(y_test, preds, average="weighted", zero_division=0)),
            "recall": float(recall_score(y_test, preds, average="weighted", zero_division=0)),
            "f1": float(f1_score(y_test, preds, average="weighted", zero_division=0)),
            "accuracy": float(accuracy_score(y_test, preds)),
            "cm": confusion_matrix(y_test, preds, labels=[0, 1, 2]).tolist(),
        }
    champion = "XGBOOST" if results["XGBOOST"]["f1"] >= results["RANDOM_FOREST"]["f1"] else "RANDOM_FOREST"
    return results, champion


def run_pipeline():
    db_url = os.environ["DATABASE_URL"]
    conn = psycopg2.connect(db_url)
    cur = conn.cursor()

    # Chronological ordering of verified completed matches (pre-match features computed strictly from prior matches)
    cur.execute(
        """
        SELECT m.id, m.home_team_id, m.away_team_id, mr.home_score, mr.away_score, m.created_at
        FROM matches m
        JOIN match_results mr ON mr.match_id = m.id
        WHERE mr.verified = true AND mr.home_score IS NOT NULL AND mr.away_score IS NOT NULL
        ORDER BY m.created_at ASC
        """
    )
    rows = cur.fetchall()
    if len(rows) < 20:
        print(f"INSUFFICIENT_HISTORICAL_DATA: found {len(rows)} verified matches (minimum 20 required). Skipping training.")
        cur.close()
        conn.close()
        return

    X, y = build_chronological_features(rows)
    results, champion = evaluate_models_chronologically(X, y)

    os.makedirs("backend/uploads/ml-charts", exist_ok=True)

    fig, axes = plt.subplots(1, 2, figsize=(12, 5))
    sns.barplot(
        x=["XGBOOST", "RANDOM_FOREST"],
        y=[results["XGBOOST"]["precision"], results["RANDOM_FOREST"]["precision"]],
        ax=axes[0],
        palette="viridis",
    )
    axes[0].set_title("Chronological Precision (XGBoost vs RandomForest)")
    axes[0].set_ylim(0, 1)

    sns.heatmap(results[champion]["cm"], annot=True, fmt="d", cmap="Blues", ax=axes[1])
    axes[1].set_title(f"{champion} Confusion Matrix")
    chart_path = f"backend/uploads/ml-charts/eval_{uuid.uuid4().hex[:8]}.png"
    plt.tight_layout()
    plt.savefig(chart_path, dpi=150)
    plt.close(fig)

    for algo, metrics in results.items():
        cur.execute(
            """
            INSERT INTO ml_model_runs (
                algorithm_name, task_type, precision_score, recall_score, f1_score, accuracy,
                confusion_matrix_json, chart_image_path, is_champion
            )
            VALUES (%s, 'MATCH_OUTCOME', %s, %s, %s, %s, %s::jsonb, %s, %s)
            """,
            (
                algo,
                round(metrics["precision"], 4),
                round(metrics["recall"], 4),
                round(metrics["f1"], 4),
                round(metrics["accuracy"], 4),
                json.dumps({"matrix": metrics["cm"]}),
                chart_path if algo == champion else None,
                algo == champion,
            ),
        )

    # Separate unsupervised KMeans clustering on athlete statistics
    cur.execute("SELECT athlete_id, matches_played, goals_or_points, assists FROM athlete_competition_statistics LIMIT 500")
    ath_rows = cur.fetchall()
    if len(ath_rows) >= 6:
        Xa = np.array([[float(r[1] or 0), float(r[2] or 0), float(r[3] or 0)] for r in ath_rows])
        KMeans(n_clusters=3, n_init=10, random_state=42).fit(Xa)

    conn.commit()
    cur.close()
    conn.close()
    print(f"Champion supervised model: {champion} | Chart: {chart_path}")


if __name__ == "__main__":
    run_pipeline()


def evaluate_multiclass_probabilities(y_true, probs):
    """Compute multiclass log loss and multiclass Brier score without relying on accuracy alone."""
    from sklearn.metrics import log_loss

    eps = 1e-15
    clipped = np.clip(probs, eps, 1.0 - eps)
    clipped = clipped / clipped.sum(axis=1, keepdims=True)
    y_one_hot = np.eye(3)[y_true]
    brier = float(np.mean(np.sum((clipped - y_one_hot) ** 2, axis=1)))
    ll = float(log_loss(y_true, clipped, labels=[0, 1, 2]))
    return {"log_loss": round(ll, 6), "brier_score": round(brier, 6)}


def train_and_select_champion(X, y, artifact_dir="ml/artifacts"):
    """Train Logistic Regression baseline, Random Forest, and XGBoost with chronological split & calibration."""
    from sklearn.calibration import CalibratedClassifierCV
    from sklearn.linear_model import LogisticRegression
    import joblib

    if len(X) < 15:
        raise ValueError("Insufficient historical matches for training (minimum 15 required)")

    split_idx = int(len(X) * 0.75)
    X_train, X_val = X[:split_idx], X[split_idx:]
    y_train, y_val = y[:split_idx], y[split_idx:]

    candidates = {
        "LOGISTIC_REGRESSION": LogisticRegression(max_iter=1000, class_weight="balanced", random_state=42),
        "RANDOM_FOREST": RandomForestClassifier(n_estimators=100, class_weight="balanced", random_state=42),
        "XGBOOST": XGBClassifier(n_estimators=100, eval_metric="mlogloss", random_state=42),
    }

    metrics_by_model = {}
    best_name, best_model, best_score = None, None, float("inf")
    for name, base_clf in candidates.items():
        clf = CalibratedClassifierCV(base_clf, method="sigmoid", cv=3) if len(X_train) >= 15 else base_clf
        clf.fit(X_train, y_train)
        probs = clf.predict_proba(X_val)
        preds = np.argmax(probs, axis=1)
        prob_metrics = evaluate_multiclass_probabilities(y_val, probs)
        acc = float(accuracy_score(y_val, preds))
        macro_f1 = float(f1_score(y_val, preds, average="macro", zero_division=0))
        metrics_by_model[name] = {**prob_metrics, "accuracy": round(acc, 4), "macro_f1": round(macro_f1, 4)}
        composite = prob_metrics["log_loss"] + prob_metrics["brier_score"]
        if composite < best_score:
            best_score = composite
            best_name = name
            best_model = clf

    os.makedirs(artifact_dir, exist_ok=True)
    artifact_path = os.path.join(artifact_dir, "champion_model.joblib")
    joblib.dump({"model": best_model, "algorithm": best_name, "version": "predictx-v1", "metrics": metrics_by_model[best_name]}, artifact_path)
    return {"champion": best_name, "metrics": metrics_by_model, "artifact_path": artifact_path}
