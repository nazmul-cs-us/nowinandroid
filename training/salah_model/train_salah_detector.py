"""
Train a salah posture detection model.

Architecture: 1D CNN (TFLite-compatible, no LSTM/RNN ops)
Input: sequences of 20 windows x 30 features (2 seconds of sensor data)
Output: 9-class classification (8 prayer postures plus NOT_PRAYING)

Usage:
    python train_salah_detector.py --data_dir ../data
    python train_salah_detector.py --data_dir ../data --epochs 100 --batch_size 32
"""

import argparse
import json
import os
import sys
import hashlib
from pathlib import Path

import numpy as np
import tensorflow as tf
from tensorflow import keras
from tensorflow.keras import layers
from sklearn.metrics import classification_report, confusion_matrix, f1_score

from feature_engineering import (
    load_jsonl_files, create_sequences, normalize_features,
    assign_sessions_to_splits, session_ids_from_groups,
    usable_session_counts, POSTURE_LABELS, NUM_CLASSES, SEQUENCE_LENGTH,
    FEATURES_PER_WINDOW
)
from data_augmentation import augment_dataset, balance_classes
from dataset_report import build_report, write_report
from public_background import append_public_background
from training_callbacks import LocalValidationMetrics
from training_metrics import classification_scores, session_metadata, scores_by_pocket
from synthetic_training import append_synthetic_training

# Small splits can miss rare classes entirely; passing explicit labels keeps
# report/confusion-matrix shapes fixed at all model classes either way.
ALL_CLASS_IDS = list(range(NUM_CLASSES))


def split_by_session(
    X: np.ndarray,
    y: np.ndarray,
    groups: np.ndarray,
    random_state: int = 42,
    return_groups: bool = False,
):
    """Split by whole recording session so no person/session leaks across sets."""
    session_ids = session_ids_from_groups(groups)
    train_sessions, val_sessions, test_sessions = assign_sessions_to_splits(
        y, groups, random_state=random_state
    )

    train_mask = np.isin(session_ids, list(train_sessions))
    val_mask = np.isin(session_ids, list(val_sessions))
    test_mask = np.isin(session_ids, list(test_sessions))

    X_train, y_train = X[train_mask], y[train_mask]
    X_val, y_val = X[val_mask], y[val_mask]
    X_test, y_test = X[test_mask], y[test_mask]

    print(
        f"\nSequence split sizes: train={len(X_train)}, val={len(X_val)}, test={len(X_test)}"
    )
    print(
        f"Session-isolated split: train={len(train_sessions)} sessions, "
        f"val={len(val_sessions)}, test={len(test_sessions)}"
    )

    result = (X_train, X_val, X_test, y_train, y_val, y_test)
    return result + (groups[train_mask], groups[val_mask], groups[test_mask]) if return_groups else result


def build_model(
    seq_length: int = SEQUENCE_LENGTH,
    n_features: int = FEATURES_PER_WINDOW,
    n_classes: int = NUM_CLASSES
) -> keras.Model:
    """
    Build a pure 1D CNN model for salah posture classification.
    Uses only TFLite-native ops (no LSTM/RNN) for clean conversion.

    Architecture:
        Conv1D(32, k=3) -> ReLU -> BatchNorm -> Dropout(0.3)
        Conv1D(64, k=3) -> ReLU -> BatchNorm -> Dropout(0.3)
        Conv1D(128, k=3) -> ReLU -> BatchNorm -> Dropout(0.3)
        GlobalAveragePooling1D
        Dense(64, ReLU) -> Dropout(0.4)
        Dense(n_classes, Softmax)
    """
    inputs = keras.Input(shape=(seq_length, n_features), name="sensor_input")

    # CNN feature extraction - multi-scale temporal patterns
    x = layers.Conv1D(32, kernel_size=3, padding='same', activation='relu')(inputs)
    x = layers.BatchNormalization()(x)
    x = layers.Dropout(0.3)(x)

    x = layers.Conv1D(64, kernel_size=3, padding='same', activation='relu')(x)
    x = layers.BatchNormalization()(x)
    x = layers.Dropout(0.3)(x)

    x = layers.Conv1D(128, kernel_size=3, padding='same', activation='relu')(x)
    x = layers.BatchNormalization()(x)
    x = layers.Dropout(0.3)(x)

    # Global pooling to aggregate temporal info
    x = layers.GlobalAveragePooling1D()(x)

    # Classification head
    x = layers.Dense(64, activation='relu')(x)
    x = layers.Dropout(0.4)(x)
    outputs = layers.Dense(n_classes, activation='softmax', name="posture_output")(x)

    model = keras.Model(inputs=inputs, outputs=outputs, name="salah_detector")
    return model


def evaluate_leave_one_session_out(args, X, y, groups):
    """Score the pipeline by holding out one whole recording at a time.

    The single random session split is dominated by luck at this dataset size: with only
    three sessions for some classes, one draw can put a class's only distinct instance in
    test and score it 0.00, which makes consecutive runs incomparable. Rotating the
    hold-out over every multi-posture session reports the same quantity with far less
    variance, so a real change can be told apart from a lucky draw.

    Single-posture recordings are skipped as hold-outs — scoring a model on a session that
    only contains SUJUD measures nothing useful — but they still train.
    """
    session_ids = session_ids_from_groups(groups)
    candidates = [
        s for s in np.unique(session_ids)
        if len(np.unique(y[session_ids == s])) >= 2
    ]
    if not candidates:
        print("No multi-posture session available to hold out.")
        return

    print("=" * 60)
    print(f"Leave-one-session-out evaluation over {len(candidates)} multi-posture sessions")
    print("=" * 60)

    per_session = []
    for held in candidates:
        test_mask = session_ids == held
        X_tr, y_tr = X[~test_mask], y[~test_mask]
        X_te, y_te = X[test_mask], y[test_mask]
        if len(np.unique(y_tr)) < 2:
            continue

        X_tr, y_tr = balance_classes(X_tr, y_tr, strategy="hybrid")
        if args.augment:
            X_tr, y_tr = augment_dataset(
                X_tr, y_tr,
                augmentation_factor=args.augment_factor,
                include_original=True,
            )
        X_tr, X_te, _, _ = normalize_features(X_tr, X_te)

        model = build_model(
            seq_length=args.seq_length,
            n_features=FEATURES_PER_WINDOW,
            n_classes=NUM_CLASSES,
        )
        model.compile(
            optimizer=keras.optimizers.Adam(learning_rate=args.lr),
            loss='sparse_categorical_crossentropy',
            metrics=['accuracy'],
        )
        model.fit(
            X_tr, y_tr,
            epochs=args.epochs,
            batch_size=args.batch_size,
            verbose=0,
            callbacks=[keras.callbacks.EarlyStopping(
                monitor='loss', patience=8, restore_best_weights=True
            )],
        )
        pred = model.predict(X_te, verbose=0).argmax(axis=1)
        acc = float((pred == y_te).mean())
        # Macro F1 matters more than accuracy here: the transition classes are rare, so a
        # model that ignores them entirely can still post a respectable accuracy.
        macro_f1 = float(f1_score(y_te, pred, average='macro', zero_division=0))
        per_session.append((held, acc, macro_f1, int(test_mask.sum())))
        print(f"  hold out {held:>12s}  acc={acc:.3f}  macroF1={macro_f1:.3f}  n={test_mask.sum()}")

    if not per_session:
        return
    total = sum(n for _, _, _, n in per_session)
    weighted_acc = sum(a * n for _, a, _, n in per_session) / total
    mean_f1 = sum(f for _, _, f, _ in per_session) / len(per_session)
    print(f"\n  weighted accuracy = {weighted_acc:.3f}   mean macro-F1 = {mean_f1:.3f}")
    print("  (compare runs on these two numbers, not on a single random split)")


def train(args):
    print("=" * 60)

    if args.loso and args.public_data_dir:
        raise ValueError("Public background is not enabled for --loso; use the normal fixed-participant evaluation")
    if args.loso and getattr(args, "synthetic_data_dir", None):
        raise ValueError("Synthetic supplementation requires the explicit real train/validation/test experiment")
    keras.utils.set_random_seed(args.seed)
    print("Salah Posture Detection - Model Training")
    print("=" * 60)

    # Load data
    data_dir = Path(args.data_dir)
    samples = load_jsonl_files(str(data_dir))
    known_participants = [bool(sample.get("participant_id")) for sample in samples]
    if any(known_participants) and not all(known_participants):
        raise ValueError("Local recordings mix known and unknown participants. Use a consistently labelled cohort; do not risk person leakage.")
    group_by_participant = bool(samples) and all(known_participants)

    if len(samples) < 100:
        print(f"\nOnly {len(samples)} samples found. Recommend at least 500+ for training.")
        if len(samples) < 20:
            print("Too few samples. Collect more data first.")
            return

    # A leakage-safe split needs each output class in at least three independent
    # recording sessions. Keeping a whole session in one partition prevents the
    # same continuous recording conditions leaking into test results. Check this
    # before feature extraction so a very long but insufficient recording fails fast.
    sessions_per_class = usable_session_counts(samples, args.seq_length, group_by_participant=group_by_participant,
        sequence_policy=args.sequence_policy, stride=args.stride)
    insufficient_sessions = {
        posture_name: count
        for posture_name, count in sessions_per_class.items()
        if count < 3
    }

    # Diagnostics run before the readiness gate on purpose: leave-one-session-out is how
    # you watch a class climb toward the bar, so it has to keep working while the dataset
    # is still short of it. It exports nothing, so it cannot ship an unready model.
    if args.loso:
        X, y, groups = create_sequences(
            samples,
            sequence_length=args.seq_length,
            stride=args.stride,
            return_groups=True,
            group_by_participant=group_by_participant,
            sequence_policy=args.sequence_policy,
        )
        evaluate_leave_one_session_out(args, X, y, groups)
        return

    if insufficient_sessions:
        print("\nDataset is not ready for a session-isolated train/validation/test split.")
        for posture_name, count in insufficient_sessions.items():
            print(f"  {posture_name}: {count}/3 independent sessions")
        if "NOT_PRAYING" in insufficient_sessions:
            print(
                "Record at least 3 separate NOT_PRAYING takes (for example walking, "
                "sitting, and driving), with one activity per take."
            )
        if any(label != "NOT_PRAYING" for label in insufficient_sessions):
            print(
                "Collect more complete guided prayer sessions and review any "
                "salah_live_* files for the missing prayer postures."
            )
        return

    # Create sequences grouped by contiguous posture segments to avoid leakage.
    X, y, groups = create_sequences(
        samples,
        sequence_length=args.seq_length,
        stride=args.stride,
        return_groups=True,
        group_by_participant=group_by_participant,
        sequence_policy=args.sequence_policy,
    )

    if len(X) == 0:
        print("Could not create sequences. Need longer continuous recordings per posture.")
        return

    try:
        X_train, X_val, X_test, y_train, y_val, y_test, _, local_val_groups, local_test_groups = split_by_session(
            X, y, groups, random_state=42, return_groups=True,
        )
    except ValueError as exc:
        print(f"Unable to create trustworthy splits: {exc}")
        return

    if len(X_train) == 0 or len(X_val) == 0 or len(X_test) == 0:
        print("Session split produced an empty partition. Collect more sessions per posture.")
        return

    local_test_count = len(y_test)
    local_val_count = len(y_val)
    local_metadata = session_metadata(samples)
    public_sources = []
    if args.public_data_dir:
        merged, public_samples, public_summary = append_public_background(
            {"train": (X_train, y_train), "val": (X_val, y_val), "test": (X_test, y_test)},
            Path(args.public_data_dir), sequence_length=args.seq_length, stride=args.stride)
        X_train, y_train = merged["train"]
        X_val, y_val = merged["val"]
        X_test, y_test = merged["test"]
        samples.extend(public_samples)
        public_sources.append(public_summary)

    # Snapshot the real (pre-balancing/augmentation) split for the dataset report.
    y_train_raw = y_train.copy()

    # Balance classes
    X_train, y_train = balance_classes(X_train, y_train, strategy="hybrid")

    # Data augmentation
    if args.augment:
        X_train, y_train = augment_dataset(
            X_train, y_train,
            augmentation_factor=args.augment_factor,
            include_original=True
        )

    # Normalize (also normalize test set using train statistics)
    X_train, X_val, feat_mean, feat_std = normalize_features(X_train, X_val)
    # Normalize test set using training mean/std
    X_test = (X_test - feat_mean) / (feat_std + 1e-8)

    # All real validation/test arrays are fixed before loading synthetic data.
    # Keep real-only scaling and cap both synthetic count and training weight.
    sample_weights = None
    synthetic_summary = None
    if getattr(args, "synthetic_data_dir", None):
        X_train, y_train, sample_weights, synthetic_summary = append_synthetic_training(
            X_train, y_train, args.synthetic_data_dir, feat_mean, feat_std,
            weight=args.synthetic_weight, max_ratio=args.synthetic_max_ratio, seed=args.seed)
        print(f"Synthetic training-only supplement: {synthetic_summary['used_sequences']} sequences, "
              f"weight={args.synthetic_weight}; real validation/test unchanged")

    print(f"\nFinal training set: {X_train.shape}")
    print(f"Final validation set: {X_val.shape}")
    print(f"Final test set: {X_test.shape}")

    # Build model
    model = build_model(
        seq_length=args.seq_length,
        n_features=FEATURES_PER_WINDOW,
        n_classes=NUM_CLASSES
    )
    model.summary()

    # Compile
    model.compile(
        optimizer=keras.optimizers.Adam(learning_rate=args.lr),
        loss='sparse_categorical_crossentropy',
        metrics=['accuracy']
    )

    # Callbacks
    output_dir = Path(args.output_dir)
    output_dir.mkdir(parents=True, exist_ok=True)

    callbacks = [
        LocalValidationMetrics(X_val[:local_val_count], y_val[:local_val_count]),
        keras.callbacks.EarlyStopping(
            monitor='val_local_macro_f1',
            mode='max',
            patience=15,
            restore_best_weights=True,
            verbose=1
        ),
        keras.callbacks.ReduceLROnPlateau(
            monitor='val_local_macro_f1',
            mode='max',
            factor=0.5,
            patience=5,
            min_lr=1e-6,
            verbose=1
        ),
        keras.callbacks.ModelCheckpoint(
            str(output_dir / "best_model.keras"),
            monitor='val_local_macro_f1',
            mode='max',
            save_best_only=True,
            verbose=1
        )
    ]

    # Train
    print(f"\nTraining for up to {args.epochs} epochs...")
    history = model.fit(
        X_train, y_train,
        sample_weight=sample_weights,
        validation_data=(X_val, y_val),
        epochs=args.epochs,
        batch_size=args.batch_size,
        callbacks=callbacks,
        verbose=1
    )

    # Evaluate
    print("\n" + "=" * 60)
    print("Evaluation Results")
    print("=" * 60)

    # Validation set evaluation
    val_loss, val_acc = model.evaluate(X_val, y_val, verbose=0)
    print(f"\nValidation Accuracy: {val_acc:.4f}")
    print(f"Validation Loss: {val_loss:.4f}")

    y_val_pred = model.predict(X_val, verbose=0).argmax(axis=1)
    print("\nValidation Classification Report:")
    print(classification_report(y_val, y_val_pred, labels=ALL_CLASS_IDS, target_names=POSTURE_LABELS, zero_division=0))
    val_report_dict = classification_report(
        y_val, y_val_pred, labels=ALL_CLASS_IDS, target_names=POSTURE_LABELS, output_dict=True, zero_division=0
    )

    print("\nValidation Confusion Matrix:")
    cm_val = confusion_matrix(y_val, y_val_pred, labels=ALL_CLASS_IDS)
    print(cm_val)

    # Test set evaluation (held-out data)
    print("\n" + "=" * 60)
    print("Test Set Results (Held-Out Data)")
    print("=" * 60)

    test_loss, test_acc = model.evaluate(X_test, y_test, verbose=0)
    print(f"\nTest Accuracy: {test_acc:.4f}")
    print(f"Test Loss: {test_loss:.4f}")

    y_test_pred = model.predict(X_test, verbose=0).argmax(axis=1)
    print("\nTest Classification Report:")
    print(classification_report(y_test, y_test_pred, labels=ALL_CLASS_IDS, target_names=POSTURE_LABELS, zero_division=0))
    test_report_dict = classification_report(
        y_test, y_test_pred, labels=ALL_CLASS_IDS, target_names=POSTURE_LABELS, output_dict=True, zero_division=0
    )

    print("\nTest Confusion Matrix:")
    cm_test = confusion_matrix(y_test, y_test_pred, labels=ALL_CLASS_IDS)
    print(cm_test)

    # Save normalization parameters
    norm_params = {
        "model_version": 2,
        "mean": feat_mean.tolist(),
        "std": feat_std.tolist(),
        "posture_labels": POSTURE_LABELS,
        "sequence_length": args.seq_length,
        "features_per_window": FEATURES_PER_WINDOW
    }
    with open(output_dir / "norm_params.json", 'w') as f:
        json.dump(norm_params, f, indent=2)

    # Save training history
    hist_dict = {k: [float(v) for v in vals] for k, vals in history.history.items()}
    with open(output_dir / "training_history.json", 'w') as f:
        json.dump(hist_dict, f, indent=2)

    # Dataset + training quality report (consumed by export_tflite --deploy)
    report = build_report(
        samples=samples,
        y_train=y_train_raw,
        y_val=y_val,
        y_test=y_test,
        val_accuracy=val_acc,
        test_accuracy=test_acc,
        cm_val=cm_val,
        cm_test=cm_test,
        val_report=val_report_dict,
        test_report=test_report_dict,
        model_version=norm_params["model_version"],
    )
    report["training_config"] = {
        "seed": args.seed, "epochs_requested": args.epochs, "stride": args.stride,
        "augment": args.augment, "batch_size": args.batch_size,
        "tensorflow": tf.__version__, "keras": keras.__version__, "numpy": np.__version__,
        "trainer_sha256": hashlib.sha256(Path(__file__).read_bytes()).hexdigest(),
        "checkpoint_selection": "val_local_macro_f1",
        "sequence_policy": args.sequence_policy,
    }
    report["dataset"]["split_strategy"] = "participant_isolated" if group_by_participant else "session_isolated"
    report["metrics"]["local_validation"] = classification_scores(y_val[:local_val_count], y_val_pred[:local_val_count])
    report["metrics"]["local_validation_by_pocket"] = scores_by_pocket(
        y_val[:local_val_count], y_val_pred[:local_val_count], local_val_groups,
        local_metadata, participant_grouped=group_by_participant)
    report["metrics"]["local_test_by_pocket"] = scores_by_pocket(
        y_test[:local_test_count], y_test_pred[:local_test_count], local_test_groups,
        local_metadata, participant_grouped=group_by_participant)
    report["required_pocket_coverage"] = ["front_trouser", "shirt_chest"]
    if synthetic_summary is not None:
        report["synthetic_training"] = synthetic_summary
    if public_sources:
        # Public negatives must not inflate the apparent quality of prayer detection.
        # Keep the untouched local held-out domain visible and deployment-gated too.
        local_y, local_pred = y_test[:local_test_count], y_test_pred[:local_test_count]
        local_report = classification_report(local_y, local_pred, labels=ALL_CLASS_IDS,
            target_names=POSTURE_LABELS, output_dict=True, zero_division=0)
        report["public_sources"] = public_sources
        report["metrics"]["local_test_accuracy"] = float(np.mean(local_y == local_pred))
        report["metrics"]["local_per_class_f1_test"] = {
            label: float(local_report[label]["f1-score"]) for label in POSTURE_LABELS}
        report["dataset"]["local_test_sequences"] = {
            label: int(np.sum(local_y == index)) for index, label in enumerate(POSTURE_LABELS)}
    write_report(report, output_dir)

    # Save model
    model.save(str(output_dir / "salah_detector.keras"))
    print(f"\nModel saved to {output_dir / 'salah_detector.keras'}")
    print(f"Normalization params saved to {output_dir / 'norm_params.json'}")

    # Model size info
    model_size_mb = os.path.getsize(output_dir / "salah_detector.keras") / (1024 * 1024)
    print(f"Model size: {model_size_mb:.2f} MB")

    return model, norm_params


def main():
    parser = argparse.ArgumentParser(description="Train salah posture detector")
    parser.add_argument("--data_dir", type=str, default="../data",
                        help="Directory containing JSONL training data")
    parser.add_argument("--output_dir", type=str, default="../output",
                        help="Directory to save model and artifacts")
    parser.add_argument("--public_data_dir", type=str, default=None,
                        help="Optional verified WISDM background export; uses fixed participant splits, never mixed into local recording splits")
    parser.add_argument("--synthetic_data_dir", type=str, default=None,
                        help="Explicit train-only synthetic manifest/NPZ directory; never used for validation or testing")
    parser.add_argument("--synthetic_weight", type=float, default=.2,
                        help="Synthetic sample loss weight, capped at 0.5; real samples retain weight 1")
    parser.add_argument("--synthetic_max_ratio", type=float, default=.25,
                        help="Synthetic sequence count relative to real training count, capped at 0.5")
    parser.add_argument("--epochs", type=int, default=100,
                        help="Maximum training epochs")
    parser.add_argument("--seed", type=int, default=42, help="Reproducible model and augmentation seed")
    parser.add_argument("--batch_size", type=int, default=32,
                        help="Training batch size")
    parser.add_argument("--lr", type=float, default=0.001,
                        help="Initial learning rate")
    parser.add_argument("--seq_length", type=int, default=SEQUENCE_LENGTH,
                        help="Sequence length (number of 100ms windows)")
    parser.add_argument("--sequence_policy", choices=("causal", "uniform"), default="causal",
                        help="Causal targets the last window and permits natural short transitions; uniform reproduces legacy experiments")
    parser.add_argument("--stride", type=int, default=3,
                        help="Stride for sequence creation. A 5 second transition take "
                             "yields 11 sequences at stride 3 but only 4 at stride 10, "
                             "too few to clear the deployment gate's 10 test sequences "
                             "per class from a single held-out session.")
    parser.add_argument("--loso", action="store_true",
                        help="Evaluate by leave-one-session-out instead of a single random "
                             "session split, and skip export. Use this to compare runs: the "
                             "single split is dominated by draw luck at this dataset size.")
    parser.add_argument("--augment", action="store_true", default=True,
                        help="Apply data augmentation (default: enabled)")
    parser.add_argument("--no-augment", dest="augment", action="store_false",
                        help="Disable data augmentation for debugging")
    parser.add_argument("--augment_factor", type=int, default=4,
                        help="Number of augmented copies per original")

    args = parser.parse_args()
    train(args)


if __name__ == "__main__":
    main()
