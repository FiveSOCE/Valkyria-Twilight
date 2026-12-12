package gg.valkyria.twilight;

import java.util.*;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemStack;

/** Validated independent normal and elite loot tables. No fallback for disabled tables. */
final class ConfiguredLoot {
    record RewardItem(ItemStack item,boolean rare,Map<?,?> factory){}
    private final Map<String,LootTable<RewardItem>> tables=new HashMap<>();
    ConfiguredLoot(ConfigurationSection root) {
        if(root==null)return;
        for(int ring=1;ring<=3;ring++) for(String type:List.of("normal","elite")) {
            String key=ring+"."+type;
            ConfigurationSection table=root.getConfigurationSection(key);
            if(table==null||!table.getBoolean("enabled",true))continue;
            List<LootTable.Entry<RewardItem>> entries=new ArrayList<>();
            for(Map<?,?> row:table.getMapList("entries")) {
                Object item=row.get("item");
                ItemStack stack;
                if(row.containsKey("factory")){
                    String factory=String.valueOf(row.get("factory"));
                    if(factory.equals("booster")&&ring<3)throw new IllegalArgumentException("Booster rewards require ring 3");
                    if((factory.equals("custom-item")||factory.equals("crate-key"))&&ring<2)throw new IllegalArgumentException("Custom equipment and keys require ring 2 or higher");
                    stack=SuiteRewards.preview(row);
                }
                else if(item instanceof ItemStack s){
                    if(s.hasItemMeta()&&s.getItemMeta().getPersistentDataContainer().getKeys().stream().anyMatch(k->k.getNamespace().equals("miraitems")&&k.getKey().startsWith("twilight_")))throw new IllegalArgumentException("Twilight tools require a custom-item factory, not a stored issued item");
                    stack=s.clone();
                }
                else {
                    Material material=Material.matchMaterial(String.valueOf(row.get("material")));
                    if(material==null||material.isAir()||!material.isItem())throw new IllegalArgumentException("Invalid material in "+key);
                    stack=new ItemStack(material);
                }
                if(stack.getType().isAir())throw new IllegalArgumentException("Air reward in "+key);
                int min=integer(row,"min",1),max=integer(row,"max",min);
                if(row.containsKey("factory")&&(min!=1||max!=1))throw new IllegalArgumentException("Factory rewards must have min=max=1");
                if(max>stack.getMaxStackSize())throw new IllegalArgumentException("Reward exceeds stack size in "+key);
                entries.add(new LootTable.Entry<>(new RewardItem(stack,Boolean.TRUE.equals(row.get("rare")),row.containsKey("factory")?Map.copyOf(row):null),number(row,"weight",1),min,max));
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
    RewardItem roll(int ring,boolean elite,java.util.random.RandomGenerator random,org.bukkit.entity.Player player) {
        var table=tables.get(ring+"."+(elite?"elite":"normal"));
        if(table==null)throw new IllegalStateException("Disabled loot table");
        var reward=table.roll(random);
        ItemStack stack=reward.value().factory()==null?reward.value().item().clone():SuiteRewards.create(reward.value().factory(),player);
        if(reward.value().factory()==null)stack.setAmount(reward.amount());return new RewardItem(stack,reward.value().rare(),null);
    }
}
