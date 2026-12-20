package dev.ferronatin.dje.bedrock;

/** Plans text background strips of variable width, without changing source colors. */
final class CompactTiles {
    record Plan(int cols,int rows,int spaces,double width,double height,double aspect) {
        int count(){return cols*rows;}
    }
    static Plan plan(double w,double h,double nativeAspect,double spaceStep,int limit,boolean compact){
        if(!Double.isFinite(w+h+nativeAspect+spaceStep)||w<=0||h<=0||nativeAspect<=0||spaceStep<=0||limit<1)
            throw new IllegalArgumentException("Invalid tile dimensions");
        if(!compact){
            var g=PixelTiles.plan(w,h,nativeAspect,limit);
            return new Plan(g.cols(),g.rows(),1,g.width(),g.height(),nativeAspect);
        }
        Plan best=null;double cost=Double.POSITIVE_INFINITY;
        // Only test the nearest legal column count for a given row and text width.
        for(int spaces=1;spaces<=16;spaces++){
            double a=nativeAspect+(spaces-1)*spaceStep;
            for(int rows=1;rows<=limit;rows++){
                int maxCols=limit/rows;
                double wanted=w/h*rows/a;
                for(int cols:new int[]{Math.max(1,Math.min(maxCols,(int)Math.floor(wanted))),Math.max(1,Math.min(maxCols,(int)Math.ceil(wanted)))}){
                    double err=Math.abs(Math.log((w/cols)/(h/rows)/a));
                    // Trade a little aspect error for substantially fewer draw shapes.
                    double score=err+0.12*Math.log(cols*rows);
                    if(score<cost){cost=score;best=new Plan(cols,rows,spaces,w/cols,h/rows,a);}
                }
            }
        }
        return best;
    }
}
