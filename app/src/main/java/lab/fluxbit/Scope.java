package lab.fluxbit;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import java.util.ArrayDeque;
import java.util.Locale;

final class Scope extends View {
    static final int[] INK={0xff68edcc,0xff98acff,0xffffb678};
    private final ArrayDeque<Detector.Sample> samples=new ArrayDeque<>();
    private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float unit;
    private final Path path=new Path();

    Scope(Context context) { super(context); unit=getResources().getDisplayMetrics().density; }
    void add(Detector.Sample s) {
        samples.add(s);
        while (samples.size()>1200 || s.ms-samples.getFirst().ms>4000) samples.removeFirst();
    }
    void reset() { samples.clear(); invalidate(); }
    int rate() {
        if (samples.size()<2) return 0;
        double duration=samples.getLast().ms-samples.getFirst().ms;
        return duration<300 ? 0 : (int)Math.round(1000*(samples.size()-1)/duration);
    }
    @Override protected void onDraw(Canvas c) {
        float w=getWidth(), h=getHeight()-25*unit;
        pen.setStyle(Paint.Style.STROKE);
        pen.setStrokeWidth(unit);
        pen.setColor(0xff273747);
        for(int i=0;i<=8;i++) c.drawLine(i*w/8,0,i*w/8,h,pen);
        for(int i=0;i<=4;i++) c.drawLine(0,i*h/4,w,i*h/4,pen);
        if (samples.isEmpty()) return;
        double end=samples.getLast().ms;
        double[] avg=new double[3];
        for(Detector.Sample s:samples) for(int k=0;k<3;k++) avg[k]+=s.b[k]/(double)samples.size();
        double peak=.25;
        for(Detector.Sample s:samples) for(int k=0;k<3;k++) peak=Math.max(peak,Math.abs(s.b[k]-avg[k]));
        for(int k=0;k<3;k++) {
            path.reset();
            boolean first=true;
            for(Detector.Sample s:samples) {
                float x=(float)(w*(1+(s.ms-end)/4000));
                float y=(float)(h*(.5-.46*(s.b[k]-avg[k])/peak));
                if(first) path.moveTo(x,y); else path.lineTo(x,y);
                first=false;
            }
            pen.setStyle(Paint.Style.STROKE);
            pen.setStrokeWidth(1.35f*unit);
            pen.setColor(INK[k]);
            c.drawPath(path,pen);
            pen.setStyle(Paint.Style.FILL);
            pen.setTextSize(12*unit);
            c.drawText(String.format(Locale.US,"%c  %.1f",(char)('X'+k),samples.getLast().b[k]),k*w/3,h+19*unit,pen);
        }
    }
}
