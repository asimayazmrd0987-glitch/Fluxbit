# Fluxbit 2.0 | Find a repeatable range

Use two Android phones to test whether the receiving phone can pick up a pattern in its local magnetic readings. Fluxbit varies the sender's processor load or vibration motor. Each mode may produce a small magnetic field. Some phone pairs may show no detectable effect even at the closest gap. The app cannot send information through Earth's magnetic field over long distances.

## Install and set up

1. Open **Fluxbit-2.0.apk** on both phones running Android 8.0 or newer. It uses the same application ID and signing certificate as the original Fluxbit test APK. The pulse timings have changed, so update both devices. If you allow installation from a file manager, turn that setting back off afterward.
2. Unplug both phones. Remove magnetic cases, keep clear of metal surfaces and speakers, and turn on airplane mode with Wi-Fi and Bluetooth off. The only app permission is vibration.
3. Select **Receive** on the phone with a working magnetometer. It should show a changing field reading and a sample rate of at least 10 Hz. Select **Send** on the other phone. Swap roles if needed.
4. Lay the phones flat, side by side, with a few millimeters between the nearest surfaces. Keep them still and avoid contact. On the receiver, tap **Placement** or **Set gap to begin**. Enter the estimated gap in whole millimeters and select the arrangement. This is a manual measurement. The app cannot determine the spacing of the internal components.

## Calibrate the pair

- Choose **Calibrate** and **CPU** on both phones. This takes 1 minute 28 seconds. Tap Start on both within one second. Leave both apps open. The first eight seconds measure background noise.
- If the phones are out of reach, choose **Schedule by clock** instead. Confirm the same UTC time on both devices. The clocks must already agree within one second. Cancel and retry if the times differ. The app uses no network clock.
- If the receiver recommends two letters, tap **Use pair for 1 bit**. On the sender, choose **1 bit** and set **Pair** to the same letters in order. The first represents 0 and the second represents 1.
- If there is **No clear pair**, try different ends of the phones at the same gap, reduce the gap, or switch roles. The receiver's **Range log** shows the strongest qualifying scan at the current gap for the selected source. Restore the physical arrangement yourself. A quiet frequency or a good scan alone does not establish a transfer.
- You can also try **Vibration** on both screens. A vibration scan takes 56 seconds. Use separate stable supports to reduce vibration transfer. System settings may suppress the motor. A vibrating phone can move its permanent magnets or the receiver, producing a signal unrelated to the changing electrical current.

## Send one bit

Select **1 bit** on both phones. Match the source, pair and **Per bit** setting. Choose **Random** on the sender for a blind trial. Start together. Write down the receiver's guess before tapping **Reveal bit**. A question mark indicates insufficient samples or a tie. Noise alone can produce a guess, including a correct one.

| Repeats | Active time per bit | Total for one bit | Total for 20 bits |
|---:|---:|---:|---:|
| 1 | 8 s | 16 s | 2 min 48 s |
| 3 | 24 s | 32 s | 8 min 8 s |
| 7 | 56 s | 1 min 4 s | 18 min 48 s |
| 15 | 2 min | 2 min 8 s | Single-bit mode only |
| 75 | 10 min | 10 min 8 s | Single-bit mode only |

Try 3 or 7 repeats for a faint signal. Longer runs can also worsen performance if the phones move, heat up or drift out of sync. **Stop if either phone feels hot.** Let the sender cool before repeating. Fluxbit checks for severe thermal status on Android 10 and newer. Leaving the app during a run cancels it.

## Measure range

1. Choose the same **20 bits**, pair, source and repeat count on both phones. The sender generates 20 new independent random bits. Start together. Leave the receiver untouched until it locks its guesses.
2. Tap **Reveal answer code** on the sender. Type all nine digits on the receiver, including leading zeros, then tap **Score and save**. The code carries the ground truth and control flag for comparison only after recording has finished. Two check digits catch many transcription and configuration errors. Double-check settings and the displayed bits manually.
3. At the same gap, collect **two active runs and one control**. On the sender only, open **Source** and choose the matching control. For example, use CPU control on the sender and keep CPU on the receiver. The control has the same timer and random bits with no requested pulses. If possible randomize the order and keep the receiving operator unaware of it.
4. The log flags a gap when every active run scores at least 15/20, every control scores 6–14/20, all runs have 20 usable guesses, and the minimum run counts are met. It groups results by series, gap, placement, source, frequency pair and repeats. Missing or conflicting results remain visible and prevent that group from qualifying.
5. Increase the gap in small steps. A possible sequence is 2, 5, 10, 20, 50 and 100 mm. These are test points, not performance estimates. Once results become unreliable, try an intermediate gap. Keep placement and settings fixed for a fair comparison. Repeat your best result on fresh data. For a new phone pair or environment, use **Start new series** in the log.

**Interpretation.** The displayed range is the farthest entered gap that meets this screening rule in the current series. It is not a physical maximum or evidence for a specific mechanism. A prespecified 20-bit test scores at least 15 matches by chance about 2.07% of the time. The per-run probability assumes independent random truth and excludes missing guesses. It does not correct for trying multiple placements, distances or settings. Report all attempts. Mechanical motion, shared interference and timing can all affect the result.

## Save your measurements

- **Save readings as CSV** exports sensor samples for the most recent receiver run. Save before leaving that result. For a 20-bit run, score first to include the true bits and control status. Choose a local folder for offline storage.
- **Range log → Export all series as CSV** includes calibration summaries and scored 20-bit runs, including earlier series. The screen shows the latest 30 individual entries in the current series and grouped results. Single-bit practice runs do not count toward range.
- The receiver saves setup and summaries in private app storage. Raw samples are held in memory. Clearing app storage or uninstalling deletes local history. Fluxbit has no microphone, location, camera or internet permission.

## Measurement details

The app requests 125 samples per second, preferring uncalibrated three-axis magnetic data. The live chart centers each axis separately. Each 8-second block uses the middle 6 seconds to tolerate different start times. A block needs at least 60 readings, no gap over 250 ms and a mean sample rate at least 2.2 times each tested frequency. The displayed spectrum covers 0.5 Hz to the lower of 50 Hz or that rate limit, in 1/6 Hz increments.

CPU calibration tests 0.5, 1, 2, 2.5, 4, 5, 10, 12.5, 25 and 50 Hz. Vibration uses the first six. Calibration compares each pilot with the larger of the quiet tone amplitude and local spectral backgrounds. Both selected tones need at least 2.5× contrast. The app maximizes the weaker contrast and avoids pairs with frequency ratios of 3, 5 and 7. A pilot can still be a noise peak.

The detector removes a linear trend, applies a Hann window and uses sine and cosine matched filters on actual sensor timestamps. It estimates stationary interference from the quiet block, subtracts a reduced complex reference and weights evidence against nearby frequencies. It reverses the pulse phase every other repetition and compensates before summing the three-axis complex measurements. Strong majority votes can correct isolated corrupted repetitions. A majority of usable repeats is required. Displayed contrasts are heuristics. The single-bit plot shows the first repeat before reference subtraction.

The CPU sender uses at most three background-priority workers during a visible run. Android can change actual CPU load and motor timing. Neither the requested pulse frequency nor the sender's display proves that a field was generated.

## Build and test

Open this project in Android Studio with JDK 17, Android SDK 35 and Gradle 8.9. Run the Robolectric test using the IDE or `gradle :app:testDebugUnitTest`. The test simulates sender and receiver screens, scheduling, score entry, log grouping, CSV output and cancellation. For a direct Linux SDK build, set ANDROID_HOME and run `./build.sh` with JDK 17, zip, Android platform 35 and build-tools 35.0.0. This creates a separate local test key. A self-built APK with another key cannot update the supplied signed build. Export logs before uninstalling.

Run the deterministic signal-processing tests with a JDK from the project root.

```bash
mkdir -p test-classes
javac -d test-classes app/src/main/java/lab/fluxbit/{Detector,Protocol,RangeBook}.java test/DetectorTest.java
java -cp test-classes lab.fluxbit.DetectorTest
```

All software tests use simulated inputs. Actual detection and range require physical measurements.
