package io.github.knowsbetteralex.midi;

import android.graphics.*;
import android.view.*;
import static io.github.knowsbetteralex.midi.Song.*;
import static io.github.knowsbetteralex.midi.Skin.*;
import static java.lang.Math.*;

final class PianoRoll extends View {
    final MainActivity host;
    final Lane lane;
    final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    final float d, keys, ruler, slop;
    float beat, row, left, top;
    Note selected, hit, original, draft;
    int defaultLength;
    boolean centered;
    private enum Mode { EMPTY, NOTE, MOVE, RESIZE, PAN, PINCH, BLOCK, KEY, SEEK }
    private Mode mode=Mode.BLOCK;
    private float downX,downY,oldLeft,oldTop,focusX,focusY,span;
    private boolean moved;
    private int key=-1;

    PianoRoll(MainActivity host,Lane lane) {
        super(host);
        this.host=host;
        this.lane=lane;
        d=getResources().getDisplayMetrics().density;
        keys=(lane.channel==9?60:47)*d;
        ruler=27*d;
        slop=ViewConfiguration.get(host).getScaledTouchSlop();
        beat=82*d;
        row=24*d;
        defaultLength=host.step();
        setContentDescription("Piano Roll");
    }
    private int ppq() { return host.song.ppq; }
    float x(int tick) { return keys+(tick/(float)ppq()-left)*beat; }
    float y(int pitch) { return ruler+(top-pitch)*row; }
    private int pitch(float y) { return max(0,min(127,(int)ceil(top-(y-ruler)/row))); }
    private float visible() { return max(0,getWidth()-keys)/beat; }
    private float heightRows() { return max(0,getHeight()-ruler)/row; }
    private void bound() {
        left=max(0,min(left,min(LIMIT/(float)ppq()-visible(),host.extent/(float)ppq()+16)));
        top=min(127,max(heightRows()-1,top));
    }
    @Override protected void onSizeChanged(int w,int h,int ow,int oh) {
        if (!centered && h>0) {
            centered=true;
            int center=lane.channel==9?40:64;
            if (!lane.notes.isEmpty()) {
                int sum=0;
                for (Note n:lane.notes) sum+=n.pitch;
                center=sum/lane.notes.size();
            }
            top=center+(heightRows()-1)/2;
            if (host.cursor>0) left=host.cursor/(float)ppq()-visible()/4;
        } else if (oh>0) top+=(h-oh)/(2*row);
        bound();
    }
    void reveal(int pitch) {
        if (y(pitch)<ruler || y(pitch)>getHeight()-row) {
            top=pitch+(heightRows()-1)/2;
            bound();
            invalidate();
        }
    }
    void follow(int tick) {
        if (x(tick)>getWidth()-6*d || x(tick)<keys) {
            left=tick/(float)ppq()-.08f*visible();
            bound();
        }
        invalidate();
    }
    private void rect(Canvas c,float x,float y,float r,float b,int color) {
        p.setColor(color);
        c.drawRect(x,y,r,b,p);
    }
    private void label(Canvas c,String s,float x,float y,int color,float size) {
        p.setColor(color);
        p.setTextSize(size);
        c.drawText(s,x,y-(p.descent()+p.ascent())/2,p);
    }
    @Override protected void onDraw(Canvas c) {
        int w=getWidth(), h=getHeight();
        c.drawColor(BASE);
        int hi=min(127,(int)ceil(top)),lo=max(0,(int)floor(top-heightRows()));
        for (int i=hi;i>=lo;i--) {
            float yy=y(i);
            boolean black=Instruments.NAMES[i%12].length()>1;
            rect(c,keys,yy,w,yy+row-1,black?0xff293239:0xff343e46);
            if (i%12==0) rect(c,keys,yy+row-d,w,yy+row,0xff121a20);
            int k=key==i?ORANGE:(selected!=null && selected.pitch==i)?color(lane.channel):0xffd3dadc;
            rect(c,0,yy,keys-1,yy+row-1,k);
            boolean drum=lane.channel==9 && i>=35 && i<=81;
            if (black && k==0xffd3dadc) rect(c,0,yy,drum?keys-d:keys*.69f,yy+row-1,0xff20282e);
            if (i%12==0 || drum || (row>=24*d && !black))
                label(c,Instruments.label(i,drum),5*d,yy+row/2,black && k==0xffd3dadc?INK:BASE,min(11*d,row*.68f));
        }
        rect(c,0,0,w,ruler,PANEL);
        label(c,"MIDI",7*d,ruler/2,HINT,10*d);
        c.save();
        c.clipRect(keys,0,w,h);
        int div=host.divisions();
        for (int b=(int)left;b<=left+visible()+1;b++) {
            float xx=keys+(b-left)*beat;
            rect(c,xx,0,xx+(b%4==0?1.6f*d:d),h,b%4==0?0xff11181d:0xff20292f);
            if (b%4==0) label(c,""+(b/4+1),xx+6*d,ruler/2,INK,12*d);
            else rect(c,xx,ruler-5*d,xx+d,ruler,HINT);
            if (beat/div>=4*d) for (int j=1;j<div;j++) {
                float pos=xx+j*beat/div;
                rect(c,pos,ruler,pos+1,h,0xff222a2f);
            }
        }
        c.save();
        c.clipRect(keys,ruler,w,h);
        if (host.ghost) for (Lane other:host.song.lanes) {
            if (other!=lane && other.channel!=9 && !other.mute)
                for (Note n:other.notes) drawNote(c,n,false,true);
        }
        for (Note n:lane.notes) if (n!=selected) drawNote(c,n,false,false);
        if (selected!=null) drawNote(c,draft==null?selected:draft,true,false);
        c.restore();
        float cursor=x(host.cursor);
        rect(c,cursor,0,cursor+1.5f*d,h,ORANGE);
        p.setColor(ORANGE);
        Path arrow=new Path();
        arrow.moveTo(cursor-6*d,0); arrow.lineTo(cursor+6*d,0); arrow.lineTo(cursor,10*d);
        c.drawPath(arrow,p);
        c.restore();
    }
    private void drawNote(Canvas c,Note n,boolean active,boolean ghost) {
        float a=x(n.start), b=max(a+3*d,x(n.end())-d), yy=y(n.pitch);
        if (b<keys || a>getWidth() || yy+row<ruler || yy>getHeight()) return;
        int fill=ghost?0xff52616b:active?SELECT:color(lane.channel);
        p.setColor(fill);
        c.drawRoundRect(a,yy+d,b,yy+row-d,2*d,2*d,p);
        if (ghost) return;
        rect(c,a,yy+row-3*d,a+(b-a)*n.velocity/127,yy+row-d,0x50000000);
        if (b-a>(lane.channel==9?64:34)*d)
            label(c,Instruments.label(n.pitch,lane.channel==9),a+4*d,yy+row/2,BASE,min(11*d,row*.64f));
        if (active) {
            p.setColor(INK);
            c.drawRoundRect(b-2*d,yy+2*d,b+3*d,yy+row-2*d,2*d,2*d,p);
        }
    }
    private Note find(float px,int pitch) {
        if (selected!=null && selected.pitch==pitch && px>=x(selected.start) && px<x(selected.end()))
            return selected;
        for (int i=lane.notes.size()-1;i>=0;i--) {
            Note n=lane.notes.get(i);
            if (pitch==n.pitch && px>=x(n.start) && px<=max(x(n.start)+3*d,x(n.end()))) return n;
        }
        // An extended target lets short notes be resized without hiding a neighbour.
        if (selected!=null && pitch==selected.pitch && px>=x(selected.end()) && px<=x(selected.end())+9*d)
            return selected;
        return null;
    }
    boolean valid(Note n,Note ignore) {
        if (n.start<0 || n.length<1 || n.end()>LIMIT || n.pitch<0 || n.pitch>127) return false;
        for (Note o:lane.notes) if (o!=ignore && n.pitch==o.pitch && n.start<o.end() && o.start<n.end()) return false;
        return true;
    }
    void select(Note n,boolean hear) {
        selected=n;
        if (n!=null) {
            defaultLength=n.length;
            if (hear) host.preview(lane,n.pitch,n.velocity);
        }
        host.noteBar();
        invalidate();
    }
    void put(Note n, Note replace) {
        if (!valid(n,replace)) {
            host.toast("Здесь уже есть нота той же высоты");
            invalidate();
            return;
        }
        host.edit();
        if (replace!=null) lane.notes.remove(replace);
        lane.notes.add(n);
        host.changed();
        select(n,true);
    }
    private void start(MotionEvent e) {
        downX=e.getX(); downY=e.getY(); oldLeft=left; oldTop=top;
        moved=false; draft=null;
        int pitch=pitch(downY);
        if (downY<ruler) { mode=Mode.SEEK; return; }
        if (downX<keys) {
            mode=Mode.KEY;
            key=pitch;
            host.preview(lane,key,100);
            return;
        }
        hit=find(downX,pitch);
        if (hit==null) mode=Mode.EMPTY;
        else if (hit!=selected) mode=Mode.NOTE;
        else {
            original=hit.copy();
            float handle=min(15*d,(x(hit.end())-x(hit.start))*.40f);
            mode=downX>=x(hit.end())-handle ? Mode.RESIZE:Mode.MOVE;
        }
    }
    private void pinch(MotionEvent e,boolean init) {
        float fx=(e.getX(0)+e.getX(1))/2,fy=(e.getY(0)+e.getY(1))/2;
        float dx=abs(e.getX(0)-e.getX(1)),dy=abs(e.getY(0)-e.getY(1));
        float distance=max(12*d,(float)hypot(dx,dy));
        if (!init) {
            float anchor=left+(focusX-keys)/beat, note=top-(focusY-ruler)/row;
            float factor=distance/span;
            if (dx>dy*.55f) beat=max(26*d,min(500*d,beat*factor));
            if (dy>dx*.55f) row=max(12*d,min(60*d,row*factor));
            left=anchor-(fx-keys)/beat; top=note+(fy-ruler)/row;
            bound();
        }
        focusX=fx; focusY=fy; span=distance;
    }
    private void drag(float px,float py) {
        float dx=px-downX,dy=py-downY;
        if (!moved && hypot(dx,dy)<slop) return;
        moved=true;
        switch (mode) {
            case KEY:
                if (key!=pitch(py)) {key=pitch(py);host.preview(lane,key,100);}
                break;
            case EMPTY: case NOTE: case PAN:
                mode=Mode.PAN;
                left=oldLeft-dx/beat; top=oldTop+dy/row;
                bound();
                break;
            case MOVE: case RESIZE:
                int step=host.step();
                int delta=round(dx/beat*ppq()/step)*step;
                draft=original.copy();
                if (mode==Mode.RESIZE) draft.length=min(LIMIT-original.start,max(step,original.length+delta));
                else {
                    draft.start=max(0,min(LIMIT-original.length,original.start+delta));
                    draft.pitch=max(0,min(127,original.pitch-round(dy/row)));
                }
                break;
            default: break;
        }
    }
    @Override public boolean onTouchEvent(MotionEvent e) {
        float px=e.getX(), py=e.getY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: start(e); break;
            case MotionEvent.ACTION_POINTER_DOWN:
                mode=Mode.PINCH; key=-1; draft=null; pinch(e,true); break;
            case MotionEvent.ACTION_POINTER_UP: mode=Mode.BLOCK; break;
            case MotionEvent.ACTION_MOVE:
                if (mode==Mode.PINCH && e.getPointerCount()>=2) pinch(e,false);
                else drag(px,py);
                break;
            case MotionEvent.ACTION_UP:
                drag(px,py);
                if (mode==Mode.SEEK && px>=keys) {
                    host.seek(max(0,round((left+(px-keys)/beat)*ppq()/host.step())*host.step()));
                } else if (draft!=null) {
                    Note n=draft; draft=null;
                    if (n.pitch!=hit.pitch || n.length!=hit.length || n.start!=hit.start) put(n,hit);
                } else if (!moved && mode==Mode.EMPTY) {
                    if (selected!=null && e.getEventTime()-e.getDownTime()>450) select(null,false);
                    else {
                        int tick=max(0,(int)floor((left+(px-keys)/beat)*ppq()/host.step())*host.step());
                        put(new Note(tick,defaultLength,pitch(py),100),null);
                    }
                } else if (!moved && hit!=null && (mode==Mode.NOTE || mode==Mode.MOVE || mode==Mode.RESIZE))
                    select(hit,true);
                mode=Mode.BLOCK; key=-1; break;
            case MotionEvent.ACTION_CANCEL: mode=Mode.BLOCK; key=-1; draft=null; break;
        }
        invalidate();
        return true;
    }
}
