package in.brecall;

import java.util.*;
import java.util.regex.*;
import static in.brecall.Memory.*;

/** Only source phrases are shown. Ranking can change order but never the content of a quote. */
final class Original {
    static final Pattern DEV=Pattern.compile("[\\u0900-\\u097F]");
    static final Pattern LAT=Pattern.compile("[a-zA-Z]{2,}");
    static final Pattern FILL=Pattern.compile("(?iu)^(?:um+|uh+|hmm+|अं+|उम्+)[,\\s]+");
    static String cleanLine(String raw){
        String s=FILL.matcher(raw.trim()).replaceFirst("").replaceAll("\\s+"," ").replaceAll(" +([,.?!।])","$1");
        return s.isEmpty()?raw:s;
    }
    // Show common English borrowings in their conventional spelling, including in a
    // genuine Hindi sentence. Only complete tokens are eligible, never substrings.
    private static final Map<String,String> BORROWED=new HashMap<>();
    static {
        for(String pair:new String[]{
            "गुड good","मॉर्निंग morning","एवरीवन everyone","हेलो hello","हैलो hello","थैंक्स thanks",
            "मीटिंग meeting","टीम team","अपडेट update","अपडेट्स updates","स्टेटस status","रिव्यू review",
            "बजट budget","प्रेजेंटेशन presentation","प्रेज़ेंटेशन presentation","डिस्कस discuss",
            "डिस्कशन discussion","प्लान plan","प्लानिंग planning","डेडलाइन deadline","डेमो demo","पायलट pilot",
            "एप्लीकेशन application","एप्लिकेशन application","ऑफलाइन offline","ऑफ़लाइन offline","ऑनलाइन online",
            "यूज़र user","यूजर user","इंटरफेस interface","इंटरफ़ेस interface","डिजाइन design","डिज़ाइन design",
            "एआई AI","एआइ AI","प्रोग्रेस progress","प्रोग्रैस progress","प्रॉग्रेस progress","प्रोगरेस progress",
            "एप्लिकेशन्स applications","अप्लिकेशन application","ऐप्लीकेशन application","ऐपलिकेशन application",
            "डेवलपमेन्ट development","डेवेलपमेन्ट development","डेवलपमेंट्स developments",
            "एवरीबडी everybody","इवनिंग evening","आफ्टरनून afternoon","प्लीज please","प्लीज़ please",
            "एजेंडा agenda","स्ट्रैटेजी strategy","फंक्शन function","डेटा data","साइंस science",
            "ट्रेनिंग training","इंजीनियरिंग engineering","एंड्रॉयड Android","एंड्रॉइड Android","कोड code",
            "परफॉर्मेंस performance","परफॉरमेंस performance","प्रोडक्ट product","डिलीवरी delivery",
            "डिप्लॉय deploy","रिव्यु review","सिक्योरिटी security","क्वालिटी quality","डिज़ाइनर designer",
            "डेवलपमेंट development","डेवेलपमेंट development","फीचर feature","फ़ीचर feature","फीचर्स features",
            "स्पीच speech","रिकग्निशन recognition","ट्रांसक्रिप्ट transcript","ट्रांसक्रिप्शन transcription",
            "रिकॉर्डिंग recording","माइक्रोफोन microphone","ऑडियो audio","नोट्स notes","मॉडल model",
            "वर्जन version","वर्ज़न version","ब्लॉक्ड blocked","मिसिंग missing","इम्प्रूव improve",
            "एक्यूरेसी accuracy","एक्युरेसी accuracy","फीडबैक feedback","बैकअप backup","फ्रंटएंड frontend",
            "टास्क task","टारगेट target","क्लाइंट client","कस्टमर customer","मार्केटिंग marketing",
            "चेक check","ईमेल email","लैपटॉप laptop","मोबाइल mobile","लॉगिन login","फाइनल final"
        }){
            int space=pair.indexOf(' ');
            BORROWED.put(pair.substring(0,space),pair.substring(space+1));
        }
    }
    // A letter read in isolation may be a Hindi word. Expand only complete,
    // recognizable abbreviations and leave e.g. "वह आई" alone.
    private static final Pattern AI=Memory.pattern("ए[ .-]+(?:आई|आइ)|(?-i:A[. -]+I)");
    private static final Pattern API=Memory.pattern("ए[ .-]+पी[ .-]+(?:आई|आइ)");
    private static final Pattern UI=Memory.pattern("यू[ .-]+(?:आई|आइ)");
    // In Hindi, आई alone is commonly a verb. Require both a noun modifier and
    // a technical English head before treating the sound as an acronym.
    private static final Pattern AI_NOUN=Pattern.compile(
        "(?iu)(?<![\\p{L}\\p{M}])(अपने|अपनी|अपना|हमारे|हमारी|हमारा|आपके|आपकी|नए|नया|नई|इस) (?:आई|आइ) (?=(?:application|app|model|assistant|project|system|tool|feature|platform|product|agent|service|team|software)(?![\\p{L}\\p{M}]))");
    private static final Pattern GREETING=Pattern.compile(
        "(?iu)^((?:good (?:morning|afternoon|evening)|hello|hi)(?: (?:everyone|everybody|team|all|folks|friends))?)[.]?\\s+(?=[\\u0904-\\u0939])");
    private static final Pattern END=Pattern.compile("(?:^|\\s)(?:करेंगे|करेंगी|करेगा|करेगी|रहेगा|रहेगी|चाहिए|होंगे|होगी|होगा|हैं|है|था|थी|थे|हूँ)$");
    static String natural(String raw){
        String s=cleanLine(raw);
        // A spelling gloss is a display-only layer. Never alter the recognition or its evidence.
        if(!DEV.matcher(s).find())return s;
        s=API.matcher(s).replaceAll("API");
        s=AI.matcher(s).replaceAll("AI");
        s=UI.matcher(s).replaceAll("UI");
        Matcher tokens=Minutes.WORD.matcher(s);
        StringBuffer out=new StringBuffer();
        while(tokens.find()){
            String word=tokens.group();
            tokens.appendReplacement(out,Matcher.quoteReplacement(
                BORROWED.getOrDefault(word,Minutes.technical.getOrDefault(word,word))));
        }
        String display=AI_NOUN.matcher(tokens.appendTail(out)).replaceAll("$1 AI ");
        if(!LAT.matcher(display).find()||!DEV.matcher(display).find())return display;
        Matcher greeting=GREETING.matcher(display);
        if(greeting.find())display=greeting.replaceFirst("$1, ");
        if(display.matches("(?iu)^(?:good|hi|hello) .*"))
            display=Character.toUpperCase(display.charAt(0))+display.substring(1);
        if(END.matcher(display).find())display+="।";
        return display;
    }
    static String language(String raw){
        String s=natural(raw);
        if(DEV.matcher(s).find())return LAT.matcher(s).find()?"Hinglish":"हिन्दी";
        if(!LAT.matcher(s).find())return "Unclear";
        return Minutes.ROMAN.matcher(s).find()?"Hinglish":"English";
    }
    static boolean current(Event e){
        return e!=null && e.state!=State.SUPERSEDED && e.state!=State.CANCELLED && e.state!=State.REJECTED;
    }
    static List<Integer> highlights(Memory m,List<Integer> selected){
        Set<Integer> ids=new LinkedHashSet<>();
        for(int id:selected)if(id>0&&id<=m.lines.size()&&current(m.byLine(id)))ids.add(id);
        for(State s:new State[]{State.CONFIRMED,State.ASSIGNED,State.OPEN,State.POINT,State.QUESTION}){
            for(Event e:m.events)if(e.state==s&&!e.evidence.isEmpty()&&ids.size()<5){
                int id=e.evidence.get(0);
                if(id>0&&id<=m.lines.size()&&!Memory.has(Memory.POISON,m.lines.get(id-1).text))ids.add(id);
            }
        }
        if(ids.isEmpty())for(Line l:m.lines){
            if(m.byLine(l.id)==null&&!Memory.has(Memory.POISON,l.text)&&!l.mixed)ids.add(l.id);
            if(ids.size()==3)break;
        }
        return new ArrayList<>(ids);
    }
    static String heading(Memory m,String custom){
        if(!custom.trim().isEmpty())return custom.trim();
        for(Line l:m.lines)if(!l.text.trim().isEmpty())return Memory.clip(natural(l.text),64);
        return "Voice note";
    }
}
