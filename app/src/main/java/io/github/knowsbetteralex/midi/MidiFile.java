package io.github.knowsbetteralex.midi;

import java.io.*;
import java.util.*;
import static java.nio.charset.StandardCharsets.UTF_8;
import static io.github.knowsbetteralex.midi.Song.*;

final class MidiFile {
    private static final int HEADER = 0x4d546864, TRACK = 0x4d54726b;
    private static final int MAX_BYTES = 8*1024*1024, MAX_EVENTS = 200000;

    private static IOException invalid() { return new IOException("Повреждённый или слишком большой MIDI"); }
    private static int vlq(DataInputStream in) throws IOException {
        int n = 0;
        for (int i=0;i<4;i++) {
            int b = in.readUnsignedByte();
            n = (n<<7) | (b&127);
            if (b<128) return n;
        }
        throw invalid();
    }
    private static void vlq(OutputStream out, int value) throws IOException {
        if (value<0 || value>LIMIT) throw invalid();
        for (int shift=21;shift>0;shift-=7)
            if ((value>>shift)!=0) out.write(128 | ((value>>shift)&127));
        out.write(value&127);
    }
    private static byte[] block(DataInputStream in, int len) throws IOException {
        if (len<0 || len>MAX_BYTES || len>in.available()) throw invalid();
        byte[] bytes = new byte[len];
        in.readFully(bytes);
        return bytes;
    }
    private static byte[] message(int status, int type, byte[] payload) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        buf.write(status);
        if (type>=0) buf.write(type);
        vlq(buf,payload.length);
        buf.write(payload);
        return buf.toByteArray();
    }
    static Song read(InputStream source) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        byte[] chunk = new byte[16384];
        for (int n;(n=source.read(chunk))!=-1;) {
            if (buf.size()+n>MAX_BYTES) throw invalid();
            buf.write(chunk,0,n);
        }
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(buf.toByteArray()));
        if (in.readInt()!=HEADER || in.readInt()!=6) throw invalid();
        int fmt = in.readUnsignedShort(), count = in.readUnsignedShort(), ppq = in.readUnsignedShort();
        if (fmt>1 || ppq==0 || ppq>=32768) throw new IOException("Поддерживаются MIDI 0 и 1 с делением PPQ");
        if (count==0 || count>1024 || (fmt==0 && count!=1)) throw invalid();
        Song s = new Song();
        s.ppq = ppq;
        int budget = MAX_EVENTS;
        for (int i=0;i<count;i++) {
            if (in.readInt()!=TRACK) throw invalid();
            DataInputStream tr = new DataInputStream(new ByteArrayInputStream(block(in,in.readInt())));
            Map<Integer,Deque<Note>> active = new HashMap<>();
            int tick=0, running=0;
            String name="";
            boolean hasEnd=false;
            while (tr.available()>0) {
                if (--budget<0) throw invalid();
                tick += vlq(tr);
                if (tick>LIMIT) throw invalid();
                int st = tr.readUnsignedByte(), a=-1;
                if (st<128) {
                    if (running==0) throw invalid();
                    a=st;
                    st=running;
                } else running = st<240 ? st : 0;
                if (st==255 || st==240 || st==247) {
                    int type = st==255 ? tr.readUnsignedByte() : -1;
                    byte[] data = block(tr,vlq(tr));
                    if (type==47) {
                        hasEnd=true;
                        s.tail=Math.max(s.tail,tick);
                        break;
                    } else if (type==81) {
                        if (data.length!=3) throw invalid();
                        int us = (data[0]&255)*65536+(data[1]&255)*256+(data[2]&255);
                        if (us==0) throw invalid();
                        s.tempos.put(tick,us);
                    } else if (type==3) {
                        name=new String(data,0,Math.min(data.length,256),UTF_8).trim();
                    } else s.events.add(new Event(tick,-1,message(st,type,data)));
                    continue;
                }
                if (st>=240) throw invalid();
                int ch=st&15, kind=st&240;
                Lane lane=s.find(ch);
                if (lane==null) {
                    lane=s.add(ch,0);
                    lane.name=name;
                }
                if (a<0) a=tr.readUnsignedByte();
                boolean single=kind==192 || kind==208;
                int b=single?0:tr.readUnsignedByte();
                if (a>=128 || b>=128) throw invalid();
                int key = ch*128+a;
                if (kind==144 && b!=0) {
                    Note n = new Note(tick,1,a,b);
                    active.computeIfAbsent(key,k->new ArrayDeque<>()).add(n);
                    lane.notes.add(n);
                } else if (kind==128 || kind==144) {
                    Deque<Note> queue = active.get(key);
                    if (queue!=null && !queue.isEmpty()) {
                        Note n = queue.removeFirst();
                        n.length=Math.max(1,tick-n.start);
                    }
                } else if (kind==192 && tick==0) lane.program=a;
                else s.events.add(new Event(tick,ch,single ? new byte[]{(byte)st,(byte)a}
                    : new byte[]{(byte)st,(byte)a,(byte)b}));
            }
            if (!hasEnd) throw invalid();
            for (Deque<Note> q : active.values()) for (Note n : q) n.length=Math.max(1,tick-n.start);
        }
        if (s.end()>LIMIT) throw invalid();
        if (s.lanes.isEmpty()) s.add(0,0);
        return s;
    }

    private static void track(DataOutputStream out, List<Event> events, int end) throws IOException {
        events.sort(Comparator.comparingInt(e->e.tick)); // Stable for simultaneous messages.
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        int prev=0;
        for (Event e : events) {
            vlq(buf,e.tick-prev);
            buf.write(e.bytes);
            prev=e.tick;
        }
        vlq(buf,end-prev);
        buf.write(new byte[]{-1,47,0});
        out.writeInt(TRACK);
        out.writeInt(buf.size());
        buf.writeTo(out);
    }
    static void write(Song s, OutputStream dest, boolean playback) throws IOException {
        DataOutputStream out = new DataOutputStream(dest);
        int end=playback ? s.patternEnd() : s.end();
        int count=1;
        for (Lane l : s.lanes) if (!playback || !l.mute) count++;
        out.writeInt(HEADER);
        out.writeInt(6);
        out.writeShort(1);
        out.writeShort(count);
        out.writeShort(s.ppq);
        List<Event> list = new ArrayList<>();
        for (Map.Entry<Integer,Integer> t : s.tempos.entrySet()) {
            int us=t.getValue();
            list.add(new Event(t.getKey(),-1,new byte[]{-1,81,3,(byte)(us>>16),(byte)(us>>8),(byte)us}));
        }
        for (Event e : s.events) if (e.channel<0) list.add(e);
        track(out,list,end);
        for (Lane l : s.lanes) {
            if (playback && l.mute) continue;
            list.clear();
            int ch = l.channel;
            if (!l.name.isEmpty()) list.add(new Event(0,ch,message(255,3,l.name.getBytes(UTF_8))));
            for (Event e : s.events) if (e.channel==ch) list.add(e);
            list.add(new Event(0,ch,new byte[]{(byte)(192+ch),(byte)l.program}));
            // All releases must precede retriggers on the same tick.
            for (Note n : l.notes)
                list.add(new Event(n.end(),ch,new byte[]{(byte)(128+ch),(byte)n.pitch,0}));
            for (Note n : l.notes)
                list.add(new Event(n.start,ch,new byte[]{(byte)(144+ch),(byte)n.pitch,(byte)n.velocity}));
            track(out,list,end);
        }
        out.flush();
    }
}
