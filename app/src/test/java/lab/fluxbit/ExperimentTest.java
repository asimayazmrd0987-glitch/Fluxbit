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

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,manifest=Config.NONE)
public class ExperimentTest {
    @Test public void bothRoles() {
        Application app=RuntimeEnvironment.getApplication();
        SensorManager sensors=(SensorManager)app.getSystemService(Context.SENSOR_SERVICE);
        Sensor compass=ShadowSensor.newInstance(Sensor.TYPE_MAGNETIC_FIELD);
        Shadows.shadowOf(sensors).addSensor(compass);
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
        assertNotNull(a.level);
        assertTrue(a.listening);
        a.send=true; a.method=2; a.home();
        a.start(); assertTrue(a.running);
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(11,TimeUnit.SECONDS);
        assertFalse(a.running); assertEquals(1,a.truth.length());
        a.revealed=true; a.showResult();
        a.send=false; a.home();
        for(int i=0;i<100;i++) a.scope.add(new Detector.Sample(20*i,1,2,3));
        a.lastSample=android.os.SystemClock.elapsedRealtimeNanos();
        a.start(); assertTrue(a.running);
        for(int i=0;i<500;i++) a.samples.add(new Detector.Sample(i*20,1,(i/10)%2,3));
        a.finishRun(); assertEquals("1",a.guesses);
        assertEquals(1,a.results.size()); assertNotNull(a.spectrum);
        a.export(); assertTrue(a.pendingExport.length>1000);
        a.send=true; a.count=20; a.method=0; a.home();
        a.start(); assertEquals(20,a.truth.length()); a.abort("test"); assertFalse(a.running);
        a.send=false; a.home(); a.lastSample=android.os.SystemClock.elapsedRealtimeNanos();
        for(int i=0;i<100;i++) a.scope.add(new Detector.Sample(20*i,1,2,3));
        a.start(); assertTrue(a.running);
        a.finishRun(); assertEquals(20,a.guesses.length());
    }
}
