package io.github.knowsbetteralex.midi;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.View;

final class Skin {
    static final int BASE=0xff1c2227, PANEL=0xff2a3239, BUTTON=0xff3e4a53, INK=0xffedf2f4,
        HINT=0xffadbbc4, GREEN=0xffa5ed99, ORANGE=0xffffad61, SELECT=0xffff9299;
    static final int[] COLORS={GREEN,0xff85c4ff,0xffffbf85,0xffc6a9ff,0xff76dbca,0xffff98bf,0xffe6dc79};
    static int color(int ch) { return ch==9?0xffff9299:COLORS[ch%COLORS.length]; }
    static GradientDrawable bg(int color, float r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(r);
        return g;
    }
    static class Glyph extends View {
        String kind;
        int tint=INK;
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Glyph(Context c,String kind,String description) {
            super(c);
            this.kind=kind;
            setContentDescription(description);
        }
        void line(Canvas c,float x,float y,float a,float b) { c.drawLine(x,y,a,b,p); }
        @Override protected void onDraw(Canvas c) {
            float s=getResources().getDisplayMetrics().density;
            c.translate(getWidth()/2f-12*s,getHeight()/2f-12*s);
            c.scale(s,s);
            p.setColor(tint);
            p.setStrokeWidth(2);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStyle(Paint.Style.STROKE);
            switch (kind) {
                case "play":
                    p.setStyle(Paint.Style.FILL);
                    Path path=new Path();
                    path.moveTo(6,3); path.lineTo(20,12); path.lineTo(6,21); path.close();
                    c.drawPath(path,p); break;
                case "pause":
                    p.setStrokeWidth(4); line(c,8,5,8,19); line(c,16,5,16,19); break;
                case "stop":
                    p.setStyle(Paint.Style.FILL);
                    c.drawRoundRect(5,5,19,19,2,2,p); break;
                case "loop":
                    c.drawRoundRect(3,6,21,18,4,4,p);
                    line(c,12,3,15,6); line(c,15,6,12,9);
                    line(c,12,15,9,18); line(c,9,18,12,21); break;
                case "undo":
                case "redo":
                    if (kind.equals("redo")) c.scale(-1,1,12,12);
                    line(c,4,10,9,5); line(c,4,10,9,15);
                    line(c,4,10,13,10);
                    c.drawArc(6,10,20,24,270,95,false,p); break;
                case "back":
                    line(c,4,12,20,12); line(c,4,12,11,5); line(c,4,12,11,19); break;
                case "trash":
                    line(c,4,6,20,6); line(c,9,3,15,3);
                    c.drawRoundRect(6,6,18,21,2,2,p);
                    line(c,10,10,10,17); line(c,14,10,14,17); break;
                case "copy":
                    c.drawRoundRect(8,8,20,21,2,2,p);
                    line(c,4,16,4,3); line(c,4,3,15,3); break;
                case "menu":
                    p.setStyle(Paint.Style.FILL);
                    for (int i=5;i<=19;i+=7) c.drawCircle(12,i,1.9f,p); break;
                case "rack":
                    for (int i=5;i<=19;i+=7) {
                        line(c,3,i,7,i); line(c,11,i,21,i);
                    }
                    break;
            }
        }
    }
}
