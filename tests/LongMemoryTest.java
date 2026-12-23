package in.brecall;

import java.time.LocalDate;
import java.util.*;
import static in.brecall.Memory.*;

/** Structural stress test. No audio, language model or device performance claim. */
public class LongMemoryTest {
    public static void main(String[] args){
        Memory m=new Memory(LocalDate.of(2026,12,19));
        int words=0;
        for(int round=0;round<300;round++){
            String[] turn={
                "We confirmed dispatch for Monday instead of the earlier day",
                "Maybe we could move dispatch to Tuesday instead",
                "I will deliver parcel"+round+" to the warehouse tomorrow",
                "Cancel the shipment of parcel"+round+" to the warehouse"};
            int first=m.lines.size()+1;
            for(String text:turn){
                words+=text.split(" ").length;
                int i=m.lines.size()+1;
                m.lines.add(new Line(i,3000L*(i-1),3000L*i,1+i%4,text,.9f,.8f,false));
            }
            m.apply(first,first+1,"NONE");
            m.apply(first+2,first+3,"NONE");
            if(m.byLine(first).state!=State.CONFIRMED||m.byLine(first+1).state!=State.REVISION_PROPOSED
                ||m.byLine(first+2).state!=State.SUPERSEDED||m.byLine(first+3).state!=State.CANCELLED)
                throw new AssertionError("Lost current state in round "+round);
        }
        if(words<10000||m.events.size()!=1200||m.graph.recent(3).size()!=2||
           m.graph.history(1).size()!=600||m.events.stream().filter(Event::active).count()!=1)
            throw new AssertionError("Unexpected memory projection");
        for(Event e:m.events)if(e.previous>=e.id||e.evidence.isEmpty())throw new AssertionError("Invalid reference");
        Briefing b=new Briefing(m);
        if(b.groups.size()>3||b.input.length()>1500)throw new AssertionError("Briefing context grew");
        System.out.println("PASS structural stress fixture. "+words+" words, "+m.lines.size()+" lines, "+
            m.graph.history(1).size()+" topic changes, "+b.input.length()+" briefing input characters.");
    }
}
