package gg.valkyria.twilight;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class RingLayoutTest {
 @Test void boundaries() {
  var r=new RingLayout(0,0,List.of(75,150,250));
  assertEquals(1,r.ring(0,0)); assertEquals(1,r.ring(75,0));
  assertEquals(2,r.ring(75.01,0)); assertEquals(2,r.ring(150,0));
  assertEquals(3,r.ring(150.01,0)); assertEquals(3,r.ring(250,0));
  assertEquals(-1,r.ring(250.01,0)); assertEquals(-1,r.ring(200,200));
 }
 @Test void shiftedCenter(){assertEquals(1,new RingLayout(1000,-500,List.of(75,150,250)).ring(1000,-500));}
 @Test void pvp(){assertFalse(RingLayout.pvp(0));assertFalse(RingLayout.pvp(1));assertTrue(RingLayout.pvp(2));assertTrue(RingLayout.pvp(3));}
 @Test void invalidRadii(){assertThrows(IllegalArgumentException.class,()->new RingLayout(0,0,List.of(75,75,250)));}
}
