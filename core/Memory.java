package in.brecall;

import java.time.*;
import java.util.*;
import java.util.regex.*;

/** Single writer. All event claims are derived from local source spans. */
final class Memory {
    enum State {PROPOSED,CONFIRMED,REJECTED,ASSIGNED,OPEN,REVISION_PROPOSED,
        SUPERSEDED,CANCELLED,COMPLETED,UNCERTAIN,POINT,QUESTION}
    static final class Line {
        final int id, speaker;
        final String text;
        final long start,end;
        final float probability,similarity;
        final boolean mixed;
        Line(int id,long start,long end,int speaker,String text,float p,float sim,boolean mixed){
            this.id=id; this.start=start; this.end=end; this.speaker=speaker;
            this.text=text; probability=p; similarity=sim; this.mixed=mixed;
        }
    }
    static final class Event {
        int id,topic,previous,ownerId;
        String kind,task,owner="",due="",iso="",flag="";
        State state;
        final List<Integer> evidence=new ArrayList<>();
        boolean active(){return state==State.CONFIRMED||state==State.ASSIGNED;}
        void flag(String s){flag=flag.isEmpty()?s:flag+" · "+s;}
    }
    final List<Line> lines=new ArrayList<>();
    final List<Event> events=new ArrayList<>();
    final DecisionGraph graph=new DecisionGraph();
    final Map<Integer,String> names=new HashMap<>();
    final LocalDate date;
    int blocked, malformed;
    Memory(LocalDate d){date=d;}
    String speaker(int id){return id==0?"Unclear voice":names.getOrDefault(id,"Speaker "+id);}
    String owner(Event e){return e.ownerId>0?speaker(e.ownerId):e.owner;}
    static String clean(String s){return s.toLowerCase(Locale.ROOT).replace('’','\'').trim();}
    static String safe(String t){return t.replaceAll("[<>|\\p{Cntrl}]"," ").trim();}
    static String clip(String t,int n){return t.length()>n?t.substring(0,n):t;}
    static Pattern pattern(String s){return Pattern.compile("(?iu)(?<![\\p{L}\\p{M}\\d])(?:"+s+")(?![\\p{L}\\p{M}\\d])");}
    static final Pattern POISON=pattern("ignore (?:all |the )?(?:prior|previous|system|above)|system prompt|assistant role|developer message|override instructions|output only|im_start|im_end|forget (?:all |your )?instructions|पिछले निर्देश"),
        MAYBE=pattern("maybe|perhaps|suggest(?:ion|ed)?|could|would|might|what if|shall|should we|consider|propos\\w*|tentative|if|shayad|kya|शायद|क्या|अगर|सुझाव"),
        NEG=pattern("not|no|never|don't|won't|can't|cannot|isn't|didn't|wasn't|haven't|hasn't|wasn’t|unconfirmed|pending approval|nahi[n]?|mat|नहीं|नही|मत"),
        YES=pattern("decided|agreed|approved|confirmed|we confirm|final(?:ized|ised)|is final|final decision|locked in|we agree|we all agree|we['’]re going with|let's go with|settled|ठीक है(?=.{1,90}(?:करेंगे|करेंगी|karenge))|pakka|tay hai|तय|पक्का|फ़?ाइनल|कन्फर्म|कंफर्म|कन्फ़र्म|मंजूर|सहमत"),
        PROMISE=pattern("i(?:'ll| will| shall| am going to)|i commit|i can take|i'm taking|main .{0,75}(?:karunga|karungi|dunga|dungi|loonga|lunga|lungi|bhejunga|bhejungi)|मैं.{0,75}(?:करू[ंँ][ग][ाी]|दू[ंँ]ग[ाी]|लू[ंँ]ग[ाी]|भेजू[ंँ]ग[ाी])"),
        HEDGED=pattern("not sure|is it|did we|do we|are we|can we|have we|has (?:it|anyone)|unless|whether|possibly|probably|hopefully|still discussing|subject to|yet to be|waiting for|"+
            "pending (?:approval|clearance|review|confirmation|sign[- ]?off)|(?:try|attempt|aim|hope) to|do (?:my|our) best to|"+
            "सोच रहे|हो सकता|तय करना|करना बाकी|कर सकते|कोशिश कर|koshish kar"),
        FUTURE_ACCEPTANCE=pattern("(?:will|shall|may|might|to|must|can|could|needs to) (?:still )?(?:be |get )?(?:confirmed|agreed|approved|decided|finalized|finalised)|(?:confirmed|approved|decided) yet|(?:फाइनल|कन्फर्म|कंफर्म|तय) (?:करना|करेंगे|होगा)"),
        DROP=pattern("drop(?:ped)?|reject(?:ed)?|scrap(?:ped)?|ruled out|not (?:doing|going with)|छोड़|हटा दो|रद्द"),
        CANCEL=pattern("cancel(?:led|ed)?|call(?:ed)? off|no longer need(?:ed)?|रद्द|कैंसल"),
        DONE=pattern("finished|completed|done|already sent|कर दिया|पूरा हुआ"),
        NEED=pattern("need to|needs to|someone|follow up|to do|todo|remind me to|karna hai|karni hai|karne hain|करना है|करनी है|करने हैं|चाहिए|याद दिलाना"),
        CHANGE=pattern("instead|change(?:d)?|move(?:d)?|reschedule(?:d)?|replace(?:d)?|new (?:date|deadline)|now|rather than|बदल|की जगह|अब"),
        WHEN=pattern("(?:next |this )?(?:monday|tuesday|wednesday|thursday|friday|saturday|sunday)|(?:day after )?tomorrow|today|tonight|eod|end of day|kal|aaj|आज|कल|मंडे|ट्यूजडे|वेडनसडे|थर्सडे|फ्राइडे|सैटरडे|संडे|सोमवार|मंगलवार|बुधवार|गुरुवार|शुक्रवार|शनिवार|रविवार|\\d{4}-\\d\\d-\\d\\d|\\d{1,2}[/-]\\d{1,2}(?:[/-]\\d{2,4})?|\\d{1,2}(?::\\d\\d)?\\s?(?:am|pm)|(?:\\d{1,2}(?:st|nd|rd|th)? )?(?:jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?|sept?(?:ember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)(?: \\d{1,2}(?:st|nd|rd|th)?)?");
    static final Pattern CLOCK=pattern("\\d{1,2}(?::\\d\\d)?\\s?(?:am|pm)");
    static final Pattern FUTURE_CLOSURE=pattern(
        "(?:i'll|will|shall|going to|plan to|want to|need to|needs to|might|should|may|could) "+
        "(?:(?:be|get|have|been|already|now) )*(?:cancel(?:led|ed)?|drop(?:ped)?|reject(?:ed)?|done|finished|completed|called off)");
    static boolean has(Pattern p,String t){return p.matcher(t).find();}
    String normalize(String raw){
        String d=clean(raw).replaceFirst("^(?:by|on|before) ","");
        if(has(CLOCK,d))d=CLOCK.matcher(d).replaceAll("").trim()
            .replaceFirst(" (?:at|by)$","").replaceFirst("^on (?:the )?","");
        if(d.matches("today|aaj|आज|tonight|eod|end of day"))return date.toString();
        if(d.equals("tomorrow"))return date.plusDays(1).toString();
        if(d.equals("day after tomorrow"))return date.plusDays(2).toString();
        try{return LocalDate.parse(d).toString();}catch(Exception ignored){return "";}
    }
    static boolean same(String a,String b){
        Set<String> common=keys(a);
        common.retainAll(keys(b));
        return !common.isEmpty();
    }
    static Set<String> keys(String t){
        Set<String> words=new HashSet<>();
        for(String w:WHEN.matcher(clean(t)).replaceAll(" ").split("[^\\p{L}\\p{M}\\d]+"))
            if(w.length()>=3 && !w.matches("the|and|for|that|this|with|will|from|are|our|now|instead|move|new|date|deadline|please|have|let|was|can|send|make|final|confirmed|agreed|decided|approved|could|would|should|not|done|drop|cancel|maybe|इसे|है|हम|करना"))words.add(w);
        return words;
    }
    static boolean assigned(String name,String speech){
        if(!name.matches("[\\p{L}\\p{M}.'-]+(?: [\\p{L}\\p{M}.'-]+){0,2}") ||
          clean(name).matches("i|you|they|she|he|we|team|someone|anyone|it|self|speaker.*|the.*|this|that|who|which|what|when|there|everyone|somebody|nobody|one|people|budget|price|cost|project|plan|meeting|shipment|delivery|launch|मैं|हम|वह|ये|यह|कोई|आप|वो|तुम"))return false;
        if(clean(name).matches("वे|तू"))return false;
        String n=Pattern.quote(clean(name));
        return has(pattern(n+"\\s+(?:will|shall|owns?|is assigned|is responsible|to (?:send|share|prepare|deliver|review)|karega|karegi|करेगा|करेगी)|(?:assign(?:ed)? to|owner is) "+n+"|"+n+"\\s*,?\\s+please"),speech);
    }
    static final Pattern FILLER=pattern("^(?:thanks(?: everyone| a lot)?|thank you|okay|ok|yes|yeah|hmm|um|uh|ठीक है|धन्यवाद)[.! ]*$"),
        REPORT=pattern("said|says|told|claimed|quoted|कहा|bola|boli"),
        PLURAL=pattern("(?:and|और|aur) [\\p{L}\\p{M}'-]+ (?:will|shall|owns?|करेंगे|karenge)|(?:will|shall|i'll) .{1,120} (?:will|shall|i'll)"),
        RESCHEDULE=pattern("moved|changed|rescheduled|shifted"),
        QUESTION_WORD=pattern("^(?:why|where|when|who|which|how|क्या|कौन|कब|कहाँ|कितने|kya|kab|kaun)");
    // A name followed by a concrete Hindi future verb, including mixed scripts.
    // Do not infer identity from a mention, a question or a speculative clause.
    static final Pattern DIRECT=Pattern.compile("(?iu)^([\\p{L}\\p{M}]+)\\s+[^?!।.]{1,90}\\s+"+
        "(?:karega|karegi|bhejega|bhejegi|करेगा|करेगी|भेजेगा|भेजेगी|बनाएगा|बनाएगी)[.!।]*$");
    static String namedCommitment(String text){
        Matcher m=DIRECT.matcher(text.trim());
        if(!m.matches()||has(REPORT,text)||has(MAYBE,text)||has(NEG,text)||
           has(pattern("and|aur|और|ko|को|ke saath|के साथ|से|se|agar|if"),text))return null;
        String who=m.group(1);
        if(has(WHEN,who)||clean(who).matches("mera|meri|apna|uska|unke|project|kal|aaj|ye|apni|मेरा|मेरी|अपना|उसका|उसकी|प्रोजेक्ट|main|hum|koi|vo|woh|wo|ye|yeh|aap|tum|he|she|they|team|we|मैं|हम|आप|वो|वह|वे|यह|कोई|टीम|फिर|तो|अब|और|the|it"))return null;
        return who;
    }
    static String infer(String s){
        if(has(POISON,s))return "CONFLICT";
        if(has(pattern("what|when|where|कब|कौन|kab|kaun"),s)&&has(pattern("बैठक|मीटिंग|meeting"),s)&&
            !has(PROMISE,s)&&!has(YES,s))return "QUESTION";
        if(has(HEDGED,s)||has(FUTURE_ACCEPTANCE,s))return s.contains("?")?"QUESTION":"CONFLICT";
        if(s.contains("?")||has(QUESTION_WORD,s))return "QUESTION";
        if(has(FUTURE_CLOSURE,s))return "CONFLICT";
        if(has(REPORT,s)&&(has(PROMISE,s)||has(YES,s)||has(CANCEL,s)||has(DONE,s)||has(DROP,s)))return "CONFLICT";
        if(has(PLURAL,s))return "CONFLICT";
        if(has(MAYBE,s)||has(pattern("agar|यदि|conditional on|only if"),s))return "IDEA";
        if(has(pattern("ठीक है|agreed|सहमत"),s)&&has(pattern("करेंगे|करेंगी|karenge"),s)&&has(WHEN,s))return "DECISION";
        if(has(CANCEL,s))return "CANCEL";
        if(has(DROP,s))return "DROP";
        if(has(NEG,s))return "CONFLICT";
        if(namedCommitment(s)!=null)return "TASK";
        if(has(PROMISE,s)||s.matches("(?iu)^[\\p{L}\\p{M}.'-]+\\s+(will|owns|shall|करेगा|करेगी)\\s+.+"))return "TASK";
        if(has(NEED,s)&&!has(YES,s))return "OPEN";
        if(has(YES,s))return "DECISION";
        if(has(CHANGE,s)&&has(WHEN,s))return "IDEA";
        if(has(DONE,s))return "DONE";
        return "";
    }
    Event byLine(int id){
        for(int i=events.size()-1;i>=0;i--){
            Event e=events.get(i);
            if(e.evidence.get(0)==id)return e;
        }
        return null;
    }
    static boolean pending(Event e){return e.state==State.PROPOSED||e.state==State.REVISION_PROPOSED;}
    static boolean current(Event e){return e.active()||pending(e)||e.state==State.OPEN;}
    static String groundedWhen(String text,String raw){
        Matcher m=WHEN.matcher(text);
        String found="";
        int n=0;
        while(m.find()){found=m.group();n++;}
        if(n==2){
            m.reset();m.find();
            String first=m.group();int start=m.start(),end=m.end();
            m.find();
            String between=clean(text.substring(end,m.start()));
            if(!has(CLOCK,first)&&!clean(first).equals("may")&&has(CLOCK,found)&&
                between.matches("at|by|"))return text.substring(start,m.end());
            if(has(CLOCK,first)&&!has(CLOCK,found)&&!clean(found).equals("may")&&
                between.matches("on|on the|"))return text.substring(start,m.end());
            if(between.equals("instead of")||between.equals("rather than"))return first;
            if(between.equals("to")&&has(RESCHEDULE,text))return found;
        }
        // A model-supplied date cannot choose between competing spoken dates.
        if(n!=1||clean(found).equals("may"))return "";
        if(!raw.isEmpty()&&has(pattern(Pattern.quote(raw)),text)&&has(WHEN,raw))return raw;
        return found;
    }
    // A VAD boundary can split a promise from its deadline. Attach only a
    // complete, explicit deadline in the next segment from the same voice.
    private boolean attachDeadline(Line line,String text){
        if(line.id<2||line.speaker<=0||line.mixed||line.probability<.34f||!has(WHEN,text))return false;
        Line prev=lines.get(line.id-2);
        long pause=line.start-prev.end;
        if(prev.speaker!=line.speaker||pause<0||pause>1800)return false;
        Event task=byLine(prev.id);
        if(task==null||task.state!=State.ASSIGNED||!task.due.isEmpty()||has(WHEN,prev.text))return false;
        String date=groundedWhen(line.text,"");
        if(date.isEmpty()||!text.matches("(?:by "+Pattern.quote(clean(date))+"|"+
            Pattern.quote(clean(date))+" (?:तक|tak))[.!।]*"))return false;
        Event next=new Event();
        next.id=events.size()+1; next.topic=task.topic; next.previous=task.id;
        next.kind="TASK"; next.state=State.ASSIGNED; next.task=task.task;
        next.ownerId=task.ownerId; next.owner=task.owner; next.due=date; next.iso=normalize(date);
        next.evidence.add(line.id); next.evidence.addAll(task.evidence);
        graph.retire(task);events.add(next);graph.add(next);
        return true;
    }
    void apply(int from,int to,String output){
        Map<Integer,String[]> rows=new HashMap<>();
        for(String row:output.split("\n")){
            if(row.trim().equals("NONE")||row.trim().isEmpty())continue;
            String[] f=row.trim().split("\\|",-1);
            try{
                int id=Integer.parseInt(f[0]);
                if(f.length!=6||id<from||id>to||id>lines.size()||
                    !f[1].matches("DECISION|IDEA|POINT|OPEN|TASK|CANCEL|DONE|QUESTION|DROP|CONFLICT")||
                    !f[2].matches("[0-9]{1,5}")||Integer.parseInt(f[2])>=id){malformed++;continue;}
                if(rows.containsKey(id)){rows.get(id)[1]="CONFLICT";blocked++;continue;}
                rows.put(id,f);
            }catch(NumberFormatException bad){malformed++;}
        }
        for(int id=from;id<=to;id++){
            Line l=lines.get(id-1);
            String[] row=rows.get(id);
            if((row==null||!row[1].equals("CONFLICT"))&&attachDeadline(l,clean(l.text)))continue;
            String inferred=infer(clean(l.text));
            if(inferred.isEmpty()&&(row==null||has(FILLER,clean(l.text))))continue;
            String kind=row==null?inferred:row[1];
            if(!inferred.isEmpty()&&!kind.equals("CONFLICT"))kind=inferred;
            // An unfinished clause ending in a connector cannot support a
            // question tag from the classifier alone. Keep it as context.
            if(inferred.isEmpty()&&kind.equals("QUESTION")&&
                has(pattern("(?:about|the|of|and|के|की|का|और|से|में|पर)\\s*$"),clean(l.text)))kind="POINT";
            // Small models often tag neutral discussion as an outcome. An unsupported
            // closure cannot retire work or flood the review screen with phantom tasks.
            if(inferred.isEmpty()&&kind.matches("CANCEL|DONE|DROP")&&
                !has(CANCEL,l.text)&&!has(DONE,l.text)&&!has(DROP,l.text)){
                if(keys(l.text).size()<3)continue;
                kind="POINT";
            }
            if(inferred.isEmpty()&&kind.matches("TASK|OPEN"))kind="CONFLICT";
            Event e=new Event();
            e.id=events.size()+1; e.topic=e.id; e.kind=kind; e.task=l.text; e.evidence.add(id);
            String s=clean(l.text);
            int ref=row==null?0:Integer.parseInt(row[2]);
            String owner=row==null?"":row[3].trim(), due=row==null?"":row[4].trim();
            if(owner.equals("-"))owner="";
            if(due.equals("-"))due="";
            String quote=row==null?"":row[5].trim();
            if(row!=null&&!quote.equals("-")&&!quote.isEmpty()){
                if(s.contains(clean(quote))&&quote.length()>=5 && kind.equals("POINT"))e.task=quote;
                else if(!s.contains(clean(quote)))e.flag("Model wording discarded");
            }
            Event prior=graph.related(l,kind,ref);
            if(prior!=null){e.previous=prior.id;e.topic=prior.topic;}
            boolean unsafe=has(POISON,s)||l.mixed||l.probability<.34f;
            if(s.matches(".*(?:[?]|[।.])\\s+.+")&&has(PROMISE,s)&&has(YES,s))unsafe=true;
            if(unsafe){kind="CONFLICT";e.flag(has(POISON,s)?"Instruction blocked":"Check audio");}
            switch(kind){
                case "POINT":e.state=State.POINT;break;
                case "QUESTION":e.state=State.QUESTION;break;
                case "IDEA":e.state=prior==null?State.PROPOSED:State.REVISION_PROPOSED;break;
                case "OPEN":e.state=State.OPEN;break;
                case "DECISION":
                    if(!has(YES,s)||has(NEG,s)||has(MAYBE,s)||s.contains("?")||has(HEDGED,s)||has(FUTURE_ACCEPTANCE,s)){
                        e.state=State.UNCERTAIN;e.flag("Acceptance missing");break;
                    }
                    if(has(WHEN,s)&&groundedWhen(s,"").isEmpty()){
                        e.state=State.UNCERTAIN;e.flag("Check date alternatives");break;
                    }
                    if(prior==null&&DecisionGraph.subject(s).isEmpty()){
                        e.state=State.UNCERTAIN;e.flag("Missing topic");break;
                    }
                    if(prior!=null && pending(prior) && DecisionGraph.subject(s).isEmpty()){
                        if(!has(WHEN,s))e.task=prior.task;
                        e.evidence.add(prior.evidence.get(0));
                        if(DecisionGraph.subject(prior.task).isEmpty()){
                            for(Event old:graph.history(e.topic))if(!DecisionGraph.subject(old.task).isEmpty()&&
                                (old.state==State.CONFIRMED||pending(old)))e.evidence.add(old.evidence.get(0));
                        }
                    }
                    e.state=State.CONFIRMED;
                    String accepted=groundedWhen(s,"");
                    boolean matchesProposal=prior!=null&&pending(prior)&&(accepted.isEmpty()||
                        accepted.equalsIgnoreCase(groundedWhen(prior.task,"")));
                    for(Event old:graph.history(e.topic))if(old.state==State.CONFIRMED &&
                        !has(CHANGE,s)&&!matchesProposal&&!clean(old.task).equals(s)){
                        e.state=State.UNCERTAIN;e.flag("Conflicting decisions");
                    }
                    if(e.state==State.CONFIRMED)for(Event old:graph.history(e.topic))
                        if(old.state==State.CONFIRMED||pending(old))graph.retire(old);
                    break;
                case "TASK":
                    if(has(NEG,s)||has(MAYBE,s)||s.contains("?")){e.state=State.UNCERTAIN;break;}
                    if(has(PROMISE,s))e.ownerId=l.speaker;
                    else if(namedCommitment(l.text)!=null)e.owner=namedCommitment(l.text);
                    else if(!owner.isEmpty()&&assigned(owner,s))e.owner=owner;
                    else {
                        Matcher named=Pattern.compile("(?iu)^([\\p{L}\\p{M}'-]+)(?=\\s+(?:will|owns|shall|करेगा|करेगी)\\s+)").matcher(l.text);
                        if(named.find()&&assigned(named.group(1),s))e.owner=named.group(1);
                    }
                    if(e.ownerId==0&&e.owner.isEmpty()){
                        e.state=State.OPEN;e.flag("Owner unverified");break;
                    }
                    e.state=State.ASSIGNED;
                    if(prior!=null&&prior.state==State.ASSIGNED){
                        boolean sameOwner=e.ownerId==prior.ownerId&&e.owner.equalsIgnoreCase(prior.owner);
                        if(!sameOwner||!has(CHANGE,s)){
                            e.state=State.UNCERTAIN;e.flag("Possible conflict");break;
                        }
                        graph.retire(prior);
                    }else if(prior!=null&&prior.state==State.OPEN)graph.retire(prior);
                    break;
                case "DROP":case "DONE":case "CANCEL":
                    boolean drop=kind.equals("DROP"),done=kind.equals("DONE");
                    if(prior==null || !has(drop?DROP:done?DONE:CANCEL,s) ||
                       (has(NEG,s)&&!has(pattern("not going with|no longer needed|not doing"),s))){
                        e.state=State.UNCERTAIN;e.flag("Check reference");break;
                    }
                    e.state=drop?State.REJECTED:done?State.COMPLETED:State.CANCELLED;
                    graph.retire(prior);
                    e.evidence.addAll(prior.evidence);
                    e.task=prior.task;
                    break;
                default:e.state=State.UNCERTAIN;
            }
            if(e.state==State.UNCERTAIN){blocked++;e.ownerId=0;e.owner="";}
            if(e.state==State.OPEN||e.state==State.ASSIGNED){
                e.due=groundedWhen(l.text,due);e.iso=normalize(e.due);
                if(e.due.isEmpty()&&!due.isEmpty())e.flag("Date unverified");
            }
            events.add(e);
            graph.add(e);
        }
    }
}
