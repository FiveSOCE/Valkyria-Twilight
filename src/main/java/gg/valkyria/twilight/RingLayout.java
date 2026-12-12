package gg.valkyria.twilight;

import java.util.List;

/** Horizontal circular zones. -1 outside, 1-3 combat rings; sanctuary is separate. */
public final class RingLayout {
    private final double x, z;
    private final double[] radii;
    public RingLayout(double x, double z, List<? extends Number> values) {
        if (!Double.isFinite(x) || !Double.isFinite(z) || values.size() != 3) throw new IllegalArgumentException("Invalid center/radii");
        this.x=x; this.z=z; this.radii=new double[3];
        double last=0;
        for(int i=0;i<3;i++) {
            double r=values.get(i).doubleValue();
            if(!Double.isFinite(r)||r<=last||r>100000) throw new IllegalArgumentException("Radii must strictly increase");
            radii[i]=r; last=r;
        }
    }
    public int ring(double px,double pz) {
        if(!Double.isFinite(px)||!Double.isFinite(pz)) return -1;
        double d=Math.hypot(px-x,pz-z);
        for(int i=0;i<3;i++) if(d<=radii[i]) return i+1;
        return -1;
    }
    public static boolean pvp(int ring) { return ring==2||ring==3; }
}
