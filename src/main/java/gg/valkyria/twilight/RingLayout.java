package gg.valkyria.twilight;

import java.util.List;

/** Horizontal circular zones. -1 outside, 0 sanctuary, 1-4 combat rings. */
public final class RingLayout {
    private final double x, z;
    private final double[] radii;
    public RingLayout(double x, double z, List<? extends Number> values) {
        if (!Double.isFinite(x) || !Double.isFinite(z) || values.size() != 5) throw new IllegalArgumentException("Invalid center/radii");
        this.x=x; this.z=z; this.radii=new double[5];
        double last=0;
        for(int i=0;i<5;i++) {
            double r=values.get(i).doubleValue();
            if(!Double.isFinite(r)||r<=last||r>100000) throw new IllegalArgumentException("Radii must strictly increase");
            radii[i]=r; last=r;
        }
    }
    public int ring(double px,double pz) {
        if(!Double.isFinite(px)||!Double.isFinite(pz)) return -1;
        double d=Math.hypot(px-x,pz-z);
        for(int i=0;i<5;i++) if(d<=radii[i]) return i;
        return -1;
    }
    public static boolean pvp(int ring) { return ring==3||ring==4; }
}
