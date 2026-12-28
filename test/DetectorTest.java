import lab.fluxbit.Detector;
import java.util.ArrayList;
import java.util.Random;
import static lab.fluxbit.Detector.*;

public class DetectorTest {
    static void check(boolean yes, String what) { if(!yes) throw new AssertionError(what); }
    public static void main(String[] args) {
        Random rng=new Random(457);
        int trials=0, good=0, nullCorrect=0;
        for (int offset:new int[]{-990,-310,0,410,990}) {
            for (int rate:new int[]{12,25,50,100}) {
                ArrayList<Sample> points=new ArrayList<>(), noise=new ArrayList<>();
                String bits="10111000100110101100";
                for (double ms=0;ms<bits.length()*SLOT;ms+=1000.0/rate*(.93+.14*rng.nextDouble())) {
                    double senderMs=ms-offset;
                    int slot=(int)(senderMs/SLOT);
                    double local=senderMs-slot*SLOT-LEAD;
                    double field=0;
                    if (slot<bits.length() && local>=0 && local<ACTIVE &&
                        (int)(local/halfPeriod(bits.charAt(slot)))%2==0) field=.4;
                    float x=(float)(44+0.00002*ms+rng.nextGaussian()*.15);
                    float y=(float)(-24+rng.nextGaussian()*.15);
                    float z=(float)(13+rng.nextGaussian()*.15);
                    points.add(new Sample(ms,(float)(x+field),(float)(y-field*.8),z));
                    noise.add(new Sample(ms,x,y,z));
                }
                for (int i=0;i<bits.length();i++) {
                    Result r=Detector.read(points,i);
                    check(r.bit==bits.charAt(i),"wrong bit at "+offset+" / "+rate+" / "+i);
                    if (r.distinct) good++;
                    if (Detector.read(noise,i).bit==bits.charAt(i)) nullCorrect++;
                    trials++;
                }
            }
        }
        ArrayList<Sample> signal=new ArrayList<>();
        check(Detector.read(signal,0).bit=='?',"empty data");
        for(int i=0;i<10000;i+=20) signal.add(new Sample(i,0,0,0));
        check(Detector.read(signal,0).bit=='?',"tie");
        signal.clear();
        for(int i=0;i<10000;i+=20) signal.add(new Sample(i,0,0,(float)(.75*Math.cos(i*2*Math.PI*.0025))));
        double[] plot=new double[301];
        Result r=Detector.read(signal,0,plot);
        check(plot[15]==r.high && plot[6]==r.low && Double.isNaN(plot[150]),"spectrum and Nyquist");
        check(r.bit=='1' && Math.abs(r.high-.75)<.001 && r.low<.001,"amplitude and phase");
        signal.subList(200,222).clear();
        check(Detector.read(signal,0).bit=='?',"large gap");
        check(Math.abs(Detector.tail(20,15)-.020694732666015625)<1e-12,"chance tail");
        check(Detector.tail(20,0)==1 && Detector.tail(20,20)==1./1048576,"endpoints");
        System.out.println("Synthetic square waves: "+trials+" correct, "+good+" distinct. Matched noise-only guesses: "+nullCorrect+"/"+trials+".");
        System.out.println("PASS: jitter, offsets, drift, axes, gap rejection, tie, amplitude, chance score.");
    }
}
