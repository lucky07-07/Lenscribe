package in.brecall;

import java.util.*;
import static in.brecall.Memory.*;

/** Bind each generated selection to one of the current tested source spans.
 * A decoder cannot supply names, amounts, deadlines, instructions or new claims.
 */
final class Briefing {
    final List<List<Event>> groups=new ArrayList<>();
    final StringBuilder input=new StringBuilder();
    String rules="root ::=";
    Briefing(Memory m){
        // One outcome, one next step, one outstanding issue. Keep context bounded
        // even when the meeting has hundreds of accepted events.
        group(m,State.CONFIRMED,State.POINT);
        group(m,State.ASSIGNED);
        group(m,State.OPEN,State.QUESTION,State.REVISION_PROPOSED,State.PROPOSED);
    }
    void group(Memory m,State... priorities){
        List<Event> pool=new ArrayList<>();
        Set<String> seen=new HashSet<>();
        for(State wanted:priorities){
            for(int i=m.events.size()-1;i>=0&&(pool.size()<4||m.lines.size()>24);i--){
                Event e=m.events.get(i);
                if(e.state!=wanted||e.evidence.isEmpty()||has(POISON,e.task)||
                   e.task.trim().length()<4||!seen.add(clean(e.task)))continue;
                boolean valid=true,exact=false;
                for(int id:e.evidence){
                    if(id<=0||id>m.lines.size()){valid=false;break;}
                    Line l=m.lines.get(id-1);
                    if(l.mixed||l.probability<.34f||has(POISON,l.text))valid=false;
                    if(l.text.contains(e.task))exact=true;
                }
                if(valid&&exact)pool.add(e);
            }
            if(!pool.isEmpty())break;
        }
        if(pool.isEmpty())return;
        // For long meetings choose representatives from four chronological blocks.
        // Only original verified events may advance into the final model prompt.
        if(pool.size()>4){
            List<Event> finalists=new ArrayList<>();
            for(int block=0;block<4;block++){
                Event selected=null;int high=-1;
                for(int i=pool.size()*block/4;i<pool.size()*(block+1)/4;i++){
                    Event e=pool.get(i);
                    int score=(e.due.isEmpty()?0:4)+(e.previous>0?2:0)+(e.task.length()>=24?1:0);
                    if(score>high){selected=e;high=score;}
                }
                finalists.add(selected);
            }
            pool=finalists;
        }
        char group=(char)('A'+groups.size());
        input.append(group).append(" ").append(pool.get(0).state).append('\n');
        StringJoiner choices=new StringJoiner(" | ");
        for(int i=0;i<pool.size();i++){
            String code=""+group+(i+1);
            input.append(code).append(" ").append(clip(safe(pool.get(i).task),100)).append('\n');
            choices.add("\""+code+"\"");
        }
        rules+=(groups.isEmpty()?" ":" \" \" ")+"("+choices+")";
        groups.add(pool);
    }
    // Replay after an upgrade may retire a previously selected claim. Only
    // keep a cached summary if the latest projection can reproduce every
    // sentence and every citation from a valid selection.
    boolean supports(String summary,List<Integer> sources){
        return !verifiedPlan(summary,sources).isEmpty();
    }
    // Translate the selected spans only after checking the original quotes in order.
    String english(String summary,List<Integer> sources){
        String plan=verifiedPlan(summary,sources);
        return plan.isEmpty()?"":render(plan,new ArrayList<>(),true);
    }
    private String verifiedPlan(String summary,List<Integer> sources){
        if(groups.isEmpty()||sources.isEmpty())return "";
        StringJoiner plan=new StringJoiner(" ");
        for(int i=0;i<groups.size();i++){
            List<Event> group=groups.get(i);
            int selected=-1;
            for(int j=0;j<group.size();j++){
                Event e=group.get(j);
                if(sources.containsAll(e.evidence)&&summary.contains("“"+e.task+"”")){
                    if(selected>=0)return "";
                    selected=j;
                }
            }
            if(selected<0)return "";
            plan.add(""+(char)('A'+i)+(selected+1));
        }
        List<Integer> rendered=new ArrayList<>();
        String selection=plan.toString();
        return render(selection,rendered).equals(summary)&&rendered.equals(sources)?selection:"";
    }
    String render(String plan,List<Integer> sources){
        return render(plan,sources,false);
    }
    private String render(String plan,List<Integer> sources,boolean english){
        if(groups.isEmpty())return "";
        String[] picks=plan.trim().split(" ");
        if(picks.length!=groups.size())throw new IllegalStateException("Incomplete briefing");
        List<Integer> selected=new ArrayList<>();
        StringJoiner sentences=new StringJoiner("\n\n");
        for(int i=0;i<picks.length;i++){
            if(!picks[i].matches(""+(char)('A'+i)+"[1-4]"))throw new IllegalStateException("Invalid selection");
            int j=picks[i].charAt(1)-'1';
            if(j>=groups.get(i).size())throw new IllegalStateException("Missing evidence");
            Event e=groups.get(i).get(j);
            String prefix;
            switch(e.state){
                case CONFIRMED:prefix="Agreed";break;
                case POINT:prefix="Discussed";break;
                case ASSIGNED:prefix="Next";break;
                case QUESTION:case OPEN:prefix="Open";break;
                case PROPOSED:case REVISION_PROPOSED:prefix="Proposed";break;
                default:throw new IllegalStateException("Outdated event");
            }
            for(int id:e.evidence)if(!selected.contains(id))selected.add(id);
            String wording=english?EnglishNotes.text(e.task):e.task;
            sentences.add(prefix+"  ·  "+(wording.equals(e.task)?"“"+e.task+"”":wording));
        }
        sources.addAll(selected);
        return sentences.toString();
    }
}
