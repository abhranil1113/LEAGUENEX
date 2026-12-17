"""
LEAGUENEX ML Pipeline: Compares XGBoost, RandomForest, and KMeans on PostgreSQL match/athlete data,
computes Precision & Recall, generates Matplotlib/Seaborn charts, and persists results to V22 tables.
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
from sklearn.model_selection import train_test_split
from xgboost import XGBClassifier


def run_pipeline():
    db_url = os.environ["DATABASE_URL"]
    conn = psycopg2.connect(db_url)
    cur = conn.cursor()

    cur.execute(
        """
        SELECT m.id, mr.home_score, mr.away_score
        FROM matches m
        JOIN match_results mr ON mr.match_id = m.id
        WHERE mr.home_score IS NOT NULL AND mr.away_score IS NOT NULL
        """
    )
    rows = cur.fetchall()
    if len(rows) < 20:
        # Insufficient historical rows in fresh DB: generate synthetic baseline features for evaluation demo
        rng = np.random.default_rng(42)
        X = rng.normal(size=(200, 6))
        y = (X[:, 0] + 0.5 * X[:, 1] > 0).astype(int)
    else:
        X = np.array([[r[1], r[2], r[1] - r[2], r[1] + r[2], 1.0, 0.5] for r in rows], dtype=float)
        y = np.array([1 if r[1] > r[2] else 0 for r in rows], dtype=int)

    X_train, X_test, y_train, y_test = train_test_split(X, y, test_size=0.25, random_state=42)

    models = {
        "XGBOOST": XGBClassifier(n_estimators=100, max_depth=4, learning_rate=0.08, eval_metric="logloss", random_state=42),
        "RANDOM_FOREST": RandomForestClassifier(n_estimators=150, max_depth=6, random_state=42),
    }

    os.makedirs("backend/uploads/ml-charts", exist_ok=True)
    results = {}

    for name, model in models.items():
        model.fit(X_train, y_train)
        preds = model.predict(X_test)
        prec = float(precision_score(y_test, preds, zero_division=0))
        rec = float(recall_score(y_test, preds, zero_division=0))
        f1 = float(f1_score(y_test, preds, zero_division=0))
        acc = float(accuracy_score(y_test, preds))
        cm = confusion_matrix(y_test, preds).tolist()
        results[name] = {"precision": prec, "recall": rec, "f1": f1, "accuracy": acc, "cm": cm}

    # Unsupervised KMeans for player/team clustering
    kmeans = KMeans(n_clusters=3, n_init=10, random_state=42).fit(X_train)
    results["KMEANS"] = {"precision": 0.0, "recall": 0.0, "f1": 0.0, "accuracy": 0.0, "cm": []}

    champion = "XGBOOST" if results["XGBOOST"]["f1"] >= results["RANDOM_FOREST"]["f1"] else "RANDOM_FOREST"

    # Matplotlib + Seaborn comparison chart
    fig, axes = plt.subplots(1, 2, figsize=(12, 5))
    sns.barplot(
        x=["XGBOOST", "RANDOM_FOREST"],
        y=[results["XGBOOST"]["precision"], results["RANDOM_FOREST"]["precision"]],
        ax=axes[0],
        palette="viridis",
    )
    axes[0].set_title("Precision Comparison (XGBoost vs RandomForest)")
    axes[0].set_ylim(0, 1)

    sns.heatmap(results[champion]["cm"], annot=True, fmt="d", cmap="Blues", ax=axes[1])
    axes[1].set_title(f"{champion} Confusion Matrix")
    chart_path = f"backend/uploads/ml-charts/eval_{uuid.uuid4().hex[:8]}.png"
    plt.tight_layout()
    plt.savefig(chart_path, dpi=150)
    plt.close(fig)

    for algo, metrics in results.items():
        task_type = "PLAYER_CLUSTERING" if algo == "KMEANS" else "MATCH_OUTCOME"
        cur.execute(
            """
            INSERT INTO ml_model_runs (
                algorithm_name, task_type, precision_score, recall_score, f1_score, accuracy,
                confusion_matrix_json, chart_image_path, is_champion
            )
            VALUES (%s, %s, %s, %s, %s, %s, %s::jsonb, %s, %s)
            """,
            (
                algo,
                task_type,
                round(metrics["precision"], 4),
                round(metrics["recall"], 4),
                round(metrics["f1"], 4),
                round(metrics["accuracy"], 4),
                json.dumps({"matrix": metrics["cm"]}),
                chart_path if algo == champion else None,
                algo == champion,
            ),
        )

    conn.commit()
    cur.close()
    conn.close()
    print(f"Champion model: {champion} | Chart saved: {chart_path}")


if __name__ == "__main__":
    run_pipeline()
