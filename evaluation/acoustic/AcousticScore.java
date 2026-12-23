package in.brecall;

import java.text.Normalizer;
import java.util.*;
import static in.brecall.Memory.*;

/** Post-run scorer. All recognition text and label assignments stay on Android. */
final class AcousticScore {
    static final int LENGTH=100000,FRAME=20;
    final int duration;
    static class Turn {
        final int start,end,voice;
        final String state,key,due,text,lang;
        Turn(String row,int duration){
            String[] f=row.split("\t",-1);
            if(f.length!=8)throw new IllegalArgumentException("Bad reference row");
            start=Integer.parseInt(f[0]);end=Integer.parseInt(f[1]);voice=Integer.parseInt(f[2]);
            lang=f[3];state=f[4];key=f[5];due=f[6];text=f[7];
            if(start<0||end<=start||end>duration||voice<1||voice>3||text.isEmpty())throw new IllegalArgumentException("Reference range");
        }
        long overlap(Line l){return Math.max(0,Math.min(end,l.end)-Math.max(start,l.start));}
    }
    final List<Turn> turns=new ArrayList<>();
    final Map<String,Long> totals=new LinkedHashMap<>();
    AcousticScore(String raw){this(raw,LENGTH);}
    AcousticScore(String raw,int duration){
        if(duration!=LENGTH&&duration!=300000)throw new IllegalArgumentException("Invalid duration");
        this.duration=duration;
        for(String row:raw.split("\\r?\\n"))if(!row.isEmpty())turns.add(new Turn(row,duration));
        if(turns.isEmpty())throw new IllegalArgumentException("No reference");
    }
    void add(String name,long value){totals.put(name,totals.getOrDefault(name,0L)+value);}
    static String norm(String s){
        return Normalizer.normalize(clean(s),Normalizer.Form.NFC).replaceAll("[^\\p{L}\\p{M}\\p{N}]+"," ").trim();
    }
    static String[] words(String raw){
        String s=norm(raw);
        return s.isEmpty()?new String[0]:s.split(" ");
    }
    static int edits(String[] ref,String[] hyp){
        int[] d=new int[hyp.length+1];
        for(int i=0;i<d.length;i++)d[i]=i;
        for(int i=0;i<ref.length;i++){
            int diagonal=d[0];d[0]++;
            for(int j=1;j<d.length;j++){
                int old=d[j];
                d[j]=Math.min(1+Math.min(old,d[j-1]),diagonal+(ref[i].equals(hyp[j-1])?0:1));
                diagonal=old;
            }
        }
        return d[hyp.length];
    }
    // Three reference positions, arbitrary predicted cluster count. A single mapping
    // maximizes the correctly attributed duration across the whole recording.
    static int[] match(int[][] overlap){
        int[] dp=new int[8]; Arrays.fill(dp,-1);dp[0]=0;
        int[][] paths=new int[8][3];
        for(int id=1;id<overlap.length;id++)for(int mask=7;mask>=0;mask--){
            if(dp[mask]<0)continue;
            for(int r=0;r<3;r++){
                if((mask&(1<<r))!=0||overlap[id][r]<=0)continue;
                int after=mask|(1<<r),score=dp[mask]+overlap[id][r];
                if(score>dp[after]){
                    dp[after]=score;paths[after]=paths[mask].clone();paths[after][r]=id;
                }
            }
        }
        int best=0;
        for(int i=1;i<8;i++)if(dp[i]>dp[best])best=i;
        return paths[best];
    }
    int[] diarization(Memory m){
        int top=0;
        for(Line l:m.lines)top=Math.max(top,l.speaker);
        int[][] counts=new int[top+1][3];
        int next=0;
        for(int time=FRAME/2;time<duration;time+=FRAME){
            while(next<m.lines.size()&&m.lines.get(next).end<=time)next++;
            Line l=next<m.lines.size()?m.lines.get(next):null;
            boolean speech=l!=null&&l.start<=time;
            int ref=0;
            for(Turn t:turns)if(t.start<=time&&t.end>time){
                ref++;
                add("ref"+t.voice+"_ms",FRAME);
                if(speech&&l.speaker>0)counts[l.speaker][t.voice-1]+=FRAME;
            }
            add("ref_ms",ref*FRAME);
            add("overlap_ms",ref>1?FRAME:0);
            add("miss_ms",Math.max(0,ref-(speech?1:0))*FRAME);
            add("false_ms",speech&&ref==0?FRAME:0);
        }
        int[] ids=match(counts);
        for(int r=0;r<3;r++){
            add("match"+(r+1)+"_ms",counts[ids[r]][r]);
            add("matched_ms",counts[ids[r]][r]);
        }
        add("confused_ms",totals.get("ref_ms")-totals.get("miss_ms")-totals.get("matched_ms"));
        return ids;
    }
    Map<String,Long> measure(Memory m,List<Integer> summary){
        totals.clear();
        int[] ids=diarization(m);
        StringBuilder ref=new StringBuilder(),hyp=new StringBuilder();
        Map<Turn,StringBuilder> grouped=new LinkedHashMap<>();
        for(Turn t:turns){ref.append(t.text).append(' ');grouped.put(t,new StringBuilder());}
        for(Line l:m.lines){
            hyp.append(l.text).append(' ');
            Turn best=null;long max=0;
            for(Turn t:turns)if(t.overlap(l)>max){max=t.overlap(l);best=t;}
            if(best!=null)grouped.get(best).append(l.text).append(' ');
            else add("outside_words",words(l.text).length);
        }
        String[] reference=words(ref.toString()),heard=words(hyp.toString());
        add("words",reference.length);add("hyp_words",heard.length);add("edits",edits(reference,heard));
        for(Turn t:turns){
            String lang=t.lang;
            if(!lang.matches("en|hi|mix"))throw new IllegalArgumentException("Language");
            String[] expected=words(t.text);
            add(lang+"_words",expected.length);
            add(lang+"_edits",edits(expected,words(grouped.get(t).toString())));
        }
        List<String> states=Arrays.asList("CONFIRMED","ASSIGNED","OPEN","REJECTED","CANCELLED");
        for(String state:states){
            for(String suffix:new String[]{"_ref","_pred","_match"})add(state+suffix,0);
        }
        for(String counter:new String[]{"correct_owner","correct_date","correct_action","summary_decisions","summary_actions","revisions_linked"})add(counter,0);
        for(Event e:m.events)if(states.contains(e.state.name()))add(e.state.name()+"_pred",1);
        Set<Integer> claimed=new HashSet<>();
        for(Turn t:turns)if(states.contains(t.state)){
            add(t.state+"_ref",1);
            for(Event e:m.events){
                if(!t.state.equals(e.state.name())||claimed.contains(e.id)||e.evidence.isEmpty())continue;
                int id=e.evidence.get(0);
                Line l=m.lines.get(id-1);
                if(t.overlap(l)<200||!(" "+norm(e.task)+" ").contains(" "+norm(t.key)+" "))continue;
                claimed.add(e.id);add(t.state+"_match",1);
                if(e.state==State.ASSIGNED){
                    boolean owner=e.ownerId>0&&e.ownerId==ids[t.voice-1];
                    boolean due=!t.due.equals("-")&&norm(e.due).equals(norm(t.due));
                    if(owner)add("correct_owner",1);
                    if(due)add("correct_date",1);
                    if(owner&&due)add("correct_action",1);
                    if(summary.contains(id))add("summary_actions",1);
                }
                if(e.state==State.CONFIRMED&&summary.contains(id))add("summary_decisions",1);
                if(e.active()&&e.previous>0)add("revisions_linked",1);
                break;
            }
        }
        return totals;
    }
}
