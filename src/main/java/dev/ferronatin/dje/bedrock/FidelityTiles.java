package dev.ferronatin.dje.bedrock;

import java.util.LinkedHashMap;
import java.util.Map;

/** Preserve or improve the baseline aspect error; minimize the number of shapes. */
final class FidelityTiles {
    record Layout(int cols,int rows,int spaces,double aspect,boolean rotated,double error) {
        int count(){return cols*rows;}
    }
    private record Key(double ratio,double aspect,double step,int limit,boolean rotate){}
    private final Map<Key,Layout> cache=new LinkedHashMap<>(256,.75f,true){
        @Override protected boolean removeEldestEntry(Map.Entry<Key,Layout> e){return size()>4096;}
    };
    Layout get(double w,double h,double aspect,double step,int limit,boolean rotate){
        if(!Double.isFinite(w+h+aspect+step)||w<=0||h<=0||aspect<=0||step<=0||limit<1)
            throw new IllegalArgumentException("Invalid rectangle");
        Key key=new Key(w/h,aspect,step,limit,rotate);
        return cache.computeIfAbsent(key,k->plan(k.ratio,k.aspect,k.step,k.limit,k.rotate));
    }
    int size(){return cache.size();}
    static Layout plan(double ratio,double aspect,double step,int limit,boolean rotate){
        var old=CompactTiles.plan(ratio,1,aspect,step,limit,true);
        double baseline=error(ratio,old.cols(),old.rows(),old.aspect());
        Layout best=new Layout(old.cols(),old.rows(),old.spaces(),old.aspect(),false,baseline);
        // Never accept a worse mathematical aspect fit than the existing mobile algorithm.
        double tolerance=baseline+1e-10;
        for(int turn=0;turn<(rotate?2:1);turn++){
            double target=turn==0?ratio:1/ratio;
            for(int spaces=1;spaces<=16;spaces++){
                double a=aspect+(spaces-1)*step;
                for(int rows=1;rows<=Math.min(limit,best.count());rows++){
                    int maxCols=Math.min(limit,best.count())/rows;
                    double wanted=target*rows/a;
                    int lo=Math.max(1,Math.min(maxCols,(int)Math.floor(wanted)));
                    int hi=Math.max(1,Math.min(maxCols,(int)Math.ceil(wanted)));
                    best=choose(best,target,lo,rows,spaces,a,turn!=0,tolerance);
                    if(hi!=lo)best=choose(best,target,hi,rows,spaces,a,turn!=0,tolerance);
                }
            }
        }
        return best;
    }
    private static Layout choose(Layout best,double target,int c,int r,int n,double a,boolean turn,double tolerance){
        double e=error(target,c,r,a);
        if(e>tolerance)return best;
        int count=c*r;
        if(count<best.count()||(count==best.count()&&e<best.error()-1e-10))
            return new Layout(c,r,n,a,turn,e);
        return best;
    }
    private static double error(double ratio,int c,int r,double aspect){
        return Math.abs(Math.log(ratio*r/c/aspect));
    }
}
