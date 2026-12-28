package lab.fluxbit;

import java.util.*;

final class Detector {
    static final class Sample {
        final double ms;
        final float[] b;
        Sample(double ms,float x,float y,float z) { this.ms=ms; b=new float[]{x,y,z}; }
    }

    /** One complex coefficient per axis, aligned to the receiver's block boundaries. */
    static double norm(double[] a) {
        double p=0;
        for(double x:a) p+=x*x;
        return Math.sqrt(p);
    }
    static double median(double[] x) {
        double[] y=x.clone(); Arrays.sort(y);
        return (y[(y.length-1)/2]+y[y.length/2])/2;
    }
    static final class Window {
        final int n;
        final double[] t;
        final double[][] xyz;
        final boolean ok;
        final double rate;
        Window(List<Sample> list,int block) {
            int start=block*Protocol.BLOCK+1000;
            int lo=0, hi=list.size();
            while(lo<hi) {
                int mid=(lo+hi)>>>1;
                if(list.get(mid).ms<start) lo=mid+1; else hi=mid;
            }
            int end=lo;
            while(end<list.size() && list.get(end).ms<start+6000) end++;
            n=end-lo;
            t=new double[n]; xyz=new double[3][n];
            double previous=start, gap=0, meanT=0;
            double[] mean=new double[3], slope=new double[3];
            for(int j=0;j<n;j++) {
                Sample s=list.get(lo+j);
                gap=Math.max(gap,s.ms-previous);
                previous=s.ms;
                t[j]=(s.ms-start)/1000; meanT+=t[j];
                for(int k=0;k<3;k++) mean[k]+=(xyz[k][j]=s.b[k]);
            }
            rate=n/6.0;
            ok=n>=60 && gap<=250 && start+6000-previous<=250;
            if(!ok) return;
            meanT/=n;
            for(int k=0;k<3;k++) mean[k]/=n;
            double var=0;
            for(int j=0;j<n;j++) {
                double dt=t[j]-meanT;
                var+=dt*dt;
                for(int k=0;k<3;k++) slope[k]+=(xyz[k][j]-mean[k])*dt;
            }
            double total=0;
            for(int j=0;j<n;j++) {
                double w=.5-.5*Math.cos(2*Math.PI*t[j]/6);
                total+=w;
                for(int k=0;k<3;k++) xyz[k][j]=w*(xyz[k][j]-mean[k]-slope[k]*(t[j]-meanT)/var);
            }
            for(int k=0;k<3;k++) for(int j=0;j<n;j++) xyz[k][j]*=2/total;
        }
        boolean supports(double f) { return ok && f*2.2<=rate; }
        // Quadrature matched filters on actual timestamps, no assumed uniform rate.
        double[] tone(double f) {
            double[] z=new double[6];
            for(int j=0;j<n;j++) {
                double phase=2*Math.PI*f*t[j];
                double re=Math.cos(phase), im=Math.sin(phase);
                for(int k=0;k<3;k++) {
                    z[k]+=xyz[k][j]*re;
                    z[k+3]+=xyz[k][j]*im;
                }
            }
            return z;
        }
        double floor(double f,double other) {
            double[] values=new double[6];
            int count=0;
            for(int d=3;d<=24 && count<values.length;d++) for(int sign:new int[]{-1,1}) {
                double x=f+sign*d/6.;
                if(count<values.length && x>=.45 && x<rate/2 && Math.abs(x-other)>.4)
                    values[count++]=norm(tone(x));
            }
            return count==0 ? Double.NaN : Math.max(1e-7,median(Arrays.copyOf(values,count)));
        }
        double[] plot() {
            if(!ok) return null;
            int end=Math.min(300,(int)(rate*6/2.2));
            double[] s=new double[end+1];
            for(int i=3;i<=end;i++) s[i]=norm(tone(i/6.0));
            return s;
        }
    }

    static final class Scan {
        final double[] noise,response,ratio,plot;
        int first=-1, second=-1, quiet=-1;
        double quality;
        Scan(List<Sample> samples,Protocol p) {
            Window bg=new Window(samples,0);
            plot=bg.plot();
            int size=p.channels;
            noise=new double[size]; response=new double[size]; ratio=new double[size];
            Arrays.fill(ratio,Double.NaN);
            for(int i=0;i<size;i++) {
                double f=Protocol.HZ[i];
                Window pilot=new Window(samples,i+1);
                if(!bg.supports(f) || !pilot.supports(f)) continue;
                double base=norm(bg.tone(f));
                noise[i]=Math.max(base,bg.floor(f,-1));
                response[i]=norm(pilot.tone(f));
                ratio[i]=response[i]/Math.max(noise[i],pilot.floor(f,-1));
                if(quiet<0 || noise[i]<noise[quiet]) quiet=i;
            }
            // Avoid pairing a square wave with one of its strongest odd harmonics.
            for(int a=0;a<size;a++) for(int b=a+1;b<size;b++) {
                double r=Protocol.HZ[b]/Protocol.HZ[a];
                if(r==3 || r==5 || r==7) continue;
                double q=Math.min(ratio[a],ratio[b]);
                if(q>=2.5 && q>quality) { first=a; second=b; quality=q; }
            }
        }
        boolean found() { return first>=0; }
    }

    static final class Result {
        final char bit;
        final boolean distinct;
        final int valid,zeros,ones;
        final double low,high,score0,score1;
        Result(char b,int v,int z,int o,double a,double h,double s0,double s1) {
            bit=b; valid=v; zeros=z; ones=o; low=a; high=h; score0=s0; score1=s1;
            distinct=b!='?' && Math.max(s0,s1)>Math.max(2.5,1.8*Math.min(s0,s1))
                && (b=='0' ? s0>s1 : s1>s0);
        }
    }
    static final class Bank {
        final double f,other,base;
        final double[] reference, sum=new double[6];
        double power, magnitude, score;
        int valid;
        Bank(Window bg,double f,double other) {
            this.f=f; this.other=other;
            reference=bg.tone(f);
            double floor=bg.floor(f,other), line=norm(reference);
            // Shrink the quiet reference toward zero for noise-dominated bins.
            double gain=Math.max(0,1-4*floor*floor/Math.max(1e-20,line*line));
            for(int j=0;j<6;j++) reference[j]*=gain;
            base=Math.max(floor,line*.35);
        }
        double add(Window w,boolean reverse) {
            double[] vec=w.tone(f);
            double sigma=Math.max(base,w.floor(f,other));
            for(int k=0;k<6;k++) {
                vec[k]-=reference[k];
                sum[k]+=(reverse ? -1 : 1)*vec[k];
            }
            valid++;
            power+=sigma*sigma;
            return norm(vec)/sigma;
        }
        void finish() { magnitude=norm(sum)/valid; score=norm(sum)/Math.sqrt(power); }
    }
    static Result read(List<Sample> samples,Protocol p,int bit,Window bg) {
        double f=Protocol.HZ[p.zero], g=Protocol.HZ[p.one];
        if(!bg.supports(g) || !bg.supports(f)) return missing(0);
        Bank a=new Bank(bg,f,g), b=new Bank(bg,g,f);
        int zeros=0,ones=0, strong0=0, strong1=0;
        for(int i=0;i<p.repeats;i++) {
            int block=1+bit*p.repeats+i;
            Window w=new Window(samples,block);
            if(!w.supports(f) || !w.supports(g)) continue;
            double x=a.add(w,p.reverse(block)), y=b.add(w,p.reverse(block));
            if(x>y) zeros++;
            if(y>x) ones++;
            if(x>Math.max(2.5,1.8*y)) strong0++;
            if(y>Math.max(2.5,1.8*x)) strong1++;
        }
        if(a.valid<=p.repeats/2) return missing(a.valid);
        a.finish(); b.finish();
        // Majority corrects isolated bad repeats. For low-contrast votes let the
        // coherent sum decide, retaining phase gain for very faint signals.
        char guess=a.score==b.score ? '?' : a.score>b.score ? '0':'1';
        if(p.repeats>=3 && Math.max(zeros,ones)>p.repeats/2 &&
            Math.max(zeros,ones)>=a.valid*2./3 && Math.max(a.score,b.score)<1.75*Math.min(a.score,b.score))
            guess=zeros>ones ? '0':'1';
        if(strong0>p.repeats/2) guess='0';
        if(strong1>p.repeats/2) guess='1';
        return new Result(guess,a.valid,zeros,ones,a.magnitude,b.magnitude,a.score,b.score);
    }
    static Result missing(int n) {
        return new Result('?',n,0,0,Double.NaN,Double.NaN,Double.NaN,Double.NaN);
    }
    static double tail(int n,int hits) {
        long ways=1,sum=0;
        for(int i=0;i<=n;i++) {
            if(i>=hits) sum+=ways;
            ways=ways*(n-i)/(i+1);
        }
        return Math.scalb((double)sum,-n);
    }
}
