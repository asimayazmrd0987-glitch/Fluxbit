package lab.fluxbit;

import android.content.Context;
import android.os.*;
import java.util.ArrayList;
import java.util.concurrent.locks.LockSupport;

/** Bounded foreground experiment. No file access, external inputs or services. */
final class Pulse {
    private final ArrayList<Thread> workers = new ArrayList<>();
    private final Vibrator vibrator;
    private boolean vibrating;
    volatile boolean failed;
    private volatile double sink;
    Pulse(Context context) { vibrator=context.getSystemService(Vibrator.class); }
    boolean canVibrate() { return vibrator!=null && vibrator.hasVibrator(); }

    private static void waitUntil(long target) {
        long delay;
        while (!Thread.currentThread().isInterrupted() &&
               (delay=target-SystemClock.elapsedRealtimeNanos())>0) LockSupport.parkNanos(delay);
    }

    void start(Protocol plan,String truth,boolean control,long startNs) {
        failed=false;
        if(control) return;
        if(plan.source==1) {
            vibrating=true;
            Thread t=new Thread(()->{
                try {
                    for(int i=1;i<plan.blocks;i++) {
                        int half=plan.half(i,truth);
                        long[] pattern=new long[Protocol.BLOCK/half+1];
                        int index=plan.reverse(i) ? 0 : 1;
                        for(int j=0;j<Protocol.BLOCK/half;j++) pattern[index++]=half;
                        waitUntil(startNs+i*Protocol.BLOCK*1000000L);
                        synchronized(Pulse.this) {
                            if(!vibrating || Thread.currentThread().isInterrupted()) return;
                            vibrator.vibrate(VibrationEffect.createWaveform(pattern,-1));
                        }
                    }
                } catch(RuntimeException error) { failed=true; }
            },"Fluxbit-motor");
            workers.add(t); t.start(); return;
        }
        int count=Math.min(3,Math.max(1,Runtime.getRuntime().availableProcessors()-1));
        for(int i=0;i<count;i++) {
            Thread t=new Thread(()->{
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
                double acc=1;
                waitUntil(startNs+Protocol.BLOCK*1000000L);
                while(!Thread.currentThread().isInterrupted()) {
                    int ms=(int)((SystemClock.elapsedRealtimeNanos()-startNs)/1000000L);
                    int block=ms/Protocol.BLOCK;
                    if(block>=plan.blocks) break;
                    int local=ms%Protocol.BLOCK, half=plan.half(block,truth);
                    if(((local/half)%2==1) != plan.reverse(block)) {
                        waitUntil(startNs+(ms+half-local%half)*1000000L);
                    } else {
                        for(int j=0;j<6000;j++) acc=Math.sqrt(acc+j);
                        sink=acc;
                    }
                }
            },"Fluxbit-load-"+i);
            workers.add(t); t.start();
        }
    }
    synchronized void stop() {
        for(Thread t:workers) t.interrupt();
        workers.clear();
        if(vibrating) vibrator.cancel();
        vibrating=false;
    }
}
