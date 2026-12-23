package in.brecall;

import java.util.*;
import java.util.regex.*;
import static in.brecall.Memory.*;

/** Extractive metadata. Do not add inferred labels to transcript evidence. */
final class Topics {
    static final Pattern NAME=Pattern.compile("(?iu)(?:\\b(?:with|to|से|साथ)\\s+)([\\p{L}\\p{M}]+)|([\\p{L}\\p{M}]+)\\s+(?:ke saath|के साथ|ने कहा|will handle|will prepare)\\b");
    static final Pattern ORG=Pattern.compile("\\b([\\p{Lu}][\\p{L}\\p{M}0-9&-]+)\\s+(?i:project|team|company|inc|labs|ltd|limited|technologies)\\b");
    static final Pattern PROJECT=pattern("project|planning|prototype|milestone|sprint|योजना|प्रोजेक्ट|परियोजना");
    final Set<String> people=new LinkedHashSet<>(),orgs=new LinkedHashSet<>(),dates=new LinkedHashSet<>();
    final List<String> tags=new ArrayList<>();
    String category;
    static String[] sentences(String text){
        // Split only at sentence boundaries and explicit independent assignments.
        if(has(NEG,text)||has(MAYBE,text)||has(POISON,text)||has(REPORT,text)||has(HEDGED,text))
            return new String[]{text};
        return text.split("(?<=[.!?।])\\s+(?!\\d)|\\s+and\\s+(?=\\p{Lu}[\\p{L}\\p{M}]+ will )");
    }
    static String tidy(String s){
        String clean=s.replaceAll("(?iu)(?<![\\p{L}\\p{M}])(?:umm+|um|uh+|erm|हम्म)[, ]+","")
            .replaceAll("\\s+([,.!?।])","$1").replaceAll("\\s+"," ").trim();
        return clean.isEmpty()?s:clean;
    }
    static String title(Memory m){
        for(State wanted:new State[]{State.CONFIRMED,State.ASSIGNED,State.OPEN,State.POINT})
            for(Event e:m.events)if(e.state==wanted&&!has(POISON,e.task))return titleText(e.task);
        for(Line l:m.lines)if(!has(POISON,l.text)&&!has(FILLER,l.text))return titleText(l.text);
        return "";
    }
    static String titleText(String text){
        String t=tidy(text).replaceFirst("[.!।]+$","");
        if(t.length()<=62)return t;
        int end=t.lastIndexOf(' ',59);
        return t.substring(0,end<8?59:end)+"…";
    }
    Topics(Memory m){
        people.addAll(m.names.values());
        boolean project=false,tasks=false;
        Map<String,Integer> freq=new LinkedHashMap<>();
        for(Event e:m.events){
            if(e.state==State.ASSIGNED&&!e.owner.isEmpty())people.add(e.owner);
            tasks|=e.state==State.ASSIGNED||e.state==State.OPEN;
        }
        for(Line l:m.lines){
            if(has(POISON,l.text))continue;
            project|=has(PROJECT,l.text);
            Matcher match=NAME.matcher(l.text);
            while(match.find()){
                String n=match.group(1)==null?match.group(2):match.group(1);
                if((Character.isUpperCase(n.codePointAt(0))||n.matches("[\\u0900-\\u097F]+"))&&
                    !has(WHEN,n)&&!clean(n).matches("i|he|she|we|they|you|this|that|it|who|हम|मैं|उसने|यह|के|से|में"))people.add(n);
            }
            match=ORG.matcher(l.text);
            while(match.find())if(!clean(match.group(1)).matches("our|the|this|a|my|that"))orgs.add(match.group(1));
            match=WHEN.matcher(l.text);
            while(match.find())if(!match.group().equalsIgnoreCase("may"))dates.add(match.group());
            for(String word:clean(l.text).split("[^\\p{L}\\p{M}0-9]+"))
                if(word.length()>=4&&!has(WHEN,word)&&!word.matches("will|would|with|from|this|that|have|they|your|just|about|need|please|also|were|what|into|there|some|karna|maine|mujhe|hai|saath|करना|मुझे|साथ|लिए"))
                    freq.merge(word,1,Integer::sum);
        }
        people.removeAll(orgs);
        freq.keySet().stream().sorted(Comparator.comparingInt((String w)->freq.get(w)).reversed()).limit(4).forEach(tags::add);
        category=project?"Project planning":m.lines.size()>4||m.lines.stream().map(l->l.speaker).distinct().count()>1?
            "Meeting":tasks?"Follow-up":"Quick thought";
    }
}
