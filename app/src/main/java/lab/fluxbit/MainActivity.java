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

public class MainActivity extends Activity implements SensorEventListener {
    static final int BG=0xff0b111b, CARD=0xff141f2e, LINE=0xff273747, ACTIVE=0xff25443f,
        MINT=0xff68edcc, WHITE=0xfff3f6fc, DIM=0xffb0bfd2, AMBER=0xffffb678;
    static final String[] METHODS={"CPU","Vibration","Control"};
    final Handler ui=new Handler(Looper.getMainLooper());
    final SecureRandom random=new SecureRandom();
    final ArrayList<Detector.Sample> samples=new ArrayList<>();
    final ArrayList<Detector.Result> results=new ArrayList<>();
    boolean send, running, foreground, listening, revealed;
    int count=1, method=0, pick=2;
    long startNs, lastRefresh, startEpoch, lastSample;
    String truth="", guesses="", note="", scored="", scoredTruth="";
    SensorManager sensors;
    Sensor compass;
    Pulse pulse;
    ScrollView scroll;
    LinearLayout root;
    Scope scope;
    TextView level, rate, status, description, score;
    ProgressBar progress;
    byte[] pendingExport;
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
        TextView title=label("Fluxbit",25,WHITE,true); pad(title,10,0);
        row.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        if(!running) row.addView(button("Guide",CARD,MINT,this::help));
        scroll.post(()->scroll.scrollTo(0,0));
    }
    void home() {
        header();
        options(root,new String[]{"Receive","Send"},send ? 1:0,i->{
            send=i==1; note=""; home();
        });
        if(!note.isEmpty()) line(root,note,14,AMBER,10);
        if(send) {
            tag(root,"PULSE SOURCE",19);
            options(root,METHODS,method,i->{method=i; home();});
            line(root,method==0 ? "Alternates processor load to vary battery current. Stop if the phone feels hot." :
                method==1 ? "Pulses the motor. Keep phones on separate supports to reduce motion artifacts." :
                "No pulses. Use this run to check for chance matches or background interference.",14,DIM,8);
        } else {
            meter();
        }
        tag(root,"TRIALS",18);
        options(root,new String[]{"1 bit  ·  10 s","20 bits  ·  3m 20s"},count==1 ? 0:1,i->{count=i==0?1:20;home();});
        if(send && count==1) {
            tag(root,"BIT TO SEND",18);
            options(root,new String[]{"0","1","Random"},pick,i->{pick=i; home();});
        }
        line(root,count==20 ? "Use 20 random bits on both phones. Tap Start together, within 1 second. Keep both still." :
            "Place the phones a few millimeters apart. Tap Start on both within 1 second, then keep still.",15,WHITE,15);
        boolean blocked=(send && method==1 && !pulse.canVibrate()) || (!send && compass==null);
        if(!blocked) {
            cta(send ? (method==2 ? "Start control" : "Start sending") : "Start receiving",this::start);
        } else line(root,send ? "No vibration motor. Choose CPU." : "No magnetic sensor. Use this phone as the sender.",15,AMBER,12);
        TextView caption=line(root,"0  =  1 Hz      •      1  =  2.5 Hz",13,DIM,13);
        caption.setGravity(Gravity.CENTER);
        listen();
    }
    void meter() {
        LinearLayout panel=card(15);
        LinearLayout head=box(panel,0,true);
        TextView title=label("MAGNETIC FIELD",12,DIM,true);title.setLetterSpacing(.1f);
        head.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        rate=label("Waiting",13,MINT,true); head.addView(rate);
        level=line(panel,"—  µT",29,WHITE,5);
        add(panel,scope,12,110);
        line(panel,"4 seconds  ·  centered axes  ·  µT",12,DIM,7);
    }
    void help() {
        new AlertDialog.Builder(this).setTitle("Two-phone field test")
            .setMessage("1. Open Send on one phone and Receive on the other. No pairing or internet is needed. Unplug both, remove magnetic cases and turn off radios for a cleaner test.\n\n"+
            "2. Start with CPU. Put the phones side by side, edges a few millimeters apart, without touching. Try different ends between runs. Hold both still during each run.\n\n"+
            "3. Choose the same trial count. Tap Start together within one second. Keep both apps visible. Each bit has two seconds of quiet followed by eight seconds of pulses.\n\n"+
            "4. The receiver compares 1 Hz and 2.5 Hz on all three compass axes. A guess is possible even in noise. A question mark means missing data or a tie.\n\n"+
            "5. For a blind test, run 20 bits. Reveal the sender’s bits only after recording the guesses. Repeat with Control and with greater separation. Vibration can move the receiver and mimic a signal.\n\n"+
            "This tests local changes only. No long-distance operation is expected. Data stays in memory until the next run or app exit unless you save CSV.")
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
        if(running && e.timestamp>=startNs && e.timestamp-startNs<count*Detector.SLOT*1000000L)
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

    void start() {
        if(running) return;
        if(!send && (!listening || lastSample==0 || SystemClock.elapsedRealtimeNanos()-lastSample>500000000L || scope.rate()<10)) {
            toast("Wait for a live reading of at least 10 Hz. If unavailable, switch phones."); return;
        }
        samples.clear(); results.clear(); note=""; scored=""; scoredTruth=""; revealed=false;
        guesses=""; truth="";
        if(send) for(int i=0;i<count;i++) truth+=(count==1 && pick<2 ? pick : random.nextInt(2));
        running=true;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        startEpoch=System.currentTimeMillis();
        startNs=SystemClock.elapsedRealtimeNanos();
        if(send) {
            try { pulse.start(truth,method,startNs); }
            catch(RuntimeException error) { abort("Pulse source unavailable. Try another mode."); return; }
        }
        header();
        tag(root,send ? METHODS[method].toUpperCase(Locale.US)+"  /  SENDER" : "RECEIVER",24);
        status=line(root,"",30,WHITE,8);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setMax(count*Detector.SLOT);
        add(root,progress,12,12);
        description=line(root,"",16,MINT,8);
        if(!send) meter();
        line(root,send && method==0 ? "Keep still. Stop if the phone gets hot." : "Keep both phones still and this screen open.",15,DIM,20);
        add(root,button("Stop experiment",CARD,AMBER,()->abort("Stopped. No score recorded.")),22,-2);
        tick.run();
    }
    final Runnable tick=new Runnable() {
        @Override public void run() {
            if(!running) return;
            int ms=(int)((SystemClock.elapsedRealtimeNanos()-startNs)/1000000L);
            if(ms>=count*Detector.SLOT) { finishRun(); return; }
            if(send && method==0 && Build.VERSION.SDK_INT>=29 &&
                getSystemService(PowerManager.class).getCurrentThermalStatus()>=PowerManager.THERMAL_STATUS_SEVERE) {
                abort("Stopped for heat. Let the phone cool before another test."); return;
            }
            int i=ms/Detector.SLOT;
            status.setText("Bit "+(i+1)+" of "+count);
            progress.setProgress(ms);
            String stage=ms%Detector.SLOT<Detector.LEAD ? "Settling" : !send ? "Recording" : method==2 ? "Control" : "Pulsing";
            description.setText(stage+"   ·   "+((count*Detector.SLOT-ms+999)/1000)+" s left");
            ui.postDelayed(this,100);
        }
    };
    void stopRun() {
        running=false;
        ui.removeCallbacks(tick);
        pulse.stop();
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    void abort(String reason) { stopRun(); note=reason; home(); }
    void finishRun() {
        stopRun();
        spectrum=count==1 && !send ? new double[301] : null;
        if(!send) for(int i=0;i<count;i++) {
            Detector.Result r=Detector.read(samples,i,spectrum);
            results.add(r); guesses+=r.bit;
        }
        showResult();
    }
    String grouped(String s) { return s.replaceAll("(.{5})(?=.)","$1 "); }
    void showResult() {
        header(); listen();
        tag(root,send ? METHODS[method].toUpperCase(Locale.US)+"  /  FINISHED" : "RECEIVER  /  FINISHED",22);
        if(send && !revealed) {
            line(root,"Run complete",27,WHITE,14);
            line(root,"Record the receiver’s guesses before revealing the selected bits.",16,DIM,12);
            cta(count==1 ? "Reveal bit" : "Reveal 20 bits",()->{revealed=true; showResult();});
        } else {
            LinearLayout panel=card(15);
            tag(panel,send ? "SELECTED" : "RECEIVER GUESS"+(count==1 ? "" : "ES"),0);
            TextView code=line(panel,grouped(send ? truth : guesses),count==1 ? 50 : 19,MINT,8);
            code.setTypeface(Typeface.MONOSPACE,Typeface.BOLD);
            if(send) {
                line(panel,method==2 ? "Control run. No pulses were requested." :
                    "Compare with the receiver. Actual field strength depends on the hardware.",15,DIM,9);
            } else {
                int distinct=0;
                for(Detector.Result r:results) if(r.distinct) distinct++;
                if(count==1) {
                    Detector.Result r=results.get(0);
                    if(!Double.isNaN(r.low))
                        line(panel,fmt("0   /   1 Hz       %.4f µT\n1   /   2.5 Hz    %.4f µT\nNearby bins   %.4f µT",r.low,r.high,r.floor),15,WHITE,9);
                    line(panel,r.bit=='?' ? "Inconclusive. Sensor gaps or equal readings." :
                        r.distinct ? "One tone stands out. A single match can still happen by chance." :
                        "Weak separation. This guess could easily be noise.",15,AMBER,10);
                } else {
                    line(panel,distinct+" of 20 had a distinct tone. "+(guesses.contains("?") ?
                        "A ? means a tie or sensor gap." : "Noise can also produce guesses."),14,DIM,10);
                    scoring();
                }
            }
            if(!send) add(root,button("Save readings as CSV",CARD,MINT,this::export),14,-2);
        }
        add(root,button("New experiment",LINE,WHITE,this::home),12,-2);
        if(spectrum!=null && !Double.isNaN(results.get(0).low)) {
            LinearLayout chart=card(18);
            tag(chart,"FREQUENCY SPECTRUM",0);
            int peak=6, end=6;
            for(int j=6;j<spectrum.length && Double.isFinite(spectrum[j]);j++) {
                if(spectrum[j]>spectrum[peak]) peak=j;
                end=j;
            }
            line(chart,fmt("Peak at %.2f Hz  ·  %.4f µT",peak/6.0,spectrum[peak]),16,WHITE,10);
            add(chart,new Spectrum(this,spectrum,end),14,122);
            line(chart,"Mint marks 1 Hz and 2.5 Hz. The sensor rate limits the range.",13,DIM,8);
        }
        if(!send && count>1) {
            tag(root,"AMPLITUDES  /  µT",22);
            line(root,"Bit      Guess       1 Hz       2.5 Hz",14,DIM,10).setTypeface(Typeface.MONOSPACE);
            for(int i=0;i<count;i++) {
                Detector.Result r=results.get(i);
                line(root,fmt("%2d         %c     %8.4f     %8.4f",i+1,r.bit,r.low,r.high),14,r.distinct?MINT:WHITE,6).setTypeface(Typeface.MONOSPACE);
            }
        }
    }
    void scoring() {
        tag(root,"COMPARE WITH SENDER",19);
        EditText input=new EditText(this);
        input.setHint("Enter the 20 revealed bits");
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setTypeface(Typeface.MONOSPACE); input.setTextSize(16);
        input.setSingleLine(true);
        add(root,input,6,-2);
        score=line(root,"",15,WHITE,6);
        TextView check=button("Score blind test",MINT,BG,()->{
            String value=input.getText().toString().replaceAll("\\s","");
            if(!value.matches("[01]{20}")) { input.setError("Enter exactly 20 zeros and ones"); return; }
            int hits=0, n=0;
            for(int i=0;i<count;i++) if(guesses.charAt(i)!='?') {
                n++; if(guesses.charAt(i)==value.charAt(i)) hits++;
            }
            scoredTruth=value;
            scored=n==0 ? "No usable bits." : fmt("%d of %d correct  ·  %d missing\nChance of this many or more matches with independent random bits: %.4g%%. Repeat with Control.",hits,n,count-n,100*Detector.tail(n,hits));
            score.setText(scored);
            input.clearFocus();
            getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(input.getWindowToken(),0);
        });
        add(root,check,9,-2);
        input.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            public void onTextChanged(CharSequence s,int start,int before,int count) { score.setText(""); scoredTruth=""; }
            public void afterTextChanged(android.text.Editable s) {}
        });
    }
    void export() {
        Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("text/csv");
        i.putExtra(Intent.EXTRA_TITLE,"Fluxbit-"+startEpoch+".csv");
        StringBuilder csv=new StringBuilder("start_unix_ms,elapsed_ms,x_uT,y_uT,z_uT,slot,guess,amp_1Hz_uT,amp_2_5Hz_uT,noise_uT,distinct,entered_bit,sensor_type\n");
        for(Detector.Sample s:samples) {
            int n=(int)(s.ms/Detector.SLOT);
            Detector.Result r=results.get(n);
            csv.append(startEpoch).append(',').append(s.ms).append(',').append(s.b[0]).append(',').append(s.b[1]).append(',').append(s.b[2])
                .append(',').append(n+1).append(',').append(r.bit).append(',').append(r.low).append(',').append(r.high).append(',').append(r.floor)
                .append(',').append(r.distinct).append(',').append(scoredTruth.isEmpty() ? "" : scoredTruth.substring(n,n+1))
                .append(',').append(compass.getType()).append('\n');
        }
        pendingExport=csv.toString().getBytes(StandardCharsets.UTF_8);
        try { startActivityForResult(i,1); }
        catch(android.content.ActivityNotFoundException e) { toast("No document picker installed."); pendingExport=null; }
    }
    @Override protected void onActivityResult(int id,int code,Intent data) {
        super.onActivityResult(id,code,data);
        if(id!=1) return;
        final byte[] bytes=pendingExport;
        pendingExport=null;
        if(code!=RESULT_OK || data==null || data.getData()==null || bytes==null) return;
        new Thread(()->{
            try {
                try(OutputStream out=getContentResolver().openOutputStream(data.getData())) {
                    if(out==null) throw new IOException();
                    out.write(bytes);
                }
                ui.post(()->toast("CSV saved"));
            } catch(Exception error) { ui.post(()->toast("Could not save CSV. Try another folder.")); }
        }).start();
    }
}
