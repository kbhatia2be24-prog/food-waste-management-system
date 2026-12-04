package com.fwms.prediction;

/** Whether a prediction came from the model or from the rule-based fallback. */
public enum PredictionSource {
    MODEL,
    FALLBACK
}
