package dev.ferronatin.dje.bedrock;

/** Subdivide a rectangle into near-native-aspect text background tiles. */
final class PixelTiles {
    record Grid(int cols,int rows,double width,double height){}
    static Grid plan(double width,double height,double aspect,int limit){
        if(!Double.isFinite(width)||!Double.isFinite(height)||!Double.isFinite(aspect)||width<=0||height<=0||aspect<=0||limit<1)
            throw new IllegalArgumentException("Invalid pixel dimensions");
        int bc=1,br=1;double best=Double.POSITIVE_INFINITY;
        for(int c=1;c<=limit;c++)for(int r=1;r<=limit/c;r++){
            double err=Math.abs(Math.log((width/c)/(height/r)/aspect));
            // Prefer fewer shapes when aspect match is close.
            double cost=err+0.008*Math.log(c*r);
            if(cost<best){best=cost;bc=c;br=r;}
        }
        return new Grid(bc,br,width/bc,height/br);
    }
}
