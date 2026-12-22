"""
LEAGUENEX PredictX FastAPI Inference Service.
Loads the persisted champion_model.joblib artifact and serves calibrated 3-outcome predictions.
"""
from datetime import datetime, timezone
import os
from typing import List, Optional
import joblib
import numpy as np
from fastapi import FastAPI, HTTPException
from pydantic import BaseModel, Field

MODEL_PATH = os.getenv("PREDICTX_MODEL_PATH", "ml/artifacts/champion_model.joblib")
FEATURE_NAMES = [
    "home_win_rate",
    "away_win_rate",
    "home_draw_rate",
    "away_draw_rate",
    "home_avg_goal_diff",
    "away_avg_goal_diff",
    "home_matches_played",
    "away_matches_played",
]

app = FastAPI(title="LEAGUENEX PredictX Inference Service", version="1.0.0")


class MatchFeatureRequest(BaseModel):
    home_win_rate: float = Field(ge=0.0, le=1.0)
    away_win_rate: float = Field(ge=0.0, le=1.0)
    home_draw_rate: float = Field(ge=0.0, le=1.0)
    away_draw_rate: float = Field(ge=0.0, le=1.0)
    home_avg_goal_diff: float
    away_avg_goal_diff: float
    home_matches_played: int = Field(ge=0)
    away_matches_played: int = Field(ge=0)


def _load_artifact():
    if not os.path.exists(MODEL_PATH):
        return None
    return joblib.load(MODEL_PATH)


@app.get("/health")
def health():
    return {"status": "UP"}


@app.get("/ready")
def ready():
    artifact = _load_artifact()
    if artifact is None:
        raise HTTPException(status_code=503, detail="Champion model artifact not found")
    return {"status": "READY", "algorithm": artifact.get("algorithm"), "version": artifact.get("version")}


@app.get("/internal/models/status")
def model_status():
    artifact = _load_artifact()
    if artifact is None:
        return {"loaded": False, "modelPath": MODEL_PATH}
    return {
        "loaded": True,
        "algorithm": artifact.get("algorithm"),
        "version": artifact.get("version"),
        "metrics": artifact.get("metrics", {}),
    }


@app.get("/internal/models/metadata")
def model_metadata():
    artifact = _load_artifact()
    if artifact is None:
        raise HTTPException(status_code=404, detail="No champion model artifact loaded")
    return {
        "algorithm": artifact.get("algorithm"),
        "version": artifact.get("version"),
        "featureSchema": FEATURE_NAMES,
        "metrics": artifact.get("metrics", {}),
    }


@app.post("/internal/predictions/match")
def predict_match(req: MatchFeatureRequest):
    artifact = _load_artifact()
    if artifact is None:
        raise HTTPException(status_code=503, detail="Champion model artifact not available")
    model = artifact["model"]
    features = np.array([[
        req.home_win_rate,
        req.away_win_rate,
        req.home_draw_rate,
        req.away_draw_rate,
        req.home_avg_goal_diff,
        req.away_avg_goal_diff,
        float(req.home_matches_played),
        float(req.away_matches_played),
    ]], dtype=float)
    probs = model.predict_proba(features)[0]
    total = float(np.sum(probs))
    if total <= 0 or not np.isfinite(total):
        raise HTTPException(status_code=500, detail="Invalid model probability output")
    away_p, draw_p, home_p = [round(float(p / total), 4) for p in probs]
    # Ensure exact sum = 1.0
    draw_p = round(max(0.0, 1.0 - home_p - away_p), 4)
    if home_p >= away_p and home_p >= draw_p:
        outcome = "HOME_WIN"
    elif away_p >= home_p and away_p >= draw_p:
        outcome = "AWAY_WIN"
    else:
        outcome = "DRAW"

    explanations = [
        {
            "feature": "home_win_rate",
            "displayName": "Home team historical win rate",
            "value": req.home_win_rate,
            "direction": "POSITIVE" if req.home_win_rate >= req.away_win_rate else "NEGATIVE",
        },
        {
            "feature": "home_avg_goal_diff",
            "displayName": "Home team average goal difference",
            "value": req.home_avg_goal_diff,
            "direction": "POSITIVE" if req.home_avg_goal_diff >= req.away_avg_goal_diff else "NEGATIVE",
        },
    ]
    return {
        "homeWinProbability": home_p,
        "drawProbability": draw_p,
        "awayWinProbability": away_p,
        "predictedOutcome": outcome,
        "modelName": artifact.get("algorithm", "UNKNOWN"),
        "modelVersion": artifact.get("version", "predictx-v1"),
        "explanations": explanations,
        "generatedAt": datetime.now(timezone.utc).isoformat(),
    }
