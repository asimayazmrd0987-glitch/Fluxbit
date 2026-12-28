package lab.fluxbit;

import java.util.*;
import java.util.Locale;

/** Local only. Never pool trials across different settings or test series. */
final class RangeBook {
    static final String[] POS={"Top to top","Top to bottom","Side by side","Side by side, reversed","Back to back"};
    static final String[] SOURCE={"CPU","Vibration"};
    static final String HEADER="start_ms,series,gap_mm,placement,source,hz0,hz1,repeats,kind,hits,usable,guesses,truth,weaker_pilot_ratio\n";
    static String setup(int series,int gap,int pos,Protocol p) {
        return series+","+gap+","+POS[pos]+","+SOURCE[p.source]+","+Protocol.hz(p.zero)+","+
            Protocol.hz(p.one)+","+p.repeats;
    }
    static String trace(long start,int series,int gap,int pos,Protocol p,boolean control,String guess,String truth) {
        int used=0,hits=0;
        for(int i=0;i<guess.length();i++) if(guess.charAt(i)!='?') {
            used++;
            if(guess.charAt(i)==truth.charAt(i)) hits++;
        }
        return start+","+setup(series,gap,pos,p)+","+(control?"control":"active")+","+hits+","+used+","+guess+","+truth+",\n";
    }
    static String calibration(long start,int series,int gap,int pos,Protocol p,Detector.Scan scan) {
        String pair=scan.found()?Protocol.hz(scan.first)+","+Protocol.hz(scan.second):",";
        return start+","+series+","+gap+","+POS[pos]+","+SOURCE[p.source]+","+pair+",1,scan,,,,,"+
            String.format(Locale.US,"%.3f",scan.quality)+"\n";
    }
    static final class Group {
        final int gap;
        final String config;
        int active,controls,misses,badControls;
        Group(String[] row) {
            gap=Integer.parseInt(row[2]);
            config=row[3]+"  ·  "+row[4]+"  ·  "+row[5]+" / "+row[6]+" Hz  ·  ×"+row[7];
        }
        boolean passes() { return active>=2 && controls>=1 && misses==0 && badControls==0; }
        String state() {
            if(misses!=0 || badControls!=0) return "Mixed or incomplete";
            if(passes()) return "Meets test rule";
            if(active<2) return "Need "+(2-active)+" active";
            return "Need control";
        }
    }
    static final class Placement {
        final int pos,zero,one;
        final double contrast;
        Placement(String[] row) {
            pos=Arrays.asList(POS).indexOf(row[3]);
            zero=findRate(row[5]); one=findRate(row[6]);
            contrast=Double.parseDouble(row[13]);
        }
        static int findRate(String hz) {
            for(int i=0;i<Protocol.HZ.length;i++) if(Protocol.hz(i).equals(hz)) return i;
            return -1;
        }
        String label() {
            return POS[pos]+"  ·  "+Protocol.letter(zero)+Protocol.letter(one)+
                String.format(Locale.US,"  ·  %.1f×",contrast);
        }
    }
    static Placement strongest(String csv,int series,int gap,int source) {
        Placement best=null;
        for(String line:csv.split("\n")) {
            String[] row=line.split(",",-1);
            if(row.length!=14 || !row[1].equals(""+series) || !row[2].equals(""+gap) ||
                !row[4].equals(SOURCE[source]) || !row[8].equals("scan") || row[5].isEmpty()) continue;
            Placement candidate=new Placement(row);
            if(best==null || best.contrast<candidate.contrast) best=candidate;
        }
        return best;
    }
    final ArrayList<Group> groups=new ArrayList<>();
    final ArrayList<String> rows=new ArrayList<>();
    int farthest=-1;
    RangeBook(String csv,int series) {
        Map<String,Group> index=new LinkedHashMap<>();
        for(String line:csv.split("\n")) {
            String[] row=line.split(",",-1);
            if(row.length!=14 || !row[1].equals(""+series)) continue;
            boolean scan=row[8].equals("scan");
            String detail=scan ? (row[5].isEmpty() ? "No pair" : row[13]+"× contrast")
                 : row[9]+"/"+row[10]+" hits"+(row[10].equals("20") ? "" : " (missing data)");
            rows.add(row[2]+" mm  ·  "+row[8]+"  ·  "+detail+"\n"+row[3]+"  ·  "+row[4]+
                (row[5].isEmpty() ? "" : "  ·  "+row[5]+" / "+row[6]+" Hz")+(scan ? "" : "  ·  ×"+row[7]));
            if(scan) continue;
            String key=Arrays.toString(Arrays.copyOfRange(row,1,8));
            Group g=index.get(key);
            if(g==null) { g=new Group(row); index.put(key,g); groups.add(g); }
            int hits=Integer.parseInt(row[9]), used=Integer.parseInt(row[10]);
            if(row[8].equals("control")) {
                g.controls++;
                if(used!=20 || hits<6 || hits>14) g.badControls++;
            } else {
                g.active++;
                if(used!=20 || hits<15) g.misses++;
            }
        }
        groups.sort((a,b)->Integer.compare(b.gap,a.gap));
        for(Group g:groups) if(g.passes()) farthest=Math.max(farthest,g.gap);
        Collections.reverse(rows);
    }
}
