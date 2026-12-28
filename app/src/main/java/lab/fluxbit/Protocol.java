package lab.fluxbit;

import java.util.Locale;

/** One local clock per phone. Slot 0 is always quiet, including during a sweep. */
final class Protocol {
    static final int BLOCK=8000, SCAN=0, SINGLE=1, RANGE=2;
    static final double[] HZ={0.5,1,2,2.5,4,5,10,12.5,25,50};
    static final int[] REPEATS={1,3,7,15,75};
    final int mode, source, zero, one, repeats, bits, channels, blocks, duration;
    Protocol(int mode,int source,int a,int b,int repeats) {
        this.mode=mode; this.source=source; zero=a; one=b;
        channels=source==1 ? 6 : HZ.length;
        this.repeats=mode==SCAN ? 1 : repeats;
        bits=mode==RANGE ? 20 : mode==SINGLE ? 1 : 0;
        blocks=1+(mode==SCAN ? channels : bits*repeats);
        duration=BLOCK*blocks;
    }
    static String hz(int k) { return HZ[k]==(int)HZ[k] ? ""+(int)HZ[k] : ""+HZ[k]; }
    static char letter(int k) { return (char)('A'+k); }
    String pair() { return ""+letter(zero)+letter(one); }
    int channel(int block,String truth) {
        if(block==0) return -1;
        if(mode==SCAN) return block-1;
        return truth.charAt((block-1)/repeats)=='0' ? zero : one;
    }
    boolean reverse(int block) { return block>0 && ((block-1)%repeats)%2==1; }
    int half(int block,String truth) { return (int)(500/HZ[channel(block,truth)]); }
    static String time(int ms) {
        int sec=(ms+999)/1000;
        return sec<60 ? sec+" s" : String.format(Locale.US,"%d:%02d",sec/60,sec%60);
    }

    // Manually transcribed after the receiver locks its guesses. The two check
    // digits catch common input mistakes. No data is exchanged by the phones.
    private int check(int x) {
        return (int)((x*31L+zero*11+one*19+repeats*23+source*43)%97);
    }
    String answer(String truth,boolean control) {
        int x=Integer.parseInt(truth,2)+(control ? 1<<20 : 0);
        return String.format(Locale.US,"%07d%02d",x,check(x));
    }
    int parse(String code) {
        if(!code.matches("[0-9]{9}")) return -1;
        int x=Integer.parseInt(code.substring(0,7));
        return x<(1<<21) && Integer.parseInt(code.substring(7))==check(x) ? x : -1;
    }
    static String bitsOf(int x) { return Integer.toBinaryString(x | (1<<20)).substring(1); }
}
