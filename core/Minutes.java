package in.brecall;

import java.util.*;
import java.util.regex.*;
import static in.brecall.Memory.*;

/** English projection of immutable speech. No generated text is an owner, date or state transition. */
final class Minutes {
    static final String MISSING="Not specified";
    static final String REVIEW="English wording unavailable. Check the timestamped source.";
    static final Map<String,String> technical=new HashMap<>();
    static final Pattern WORD=Pattern.compile("[\\p{L}\\p{M}]+");
    static final Pattern ROMAN=pattern("karni|karne|karen|kare|kiya|kiya tha|raha|rahi|hua|huye|hue|hai|hoga|mein|mujhe|tak|liye|bhi|baad|bhejega|bhejegi|karoge|karoge|karo|karenge|kuch|kaam|chalo|theek|kisi|lagega|kaise|zaroori|shayad|karunga|chahte|chahiye|hume|hame|ham|hum|aap|milega|denge|dunga|gaya|gayi|gaye|bola|aur|nahi|baat|kal|aaj|hoon|nahin|kyunki|unka|phir|rahe|kar|karke|kahan|hogi|humein|usne|maine|banana hai|pura|bhej|karo|hone|iske|iska|karta|karte|shuru|rakhna|chalo|ka|ki|ke|ko|ne|yeh|abhi");
    static final Pattern RISK=pattern("risk[s]?|concerns?|worried|delay(?:ed)?|blocked|blockers?|dependency|depends on|waiting for|missing|at risk|रुक|रुका|देरी|समस्या|जोखिम|चिंता|बाधा|dikkat|samasya|chinta|ruka");
    static final Pattern CONDITION=pattern("if|unless|subject to|pending approval|conditional|agar|अगर|यदि");
    static final Pattern DATE=pattern("monday|tuesday|wednesday|thursday|friday|saturday|sunday|today|tomorrow|yesterday|january|february|march|april|june|july|august|september|october|november|december");
    static final Pattern NUMBER=Pattern.compile("\\d+(?:[.,:/-]\\d+)*");
    static final Pattern TITLE=pattern("backend integration|payment gateway|prototype|release|testing|design|deployment|migration|launch|budget|project|pilot|report|payment|deadline|presentation|delivery|review|schedule|storage|marketing|meeting|proposal|integration|sales|contract|training|recruitment|quality|production|security|licences|licenses|API");
    static {
        for(String entry:new String[]{"टेस्टिंग testing","कंप्लीट complete","कम्प्लीट complete","प्रोजेक्ट project","रिलीज release","रिलीज़ release",
            "बैकएंड backend","इंटीग्रेशन integration","एपीआई API","सर्वर server","डिप्लॉयमेंट deployment","प्रोटोटाइप prototype",
            "क्लाउड cloud","अप्रूवल approval","रोलआउट rollout","पेमेंट payment","गेटवे gateway","माइग्रेशन migration","फाइल file","फ़ाइल file","डॉक्यूमेंट document","फोल्डर folder","अपलोड upload",
            "गूगल Google","डॉक्स Docs","शीट्स Sheets","स्लाइड्स slides","मेन्यू menu","वर्चुअल virtual","मशीन machine","उबंटू Ubuntu",
            "बटन button","क्लिक click","सॉफ्टवेयर software","फ्राइडे Friday","मंडे Monday","डेटाबेस database","ऐप app","ऐप्लिकेशन application"}){
            String[] f=entry.split(" ");technical.put(f[0],f[1]);
        }
    }
    // A reversible spelling view only. Never store these substitutions in speech.
    static String terms(String speech){
        Matcher m=WORD.matcher(speech);StringBuffer out=new StringBuffer();
        while(m.find())m.appendReplacement(out,Matcher.quoteReplacement(technical.getOrDefault(m.group(),m.group())));
        return m.appendTail(out).toString();
    }
    static boolean mixed(String text){
        return EnglishNotes.mixed(text)||has(ROMAN,text)||text.matches("(?s).*[\\p{L}&&[^\\p{IsLatin}]].*");
    }
    static boolean english(String text){
        return !text.trim().isEmpty()&&!mixed(text)&&!has(POISON,text)&&text.matches("(?s).*[A-Za-z]{2}.*");
    }
    static boolean usable(Line l){
        return !l.mixed&&!(l.probability<.34f)&&!has(POISON,l.text)&&!has(FILLER,clean(l.text));
    }
    static List<String> numbers(String text){
        List<String> result=new ArrayList<>();
        Matcher digits=NUMBER.matcher(text);while(digits.find())result.add(digits.group());
        return result;
    }
    static Set<String> tokens(Pattern p,String s){
        Set<String> result=new LinkedHashSet<>();
        Matcher m=p.matcher(clean(s));while(m.find())result.add(m.group());
        return result;
    }
    static String due(String s){
        if(s.isEmpty())return MISSING;
        String value=EnglishNotes.date(s);
        return mixed(value)||value.contains("unclear")||value.equals("Check original date")?"Date unclear":value;
    }
    static boolean futureKal(Event e){
        return clean(e.due).matches("kal|कल")&&
            has(pattern("कल तक|kal tak|करूँगा|करूंगा|करूँगी|करूंगी|भेजूँगी|भेजूंगी|भेजूँगा|भेजूंगा|भेजेगा|भेजेगी|karunga|karungi|bhejega|bhejegi|bhejungi|bhejunga"),e.task)&&
            !has(NEG,e.task)&&!has(MAYBE,e.task)&&(e.state==State.OPEN||e.state==State.ASSIGNED);
    }
    static String deadline(Event e){return futureKal(e)?"Tomorrow":due(e.due);}
    static String priority(Event e){
        Matcher m=pattern("(high|medium|low) priority|priority (?:is )?(high|medium|low)|urgent|अत्यावश्यक").matcher(clean(e.task));
        if(!m.find())return "";
        String a=m.group(1)!=null?m.group(1):m.group(2);
        return a==null?"Urgent":cap(a);
    }
    static String cap(String word){return word.isEmpty()?word:Character.toUpperCase(word.charAt(0))+word.substring(1);}
    static String fallback(String source){
        if(!mixed(source)){
            if(source.matches("(?iu).*(?:\\b(?:on|for|by|the|at|and|to|a|missing|because|until|of))[, ]*$"))return REVIEW;
            return english(source)?source:REVIEW;
        }
        String s=terms(source).trim().replaceAll("[।.!]+$","").trim();
        if(!mixed(s))return english(s)?s:REVIEW;
        Matcher need=Pattern.compile("(?iu)^(?:हमें|हमे|humein|hume|हमको|हमें तो) (\\S+) (?:तक|tak) (testing|जाँच|जांच|परीक्षण|integration|deployment|migration|review|release) (?:complete|पूरी|पूरा|pura) (?:करनी है|करना है|karni hai|karna hai)$").matcher(s);
        if(need.matches()&&has(WHEN,need.group(1))){
            String job=need.group(2).replaceAll("जाँच|जांच|परीक्षण","testing");
            String day=due(need.group(1));
            if(!day.equals("Date unclear"))return "We need to complete "+job+" by "+day+".";
        }
        Matcher agreed=Pattern.compile("(?iu)^(ठीक है[, ]+|हम |हमने )?(\\S+) (?:को|ko) (release|launch|deployment|testing|review) (?:करेंगे|karenge)$").matcher(s);
        if(agreed.matches()&&has(WHEN,agreed.group(2))&&!due(agreed.group(2)).equals("Date unclear")){
            String verb=clean(agreed.group(3));
            return "We will "+(verb.matches("launch|release|review")?verb:"carry out "+verb)+" on "+due(agreed.group(2))+".";
        }
        if(!has(NEG,s)&&!has(MAYBE,s)&&!has(REPORT,s)&&!has(HEDGED,s)){
            Matcher assignment=Pattern.compile("(?iu)^([A-Za-z][a-z-]{1,30}) (?:कल|kal|tomorrow) ([A-Za-z0-9 -]{2,60}|रिपोर्ट|प्रस्ताव|दस्तावेज़) (bhejega|bhejegi|भेजेगा|भेजेगी|करेगा|करेगी|karega|karegi)$").matcher(s);
            if(assignment.matches()&&namedCommitment(s)!=null){
                String what=EnglishNotes.gloss(assignment.group(2));
                String verb=assignment.group(3).matches("(?iu)bhej.*|भेज.*")?"send":"do";
                if(english(what))return assignment.group(1)+" will "+verb+" the "+what+" tomorrow.";
            }
            Matcher meeting=Pattern.compile("(?iu)^(?:अगली |agli |next )?(?:बैठक|मीटिंग|meeting) (\\S+) (?:को |ko )?(?:है|hai)$").matcher(s);
            if(meeting.matches()&&has(WHEN,meeting.group(1))&&!due(meeting.group(1)).equals("Date unclear"))
                return (s.matches("(?iu)^(अगली|agli|next) .*")?"The next meeting":"The meeting")+" is on "+due(meeting.group(1))+".";
            Matcher question=Pattern.compile("(?iu)^(?:अगली |agli |next )?(?:बैठक|मीटिंग|meeting) (?:कब|kab) (?:है|hai)[?]?$").matcher(s);
            if(question.matches())return s.matches("(?iu)^(अगली|agli|next) .*")?"When is the next meeting?":"When is the meeting?";
            Matcher pending=Pattern.compile("(?iu)^(?:यह |ये |yeh )?(.{2,45}) (?:अभी |abhi )?(?:बाकी है|baaki hai|baki hai)$").matcher(s);
            if(pending.matches()){
                String subject=EnglishNotes.gloss(pending.group(1)).replaceFirst(" now$","");
                if(english(subject))return "The "+subject+" is still pending.";
            }
        }
        // Productive clause patterns. Unknown nouns must already be English or in the glossary.
        Matcher condition=Pattern.compile("(?iu)^(?:अगर|यदि|agar) (.{2,40}) (?:मिलता है|मिलती है|मिले|milta hai|milti hai) (?:तो|toh?) (.{2,40}) (?:करेंगे|karenge)$").matcher(s);
        if(condition.matches()&&!has(NEG,s)&&!has(REPORT,s)){
            String dep=EnglishNotes.gloss(condition.group(1)),job=EnglishNotes.gloss(condition.group(2));
            if(english(dep)&&english(job))return "If "+dep+" is received, we will proceed with the "+job+".";
        }
        Matcher idea=Pattern.compile("(?iu)^(?:शायद|shayad) (?:हम|hum) (.{2,65}) (?:बाद में|baad mein) (?:करें|kare|karen)$").matcher(s);
        if(idea.matches()&&!has(NEG,s)&&!has(REPORT,s)){
            String job=EnglishNotes.gloss(idea.group(1));
            if(english(job))return "We could consider "+job+" later.";
        }
        String value=EnglishNotes.text(s);
        return value.equals(EnglishNotes.REVIEW)||!english(value)||value.contains("@")?REVIEW:value;
    }
    // Fixed schema and lexical gates. A translation can improve wording only.
    static boolean accept(Line line,String value){
        if(!usable(line)||!mixed(line.text)||!english(value)||value.length()>300||
            !value.matches("[A-Za-z0-9 ,.!?'/():%+&$-]+")||!value.matches(".*[.?!]$"))return false;
        String src=clean(terms(line.text)),v=clean(value),g=clean(EnglishNotes.gloss(src));
        if(!numbers(g).equals(numbers(v))||value.matches("(?i).*(?:speaker ?[0-9]|assistant|translation:|UNKNOWN|not specified|\\bnull\\b).*"))return false;
        if(has(NEG,src)!=has(NEG,v)||has(CONDITION,src)!=has(CONDITION,v))return false;
        if((has(QUESTION_WORD,src)||src.contains("?")||"QUESTION".equals(infer(src)))!=v.endsWith("?"))return false;
        String kind=infer(src);
        if(has(YES,v)&&!kind.equals("DECISION")||has(DONE,v)&&!kind.equals("DONE")||has(CANCEL,v)&&!has(CANCEL,src))return false;
        if(has(pattern("maybe|perhaps|could|might|शायद|shayad"),src)&&!has(MAYBE,v))return false;
        if(has(pattern("i|my"),v)&&!has(pattern("i|main|मैं|मेरा|मेरी|मैंने|mujhe|मुझे"),src))return false;
        if(has(pattern("will|shall|commit|promise"),v)&&!has(pattern("will|shall|करेंगे|करेंगी|karenge|जाएगा|देंगे|होगा|भेजेंगे"),src)&&!kind.matches("TASK|DECISION"))return false;
        if(has(pattern("कल|kal"),src)){
            if(!has(pattern("tomorrow"),v)||!kind.matches("TASK|OPEN")||!has(pattern("तक|tak|karunga|karungi|भेजेगा|भेजेगी|भेजूँगी|भेजूंगी|भेजूंगा|भेजूँगा|करूंगा|करूँगा|करूँगी|करूंगी|bhejega|bhejegi"),src))return false;
            g+=" tomorrow";
        }
        if(!tokens(DATE,g).equals(tokens(DATE,v)))return false;
        if(has(pattern("तक|tak|by"),src)&&has(DATE,g)&&!has(pattern("by|before"),v))return false;
        if(has(pattern("हम|hum|हमें|humein"),src)&&!has(pattern("we|us|our"),v))return false;
        if(has(pattern("we|us|our"),v)&&!has(pattern("हम|हमने|हमें|हमारा|हमारी|hume|humein|hum|we|our|करेंगे|karenge"),src))return false;
        // Protect names and technical tokens. Latin source content must survive translation.
        int anchors=0;
        for(String w:tokens(WORD,src)){
            if(!w.matches("[a-z]{2,}")||mixed(w)||w.matches("hai|humne|theek|main|is|to|of|ok|by|the|for|from|on|and|in|will|we|are|it|yes|this|have|that|karni|ki|he|she|my|ho|se|par|ab|ya|na|hu|tha|us|uska|unko|ho|toh|hi|ek|tak"))continue;
            if(!has(pattern(Pattern.quote(w)),v))return false;
            anchors++;
        }
        for(String key:tokens(TITLE,g)){
            if(!v.contains(key))return false;
            anchors++;
        }
        for(String key:tokens(TITLE,v))if(!g.contains(key)&&!key.equals("testing"))return false;
        String approved=clean(fallback(line.text));
        if(approved.equals(v))return true;
        if(anchors==0)return false;
        if(has(pattern("phir|बाद में|baad mein"),src))g+=" later";
        if(has(pattern("करें|करेंगे|do|kare|karna"),src))g+=" do";
        if(has(pattern("मिलता|मिले|मिलती|मिलने"),src))g+=" received receive";
        // Reject invented named entities and ungrounded content words.
        Set<String> allowed=tokens(WORD,g+" "+(approved.equals(clean(REVIEW))?"":approved));
        for(String w:tokens(WORD,v)){
            if(allowed.contains(w)||w.matches("i|we|a|an|the|and|on|at|by|to|in|of|it|for|is|are|be|from|will|our|do|this|that|has|have|was|were|would|need|needs|must|should|can|could|might|if|then|not|may|when|what|how|there|next|please|with|as|today|tomorrow"))continue;
            if(w.equals("testing")&&has(pattern("जाँच|जांच|परीक्षण"),src))continue;
            return false;
        }
        return true;
    }
    static String wording(Line line,Map<Integer,String> translations){
        if(has(POISON,line.text))return REVIEW;
        return translations.containsKey(line.id)?translations.get(line.id):fallback(line.text);
    }
    static String wording(Memory m,Event e,Map<Integer,String> translations){
        for(int id:e.evidence)if(id>0&&id<=m.lines.size()){
            Line line=m.lines.get(id-1);
            if(line.text.equals(e.task))return wording(line,translations);
        }
        return fallback(e.task);
    }
    static String factRows(Memory m,int first,int end){
        StringBuilder rows=new StringBuilder();
        for(int i=first;i<=end;i++){
            Line line=m.lines.get(i-1);
            if(usable(line)&&infer(clean(line.text)).isEmpty())rows.append(i).append("|POINT|0|-|-|-\n");
        }
        return rows.length()==0?"NONE":rows.toString();
    }
    static String title(Memory m,Map<Integer,String> translations){
        if(m.lines.isEmpty())return "No transcript";
        Set<String> subjects=new LinkedHashSet<>();
        Map<Integer,Event> latest=new HashMap<>();
        for(Event e:m.events)latest.put(e.evidence.get(0),e);
        for(Line line:m.lines){
            if(!usable(line))continue;
            Event e=latest.get(line.id);
            if(e!=null&&!current(e)&&e.state!=State.POINT&&e.state!=State.QUESTION)continue;
            String english=wording(line,translations);
            if(english.equals(REVIEW))continue;
            for(String term:tokens(TITLE,english))if(!term.equals("meeting")){
                subjects.add(term.equals("api")?"API":cap(term));if(subjects.size()==2)break;
            }
            if(subjects.size()>=2)break;
        }
        return subjects.isEmpty()?"Meeting · "+m.date:String.join(" & ",subjects);
    }
    // Only pair an adjacent, explicit answer with its question on a shared subject.
    static Line reply(Memory m,Event question){
        if(question==null||question.state!=State.QUESTION||question.evidence.isEmpty())return null;
        int id=question.evidence.get(0);
        if(id<1||id>=m.lines.size())return null;
        Line ask=m.lines.get(id-1),next=m.lines.get(id);
        Event response=m.byLine(id+1);
        if(!usable(next)||next.start-ask.end>15000||next.text.contains("?")||has(MAYBE,next.text)||
           has(NEG,next.text)||has(HEDGED,next.text)||has(REPORT,next.text)||
           response!=null&&response.state!=State.POINT&&!response.active())return null;
        Set<String> common=RecallQuery.terms(ask.text);
        common.retainAll(RecallQuery.terms(next.text));
        if(common.stream().noneMatch(k->has(TITLE,k)||k.equals("test")))return null;
        if(has(pattern("when|kab|कब|date|तारीख"),ask.text)){
            if(groundedWhen(next.text,"").isEmpty()||!has(pattern("is|on|at|by|को|है|tak|तक|hai|scheduled"),next.text))return null;
        }else if(has(pattern("who|कौन|kaun"),ask.text)){
            if(response==null||response.state!=State.ASSIGNED)return null;
        }else return null;
        return next;
    }
    static String category(Line l,Event e){
        if(has(CONDITION,l.text))return "Conditional";
        if(e!=null)switch(e.state){
            case ASSIGNED:return "Commitment";
            case OPEN:return "Action";
            case CONFIRMED:return "Decision";
            case PROPOSED:case REVISION_PROPOSED:return "Proposal";
            case QUESTION:return "Question";
            case UNCERTAIN:return "Needs review";
            case SUPERSEDED:return "Superseded";
            case REJECTED:case CANCELLED:case COMPLETED:return cap(clean(e.state.name()));
            default:break;
        }
        return has(RISK,l.text)?"Risk or blocker":"Discussion";
    }
    static String narrative(Memory m,Event e,Map<Integer,String> translations){
        String value=wording(m,e,translations);
        if(value.equals(REVIEW))return value;
        if(e.state==State.OPEN&&e.ownerId==0&&value.matches("(?iu)^I(?:['’]ll| will| shall) .+"))
            return cap(value.replaceFirst("(?iu)^I(?:['’]ll| will| shall) ",""));
        if(e.state==State.ASSIGNED&&e.ownerId>0){
            Matcher self=Pattern.compile("(?iu)^I(?:['’]ll| will| shall) (.+)$").matcher(value);
            if(self.matches())return m.owner(e)+" will "+self.group(1);
        }
        if(e.state==State.OPEN)return cap(value.replaceFirst("(?iu)^(?:we need to|someone needs to) ",""));
        if(e.state==State.CONFIRMED&&value.startsWith("We will "))return "The team agreed to "+value.substring(8);
        return value;
    }
    static String overview(Memory m,Map<Integer,String> translations,List<Integer> sources){
        Set<String> lines=new LinkedHashSet<>();
        for(Event e:m.events){
            if(!sources.containsAll(e.evidence)||(!current(e)&&e.state!=State.POINT&&e.state!=State.QUESTION))continue;
            String value=narrative(m,e,translations);
            if(value.equals(REVIEW))continue;
            Line first=m.lines.get(e.evidence.get(0)-1);
            lines.add(category(first,e)+"  ·  "+value);
            if(lines.size()==3)break;
        }
        return String.join("\n\n",lines);
    }
}
