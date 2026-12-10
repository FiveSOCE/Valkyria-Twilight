package gg.valkyria.twilight;

import java.util.List;
import java.util.random.RandomGenerator;

/** Exactly one weighted selection per roll; empty tables cannot be rolled. */
public final class LootTable<T> {
    public record Entry<T>(T value, double weight, int min, int max) {
        public Entry {
            if(value==null || !Double.isFinite(weight) || weight<=0 || min<1 || max<min || max>100000)
                throw new IllegalArgumentException("Invalid reward");
        }
    }
    public record Reward<T>(T value, int amount) {}
    private final List<Entry<T>> entries;
    private final double total;
    public LootTable(List<Entry<T>> entries) {
        this.entries=List.copyOf(entries);
        this.total=this.entries.stream().mapToDouble(Entry::weight).sum();
        if(!Double.isFinite(total)) throw new IllegalArgumentException("Invalid total weight");
    }
    public boolean isEmpty(){return entries.isEmpty();}
    public Reward<T> roll(RandomGenerator random) {
        if(isEmpty()) throw new IllegalStateException("Empty loot table");
        double draw=random.nextDouble(total);
        for(var entry:entries) {
            draw-=entry.weight();
            if(draw<0) return reward(entry,random);
        }
        return reward(entries.getLast(),random);
    }
    private Reward<T> reward(Entry<T> entry,RandomGenerator random) {
        return new Reward<>(entry.value(),random.nextInt(entry.min(),entry.max()+1));
    }
}
