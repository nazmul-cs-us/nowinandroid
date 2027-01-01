# Interactive Makkah scene

The five chapters are an artistic interpretation of the supplied reference clip. The dates, scale, terrain, and architectural changes are illustrative. The first chapter follows Islamic tradition.

## Rebuild the bundled files

From the repository root with Blender 4.3 and a writable output directory, run

```sh
out="$(mktemp -d)"
blender -b -t 2 --python-exit-code 1 -P tools/makkah/pass.py -- "$out"
blender -b -t 2 --python-exit-code 1 -P tools/makkah/masonry.py -- "$out"
blender -b -t 2 --python-exit-code 1 -P tools/makkah/build.py -- "$out"
cp "$out/makkah-stone.png" "$out/makkah-pass.mesh" "$out/makkah-pass.png" "$out/makkah.city" "$out/makkah.camera" core/images/src/commonMain/composeResources/files/
```

Open `Hijaz-Pass.blend` to inspect the generated relief and packed material. Blender's bundled NumPy builds four staggered ranges around a winding wash. The generator traces sunlight across the height field, bakes the shadows and distance haze into the material, then filters the relief for the 512 × 53 mobile mesh. Rows are closer together near the camera to preserve the shape of the foreground slopes. Changing the relief requires regenerating both files. The app adds a night tint.

The first two chapters illustrate occasional visits through the entrance. The dates represent narrative stops and do not establish a historical cutoff for permitted access. Routine entry is excluded from modern crowd paths. The clock tower begins construction at the 2010 chapter.

The app reads the inward faces of this mesh from `makkah-pass.mesh`. WAD1 contains two little-endian unsigned 16-bit counts for columns and rows, followed by crest-to-floor columns. Each vertex stores signed 16-bit XYZ in decimetres and unsigned 16-bit UV normalized to the texture dimensions. The final row converges at the Kaaba, with the nearest 64 metres level for the camp. The renderer projects this surface throughout the orbit, including under the tents and streets. It uses `makkah-pass.png` as the surface texture. The outer slopes are only visible in Blender.

The pass and camp use the same camera scale, origin and rotation. Inspect the wash during the approach to check that its stones stay put as the walls rise. `Makkah-City.blend` holds the layout and the 24 fps camera rig. The app supplies the stonework, scaffolding, crowds, arcades, clock and time-of-day tint.

Verify a full horizontal turn, a vertical drag and pinch zoom at the camp. Check the first dust plume at 1.5 seconds, the cleared terrace at 5 seconds, house foundations at 6–9 seconds, and the sanctuary expansion at 12–14 seconds.

## Timing

The 40.5-second animation holds for three seconds at each of eight dates before stopping at the present day. Visitors keep walking during each break. Tap the displayed year to reveal the chapter controls. Choosing a chapter pauses playback and reveals its caption on taller screens. The five chapter stops are at 5, 10, 15, 19.5, and 40.5 seconds. Play at the final chapter restarts the journey. Manual pause preserves the remaining break. Camera samples store turns, elevation in radians, and projected scale relative to a 500-pixel tile. Keep the Kotlin duration and camera sample rate in sync with build.py.

## Check changes

Run PrayerLakeTest for playback, interpolation, and camera limits. Run PrayerLakeInteractionTest for Android chapter screenshots, rotation, and opening Prayer Now and the compass. The screenshots are written to app/build/outputs/lake.

The final orbit changes the camera framing independently of the light. The city follows the Home sky's local sunrise and Maghrib, including twilight and the sky preview override. Check era4.png and modern-night.png at the same camera angle. The clock uses the device's local time.

The outer settlement (D) uses simplified roofs and facades. The second arcade (G) grows around the first (A). The modern expansion clears nearby homes and moves both galleries outward. Edit building positions and the camera in build.py, then regenerate both data files together.

Pinch up to 10× in the loaded city. The fallback panorama stays at 3×. Ground markings are projected in world coordinates, so tracks, flagstones and slab joints rotate with the architecture. Pilgrim positions use a separate clock so pausing or accelerating the history does not accelerate the crowd. Both the north and south trails have opposing camel traffic on separate lines. Planted feet counter the body’s travel along the trail. The animals fade at the ends of each crossing without changing pace. In the camp, winding footpaths split around the sanctuary and give way to radial streets as the town grows. Select the ancient era and watch for at least a minute to check the stops, departures and route resets. Run MakkahMotionTest for caravan continuity, walking speed, circuit count, zoom anchoring and clock orientation.
