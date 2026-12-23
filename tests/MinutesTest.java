package in.brecall;

import java.nio.file.*;
import java.time.*;
import java.util.*;
import static in.brecall.Memory.*;

public final class MinutesTest {
    static int count;
    static void check(boolean pass,String msg){
        if(!pass)throw new AssertionError(msg);
        count++;
    }
    static final LocalDate TODAY=LocalDate.of(2026,12,20);
    static Line line(int id,int who,String t){return new Line(id,2000L*id,2000L*(id+1),who,t,.95f,.84f,false);}
    static Memory record(String... words){
        Memory m=new Memory(TODAY);
        for(String s:words)m.lines.add(line(m.lines.size()+1,m.lines.size()%3+1,s));
        m.apply(1,m.lines.size(),Minutes.factRows(m,1,m.lines.size()));return m;
    }
    public static void main(String[] args)throws Exception{
        List<String> fixtures=Files.readAllLines(Paths.get("tests/meeting.tsv"));
        int n=0;
        for(String f:fixtures){
            String[] a=f.split("\t");
            Line l=line(++n,Integer.parseInt(a[0]),a[2]);String value=Minutes.wording(l,new HashMap<>());
            check(l.text.equals(a[2]),"immutable speech");
            check(Minutes.english(value),"English guard "+value);
        }
        Memory m=record("हमें Monday तक testing complete करनी है।","I'll handle the backend integration.","ठीक है, Friday को release करेंगे।");
        check(m.byLine(1).state==State.OPEN&&m.byLine(1).due.equals("Monday")&&m.owner(m.byLine(1)).isEmpty(),"unassigned deadline");
        check(m.byLine(2).state==State.ASSIGNED&&m.byLine(2).ownerId==2,"self commitment");
        check(m.byLine(3).state==State.CONFIRMED,"explicit release agreement");
        check(record("ठीक है, फ्राइडे को रिलीज करेंगे").byLine(1).state==State.CONFIRMED,"technical weekday from audio");
        check(Minutes.fallback("ठीक है, फ्राइडे को रिलीज करेंगे").contains("Friday"),"weekday spelling");
        check(Minutes.title(m,new HashMap<>()).equals("Testing & Backend integration"),"title");
        check(Minutes.overview(m,new HashMap<>(),Arrays.asList(1,2,3)).contains("release on Friday"),"English overview");
        m.names.put(2,"Nina");check(m.owner(m.byLine(2)).equals("Nina"),"owner rename");
        check(Minutes.terms("हमें टेस्टिंग करनी है").equals("हमें testing करनी है"),"technical spelling");
        check(Minutes.terms("The file is ready.").equals("The file is ready."),"English stays English");
        check(Minutes.fallback("अगली बैठक कब है?").equals("When is the next meeting?"),"Hindi question");
        check(Minutes.fallback("अगली बैठक सोमवार को है।").contains("Monday"),"Hindi date");
        check(Minutes.fallback("Rahul kal report bhejega.").equals("Rahul will send the report tomorrow."),"Roman assignment");
        check(Minutes.fallback("मैं रिपोर्ट नहीं भेजूँगी।").contains("not")||Minutes.fallback("मैं रिपोर्ट नहीं भेजूँगी।").equals(Minutes.REVIEW),"preserve negation");
        Line l=m.lines.get(0);
        check(!Minutes.accept(l,"Rahul will complete testing by Monday."),"invented owner");
        check(!Minutes.accept(l,"We need to complete testing by Friday."),"changed date");
        check(!Minutes.accept(l,"We need to complete testing on Monday."),"on vs by");
        check(!Minutes.accept(l,"We need to complete 55 tests by Monday."),"new number");
        check(!Minutes.accept(l,"Testing करना है।"),"script");
        check(!Minutes.accept(l,"Testing karna hai."),"Roman");
        check(!Minutes.accept(l,"We confirmed testing by Monday."),"invented decision");
        check(Minutes.accept(l,"We need to complete testing by Monday."),"valid translation");
        check(!Minutes.accept(line(2,1,"शायद हम migration बाद में करें।"),"We confirmed migration."),"uncertain agreement");
        EnglishPass pass=new EnglishPass();int[] calls={0};
        pass.run(Collections.singletonList(l),(a,b,c,d,stats)->++calls[0]==1?"1|OPEN|Testing karna hai.":"1|OPEN|We need to complete testing by Monday.",true);
        check(calls[0]==2&&pass.values.size()==1,"automatic retry");
        pass=new EnglishPass();pass.run(Collections.singletonList(l),(a,b,c,d,s)->"2|OPEN|We need to complete testing by Monday.",true);
        check(pass.values.isEmpty()&&pass.failed==1,"mismatched citation");
        pass=new EnglishPass();pass.run(Collections.singletonList(l),(a,b,c,d,s)->"1|TASK|one\n1|TASK|two",true);
        check(pass.values.isEmpty()&&pass.failed==1,"duplicate IDs");
        pass=new EnglishPass();pass.run(Collections.singletonList(l),(a,b,c,d,s)->{throw new IllegalStateException();},true);
        check(pass.values.isEmpty()&&pass.failed==1,"inference failure");
        check(record("Maybe we should move the pilot.").byLine(1).state==State.PROPOSED,"proposal");
        check(record("If approval arrives, we agreed to ship Friday.").byLine(1).state!=State.CONFIRMED,"conditional");
        check(record("We discussed costs.").byLine(1).state==State.POINT,"no outcome");
        check(record("We agreed to launch Monday.","We confirmed the launch Tuesday.").byLine(2).state==State.UNCERTAIN,"conflict");
        Memory answer=record("अगली बैठक कब है?","The next meeting is on Thursday.");
        check(Minutes.reply(answer,answer.byLine(1))==answer.lines.get(1),"cross-script response");
        answer=record("When is the next meeting?","Maybe the next meeting is on Tuesday.");
        check(Minutes.reply(answer,answer.byLine(1))==null,"tentative response");
        answer=record("When is the next meeting?","The launch is on Sunday.");
        check(Minutes.reply(answer,answer.byLine(1))==null,"unrelated date");
        check(Minutes.deadline(record("मैं कल रिपोर्ट भेजूंगी").byLine(1)).equals("Tomorrow"),"future deadline");
        check(Minutes.fallback("The payment is blocked by a missing").equals(Minutes.REVIEW),"incomplete clause");
        check(record("Someone needs to test the API by Friday.").byLine(1).state==State.OPEN,"unassigned");
        for(String q:new String[]{"What decisions were taken?","Meeting mein kya decisions liye gaye?","मीटिंग में क्या फैसले लिए गए?"}){
            RecallQuery request=new RecallQuery(q,TODAY);check(request.decisions&&request.keys.isEmpty(),q+request.keys);
        }
        RecallQuery q=new RecallQuery("Kal tak kya complete karna hai?",TODAY);
        check(q.tomorrow&&q.recorded==null&&q.deadlines&&q.keys.isEmpty(),"future kal "+q.keys);
        q=new RecallQuery("Meeting mein kya discuss hua?",TODAY);
        check(q.summary&&q.keys.isEmpty(),"summary "+q.keys);
        q=new RecallQuery("What concerns were raised?",TODAY);check(q.risks&&q.keys.isEmpty(),"risk "+q.keys);
        q=new RecallQuery("What is the next meeting date?",TODAY);check(q.meetingDate&&q.keys.isEmpty(),"date "+q.keys);
        q=new RecallQuery("Rahul ne kya bola?",TODAY);check(q.said&&q.keys.equals(Collections.singleton("rahul")),"speaker "+q.keys);
        check(new RecallQuery("presentatoin",TODAY).approx(RecallQuery.terms("presentation")),"typo");
        check(!new RecallQuery("Rahel",TODAY).approx(RecallQuery.terms("Rahul")),"name");
        Voices v=new Voices(.48f);v.enroll(new float[]{1,0});v.enroll(new float[]{0,1});
        check(v.transition(Voices.unit(new float[]{1,.2f}),Voices.unit(new float[]{.2f,1})),"two confident prototypes");
        check(!v.transition(Voices.unit(new float[]{1,.2f}),Voices.unit(new float[]{1,.3f})),"same speaker");
        check(v.assign(new float[]{1,0},800,true).id==0,"mixed speakers abstain");
        Memory many=new Memory(TODAY);
        for(int i=1;i<=200;i++)many.lines.add(line(i,1,"We discussed budget item "+i+"."));
        many.apply(1,200,Minutes.factRows(many,1,200));Briefing brief=new Briefing(many);
        check(brief.groups.size()==1&&brief.groups.get(0).size()==4&&brief.groups.get(0).get(3).evidence.get(0)<=50,"long meeting coverage");
        System.out.println("PASS "+count+" Lenscribe 3 checks");
    }
}
