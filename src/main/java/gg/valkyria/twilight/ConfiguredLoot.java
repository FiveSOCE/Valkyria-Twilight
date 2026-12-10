package gg.valkyria.twilight;

import java.util.*;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemStack;

/** Validated independent normal and elite loot tables. No fallback for disabled tables. */
final class ConfiguredLoot {
    record RewardItem(ItemStack item,boolean rare){}
    private final Map<String,LootTable<RewardItem>> tables=new HashMap<>();
    ConfiguredLoot(ConfigurationSection root) {
        if(root==null)return;
        for(int ring=1;ring<=4;ring++) for(String type:List.of("normal","elite")) {
            String key=ring+"."+type;
            ConfigurationSection table=root.getConfigurationSection(key);
            if(table==null||!table.getBoolean("enabled",true))continue;
            List<LootTable.Entry<RewardItem>> entries=new ArrayList<>();
            for(Map<?,?> row:table.getMapList("entries")) {
                Object item=row.get("item");
                ItemStack stack;
                if(row.containsKey("factory"))stack=SuiteRewards.create(row);
                else if(item instanceof ItemStack s)stack=s.clone();
                else {
                    Material material=Material.matchMaterial(String.valueOf(row.get("material")));
                    if(material==null||material.isAir()||!material.isItem())throw new IllegalArgumentException("Invalid material in "+key);
                    stack=new ItemStack(material);
                }
                if(stack.getType().isAir())throw new IllegalArgumentException("Air reward in "+key);
                int min=integer(row,"min",1),max=integer(row,"max",min);
                if(max>stack.getMaxStackSize())throw new IllegalArgumentException("Reward exceeds stack size in "+key);
                entries.add(new LootTable.Entry<>(new RewardItem(stack,Boolean.TRUE.equals(row.get("rare"))),number(row,"weight",1),min,max));
            }
            var loot=new LootTable<>(entries);
            if(!loot.isEmpty())tables.put(key,loot);
        }
    }
    private static double number(Map<?,?> row,String k,double fallback){
        Object v=row.get(k);return v==null?fallback:((Number)v).doubleValue();
    }
    private static int integer(Map<?,?> row,String k,int fallback){
        double v=number(row,k,fallback);
        if(!Double.isFinite(v)||v!=Math.rint(v)||v>Integer.MAX_VALUE||v<Integer.MIN_VALUE)throw new IllegalArgumentException("Invalid quantity");
        return (int)v;
    }
    boolean available(int ring,boolean elite){return tables.containsKey(ring+"."+(elite?"elite":"normal"));}
    RewardItem roll(int ring,boolean elite,java.util.random.RandomGenerator random) {
        var table=tables.get(ring+"."+(elite?"elite":"normal"));
        if(table==null)throw new IllegalStateException("Disabled loot table");
        var reward=table.roll(random);
        ItemStack stack=reward.value().item().clone();stack.setAmount(reward.amount());return new RewardItem(stack,reward.value().rare());
    }
}
