package gg.valkyria.twilight;

/** Pure difficulty scaling, independent of server internals. */
public record MobStats(double health,double damage,double speed,int xp) {
    public MobStats {
        if(!Double.isFinite(health)||health<=0||!Double.isFinite(damage)||damage<0||!Double.isFinite(speed)||speed<=0||xp<0)
            throw new IllegalArgumentException("Invalid mob stats");
    }
    public record Multipliers(double health,double damage,double speed,double xp) {
        public Multipliers {
            for(double v:new double[]{health,damage,speed,xp})
                if(!Double.isFinite(v)||v<=0) throw new IllegalArgumentException("Invalid multiplier");
        }
    }
    public MobStats scale(Multipliers ring,Multipliers elite) {
        double experience=xp*ring.xp()*elite.xp();
        if(!Double.isFinite(experience)||experience>Integer.MAX_VALUE) throw new IllegalArgumentException("XP overflow");
        return new MobStats(health*ring.health()*elite.health(),damage*ring.damage()*elite.damage(),
                speed*ring.speed()*elite.speed(),(int)Math.round(experience));
    }
}
