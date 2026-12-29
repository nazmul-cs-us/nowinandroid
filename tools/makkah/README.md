# Interactive Makkah scene

The five chapters are an artistic interpretation of the supplied reference clip. The dates, scale, terrain, and architectural changes are illustrative. The first chapter follows Islamic tradition.

## Rebuild the bundled files

From the repository root with Blender 4.3 and a writable output directory, run

```sh
out="$(mktemp -d)"
blender -b -t 2 --python-exit-code 1 -P tools/makkah/valley.py -- "$out"
blender -b -t 2 --python-exit-code 1 -P tools/makkah/build.py -- "$out"
cp "$out/makkah-valley.png" "$out/makkah.city" "$out/makkah.camera" core/images/src/commonMain/composeResources/files/
```

The output directory also contains two editable Blender projects. Valley.blend holds the textured terrain, scattered rock, and sunlight. Makkah-City.blend holds the layout and camera rig. The app uses the transparent terrain render, building footprints and construction times, and the 973 camera samples exported from the 24 fps rig.

The shared Compose renderer in MakkahCity.kt projects each structure on the device. It supplies the stonework, scaffolding, crowds, arcades, clock, and animated lighting. The Blender layout alone previews the volumes and camera path. The baked mountain backdrop has limited parallax during rotation.

## Timing

The scene runs for 40.5 seconds. Tap the displayed year to reveal the chapter controls. Choosing a chapter pauses playback and reveals its caption on taller screens. The five chapter stops are at 5, 10, 15, 19.5, and 40.5 seconds. Playback from the last chapter restarts the sequence. Camera samples store turns, elevation in radians, and projected scale relative to a 500-pixel tile. Keep the Kotlin duration and camera sample rate in sync with build.py.

## Check changes

Run PrayerLakeTest for playback, interpolation, and camera limits. Run PrayerLakeInteractionTest for Android chapter screenshots, rotation, and opening the compass. The screenshots are written to app/build/outputs/lake.
