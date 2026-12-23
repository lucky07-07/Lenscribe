package in.brecall;

import java.util.*;

final class Voices {
    static final class Match {
        final int id;
        final float similarity;
        final boolean mixed;
        Match(int id,float score,boolean mixed){ this.id=id; similarity=score; this.mixed=mixed; }
    }
    static float[] unit(float[] a) {
        if(a==null || a.length<2) return null;
        double n=0;
        for(float v:a) n+=v*v;
        if(!Double.isFinite(n) || n<1e-10) return null;
        float[] b=a.clone();
        for(int i=0;i<b.length;i++) b[i]/=(float)Math.sqrt(n);
        return b;
    }
    static float cos(float[] a,float[] b){
        if(a==null || b==null || a.length!=b.length)return -1;
        float dot=0;
        for(int i=0;i<a.length;i++)dot+=a[i]*b[i];
        return dot;
    }
    private final List<float[]> centers=new ArrayList<>();
    private final float accept,novel;
    Voices(float threshold){ accept=threshold; novel=accept-(threshold>=.68f?.05f:.12f); }
    int size(){return centers.size();}
    private int enrolled;
    interface Observer {void inspect(float[] vector,int ms,boolean mixed);}
    Observer observer;
    int enroll(float[] vector){
        float[] copy=unit(vector);
        if(copy==null||size()!=enrolled)throw new IllegalArgumentException("Invalid voice sample");
        centers.add(copy);
        return ++enrolled;
    }
    // Check two independent windows against already learned voices without updating them.
    int stable(float[] vector){
        float[] x=unit(vector);
        if(x==null)return 0;
        float best=-2,second=-2;int id=0;
        for(int i=0;i<size();i++){
            float similarity=cos(x,centers.get(i));
            if(similarity>best){second=best;best=similarity;id=i+1;}
            else second=Math.max(second,similarity);
        }
        return best>=accept+.05f&&best-second>=.10f?id:0;
    }
    boolean transition(float[] a,float[] b){
        if(a==null||b==null)return false;
        if(cos(a,b)<.23f)return true;
        if(size()<2)return false;
        int left=stable(a),right=stable(b);
        return left!=0&&right!=0&&left!=right;
    }
    Match assign(float[] embedding,int speechMs,boolean mixed) {
        if(observer!=null)observer.inspect(embedding,speechMs,mixed);
        float[] x=unit(embedding);
        if(x==null || speechMs<480 || mixed) return new Match(0,Float.NaN,mixed);
        float best=-2,second=-2;
        int who=0;
        for(int i=0;i<size();i++){
            float s=cos(x,centers.get(i));
            if(s>best){second=best;best=s;who=i+1;}
            else second=Math.max(second,s);
        }
        boolean shortTurn=speechMs<1050;
        // Stricter matching must not manufacture another identity simply
        // because an otherwise plausible voice fell below the strict cutoff.
        // Keep a borderline segment unassigned for the final stability check.
        if(enrolled==0&&size()==1&&accept>=.68f&&best>=.48f&&best<novel)
            return new Match(0,best,false);
        if(best<novel && !shortTurn) {
            centers.add(x);
            return new Match(size(),Float.NaN,false);
        }
        if(best<accept+(shortTurn?.09f:0) || best-second<.075f) return new Match(0,best,false);
        if(who>enrolled && !shortTurn && best>accept+.07f&&best-second>.12f){
            float[] c=centers.get(who-1);
            for(int j=0;j<c.length;j++) c[j]=.84f*c[j]+.16f*x[j];
            centers.set(who-1,unit(c));
        }
        return new Match(who,best,false);
    }
}
