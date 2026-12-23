package io.github.knowsbetteralex.midi;

import android.app.*;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import java.io.*;
import android.content.*;
import android.os.*;
import android.util.Log;
import android.view.*;
import static io.github.knowsbetteralex.midi.Song.*;

// Standalone instrumentation. No third-party test runner is required.
public final class SmokeTest extends Instrumentation {
    private MainActivity a;
    private AlertDialog programs;
    private Throwable failure;
    @Override public void onCreate(Bundle args) {super.onCreate(args); start();}
    private void check(boolean ok,String name) {
        if (!ok) throw new AssertionError(name);
        Log.i("SimpleMIDI",name+" OK");
    }
    private void ui(Runnable r) {
        runOnMainSync(()->{
            try {r.run();} catch (Throwable ex) {failure=ex;}
        });
        if (failure!=null) throw new AssertionError(failure);
        waitForIdleSync();
    }
    private void capture(String file) {
        Bitmap image=Bitmap.createBitmap(a.root.getWidth(),a.root.getHeight(),Bitmap.Config.ARGB_8888);
        a.root.draw(new Canvas(image));
        try (FileOutputStream stream=a.openFileOutput(file,Context.MODE_PRIVATE)) {
            image.compress(Bitmap.CompressFormat.PNG,100,stream);
        } catch (IOException e) {throw new AssertionError(e);}
        finally {image.recycle();}
    }
    private void send(View target,int kind,float x,float y) {
        long t=SystemClock.uptimeMillis();
        MotionEvent e=MotionEvent.obtain(t,t,kind,x,y,0);
        target.dispatchTouchEvent(e);
        e.recycle();
    }
    private void tap(View target,float x,float y) {
        send(target,0,x,y);
        send(target,1,x,y);
    }
    private void drag(float x,float y,float dx,float dy) {
        send(a.roll,0,x,y);
        send(a.roll,2,x+dx,y+dy);
        send(a.roll,1,x+dx,y+dy);
    }
    private void pinch(int kind,float gap) {
        MotionEvent.PointerProperties[] props=new MotionEvent.PointerProperties[2];
        MotionEvent.PointerCoords[] coords=new MotionEvent.PointerCoords[2];
        for (int i=0;i<2;i++) {
            props[i]=new MotionEvent.PointerProperties();props[i].id=i;
            coords[i]=new MotionEvent.PointerCoords();
            coords[i].x=a.dp(180)+(2*i-1)*gap;
            coords[i].y=a.dp(100);
        }
        long t=SystemClock.uptimeMillis();
        MotionEvent e=MotionEvent.obtain(t,t,kind,2,props,coords,0,0,1,1,0,0,0,0);
        a.roll.dispatchTouchEvent(e);
        e.recycle();
    }
    @Override public void onStart() {
        Bundle result=new Bundle();
        try {
            Intent intent=new Intent(getTargetContext(),MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            a=(MainActivity)startActivitySync(intent);
            waitForIdleSync();
            long ready=SystemClock.elapsedRealtime()+5000;
            while (!a.hasWindowFocus() && SystemClock.elapsedRealtime()<ready) SystemClock.sleep(100);
            ui(()->{
                check(a.root.isAttachedToWindow() && a.hasWindowFocus(),"Activity ready");
                check(a.rack.getChildCount()==5,"Channel Rack");
                View row=a.rack.getChildAt(1);
                check(row.getWidth()>a.dp(250),"Rack layout");
                capture("ChannelRack.png");
                tap(row,row.getWidth()*.8f,row.getHeight()/2f);
            });
            ui(()->{
                PianoRoll r=a.roll;
                check(r!=null && r.getHeight()>a.dp(180),"Piano Roll layout");
                float x=r.x(150),y=r.y(64)+r.row*.5f;
                tap(r,x,y);
                check(r.selected!=null && r.selected.pitch==64,"Select");
            });
            ui(()->{
                PianoRoll r=a.roll;
                float x=r.x(150),y=r.y(64)+r.row*.5f;
                capture("PianoRoll.png");
                drag(x,y,r.beat*.25f,-r.row);
                check(r.selected.start==120 && r.selected.pitch==65,"Move");
                drag(r.x(r.selected.end())-a.dp(3),y-r.row,r.beat*.25f,0);
                check(r.selected.length==780,"Right edge");
                a.undoButton.performClick();
                check(a.roll.lane.notes.stream().anyMatch(n->n.pitch==65 && n.length==660),"Undo");
                a.redoButton.performClick();
                check(a.roll.lane.notes.stream().anyMatch(n->n.pitch==65 && n.length==780),"Redo");
            });
            ui(()->{
                PianoRoll r=a.roll;
                int count=r.lane.notes.size();
                float x=r.x(200), y=r.y(62)+r.row/2;
                tap(r,x,y);
                check(r.lane.notes.size()==count+1,"Insert");
                drag(r.x(400),y+r.row,-r.beat,0);
                check(r.left>.9 && r.lane.notes.size()==count+1,"Pan without insert");
                float before=r.beat;
                send(r,0,a.dp(140),a.dp(100));
                pinch(MotionEvent.ACTION_POINTER_DOWN|256,a.dp(40));
                pinch(MotionEvent.ACTION_MOVE,a.dp(60));
                pinch(MotionEvent.ACTION_POINTER_UP|256,a.dp(60));
                send(r,1,a.dp(120),a.dp(100));
                check(r.beat>before*1.4 && r.lane.notes.size()==count+1,"Pinch without insert");
                a.transport.play();
            });
            // MediaPlayer prepares asynchronously. A cold emulator can take several seconds.
            long deadline=SystemClock.elapsedRealtime()+8000;
            boolean[] started={false};
            while (!started[0] && SystemClock.elapsedRealtime()<deadline) {
                SystemClock.sleep(100);
                ui(()->started[0]=a.transport.active() && a.cursor>0);
            }
            ui(()->{
                Log.i("SimpleMIDI","active="+a.transport.active()+", tick="+a.cursor+", focused="+a.hasWindowFocus());
                check(started[0],"MIDI playback and playhead");
                a.transport.stop(true);
                a.showRack();
                programs=a.chooseInstrument(a.song.find(0),0);
            });
            ui(()->{
                check(!a.isDestroyed() && programs.isShowing(),"Instrument dialog is open");
                android.widget.ListView choices=programs.getListView();
                check(choices.isAttachedToWindow(),"Instrument list attached");
                check(choices.getCount()==128,"General MIDI program list");
                choices.performItemClick(choices.getChildAt(4),4,4);
            });
            ui(()->{
                check(a.song.find(0).program==4,"Select electric piano");
                a.finish();
            });
            result.putString("stream","MIDI_SMOKE_OK\n");
            finish(Activity.RESULT_OK,result);
        } catch (Throwable t) {
            result.putString("stream",Log.getStackTraceString(t));
            finish(Activity.RESULT_CANCELED,result);
        }
    }
}
