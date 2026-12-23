package in.brecall;

import java.text.Normalizer;
import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.regex.*;
import static in.brecall.Memory.*;

final class RecallQuery {
    static final Map<String,String> aliases=new HashMap<>();
    static {
        for(String group:new String[]{"presentation presentations ppt slides प्रेजेंटेशन प्रेज़ेंटेशन प्रस्तुति",
            "project projects प्रोजेक्ट परियोजना","meeting meetings मीटिंग बैठक","report reports रिपोर्ट",
            "deadline deadlines due डेडलाइन","task tasks action actions काम kaam कार्य","decision decisions फैसला फैसले फ़ैसला निर्णय nirnay faisle faisla",
            "test testing टेस्ट टेस्टिंग परीक्षण जाँच जांच","integration इंटीग्रेशन","backend बैकएंड","release रिलीज़ रिलीज",
            "complete completed finish finished पूरा पूरी","concern concerns risks risk blockers blocker चिंता समस्या जोखिम",
            "file files फाइल फ़ाइल","date dates तारीख दिनांक","discussion discussed discuss चर्चा charcha",
            "today aaj आज","kal कल","yesterday बीते","week hafta hafte हफ्ते सप्ताह","this isweek इस",
            "pending बाकी baaki baki","prototype प्रोटोटाइप","budget बजट","model मॉडल",
            "final फाइनल","send sent भेजना bhejna","prepare preparation तैयार ready",
            "monday सोमवार","tuesday मंगलवार","wednesday बुधवार","thursday गुरुवार","friday शुक्रवार","saturday शनिवार","sunday रविवार"}){
            for(String w:group.split(" "))aliases.put(w,group.split(" ")[0]);
        }
    }
    // A compact, deterministic phonetic key for matching Indian names across scripts.
    static String phonetic(String s){
        String from="कखगघङचछजझञटठडढणतथदधनपफबभमयरलवशषसह";
        String[] roman="k kh g gh n ch ch j j n t th d dh n t th d dh n p f b bh m y r l v sh sh s h".split(" ");
        StringBuilder b=new StringBuilder();
        for(char c:s.toCharArray()){
            int i=from.indexOf(c);
            if(i>=0)b.append(roman[i]);else if(c=='ं'||c=='ँ')b.append('n');
            else if(c>='a'&&c<='z')b.append(c);
        }
        return b.toString().replaceAll("[aeiou]","").replace('w','v');
    }
    static String normalize(String text){
        StringJoiner words=new StringJoiner(" ");
        for(String word:Normalizer.normalize(clean(text),Normalizer.Form.NFC).split("[^\\p{L}\\p{M}\\p{N}]+"))
            if(!word.isEmpty())words.add(aliases.getOrDefault(word,word));
        return words.toString();
    }
    static Set<String> terms(String text){
        Set<String> out=new LinkedHashSet<>();
        for(String w:normalize(text).split(" "))if(!w.isEmpty()){
            out.add(w);
            String p=phonetic(w);
            if(p.length()>=3)out.add("ph"+p);
        }
        return out;
    }
    final Set<String> keys=new LinkedHashSet<>();
    boolean tasks,deadlines,week,decisions,summary,follow,said,risks,meetingDate,tomorrow,commitments;
    final Map<Long,Set<Integer>> context=new HashMap<>();
    int count;
    LocalDate recorded;
    final LocalDate today;
    final String question;
    RecallQuery(String text,LocalDate now){
        today=now;question=clip(safe(text),220);
        String q=" "+normalize(text)+" ";
        week=q.contains(" week ")&&q.matches(".* (?:this|is|current) .*");
        deadlines=q.contains(" deadline ")||q.contains(" when ")||q.contains(" kab ")||q.contains(" कब ");
        tasks=q.contains(" task ")||q.contains(" pending ")||q.contains(" todo ");
        decisions=q.contains(" decision ")||q.contains(" decided ");
        said=q.matches(".* (?:say|said|kaha|bola|कहा|बोला) .*");
        follow=q.matches(".* (?:that|those|they|it|them|he|she|then|and|what about|uska|usne|उसने|उसका|फिर|और) .*");
        summary=q.matches(".* (?:summary|summarize|summarise|recap|सारांश|important|record|recorded|रिकॉर्ड|रिकार्ड) .*");
        risks=q.contains(" concern ");
        meetingDate=q.contains(" meeting ")&&(q.contains(" date ")||deadlines);
        if(meetingDate)deadlines=false;
        commitments=q.matches(".* (?:commitment|commitments|committed|promised|agreed|assigned|responsible) .*")&&!decisions;
        if(q.contains(" discussion ")||q.contains(" important ")||q.contains(" महत्वपूर्ण "))summary=true;
        tomorrow=q.matches(".* (?:tomorrow|kal (?:tak|तक)) .*");
        if(tomorrow)deadlines=true;
        if(q.matches(".* (?:last|past|recent|पिछली) (?:3|three|teen|तीन) .*")){count=3;summary=true;}
        else if(q.contains(" last meeting ")){count=1;summary=true;}
        if(q.contains(" yesterday ")||q.contains(" kal ")&&!tomorrow)recorded=now.minusDays(1);
        if(q.contains(" today "))recorded=now;
        Matcher iso=Pattern.compile("\\b\\d{4}-\\d{2}-\\d{2}\\b").matcher(text);
        if(iso.find())try{recorded=LocalDate.parse(iso.group());q=q.replace(normalize(iso.group())," ");}catch(DateTimeException ignored){}
        for(String w:q.trim().split(" ")){
            if(w.matches("liye|liya|लिए|लिये|गए|गये|li|gaye|gaya|gayi|hua|hui|huye|hue|हुआ|हुई|हुए|taken|made|raise|raised|concern|commitments?|committed|promised|assigned|responsible|agreed|karna|karni|करना|करनी|तक|tak|tomorrow|discussion|hain|huwa|kin|kaunsa|kaunse|हैं|सभी"))continue;
            if((meetingDate||deadlines)&&w.equals("date")||tomorrow&&w.equals("complete"))continue;
            if(w.matches("what|did|say|said|says|has|have|is|will|shall|his|her|their|a|an|the|about|which|to|do|of|my|our|from|in|at|was|were|are|for|on|by|with|and|i|we|me|show|tell|find|list|give|please|any|coming|up|next|record|recorded|important|notes|note|voice|meeting|task|items|pending|todo|deadline|week|this|current|today|kal|yesterday|summarize|summarise|summary|recap|decision|decided|when|who|whom|how|that|those|they|it|them|he|she|then|last|past|recent|discuss|kya|ki|ke|ka|kiya|kaha|maine|ne|baat|thi|hai|tha|se|mein|me|bola|kab|kaun|uska|usne|aur|क्या|की|के|का|किया|कहा|मैंने|ने|बात|थी|है|हैं|था|से|में|बोला|कब|कौन|उसका|उसने|फिर|और|सारांश|पिछली|महत्वपूर्ण|बारे|रिकॉर्ड|रिकार्ड|था|मेरी|baare|bare|mujhe|batao|बताओ|मुझे"))continue;
            if(count==3&&w.matches("3|three|teen|तीन"))continue;
            if(!w.isEmpty())keys.add(w);
        }
    }
    boolean meaningful(){return !keys.isEmpty()||tasks||deadlines||decisions||summary||recorded!=null||follow||risks||meetingDate||commitments;}
    boolean matches(Set<String> words){
        for(String k:keys){
            String p=phonetic(k);
            if(!words.contains(k)&&!(p.length()>=3&&words.contains("ph"+p)))return false;
        }
        return true;
    }
    // Reject broad fuzzy matches on people, short words, numbers, and dates.
    static boolean near(String a,String b){
        if(a.length()<5||b.length()<5||Math.abs(a.length()-b.length())>1||!a.matches("[a-z]+")||!b.matches("[a-z]+")||a.charAt(0)!=b.charAt(0))return false;
        if(a.length()>b.length())return near(b,a);
        int i=0;while(i<a.length()&&a.charAt(i)==b.charAt(i))i++;
        if(i==a.length())return true;
        if(a.length()<b.length())return a.substring(i).equals(b.substring(i+1));
        if(a.substring(i+1).equals(b.substring(i+1)))return true;
        return i+1<a.length()&&a.charAt(i)==b.charAt(i+1)&&a.charAt(i+1)==b.charAt(i)&&a.substring(i+2).equals(b.substring(i+2));
    }
    boolean approx(Set<String> words){
        if(said||keys.isEmpty())return false;
        int misses=0;
        for(String key:keys)if(!words.contains(key)){
            if(++misses>1||has(WHEN,key))return false;
            boolean similar=false;
            for(String term:words)if(!term.startsWith("ph")&&(aliases.containsKey(term)||has(Minutes.TITLE,term))&&near(key,term)){similar=true;break;}
            if(!similar)return false;
        }
        return misses==1;
    }
    boolean inWeek(Memory m,Event e){
        if(!week&&!tomorrow)return true;
        LocalDate due=null;
        if(!e.iso.isEmpty())try{due=LocalDate.parse(e.iso);}catch(DateTimeException ignored){}
        if(due==null){
            String day=normalize(e.due);
            for(DayOfWeek d:DayOfWeek.values())if(day.equals(d.name().toLowerCase(Locale.ROOT)))
                due=m.date.with(TemporalAdjusters.nextOrSame(d));
        }
        if(due==null&&Minutes.futureKal(e))due=m.date.plusDays(1);
        if(tomorrow){
            return today.plusDays(1).equals(due);
        }
        return due!=null&&!due.isBefore(today)&&!due.isAfter(today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY)));
    }
}
