package io.github.knowsbetteralex.midi;

import android.media.*;
import java.io.*;
import static io.github.knowsbetteralex.midi.Song.*;

final class Transport {
    private final MainActivity host;
    private MediaPlayer player, audition;
    boolean loop;
    Transport(MainActivity host) { this.host=host; }
    boolean active() { return player!=null; }

    private MediaPlayer prepare(Song s,boolean preview) throws IOException {
        File file=new File(host.getCacheDir(),preview?"key.mid":"pattern.mid");
        try (FileOutputStream stream=new FileOutputStream(file)) { MidiFile.write(s,stream,true); }
        MediaPlayer mp=new MediaPlayer();
        try (FileInputStream in=new FileInputStream(file)) {
            mp.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
            mp.setDataSource(in.getFD());
            return mp;
        } catch (IOException|RuntimeException ex) {mp.release();throw ex;}
    }
    void stopPreview() {
        if (audition!=null) {audition.release();audition=null;}
    }
    void preview(Lane lane,int pitch,int velocity) {
        if (active()) return;
        stopPreview();
        Song s=new Song();
        s.add(lane.channel,lane.program).notes.add(new Note(0,320,pitch,velocity));
        try {
            audition=prepare(s,true);
            audition.setOnPreparedListener(mp->{if (mp==audition) mp.start();});
            audition.setOnCompletionListener(mp->{if (mp==audition) stopPreview();});
            audition.setOnErrorListener((mp,w,e)->{if (mp==audition) stopPreview();return true;});
            audition.prepareAsync();
        } catch (IOException|RuntimeException e) {stopPreview();}
    }
    void stop(boolean rewind) {
        host.root.removeCallbacks(clock);
        if (player!=null) {player.release();player=null;}
        if (rewind) host.cursor=0;
        host.refresh();
    }
    void play() {
        stopPreview();
        if (host.cursor>=host.extent) host.cursor=0;
        try {
            player=prepare(host.song,false);
            player.setLooping(loop);
            player.setOnPreparedListener(mp->{
                if (mp!=player) return;
                if (host.cursor!=0) mp.seekTo((int)host.song.position(host.cursor,false));
                mp.start();
                host.root.postDelayed(clock,60);
            });
            player.setOnCompletionListener(mp->{if (mp==player) stop(true);});
            player.setOnErrorListener((mp,w,e)->{if (mp==player) error();return true;});
            player.prepareAsync();
            host.refresh();
        } catch (IOException|RuntimeException e) {error();}
    }
    private void error() {
        stop(false);
        host.toast("Не удалось воспроизвести MIDI на этом устройстве");
    }
    private final Runnable clock=new Runnable() {
        @Override public void run() {
            if (player==null) return;
            try {
                double ms=player.getCurrentPosition();
                host.cursor=Math.max(0,Math.min(host.extent,(int)host.song.position(ms,true)));
                host.redraw(true);
                host.root.postDelayed(this,32);
            } catch (IllegalStateException ex) {error();}
        }
    };
}
