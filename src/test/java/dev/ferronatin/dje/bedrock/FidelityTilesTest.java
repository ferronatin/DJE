package dev.ferronatin.dje.bedrock;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class FidelityTilesTest {
    @Test void rotationCompactsTallStrip(){
        var p=FidelityTiles.plan(1.0/4.5,.5,.4,64,true);
        assertEquals(1,p.count());assertTrue(p.rotated());assertEquals(0,p.error(),1e-9);
    }
    @Test void noWorseThanBaseline(){
        for(double ratio:new double[]{.02,.07,.125,.2,.5,.75,1,1.3,2,4.5,12,80}){
            var old=CompactTiles.plan(ratio,1,.5,.4,64,true);
            double error=Math.abs(Math.log(ratio*old.rows()/old.cols()/old.aspect()));
            var p=FidelityTiles.plan(ratio,.5,.4,64,true);
            assertTrue(p.count()<=old.count());assertTrue(p.error()<=error+1e-9);
        }
    }
    @Test void cacheReusesIdenticalAspect(){
        var c=new FidelityTiles();assertSame(c.get(2,1,.5,.4,64,true),c.get(4,2,.5,.4,64,true));assertEquals(1,c.size());
    }
    @Test void rotationCanBeDisabled(){assertFalse(FidelityTiles.plan(.2,.5,.4,64,false).rotated());}
}
