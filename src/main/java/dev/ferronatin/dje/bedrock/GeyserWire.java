package dev.ferronatin.dje.bedrock;
// Vem do DBE (github.com/ferronatin/DBE), agora dentro do DE Studio.

import java.util.*;
import java.util.logging.Logger;

/** Fala com o Geyser por reflexão: nada do Geyser vai dentro do jar. Sem a API esperada, falha fechado. */
final class GeyserWire {
    static final String P="org.cloudburstmc.protocol.bedrock.packet.";
    static final String D="org.cloudburstmc.protocol.bedrock.data.";
    final Reflect r; final Logger log;
    GeyserWire(ClassLoader loader,Logger log) throws Exception {
        r=new Reflect(loader);this.log=log;
                r.type("org.geysermc.geyser.GeyserImpl");
    }
    Object session(UUID uuid) throws Exception{
        Object g=r.stat("org.geysermc.geyser.GeyserImpl","getInstance");
        return r.call(g,"connectionByUuid",uuid);
    }
    boolean ready(Object s) throws Exception{
        Object up=r.call(s,"getUpstream");
        return Boolean.TRUE.equals(r.call(up,"isInitialized"))&&!Boolean.TRUE.equals(r.call(up,"isClosed"));
    }
    void run(Object session,Runnable task) throws Exception{r.call(session,"ensureInEventLoop",task);}
    Object packet(String name) throws Exception{return r.make(P+name);}
    Object vec(float x,float y,float z) throws Exception{return r.stat("org.cloudburstmc.math.vector.Vector3f","from",x,y,z);}
    void send(Object session,Object packet) throws Exception{r.call(session,"sendUpstreamPacket",packet);}
    void optional(Object target,String name,Object value) throws Exception{
        try{r.call(target,name,value);}catch(NoSuchMethodException ignored){}
    }
    String version(Object session) throws Exception{return String.valueOf(r.call(r.call(session,"getClientData"),"getGameVersion"));}
    enum CollisionMode { EXACT, SCALED, SERVER, LEGACY, OFF }
    boolean collider(Object session,ColliderBounds box,CollisionMode mode) throws Exception{
        Object cache=r.call(session,"getEntityCache");
        Object e=r.call(cache,"getEntityByJavaId",box.id());
        if(e==null||!e.getClass().getSimpleName().equals("ShulkerEntity"))return false;
        boolean hide=mode!=CollisionMode.OFF;
        r.call(e,"setFlag",en("entity.EntityFlag","RENDER_WHEN_INVISIBLE"),!hide);
        // Restore the default shulker metadata when leaving the correction.
        boolean exact=mode==CollisionMode.EXACT, server=mode==CollisionMode.SERVER;
        boolean aligned=exact||mode==CollisionMode.SCALED||server;
        r.call(e,"setFlag",en("entity.EntityFlag","COLLIDABLE"),!server);
        r.call(e,"setFlag",en("entity.EntityFlag","HAS_COLLISION"),!server);
        r.call(e,"setBoundingBoxWidth",exact?box.width():server?0f:1f);
        r.call(e,"setBoundingBoxHeight",exact?box.height():server?0f:1f);
        // SCALE is already multiplied into the Java box. Do not apply it twice.
        Object meta=r.call(e,"getMetadata");
        r.call(meta,"put",r.field(D+"entity.EntityDataTypes","SCALE"),exact||server?1f:box.scale());
        if(aligned){
            Object mount=r.call(cache,"getEntityByJavaId",box.carrierId());
            Object actualMount=r.call(e,"getVehicle");
            if(mount!=null&&mount==actualMount){
                Object pos=r.call(mount,"bedrockPosition");
                double mx=((Number)r.call(pos,"getX")).doubleValue(),my=((Number)r.call(pos,"getY")).doubleValue(),mz=((Number)r.call(pos,"getZ")).doubleValue();
                float yaw=((Number)r.call(mount,"getYaw")).floatValue();
                float[] seat=box.seat(mx,my,mz,yaw);
                r.call(e,"setRiderSeatPosition",vec(seat[0],seat[1],seat[2]));
            }
        }else{
            Object mount=r.call(e,"getVehicle");
            if(mount!=null){
                List<?> passengers=(List<?>)r.call(mount,"getPassengers");
                int index=passengers.indexOf(e);
                if(index>=0)r.stat("org.geysermc.geyser.util.EntityUtils","updateMountOffset",e,mount,index==0,true,index,passengers.size());
            }
        }
        r.call(e,"updateBedrockMetadata");
        return true;
    }
    void set(Object p,String name,Object value) throws Exception{r.call(p,"set"+name,value);}
    Object en(String cls,String name) throws Exception{return r.field(D+cls,name);}
}
