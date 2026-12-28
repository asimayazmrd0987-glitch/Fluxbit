package lab.fluxbit;

import android.content.Context;
import android.os.*;
import java.util.ArrayList;
import java.util.concurrent.locks.LockSupport;

/** A bounded foreground experiment. It never reads any personal data. */
final class Pulse {
    private final ArrayList<Thread> workers = new ArrayList<>();
    private final Vibrator vibrator;
    private boolean vibrating;
    private volatile double sink;
    Pulse(Context context) { vibrator = context.getSystemService(Vibrator.class); }
    boolean canVibrate() { return vibrator != null && vibrator.hasVibrator(); }

    void start(String bits, int method, long startNs) {
        if (method==2) return; // Null control
        if (method==1) {
            ArrayList<Long> timing=new ArrayList<>();
            for (int i=0;i<bits.length();i++) {
                int half=Detector.halfPeriod(bits.charAt(i));
                for (int t=0;t<Detector.ACTIVE;t+=2*half) {
                    // Each pair is OFF, ON. Carry the preceding half-period across slots.
                    long off = half;
                    if (t==0) off=Detector.LEAD+(i==0 ? 0 : Detector.halfPeriod(bits.charAt(i-1)));
                    timing.add(off);
                    timing.add((long)half);
                }
            }
            long[] waveform=new long[timing.size()];
            for (int i=0;i<waveform.length;i++) waveform[i]=timing.get(i);
            vibrating=true;
            vibrator.vibrate(VibrationEffect.createWaveform(waveform, -1));
            return;
        }
        int count=Math.min(3,Math.max(1,Runtime.getRuntime().availableProcessors()-1));
        for (int i=0;i<count;i++) {
            Thread thread=new Thread(() -> {
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
                double acc=1;
                while (!Thread.currentThread().isInterrupted()) {
                    long ms=(SystemClock.elapsedRealtimeNanos()-startNs)/1000000L;
                    int slot=(int)(ms/Detector.SLOT);
                    if (slot>=bits.length()) break;
                    int local=(int)(ms%Detector.SLOT)-Detector.LEAD;
                    int half=Detector.halfPeriod(bits.charAt(slot));
                    if (local<0 || (local/half)%2==1) {
                        int wait=local<0 ? -local : half-local%half;
                        LockSupport.parkNanos(1000000L*wait);
                    } else {
                        for (int j=0;j<12000;j++) acc=Math.sqrt(acc+j);
                        sink=acc;
                    }
                }
            },"Fluxbit-pulse-"+i);
            workers.add(thread);
            thread.start();
        }
    }

    void stop() {
        for (Thread thread:workers) thread.interrupt();
        workers.clear();
        if (vibrating) vibrator.cancel();
        vibrating=false;
    }
}
