package lab.fluxbit;

import java.util.List;

/** All times are measured from a local start on Android's elapsedRealtime clock. */
public final class Detector {
    public static final int SLOT = 10000, LEAD = 2000, ACTIVE = 8000;
    public static final double LOW = 1.0, HIGH = 2.5;
    public static int halfPeriod(char bit) { return bit == '0' ? 500 : 200; }

    public static final class Sample {
        public final double ms;
        public final float[] b;
        public Sample(double ms, float x, float y, float z) {
            this.ms = ms;
            b = new float[]{x,y,z};
        }
    }

    public static final class Result {
        public final double low, high, floor;
        public final char bit;
        public final boolean distinct;
        Result(double a, double b, double noise) {
            low = a; high = b; floor = noise;
            bit = Double.isNaN(a) || a == b ? '?' : a > b ? '0' : '1';
            distinct = bit != '?' && Math.max(a,b) > 2 * Math.max(Math.min(a,b), noise);
        }
    }

    // Compare phase-independent amplitudes over six seconds. A one-second
    // guard on either end allows for the difference between start taps.
    public static Result read(List<Sample> input, int slot) {
        return read(input,slot,null);
    }

    // For the optional plot evaluate the same transform every 1/6 Hz, using
    // observed timestamps directly. Never plot above the mean Nyquist limit.
    public static Result read(List<Sample> input, int slot, double[] spectrum) {
        double start = LEAD + SLOT * slot + 1000;
        int first = 0, end;
        while (first < input.size() && input.get(first).ms < start) first++;
        end = first;
        double previous = start, gap = 0, meanT = 0;
        double[] mean = new double[3], slope = new double[3];
        while (end < input.size() && input.get(end).ms < start + 6000) {
            Sample s = input.get(end++);
            meanT += s.ms;
            gap = Math.max(gap, s.ms - previous);
            previous = s.ms;
            for (int k=0;k<3;k++) mean[k] += s.b[k];
        }
        int n = end - first;
        if (n < 60 || gap > 250 || start + 6000 - previous > 250)
            return new Result(Double.NaN,Double.NaN,Double.NaN);
        meanT /= n;
        for (int k=0;k<3;k++) mean[k] /= n;
        double varT = 0;
        for (int i=first;i<end;i++) {
            Sample s = input.get(i);
            double t = s.ms - meanT;
            varT += t*t;
            for (int k=0;k<3;k++) slope[k] += (s.b[k]-mean[k])*t;
        }
        // Nearby comparison bins are outside the Hann window's main lobe.
        double[] frequencies = {LOW, HIGH, 0.5, 1.5, 2.0, 3.0, 3.5, 4.0};
        if (spectrum!=null) {
            java.util.Arrays.fill(spectrum,Double.NaN);
            int last=Math.min(spectrum.length-1,(n-1)/2);
            frequencies=java.util.Arrays.copyOf(frequencies,last+8);
            for (int k=1;k<=last;k++) frequencies[k+7]=k/6.0;
        }
        double[] amp = new double[frequencies.length];
        for (int j=0;j<frequencies.length;j++) {
            double wsum=0;
            double[] sin = new double[3], cos = new double[3];
            for (int i=first;i<end;i++) {
                Sample s=input.get(i);
                double t=(s.ms-start)/1000;
                double w=.5-.5*Math.cos(2*Math.PI*t/6);
                wsum+=w;
                double phase=2*Math.PI*frequencies[j]*t;
                double re=w*Math.cos(phase), im=w*Math.sin(phase);
                for (int k=0;k<3;k++) {
                    double value=s.b[k]-mean[k]-slope[k]*(s.ms-meanT)/varT;
                    sin[k]+=im*value;
                    cos[k]+=re*value;
                }
            }
            double power=0;
            for (int k=0;k<3;k++) power+=sin[k]*sin[k]+cos[k]*cos[k];
            amp[j]=2*Math.sqrt(power)/wsum;
        }
        if(spectrum!=null) System.arraycopy(amp,8,spectrum,1,amp.length-8);
        java.util.Arrays.sort(amp,2,8);
        return new Result(amp[0],amp[1],.5*(amp[4]+amp[5]));
    }

    /** One-sided binomial tail for a preselected run of up to 20 independent random bits. */
    public static double tail(int n, int hits) {
        long ways=1, sum=0;
        for (int i=0;i<=n;i++) {
            if (i>=hits) sum+=ways;
            ways=ways*(n-i)/(i+1);
        }
        return Math.scalb((double)sum,-n);
    }
}
