"""Checkpoint selection uses only local validation, never held-out test data."""

import numpy as np
from tensorflow import keras
from training_metrics import classification_scores


class LocalValidationMetrics(keras.callbacks.Callback):
    def __init__(self, features, labels, batch_size=256):
        super().__init__()
        if not len(labels) or len(features) != len(labels):
            raise ValueError("Nonempty local validation data is required")
        self.features, self.labels, self.batch_size = features, labels, batch_size

    def on_epoch_end(self, epoch, logs=None):
        probabilities = np.concatenate([
            np.asarray(self.model(self.features[start:start + self.batch_size], training=False))
            for start in range(0, len(self.labels), self.batch_size)
        ])
        scores = classification_scores(self.labels, probabilities.argmax(axis=1))
        if logs is not None:
            logs["val_local_accuracy"] = scores["accuracy"]
            logs["val_local_macro_f1"] = scores["macro_f1"]
            logs["val_local_prayer_macro_f1"] = scores["prayer_macro_f1"]
