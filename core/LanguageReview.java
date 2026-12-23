package in.brecall;

import java.util.*;
import java.util.regex.*;
import static in.brecall.Memory.*;

/** Choose between two ASR readings of the same interval. Never translate or generate words. */
final class LanguageReview {
    private LanguageReview(){}
    private static final Pattern HINDI=pattern("मैं|मुझे|मेरी|मेरा|हम|हमने|हमें|हमारा|आप|तुम|उसे|उनका|उसके|मेरे|आपको|आपका|हमारे|आपने|ये|यह|वो|वह|जो|भी|अभी|अगर|तो|शायद|लेकिन|और|क्योंकि|नहीं|नही|ना|मत|सिर्फ|बिना|क्या|कब|कैसे|क्यों|कहाँ|कल|आज|परसों|पहले|बाद|तब|जब|तक|लिए|वाला|वाली|चाहिए|कृपया|है|हैं|था|थे|थी|हूँ|हो|हुआ|हुई|होगा|होगी|होंगे|कर|करना|करें|करेंगे|करूंगा|करनी|करने|करते|करता|करती|किया|करेगा|करेगी|करो|सकते|रहा|रही|रहे|में|में से|के|को|का|से|ने|पर|साथ|गया|गए|गई|चाहते|देना|भेजना|चाहता|बजे");
    private static final Pattern ENGLISH_WORD=Pattern.compile("[a-zA-Z]+(?:['’][a-zA-Z]+)?");
    private static final Pattern OTHER=Pattern.compile("[\\p{L}&&[^\\p{IsLatin}]]");
    // Some English function words sound just like Hindi tokens (e.g. 'is', 'key').
    // Require independent agreement on the sounds as well as language and script.
    static boolean suspect(String raw){
        if(raw.length()>512||!Original.DEV.matcher(raw).find()||Original.LAT.matcher(raw).find()
            ||has(HINDI,raw)||has(POISON,raw))return false;
        Matcher tokens=Minutes.WORD.matcher(raw);
        return tokens.find()&&tokens.find();
    }
    private static List<String> numbers(String s){
        ArrayList<String> values=new ArrayList<>();
        Matcher m=Minutes.NUMBER.matcher(s);
        while(m.find())values.add(m.group());
        return values;
    }
    private static boolean related(String raw,String words,double minimum){
        if(words.length()>512||OTHER.matcher(words).find()||has(Minutes.ROMAN,words)||has(POISON,words))return false;
        Matcher tokens=ENGLISH_WORD.matcher(words);
        if(!tokens.find()||!tokens.find())return false;
        List<String> source=numbers(raw);
        if(!source.isEmpty()&&!source.equals(numbers(words)))return false;
        String a=phones(raw),b=phones(words);
        int n=a.length(),m=b.length();
        if(Math.min(n,m)<5||Math.min(n,m)<minimum*Math.max(n,m))return false;
        int[] cost=new int[m+1];
        for(int j=0;j<=m;j++)cost[j]=j;
        for(int i=1;i<=n;i++){
            int diagonal=cost[0];cost[0]=i;
            for(int j=1;j<=m;j++){
                int up=cost[j];
                int replace=diagonal+(a.charAt(i-1)==b.charAt(j-1)?0:1);
                cost[j]=Math.min(replace,1+Math.min(cost[j-1],up));
                diagonal=up;
            }
        }
        return cost[m]<=(1-minimum)*Math.max(n,m);
    }
    // A rough consonant comparison can veto unrelated English output. It never
    // supplies display text. Vowels and doubled consonants vary by accent.
    private static String phones(String s){
        s=s.toLowerCase(Locale.ROOT).replace("ph","f").replace("th","d")
            .replaceAll("c(?=[eiy])","s").replace("x","ks").replace("ng","n");
        StringBuilder out=new StringBuilder();
        for(int i=0;i<s.length();i++){
            char c=s.charAt(i),v;
            switch(c){
                case 'क':case 'ख':case 'क़':case 'ख़':case 'k':case 'q':case 'c':v='k';break;
                case 'ग':case 'घ':case 'ग़':case 'g':v='g';break;
                case 'च':case 'छ':case 'ज':case 'झ':case 'j':v='j';break;
                case 'ट':case 'ठ':case 'त':case 'थ':case 't':v='t';break;
                case 'ड':case 'ढ':case 'द':case 'ध':case 'd':v='d';break;
                case 'न':case 'ण':case 'ं':case 'ङ':case 'n':v='n';break;
                case 'प':case 'p':v='p';break;
                case 'फ':case 'फ़':case 'f':v='f';break;
                case 'ब':case 'भ':case 'b':v='b';break;
                case 'म':case 'm':v='m';break;
                case 'र':case 'ड़':case 'r':v='r';break;
                case 'ल':case 'l':v='l';break;
                case 'व':case 'v':case 'w':v='v';break;
                case 'श':case 'ष':case 'स':case 'ज़':case 's':case 'z':v='s';break;
                default:continue;
            }
            if(out.length()==0||out.charAt(out.length()-1)!=v)out.append(v);
        }
        return out.toString();
    }
    // Boundary checks can complete a clipped token, or restore a single
    // dropped word between two otherwise identical readings. Never splice
    // together unrelated transcripts or cross a speaker boundary.
    static boolean completes(String first,String retry){
        if(!retry.startsWith(first)||!first.contains(" ")||retry.length()<=first.length()||
            retry.length()-first.length()>8||has(POISON,retry))return false;
        return retry.substring(first.length()).matches("[\\p{L}\\p{M}]+");
    }
    static String onset(String prior,String current,String combined){
        if(prior.isEmpty()||current.isEmpty()||!combined.startsWith(prior+" ")||
            !combined.endsWith(" "+current)||has(POISON,combined))return null;
        int start=prior.length()+1,end=combined.length()-current.length()-1;
        if(end<=start||end-start>16||!combined.substring(start,end).matches("[\\p{L}\\p{M}]+"))return null;
        return combined.substring(start);
    }
    static boolean confirms(String extended,String check,int lang,float p,float silence){
        if(extended==null||lang!=17||!(p>=.66f&&p<=1f&&silence>=0&&silence<.35f)||has(POISON,check))return false;
        Matcher a=Minutes.WORD.matcher(extended),b=Minutes.WORD.matcher(check);
        for(int i=0;i<3;i++)if(!a.find()||!b.find()||!a.group().equals(b.group()))return false;
        return true;
    }
    static boolean live(String raw,String retry){
        return suspect(raw)&&related(raw,retry,.78);
    }
    static boolean restore(String raw,String words,int language,float confidence,float silence){
        // Native Whisper auto detection reports id 0 for English. The streaming
        // model and the optional Roman Hindi pass cannot satisfy this condition.
        return language==0&&confidence>=.67f&&confidence<=1&&silence<.38f&&silence>=0
            &&suspect(raw)&&related(raw,words,.58);
    }
}
