package in.brecall;
import java.time.*;
import java.util.*;
import static in.brecall.Memory.*;

public class RecallTest {
    static int tests;
    static void check(boolean value,String description){
        if(!value)throw new AssertionError(description);
        tests++;
    }
    public static void main(String[] args){
        LocalDate today=LocalDate.of(2026,12,17);
        Memory m=new Memory(today);
        String text="Today I spoke with Rahul about the Lenskart project. We need to finish the prototype by Monday and Rahul will handle the presentation. Also remind me to test the Hindi speech model tomorrow.";
        for(String line:Topics.sentences(text))
            m.lines.add(new Line(m.lines.size()+1,0,3600,1,line,.9f,.8f,false));
        m.apply(1,m.lines.size(),"NONE");
        check(m.lines.size()==4,"sentence split");
        check(m.byLine(2).state==State.OPEN&&m.byLine(2).due.equals("Monday"),"unassigned prototype");
        check(m.byLine(3).owner.equals("Rahul")&&m.byLine(3).due.isEmpty(),"owner without date");
        check(m.byLine(4).iso.equals("2026-12-18"),"relative date");
        Topics t=new Topics(m);
        check(t.people.contains("Rahul")&&t.orgs.contains("Lenskart"),"source names");
        check(t.category.equals("Project planning"),"category");
        check(Topics.tidy("Um, send file 45.").equals("send file 45."),"filler only");
        check(Topics.sentences("If we agree and Rahul will present").length==1,"conditional not split");
        check(infer(clean("Kal Rahul ke saath meeting hai aur mujhe project ka final presentation ready karna hai.")).equals("OPEN"),"Hinglish");
        check(infer("मुझे रिपोर्ट तैयार करना है।").equals("OPEN"),"Hindi");
        check(namedCommitment("राहुल कल रिपोर्ट भेजेगा।").equals("राहुल"),"Hindi owner");
        check(namedCommitment("Meera kal file bhejegi.").equals("Meera"),"Roman owner");
        check(namedCommitment("Meera aur Rahul kal file bhejega")==null,"group ambiguity");
        check(namedCommitment("Rahul kal file nahi bhejega")==null,"negation");
        RecallQuery q=new RecallQuery("What did Rahul say about the presentation?",today);
        check(q.matches(RecallQuery.terms("राहुल प्रेजेंटेशन")),"cross-script");
        check(!q.matches(RecallQuery.terms("Nina presentation")),"no person");
        check(!q.matches(RecallQuery.terms("Rahul forecast")),"no subject");
        q=new RecallQuery("Who will prepare the slides?",today);
        check(q.matches(RecallQuery.terms("Rahul will prepare the slides by Friday.")),"assignment question");
        q=new RecallQuery("Kal maine kya important baat record ki thi?",today);
        check(q.recorded.equals(today.minusDays(1))&&q.keys.isEmpty(),"past kal");
        q=new RecallQuery("कल मैंने क्या रिकॉर्ड किया था?",today);
        check(q.recorded.equals(today.minusDays(1))&&q.keys.isEmpty(),"Devanagari date");
        q=new RecallQuery("What tasks are pending from yesterday?",today);
        check(q.tasks&&q.recorded.equals(today.minusDays(1))&&q.keys.isEmpty(),"task date");
        q=new RecallQuery("Which deadlines are coming this week?",today);
        check(q.week&&q.deadlines&&q.keys.isEmpty(),"week intent");
        check(!q.inWeek(m,m.byLine(2))&&q.inWeek(m,m.byLine(4)),"Sunday cutoff");
        check(new RecallQuery("Summarize my last three meetings.",today).count==3,"limit");
        check(new RecallQuery("When was that due?",today).follow,"scope");
        System.out.println("PASS "+tests+" multilingual note and retrieval cases");
    }
}
