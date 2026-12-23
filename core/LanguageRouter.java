package in.brecall;

/** Select once from acoustic scores. No recognition or transcript is needed here. */
final class LanguageRouter {
    enum Route { HINDI, ENGLISH, HINGLISH }
    static final int FIRST=19520, WINDOW=28480; // 1.22 s and 1.78 s of 16 kHz mono
    static Route choose(float[] first,float[] whole){
        if(!valid(first)||!valid(whole))return Route.HINGLISH;
        boolean english=strong(first[0],whole[0])&&Math.max(first[1],whole[1])<.07f;
        boolean hindi=strong(first[1],whole[1])&&Math.max(first[0],whole[0])<.07f;
        if(english==hindi)return Route.HINGLISH;
        return english?Route.ENGLISH:Route.HINDI;
    }
    private static boolean strong(float first,float whole){
        return whole>=.72f&&first>=.10f || whole>=.48f&&first>=.34f;
    }
    private static boolean valid(float[] score){
        return score!=null&&score.length==2&&score[0]>=0&&score[1]>=0&&score[0]+score[1]<=1.001f;
    }
}
