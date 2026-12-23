package in.brecall;

import java.util.*;
import java.util.regex.*;
import static in.brecall.Memory.*;

/**
 * A read-only English view of common meeting phrases. No generated text may
 * feed classification, owners, dates, source selection or journal replay.
 * Unsupported clauses stay available through their verbatim source links.
 */
final class EnglishNotes {
    static final String REVIEW="English wording unavailable. Review the source.";
    private static final Pattern DEV=Pattern.compile("[\\u0900-\\u097f]");
    private static final Pattern ROMAN=pattern("karne|karna|karein|karu|karun|karo|karke|bhejne|mujhe|sabko|hamein|hoga|hogi|honge|gaya|gayi|gaye|hua|hui|huye|hoon|rahega|rahegi|sakta|sakti|sakte|faisla|abhi|koi|kisi|chahiye|pahle|pehle|wala|wali|abhi|kal tak|ke liye|ki taraf|ke saath|kar diya|kar do|ho raha|kya|kaun|kab|kahan|kyun|kitna|kitne|kisne|hume|hamara|batao|bhejna|karega|karegi|aaj|humne|hain|hai|hoga|hogi|karenge|karunga|karungi|bhejunga|bhejungi|bhejenge|karna|chahiye|nahi|nahin|shayad|rupaye|rupees? tak|sirf|tay hai|(?:main|hum|maine) .{0,80}(?:tak|dunga|dungi|kiya)|agar .{1,120} (?:to|toh)");
    private static final Pattern WORD=Pattern.compile("[\\p{L}\\p{M}]+");
    private static final Map<String,String> calendar=new HashMap<>(),words=new HashMap<>();
    private static void put(Map<String,String> map,String value,String keys){
        for(String key:keys.split(" "))map.put(key,value);
    }
    private static void word(String value,String keys){put(words,value,keys);}
    static {
        String[] days={"Monday","Tuesday","Wednesday","Thursday","Friday","Saturday","Sunday"};
        String[] week={"सोमवार somvar somvaar मंडे","मंगलवार ट्यूजडे mangalvar mangalvaar","बुधवार वेडनसडे budhvar budhvaar",
            "गुरुवार थर्सडे बृहस्पतिवार guruvaar guruvar","शुक्रवार फ्राइडे shukravar shukravaar","शनिवार सैटरडे shanivar","रविवार संडे ravivar"};
        for(int i=0;i<days.length;i++)put(calendar,days[i],week[i]);
        String[] months={"जनवरी","फ़रवरी फरवरी","मार्च","अप्रैल","मई","जून","जुलाई","अगस्त","सितंबर सितम्बर","अक्टूबर","नवंबर नवम्बर","दिसंबर दिसम्बर"};
        for(int i=0;i<months.length;i++)put(calendar,java.time.Month.of(i+1).getDisplayName(java.time.format.TextStyle.FULL,Locale.ENGLISH),months[i]);
        put(calendar,"today","आज aaj");put(calendar,"day unclear","कल kal");
        words.putAll(calendar);
        word("I","मैं मैंने maine");word("we","हम हमने hum humne");word("our","हमारा हमारी हमारे hamara hamari");
        word("us","हमें हमे hame hume");word("all","सभी सब saare sabhi");word("only","केवल सिर्फ सिर्फ़ sirf");
        word("and","और aur");word("or","या");word("but","लेकिन lekin");word("if","अगर यदि agar");
        word("then","तो फिर toh");word("maybe","शायद shayad");word("not","नहीं नही न nahin nahi");
        word("now","अब अभी abhi");word("next","अगले अगली अगला agle");word("first","पहले pehle");
        word("good","अच्छे अच्छा अच्छी");word("new","नई नया नए");word("old","पुरानी पुराने पुराना");
        word("is","है hai");word("are","हैं hain");word("was","था थी");word("were","थे");
        word("by","तक tak");word("on","पर पे par");word("at","को ko");word("in","में mein");
        word("from","से se");word("of","का के की ka ki ke");word("for","लिए liye");
        word("week","हफ्ते हफ्ता सप्ताह हफ़्ते hafte");word("day","दिन din");word("month","महीने महीना");
        word("morning","सुबह");word("evening","शाम");word("time","समय टाइम");word("hours","घंटे");
        word("testing","टेस्टिंग");word("test","टेस्ट");word("release","रिलीज़ रिलीज");
        word("backend","बैकएंड");word("integration","इंटीग्रेशन");word("prototype","प्रोटोटाइप");
        word("presentation","प्रेजेंटेशन प्रेज़ेंटेशन");word("deployment","डिप्लॉयमेंट");
        word("meeting","बैठक मीटिंग");word("launch","लॉन्च लांच");word("pilot","पायलट");word("project","परियोजना प्रोजेक्ट");
        word("plan","योजना प्लान");word("strategy","रणनीति स्ट्रेटेजी");word("campaign","अभियान कैंपेन कैम्पेन");
        word("marketing","मार्केटिंग");word("design","डिजाइन डिज़ाइन");word("designs","डिजाइन्स डिज़ाइन्स");
        word("advertising","विज्ञापन");word("results","परिणाम नतीजे रिजल्ट");word("performance","प्रदर्शन परफॉर्मेंस");
        word("report","रिपोर्ट");word("file","फाइल फ़ाइल");word("bill","बिल");word("receipt","रसीद");
        word("expenses","खर्च ख़र्च खर्चे");word("accounts","हिसाब");word("map","नक्शा नक्शे");
        word("policy","नीति पॉलिसी");word("budget","बजट");word("allocation","आवंटन");word("price","कीमत");
        word("payment","भुगतान पेमेंट");word("delivery","डिलीवरी");word("email","ईमेल मेल");
        word("team","टीम");word("customer","ग्राहक");word("store","दुकान स्टोर");word("visit","दौरा");
        word("invitation","निमंत्रण");word("work","काम");word("inspection","निरीक्षण");word("list","सूची लिस्ट");word("checklist","चेकलिस्ट");
        word("update","अपडेट");word("details","जानकारी विवरण");word("document","दस्तावेज़ दस्तावेज");
        word("agreement","समझौता");word("proposal","प्रस्ताव");word("warehouse","गोदाम");word("empty","खाली");
        word("rupees","रुपये रुपए रूपये रुपया rupaye");word("thousand","हजार हज़ार hazar hazaar");word("lakh","लाख");
        word("one","एक ek");word("two","दो");word("three","तीन");word("four","चार");word("five","पांच पाँच");
        word("six","छह");word("seven","सात");word("eight","आठ");word("nine","नौ");word("ten","दस");
        word("twenty","बीस");word("thirty","तीस");word("forty","चालीस");word("fifty","पचास");
        word("sixty","साठ");word("seventy","सत्तर");word("eighty","अस्सी");word("ninety","नब्बे");
        word("confirmed","तय पक्का फाइनल कन्फर्म कंफर्म pakka tay");word("approved","मंजूर मंज़ूर स्वीकृत");
        word("cancelled","रद्द कैंसल");word("needed","चाहिए chahiye");word("prepare","तैयार taiyar taiyaar");
        word("send","भेज भेजना bhej");word("share","साझा शेयर");word("complete","पूरा पूरी खत्म कंप्लीट");
        word("review","समीक्षा रिव्यू");word("check","जाँच जांच चेक");word("change","बदल बदलना बदलाव चेंज");
        word("monitor","निगरानी मॉनिटर");word("focus","ध्यान फोकस");word("schedule","रखें");
        word("send @future","भेजूंगा भेजूंगी भेजूँगा भेजूँगी भेजेंगे भेजेंगी bhejunga bhejungi bhejenge");
        word("@future","करूँगा करूंगा करूंगी करूँगी करेंगे करेंगी दूंगा दूंगी दूँगा दूँगी देंगे लेंगे karunga karungi karenge dunga dungi");
        word("@do","कर करना kar karna");word("@past","किया kiya");word("@come","आते");
    }
    static boolean mixed(String s){return has(DEV,s)||has(ROMAN,s);}
    private static String convert(String s,Map<String,String> dictionary){
        StringBuilder digits=new StringBuilder();
        for(char c:s.toCharArray())digits.append(c>='०'&&c<='९'?(char)('0'+c-'०'):c);
        Matcher m=WORD.matcher(digits);
        StringBuffer out=new StringBuffer();
        while(m.find()){
            String word=m.group();
            m.appendReplacement(out,Matcher.quoteReplacement(dictionary.getOrDefault(clean(word),word)));
        }
        return m.appendTail(out).toString();
    }
    static String gloss(String source){return convert(source,words);}
    static String date(String due){
        String value=convert(due,calendar);
        return has(DEV,value)?"Check original date":value;
    }
    private static final Pattern AMOUNT=Pattern.compile("(?i)\\b(one|two|three|four|five|six|seven|eight|nine|ten|twenty|thirty|forty|fifty|sixty|seventy|eighty|ninety|[0-9]{1,6}) (thousand|lakh) rupees\\b");
    private static final List<String> NUMBERS=Arrays.asList("","one","two","three","four","five",
        "six","seven","eight","nine","ten","twenty","thirty","forty","fifty","sixty","seventy","eighty","ninety");
    private static String money(String s){
        Matcher m=AMOUNT.matcher(s);
        if(!m.find())return s;
        // A compound amount or decimal cannot be interpreted from its last token.
        String before=s.substring(0,m.start()).trim();
        if(before.matches(".*[0-9.,]$")||NUMBERS.contains(clean(before.substring(before.lastIndexOf(' ')+1))))return s;
        int n=NUMBERS.indexOf(clean(m.group(1)));
        long multiplier=n<0?Integer.parseInt(m.group(1)):n>10?(n-9)*10:n;
        long amount=multiplier*(m.group(2).equalsIgnoreCase("lakh")?100000L:1000L);
        return m.replaceFirst(Matcher.quoteReplacement(String.format(Locale.ENGLISH,"₹%,d",amount)));
    }
    private static final Pattern DAY=Pattern.compile("(?i)\\b(?:today|day unclear|(?:next )?(?:Monday|Tuesday|Wednesday|Thursday|Friday|Saturday|Sunday)|[0-9]{1,2} (?:January|February|March|April|May|June|July|August|September|October|November|December)(?: [0-9]{4})?)(?: by| at)?\\b");
    private static final Pattern ACTION=Pattern.compile("(?i)\\b(prepare|send|share|complete|review|check|change|monitor|focus|launch|schedule|update|deliver|call|submit|email|finish|verify|finalize|publish|discuss|arrange|book|approve|pay|print|contact|upload|create|design)\\s*$");
    static String text(String source){
        if(!mixed(source))return source;
        if(source.length()>520||has(POISON,source)||source.contains("@"))return REVIEW;
        // Do not turn a question, a condition or an ambiguous time into a promise.
        String q=source.trim().replaceAll("[?।.]+$","").trim();
        Matcher question=Pattern.compile("(?iu)^(?:क्या |kya )?(.{1,80}) (?:कब|kab) (?:है|hai)$").matcher(q);
        if(question.matches()){
            String subject=convert(question.group(1),words);
            if(subject.matches("(?i)(?:meeting|launch|delivery|inspection|visit|payment|review|pilot|project launch|team meeting)"))
                return "When is the "+subject+"?";
        }
        if(source.contains("?")||q.matches("(?iu)^(?:क्या|कौन|कब|कहाँ|kya|kaun|kab|kahan) .*"))return REVIEW;
        String s=source.trim().replaceAll("[।.!]+$","")
            .replaceFirst("(?iu)^(?:okay|ok|ठीक है),?\\s+(?:तो )?","")
            .replaceAll("(?iu)^(?:उसके बाद|uske baad)\\s+","Then ")
            .replaceAll("(?iu)^main\\s+","I ");
        String context="";
        Matcher reason=Pattern.compile("^(?:लेकिन )?(.{1,60}) को देखते हुए (.+)$").matcher(s);
        if(reason.matches()){
            String factor=convert(reason.group(1),words);
            if(!factor.matches("[a-zA-Z ]{1,60}")||has(NEG,factor))return REVIEW;
            context="Given the "+factor+", ";
            s=reason.group(2);
        }
        s=s.replaceFirst("(?iu)^(?:मैंने|हमने) (?:decide किया|तय किया|फैसला लिया) है कि ","Decided ");
        s=convert(s,words).replaceAll("\\s+"," ").trim();
        s=money(s).replaceFirst(" @past is$"," @past");
        if(has(DEV,s)||s.isEmpty())return REVIEW;
        if(s.contains(" thousand rupees")||s.contains(" lakh rupees"))return REVIEW;
        boolean future=s.contains("@future");
        // Hindi 'kal' is ambiguous without tense. Never resolve a calendar date in the journal.
        String when="";
        Matcher day=DAY.matcher(s);
        if(day.find()){
            String raw=day.group();
            if(day.find())return REVIEW;
            String name=raw.replaceFirst(" (by|at)$","");
            if(future&&name.equals("day unclear"))name="tomorrow";
            when=(raw.endsWith(" by")?" by ":name.matches("today|tomorrow|day unclear")?" ":" on ")+name;
            s=s.replace(raw," ").replaceAll("\\s+"," ").trim();
        }
        String prefix="";
        if(s.startsWith("Then ")){prefix="Then ";s=s.substring(5);}
        if(s.startsWith("Decided ")){
            if(!s.startsWith("Decided we "))return REVIEW;
            prefix="Decided to ";s=s.substring(11);
        }
        if(s.startsWith("maybe ")){prefix+="Maybe ";s=s.substring(6);}
        if(s.startsWith("if ")){
            String[] parts=s.substring(3).split(",? then ",2);
            if(parts.length!=2||!future)return REVIEW;
            String condition=parts[0].replaceAll(" good not @come are$"," are not good");
            prefix+="If "+condition+", ";
            s=parts[1];
        }
        Matcher duration=Pattern.compile("^(first )?(\\w+ (?:week|day|month|hours)) by ").matcher(s);
        if(duration.find()){
            when+=" for "+(duration.group(1)==null?duration.group(2):
                "the first "+duration.group(2).replaceFirst("^one ",""));
            s=s.substring(duration.end());
        }
        String result;
        if(future||s.endsWith(" schedule")||s.endsWith(" @past")){
            String actor="";
            for(String who:new String[]{"I ","we "}){
                if(s.startsWith(who)){actor=who;s=s.substring(who.length());break;}
            }
            boolean past=s.endsWith(" @past");
            s=s.replaceFirst(" (?:@do )?@(?:future|past)$","").trim();
            Matcher verb=ACTION.matcher(s);
            if(!verb.find())return REVIEW;
            String action=clean(verb.group(1));
            String object=s.substring(0,verb.start()).trim().replace("expenses of accounts","expense accounts");
            boolean negated=object.endsWith(" not")||object.startsWith("not ")||object.equals("not");
            if(negated){
                if(!future||actor.isEmpty())return REVIEW;
                object=object.replaceFirst("^(?:not\\b)|(?:\\bnot)$","").trim();
            }
            if(has(NEG,object)||has(MAYBE,object)||has(POISON,object))return REVIEW;
            // A trailing postposition is not an English object. Only reorder a single unambiguous location.
            Matcher location=Pattern.compile("^(.{1,90}) (only )?([A-Z][a-zA-Z-]+) in$").matcher(object);
            if(location.matches())object=location.group(1)+(location.group(2)==null?" in ":" only in ")+location.group(3);
            if(object.matches(".* (?:in|for|of|at|by|from|or|and)$"))return REVIEW;
            if(object.contains(" of ")){
                String[] nouns=object.split(" of ",-1);
                if(nouns.length!=2||!nouns[1].matches("budget|plan|performance|strategy|report|cost|price|schedule"))return REVIEW;
                object=nouns[0]+" "+nouns[1];
            }
            if(action.equals("focus")){action="focus on";object=object.replaceFirst(" on$","");}
            if(object.matches("report|file|bill|receipt|map|list|checklist|proposal|payment|document|plan|budget|email|strategy|presentation|contract|meeting"))
                object="the "+object;
            if(past){
                if(!action.matches("review|check|complete|share|approve|launch|update"))return REVIEW;
                action+=action.endsWith("e")?"d":"ed";
            }
            result=actor+(!actor.isEmpty()&&future?(negated?"will not ":"will "):"")+action+(object.isEmpty()?"":" "+object);
        }else if(s.startsWith("us ")&&s.endsWith(" needed")){
            result="We need "+s.substring(3,s.length()-7);
        }else if(s.matches(".* (confirmed|approved|cancelled|empty|needed)( not)? (is|are)")){
            result=s.replaceFirst("( now)? (confirmed|approved|cancelled|empty|needed)( not)? (is|are)$"," $4$1$3 $2");
        }else if(s.matches(".* (₹?[0-9][0-9,]*(?: rupees)?) is")){
            result=s.replaceFirst(" (₹?[0-9][0-9,]*(?: rupees)?) is$"," is $1");
        }else return REVIEW;
        if(result.contains(" of for ")){
            // Simple beneficiary + amount + approval only. Never infer a beneficiary or currency.
            Matcher expense=Pattern.compile("^([a-zA-Z][a-zA-Z ]{0,60}) of for (₹[0-9,]+) (?:is|are) (not )?approved$").matcher(result);
            if(!expense.matches())return REVIEW;
            result=expense.group(2)+" for "+expense.group(1)+" is "+(expense.group(3)==null?"":"not ")+"approved";
        }
        if(!context.isEmpty()&&prefix.startsWith("Decided "))prefix="decided to ";
        result=(context+prefix+result+when).replaceAll("\\s+"," ").trim();
        if(result.isEmpty()||result.contains("@")||has(DEV,result)||has(ROMAN,result))return REVIEW;
        // No numeric deletion or substitution, including version strings and IDs.
        Matcher number=Pattern.compile("[0-9]+(?:[.,:/-][0-9]+)*").matcher(source);
        while(number.find()){
            if(!Pattern.compile("(?<![0-9])"+Pattern.quote(number.group())+"(?![0-9])").matcher(result).find())return REVIEW;
        }
        return (result.matches("^[a-z]+(?: .*|$)")?Character.toUpperCase(result.charAt(0))+result.substring(1):result)+".";
    }
}
