#!/usr/bin/env bash
set -euo pipefail
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
# Let the fresh AVD finish its first-boot configuration before launching the activity.
if [[ -n "${GITHUB_ACTIONS:-}" ]]; then
    adb shell wm dismiss-keyguard
    sleep 12
fi
timeout 90s adb shell am instrument -w io.github.knowsbetteralex.midi.test/io.github.knowsbetteralex.midi.SmokeTest | tee /tmp/instrumentation.txt
adb logcat -d -s SimpleMIDI:I AndroidRuntime:E MediaPlayer:E ActivityTaskManager:I WindowManager:W
if [[ -n "${GITHUB_ACTIONS:-}" ]]; then
    for shot in ChannelRack PianoRoll; do
        adb exec-out run-as io.github.knowsbetteralex.midi cat "files/$shot.png" > "$shot.png"
    done
fi
grep -q MIDI_SMOKE_OK /tmp/instrumentation.txt
