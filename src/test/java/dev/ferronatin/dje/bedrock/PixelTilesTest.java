package dev.ferronatin.dje.bedrock;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class PixelTilesTest {
 @Test void nativeRatioUsesOneTile(){var g=PixelTiles.plan(.125,.25,.5,64);assertEquals(1,g.cols());assertEquals(1,g.rows());}
 @Test void wideRectangleUsesColumns(){var g=PixelTiles.plan(1,.25,.5,64);assertEquals(8,g.cols());assertEquals(1,g.rows());}
 @Test void tallRectangleUsesRows(){var g=PixelTiles.plan(.125,1,.5,64);assertEquals(1,g.cols());assertEquals(4,g.rows());}
 @Test void budgetRespected(){var g=PixelTiles.plan(100,.001,.5,32);assertTrue(g.cols()*g.rows()<=32);}
 @Test void rejectsInvalid(){assertThrows(IllegalArgumentException.class,()->PixelTiles.plan(0,1,.5,64));}
}
