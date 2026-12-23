#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")/.."
dest=$(mktemp -d)
trap 'rm -rf "$dest"' EXIT
src=app/src/main/java/io/github/knowsbetteralex/midi
java -m jdk.compiler/com.sun.tools.javac.Main -source 17 -target 17 -encoding UTF-8 -d "$dest" "$src"/{Song,MidiFile,Instruments}.java tests/MidiTest.java
java -ea -cp "$dest" io.github.knowsbetteralex.midi.MidiTest
