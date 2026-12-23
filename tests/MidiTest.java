package io.github.knowsbetteralex.midi;

import java.io.*;
import java.util.*;
import javax.sound.midi.*;
import static io.github.knowsbetteralex.midi.Song.*;

public class MidiTest {
    static byte[] encode(Song song, boolean listen) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        MidiFile.write(song,buf,listen);
        return buf.toByteArray();
    }
    static Song read(byte[] b) throws IOException {
        return MidiFile.read(new ByteArrayInputStream(b));
    }
    static void reject(byte[] b) {
        try { read(b); throw new AssertionError("Invalid input accepted"); }
        catch (IOException expected) {}
    }
    public static void main(String[] args) throws Exception {
        assert Instruments.GM.length==128 && Instruments.DRUMS.length==47;
        Song s = demo();
        s.lanes.get(0).name="Пианино";
        s.tempos.put(1920,600000);
        s.events.add(new Event(100,0,new byte[]{(byte)176,64,127}));
        s.events.add(new Event(200,0,new byte[]{(byte)224,32,63}));
        s.events.add(new Event(300,0,new byte[]{(byte)192,22}));
        s.events.add(new Event(400,-1,new byte[]{-1,6,1,65}));
        s.find(1).mute=true;
        byte[] file=encode(s,false);
        Sequence sequence = MidiSystem.getSequence(new ByteArrayInputStream(file));
        assert sequence.getTracks().length==5 && sequence.getTickLength()==s.end();
        Song r = read(file);
        assert r.tempos.equals(s.tempos) && r.ppq==480;
        assert r.events.size()==4 && r.find(0).name.equals("Пианино");
        assert read(encode(s,true)).find(1)==null && r.find(1)!=null;
        for (Lane l : s.lanes) {
            l.notes.sort(Comparator.comparingInt(n->n.start));
            Lane other=r.find(l.channel);
            assert l.program==other.program && l.notes.size()==other.notes.size();
            for (int i=0;i<l.notes.size();i++) {
                Note n=l.notes.get(i), m=other.notes.get(i);
                assert n.pitch==m.pitch && n.start==m.start && n.velocity==m.velocity && n.length==m.length;
            }
        }
        assert Math.abs(s.position(2400,false)-2742.856)<1e-4;
        for (int i=0;i<7680;i+=43) assert Math.abs(s.position(s.position(i,false),true)-i)<1e-5;
        Song copy=r.copy();
        copy.changeProgram(copy.find(0),25);
        copy.find(0).notes.get(0).pitch++;
        assert copy.events.size()==3 && r.events.size()==4;
        assert copy.find(0).notes.get(0).pitch!=r.find(0).notes.get(0).pitch;
        byte[] format0 = {77,84,104,100,0,0,0,6,0,0,0,1,0,96,77,84,114,107,0,0,0,19,
            0,-112,60,92,96,60,0,0,60,72,48,60,0,0,-55,0,0,-1,47,0};
        // Count payload bytes directly to keep the fixture self-contained.
        format0[21]=(byte)(format0.length-22);
        Song f=read(format0);
        assert f.ppq==96 && f.lanes.size()==2 && f.find(0).notes.get(1).length==48;
        assert read(encode(f,false)).find(0).notes.get(0).length==96;
        for (int n=0;n<format0.length;n++) reject(Arrays.copyOf(format0,n));
        format0[12]=-1;
        reject(format0);
        System.out.println("OK: SMF 0/1, GM, tempo map, events, mute, undo snapshot, malformed input");
    }
}
