package gg.valkyria.twilight;

import java.util.*;
import org.bukkit.Bukkit;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.RegisteredServiceProvider;

/** Use the owning plugin's factories, never fabricate signed item metadata. */
final class SuiteRewards {
    static RegisteredServiceProvider<?> service(String name){
        for(Class<?> c:Bukkit.getServicesManager().getKnownServices())
            if(c.getName().equals(name))return Bukkit.getServicesManager().getRegistration(c);
        return null;
    }
    static ItemStack create(Map<?,?> row){
        String kind=String.valueOf(row.get("factory"));
        String id=String.valueOf(row.get("id"));
        try{
            Object result;
            switch(kind){
                case "spawner" -> {
                    var r=service("com.mira.spawners.api.MiraSpawnersApi");
                    if(r==null)throw new IllegalStateException("Spawner API unavailable");
                    Object size=row.get("spawner-stack");
                    int units=size instanceof Number n?n.intValue():1;
                    int max=(int)r.getService().getMethod("maxSpawnerStack").invoke(r.getProvider());
                    if(units<1||units>max)throw new IllegalArgumentException("Invalid spawner stack");
                    result=r.getService().getMethod("createSpawner",EntityType.class,int.class).invoke(r.getProvider(),EntityType.valueOf(id.toUpperCase(Locale.ROOT)),units);
                }
                case "crate-key" -> {
                    var r=service("com.mira.crates.api.MiraCratesApi");
                    if(r==null)throw new IllegalStateException("Crate API unavailable");
                    result=r.getService().getMethod("createKey",String.class,int.class).invoke(r.getProvider(),id,1);
                    if(result instanceof Optional<?> o)result=o.orElse(null);
                }
                default -> throw new IllegalArgumentException("Unsupported reward factory "+kind);
            }
            if(!(result instanceof ItemStack item)||item.getType().isAir())throw new IllegalArgumentException("Reward factory returned no item: "+kind+"/"+id);
            return item.clone();
        }catch(ReflectiveOperationException e){throw new IllegalArgumentException("Reward factory failed: "+kind+"/"+id,e);}
    }
}
