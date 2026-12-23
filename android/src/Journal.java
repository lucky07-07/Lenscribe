package in.brecall;
import android.content.Context;
import android.os.SystemClock;
import java.io.*;
import java.time.LocalDate;
import java.util.*;
import static java.nio.charset.StandardCharsets.UTF_8;
import static in.brecall.Memory.*;
import org.json.*;

/** Replayable, app-private event log. Optional WAV lives beside the journal. Embeddings are never serialized. */
final class Journal {
    final File file;
    final long created;
    long recorded;
    Memory m;
    // Append-only recognition rows remain independent from edits and generated English.
    final Map<Integer,Line> originals=new HashMap<>();
    final Map<Integer,String> translations=new HashMap<>();
    final Map<Long,String> secondPass=new HashMap<>(), romanPass=new HashMap<>();
    void alternate(long start,boolean roman,String words){
        (roman?romanPass:secondPass).put(start,words);
        write("candidate4",start,roman,words);
    }
    boolean favourite;
    // This is a reversible display projection. Raw labels and every
    // underlying segment remain available, including after a restart.
    boolean singleView;
    void setSingleView(boolean enabled){
        write("oneVoice51",enabled);
        if(saved)singleView=enabled;
    }
    String speakerLabel(int id){
        return singleView?"Speaker 1":m.speaker(id);
    }
    List<Line> displayed(List<Line> source){
        if(!singleView)return source;
        List<Line> result=new ArrayList<>(source.size());
        for(Line l:source)result.add(new Line(l.id,l.start,l.end,1,l.text,l.probability,Float.NaN,false));
        return result;
    }
    // Exact final recognizer windows before sentence splitting, available in the original transcript.
    final List<Line> recognized=new ArrayList<>();
    void recognition(long start,long end,int speaker,String words,boolean mixed){
        recognized.add(new Line(recognized.size()+1,start,end,speaker,words,Float.NaN,Float.NaN,mixed));
        write("window3",start,end,speaker,words,mixed);
    }
    List<Line> originalSpeech(){
        if(!recognized.isEmpty())return recognized;
        List<Line> raw=new ArrayList<>();
        for(Line l:m.lines)raw.add(raw(l));
        return raw;
    }
    boolean reviewNeeded(){
        if(!saved||!error.isEmpty()||failures>0||filtered>0||m.lines.isEmpty()||summary.isEmpty())return true;
        for(Line l:m.lines)if(l.mixed||Minutes.usable(l)&&english(l).equals(Minutes.REVIEW))return true;
        return false;
    }
    Line raw(Line l){return originals.getOrDefault(l.id,l);}
    private String cachedTitle;
    private final Map<Integer,String> rendered=new HashMap<>();
    String english(Line l){
        String result=rendered.get(l.id);
        if(result==null){result=Minutes.wording(l,translations);rendered.put(l.id,result);}
        return result;
    }
    void prepare(){
        for(Line l:m.lines)english(l);
        cachedTitle=Minutes.title(m,rendered);
    }
    String wording(Event e){return Minutes.narrative(m,e,cachedTitle==null?translations:rendered);}
    String executive(){return Minutes.overview(m,translations,sources);}
    void star(){favourite=!favourite;write("star",favourite);}
    void translate(int id,String text){
        if(id<1||id>m.lines.size()||!Minutes.accept(m.lines.get(id-1),text))return;
        translations.put(id,text);rendered.remove(id);cachedTitle=null;write("english3",id,text);
    }
    void refineVoice(Line l,int id){
        write("speaker4",l.id,id);
        if(saved)overlay(l,l.text,id);
    }
    // Only a whole unedited recognition window may be revised before note extraction.
    // Never realign a model's full utterance onto one sentence of a split window.
    boolean refineLanguage(Line window,Line row,String words,float probability){
        if(processed!=0||row==null||row.mixed||window.mixed||row.start!=window.start||row.end!=window.end||
            row.id<1||row.id>m.lines.size()||m.lines.get(row.id-1)!=row||!row.text.equals(window.text)||
            (row.id>1&&m.lines.get(row.id-2).start==row.start)||
            (row.id<m.lines.size()&&m.lines.get(row.id).start==row.start)||
            words.isEmpty()||words.length()>4096||words.equals(row.text)||
            !(probability>=0&&probability<=1))return false;
        write("language41",row.id,words,probability);
        if(saved)overlay(row,words,row.speaker,probability);
        return saved;
    }
    void correct(Line old,String words,int speaker){
        String value=words.trim();
        if(value.isEmpty()||value.length()>4096||speaker<0||speaker>999||old.id<=0||
            old.id>m.lines.size()||m.lines.get(old.id-1)!=old)throw new IllegalArgumentException();
        write("correct3",old.id,value,speaker);
        if(!saved)return;
        overlay(old,value,speaker);rebuild();
    }
    private void overlay(Line old,String value,int speaker){
        overlay(old,value,speaker,1f);
    }
    private void overlay(Line old,String value,int speaker,float probability){
        originals.putIfAbsent(old.id,old);
        Line raw=raw(old);
        boolean restored=value.equals(raw.text)&&speaker==raw.speaker;
        m.lines.set(old.id-1,restored?raw:new Line(old.id,old.start,old.end,speaker,value,
            value.equals(raw.text)?raw.probability:probability,speaker==raw.speaker?raw.similarity:Float.NaN,
            speaker==raw.speaker&&raw.mixed));
        if(restored)originals.remove(old.id);
        translations.remove(old.id);rendered.remove(old.id);cachedTitle=null;sources.clear();summary="";
    }
    private void rebuild(){
        Memory updated=new Memory(m.date);
        updated.names.putAll(m.names);updated.lines.addAll(m.lines);
        m=updated;
        if(!m.lines.isEmpty())m.apply(1,m.lines.size(),Minutes.factRows(m,1,m.lines.size()));
        processed=m.lines.size();
    }
    String summary="",profile="",error="",trace="";
    List<Integer> sources=new ArrayList<>();
    int processed,peakMB,maxQueue,batches,failures,thermal=-1,tokens,previews,filtered;
    long duration,finalMs=-1,summaryMs=-1,asrMs,audioMs,decodeMs,lagMs,voiceMs,previewMs,prefillMs,cpuMs;
    volatile boolean saved=true;
    String customTitle="",memo="";
    final Set<String> checked=new HashSet<>();
    File audio(){return new File(file.getAbsolutePath()+".wav");}
    boolean remove(){return (!audio().exists()||audio().delete())&&file.delete();}
    boolean task(Event e){return e.state==State.ASSIGNED||e.state==State.OPEN;}
    String key(Event e){return e.evidence.toString()+" "+e.task;}
    boolean pending(Event e){return task(e)&&!checked.contains(key(e));}
    void mark(Event e,boolean value){
        if(value)checked.add(key(e));else checked.remove(key(e));
        write("checked",key(e),value);
    }
    void edit(String title,String text){
        customTitle=title;memo=text;write("edit",title,text);
    }
    void refresh(String result,List<Integer> citations,long ms){
        summary=result;sources=citations;summaryMs=ms;
        write("brief",result,new JSONArray(citations),ms);
    }
    Journal(File f,long time,LocalDate date){file=f;created=recorded=time;m=new Memory(date);}
    static Journal start(Context c,String profile){
        long now=System.currentTimeMillis();
        Journal j=new Journal(new File(c.getNoBackupFilesDir(),now+".meeting"),now,LocalDate.now());
        j.profile=profile;
        j.write("header",j.m.date.toString(),profile);
        return j;
    }
    static Journal recovered(Context c,Journal source,String profile)throws IOException{
        long now=System.currentTimeMillis();
        File f=new File(c.getNoBackupFilesDir(),now+".meeting");
        if(!f.createNewFile())throw new IOException("New meeting unavailable");
        Journal j=new Journal(f,now,source.m.date);
        j.recorded=source.recorded;
        j.profile=profile+" · Recovered audio";
        j.write("header",j.m.date.toString(),j.profile);
        j.write("recorded3",source.recorded);
        if(!j.saved)throw new IOException("Cannot save the recovered note");
        return j;
    }
    synchronized void write(Object... items){
        JSONArray a=new JSONArray();
        for(Object o:items)a.put(o);
        try(FileOutputStream os=new FileOutputStream(file,true)){
            os.write((a.toString()+"\n").getBytes(UTF_8));
            if("oneVoice51".equals(items[0])||"end".equals(items[0])||"correct3".equals(items[0])||"header".equals(items[0]))os.getFD().sync();
        }catch(IOException ex){saved=false;}
    }
    void line(Line l){
        m.lines.add(l);
        write("speech",l.start,l.end,l.speaker,l.text,Float.toString(l.probability),Float.toString(l.similarity),l.mixed);
    }
    void batch(int from,int to,String result,int[] stats,boolean failed){
        m.apply(from,to,result);processed=to;batches++;
        if(failed)failures++;
        update(stats);
        String step="#"+from+"–"+to+"   "+(failed?"rules only":stats[0]==0?"explicit cues":stats[0]+" in · "+stats[1]+" out · "+(stats[2]+stats[3])+" ms");
        trace=clip(step+"\n"+trace,1800);
        write("events",from,to,result,step);
    }
    void update(int[] stats){tokens+=stats[1];prefillMs+=stats[2];decodeMs+=stats[3];}
    void finish(){
        write("end",duration,finalMs,summary,new JSONArray(sources),error,asrMs,audioMs,decodeMs,tokens,peakMB,maxQueue,thermal,lagMs,voiceMs,previewMs,previews,prefillMs,failures,filtered,cpuMs,summaryMs);
    }
    void rename(int id,String name){m.names.put(id,name);write("name",id,name);}
    static Journal read(File f)throws Exception{
        try(BufferedReader in=new BufferedReader(new InputStreamReader(new FileInputStream(f),UTF_8))){
            JSONArray head=new JSONArray(in.readLine());
            Journal j=new Journal(f,Long.parseLong(f.getName().split("\\.")[0]),LocalDate.parse(head.getString(1)));
            j.profile=head.getString(2);
            boolean corrected=false;
            String s;
            while((s=in.readLine())!=null)try{
                JSONArray r=new JSONArray(s);
                switch(r.getString(0)){
                    case "recorded3":j.recorded=r.getLong(1);break;
                    case "candidate4":(r.getBoolean(2)?j.romanPass:j.secondPass).put(r.getLong(1),r.getString(3));break;
                    case "window3":
                        j.recognized.add(new Line(j.recognized.size()+1,r.getLong(1),r.getLong(2),r.getInt(3),r.getString(4),Float.NaN,Float.NaN,r.getBoolean(5)));
                        break;
                    case "speech":
                        j.m.lines.add(new Line(j.m.lines.size()+1,r.getLong(1),r.getLong(2),r.getInt(3),r.getString(4),Float.parseFloat(r.getString(5)),Float.parseFloat(r.getString(6)),r.getBoolean(7)));
                        j.duration=r.getLong(2);break;
                    case "events":
                        if(r.getInt(1)!=j.processed+1||r.getInt(2)>j.m.lines.size()||r.getInt(2)<r.getInt(1)){j.saved=false;break;}
                        j.m.apply(r.getInt(1),r.getInt(2),r.getString(3));j.processed=r.getInt(2);
                        j.trace=clip(r.getString(4)+"\n"+j.trace,1800);j.batches++;break;
                    case "oneVoice51":j.singleView=r.getBoolean(1);break;
                    case "star":j.favourite=r.getBoolean(1);break;
                    case "language41":{
                        Line row=j.m.lines.get(r.getInt(1)-1);
                        String words=r.getString(2);
                        float probability=(float)r.getDouble(3);
                        if(j.processed!=0||words.isEmpty()||words.length()>4096||!(probability>=0&&probability<=1)){
                            j.saved=false;break;
                        }
                        j.overlay(row,words,row.speaker,probability);break;
                    }
                    case "speaker4":{
                        int index=r.getInt(1)-1;
                        Line row=j.m.lines.get(index);
                        j.overlay(row,row.text,r.getInt(2));break;
                    }
                    case "correct3":{
                        int id=r.getInt(1),who=r.getInt(3);
                        String value=r.getString(2).trim();
                        if(id<1||id>j.m.lines.size()||who<0||who>999||value.isEmpty()||value.length()>4096){j.saved=false;break;}
                        j.overlay(j.m.lines.get(id-1),value,who);corrected=true;break;
                    }
                    case "english3":{
                        int id=r.getInt(1);String value=r.getString(2);
                        if(id>0&&id<=j.m.lines.size()&&Minutes.accept(j.m.lines.get(id-1),value))j.translations.put(id,value);
                        break;
                    }
                    case "name":j.m.names.put(r.getInt(1),r.getString(2));break;
                    case "checked":
                        if(r.getBoolean(2))j.checked.add(r.getString(1));else j.checked.remove(r.getString(1));break;
                    case "edit":j.customTitle=r.getString(1);j.memo=r.getString(2);break;
                    case "brief":
                        j.summary=r.getString(1);j.summaryMs=r.getLong(3);j.sources.clear();
                        JSONArray updated=r.getJSONArray(2);
                        for(int i=0;i<updated.length();i++)j.sources.add(updated.getInt(i));
                        break;
                    case "end":
                        j.duration=r.getLong(1);j.finalMs=r.getLong(2);j.summary=r.getString(3);
                        JSONArray ids=r.getJSONArray(4);
                        for(int i=0;i<ids.length();i++)j.sources.add(ids.getInt(i));
                        j.error=r.getString(5);j.asrMs=r.getLong(6);j.audioMs=r.getLong(7);j.decodeMs=r.getLong(8);
                        j.tokens=r.getInt(9);j.peakMB=r.getInt(10);j.maxQueue=r.getInt(11);j.thermal=r.getInt(12);j.lagMs=r.getLong(13);
                        j.voiceMs=r.getLong(14);j.previewMs=r.getLong(15);j.previews=r.getInt(16);j.prefillMs=r.getLong(17);
                        j.failures=r.getInt(18);j.filtered=r.getInt(19);j.cpuMs=r.getLong(20);
                        j.summaryMs=r.optLong(21,-1);break;
                }
            }catch(JSONException|NumberFormatException|IndexOutOfBoundsException bad){j.saved=false;break;}
            if(!j.recognized.isEmpty()){
                Line latest=j.recognized.get(j.recognized.size()-1);
                if(j.m.lines.isEmpty()||latest.start>j.m.lines.get(j.m.lines.size()-1).start){
                    j.m.lines.add(new Line(j.m.lines.size()+1,latest.start,latest.end,latest.speaker,latest.text,Float.NaN,Float.NaN,latest.mixed));
                    j.duration=Math.max(j.duration,latest.end);
                }
            }
            if(corrected)j.rebuild();
            else if(j.processed<j.m.lines.size()){
                int first=j.processed+1;
                j.m.apply(first,j.m.lines.size(),Minutes.factRows(j.m,first,j.m.lines.size()));
            }
            if(j.summary.isEmpty()||!new Briefing(j.m).supports(j.summary,j.sources)){
                j.summary="";
                j.sources.clear();
            }
            j.prepare();
            return j;
        }
    }
    int voices(){
        if(singleView&&!m.lines.isEmpty())return 1;
        Set<Integer> heard=new HashSet<>();
        for(Line l:m.lines)if(l.speaker>0)heard.add(l.speaker);
        return heard.size();
    }
    String displaySummary(){
        if(summary.isEmpty()||!EnglishNotes.mixed(summary))return summary;
        return new Briefing(m).english(summary,sources);
    }
    String title(){
        if(!customTitle.isEmpty())return customTitle;
        return cachedTitle==null?Minutes.title(m,translations):cachedTitle;
    }
    boolean contains(String query){
        if(query.isEmpty()||clean(title()+" "+memo+" "+m.date).contains(query))return true;
        for(Line l:m.lines)if(clean(l.text).contains(query)||clean(english(l)).contains(query)||clean(m.speaker(l.speaker)).contains(query))return true;
        for(Event e:m.events)if(clean(wording(e)).contains(query))return true;
        return false;
    }
}
