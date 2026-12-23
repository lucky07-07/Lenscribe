package in.brecall;

import java.time.LocalDate;
import java.util.*;

/** Unit tests for the measurement instrument only. Never device performance data. */
public final class ScoreChecks {
    static void expect(boolean p){if(!p)throw new AssertionError();}
    static Memory.Line line(int id,int start,int end,int speaker,String text){
        return new Memory.Line(id,start,end,speaker,text,1,1,false);
    }
    public static void main(String[] args){
        String task="I will share the receipt tomorrow";
        String ref="0\t1000\t1\ten\tASSIGNED\treceipt\ttomorrow\t"+task+"\n"+
            "1000\t2000\t2\thi\t-\t-\t-\tसभी तैयार हैं।\n"+
            "1800\t3000\t3\tmix\t-\t-\t-\tcheck करो";
        Memory m=new Memory(LocalDate.of(2026,12,19));
        m.lines.add(line(1,0,1000,3,task));
        m.lines.add(line(2,1000,2000,1,"सभी तैयार हैं।"));
        m.lines.add(line(3,2000,3000,2,"check करो"));
        m.apply(1,3,"NONE");
        AcousticScore score=new AcousticScore(ref);
        String last="299000\t300000\t2\ten\t-\t-\t-\tlast";
        try{new AcousticScore(last);throw new AssertionError("Physical limit");}catch(IllegalArgumentException expected){}
        Memory tail=new Memory(m.date);
        tail.lines.add(line(1,299000,300000,1,"last"));
        expect(new AcousticScore(last,300000).measure(tail,Collections.emptyList()).get("matched_ms")==1000);
        Map<String,Long> v=score.measure(m,Collections.singletonList(1));
        expect(v.get("ref_ms")==3200&&v.get("matched_ms")==3000&&v.get("overlap_ms")==200);
        expect(v.get("miss_ms")==200&&v.get("confused_ms")==0&&v.get("false_ms")==0);
        expect(v.get("correct_action")==1&&v.get("edits")==0&&v.get("summary_actions")==1);
        m.byLine(1).ownerId=2;m.byLine(1).due="today";
        m.lines.set(2,line(3,2000,3400,0,"double check करो"));
        v=score.measure(m,Collections.emptyList());
        expect(v.get("edits")==1&&v.get("correct_action")==0&&v.get("correct_owner")==0&&v.get("correct_date")==0);
        expect(v.get("confused_ms")==1000&&v.get("false_ms")==400&&v.get("miss_ms")==200);
        expect(v.get("summary_actions")==0);
        expect(AcousticScore.edits(new String[]{"a","b"},new String[]{"b","c"})==2);
        expect(AcousticScore.edits(new String[]{"a"},new String[]{})==1);
        expect(Arrays.equals(AcousticScore.match(new int[][]{{0,0,0},{6,5,0},{5,0,0},{0,0,1}}),new int[]{2,1,3}));
        short[] tone=new short[320];expect(!SyncTone.detect(tone));
        for(int hz:new int[]{500,1500,2100}){
            for(int i=0;i<tone.length;i++)tone[i]=(short)(Math.sin(2*Math.PI*i*hz/16000)*2000);
            expect(SyncTone.detect(tone)==(hz==1500));
        }
        System.out.println("PASS scorer fixtures for text, time overlap, label permutation, owner, deadline, false alarm and sync tone");
    }
}
