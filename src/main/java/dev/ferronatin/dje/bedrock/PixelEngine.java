package dev.ferronatin.dje.bedrock;
// Vem do DBE (github.com/ferronatin/DBE), agora dentro do DE Studio.

import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import java.util.*;
import java.util.logging.Level;
import java.awt.Color;

/**
 * Opt-in diagnostic: replace only tagged blank TextDisplays with native debug-text
 * tiles. Uniform scale is retained per tile; subdivision approximates X/Y independently.
 * No resource pack, no mobs, no persistent server-side entity creation.
 */
final class PixelEngine {
    private static final String SHAPE=GeyserWire.D+"debugshape.";
    private final Plugin plugin;
    private final BedrockConfig cfg;
    private final java.util.function.BiPredicate<Player,Entity> studioHidden;
    private final GeyserWire wire;
    private final Map<UUID,View> views=new HashMap<>();
    private final FidelityTiles layouts=new FidelityTiles();
    private record SharedKey(UUID entity,Key key,double aspect,double step,double height,double anchor,double overlap,int limit,boolean compact,boolean full,boolean rotate){}
    // Immutable geometry shared across viewers on the Bukkit thread.
    private final Map<SharedKey,Geometry> shared=new LinkedHashMap<>(256,.75f,true){
        @Override protected boolean removeEldestEntry(Map.Entry<SharedKey,Geometry> e){return size()>8192;}
    };
    private record Tile(float x,float y,float z,float rx,float ry,float rz,float scale,int argb,String text){}
    private record Part(UUID entity,List<Tile> tiles){}
    private record Geometry(List<Tile> tiles,float x,float y,float z,float nx,float ny,float nz,double area){}
    private record Key(double x,double y,double z,float yaw,float pitch,Transformation transform,int argb){}
    private record Cached(Key key,Geometry geometry){}
    private record Candidate(UUID id,Geometry geometry,double distance,double score){}
    enum Mode { FULL, MOBILE, BALANCED, QUALITY }
    private static final class View {
        final Object session;
        final UUID world;
        final Set<UUID> hidden=new HashSet<>(); // Bukkit thread
        final Map<UUID,Sent> sent=new HashMap<>(); // Geyser event loop only
        volatile boolean closed,pending,failed;
        volatile int count,active,sources,culled,limited,hiddenCount,unsupported; volatile int pendingCount;
        volatile int lastPackets; long polls,cacheHits,cacheMisses; Map<UUID,Part> lastDesired=Map.of();
        final Mode mode; final Map<UUID,Cached> cache=new HashMap<>();
        View(Object s,UUID w,Mode mode){session=s;world=w;this.mode=mode;}
    }
    private record Sent(List<Tile> tiles,List<Long> ids){}
    PixelEngine(Plugin plugin,GeyserWire wire,BedrockConfig cfg,java.util.function.BiPredicate<Player,Entity> studioHidden){this.plugin=plugin;this.wire=wire;this.cfg=cfg;this.studioHidden=studioHidden;}
    boolean active(Player p){return views.containsKey(p.getUniqueId());}
    boolean hides(Player p,Entity e){View v=views.get(p.getUniqueId());return v!=null&&v.hidden.contains(e.getUniqueId());}
    Mode mode(Player p){View v=views.get(p.getUniqueId());return v==null?null:v.mode;}
    void start(Player p) throws Exception{start(p,Mode.FULL);}
    void start(Player p,Mode mode) throws Exception{
        stop(p);
        Object s=wire.session(p.getUniqueId());
        if(s==null||!wire.ready(s))throw new IllegalStateException("Bedrock session not ready");
        // Fail before hiding anything if the installed protocol lacks debug shapes.
        wire.r.type(SHAPE+"DebugText");wire.r.type(GeyserWire.P+"DebugDrawerPacket");
        views.put(p.getUniqueId(),new View(s,p.getWorld().getUID(),mode));
        tick(p);
    }
    void stop(Player p){
        View v=views.remove(p.getUniqueId());if(v==null)return;
        v.closed=true;
        for(UUID id:v.hidden){Entity e=Bukkit.getEntity(id);if(e!=null&&!studioHidden.test(p,e))p.showEntity(plugin,e);}
        try{wire.run(v.session,()->clear(v));}catch(Exception e){plugin.getLogger().log(Level.WARNING,"Pixel cleanup",e);}
    }
    String stats(Player p){
        View v=views.get(p.getUniqueId());
        if(v==null)return "Pixel Engine OFF";
        return "mode="+v.mode+" | sources="+v.sources+" | visible shapes="+v.active+"/"+v.count+" | culled="+v.culled+" | limited="+v.limited+" | hidden="+v.hiddenCount+" | unsupported="+v.unsupported+" | cached="+v.cache.size()+" | cache hits="+v.cacheHits+" | cache misses="+v.cacheMisses+" | layouts="+layouts.size()+" | last packets="+v.lastPackets+" | pending="+v.pendingCount;
    }
    void tick(Player p) throws Exception{
        View v=views.get(p.getUniqueId());if(v==null)return;
        if(v.failed||!v.world.equals(p.getWorld().getUID())||wire.session(p.getUniqueId())!=v.session){stop(p);return;}
        if(v.pending)return;
        boolean full=v.mode==Mode.FULL, mobile=v.mode==Mode.MOBILE, quality=v.mode==Mode.QUALITY;
        v.polls++;
        String profile=full?"full":mobile?"mobile":quality?"quality":"balanced";
        double distance=Math.max(4,Math.min(48,cfg.num("pixels.profiles."+profile+".distance",full?18:mobile?12:quality?24:18)));
        int budget=Math.max(64,Math.min(8192,(int)cfg.num("pixels.profiles."+profile+".max-shapes",full?4096:mobile?512:quality?4096:1024)));
        int limit=Math.max(1,Math.min(128,(int)cfg.num("pixels.profiles."+profile+".max-tiles",full?64:mobile?16:quality?64:32)));
        int batch=Math.max(limit,Math.min(1024,(int)cfg.num("pixels.profiles."+profile+".updates-per-poll",full?512:mobile?96:quality?256:128)));
        double aspect=Math.max(.1,Math.min(2,cfg.num("pixels.native-aspect",.5)));
        double spaceStep=Math.max(.05,Math.min(2,cfg.num("pixels.space-step",.4)));
        double lineHeight=Math.max(.05,Math.min(.5,cfg.num("pixels.native-line-height",.266071429)));
        double anchor=Math.max(0,Math.min(1,cfg.num("pixels.anchor-from-bottom",.9)));
        double overlap=Math.max(.95,Math.min(1.1,cfg.num("pixels.overlap",1.005)));
        Location eye=p.getEyeLocation();
        List<Candidate> candidates=new ArrayList<>(); Set<UUID> seen=new HashSet<>();
        int sources=0,culled=0,limited=0,unsupported=0;
        boolean rotate=cfg.bool("pixels.full-rotate-strips",true);
        double preload=full?Math.max(0,Math.min(8,cfg.num("pixels.full-preload",3))):0;
        double retention=full?Math.max(0,Math.min(8,cfg.num("pixels.full-retention",3))):0;
        double enter=distance+preload,exit=enter+retention;
        // Suppress the original translation even for shapes excluded by the budget.
        // Otherwise native Geyser DebugText remains on screen and defeats the cap.
        double suppress=Math.max(distance,Math.min(128,cfg.num("pixels.suppress-distance",64)));
        for(Entity e:p.getNearbyEntities(suppress,suppress,suppress)){
            if(!(e instanceof TextDisplay t)||!BedrockBridge.owned(t)||!" ".equals(t.getText())||!t.getPassengers().isEmpty())continue;
            UUID id=e.getUniqueId();seen.add(id);sources++;
            if(t.getBackgroundColor()==null||(argb(t.getBackgroundColor())>>>24)==0||t.getViewRange()==0){if(v.hidden.add(id))p.hideEntity(plugin,e);culled++;continue;}
            if(!full&&t.getLocation().distanceSquared(eye)>(distance+4)*(distance+4)){if(v.hidden.add(id))p.hideEntity(plugin,e);culled++;continue;}
            Location loc=t.getLocation(); Transformation tr=t.getTransformation();
            Key key=new Key(loc.getX(),loc.getY(),loc.getZ(),loc.getYaw(),loc.getPitch(),tr,argb(t.getBackgroundColor()));
            Cached cached=v.cache.get(id);
            if(cached==null||!cached.key.equals(key)){
                SharedKey sk=new SharedKey(id,key,aspect,spaceStep,lineHeight,anchor,overlap,limit,mobile||full,full,rotate);
                Geometry g=shared.get(sk);
                if(g==null){g=geometry(t,aspect,spaceStep,lineHeight,anchor,overlap,limit,mobile||full,full,rotate);if(g!=null)shared.put(sk,g);v.cacheMisses++;}
                else v.cacheHits++;
                cached=new Cached(key,g);v.cache.put(id,cached);
            }else v.cacheHits++;
            Geometry g=cached.geometry;
            if(g==null||g.tiles.isEmpty()){
                // Unsupported transforms must not silently disappear in full mode.
                if(full){unsupported++;if(v.hidden.remove(id)&&!studioHidden.test(p,e))p.showEntity(plugin,e);}
                else{limited++;if(v.hidden.add(id))p.hideEntity(plugin,e);}
                continue;
            }
            if(v.hidden.add(id))p.hideEntity(plugin,e);
            double dx=eye.getX()-g.x,dy=eye.getY()-g.y,dz=eye.getZ()-g.z;
            double d2=dx*dx+dy*dy+dz*dz;
            double range=full?(v.lastDesired.containsKey(id)?exit:enter):distance;
            if(d2>range*range){culled++;continue;}
            // The DEStudio pixel normal is local +Z. Keep a small margin at grazing angles.
            // Leave transparent surfaces double-sided; QUALITY preserves the validated renderer.
            boolean opaque=(key.argb>>>24)==255;
            if(!full&&!quality&&opaque&&(dx*g.nx+dy*g.ny+dz*g.nz)<-0.03){culled++;continue;}
            // Stable, screen-area-biased ordering reduces holes when a device's budget is tight.
            double score=g.area/Math.max(.5,d2);
            candidates.add(new Candidate(id,g,d2,score));
        }
        v.cache.keySet().retainAll(seen);
        for(UUID id:new HashSet<>(v.hidden))if(!seen.contains(id)){
            Entity e=Bukkit.getEntity(id);if(e!=null&&e.isValid()&&!studioHidden.test(p,e))p.showEntity(plugin,e);v.hidden.remove(id);
        }
        if(!full)candidates.sort(Comparator.comparingDouble(Candidate::score).reversed().thenComparing(Candidate::id));
        else candidates.sort(Comparator.comparing(Candidate::id));
        Map<UUID,Part> desired=new LinkedHashMap<>();int count=0;
        for(Candidate c:candidates){
            List<Tile> tiles=c.geometry.tiles;
            if(!full&&count+tiles.size()>budget){limited++;continue;}
            count+=tiles.size();desired.put(c.id,new Part(c.id,tiles));
        }
        v.sources=sources;v.culled=culled;v.limited=limited;v.unsupported=unsupported;v.hiddenCount=v.hidden.size();
        // In FULL the configured budget is advisory, never a face-deletion threshold.
        if(full&&count>budget&&v.count<=budget)plugin.getLogger().warning("DBE FULL exceeds advisory shape budget: "+count+"/"+budget+"; use mobile if the client slows down");
        if(v.count!=count){v.count=count;plugin.getLogger().fine("DBE pixels "+p.getName()+": "+sources+" source displays -> "+count+" target shapes ("+v.mode+", culled="+culled+", limited="+limited+")");}
        // Unchanged static models do not enqueue work on the network event loop.
        if(v.pendingCount==0&&v.lastDesired.equals(desired)){v.lastPackets=0;return;}
        Map<UUID,Part> snapshot=Collections.unmodifiableMap(new LinkedHashMap<>(desired));
        v.lastDesired=snapshot;
        v.pending=true;
        try{wire.run(v.session,()->{
            try{if(!v.closed)sync(v,snapshot,batch);}
            catch(Exception ex){v.failed=true;clear(v);plugin.getLogger().log(Level.WARNING,"DBE pixels failed; restoring native displays",ex);}
            finally{v.pending=false;}
        });}catch(Exception ex){v.pending=false;v.failed=true;stop(p);throw ex;}
    }
    Geometry geometry(TextDisplay t,double aspect,double spaceStep,double lineHeight,double anchor,double overlap,int limit,boolean compact,boolean full,boolean rotate){
        Transformation tr=t.getTransformation();Location loc=t.getLocation();
        // Match Geyser's T * L * S * R convention and Java entity yaw/pitch.
        Matrix4f m=new Matrix4f().rotateY((float)java.lang.Math.toRadians(-loc.getYaw()))
            .rotateX((float)java.lang.Math.toRadians(loc.getPitch()))
            .rotate(tr.getLeftRotation()).scale(tr.getScale()).rotate(tr.getRightRotation());
        Vector3f x=m.transformDirection(new Vector3f(1,0,0)),y=m.transformDirection(new Vector3f(0,1,0)),z=m.transformDirection(new Vector3f(0,0,1));
        double sx=x.length(),sy=y.length(),sz=z.length();
        if(sx<1e-6||sy<1e-6||sz<1e-6||!Double.isFinite(sx+sy+sz))return null;
        x.div((float)sx);y.div((float)sy);z.div((float)sz);
        // Sheared transforms are not expressible as rigid text tiles.
        if(java.lang.Math.abs(x.dot(y))>.01||java.lang.Math.abs(x.dot(z))>.01||java.lang.Math.abs(y.dot(z))>.01)return null;
        double width=.125*sx,height=.25*sy;
        int cols,rows,spaces;double tileAspect;boolean turned=false;
        if(full){
            FidelityTiles.Layout plan=layouts.get(width,height,aspect,spaceStep,limit,rotate);
            cols=plan.cols();rows=plan.rows();spaces=plan.spaces();tileAspect=plan.aspect();turned=plan.rotated();
        }else{
            CompactTiles.Plan plan=CompactTiles.plan(width,height,aspect,spaceStep,limit,compact);
            cols=plan.cols();rows=plan.rows();spaces=plan.spaces();tileAspect=plan.aspect();
        }
        Vector3f translation=tr.getTranslation();
        Vector3f center=m.transformDirection(new Vector3f(.0125f,.125f,0)).add(translation);
        if(turned){
            Vector3f oldX=x;x=y;y=new Vector3f(oldX).negate();
            double temp=width;width=height;height=temp;
        }
        // Geyser flips text-facing by 180 degrees around local Y.
        double r00=-x.x,r10=-x.y,r20=-x.z,r11=y.y,r21=y.z,r22=-z.z;
        float rx=(float)Math.toDegrees(Math.atan2(r21,r22));
        float ry=(float)Math.toDegrees(Math.atan2(-r20,Math.hypot(r00,r10)));
        float rz=(float)Math.toDegrees(Math.atan2(r10,r00));
        double tileWidth=width/cols,tileHeight=height/rows;
        float scale=(float)((tileHeight+tileWidth/tileAspect)*.5/lineHeight*overlap);
        if(!Float.isFinite(scale)||scale<=0||scale>32)return null;
        int argb=argb(t.getBackgroundColor());
        String text=" ".repeat(spaces);
        List<Tile> result=new ArrayList<>(cols*rows);
        for(int row=0;row<rows;row++)for(int col=0;col<cols;col++){
            double dx=-width*.5+(col+.5)*tileWidth;
            double dy=-height*.5+(row+anchor)*tileHeight;
            result.add(new Tile((float)(loc.getX()+center.x+x.x*dx+y.x*dy),
                (float)(loc.getY()+center.y+x.y*dx+y.y*dy),
                (float)(loc.getZ()+center.z+x.z*dx+y.z*dy),rx,ry,rz,scale,argb,text));
        }
        return new Geometry(List.copyOf(result),(float)(loc.getX()+center.x),(float)(loc.getY()+center.y),(float)(loc.getZ()+center.z),z.x,z.y,z.z,width*height);
    }
    private static java.lang.reflect.Method AS_ARGB;
    static{try{AS_ARGB=org.bukkit.Color.class.getMethod("asARGB");}catch(NoSuchMethodException e){AS_ARGB=null;}}
    /** Cor com alfa (1.20.5+); nas versões antigas o fundo é sempre opaco. */
    static int argb(org.bukkit.Color c){
        if(c==null)return 0;
        if(AS_ARGB!=null)try{return (Integer)AS_ARGB.invoke(c);}catch(Exception ignored){}
        return 0xFF000000|c.asRGB();
    }
    int dimension(View v)throws Exception{return ((Number)wire.r.call(wire.r.call(v.session,"getBedrockDimension"),"bedrockId")).intValue();}
    long next(View v)throws Exception{return ((Number)wire.r.call(wire.r.call(v.session,"getEntityCache"),"nextEntityId")).longValue();}
    @SuppressWarnings("unchecked") void send(View v,List<Object> shapes)throws Exception{
        for(int i=0;i<shapes.size();i+=128){
            Object p=wire.packet("DebugDrawerPacket");
            ((List<Object>)wire.r.call(p,"getShapes")).addAll(shapes.subList(i,Math.min(i+128,shapes.size())));
            wire.send(v.session,p);
        }
    }
    Object shape(long id,int dim,Tile t)throws Exception{
        Object s=wire.r.make(SHAPE+"DebugText");
        wire.set(s,"Id",id);wire.set(s,"Dimension",dim);
        wire.set(s,"Position",wire.vec(t.x,t.y,t.z));wire.set(s,"Rotation",wire.vec(t.rx,t.ry,t.rz));
        wire.set(s,"Scale",t.scale);wire.set(s,"Text",t.text);wire.set(s,"UseRotation",true);
        wire.set(s,"BackgroundColor",new Color(t.argb,true));wire.set(s,"DepthTest",true);
        wire.optional(s,"setShowBackface",true);
        wire.set(s,"MaximumRenderDistance",64f);
        return s;
    }
    void sync(View v,Map<UUID,Part> desired,int quota)throws Exception{
        if(!wire.ready(v.session)){v.pendingCount=1;return;}
        int dim=dimension(v);List<Object> changes=new ArrayList<>();
        for(UUID id:new ArrayList<>(v.sent.keySet())){
            Sent old=v.sent.get(id);Part part=desired.get(id);
            if(part==null){
                for(long shape:old.ids)changes.add(wire.r.make(SHAPE+"DebugShape",shape,dim));
                v.sent.remove(id);
            }
        }
        int updates=0,waiting=0;
        for(Part part:desired.values()){
            Sent old=v.sent.get(part.entity);
            if(old!=null&&old.tiles.equals(part.tiles))continue;
            if(updates+part.tiles.size()>quota){waiting+=part.tiles.size();continue;}
            updates+=part.tiles.size();
            List<Long> ids=new ArrayList<>();
            for(int i=0;i<part.tiles.size();i++){
                long id=old==null||i>=old.ids.size()?next(v):old.ids.get(i);ids.add(id);
                changes.add(shape(id,dim,part.tiles.get(i)));
            }
            if(old!=null)for(int i=part.tiles.size();i<old.ids.size();i++)changes.add(wire.r.make(SHAPE+"DebugShape",old.ids.get(i),dim));
            v.sent.put(part.entity,new Sent(part.tiles,List.copyOf(ids)));
        }
        send(v,changes);
        v.lastPackets=(changes.size()+127)/128;
        v.active=v.sent.values().stream().mapToInt(x->x.ids.size()).sum();v.pendingCount=waiting;
    }
    void clear(View v){
        try{
            if(wire.ready(v.session)){
                int dim=dimension(v);List<Object> changes=new ArrayList<>();
                for(Sent old:v.sent.values())for(long id:old.ids)changes.add(wire.r.make(SHAPE+"DebugShape",id,dim));
                send(v,changes);
            }
        }catch(Exception e){plugin.getLogger().log(Level.WARNING,"DBE pixel cleanup failed",e);}
        finally{v.sent.clear();}
    }
}
