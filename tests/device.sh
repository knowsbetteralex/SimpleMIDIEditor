#!/usr/bin/env bash
set -euo pipefail
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w io.github.knowsbetteralex.midi.test/io.github.knowsbetteralex.midi.SmokeTest | tee /tmp/instrumentation.txt
adb logcat -d -s SimpleMIDI:I AndroidRuntime:E MediaPlayer:E
grep -q MIDI_SMOKE_OK /tmp/instrumentation.txt
