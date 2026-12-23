package io.github.knowsbetteralex.midi;

import android.graphics.*;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.*;
import static io.github.knowsbetteralex.midi.Skin.*;
import static io.github.knowsbetteralex.midi.Song.*;

final class RackRow extends View {
    final MainActivity host;
    final Lane lane;
    final float d;
    final TextPaint p=new TextPaint(Paint.ANTI_ALIAS_FLAG);
    final int last, high, low;
    float split;

    RackRow(MainActivity host,Lane lane,int last) {
        super(host);
        this.host=host;
        this.lane=lane;
        this.last=last;
        d=getResources().getDisplayMetrics().density;
        int hi=0,lo=127;
        for (Note n: lane.notes) { hi=Math.max(n.pitch,hi); lo=Math.min(n.pitch,lo); }
        high=hi; low=lo;
        setContentDescription(lane.title()+", MIDI "+(lane.channel+1));
        gestures=new GestureDetector(host,new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) { return true; }
            @Override public void onLongPress(MotionEvent e) { host.laneMenu(lane); }
            @Override public boolean onSingleTapUp(MotionEvent e) {
                if (e.getX()<42*d) host.mute(lane);
                else if (e.getX()<split) host.instrument(lane);
                else performClick();
                return true;
            }
        });
        setOnClickListener(v->host.openRoll(lane));
    }
    private final GestureDetector gestures;
    @Override public boolean onTouchEvent(MotionEvent e) {
        gestures.onTouchEvent(e);
        return true;
    }

    @Override protected void onDraw(Canvas c) {
        float w=getWidth(), h=getHeight(), y=h/2, right=w-10*d;
        split=Math.min(w*.49f,190*d);
        int color=color(lane.channel);
        p.setColor(isPressed()?BUTTON:PANEL);
        c.drawRoundRect(3*d,2*d,w-3*d,h-2*d,8*d,8*d,p);
        p.setColor(BASE);
        c.drawCircle(22*d,y,9*d,p);
        p.setColor(lane.mute?BUTTON:GREEN);
        c.drawCircle(22*d,y,5.5f*d,p);
        p.setColor(BUTTON);
        c.drawRoundRect(42*d,9*d,split-5*d,h-9*d,5*d,5*d,p);
        p.setColor(color);
        c.drawRoundRect(42*d,10*d,45*d,h-10*d,d,d,p);
        p.setFakeBoldText(true);
        p.setTextSize(13*d);
        p.setColor(INK);
        float room=Math.max(0,split-65*d);
        c.drawText(TextUtils.ellipsize(lane.title(),p,room,TextUtils.TruncateAt.END).toString(),53*d,y-2*d,p);
        p.setFakeBoldText(false);
        p.setTextSize(10*d);
        p.setColor(HINT);
        String detail=String.format(java.util.Locale.ROOT,"%02d  ·  ",lane.channel+1)
            +(lane.name.isEmpty()?lane.notes.size()+" нот":lane.instrument());
        c.drawText(TextUtils.ellipsize(detail,p,room,TextUtils.TruncateAt.END).toString(),53*d,y+14*d,p);
        float left=split+2*d, width=right-left;
        int blocks=Math.min(64,last/(host.song.ppq*4)*4);
        for (int i=0;i<blocks;i++) {
            p.setColor((i/4)%2==0?0xff1c2227:0xff22292f);
            c.drawRect(left+width*i/blocks,10*d,left+width*(i+1)/blocks-d,h-10*d,p);
        }
        if (lane.notes.isEmpty()) {
            p.setColor(HINT);
            p.setTextSize(12*d);
            c.drawText("+  Piano Roll",left+12*d,y+4*d,p);
        }
        p.setColor(lane.mute?0xff63737d:color);
        float scale=(h-32*d)/Math.max(8,high-low);
        for (Note n : lane.notes) {
            float x=left+n.start*width/last, cy=y+((high+low)*.5f-n.pitch)*scale;
            c.drawRect(x,cy-1.3f*d,Math.max(x+1.6f*d,left+n.end()*width/last-d),cy+1.3f*d,p);
        }
        float x=left+host.cursor*width/last;
        if (x<=right) {p.setColor(ORANGE); c.drawRect(x,9*d,x+1.5f*d,h-9*d,p);}
    }
}
