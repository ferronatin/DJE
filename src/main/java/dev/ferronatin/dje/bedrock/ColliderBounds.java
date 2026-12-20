package dev.ferronatin.dje.bedrock;

/** Snapshot of the authoritative Java collision box, never a Bukkit entity reference. */
record ColliderBounds(int id,int carrierId,double x,double bottom,double z,float width,float height,float scale) {
    static ColliderBounds of(int id,int carrierId,double minX,double minY,double minZ,double maxX,double maxY,double maxZ,float scale){
        double w=Math.max(maxX-minX,maxZ-minZ),h=maxY-minY;
        if(!Double.isFinite(w+h+minX+minY+minZ+maxX+maxY+maxZ)||w<=0||h<=0||w>16||h>16||!Float.isFinite(scale)||scale<=0)
            throw new IllegalArgumentException("Invalid shulker bounds");
        return new ColliderBounds(id,carrierId,(minX+maxX)*.5,minY,(minZ+maxZ)*.5,(float)w,(float)h,scale);
    }
    // Bedrock's shulker rider origin is its center, not its feet.
    float seatY(double mountY){return (float)(bottom+height*.5-mountY);}
    float[] seat(double mountX,double mountY,double mountZ,float yaw){
        double dx=x-mountX,dz=z-mountZ,a=Math.toRadians(yaw);
        return new float[]{(float)(dx*Math.cos(a)+dz*Math.sin(a)),seatY(mountY),(float)(-dx*Math.sin(a)+dz*Math.cos(a))};
    }
}
