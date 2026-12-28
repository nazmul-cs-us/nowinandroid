# Cat petting on Home

The existing cat in the AI Suggested tile responds to two styles of petting. Touch the cat briefly, then move back and forth across it without lifting your finger. Slow strokes settle the cat. Short, brisk rubs make it open its eyes, follow the finger more closely and flick its tail.

## Inference

The shared Kotlin implementation runs offline on Android and Apple platforms. The gesture handler leaves fast initial swipes and vertical scrolling to Home. It samples horizontal movement of at least 9 dp with a minimum interval of 95 ms. Taps and holds retain their existing responses.

After three accepted movements in one touch, the network uses up to five recent movements to predict a playful rub. Its inputs are horizontal travel in dp/s, direction changes per second and mean absolute movement in dp. The continuous score blends the pose, while a score of 0.7 or higher announces “Playful” through accessibility. Lifting the finger discards the movement history. No touch data is transmitted, saved to disk or used for online training.

## Reproduce the model

Run from the repository root with Python, NumPy and scikit-learn. The reference export used NumPy 2.3.5 and scikit-learn 1.8.0.

```sh
OPENBLAS_NUM_THREADS=1 python training/cat_petting/train.py
./gradlew :core:components:testDebugUnitTest --tests '*CatPettingModelTest'
```

The script generates short touchscreen trajectories with varying reach, timing, sample rate, position noise and coalescing. The class comes from the simulated motion profile. Each trajectory contributes at most one window. The training and validation sets use different seeds. The export folds normalization into the weights of a six-unit hidden layer, producing the same 31 parameters in `cat-petting-v1.json` and the offline fallback in `PettingWeights.kt`. The app does not need a Python or ML runtime.

The reference run trained on 8,768 synthetic windows. At the app's 0.7 cutoff, a separate simulation (seed 1534, 4,000 traces, 3,488 with enough accepted movements) identified 1,891 of 2,000 gentle strokes and 1,194 of 1,488 playful rubs. Those results cover classification after gesture capture. They do not measure whether a user successfully started petting or how accurately the model works on real devices. Verify with real touch input at different screen densities and refresh rates before drawing those conclusions.

## Optional CDN download

The Android and Apple storage screens list **Cat Petting Model** under **On-device AI** when the catalog includes `model_cat_petting`. Home reads the cached model without starting a network request. Removing the download or encountering an incompatible file restores the built-in model. Each gesture uses one set of weights until the finger lifts.

Run these checks from the repository root.

```sh
python scripts/test_publish_cat_petting.py
python scripts/publish_cat_petting.py
```

To publish from an environment with access to the project's Cloudflare R2 bucket and public CDN, run `python scripts/publish_cat_petting.py --publish`. The publisher reads the current R2 manifest, creates `models/cat_petting/cat-petting-v1.json` and verifies its public bytes before a conditional catalog update. It checks public catalog availability before updating the two local manifest snapshots. Retry if another release changed the manifest concurrently. An existing model with different bytes requires a new versioned key.
