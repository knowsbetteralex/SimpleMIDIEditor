package io.github.knowsbetteralex.midi;

import java.util.*;

final class Song {
    static final int LIMIT = 0x0fffffff;
    int ppq = 480, tail;
    final List<Lane> lanes = new ArrayList<>();
    final List<Event> events = new ArrayList<>();
    final TreeMap<Integer,Integer> tempos = new TreeMap<>();

    static final class Note {
        int start, length, pitch, velocity;
        Note(int start, int length, int pitch, int velocity) {
            this.start = start;
            this.length = length;
            this.pitch = pitch;
            this.velocity = velocity;
        }
        int end() { return start + length; }
        Note copy() { return new Note(start, length, pitch, velocity); }
    }

    static final class Lane {
        final int channel;
        int program;
        boolean mute;
        String name = "";
        final List<Note> notes = new ArrayList<>();
        Lane(int channel, int program) { this.channel = channel; this.program = program; }
        String instrument() { return channel == 9 ? "Drum Kit" : Instruments.GM[program]; }
        String title() { return name.isEmpty() ? instrument() : name; }
        Lane copy() {
            Lane l = new Lane(channel, program);
            l.mute = mute;
            l.name = name;
            for (Note n : notes) l.notes.add(n.copy());
            return l;
        }
    }

    // Immutable wire messages, without their delta times.
    static final class Event {
        final int tick, channel;
        final byte[] bytes;
        Event(int tick, int channel, byte[] bytes) {
            this.tick = tick;
            this.channel = channel;
            this.bytes = bytes;
        }
        int kind() { return bytes[0] & 0xf0; }
    }

    Song() { tempos.put(0, 500000); }
    Song copy() {
        Song s = new Song();
        s.ppq = ppq;
        s.tail = tail;
        s.events.addAll(events);
        s.tempos.putAll(tempos);
        for (Lane l : lanes) s.lanes.add(l.copy());
        return s;
    }

    Lane find(int ch) {
        for (Lane l : lanes) if (l.channel == ch) return l;
        return null;
    }
    Lane add(int ch, int program) {
        Lane l = new Lane(ch, program);
        lanes.add(l);
        return l;
    }
    void changeProgram(Lane lane, int program) {
        lane.program = program;
        events.removeIf(e -> e.channel == lane.channel &&
            (e.kind() == 0xc0 || (e.kind() == 0xb0 && (e.bytes[1] == 0 || e.bytes[1] == 32))));
    }
    void remove(Lane lane) {
        lanes.remove(lane);
        events.removeIf(e -> e.channel == lane.channel);
    }
    int bpm() { return Math.round(60000000f / tempos.get(0)); }
    int end() {
        int last = Math.max(tail, tempos.lastKey());
        for (Lane l : lanes) for (Note n : l.notes) last = Math.max(last, n.end());
        for (Event e : events) last = Math.max(last, e.tick);
        return Math.max(last, 1);
    }
    int patternEnd() {
        int bar = ppq * 4;
        return Math.min(LIMIT, ((end() + bar - 1) / bar) * bar);
    }

    // Integrate the tempo map in either direction for the transport.
    double position(double value, boolean fromMillis) {
        int tick = 0, us = tempos.get(0);
        double ms = 0;
        for (Map.Entry<Integer,Integer> e : tempos.entrySet()) {
            double next = ms + (e.getKey() - tick) * (double)us / (ppq * 1000.0);
            if (fromMillis ? next > value : e.getKey() > value) break;
            ms = next;
            tick = e.getKey();
            us = e.getValue();
        }
        return fromMillis ? tick + (value - ms) * ppq * 1000.0 / us
                          : ms + (value - tick) * us / (ppq * 1000.0);
    }
    static Song blank() {
        Song s = new Song();
        s.add(0, 0);
        return s;
    }
    static Song demo() {
        Song s = blank();
        s.tempos.put(0, 535714);
        Lane keys = s.lanes.get(0), bass = s.add(1,33), lead = s.add(2, 10), drums = s.add(9,0);
        int[][] chords = {{60,64,67,71},{57,60,64,67},{53,57,60,64},{55,59,62,69}};
        int[] melody = {76,79,83,81, 79,76,72,74, 76,72,69,72, 74,71,69,67};
        for (int b=0;b<4;b++) {
            int t = b*1920;
            for (int p : chords[b]) {
                keys.notes.add(new Note(t, 660, p, 78));
                keys.notes.add(new Note(t+840, 930, p, 64));
            }
            for (int j=0;j<4;j++) {
                lead.notes.add(new Note(t+j*480, j==3?400:300, melody[b*4+j], 76));
                bass.notes.add(new Note(t+j*480, 390, chords[b][0]-24+(j==3?7:0), 92));
                drums.notes.add(new Note(t+j*480, 120, j%2==0?36:38, 98));
                drums.notes.add(new Note(t+j*480+240, 90, 42, 62));
            }
        }
        return s;
    }
}
