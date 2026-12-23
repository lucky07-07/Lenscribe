package in.brecall;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.room.*;
import androidx.sqlite.db.SupportSQLiteDatabase;
import java.io.File;
import java.util.*;

/** The journal stays authoritative across crashes and upgrades. Searchable data can be rebuilt. */
@Database(entities={StudioDb.Entry.class,StudioDb.Block.class,StudioDb.Voice.class},version=1,exportSchema=false)
public abstract class StudioDb extends RoomDatabase {
    @Entity(tableName="notes")
    public static class Entry {
        @PrimaryKey public long id;
        public long recorded, duration, bytes;
        public int count;
        @NonNull public String title="",preview="",language="";
        public boolean incomplete,starred;
    }
    @Entity(tableName="blocks",primaryKeys={"note","part"})
    public static class Block {
        public long note;
        public int part;
        @NonNull public String body="";
    }
    @Entity(tableName="profiles")
    public static class Voice {
        @PrimaryKey @NonNull public String name="";
        @NonNull public byte[] vector=new byte[0];
    }
    @Dao public interface Notes {
        @Query("SELECT * FROM notes WHERE :q='' OR id IN (SELECT note FROM blocks WHERE instr(body,:q)>0) ORDER BY starred DESC, recorded DESC")
        List<Entry> find(String q);
        @Insert(onConflict=OnConflictStrategy.REPLACE) void save(Entry entry);
        @Insert void append(Block b);
        @Query("DELETE FROM blocks WHERE note=:id") void removeBlocks(long id);
        @Query("DELETE FROM notes WHERE id=:id") void removeEntry(long id);
        @Query("SELECT * FROM profiles ORDER BY name") List<Voice> voices();
        @Insert void enroll(Voice v);
        @Query("DELETE FROM profiles WHERE name=:name") void forget(String name);
    }
    public abstract Notes notes();
    private static volatile StudioDb instance;
    static synchronized StudioDb get(Context c){
        if(instance==null)instance=Room.databaseBuilder(c.getApplicationContext(),StudioDb.class,"private-notes.db")
            .setJournalMode(JournalMode.TRUNCATE).addCallback(new Callback(){
                @Override public void onOpen(@NonNull SupportSQLiteDatabase db){
                    try(android.database.Cursor cursor=db.query("PRAGMA secure_delete=ON")){cursor.moveToFirst();}
                }
            }).build();
        return instance;
    }
    void drop(long id){
        runInTransaction(()->{notes().removeBlocks(id);notes().removeEntry(id);});
    }
    private void append(long id,int index,StringBuilder words){
        Block b=new Block();b.note=id;b.part=index;b.body=words.toString().toLowerCase(Locale.ROOT);
        notes().append(b);words.setLength(0);
    }
    void index(Journal j){
        Entry n=new Entry();n.id=j.created;n.recorded=j.recorded;n.duration=j.duration;
        n.incomplete=j.finalMs<0||!j.error.isEmpty()||!j.saved;n.starred=j.favourite;
        n.title=Original.heading(j.m,j.customTitle);n.bytes=j.file.length();n.count=j.m.lines.size();
        Set<String> langs=new LinkedHashSet<>();
        for(Memory.Line l:j.m.lines)langs.add(Original.language(l.text));
        n.language=langs.contains("Hinglish")||langs.contains("English")&&langs.contains("हिन्दी")?"Hinglish":String.join(" · ",langs);
        List<Integer> key=Original.highlights(j.m,j.sources);
        for(int id:key){
            String words=Original.natural(j.m.lines.get(id-1).text);
            if(!n.title.startsWith(words)&&!words.startsWith(n.title)){n.preview=Memory.clip(words,118);break;}
        }
        runInTransaction(()->{
            notes().removeBlocks(n.id);notes().save(n);
            StringBuilder b=new StringBuilder(n.title).append('\n').append(j.memo).append('\n').append(j.m.date);
            int block=0;
            for(Memory.Line l:j.m.lines){
                b.append('\n').append(j.speakerLabel(l.speaker)).append(' ').append(l.text)
                 .append('\n').append(Original.natural(l.text)).append('\n').append(j.raw(l).text);
                if(b.length()>8192)append(n.id,block++,b);
            }
            for(String value:j.romanPass.values())b.append('\n').append(value);
            append(n.id,block,b);
        });
    }
    int refresh(File dir,long active){
        File[] files=dir.listFiles((d,n)->n.matches("[0-9]+\\.meeting"));
        if(files==null)return 1;
        Map<Long,Entry> known=new HashMap<>();
        for(Entry entry:notes().find(""))known.put(entry.id,entry);
        int errors=0;
        for(File f:files){
            try{
                long id=Long.parseLong(f.getName().split("\\.")[0]);
                Entry old=known.remove(id);
                if(id==active||old!=null&&old.bytes==f.length())continue;
                index(Journal.read(f));
            }catch(Exception e){errors++;}
        }
        for(Long id:known.keySet())if(id!=active)drop(id);
        return errors;
    }
}
