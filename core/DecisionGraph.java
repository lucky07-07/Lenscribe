package in.brecall;

import java.util.*;
import java.util.regex.Pattern;
import static in.brecall.Memory.*;

/** Incremental projection of the journal. Edges point to earlier events only.
 * A pending revision coexists with the last accepted decision until resolved.
 */
final class DecisionGraph {
    private final LinkedHashMap<Integer,Event> live=new LinkedHashMap<>();
    private final Map<Integer,List<Event>> topics=new HashMap<>();
    private final Map<Integer,Set<String>> terms=new HashMap<>();
    private static final Pattern POINTER=pattern("it|that|this|इसे|वह|उसको");
    private static final Pattern ELLIPSIS=pattern(
        "cancel(?:led|ed)?|done|completed|finished|drop(?:ped)?|reject(?:ed)?|agreed|confirmed|approved|"+
        "it|that|this|is|was|has been|the|please|yes|now|instead|इसे|वह|उसको|रद्द|कर दिया|तय|है|पक्का");
    private static final Pattern GENERIC=pattern(
        "review|share|prepare|deliver|check|update|finish|completed|cancelled|dropped|changed|"+
        "assigned|going|going to|the plan|plan|actually|let's|maybe|instead|agreed|approved|"+
        "decision|proposal|suggest|confirm|locked in|इसे|करेंगे|करना|होगा|करूंगा|भेज|तय|पक्का");
    static Set<String> subject(String text){
        return keys(GENERIC.matcher(clean(text)).replaceAll(" "));
    }
    List<Event> history(int topic){
        return Collections.unmodifiableList(topics.getOrDefault(topic,Collections.emptyList()));
    }
    void add(Event event){
        topics.computeIfAbsent(event.topic,k->new ArrayList<>()).add(event);
        if(current(event)){
            live.put(event.id,event);
            Set<String> words=subject(event.task);
            if(!event.owner.isEmpty())words.removeAll(keys(event.owner));
            // A short acceptance can carry a date but omit the original subject.
            // Preserve only the subject of a previously linked, grounded event.
            if(words.isEmpty()&&event.state==State.CONFIRMED&&event.previous>0){
                List<Event> chain=topics.get(event.topic);
                for(int i=chain.size()-2;i>=0&&words.isEmpty();i--){
                    Event earlier=chain.get(i);
                    if(earlier.state==State.SUPERSEDED&&earlier.kind.matches("DECISION|IDEA"))
                        words.addAll(subject(earlier.task));
                }
            }
            terms.put(event.id,words);
        }
    }
    void retire(Event event){
        event.state=State.SUPERSEDED;
        live.remove(event.id);
        terms.remove(event.id);
    }
    List<Event> recent(int limit){
        ArrayDeque<Event> result=new ArrayDeque<>();
        for(Event e:live.values()){
            result.addFirst(e);
            if(result.size()>limit)result.removeLast();
        }
        return new ArrayList<>(result);
    }
    String liveText(){
        int decisions=0,tasks=0,open=0;
        Event last=null;
        for(Event e:live.values()){
            if(e.state==State.CONFIRMED)decisions++;
            else if(e.state==State.ASSIGNED)tasks++;
            else if(e.state==State.OPEN)open++;
            else continue;
            last=e;
        }
        if(last==null)return "Listening for decisions and promises";
        return decisions+" decisions   ·   "+tasks+" actions   ·   "+open+" open\n"+clip(Minutes.fallback(last.task),95);
    }
    Event related(Line line,String kind,int ref){
        if(!kind.matches("IDEA|DECISION|DROP|TASK|DONE|CANCEL"))return null;
        boolean task=kind.matches("TASK|DONE|CANCEL");
        Set<String> query=subject(line.text);
        boolean self=kind.equals("TASK")&&has(PROMISE,line.text)&&line.speaker>0;
        Set<String> promise=self?keys(line.text):Collections.emptySet();
        boolean change=has(CHANGE,line.text);
        Event best=null,only=null;
        Event dateMatch=null;
        Set<Integer> recentTopics=new HashSet<>();
        String date=groundedWhen(line.text,"");
        boolean dropping=kind.equals("DROP");
        boolean closeByDate=(dropping||kind.equals("CANCEL"))&&has(WHEN,line.text);
        if(closeByDate&&date.isEmpty())return null;
        boolean dateTie=false;
        int recent=0,score=0;
        boolean tie=false;
        for(Event e:live.values()){
            if(task!=(e.state==State.ASSIGNED||e.state==State.OPEN))continue;
            if(dropping&&!pending(e))continue;
            if(closeByDate&&!date.equalsIgnoreCase(task?e.due:groundedWhen(e.task,"")))continue;
            int source=e.evidence.get(0);
            if(kind.equals("TASK")&&!change&&e.state!=State.OPEN&&source!=ref){
                if(!self||e.ownerId<=0||line.id-source>5||promise.isEmpty()||
                        !promise.equals(keys(e.task)))continue;
            }
            if(line.id-source<=5){
                recent++;only=e;recentTopics.add(e.topic);
                if((kind.equals("DECISION")||dropping)&&pending(e)&&!date.isEmpty()&&
                    date.equalsIgnoreCase(groundedWhen(e.task,""))){
                    if(dateMatch!=null&&(dropping||dateMatch.topic!=e.topic))dateTie=true;
                    dateMatch=e;
                }
            }
            int hits=0;
            for(String word:terms.get(e.id))if(query.contains(word))hits++;
            if(hits==0)continue;
            if(hits>score){best=e;score=hits;tie=false;}
            else if(hits==score){
                if(dropping||best.topic!=e.topic)tie=true;
                else best=e;
            }
        }
        // A generated reference cannot break a tie or invent a subject.
        if(score>0)return tie?null:best;
        if(dropping&&closeByDate){
            String rest=DROP.matcher(WHEN.matcher(clean(line.text)).replaceAll(" ")).replaceAll(" ");
            rest=ELLIPSIS.matcher(rest).replaceAll(" ").replaceAll("[^\\p{L}\\p{M}\\d]","");
            return rest.isEmpty()&&!dateTie?dateMatch:null;
        }
        if(!date.isEmpty()&&query.isEmpty()){
            if(kind.equals("DECISION"))return dateTie?null:dateMatch;
            if(kind.equals("IDEA")&&recentTopics.size()==1)return only;
        }
        if(recent!=1 || (ref!=0&&ref!=only.evidence.get(0)))return null;
        if(!(change||kind.matches("DROP|CANCEL|DONE")||kind.equals("DECISION")&&pending(only)))return null;
        String rest=ELLIPSIS.matcher(clean(line.text)).replaceAll("").replaceAll("[^\\p{L}\\p{M}\\d]","");
        if(rest.isEmpty()&&(has(POINTER,line.text)||kind.equals("DECISION")||kind.equals("DONE")))return only;
        return null;
    }
}
