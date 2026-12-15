"""Explicit contract-3 candidate. Does not alter contract-2 training or deployed models.

Retrain matching normalization/model artifacts before using these features for
inference. The existing exporter rejects contract 3 rather than pairing it with
the old model. No labels or recording metadata enter feature extraction.
"""
import math

from feature_engineering import extract_window_features

FEATURE_CONTRACT_VERSION = 3


def circular_statistics(degrees):
    values = [float(value) for value in degrees]
    if not values or not all(math.isfinite(value) for value in values):
        raise ValueError("Finite nonempty angle samples required")
    ordered = sorted(value % 360 for value in values)
    gaps = [b-a for a, b in zip(ordered, ordered[1:])] + [ordered[0]+360-ordered[-1]]
    gap_index = max(range(len(gaps)), key=gaps.__getitem__)
    spread = min(360., max(0., 360-max(gaps)))
    sine = sum(math.sin(math.radians(value)) for value in values)
    cosine = sum(math.cos(math.radians(value)) for value in values)
    center = (math.degrees(math.atan2(sine, cosine)) if sine*sine+cosine*cosine > 1e-12
              else (ordered[(gap_index+1) % len(ordered)] + spread/2 + 180) % 360 - 180)
    variance = sum(((value-center+180) % 360-180)**2 for value in values)/len(values)
    return center, variance, spread


def extract_circular_candidate_features(sample):
    result = extract_window_features(sample).copy()
    def statistics(axis):
        return circular_statistics(math.degrees(math.atan2(float(value), float(z)))
                                   for value, z in zip(sample[axis], sample["accel_z"]))
    pitch, roll = statistics("accel_y"), statistics("accel_x")
    # Mean sine/cosine stays continuous across +/-180, including between windows.
    # Contract 3 intentionally redefines 16..19; it must never use v2 normalization.
    for axis, start in (("accel_y", 16), ("accel_x", 18)):
        angles = [math.atan2(float(value), float(z)) for value, z in zip(sample[axis], sample["accel_z"])]
        result[start] = sum(math.sin(value) for value in angles)/len(angles)
        result[start+1] = sum(math.cos(value) for value in angles)/len(angles)
    result[24], result[25] = pitch[2], roll[2]
    return result
