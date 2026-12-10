package gg.valkyria.twilight;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class RingLayoutTest {
 @Test void boundaries() {
  var r=new RingLayout(0,0,List.of(100,300,550,900,1300));
  assertEquals(0,r.ring(100,0)); assertEquals(1,r.ring(100.01,0));
  assertEquals(2,r.ring(550,0)); assertEquals(3,r.ring(550.01,0));
  assertEquals(4,r.ring(1300,0)); assertEquals(-1,r.ring(1300.01,0));
  assertEquals(-1,r.ring(1000,1000)); assertEquals(1,r.ring(-200,0));
 }
 @Test void shiftedCenter() { assertEquals(0,new RingLayout(1000,-500,List.of(100,300,550,900,1300)).ring(1000,-500)); }
 @Test void invalidRadii() { assertThrows(IllegalArgumentException.class,()->new RingLayout(0,0,List.of(100,100,550,900,1300))); }
}
