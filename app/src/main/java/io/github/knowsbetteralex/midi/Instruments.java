package io.github.knowsbetteralex.midi;

final class Instruments {
    static final String[] GM = (
        "Grand Piano|Bright Piano|Electric Grand|Honky-tonk|E. Piano 1|E. Piano 2|Harpsichord|Clavinet|"+
        "Celesta|Glockenspiel|Music Box|Vibraphone|Marimba|Xylophone|Tubular Bells|Dulcimer|"+
        "Drawbar Organ|Percussive Organ|Rock Organ|Church Organ|Reed Organ|Accordion|Harmonica|Tango Accordion|"+
        "Nylon Guitar|Steel Guitar|Jazz Guitar|Clean Guitar|Muted Guitar|Overdrive Guitar|Distortion Guitar|Guitar Harmonics|"+
        "Acoustic Bass|Finger Bass|Pick Bass|Fretless Bass|Slap Bass 1|Slap Bass 2|Synth Bass 1|Synth Bass 2|"+
        "Violin|Viola|Cello|Contrabass|Tremolo Strings|Pizzicato|Harp|Timpani|"+
        "Strings 1|Strings 2|Synth Strings 1|Synth Strings 2|Choir Aahs|Voice Oohs|Synth Voice|Orchestra Hit|"+
        "Trumpet|Trombone|Tuba|Muted Trumpet|French Horn|Brass Section|Synth Brass 1|Synth Brass 2|"+
        "Soprano Sax|Alto Sax|Tenor Sax|Baritone Sax|Oboe|English Horn|Bassoon|Clarinet|"+
        "Piccolo|Flute|Recorder|Pan Flute|Bottle|Shakuhachi|Whistle|Ocarina|"+
        "Square Lead|Saw Lead|Calliope|Chiff|Charang|Voice Lead|Fifths|Bass + Lead|"+
        "New Age|Warm Pad|Polysynth|Choir Pad|Bowed Pad|Metallic Pad|Halo Pad|Sweep Pad|"+
        "Rain|Soundtrack|Crystal|Atmosphere|Brightness|Goblins|Echoes|Sci-Fi|"+
        "Sitar|Banjo|Shamisen|Koto|Kalimba|Bagpipe|Fiddle|Shanai|"+
        "Tinkle Bell|Agogo|Steel Drums|Woodblock|Taiko|Melodic Tom|Synth Drum|Reverse Cymbal|"+
        "Fret Noise|Breath|Seashore|Bird Tweet|Phone|Helicopter|Applause|Gunshot").split("\\|");
    static final String[] DRUMS = ("Kick 2|Kick|Stick|Snare|Clap|Snare 2|Tom L|Hat C|Tom 2|Hat P|Tom 3|Hat O|Tom 4|Tom 5|Crash|Tom H|Ride|China|Bell|Tamb|Splash|Cowbell|Crash 2|Vibra|Ride 2|Bongo H|Bongo L|Mute C|Conga H|Conga L|Timb H|Timb L|Agogo H|Agogo L|Cabasa|Maraca|Whist S|Whist L|Guiro S|Guiro L|Claves|Block H|Block L|Cuica M|Cuica O|Tri M|Tri O").split("\\|");
    static final String[] NAMES = {"C","C#","D","D#","E","F","F#","G","G#","A","A#","B"};
    static String label(int pitch, boolean drums) {
        if (drums && pitch>=35 && pitch<=81) return DRUMS[pitch-35];
        return NAMES[pitch%12]+(pitch/12-1);
    }
}
