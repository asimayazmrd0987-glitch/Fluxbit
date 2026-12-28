# Fluxbit • Two-phone magnetic experiment

Fluxbit tests whether a nearby Android phone can detect changes in the local magnetic field when another phone varies its electrical load. A recording can also pick up motion in a static field, nearby electronics or the receiver’s own current. The app cannot communicate through Earth's field over long distances.

## First bit in 10 seconds

1. Install the same Fluxbit APK on two Android 8.0 or newer phones. If Android prompts you, allow the app you used to open the file to install this APK, then turn that setting back off. For a local-only test use airplane mode, turn off Wi-Fi and Bluetooth, unplug chargers, and remove any magnetic cases and mounts.
2. Open **Receive** on the phone with a working compass. Wait for the graph and a rate of at least 10 Hz. If the phone lacks a sensor, swap roles.
3. On the other phone choose **Send → CPU → 1 bit → Random**. A manually selected 0 or 1 is useful for setup. CPU mode briefly varies processor load, which may produce a measurable change in the field around the battery or power traces. Stop if the phone gets hot.
4. Lay the phones flat and still, edges a few millimeters apart without touching. Try different ends or rotate one phone **between** runs. Magnetometer and power component locations vary by device. Keep away from magnetic objects, metal tables and power cables.
5. Tap both **Start** buttons within a second of each other. Keep both apps visible and hands away until the trial finishes. No clock synchronization or pairing is required.
6. Record the receiver's guess, then tap **Reveal bit** on the sender. Save the CSV before starting another run. A single match can happen half the time by chance.

**Vibration** is an optional second pulse source. System settings may suppress the motor. Place phones on separate, stable supports to minimize movement of the receiver. Motion near a permanent magnet can produce large changes in the measured field. Even a successful vibration test cannot by itself establish a magnetic transmission mechanism.

## Test whether the effect repeats

- Choose a placement and pulse source before collecting results. Select **20 bits** on both devices. A run takes 3 minutes 20 seconds. The sender picks independent random bits. Record the guesses before revealing the sender's sequence. Enter it on the receiver and tap **Score blind test**.
- Run **Control** on the sender with the same setup and 20 new random bits. Control runs have the same timer but no intentional pulses. Repeat the active mode with devices farther apart. Keep all runs, including misses. If possible have a second person choose control or active mode without telling the receiver operator.
- In one preselected 20-bit run with all readings available, random guessing gives 15 or more matches about 2.07% of the time. The displayed probability is for one run with independent random bits. It excludes missing guesses. Report missing counts. Repeatedly trying different positions and keeping the best score inflates the apparent evidence.
- Look for consistent performance on fresh runs that falls toward chance in controls and with increased separation. If scores stay near chance, report no detectable effect for that setup. Even repeatable results require checking mechanical movement, timing artifacts and other local interference.

## What is measured

Each 10-second slot starts with 2 seconds of quiet, followed by 8 seconds of alternating activity at 50% duty. Bit 0 uses 1 Hz, bit 1 uses 2.5 Hz. CPU mode uses up to three background-priority worker threads while the screen is active. Phones can throttle, suppress or delay the requested pulses. Leaving the app during a run cancels it.

The receiver requests 125 samples per second, preferring the uncalibrated magnetometer and falling back to the calibrated one. Actual rates vary. The main graph centers each axis separately over four seconds and scales them together. The large value is the magnitude of the three reported components, which can include sensor bias.

Only readings from seconds 3 through 9 of each slot enter the detector. It removes a linear trend on each axis, applies a Hann window and evaluates Fourier components at actual sample times. The amplitude is the root sum of squares of the three axis peak amplitudes in microteslas. The larger of the two target amplitudes determines the guess. A tie, fewer than 60 samples or a gap above 250 ms produces a question mark. The heuristic “distinct” flag requires a peak above twice both the competing amplitude and the median amplitude at 0.5, 1.5, 2, 3, 3.5 and 4 Hz. This flag does not change the guess or remove weak trials from the score.

For a single bit, scroll down on the result to see a spectrum from 1 Hz to at most 50 Hz, limited by the sample rate. The app computes the discrete Fourier sum directly on a 1/6 Hz grid to accommodate irregular sample intervals. Sensor filtering and aliasing can affect the spectrum. A peak alone does not identify its source.

**CSV** includes the phone's wall-clock start in Unix milliseconds, monotonic elapsed milliseconds, X/Y/Z in µT, 1-based slot, guess, target amplitudes, nearby-bin median, distinct flag, manually entered reference bit if scored, and sensor type (14 uncalibrated, 2 calibrated). Metrics repeat for each sample in a slot. An entirely missing slot has no rows. Record the sender mode, placement, distance and phone models separately.

## Privacy and build

The only requested permission is VIBRATE. There is no network, microphone, camera or location access. Readings stay in memory unless you use Android's document picker to export CSV. Choose a local folder for offline storage.

Open the project in Android Studio using JDK 17 and Gradle 8.9 with Android SDK 35. Alternatively, on Linux with a JDK, zip, Android platform 35 and build-tools 35.0.0 installed, set ANDROID_HOME and run `./build.sh`. The script creates a local test signing key outside the project. Use a separate release key for distribution. A rebuild with a different key requires uninstalling the previous test APK first. The supplied APK is signed as a test build.

Run the standalone detector checks from the project root with a JDK.

```sh
mkdir -p test-classes
javac -d test-classes app/src/main/java/lab/fluxbit/Detector.java test/DetectorTest.java
java -cp test-classes DetectorTest
```

The test exercises synthetic data only. A successful simulation does not demonstrate signal transfer between physical devices.

The Robolectric test in `app/src/test` runs against a simulated Android 15 framework with a mock magnetic sensor. It checks both roles, control timing, decoding, preparing a CSV, cancellation, and missing data in a 20-bit run. Run it in Android Studio or use `gradle :app:testDebugUnitTest` with Gradle 8.9.
