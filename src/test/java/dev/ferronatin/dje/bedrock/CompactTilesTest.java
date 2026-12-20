package dev.ferronatin.dje.bedrock;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class CompactTilesTest {
 @Test void wideStripUsesOneShape(){var p=CompactTiles.plan(.45,.1,.5,.4,16,true);assertEquals(1,p.count());assertEquals(11,p.spaces());}
 @Test void nativeAspectUsesOneSpace(){var p=CompactTiles.plan(.125,.25,.5,.4,16,true);assertEquals(1,p.count());assertEquals(1,p.spaces());}
 @Test void originalModeMatchesPlanner(){var p=CompactTiles.plan(1,.25,.5,.4,64,false);assertEquals(8,p.count());assertEquals(1,p.spaces());}
 @Test void bounded(){var p=CompactTiles.plan(.001,100,.5,.4,16,true);assertTrue(p.count()<=16);}
}
