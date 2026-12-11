"""Generate explicitly synthetic, training-only pocket IMU motion. Never deploys a model.

This is a procedural kinematic scenario, NOT recovered Samsung raw data or a
validated biomechanical model. Existing Samsung diagnostic logs lack six-axis
samples. Their optional audit manifest is provenance only, not ground truth.
"""

import argparse
import hashlib
import json
from pathlib import Path
import shutil

import numpy as np

from feature_engineering import POSTURE_TO_INDEX, extract_window_features, validate_training_sample

GRAVITY = 9.80665
SCENARIO_VERSION = 1


def prayer_phases(rakahs, rng, speed):
    if rakahs not in (2, 3, 4):
        raise ValueError("rakahs must be 2, 3 or 4")
    if not .7 <= speed <= 1.3:
        raise ValueError("speed must be between 0.7 and 1.3")
    phases = []

    def add(label, seconds, pitch, height, rakah=0, prostration=0):
        # Quantize durations to whole 100ms windows; phase labels stay aligned.
        windows = max(5, round(seconds * rng.uniform(.85, 1.15) / speed * 10))
        phases.append(dict(label=label, windows=windows, pitch=pitch, height=height,
                           rakah=rakah, prostration=prostration))

    add("NOT_PRAYING", 4, 90, 1.0)
    for rakah in range(1, rakahs + 1):
        add("QIYAM", 20 if rakah == 1 else 15, 90, 1.0, rakah)
        add("RUKU", 7, 65, .85, rakah)
        add("QIYAM_RISING", 3, 90, 1.0, rakah)
        add("GOING_TO_SUJUD", 3, 18, .4, rakah)
        add("SUJUD", 6, 12, .36, rakah, 1)
        add("JALSA", 4, -5, .44, rakah)
        add("SUJUD", 6, 12, .36, rakah, 2)
        if rakah == rakahs or rakah == 2:
            add("TASHAHHUD", 18 if rakah == rakahs else 9, -5, .44, rakah)
        if rakah != rakahs:
            add("RISING_TO_QIYAM", 4, 90, 1.0, rakah)
    add("NOT_PRAYING", 6, -5, .44)
    return phases


def kinematic_imu(rotation, position, sample_rate=50):
    """Specific force includes gravity; gyro derives from the SAME orientation.

    rotation maps phone axes to world axes. Numerical rotation derivatives are
    projected onto the skew-symmetric angular-velocity matrix in phone axes.
    """
    dt = 1.0 / sample_rate
    velocity = np.gradient(position, dt, axis=0, edge_order=2)
    acceleration = np.gradient(velocity, dt, axis=0, edge_order=2)
    specific_force = np.einsum("nji,nj->ni", rotation, acceleration + [0, 0, GRAVITY])
    derivative = np.gradient(rotation, dt, axis=0, edge_order=2)
    omega = np.einsum("nji,njk->nik", rotation, derivative)
    omega = .5 * (omega - np.swapaxes(omega, 1, 2))
    gyro = np.stack((omega[:, 2, 1], omega[:, 0, 2], omega[:, 1, 0]), axis=1)
    return specific_force, gyro


def simulate_session(seed=42, rakahs=4, speed=1.0, add_noise=True):
    rng = np.random.default_rng(seed)
    phases = prayer_phases(rakahs, rng, speed)
    pitch, height, labels, phase_indices = [], [], [], []
    previous_pitch, previous_height = 90.0, 1.0
    for index, phase in enumerate(phases):
        count = phase["windows"] * 5
        transition = min(count, max(5, round(1.2 / speed * 50)))
        u = np.minimum(np.arange(count) / max(1, transition - 1), 1.0)
        smooth = 10 * u**3 - 15 * u**4 + 6 * u**5
        pitch.extend(previous_pitch + (phase["pitch"] - previous_pitch) * smooth)
        height.extend(previous_height + (phase["height"] - previous_height) * smooth)
        labels.extend([phase["label"]] * count)
        phase_indices.extend([index] * count)
        previous_pitch, previous_height = phase["pitch"], phase["height"]
    t = np.arange(len(pitch), dtype=float) / 50
    # Conservative sway and fixed small placement variation. These front-pocket
    # angles are scenario ASSUMPTIONS, not measured person/pocket calibration.
    theta = np.radians(np.asarray(pitch) + rng.uniform(-3, 3) + .6 * np.sin(2 * np.pi * .15 * t))
    yaw = np.radians(rng.uniform(-12, 12) + .4 * np.sin(2 * np.pi * .09 * t))
    cx, sx, cz, sz = np.cos(theta), np.sin(theta), np.cos(yaw), np.sin(yaw)
    rotation = np.zeros((len(t), 3, 3))
    rotation[:, 0, 0] = cz
    rotation[:, 0, 1] = -sz * cx
    rotation[:, 0, 2] = sz * sx
    rotation[:, 1, 0] = sz
    rotation[:, 1, 1] = cz * cx
    rotation[:, 1, 2] = -cz * sx
    rotation[:, 2, 1] = sx
    rotation[:, 2, 2] = cx
    position = np.stack((.025 * np.sin(theta) + .002 * np.sin(2 * np.pi * .2 * t),
                         .002 * np.sin(2 * np.pi * .17 * t), np.asarray(height)), axis=1)
    accel, gyro = kinematic_imu(rotation, position)
    accel_noise = float(rng.uniform(.02, .05)) if add_noise else 0.0
    gyro_noise = float(rng.uniform(.002, .006)) if add_noise else 0.0
    if add_noise:
        accel += rng.normal(0, .025, (1, 3)) + rng.normal(0, accel_noise, accel.shape)
        gyro += rng.normal(0, .002, (1, 3)) + rng.normal(0, gyro_noise, gyro.shape)
    return dict(t=t, accel=accel, gyro=gyro, labels=labels, phase_indices=phase_indices,
                phases=phases, seed=seed, speed=speed, rakahs=rakahs,
                accel_noise_std=accel_noise, gyro_noise_std=gyro_noise)


def window_row(session, index, session_id):
    start = index * 5
    accel = session["accel"][start:start + 5]
    gyro = session["gyro"][start:start + 5]
    am, gm = accel.mean(axis=0), gyro.mean(axis=0)
    row = dict(schema_version=2, collection_mode="synthetic", label_source="procedural_phase",
               synthetic=True, human_reviewed=False, training_only=True, dataset_split="train",
               evaluation_allowed=False, deployment_allowed=False,
               session_id=session_id, participant_id="synthetic:avatar",
               group_id="procedural-front-trouser-v1", source_motion_recording=None,
               pocket_placement="front_trouser", pocket_placement_origin="synthetic_scenario",
               timestamp=index * 100, timestamp_origin="simulation_relative_ms", sample_rate_hz=50,
               acceleration_unit="m/s^2", gyroscope_unit="rad/s",
               posture=session["labels"][start + 4],
               pitch=float(np.degrees(np.arctan2(am[1], am[2]))),
               roll=float(np.degrees(np.arctan2(am[0], am[2]))),
               accel_magnitude=float(np.linalg.norm(am)), gyro_magnitude=float(np.linalg.norm(gm)))
    for axis, name in enumerate("xyz"):
        row[f"accel_{name}"] = accel[:, axis].tolist()
        row[f"gyro_{name}"] = gyro[:, axis].tolist()
    return row


def write_dataset(output, sessions=12, rakahs=4, seed=42, reference_manifest=None):
    output = Path(output)
    if output.exists():
        raise FileExistsError(f"Refusing to overwrite {output}")
    if not 1 <= sessions <= 100:
        raise ValueError("sessions must be between 1 and 100")
    if reference_manifest is not None and not Path(reference_manifest).is_file():
        raise FileNotFoundError(reference_manifest)
    output.mkdir(parents=True, exist_ok=False)
    for name in ("raw_samples", "windows", "features", "scenarios"):
        (output / name).mkdir()
    manifest = dict(format_version=1, scenario_version=SCENARIO_VERSION, synthetic=True,
                    dataset_split="train", training_only=True, evaluation_allowed=False, deployment_allowed=False,
                    source_motion_recording=None, feature_contract_version=2, sequence_length=20,
                    sample_rate_hz=50, requested_rakahs=rakahs, simulated_pocket="front_trouser",
                    all_variants_share_group="procedural-front-trouser-v1", files=[], sessions=[])
    if reference_manifest is not None:
        raw = Path(reference_manifest).read_bytes()
        reference = json.loads(raw)
        shutil.copyfile(reference_manifest, output / "samsung_diagnostic_reference.json")
        manifest["samsung_reference"] = dict(device_serial=reference.get("device_serial"),
            diagnostic_manifest_sha256=hashlib.sha256(raw).hexdigest(),
            use="Provenance only. No raw measurements reconstructed and no model predictions used as ground truth.")
    for variant in range(sessions):
        speed = (.85, 1.0, 1.15)[variant % 3]
        session = simulate_session(seed + variant, rakahs, speed)
        identity = f"synthetic_front_trouser_{rakahs}r_seed{seed + variant}"
        raw_path = output / "raw_samples" / f"{identity}.jsonl"
        with raw_path.open("x") as stream:
            for i, t in enumerate(session["t"]):
                stream.write(json.dumps(dict(timestamp_ms=round(t * 1000),
                    accel=session["accel"][i].tolist(), gyro=session["gyro"][i].tolist(),
                    procedural_phase=session["labels"][i], phase_index=session["phase_indices"][i],
                    synthetic=True, session_id=identity), separators=(",", ":")) + "\n")
        rows = [window_row(session, i, identity) for i in range(len(session["t"]) // 5)]
        for row in rows:
            error = validate_training_sample(row)
            if error:
                raise ValueError(f"Generated invalid window: {error}")
        windows_path = output / "windows" / f"{identity}.jsonl"
        with windows_path.open("x") as stream:
            for row in rows:
                stream.write(json.dumps(row, separators=(",", ":")) + "\n")
        features = np.stack([extract_window_features(row) for row in rows])
        targets = np.asarray([POSTURE_TO_INDEX[row["posture"]] for row in rows], dtype=np.int64)
        x = np.stack([features[i - 19:i + 1] for i in range(19, len(features))])
        if not np.isfinite(x).all():
            raise ValueError("Non-finite generated features")
        feature_path = output / "features" / f"{identity}.npz"
        np.savez_compressed(feature_path, X=x, y=targets[19:], synthetic=True, dataset_split="train",
                            session_id=identity, group_id="procedural-front-trouser-v1", evaluation_allowed=False)
        scenario_path = output / "scenarios" / f"{identity}.json"
        scenario_path.write_text(json.dumps(dict(phases=session["phases"], seed=session["seed"], speed=speed,
            label_semantics="Target phase including the smooth approach to the target pose; not human-reviewed labels.",
            accel_noise_std=session["accel_noise_std"], gyro_noise_std=session["gyro_noise_std"]), indent=2) + "\n")
        item = dict(id=identity, seed=session["seed"], speed=speed, raw_samples=len(session["t"]),
                    windows=len(rows), sequences=len(x), X_shape=list(x.shape), duration_seconds=len(session["t"]) / 50,
                    acceleration_max=float(np.linalg.norm(session["accel"], axis=1).max()),
                    gyroscope_max=float(np.linalg.norm(session["gyro"], axis=1).max()))
        manifest["sessions"].append(item)
        for path in (raw_path, windows_path, feature_path, scenario_path):
            manifest["files"].append(dict(path=str(path.relative_to(output)), bytes=path.stat().st_size,
                                          sha256=hashlib.sha256(path.read_bytes()).hexdigest()))
    manifest["totals"] = {key: sum(s[key] for s in manifest["sessions"])
                          for key in ("raw_samples", "windows", "sequences", "duration_seconds")}
    (output / "manifest.json").write_text(json.dumps(manifest, indent=2) + "\n")
    (output / "README.md").write_text(
        "# Synthetic Salah motion — NOT real Samsung raw data\n\n"
        "Procedural front-trouser-pocket motion with gravity, smooth pose/height transitions, coupled gyroscope, bias and noise. "
        "Not a validated biomechanical model. No real participant or pocket measurements are claimed.\n\n"
        "raw_samples/: 50 Hz simulated six-axis samples. windows/: five samples per 100ms model window. "
        "features/: causal [20,30] tensors from the existing feature extractor, with synthetic target-phase labels.\n\n"
        "TRAINING ONLY. No validation/test use. All variants share one source group. Do not count them as independent people, "
        "silently rename them to reviewed recordings, or claim accuracy from these labels. "
        "The regular JSONL training loader rejects collection_mode=synthetic intentionally. Explicit experimental integration "
        "must preserve these restrictions and must be evaluated against real, independently reviewed held-out sessions.\n\n"
        "No trained weights or Android settings were changed.\n")
    return manifest


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--sessions", type=int, default=12)
    parser.add_argument("--rakahs", type=int, choices=(2, 3, 4), default=4)
    parser.add_argument("--seed", type=int, default=42)
    parser.add_argument("--reference-manifest", type=Path)
    args = parser.parse_args()
    report = write_dataset(args.output, args.sessions, args.rakahs, args.seed, args.reference_manifest)
    print(json.dumps(dict(output=str(args.output), synthetic=True, totals=report["totals"], model_changed=False), indent=2))
