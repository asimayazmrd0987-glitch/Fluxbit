package lab.fluxbit;

import android.content.Context;
import android.view.View;
import android.graphics.*;
import java.util.Locale;

final class Spectrum extends View {
    private final double[] values;
    private final int last, a, b;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float unit;
    Spectrum(Context c,double[] data,int zero,int one) {
        super(c); values=data; last=data.length-1; a=zero; b=one;
        unit=getResources().getDisplayMetrics().density;
    }
    @Override protected void onDraw(Canvas canvas) {
        float w=getWidth(), h=getHeight()-23*unit;
        double max=1e-12;
        for (int i=3;i<=last;i++) max=Math.max(max,values[i]);
        p.setColor(MainActivity.LINE);
        p.setStrokeWidth(unit);
        for(int j=0;j<=4;j++) canvas.drawLine(0,h*j/4,w,h*j/4,p);
        for(int pass=0;pass<2;pass++) {
            p.setColor(pass==1 ? MainActivity.MINT : Scope.INK[1]);
            p.setStrokeWidth(pass==1 ? 2*unit : Math.max(1,.8f*w/(last-2)));
            for(int i=3;i<=last;i++) {
                if((i==a || i==b)!=(pass==1)) continue;
                float x=(i-2.5f)*w/(last-2);
                canvas.drawLine(x,h,x,(float)(h*(1-values[i]/max)),p);
            }
        }
        p.setTextSize(12*unit);
        p.setColor(MainActivity.DIM);
        p.setTextAlign(Paint.Align.LEFT);
        canvas.drawText("0.5 Hz",0,h+17*unit,p);
        p.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(String.format(Locale.US,"%.1f Hz",last/6.0),w,h+17*unit,p);
    }
}
