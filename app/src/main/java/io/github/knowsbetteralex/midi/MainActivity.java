package io.github.knowsbetteralex.midi;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.io.*;
import java.util.concurrent.*;
import static io.github.knowsbetteralex.midi.Skin.*;
import static io.github.knowsbetteralex.midi.Song.*;

public final class MainActivity extends Activity {
    Song song;
    int cursor,extent;
    int grid=2;
    boolean ghost=true, dirty, busy;
    String title="First light";
    final int[] steps={1,2,4,8,3,6};
    final String[] grids={"1/4","1/8","1/16","1/32","1/8 T","1/16 T"};
    final Deque<Song> undo=new ArrayDeque<>(),redo=new ArrayDeque<>();
    final ExecutorService files=Executors.newSingleThreadExecutor();
    final Transport transport=new Transport(this);
    LinearLayout root, rack, bottom;
    FrameLayout area;
    PianoRoll roll;
    Glyph play,repeat,undoButton,redoButton;
    TextView tempo,position;
    int revision;
    int dp(float v) { return Math.round(v*getResources().getDisplayMetrics().density); }
    int divisions() {return steps[grid];}
    int step() {return Math.max(1,Math.round(song.ppq/(float)divisions()));}
    void toast(String msg) {Toast.makeText(this,msg,Toast.LENGTH_SHORT).show();}
    LinearLayout row() {
        LinearLayout l=new LinearLayout(this);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.setPadding(dp(4),dp(3),dp(4),dp(3));
        return l;
    }
    void cell(LinearLayout parent,View view,int width) {
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(width==0?0:dp(width),-1,width==0?1:0);
        lp.setMargins(dp(2),0,dp(2),0);
        parent.addView(view,lp);
    }
    void action(View view,int bgColor,Runnable fn) {
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff),bg(bgColor,dp(6)),null));
        view.setOnClickListener(v->{if (!busy) fn.run();});
    }
    TextView text(LinearLayout parent,String value,int size,int fg,int width, Runnable fn) {
        TextView t=new TextView(this);
        t.setSingleLine();
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setGravity(Gravity.CENTER);
        t.setTextColor(fg);
        t.setTextSize(size);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setText(value);
        t.setPadding(dp(3),0,dp(3),0);
        if (fn!=null) action(t,PANEL,fn);
        cell(parent,t,width);
        return t;
    }
    Glyph icon(LinearLayout l,String kind,String desc,int width,Runnable fn) {
        Glyph view=new Glyph(this,kind,desc);
        action(view,PANEL,fn);
        cell(l,view,width);
        return view;
    }
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BASE);
        if (Build.VERSION.SDK_INT>=30) {
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((v,insets)->{
                Insets i=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                v.setPadding(i.left,i.top,i.right,i.bottom);
                return insets;
            });
        }
        setContentView(root);
        LinearLayout bar=row();
        root.addView(bar,-1,dp(51));
        play=icon(bar,"play","Старт или пауза",42,()->{
            if (transport.active()) transport.stop(false); else transport.play();
        });
        icon(bar,"stop","В начало",38,()->{transport.stop(true);redraw(true);});
        repeat=icon(bar,"loop","Повтор",38,()->{
            boolean playing=transport.active();
            if (playing) transport.stop(false);
            transport.loop=!transport.loop;
            if (playing) transport.play();
            refresh();
        });
        tempo=text(bar,"",15,INK,0,this::setTempo);
        tempo.setContentDescription("Темп, BPM");
        position=text(bar,"",13,ORANGE,60,()->{if (roll!=null) roll.follow(cursor);});
        position.setTypeface(Typeface.MONOSPACE);
        icon(bar,"menu","Файл",38,this::fileMenu);
        area=new FrameLayout(this);
        root.addView(area,new LinearLayout.LayoutParams(-1,0,1));
        bottom=row();
        root.addView(bottom,-1,dp(50));
        Song initial=Song.demo();
        File draft=new File(getFilesDir(),"session.mid");
        if (draft.exists()) {
            try (InputStream input=new FileInputStream(draft)) {
                initial=MidiFile.read(input);
                title=getPreferences(0).getString("title","Session");
                dirty=getPreferences(0).getBoolean("dirty",true);
            } catch (IOException ex) {toast("Не удалось восстановить сессию");}
        }
        song=initial;
        extent=song.patternEnd();
        showRack();
    }

    private LinearLayout header() {
        area.removeAllViews();
        LinearLayout column=new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        area.addView(column);
        LinearLayout head=row();
        column.addView(head,-1,dp(47));
        return head;
    }
    private void historyButtons(LinearLayout l) {
        undoButton=icon(l,"undo","Отменить",38,()->history(undo,redo));
        redoButton=icon(l,"redo","Повторить",38,()->history(redo,undo));
    }
    void showRack() {
        roll=null;
        LinearLayout head=header();
        icon(head,"rack","Дорожки",35,()->toast("Нажми на партию, чтобы открыть Piano Roll"));
        TextView t=text(head,"Channel Rack",17,INK,0,null);
        t.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        historyButtons(head);
        ScrollView scroll=new ScrollView(this);
        ((LinearLayout)head.getParent()).addView(scroll,-1,-1);
        rack=new LinearLayout(this);
        rack.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(rack);
        LinearLayout caption=row();
        rack.addView(caption,-1,dp(36));
        TextView name=text(caption,title+(dirty?" *":""),13,ORANGE,0,null);
        name.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        text(caption,"4/4   ·   "+(extent/(song.ppq*4))+" такт.",12,HINT,115,null);
        for (Lane l:song.lanes) rack.addView(new RackRow(this,l,extent),-1,dp(68));
        bottom.removeAllViews();
        text(bottom,"Открыть",13,INK,0,this::open);
        text(bottom,"＋ Канал",14,GREEN,0,this::addLane);
        text(bottom,"Сохранить",13,INK,0,this::save);
        refresh();
    }
    void openRoll(Lane lane) {
        rack=null;
        LinearLayout head=header();
        icon(head,"back","Channel Rack",36,this::showRack);
        TextView t=text(head,lane.instrument()+"  ▾",14,color(lane.channel),0,()->instrument(lane));
        t.setOnLongClickListener(v->{laneMenu(lane);return true;});
        text(head,grids[grid],13,INK,58,this::snap);
        historyButtons(head);
        roll=new PianoRoll(this,lane);
        ((LinearLayout)head.getParent()).addView(roll,-1,-1);
        noteBar();
        refresh();
    }
    void noteBar() {
        bottom.removeAllViews();
        if (roll==null) return;
        Note n=roll.selected;
        if (n==null) {
            text(bottom,"Piano Roll",14,INK,0,null);
            text(bottom,"Тени",13,ghost?GREEN:HINT,68,()->{ghost=!ghost;roll.invalidate();noteBar();});
            text(bottom,"Каналы",13,INK,85,this::channelList);
        } else {
            text(bottom,Instruments.label(n.pitch,roll.lane.channel)+"   ·   "+n.length+" t",14,SELECT,0,this::editNote);
            text(bottom,"Vel "+n.velocity,13,INK,70,this::editNote);
            icon(bottom,"copy","Копировать",40,()->{
                Note copy=n.copy();copy.start=n.end();roll.put(copy,null);
            });
            icon(bottom,"trash","Удалить",40,()->{
                edit();roll.lane.notes.remove(n);changed();roll.select(null,false);
            }).tint=SELECT;
            text(bottom,"✓",19,GREEN,40,()->roll.select(null,false));
        }
    }
    void refresh() {
        play.kind=transport.active()?"pause":"play";
        play.tint=GREEN; play.invalidate();
        repeat.tint=transport.loop?ORANGE:HINT; repeat.invalidate();
        tempo.setText(song.bpm()+" BPM");
        undoButton.setAlpha(undo.isEmpty()?.3f:1f);
        redoButton.setAlpha(redo.isEmpty()?.3f:1f);
        redraw(false);
    }
    void redraw(boolean follow) {
        int b=cursor/song.ppq;
        position.setText(String.format(Locale.ROOT,"%02d:%d",b/4+1,b%4+1));
        if (roll!=null) {
            if (follow) roll.follow(cursor); else roll.invalidate();
        }
        if (rack!=null) for (int i=1;i<rack.getChildCount();i++) rack.getChildAt(i).invalidate();
    }
    void seek(int tick) {
        boolean playing=transport.active();
        if (playing) transport.stop(false);
        cursor=Math.min(extent,tick);
        if (playing) transport.play();
        redraw(false);
    }
    void preview(Lane lane,int pitch,int velocity) {transport.preview(lane,pitch,velocity);}
    void mute(Lane l) {
        boolean playing=transport.active();
        if (playing) transport.stop(false);
        l.mute=!l.mute;
        if (playing) transport.play();
        redraw(false);
    }

    void edit() {
        transport.stop(false);
        undo.push(song.copy());
        int notes=0;
        for (Lane l:song.lanes) notes+=l.notes.size();
        int limit=Math.min(40,Math.max(1,250000/Math.max(1,notes+song.events.size()+song.tempos.size())));
        while (undo.size()>limit) undo.removeLast();
        redo.clear();
    }
    void changed() {
        dirty=true;
        revision++;
        extent=song.patternEnd();
        cursor=Math.min(cursor,extent);
        refresh();
    }
    void rebuild() {
        PianoRoll old=roll;
        if (old==null || song.find(old.lane.channel)==null) showRack();
        else {
            openRoll(song.find(old.lane.channel));
            roll.centered=old.centered;
            roll.left=old.left;roll.top=old.top;roll.beat=old.beat;roll.row=old.row;
        }
    }
    void history(Deque<Song> from,Deque<Song> to) {
        if (from.isEmpty()) return;
        transport.stop(false);
        to.push(song);
        song=from.pop();
        changed();
        rebuild();
    }
    AlertDialog.Builder dialog(String name) {return new AlertDialog.Builder(this).setTitle(name);}
    void confirm(String message,Runnable yes) {
        dialog(message).setNegativeButton("Отмена",null).setPositiveButton("Продолжить",(d,i)->yes.run()).show();
    }
    void snap() {
        dialog("Шаг сетки").setSingleChoiceItems(grids,grid,(d,i)->{
            grid=i;d.dismiss();
            PianoRoll old=roll;
            rebuild();roll.select(old.selected,false);
            roll.defaultLength=step();
        }).show();
    }
    EditText number(LinearLayout panel,String label,int value) {
        TextView t=new TextView(this); t.setText(label);panel.addView(t);
        EditText ed=new EditText(this);
        ed.setSingleLine();ed.setInputType(InputType.TYPE_CLASS_NUMBER);
        ed.setText(""+value);ed.setSelectAllOnFocus(true);panel.addView(ed);
        return ed;
    }
    LinearLayout fields() {
        LinearLayout panel=new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(22),dp(12),dp(22),0);
        return panel;
    }
    void form(String title,LinearLayout panel,Runnable apply) {
        ScrollView scroll=new ScrollView(this);scroll.addView(panel);
        AlertDialog a=dialog(title).setView(scroll).setNegativeButton("Отмена",null)
            .setPositiveButton("Готово",null).show();
        a.getButton(-1).setOnClickListener(v->{
            try {apply.run();a.dismiss();}
            catch (IllegalArgumentException ex) {toast("Проверь значения и диапазоны");}
        });
    }
    int value(EditText e,int min,int max) {
        int n=Integer.parseInt(e.getText().toString());
        if (n<min || n>max) throw new IllegalArgumentException();
        return n;
    }
    void editNote() {
        Note n=roll.selected;
        LinearLayout panel=fields();
        EditText pitch=number(panel,"Номер ноты  ·  0–127",n.pitch);
        EditText start=number(panel,"Начало в тиках",n.start);
        EditText length=number(panel,"Длина в тиках  ·  четверть = "+song.ppq,n.length);
        EditText vel=number(panel,"Velocity  ·  1–127",n.velocity);
        form(Instruments.label(n.pitch,roll.lane.channel==9),panel,()->{
            Note edited=new Note(value(start,0,LIMIT-1),value(length,1,LIMIT),value(pitch,0,127),value(vel,1,127));
            if (!roll.valid(edited,n)) throw new IllegalArgumentException();
            roll.put(edited,n);
            roll.follow(edited.start);
            if (roll.y(edited.pitch)<roll.ruler || roll.y(edited.pitch)>roll.getHeight()-roll.row)
                roll.top=Math.min(127,edited.pitch+3);
        });
    }
    void setTempo() {
        LinearLayout panel=fields();
        EditText bpm=number(panel,"BPM  ·  20–400",song.bpm());
        form(song.tempos.size()>1?"Заменить все смены темпа одним BPM?":"Темп",panel,()->{
            int tempo=value(bpm,20,400);
            edit();song.tempos.clear();song.tempos.put(0,Math.round(60000000f/tempo));
            changed();rebuild();
        });
    }
    void channelList() {
        String[] names=new String[song.lanes.size()];
        for (int i=0;i<names.length;i++) {
            Lane l=song.lanes.get(i);names[i]=(l.channel+1)+"   "+l.title();
        }
        dialog("Channel Rack").setItems(names,(d,i)->openRoll(song.lanes.get(i))).show();
    }
    void addLane() {
        if (song.lanes.size()==16) {toast("Заняты все 16 MIDI-каналов");return;}
        ArrayList<Integer> available=new ArrayList<>();
        ArrayList<String> names=new ArrayList<>();
        for (int i=0;i<16;i++) if (song.find(i)==null) {
            available.add(i);
            names.add("MIDI  "+(i+1)+(i==9?"   ·   Ударные":""));
        }
        dialog("Добавить канал").setItems(names.toArray(new String[0]),(d,i)->{
            int ch=available.get(i);
            if (ch==9) {edit();song.add(9,0);changed();showRack();}
            else chooseInstrument(null,ch);
        }).show();
    }
    void instrument(Lane lane) {
        if (lane.channel==9) {laneMenu(lane);return;}
        chooseInstrument(lane,lane.channel);
    }
    void chooseInstrument(Lane lane,int ch) {
        String[] names=new String[128];
        for (int i=0;i<128;i++) names[i]=(i+1)+"   "+Instruments.GM[i];
        dialog("General MIDI  ·  "+(ch+1)).setSingleChoiceItems(names,lane==null?-1:lane.program,(d,i)->{
            d.dismiss();
            Runnable apply=()->{
                edit();
                Lane target=lane==null?song.add(ch,i):lane;
                song.changeProgram(target,i);
                changed(); rebuild();
                preview(target,60,98);
            };
            for (Event e:song.events) if (e.channel==ch && (e.kind()==192 ||
                    (e.kind()==176 && (e.bytes[1]==0 || e.bytes[1]==32)))) {
                confirm("Заменить смены инструмента и банка на канале?",apply);
                return;
            }
            apply.run();
        }).show();
    }
    void laneMenu(Lane l) {
        dialog(l.title()).setItems(new String[]{"Piano Roll","Переименовать",l.mute?"Включить":"Заглушить","Удалить канал"},(d,i)->{
            if (i==0) openRoll(l);
            if (i==1) {
                EditText name=new EditText(this);
                name.setText(l.name); name.setHint(l.instrument());name.setSingleLine();
                name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(64)});
                dialog("Название канала").setView(name).setPositiveButton("Готово",(a,j)->{
                    edit();l.name=name.getText().toString().trim();changed();rebuild();
                }).show();
            }
            if (i==2) mute(l);
            if (i==3) confirm("Удалить канал вместе с нотами?",()->{
                edit();song.remove(l);if (song.lanes.isEmpty()) song.add(0,0);
                changed();showRack();
            });
        }).show();
    }
    void fileMenu() {
        dialog(title+(dirty?" *":"")).setItems(new String[]{"Новый MIDI","Открыть…","Сохранить как…","Демо","Управление"},(d,i)->{
            if (i==0 || i==3) guard(()->replace(i==0?Song.blank():Song.demo(),i==0?"Untitled":"First light"));
            if (i==1) open();
            if (i==2) save();
            if (i==4) dialog("Управление").setMessage(
                "Channel Rack\nНажми на миниатюру партии для открытия Piano Roll. Название меняет инструмент, индикатор отключает звук. Удержание открывает меню канала.\n\n"+
                "Piano Roll\nТап ставит или выбирает ноту. Тяни выделенную ноту за центр для переноса или за правый край для изменения длины. Нажми на параметры внизу для точной правки.\n\n"+
                "Свайп прокручивает поле, два пальца меняют масштаб. Нажми на линейку для перехода. Шаг сетки задаёт длину новой ноты.").setPositiveButton("OK",null).show();
        }).show();
    }
    void guard(Runnable action) {
        if (dirty) confirm("Закрыть текущий проект без экспорта?",action); else action.run();
    }
    void replace(Song next,String name) {
        transport.stop(true);
        song=next;title=name;dirty=false;revision++;
        extent=song.patternEnd();
        undo.clear();redo.clear();showRack();
        checkpoint();
    }
    void open() {
        guard(()->startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),1));
    }
    void save() {
        startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("audio/midi").putExtra(Intent.EXTRA_TITLE,title+".mid"),2);
    }
    String filename(Uri uri) {
        try (Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)) {
            if (c!=null && c.moveToFirst() && c.getString(0)!=null)
                return c.getString(0).replaceFirst("(?i)\\.midi?$","");
        } catch (RuntimeException ignored) {}
        return "MIDI";
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if (result!=RESULT_OK || data==null || data.getData()==null) return;
        Uri uri=data.getData();
        boolean reading=request==1;
        busy=true;
        AlertDialog loading=dialog(reading?"Чтение MIDI…":"Сохранение…").setCancelable(false).show();
        Song current=song;
        files.execute(()->{
            try {
                Song next;
                if (reading) {
                    try (InputStream input=getContentResolver().openInputStream(uri)) {
                        next=MidiFile.read(Objects.requireNonNull(input));
                    }
                } else {
                    next=current;
                    try (OutputStream output=getContentResolver().openOutputStream(uri,"wt")) {
                        MidiFile.write(current,Objects.requireNonNull(output),false);
                    }
                }
                String name=filename(uri);
                runOnUiThread(()->{
                    if (isDestroyed()) return;
                    busy=false;loading.dismiss();
                    if (reading) replace(next,name);
                    else {
                        dirty=false;title=name;toast("MIDI сохранён");
                        if (roll==null) showRack();
                        checkpoint();
                    }
                });
            } catch (Exception ex) {
                runOnUiThread(()->{
                    if (isDestroyed()) return;
                    busy=false;loading.dismiss();
                    toast((reading?"Ошибка чтения MIDI":"Ошибка записи MIDI")+
                        (ex.getMessage()==null?"":" · "+ex.getMessage()));
                });
            }
        });
    }
    void checkpoint() {
        Song copy=song.copy();
        String name=title;
        boolean modified=dirty;
        files.execute(()->{
            File destination=new File(getFilesDir(),"session.mid");
            File tmp=new File(getFilesDir(),"session.tmp");
            try {
                try (OutputStream out=new FileOutputStream(tmp)) {MidiFile.write(copy,out,false);}
                if (!tmp.renameTo(destination)) throw new IOException();
                getPreferences(0).edit().putString("title",name).putBoolean("dirty",modified).apply();
            } catch (IOException e) {runOnUiThread(()->toast("Не удалось сохранить черновик"));}
        });
    }
    @Override public void onBackPressed() {
        if (roll!=null && roll.selected!=null) roll.select(null,false);
        else if (roll!=null) showRack();
        else super.onBackPressed();
    }
    @Override protected void onPause() {
        super.onPause();
        transport.stop(false);
        transport.stopPreview();
        checkpoint();
    }
    @Override protected void onDestroy() {
        files.shutdown();
        super.onDestroy();
    }
}
