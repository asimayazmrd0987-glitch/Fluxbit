package lab.fluxbit;

import android.app.Application;
import android.hardware.*;
import android.content.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.*;
import static org.junit.Assert.*;
import java.util.concurrent.TimeUnit;
import java.io.StringWriter;
import static lab.fluxbit.Protocol.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,manifest=Config.NONE,qualifiers="w360dp-h740dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ExperimentTest {
    static void ready(MainActivity a) {
        a.scope.reset();
        for(int i=0;i<200;i++) a.scope.add(new Detector.Sample(10*i,1,2,3));
        a.lastSample=android.os.SystemClock.elapsedRealtimeNanos();
        a.start();
        assertTrue(a.running);
    }
    static void data(MainActivity a,String code) {
        for(int t=0;t<a.plan.duration;t+=10) {
            int b=t/BLOCK;
            int high=b==0 ? 0 : ((t%BLOCK)/a.plan.half(b,code))%2;
            a.samples.add(new Detector.Sample(t,high,2,3));
        }
        a.stopRun(); a.analyze(); a.showResult();
    }
    static void validateCsv(MainActivity a) throws Exception {
        a.export();
        StringWriter csv=new StringWriter();
        a.pending.write(csv);
        String[] lines=csv.toString().split("\n");
        assertEquals(a.samples.size()+1,lines.length);
        for(String row:lines) assertEquals(24,row.split(",",-1).length);
    }
    @Test public void workflow() throws Exception {
        Application app=RuntimeEnvironment.getApplication();
        SensorManager sensors=(SensorManager)app.getSystemService(Context.SENSOR_SERVICE);
        Sensor compass=ShadowSensor.newInstance(Sensor.TYPE_MAGNETIC_FIELD);
        Shadows.shadowOf(sensors).addSensor(compass);
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
        assertNotNull(a.level);
        assertTrue(a.listening);
        a.gap=5; a.home();
        render(a,"calibrate");
        ready(a); data(a,"");
        assertTrue(a.scan.found()); render(a,"scan");
        validateCsv(a);
        a.mode=SINGLE; a.home(); ready(a); data(a,"1");
        assertEquals("1",a.guesses);
        assertEquals(1,a.results.size()); assertNotNull(a.spectrum);
        validateCsv(a);
        a.send=true; a.mode=RANGE; a.control=true; a.home();
        render(a,"transmit");
        a.startAt(System.currentTimeMillis()+10000); assertTrue(a.running);
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(5,TimeUnit.SECONDS);
        assertTrue(a.description.getText().toString().contains("Scheduled"));
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(5,TimeUnit.SECONDS);
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(169,TimeUnit.SECONDS);
        assertFalse(a.running); assertEquals(20,a.truth.length()); assertFalse(a.revealed);
        a.revealed=true; a.showResult(); render(a,"code");
        String bits="00110100101001011101";
        String answer=a.plan.answer(bits,false);
        a.control=false; a.send=false; a.home();
        ready(a); data(a,bits);
        assertEquals(bits,a.guesses);
        assertFalse(a.scoreCode("abc"));
        assertTrue(a.scoreCode(answer)); assertFalse(a.scoreCode(answer));
        validateCsv(a);
        a.log(); render(a,"log");
        assertEquals(1,new RangeBook(a.history(),1).groups.size());
        a.send=true; a.home(); a.start(); assertTrue(a.running);
        a.abort("test"); assertFalse(a.running);
    }
    // Optionally capture a test layout if fluxbit.render names a local directory.
    static void render(MainActivity a,String name) throws Exception {
        String dir=System.getProperty("fluxbit.render");
        if(dir==null) return;
        android.view.View v=a.scroll;
        v.measure(android.view.View.MeasureSpec.makeMeasureSpec(720,1073741824),android.view.View.MeasureSpec.makeMeasureSpec(1480,1073741824));
        v.layout(0,0,720,1480);
        android.graphics.Bitmap bm=android.graphics.Bitmap.createBitmap(720,1480,android.graphics.Bitmap.Config.ARGB_8888);
        v.draw(new android.graphics.Canvas(bm));
        try(java.io.FileOutputStream out=new java.io.FileOutputStream(dir+"/"+name+".png")) {
            bm.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);
        }
    }
}
