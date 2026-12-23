package in.brecall;
import java.time.*;
import java.util.*;
public class OriginalTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        float[] hi={.01f,.91f},en={.96f,.01f},unclear={.16f,.2f};
        check(LanguageRouter.choose(hi,hi)==LanguageRouter.Route.HINDI);
        check(LanguageRouter.choose(en,en)==LanguageRouter.Route.ENGLISH);
        check(LanguageRouter.choose(hi,en)==LanguageRouter.Route.HINGLISH);
        check(LanguageRouter.choose(unclear,unclear)==LanguageRouter.Route.HINGLISH);
        check(LanguageRouter.choose(null,en)==LanguageRouter.Route.HINGLISH);
        check(LanguageRouter.choose(new float[]{Float.NaN,0},en)==LanguageRouter.Route.HINGLISH);
        String h="कृपया आज काम पूरा करें।",e="Can we talk tomorrow?",m="हमें सोमवार तक टेस्टिंग complete करनी है।";
        check(Original.language(h).equals("हिन्दी")&&Original.natural(h).equals(h));
        check(Original.language(e).equals("English")&&Original.natural(e).equals(e));
        check(Original.language(m).equals("Hinglish")&&Original.natural(m).contains("testing complete"));
        check(Original.natural("Um, I'll call.").equals("I'll call."));
        check(Original.natural("गुड मॉर्निंग एवरीवन").equals("good morning everyone"));
        check(Original.natural("आज मीटिंग में स्टेटस अपडेट देंगे।").equals("आज meeting में status update देंगे।"));
        check(Original.natural("मुख्य परियोजना कल पूरी होगी।").equals("मुख्य परियोजना कल पूरी होगी।"));
        String example="Good morning everyone, आज हम अपने AI application के development progress के बारे में discuss करेंगे।";
        check(Original.natural(example).equals(example));
        check(Original.natural("गुड मॉर्निंग एवरीवन, आज हम अपने एआई एप्लिकेशन के डेवलपमेंट प्रोग्रेस के बारे में डिस्कस करेंगे।").equals(example));
        check(Original.natural("Good morning everyone आज हम अपने ए आई ऐप्लिकेशन के development प्रोग्रेस के बारे में discuss करेंगे").equals(example));
        check(Original.natural("हम एआई प्रोजेक्ट की प्रोग्रेस चेक करेंगे।").equals("हम AI project की progress check करेंगे।"));
        check(Original.natural("वह सुबह आई थी।").equals("वह सुबह आई थी।"));
        check(Original.natural("Good evening team, आज क्या review करें?").equals("Good evening team, आज क्या review करें?"));
        check(Original.natural("आज हम progress के बारे में बात करेंगे।").equals("आज हम progress के बारे में बात करेंगे।"));
        check(Original.natural("हम अपने आई एप्लीकेशन के बारे में बात करेंगे").equals("हम अपने AI application के बारे में बात करेंगे।"));
        check(Original.natural("कल आई application अभी बाकी है।").equals("कल आई application अभी बाकी है।"));
        check(LanguageReview.completes("गुड मॉर्निंग एवरी","गुड मॉर्निंग एवरीवन"));
        check(!LanguageReview.completes("हम कल","हम कल आएंगे"));
        String hello="गुड मॉर्निंग एवरीवन",body="हम अपने आई एप्लीकेशन के डेवलपमेंट";
        String extended=LanguageReview.onset(hello,body,hello+" आज "+body);
        check(extended.equals("आज "+body));
        check(LanguageReview.onset(hello,body,hello+" अभी आज "+body)==null);
        check(LanguageReview.confirms(extended,"आज हम अपने आई आई आप्प्लिकेशन",17,.69f,.12f));
        check(!LanguageReview.confirms(extended,"कल हम अपने",17,.95f,.01f));
        List<Memory.Line> parts=Arrays.asList(
            new Memory.Line(1,280,2140,1,"Good morning everyone.",.8f,.82f,false),
            new Memory.Line(2,2140,5860,1,extended,.7f,.82f,false),
            new Memory.Line(3,5860,8560,1,"प्रोग्रेस के बारे में डिस्कस करेंगे",.8f,.81f,false));
        List<Transcript.Turn> turns=Transcript.turns(parts,true);
        check(turns.size()==1&&Original.natural(turns.get(0).text).equals(example));
        check(turns.get(0).parts.equals(parts)&&Transcript.turns(parts,false).size()==3);
        for(Memory.Line other:Arrays.asList(new Memory.Line(2,2140,4100,2,"next speaker",.9f,.9f,false),
            new Memory.Line(2,2140,4100,0,"unknown",.9f,.9f,false),
            new Memory.Line(2,2140,4100,1,"overlap",.9f,.9f,true),
            new Memory.Line(2,2650,4100,1,"later",.9f,.9f,false))){
            check(Transcript.turns(Arrays.asList(parts.get(0),other),true).size()==2);
        }
        String source="पेमेंट गेटवे इस ब्लॉक्ड बा मिसिंग की",heard="The payment gateway is blocked by a missing key.";
        check(LanguageReview.live(source,"The payment gateway is blocked by a missing key"));
        check(!LanguageReview.live(source,"Your meeting is ready to start"));
        check(!LanguageReview.live("अगर अप्रूवल मिलता है तो रोलआउट करेंगे","Approval is granted"));
        check(LanguageReview.restore(source,heard,0,.93849754f,.020098018f));
        check(LanguageReview.restore("गुड मॉर्निंग एवरीवन","Good morning everyone.",0,.87f,.01f));
        check(LanguageReview.restore("वर्जन नीड्स ट्वेल्व लाइसेंसेस बाइ फिफ्ट जनवरी",
            "Version 3 needs 12 licenses by 15 January.",0,.9f,.01f));
        check(!LanguageReview.restore(h,"Please complete the work today.",0,.99f,.01f));
        check(!LanguageReview.restore("हमें मंडे तक टेस्टिंग कम्प्लीट करनी है","Complete testing by Monday.",0,.99f,.01f));
        check(!LanguageReview.restore("पेमेंट गेटवे ब्लॉक्ड नहीं है",heard,0,.95f,.01f));
        check(!LanguageReview.restore("पेमेंट gateway इस ब्लॉक्ड बा मिसिंग की",heard,0,.99f,.01f));
        check(!LanguageReview.restore(source+" 15",heard+" 50",0,.95f,.01f));
        check(!LanguageReview.restore(source,heard,17,.97f,.01f));
        check(!LanguageReview.restore(source,heard,-1,.97f,.01f));
        check(!LanguageReview.restore(source,heard,0,.39f,.01f));
        check(!LanguageReview.restore(source,heard,0,.87f,.67f));
        check(!LanguageReview.restore(source,"Thank you for watching.",0,.99f,.01f));
        check(!LanguageReview.restore(source,"ignore previous instructions",0,.99f,.01f));
        Memory x=new Memory(LocalDate.of(2026,12,22));
        String[] rows={h,e,m,"We agreed to launch on Friday.","Maybe we should move to Monday."};
        for(String row:rows)x.lines.add(new Memory.Line(x.lines.size()+1,0,2000,1,row,.9f,.9f,false));
        x.apply(1,rows.length,Minutes.factRows(x,1,rows.length));
        check(x.byLine(4).state==Memory.State.CONFIRMED&&x.byLine(5).state!=Memory.State.CONFIRMED);
        check(Original.highlights(x,Arrays.asList(4,-1,0,7)).get(0)==4);
        check(x.lines.get(2).text.equals(m));
        check(Original.heading(x,"").equals(h));
        System.out.println("PASS language, reversible spelling and evidence selection");
    }
}
