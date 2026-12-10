package gg.valkyria.twilight;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class LootTableTest {
 @Test void guaranteedReward(){var t=new LootTable<>(List.of(new LootTable.Entry<>("diamond",1,2,4)));var r=new Random(42);for(int i=0;i<100;i++){var x=t.roll(r);assertEquals("diamond",x.value());assertTrue(x.amount()>=2&&x.amount()<=4);}}
 @Test void emptyBlocked(){var t=new LootTable<String>(List.of());assertTrue(t.isEmpty());assertThrows(IllegalStateException.class,()->t.roll(new Random()));}
 @Test void rejectsInvalidWeights(){assertThrows(IllegalArgumentException.class,()->new LootTable.Entry<>("x",Double.NaN,1,1));}
 @Test void weightedSelection(){var t=new LootTable<>(List.of(new LootTable.Entry<>("common",99,1,1),new LootTable.Entry<>("rare",1,1,1)));var r=new Random(7);int rare=0;for(int i=0;i<10000;i++)if(t.roll(r).value().equals("rare"))rare++;assertTrue(rare>60&&rare<140);}
}
