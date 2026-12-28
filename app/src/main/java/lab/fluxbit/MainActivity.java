package lab.fluxbit;

import android.app.*;
import android.content.Intent;
import android.graphics.*;
import android.graphics.drawable.*;
import android.hardware.*;
import android.os.*;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.*;
import android.content.SharedPreferences;
import static lab.fluxbit.Protocol.*;
import static lab.fluxbit.RangeBook.*;

public class MainActivity extends Activity implements SensorEventListener {
    static final int BG=0xff0b111b, CARD=0xff141f2e, LINE=0xff273747, ACTIVE=0xff25443f,
        MINT=0xff68edcc, WHITE=0xfff3f6fc, DIM=0xffb0bfd2, AMBER=0xffffb678;
    SharedPreferences prefs;
    int mode=SCAN, source, zero=1, one=3, repeats=1, gap, pos, pick=2, series;
    boolean control, analyzing, inLog;
    Protocol plan;
    Detector.Scan scan;
    String scoredTruth="", truth="", guesses="", note="";
    interface WriteTask { void write(Writer writer) throws IOException; }
    WriteTask pending;
    
    final Handler ui=new Handler(Looper.getMainLooper());
    final SecureRandom random=new SecureRandom();
    final ArrayList<Detector.Sample> samples=new ArrayList<>();
    final ArrayList<Detector.Result> results=new ArrayList<>();
    boolean send, running, foreground, listening, revealed;

    long startNs, lastRefresh, startEpoch, lastSample;

    SensorManager sensors;
    Sensor compass;
    Pulse pulse;
    ScrollView scroll;
    LinearLayout root;
    Scope scope;
    TextView level, rate, status, description, score;
    ProgressBar progress;

    double[] spectrum;

    int dp(int n) { return Math.round(n*getResources().getDisplayMetrics().density); }
    String fmt(String s,Object... args) { return String.format(Locale.US,s,args); }
    GradientDrawable fill(int color,int radius) {
        GradientDrawable d=new GradientDrawable();
        d.setColor(color); d.setCornerRadius(dp(radius));
        return d;
    }
    void pad(View v,int h,int y) { v.setPadding(dp(h),dp(y),dp(h),dp(y)); }
    void add(LinearLayout p,View v,int top,int height) {
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,height<0 ? height : dp(height));
        lp.topMargin=dp(top);
        p.addView(v,lp);
    }
    LinearLayout box(LinearLayout p,int top,boolean row) {
        LinearLayout l=new LinearLayout(this);
        l.setOrientation(row ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        if(p!=null) add(p,l,top,-2);
        return l;
    }
    LinearLayout card(int top) {
        LinearLayout panel=box(root,top,false);
        panel.setBackground(fill(CARD,20)); pad(panel,17,16);
        return panel;
    }
    TextView label(String s,int size,int color,boolean bold) {
        TextView v=new TextView(this);
        v.setText(s); v.setTextSize(size); v.setTextColor(color);
        v.setIncludeFontPadding(false); v.setLineSpacing(dp(2),1);
        v.setTypeface(Typeface.create(bold ? "sans-serif-medium" : "sans-serif",Typeface.NORMAL));
        return v;
    }
    TextView line(LinearLayout p,String s,int size,int color,int top) {
        TextView v=label(s,size,color,size>=18);
        add(p,v,top,-2); return v;
    }
    void tag(LinearLayout p,String s,int top) {
        TextView v=line(p,s,12,DIM,top);
        v.setLetterSpacing(.11f);
        v.setTypeface(Typeface.DEFAULT_BOLD);
    }
    TextView button(String s,int back,int fore,Runnable r) {
        TextView v=label(s,16,fore,true);
        v.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x337d9dbb),fill(back,13),null));
        v.setGravity(Gravity.CENTER); v.setMinHeight(dp(52)); pad(v,10,10);
        v.setFocusable(true);
        v.setAccessibilityDelegate(new View.AccessibilityDelegate(){
            @Override public void onInitializeAccessibilityNodeInfo(View view,android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(view,info);
                info.setClassName("android.widget.Button");
            }
        });
        v.setOnClickListener(view->r.run()); return v;
    }
    TextView cta(String s,Runnable r) {
        TextView v=button(s,MINT,BG,r); add(root,v,18,-2); return v;
    }
    interface Choice { void choose(int i); }
    void options(LinearLayout p,String[] labels,int index,Choice cb) {
        LinearLayout row=box(p,8,true);
        row.setBackground(fill(CARD,16)); pad(row,4,4);
        for(int i=0;i<labels.length;i++) {
            final int n=i;
            boolean selected=i==index;
            TextView v=button(labels[i],selected ? ACTIVE : CARD,selected ? MINT : DIM,()->{
                if (index!=n) cb.choose(n);
            });
            v.setSelected(selected); v.setTextSize(15); v.setMinHeight(dp(46)); pad(v,3,7);
            row.addView(v,new LinearLayout.LayoutParams(0,-2,1));
        }
    }
    void toast(String s) { Toast.makeText(this,s,Toast.LENGTH_LONG).show(); }
    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        sensors=getSystemService(SensorManager.class);
        compass=sensors.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD_UNCALIBRATED);
        if(compass==null) compass=sensors.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
        pulse=new Pulse(this);
        scroll=new ScrollView(this); scroll.setFillViewport(true);
        scroll.setBackgroundColor(BG);
        scroll.setVerticalScrollBarEnabled(false);
        if(Build.VERSION.SDK_INT>=30) {
            getWindow().setDecorFitsSystemWindows(false);
            scroll.setOnApplyWindowInsetsListener((v,insets)->{
                android.graphics.Insets i=insets.getInsets(WindowInsets.Type.systemBars() |
                    WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                v.setPadding(i.left,i.top,i.right,i.bottom); return insets;
            });
        }
        root=box(null,0,false); root.setGravity(Gravity.TOP);
        pad(root,20,16);
        scroll.addView(root,new ScrollView.LayoutParams(-1,-2));
        setContentView(scroll);
        scope=new Scope(this);
        prefs=getSharedPreferences("range",MODE_PRIVATE);
        series=prefs.getInt("series",1);
        gap=prefs.getInt("gap",-1); pos=prefs.getInt("pos",2);
        source=prefs.getInt("source",0); send=prefs.getBoolean("send",false);
        zero=prefs.getInt("zero",1); one=prefs.getInt("one",3);
        repeats=prefs.getInt("repeats",1);
        home();
    }
    void header() {
        if(scope.getParent()!=null) ((ViewGroup)scope.getParent()).removeView(scope);
        root.removeAllViews(); level=null; rate=null;
        LinearLayout row=box(root,0,true);
        ImageView logo=new ImageView(this);
        logo.setImageResource(getApplicationInfo().icon);
        logo.setClipToOutline(true);
        logo.setBackground(fill(ACTIVE,11));
        row.addView(logo,dp(38),dp(38));
        TextView title=label("Fluxbit 2.0",21,WHITE,true); pad(title,10,0);
        row.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        if(!running && !analyzing) row.addView(button("Guide",CARD,MINT,this::help));
        scroll.post(()->scroll.scrollTo(0,0));
    }
    void saveSetup() {
        prefs.edit().putInt("zero",zero).putInt("one",one).putInt("gap",gap).putInt("pos",pos)
            .putInt("source",source).putBoolean("send",send).putInt("repeats",repeats).apply();
    }
    String distance() { return gap<0 ? "Set gap" : gap+" mm"; }
    void setting(String name,String value,Runnable r) {
        TextView v=button(name+"    "+value+"   ›",CARD,WHITE,r);
        v.setGravity(Gravity.CENTER_VERTICAL); v.setTextSize(15); pad(v,14,9);
        v.setMinHeight(dp(47)); add(root,v,8,-2);
    }
    void home() {
        inLog=false;
        if(mode==SCAN || !send) control=false;
        if(mode==RANGE && repeats>7) repeats=7;
        if(source==1 && one>=6) { zero=1; one=3; }
        saveSetup();
        plan=new Protocol(mode,source,zero,one,repeats);
        header();
        options(root,new String[]{"Receive","Send"},send ? 1:0,i->{
            send=i==1; note=""; control=false; home();
        });
        if(!note.isEmpty()) line(root,note,14,AMBER,10);
        if(!send) meter();
        tag(root,"EXPERIMENT",15);
        options(root,new String[]{"Calibrate","1 bit","20 bits"},mode,i->{ mode=i; note=""; home(); });
        if(mode==SCAN) {
            line(root,"Measure the background, then test "+plan.channels+" pulse rates. Match the source on both phones.",14,DIM,9);
        }
        setting("Source",SOURCE[source]+(send && control ? "  ·  Control" : ""),this::chooseSource);
        if(!send) setting("Placement",distance()+"  ·  "+POS[pos],this::placement);
        if(mode!=SCAN) {
            setting("Pair "+plan.pair(),hz(zero)+" Hz  /  "+hz(one)+" Hz",this::choosePair);
            setting("Per bit",repeats+" × 8 s   ·   "+time(repeats*BLOCK),this::chooseLength);
            if(send && mode==SINGLE) {
                tag(root,"BIT TO SEND",14);
                options(root,new String[]{"0","1","Random"},pick,i->{pick=i;home();});
            }
            if(mode==RANGE) line(root,send ? "Random bits stay hidden until you reveal the answer code. Use Source to select a control run." :
                "Match the sender’s source, pair and repeats. Record 20 guesses before revealing the code.",14,DIM,10);
        }
        boolean blocked=send ? !control && source==1 && !pulse.canVibrate() : compass==null;
        if(!send && gap<0 && !blocked) {
            cta("Set gap to begin",this::placement);
        } else if(!blocked) {
            cta((mode==SCAN ? "Start calibration" : send ? (control ? "Start control" : "Start sending") : "Start receiving")
                +"   ·   "+time(plan.duration),this::start);
        } else line(root,send ? "No vibration motor. Choose CPU." : "No magnetic sensor. Use this phone as sender.",15,AMBER,12);
        line(root,"Tap Start together within 1 second. Keep still.",13,DIM,10).setGravity(Gravity.CENTER);
        if(!blocked && (send || gap>=0)) add(root,button("Schedule by clock",CARD,WHITE,this::schedule),10,-2);
        if(!send) add(root,button("Range log   ·   Series "+series,CARD,MINT,this::log),13,-2);
        else line(root,source==0 ? "CPU pulses can warm the phone. Stop if hot." :
            "Movement can mimic a signal. Use separate supports.",14,AMBER,12);
        listen();
    }
    void chooseSource() {
        String[] names=send && mode!=SCAN ?
            new String[]{"CPU pulses","Vibration pulses","CPU control • no pulses","Vibration control • no pulses"} :
            new String[]{"CPU pulses","Vibration pulses"};
        new AlertDialog.Builder(this).setTitle(send ? "Sender output" : "Source on sender")
            .setSingleChoiceItems(names,source+(control?2:0),(d,i)->{
                d.dismiss(); source=i%2; control=i>=2; home();
            }).setNegativeButton("Cancel",null).show();
    }
    void choosePair() {
        String[] names=new String[plan.channels];
        for(int i=0;i<names.length;i++) names[i]=letter(i)+"     "+hz(i)+" Hz";
        new AlertDialog.Builder(this).setTitle("First letter  ·  Bit 0").setItems(names,(d,a)->{
            if(a==names.length-1) { toast("Choose the lower frequency first."); return; }
            new AlertDialog.Builder(this).setTitle("Second letter  ·  Bit 1")
                .setItems(Arrays.copyOfRange(names,a+1,names.length),(d2,b)->{
                    zero=a; one=a+b+1; home();
                }).show();
        }).setNegativeButton("Cancel",null).show();
    }
    void chooseLength() {
        String[] names=new String[mode==RANGE ? 3:REPEATS.length];
        for(int i=0;i<names.length;i++) names[i]=time(REPEATS[i]*BLOCK)+"   ·   "+REPEATS[i]+" × 8 s";
        new AlertDialog.Builder(this).setTitle("Integration per bit")
            .setItems(names,(d,i)->{repeats=REPEATS[i];home();}).setNegativeButton("Cancel",null).show();
    }
    void placement() {
        LinearLayout panel=box(null,0,false); pad(panel,22,10);
        line(panel,"Enter the estimated gap between the closest surfaces. Use millimeters.",15,DIM,0);
        EditText field=new EditText(this);
        field.setInputType(InputType.TYPE_CLASS_NUMBER); field.setSingleLine(true);
        field.setHint("Gap in mm"); field.setSelectAllOnFocus(true);
        if(gap>=0) field.setText(""+gap);
        add(panel,field,6,-2);
        Spinner arrangement=new Spinner(this);
        arrangement.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,POS));
        arrangement.setSelection(pos); add(panel,arrangement,6,-2);
        line(panel,"Start a few millimeters apart. Compare different ends at the same gap before range testing.",14,DIM,13);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Receiver placement").setView(panel)
            .setPositiveButton("Save",null).setNegativeButton("Cancel",null).show();
        dialog.getButton(-1).setOnClickListener(v->{
            String x=field.getText().toString().trim();
            if(!x.matches("[0-9]{1,7}")) {field.setError("Enter a whole number in mm");return;}
            gap=Integer.parseInt(x); pos=arrangement.getSelectedItemPosition(); dialog.dismiss(); home();
        });
    }
    void meter() {
        LinearLayout panel=card(15);
        LinearLayout head=box(panel,0,true);
        TextView title=label("MAGNETIC FIELD",12,DIM,true);title.setLetterSpacing(.1f);
        head.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        rate=label("Waiting",13,MINT,true); head.addView(rate);
        level=line(panel,"—  µT",24,WHITE,5);
        add(panel,scope,8,80);
        line(panel,"Last 4 s  ·  centered axes  ·  µT",12,DIM,7);
    }
    void help() {
        new AlertDialog.Builder(this).setTitle("Find a repeatable range")
            .setMessage("1. Unplug the phones, remove magnetic cases and use airplane mode with Wi-Fi and Bluetooth off. Start a few millimeters apart without touching. Select Receive on the phone with a compass.\n\n"+
            "2. Set the gap on the receiver. Choose Calibrate and CPU on both. Tap Start within one second of each other. Keep both still and visible. Try different positions between scans. Compare pilot contrast in Range log.\n\n"+
            "3. If two rates stand out, apply that pair. Enter the same letters on the sender. Try 1 bit. Longer settings repeat each bit with alternating pulse phase. Stop if the phone gets hot.\n\n"+
            "4. For range measurements choose 20 bits and match the pair, source and repeat count. After the receiver finishes, reveal the sender’s code. Enter it on the receiver to score and save.\n\n"+
            "5. At each gap run twice with pulses and once with the matching control under Source on the sender. Keep receiver settings unchanged. Increase gap only between tests.\n\n"+
            "The log stores summaries locally. Export raw samples before leaving results. Vibration, motion and electrical interference can mimic a signal. This experiment measures local effects only.")
            .setPositiveButton("Got it",null).show();
    }
    void listen() {
        boolean need=foreground && !send && level!=null && compass!=null;
        if(need && !listening) {
            scope.reset(); lastSample=0;
            listening=sensors.registerListener(this,compass,8000,0);
            if(!listening) rate.setText("Unavailable");
        } else if(!need && listening) {
            sensors.unregisterListener(this);
            listening=false;
        }
    }
    @Override protected void onResume() { super.onResume(); foreground=true; listen(); }
    @Override protected void onPause() {
        foreground=false;
        if(running) abort("Interrupted. Keep Fluxbit open on both phones during a run.");
        listen(); super.onPause();
    }
    @Override protected void onDestroy() {
        ui.removeCallbacksAndMessages(null); pulse.stop(); super.onDestroy();
    }
    @Override public void onAccuracyChanged(Sensor s,int accuracy) {}
    @Override public void onSensorChanged(SensorEvent e) {
        if(!listening || level==null) return;
        float x=e.values[0], y=e.values[1], z=e.values[2];
        if(!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(z)) return;
        lastSample=e.timestamp;
        scope.add(new Detector.Sample(e.timestamp/1e6,x,y,z));
        if(running && e.timestamp>=startNs && e.timestamp-startNs<plan.duration*1000000L)
            samples.add(new Detector.Sample((e.timestamp-startNs)/1e6,x,y,z));
        if(e.timestamp-lastRefresh>100000000L) {
            lastRefresh=e.timestamp;
            level.setText(fmt("%.2f µT",Math.sqrt(x*x+y*y+z*z)));
            int hz=scope.rate();
            rate.setText(hz>0 ? hz+" Hz" : "Sampling");
            rate.setTextColor(hz<10 ? AMBER : MINT);
            scope.invalidate();
        }
    }

    String utc(long target) {
        java.text.SimpleDateFormat format=new java.text.SimpleDateFormat("HH:mm:ss",Locale.US);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        return format.format(new Date(target))+" UTC";
    }
    void schedule() {
        long target=(System.currentTimeMillis()+74999)/60000*60000;
        new AlertDialog.Builder(this).setTitle("Start at "+utc(target)+"?")
            .setMessage("Use when the phones are out of reach. Both clocks must already agree within one second. Confirm the same UTC time on both screens and keep the apps open.")
            .setPositiveButton("Schedule",(d,i)->startAt(target))
            .setNegativeButton("Cancel",null).show();
    }
    void start() { startAt(0); }
    void startAt(long target) {
        if(running || analyzing) return;
        if(!send && gap<0) { placement(); toast("Save a gap, then start both phones together."); return; }
        if(!send && (!listening || lastSample==0 || SystemClock.elapsedRealtimeNanos()-lastSample>500000000L || scope.rate()<10)) {
            toast("Wait for at least 10 Hz of live readings. If unavailable, switch phones."); return;
        }
        if(!send && mode!=SCAN && scope.rate()<2.2*HZ[one]) {
            toast("Choose a lower pair on both phones. Sensor sampling is too slow."); return;
        }
        if(send && !control && source==1 && !pulse.canVibrate()) { toast("No motor. Try CPU."); return; }
        if(target!=0 && target-System.currentTimeMillis()<1500) {toast("Too late. Schedule again on both phones.");return;}
        samples.clear(); results.clear(); scan=null; spectrum=null;
        note=""; scoredTruth=""; revealed=false; guesses=""; truth="";
        if(send) for(int i=0;i<plan.bits;i++) truth+=(mode==SINGLE && pick<2 ? pick : random.nextInt(2));
        running=true;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        long now=System.currentTimeMillis();
        startEpoch=target==0 ? now : target;
        startNs=SystemClock.elapsedRealtimeNanos()+(startEpoch-now)*1000000L;
        if(send) {
            try { pulse.start(plan,truth,control,startNs); }
            catch(RuntimeException error) { abort("Pulse source unavailable. Try another mode."); return; }
        }
        header();
        tag(root,(send ? "SEND" : "RECEIVE")+"   /   "+SOURCE[source].toUpperCase(Locale.US)+
            (mode==SCAN ? "   /   SCAN" : "   /   "+plan.pair()+"   ×"+plan.repeats),20);
        status=line(root,"",28,WHITE,8);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setMax(plan.duration); add(root,progress,12,12);
        description=line(root,"",16,MINT,8);
        if(!send) meter();
        line(root,send && source==0 && !control ? "Keep still. Stop if the phone feels hot." :
            "Keep both phones still and this screen open.",15,DIM,20);
        add(root,button("Stop experiment",CARD,AMBER,()->abort("Stopped. No score recorded.")),22,-2);
        tick.run();
    }
    final Runnable tick=new Runnable() {
        @Override public void run() {
            if(!running) return;
            int ms=(int)((SystemClock.elapsedRealtimeNanos()-startNs)/1000000L);
            if(send && pulse.failed) { abort("The vibration request failed."); return; }
            if(ms<0) {
                status.setText(utc(startEpoch));
                description.setText("Scheduled   ·   starts in "+time(-ms));
                ui.postDelayed(this,100);
                return;
            }
            if(ms>=plan.duration) { finishRun(); return; }
            if(send && !control && Build.VERSION.SDK_INT>=29 &&
                getSystemService(PowerManager.class).getCurrentThermalStatus()>=PowerManager.THERMAL_STATUS_SEVERE) {
                abort("Stopped for heat. Let the phone cool down."); return;
            }
            int i=ms/BLOCK;
            status.setText(i==0 ? "Quiet baseline" : mode==SCAN ? "Pilot "+i+" of "+plan.channels :
                "Bit "+(1+(i-1)/plan.repeats)+" of "+plan.bits);
            progress.setProgress(ms);
            String stage=i==0 ? "Keep still" : mode==SCAN ? hz(i-1)+" Hz" :
                "Repeat "+(1+(i-1)%plan.repeats)+" of "+plan.repeats;
            description.setText(stage+"   ·   "+time(plan.duration-ms)+" left");
            ui.postDelayed(this,200);
        }
    };
    void stopRun() {
        running=false; ui.removeCallbacks(tick); pulse.stop();
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    void abort(String reason) { stopRun(); note=reason; home(); }
    void finishRun() {
        stopRun();
        if(send) { showResult(); return; }
        analyzing=true; header(); listen();
        line(root,"Analyzing the field…",23,WHITE,24);
        new Thread(()->{
            analyze();
            ui.post(()->{
                if(isDestroyed() || isFinishing()) return;
                analyzing=false;
                if(scan!=null) append(calibration(startEpoch,series,gap,pos,plan,scan));
                showResult();
            });
        },"Fluxbit-analysis").start();
    }
    void analyze() {
        if(mode==SCAN) { scan=new Detector.Scan(samples,plan); return; }
        Detector.Window bg=new Detector.Window(samples,0);
        for(int i=0;i<plan.bits;i++) {
            Detector.Result r=Detector.read(samples,plan,i,bg);
            results.add(r); guesses+=r.bit;
        }
        if(mode==SINGLE) spectrum=new Detector.Window(samples,1).plot();
    }
    String grouped(String s) { return s.replaceAll("(.{5})(?=.)","$1 "); }
    void showResult() {
        header(); listen();
        tag(root,(send ? "SENDER" : "RECEIVER")+"   /   "+SOURCE[source].toUpperCase(Locale.US)+
            (send ? (control ? " CONTROL" : "") : "   /   "+gap+" MM"),19);
        if(mode==SCAN) {
            if(send) {
                line(root,"Sweep complete",26,WHITE,15);
                line(root,"If the receiver found a pair, select the same two letters here. Keep using "+SOURCE[source]+".",16,DIM,12);
                cta("Choose pair for 1 bit",()->{mode=SINGLE; home(); choosePair();});
            } else showScan();
        } else if(send && !revealed) {
            line(root,"Run complete",26,WHITE,14);
            line(root,"Wait until the receiver has recorded its guesses. Keep this screen open until then.",16,DIM,12);
            cta(mode==SINGLE ? "Reveal bit" : "Reveal answer code",()->{revealed=true;showResult();});
        } else {
            LinearLayout panel=card(14);
            if(send && mode==RANGE) {
                tag(panel,"ANSWER CODE",0);
                String key=plan.answer(truth,control);
                TextView code=line(panel,key.substring(0,3)+" "+key.substring(3,6)+" "+key.substring(6),31,MINT,9);
                code.setTypeface(Typeface.MONOSPACE,Typeface.BOLD);
                line(panel,"Enter these 9 digits on the receiver.",15,DIM,10);
                tag(panel,"SELECTED BITS",18);
            } else tag(panel,send ? "SELECTED BIT" : mode==SINGLE ? "RECEIVER GUESS" : "LOCKED GUESSES",0);
            TextView bits=line(panel,grouped(send ? truth : guesses),mode==SINGLE ? 48 : 18,send && mode==RANGE ? WHITE:MINT,8);
            bits.setTypeface(Typeface.MONOSPACE,Typeface.BOLD);
            line(panel,plan.pair()+"   ·   "+hz(zero)+" / "+hz(one)+" Hz   ·   "+repeats+" × 8 s",14,DIM,9);
            if(send) {
                line(panel,control ? "Control. No pulses requested." :
                    "The phone requested pulses. Compare with the receiver to check for a response.",15,DIM,10);
            } else if(mode==SINGLE) {
                Detector.Result r=results.get(0);
                if(r.bit=='?') line(panel,"Inconclusive. Check the sample rate and keep both phones still.",15,AMBER,10);
                else {
                    line(panel,fmt("0    %s Hz     %.4f µT    %.1f×\n1    %s Hz     %.4f µT    %.1f×",hz(zero),r.low,r.score0,hz(one),r.high,r.score1),15,WHITE,12);
                    line(panel,fmt("Votes for 0 / 1    %d / %d   ·   %d usable",r.zeros,r.ones,r.valid),14,DIM,10);
                    line(panel,r.distinct ? "A peak stands out. Use 20 bits to test whether the match repeats." :
                        "Weak or conflicting evidence. A guess is possible in noise.",15,AMBER,10);
                }
            } else {
                line(panel,"A ? marks a tie or insufficient samples.",14,DIM,9);
                scoring();
            }
        }
        if(!send) add(root,button("Save readings as CSV",CARD,MINT,this::export),13,-2);
        add(root,button("New experiment",LINE,WHITE,()->{control=false; home();}),10,-2);
        if(!send) add(root,button("Range log",CARD,MINT,this::log),10,-2);
        if(scan!=null) scanTable();
        if(spectrum!=null) chart(spectrum,"FIRST REPEAT   /   RAW",zero,one);
        if(!send && mode==RANGE) {
            tag(root,"BIT  /  GUESS  /  AMPLITUDE IN µT",20);
            line(root,"                  "+hz(zero)+" Hz      "+hz(one)+" Hz",14,DIM,8);
            for(int i=0;i<results.size();i++) {
                Detector.Result r=results.get(i);
                line(root,fmt("%2d    %c    %8.4f   %8.4f",i+1,r.bit,r.low,r.high),14,
                    r.distinct?MINT:WHITE,6).setTypeface(Typeface.MONOSPACE);
            }
        }
    }
    void showScan() {
        LinearLayout panel=card(12);
        tag(panel,"CALIBRATION   /   "+POS[pos].toUpperCase(Locale.US),0);
        if(scan.found()) {
            int a=scan.first,b=scan.second;
            line(panel,"Pair "+letter(a)+letter(b),30,MINT,9);
            line(panel,"0   "+hz(a)+" Hz       1   "+hz(b)+" Hz",17,WHITE,6);
            line(panel,fmt("Weaker pilot %.1f× above background. Select these letters on the sender too.",scan.quality),15,DIM,11);
            cta("Use pair for 1 bit",()->{zero=a;one=b;mode=SINGLE;home();});
        } else {
            line(panel,"No clear pair",25,AMBER,9);
            line(panel,scan.quiet<0 ? "Too few valid readings. Check the sensor rate or swap phones." :
                "Move closer, try a different edge or swap phones. Keep still during each scan.",15,DIM,10);
            cta("Adjust placement",()->{home();placement();});
        }
        if(scan.quiet>=0) line(panel,"Quietest tested rate   "+hz(scan.quiet)+" Hz",14,DIM,11);
        line(root,"Scan saved. Compare positions at the same gap in the range log. A scan alone cannot establish range.",14,DIM,12);
    }
    void scanTable() {
        tag(root,"PILOTS  /  µT",20);
        line(root,"    Hz     Noise    Pilot    Ratio",14,DIM,9).setTypeface(Typeface.MONOSPACE);
        for(int k=0;k<plan.channels;k++) {
            String value=Double.isNaN(scan.ratio[k]) ? "Insufficient samples" :
                fmt("%7.4f  %7.4f  %5.1f×",scan.noise[k],scan.response[k],scan.ratio[k]);
            line(root,fmt("%c %4s  %s",letter(k),hz(k),value),13,
                scan.first==k || scan.second==k ? MINT : WHITE,8).setTypeface(Typeface.MONOSPACE);
        }
        if(scan.plot!=null) chart(scan.plot,"QUIET BASELINE",scan.first,scan.second);
    }
    void chart(double[] data,String name,int a,int b) {
        LinearLayout panel=card(16); tag(panel,name,0);
        int peak=3;
        for(int i=4;i<data.length;i++) if(data[i]>data[peak]) peak=i;
        line(panel,fmt("Peak %.2f Hz  ·  %.4f µT",peak/6.,data[peak]),16,WHITE,10);
        add(panel,new Spectrum(this,data,a<0?-1:(int)(HZ[a]*6),b<0?-1:(int)(HZ[b]*6)),12,120);
        line(panel,"Three axes  ·  limited by sample rate",13,DIM,9);
    }
    void scoring() {
        tag(root,"ANSWER CODE FROM SENDER",18);
        EditText input=new EditText(this);
        input.setHint("9 digits including leading zeros");
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setTextSize(16); input.setSingleLine(true);
        add(root,input,6,-2);
        score=line(root,"",15,WHITE,6);
        TextView check=button("Score and save",MINT,BG,()->{});
        check.setOnClickListener(v->{
            String code=input.getText().toString().replaceAll("\\s","");
            if(!scoreCode(code)) { input.setError("Check all 9 digits, pair, source and repeats."); return; }
            check.setVisibility(View.GONE);
            input.setEnabled(false);
            getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(input.getWindowToken(),0);
        });
        add(root,check,9,-2);
    }
    boolean scoreCode(String code) {
        int x=plan.parse(code);
        if(x<0 || !scoredTruth.isEmpty()) return false;
        control=x>=(1<<20);
        scoredTruth=bitsOf(x);
        int hits=0,n=0;
        for(int i=0;i<20;i++) if(guesses.charAt(i)!='?') {
            n++; if(guesses.charAt(i)==scoredTruth.charAt(i)) hits++;
        }
        append(trace(startEpoch,series,gap,pos,plan,control,guesses,scoredTruth));
        String msg=n==0 ? "No usable bits." : fmt("%d of %d correct   ·   %d missing\nChance of this many or more matches in one random run   %.4g%%",hits,n,20-n,100*Detector.tail(n,hits));
        score.setText((control ? "Control" : "Active")+" saved at "+gap+" mm\n"+msg+"\nSent   "+grouped(scoredTruth));
        return true;
    }
    String history() { return prefs.getString("history",""); }
    void append(String row) { prefs.edit().putString("history",history()+row).apply(); }
    void log() {
        inLog=true; header(); listen();
        RangeBook book=new RangeBook(history(),series);
        LinearLayout panel=card(14);
        tag(panel,"RANGE LOG   /   SERIES "+series,0);
        line(panel,book.farthest<0 ? "No qualifying gap" : book.farthest+" mm",26,book.farthest<0?WHITE:MINT,10);
        if(book.farthest>=0) line(panel,"Farthest tested gap meeting the rule",15,WHITE,6);
        line(panel,"For the same setup, log at least two active runs with 15–20 hits each and a control with 6–14. All runs need 20 usable bits. This is a screening rule, not proof of transfer.",14,DIM,10);
        add(root,button("Back to setup",ACTIVE,MINT,()->{control=false;home();}),13,-2);
        RangeBook.Placement best=strongest(history(),series,gap,source);
        if(best!=null) {
            LinearLayout rec=card(12);
            tag(rec,"TOP SCAN   /   "+gap+" MM   /   "+SOURCE[source].toUpperCase(Locale.US),0);
            line(rec,best.label(),16,MINT,9);
            line(rec,"Restore this placement by hand. Match the pair on the sender.",14,DIM,7);
            add(rec,button("Use for 20 bits",LINE,WHITE,()->{
                pos=best.pos;zero=best.zero;one=best.one;mode=RANGE;control=false;home();
            }),12,-2);
        }
        if(!history().isEmpty()) add(root,button("Export all series as CSV",CARD,MINT,()->{
            final String csv=HEADER+history();
            save("Fluxbit-log-"+System.currentTimeMillis(),writer->writer.write(csv));
        }),10,-2);
        for(RangeBook.Group g:book.groups) {
            LinearLayout row=card(12);
            line(row,g.gap+" mm   ·   "+g.state(),18,g.passes()?MINT:WHITE,0);
            line(row,g.config,14,DIM,6);
            line(row,g.active+" active   /   "+g.controls+" control",14,DIM,5);
        }
        tag(root,"RECENT RESULTS",18);
        if(book.rows.isEmpty()) line(root,"Calibrations and scored 20-bit runs appear here.",15,DIM,12);
        for(int i=0;i<Math.min(30,book.rows.size());i++) line(root,book.rows.get(i),14,WHITE,14);
        if(!book.rows.isEmpty()) add(root,button("Start new series",CARD,AMBER,()->
            new AlertDialog.Builder(this).setTitle("Start a new series?")
                .setMessage("Use a new series for a different phone pair or environment. Earlier results stay in the CSV export.")
                .setPositiveButton("New series",(d,i)->{prefs.edit().putInt("series",++series).apply();log();})
                .setNegativeButton("Cancel",null).show()),22,-2);
    }
    @Override public void onBackPressed() {
        if(inLog) { control=false; home(); }
        else if(running) abort("Stopped. No score recorded.");
        else super.onBackPressed();
    }
    void export() {
        final String prefix=startEpoch+","+series+","+gap+","+POS[pos]+","+SOURCE[source]+","+
            (mode==SCAN?"scan":mode==SINGLE?"single":scoredTruth.isEmpty()?"unscored":control?"control":"active")+
            ","+plan.repeats+","+(mode==SCAN?",":hz(zero)+","+hz(one))+","+compass.getType()+",";
        final String ref=scoredTruth;
        final Protocol p=plan;
        final ArrayList<Detector.Sample> data=new ArrayList<>(samples);
        final ArrayList<Detector.Result> res=new ArrayList<>(results);
        save("Fluxbit-"+startEpoch,out->{
            out.write("start_ms,series,gap_mm,placement,source,mode,repeats,hz0,hz1,sensor_type,elapsed_ms,x_uT,y_uT,z_uT,block,pilot_hz,bit,guess,truth,amp0_uT,amp1_uT,contrast0,contrast1,valid_repeats\n");
            for(Detector.Sample s:data) {
                int block=(int)(s.ms/BLOCK);
                out.write(prefix+s.ms+","+s.b[0]+","+s.b[1]+","+s.b[2]+","+block+",");
                if(block==0 || p.mode==SCAN) out.write((block==0?"":hz(block-1))+",,,,,,,,\n");
                else {
                    int i=(block-1)/p.repeats;
                    Detector.Result r=res.get(i);
                    out.write(","+(i+1)+","+r.bit+","+(ref.isEmpty()?"":ref.substring(i,i+1))+","+r.low+","+r.high+","+r.score0+","+r.score1+","+r.valid+"\n");
                }
            }
        });
    }
    void save(String name,WriteTask job) {
        Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("text/csv");
        i.putExtra(Intent.EXTRA_TITLE,name+".csv"); pending=job;
        try { startActivityForResult(i,1); }
        catch(android.content.ActivityNotFoundException e) { toast("No document picker installed."); pending=null; }
    }
    @Override protected void onActivityResult(int id,int code,Intent data) {
        super.onActivityResult(id,code,data);
        if(id!=1) return;
        final WriteTask job=pending; pending=null;
        if(code!=RESULT_OK || data==null || data.getData()==null || job==null) return;
        new Thread(()->{
            try {
                try(Writer out=new BufferedWriter(new OutputStreamWriter(getContentResolver().openOutputStream(data.getData()),StandardCharsets.UTF_8))) {
                    job.write(out);
                }
                ui.post(()->toast("CSV saved"));
            } catch(Exception error) { ui.post(()->toast("Could not save CSV. Try another folder.")); }
        }).start();
    }
}
