# Interactive Makkah scene

The five chapters are an artistic interpretation of the supplied reference clip. The dates, scale, terrain, and architectural changes are illustrative. The first chapter follows Islamic tradition.

## Rebuild the bundled files

From the repository root with Blender 4.3 and a writable output directory, run

```sh
out="$(mktemp -d)"
blender -b -t 2 --python-exit-code 1 -P tools/makkah/valley.py -- "$out"
blender -b -t 2 --python-exit-code 1 -P tools/makkah/masonry.py -- "$out"
blender -b -t 2 --python-exit-code 1 -P tools/makkah/build.py -- "$out"
cp "$out/makkah-stone.png" "$out/makkah-valley.png" "$out/makkah-banks.png" "$out/makkah.city" "$out/makkah.camera" core/images/src/commonMain/composeResources/files/
```

The ancient camp also uses the separately generated landscape `makkah-pass.png`. Its central pass faces the five-second camera. The renderer blends the photograph-style backdrop into the Blender ridges during rotation, leaving the foreground trails and camp in world coordinates. Rebuilding the Blender assets preserves this file.

The output directory also contains two editable Blender projects. Valley.blend holds the mountain mesh, dry wadi, loose rock, and sunlight. The two 4096 × 960 Cycles renders share a panoramic camera. The middle of the panorama looks down the wadi and the left and right edges meet behind the camera. Keep the floor and distant peaks in `makkah-valley.png` and the foreground ridges in `makkah-banks.png`. The banks are split at the image midpoint. Keep the channel clear at that seam. A level holdout clips the buried rock in the second pass so the distant range cannot cut holes in the banks. Both passes leave the sky transparent. In valley.py, channel() sets the winding gravel bed, relief() layers foothills, middle ridges and distant summits around the valley, and distance from the camera controls the dust haze. Keep the central terrace open for the animated construction. Makkah-City.blend holds the layout and camera rig. The app uses the transparent terrain render, building footprints and construction times, and the 973 camera samples exported from the 24 fps rig.

The shared Compose renderer in MakkahCity.kt projects each structure on the device. It supplies the stonework, scaffolding, crowds, arcades, clock, and animated lighting. The Blender layout alone previews the volumes and camera path. The foreground banks frame the camp and recede as the town grows. The terrain uses the same turn angle as the buildings, relative to the first Blender camera sample. A repeating image shader samples the skyline and opening valley. As the camp appears, the ground mesh covers the panorama’s channel from edge to edge. Keep the 448-pixel square at the bottom of the panorama starting at one-quarter of its width free of roads. The mesh samples this sand patch using the inverse of the street projection. Check the bends against nearby tents throughout a swipe, including intermediate angles. Tilting the camera moves the horizon. Check a full horizontal turn and a vertical drag at normal and high magnification. Check the empty valley, the first dust plume at 1.5 seconds, the cleared terrace at 5.5 seconds, house foundations at 6–9 seconds, and the sanctuary expansion at 12–14 seconds.

## Timing

The 40.5-second animation holds for three seconds at each of eight dates before stopping at the present day. Visitors keep walking during each break. Tap the displayed year to reveal the chapter controls. Choosing a chapter pauses playback and reveals its caption on taller screens. The five chapter stops are at 5, 10, 15, 19.5, and 40.5 seconds. Play at the final chapter restarts the journey. Manual pause preserves the remaining break. Camera samples store turns, elevation in radians, and projected scale relative to a 500-pixel tile. Keep the Kotlin duration and camera sample rate in sync with build.py.

## Check changes

Run PrayerLakeTest for playback, interpolation, and camera limits. Run PrayerLakeInteractionTest for Android chapter screenshots, rotation, and opening Prayer Now and the compass. The screenshots are written to app/build/outputs/lake.

The final orbit changes the camera framing independently of the light. The city follows the Home sky's local sunrise and Maghrib, including twilight and the sky preview override. Check era4.png and modern-night.png at the same camera angle. The clock uses the device's local time.

The outer settlement (D) uses simplified roofs and facades. The second arcade (G) grows around the first (A). The modern expansion clears nearby homes and moves both galleries outward. Edit building positions and the camera in build.py, then regenerate both data files together.

Pinch up to 10× in the loaded city. The fallback panorama stays at 3×. Ground markings are projected in world coordinates, so tracks, flagstones and slab joints rotate with the architecture. Pilgrim positions use a separate clock so pausing or accelerating the history does not accelerate the crowd. Both the north and south trails have opposing camel traffic on separate lines. Planted feet counter the body’s travel along the trail. The animals fade at the ends of each crossing without changing pace. In the camp, winding footpaths split around the sanctuary and give way to radial streets as the town grows. Select the ancient era and watch for at least a minute to check the stops, departures and route resets. Run MakkahMotionTest for caravan continuity, walking speed, circuit count, zoom anchoring and clock orientation.
