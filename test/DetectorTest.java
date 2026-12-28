package lab.fluxbit;

import java.util.*;
import static lab.fluxbit.Protocol.*;
import static lab.fluxbit.RangeBook.*;
import static lab.fluxbit.Detector.*;

public class DetectorTest {
    static void check(boolean valid,String reason) {
        if(!valid) throw new AssertionError(reason);
    }
    static ArrayList<Sample> signal(Protocol p,String truth,double offset,int rate,double amp,int seed,boolean line,int corrupt) {
        Random rng=new Random(seed);
        ArrayList<Sample> data=new ArrayList<>();
        for(double t=0;t<p.duration;t+=1000./rate*(.95+.10*rng.nextDouble())) {
            double ms=t-offset;
            int block=(int)(ms/BLOCK);
            double field=0;
            if(block>0 && block<p.blocks) {
                int half=p.half(block,truth);
                if(block==corrupt) half=500;
                if((((int)(ms%BLOCK)/half)%2==0)!=p.reverse(block)) field=block==corrupt ? 20 : amp;
            }
            float x=(float)(40+0.00001*t+0.5*field+.18*rng.nextGaussian());
            float y=(float)(-24-.7*field+.18*rng.nextGaussian()+(line?2*Math.sin(t*Math.PI*.002):0));
            float z=(float)(-5+field+.18*rng.nextGaussian());
            data.add(new Sample(t,x,y,z));
        }
        return data;
    }
    public static void main(String[] args) {
        String truth="10111000100110101100";
        int trials=0, nullHits=0;
        Protocol p=new Protocol(RANGE,0,1,3,1);
        for(int rate:new int[]{12,25,50,100}) for(int offset:new int[]{-980,-300,0,450,980}) {
            ArrayList<Sample> data=signal(p,truth,offset,rate,.45,trials,false,-1);
            Window bg=new Window(data,0);
            ArrayList<Sample> noise=signal(p,truth,offset,rate,0,trials,false,-1);
            Window quiet=new Window(noise,0);
            for(int i=0;i<20;i++) {
                Result r=read(data,p,i,bg);
                check(r.bit==truth.charAt(i),"decode "+i+" "+rate+" "+offset);
                if(read(noise,p,i,quiet).bit==truth.charAt(i)) nullHits++;
                trials++;
            }
        }
        System.out.println(trials+" signal matches. "+nullHits+"/"+trials+" noise matches.");
        Protocol sweep=new Protocol(SCAN,0,1,3,1);
        Scan pilot=new Scan(signal(sweep,"",610,125,.6,42,false,-1),sweep);
        check(pilot.found() && pilot.plot.length==301 && pilot.ratio[9]>2.5,"full sweep");
        Scan slow=new Scan(signal(sweep,"",0,25,.5,42,false,-1),sweep);
        check(Double.isNaN(slow.ratio[9]) && slow.second<7,"sample limit");
        check(!new Scan(new ArrayList<>(),sweep).found(),"missing sweep");
        check(!new Scan(signal(sweep,"",0,125,0,42,false,-1),sweep).found(),"noise sweep");
        Protocol triple=new Protocol(SINGLE,0,1,3,3);
        for(int bad:new int[]{-1,1,2,3}) {
            ArrayList<Sample> data=signal(triple,"1",-750,50,.7,13,true,bad);
            check(read(data,triple,0,new Window(data,0)).bit=='1',"corrupted block "+bad);
        }
        Protocol longRun=new Protocol(SINGLE,0,1,3,75);
        ArrayList<Sample> longData=signal(longRun,"1",800,125,.15,31,true,-1);
        Result extended=read(longData,longRun,0,new Window(longData,0));
        check(extended.bit=='1' && extended.valid==75 && extended.distinct,"long run");
        longData.subList(300,430).clear();
        check(read(longData,longRun,0,new Window(longData,0)).bit=='?',"baseline gap");
        int wins1=0,wins7=0;
        for(int rep:new int[]{1,7}) {
            Protocol faint=new Protocol(RANGE,0,1,3,rep);
            for(int j=0;j<10;j++) {
                List<Sample> d=signal(faint,truth,160,25,.02,113+j,false,-1);
                Window b=new Window(d,0);
                for(int k=0;k<20;k++) if(read(d,faint,k,b).bit==truth.charAt(k)) {
                    if(rep==1) wins1++; else wins7++;
                }
            }
        }
        System.out.println("Faint model: "+wins1+"/200 at 1x vs "+wins7+"/200 at 7x");
        check(wins7>wins1,"faint signal");
        check(Math.abs(tail(20,15)-.020694732666015625)<1e-12,"binomial");
        for(String ref:new String[]{truth,"00000000000000000000","11111111111111111111"}) {
            for(boolean ctrl:new boolean[]{false,true}) {
                String answer=p.answer(ref,ctrl);
                int x=p.parse(answer);
                check(bitsOf(x).equals(ref) && (x>=1<<20)==ctrl,"answer roundtrip");
                check(triple.parse(answer)<0 && p.parse(answer+"1")<0,"mismatch");
            }
        }
        String noise="11111111111111111111";
        String row=trace(1,1,10,0,p,false,truth,truth);
        String ctrl=trace(2,1,10,0,p,true,noise,truth);
        String csv=calibration(3,1,10,0,sweep,pilot)+row+ctrl;
        check(new RangeBook(csv,1).farthest<0,"only one active");
        csv+=row;
        RangeBook book=new RangeBook(csv,1);
        check(book.farthest==10 && book.rows.size()==4,"grouped log");
        check(strongest(csv,1,10,0).zero==pilot.first && strongest(csv,1,11,0)==null,"position match");
        check(new RangeBook(csv,2).farthest<0,"series split");
        check(new RangeBook(csv+trace(4,1,10,0,p,true,truth,truth),1).farthest<0,"failed control");
        check(new RangeBook(csv+trace(4,1,10,0,p,false,"?"+truth.substring(1),truth),1).farthest<0,"missing");
        System.out.println("PASS: sweeps, drift, timing, stationary tone, repeated symbols, missing data, scoring, log.");
    }
}
