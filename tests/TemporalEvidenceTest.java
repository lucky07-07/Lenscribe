package in.brecall;

import static in.brecall.Memory.State.*;

/** Host fixtures only. Each segment arrives in a separate inference batch. */
public class TemporalEvidenceTest {
    static Memory run(String... text){
        Memory m=Checks.fixture(text);
        for(int i=1;i<=text.length;i++)m.apply(i,i,"NONE");
        return m;
    }
    static int failures;
    static void expect(boolean ok,String reason){
        System.out.println((ok?"PASS ":"FAIL ")+reason);
        if(!ok)failures++;
    }
    public static void main(String[] args){
        Memory m=run("Pilot approved for Monday","Maybe move the pilot to Tuesday","Drop Tuesday","Tuesday confirmed");
        expect(m.byLine(1).active()&&m.byLine(3).state==REJECTED&&m.byLine(4).state==UNCERTAIN,
            "short rejection retires the proposed date and blocks a later unsupported confirmation");
        m=run("Maybe launch Friday","Maybe launch Monday instead","Drop the Friday launch");
        expect(m.byLine(3).previous==1&&m.byLine(3).evidence.contains(1)&&Memory.pending(m.byLine(2)),
            "date disambiguates older proposal within one topic");
        m=run("Maybe launch on Friday","Drop the launch on Thursday");
        expect(Memory.pending(m.byLine(1))&&m.byLine(2).state==UNCERTAIN,
            "a date mismatch cannot reject another option");
        m=run("Maybe launch Monday","Maybe deliver samples Monday","Drop Monday");
        expect(m.byLine(3).state==UNCERTAIN&&Memory.pending(m.byLine(1))&&Memory.pending(m.byLine(2)),
            "day shared by unrelated subjects remains unresolved");
        m=run("Pilot approved Monday","Maybe Tuesday instead","Tuesday confirmed","Pilot now confirmed Friday");
        expect(m.byLine(3).state==SUPERSEDED&&m.byLine(4).state==CONFIRMED&&m.byLine(4).topic==1,
            "a terse confirmation preserves the subject for future revisions");
        m=run("Maybe we should launch Tuesday","Maybe we should launch Monday instead","Drop the launch");
        expect(m.byLine(3).state==UNCERTAIN,"do not choose between two options from the same topic");
        m=run("Asha will send the inventory by Monday","Cancel the Friday inventory");
        expect(m.byLine(1).active()&&m.byLine(2).state==UNCERTAIN,
            "mismatched task dates require a review");
        m=run("Perhaps commission an acoustic survey","We ruled out the acoustic survey","Agreed");
        expect(m.byLine(2).state==REJECTED&&m.byLine(3).state==UNCERTAIN,
            "assent following rejection cannot revive the suggestion");
        m=run("Maybe bring a portable scanner","Agreed");
        expect(m.byLine(2).state==CONFIRMED&&m.byLine(2).evidence.contains(1)&&
            m.byLine(2).task.contains("scanner"),"short agreement cites the actual proposal");
        m=run("I will try to deliver the badges tomorrow");
        expect(!m.byLine(1).active()&&m.byLine(1).ownerId==0,"a best-effort offer is not an accepted delivery");
        m=run("Leena will probably arrange the courier on Monday");
        expect(!m.byLine(1).active()&&m.byLine(1).owner.isEmpty(),"speculation is not an assignment");
        m=run("Dispatch approved for Thursday or Saturday");
        expect(m.byLine(1).state==UNCERTAIN,"a choice of dates is not one confirmed date");
        m=run("I will take care of the invoice if procurement signs");
        expect(!m.byLine(1).active()&&m.byLine(1).ownerId==0,"condition keeps owner unresolved");
        m=run("We agreed to consider relocation","Relocation approved pending clearance");
        expect(!m.byLine(1).active()&&!m.byLine(2).active(),"clearance remains outstanding");
        m=run("Maybe order the adapters","Could we rent the projector","Agreed");
        expect(m.byLine(3).state==UNCERTAIN,"bare agreement cannot pick between unrelated topics");
        m=run("Maybe move the workshop to Saturday","Drop the Saturday workshop",
            "Saturday confirmed","Workshop confirmed for Sunday");
        expect(m.byLine(3).state==UNCERTAIN&&m.byLine(4).state==CONFIRMED,
            "new explicit subject and day required after rejected date");
        if(failures>0)throw new AssertionError(failures+" temporal evidence failures");
    }
}
