package in.brecall;

import java.util.*;
import java.util.regex.Pattern;
import static in.brecall.Memory.Line;

/** Only group the display. Retain every source id, time and edit target. */
final class Transcript {
    private static final Pattern END=Pattern.compile("[.!?।…][\\p{Pe}’”\"]*$");
    private static final Pattern GREETING=Pattern.compile(
        "(?iu)^(?:good (?:morning|afternoon|evening)|hello|hi)(?: (?:everyone|everybody|team|all|friends|folks))?\\.?$");
    static final class Turn {
        final Line first;
        final List<Line> parts=new ArrayList<>();
        String text;
        Turn(Line line){first=line;text=line.text;parts.add(line);}
        boolean append(Line next,boolean solo){
            Line last=parts.get(parts.size()-1);
            long gap=next.start-last.end;
            if(first.speaker<=0||first.mixed||next.mixed||next.speaker!=first.speaker||
                next.id!=last.id+1||gap<0||gap>(solo?1100:180)||next.end-first.start>14500||
                parts.size()>=5||text.length()+next.text.length()>320)return false;
            boolean greeting=GREETING.matcher(Original.natural(text)).matches();
            if(!greeting&&END.matcher(last.text).find())return false;
            if(greeting)text=text.replaceFirst("\\.$","")+",";
            text+=" "+next.text;
            parts.add(next);
            return true;
        }
    }
    static List<Turn> turns(List<Line> lines,boolean group){return turns(lines,group,false);}
    static List<Turn> turns(List<Line> lines,boolean group,boolean solo){
        List<Turn> result=new ArrayList<>();
        Turn current=null;
        for(Line line:lines){
            if(!group||current==null||!current.append(line,solo)){
                current=new Turn(line);
                result.add(current);
            }
        }
        return result;
    }
}
