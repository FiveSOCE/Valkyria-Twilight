package gg.valkyria.twilight;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class MobStatsTest {
 @Test void eliteGuardian(){var s=new MobStats(100,10,.18,40).scale(new MobStats.Multipliers(3,2.5,1.15,4),new MobStats.Multipliers(2,1.75,1.15,2.75));assertEquals(600,s.health());assertEquals(43.75,s.damage());assertEquals(440,s.xp());}
 @Test void eliteBerserker(){var s=new MobStats(80,12,.28,50).scale(new MobStats.Multipliers(3,2.5,1.15,4),new MobStats.Multipliers(2,1.75,1.15,2.75));assertEquals(52.5,s.damage());assertEquals(550,s.xp());}
}
