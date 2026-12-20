package dev.ferronatin.dje.bedrock;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class ColliderBoundsTest {
 @Test void fractionalBounds(){var b=ColliderBounds.of(1,2,10,20,30,10.125,20.125,30.125,.125f);assertEquals(.125f,b.width());assertEquals(.125f,b.height());assertEquals(10.0625,b.x());assertEquals(.0625f,b.seatY(20));}
 @Test void seatRelativeToCarrier(){var b=ColliderBounds.of(1,2,10,20,30,10.5,20.5,30.5,.5f);assertArrayEquals(new float[]{.25f,.25f,.25f},b.seat(10,20,30,0),1e-6f);}
 @Test void yawCorrection(){var b=ColliderBounds.of(1,2,10,20,30,10.5,20.5,30.5,.5f);assertArrayEquals(new float[]{.25f,.25f,-.25f},b.seat(10,20,30,90),1e-6f);}
 @Test void invalidBox(){assertThrows(IllegalArgumentException.class,()->ColliderBounds.of(1,2,0,0,0,0,0,0,1));}
}
