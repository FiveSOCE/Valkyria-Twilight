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
    static org.bukkit.plugin.Plugin owner(String name){
        var plugin=Bukkit.getPluginManager().getPlugin(name);
        if(plugin==null||!plugin.isEnabled())throw new IllegalStateException(name+" unavailable");
        return plugin;
    }
    static Object invoke(Object target,String name,Class<?>[] types,Object... args)throws ReflectiveOperationException{
        return target.getClass().getMethod(name,types).invoke(target,args);
    }
    static long positiveLong(Map<?,?> row,String field,long max){
        Object raw=row.get(field);
        if(!(raw instanceof Number n)||!Double.isFinite(n.doubleValue())||n.doubleValue()!=Math.rint(n.doubleValue())||n.doubleValue()<1||n.doubleValue()>max)throw new IllegalArgumentException("Invalid "+field);
        return n.longValue();
    }
    private static double boosterMultiplier(Map<?,?> row){
        if(!(row.get("multiplier") instanceof Number n)||!Double.isFinite(n.doubleValue())||n.doubleValue()<=1)throw new IllegalArgumentException("Invalid booster multiplier");
        return n.doubleValue();
    }
    static ItemStack preview(Map<?,?> row){
        String kind=String.valueOf(row.get("factory"));String id=String.valueOf(row.get("id"));
        try{
            org.bukkit.Material material;
            switch(kind){
                case "custom-item" -> {
                    // Items registers its API in Core, so use the owning plugin's public API if Bukkit registration is absent.
                    Object api=itemsApi();
                    if(!Boolean.TRUE.equals(invoke(api,"validTwilightReward",new Class<?>[]{String.class},id)))throw new IllegalArgumentException("Unavailable custom item "+id);
                    Object info=((Optional<?>)invoke(api,"item",new Class<?>[]{String.class},id)).orElseThrow();
                    material=org.bukkit.Material.valueOf(String.valueOf(invoke(info,"material",new Class<?>[]{})));
                }
                case "unopened-rune" -> {
                    positiveLong(row,"level",3);
                    owner("ValkyriaEnchantments").getClass().getMethod("createUnopenedRune",int.class);
                    material=org.bukkit.Material.BOOK;
                }
                case "rune" -> {
                    int level=(int)positiveLong(row,"level",100);
                    if(!Boolean.TRUE.equals(invoke(owner("ValkyriaEnchantments"),"validTwilightRune",new Class<?>[]{String.class,int.class},id,level)))throw new IllegalArgumentException("Unavailable rune "+id);
                    material=org.bukkit.Material.PAPER;
                }
                case "booster" -> {
                    double multiplier=boosterMultiplier(row);long seconds=positiveLong(row,"seconds",604800);
                    if(!Boolean.TRUE.equals(invoke(owner("ValkyriaBoosters"),"validTwilightBooster",new Class<?>[]{String.class,double.class,long.class},id,multiplier,seconds)))throw new IllegalArgumentException("Invalid booster reward");
                    material=org.bukkit.Material.PAPER;
                }
                case "money-note" -> {positiveLong(row,"value",1_000_000_000_000L);owner("ValkyriaWithdraw").getClass().getMethod("createTwilightMoneyReward",double.class);material=org.bukkit.Material.PAPER;}
                case "xp-voucher" -> {positiveLong(row,"value",10000);owner("ValkyriaWithdraw").getClass().getMethod("createTwilightXpReward",long.class);material=org.bukkit.Material.EXPERIENCE_BOTTLE;}
                case "spawner" -> {
                    Object api=spawnersApi();
                    EntityType.valueOf(id.toUpperCase(Locale.ROOT));
                    int max=(int)spawnerInvoke(api,"maxSpawnerStack",new Class<?>[]{});
                    if(row.containsKey("spawner-stack"))positiveLong(row,"spawner-stack",max);
                    material=org.bukkit.Material.SPAWNER;
                }
                case "crate-key" -> {
                    var r=service("com.mira.crates.api.MiraCratesApi");if(r==null)throw new IllegalStateException("Crate API unavailable");
                    if(!((Set<?>)r.getService().getMethod("keyIds").invoke(r.getProvider())).contains(id))throw new IllegalArgumentException("Unknown crate key "+id);
                    material=org.bukkit.Material.TRIPWIRE_HOOK;
                }
                default -> throw new IllegalArgumentException("Unknown factory "+kind);
            }
            ItemStack preview=new ItemStack(material);var meta=preview.getItemMeta();
            meta.displayName(net.kyori.adventure.text.Component.text(kind+" | "+(row.containsKey("id")?id:String.valueOf(row.get("value")))));preview.setItemMeta(meta);return preview;
        }catch(ReflectiveOperationException e){throw new IllegalArgumentException("Factory validation failed: "+kind,e);}
    }
    private static Object spawnersApi()throws ReflectiveOperationException{
        String name="com.mira.spawners.api.MiraSpawnersApi";
        var registration=service(name);
        if(registration!=null)return registration.getProvider();
        var core=service("com.mira.core.api.MiraCore");
        if(core==null)throw new IllegalStateException("Core unavailable");
        Object registry=core.getService().getMethod("services").invoke(core.getProvider());
        Class<?> type=Class.forName(name,false,owner("ValkyriaSpawners").getClass().getClassLoader());
        Object result=invoke(registry,"get",new Class<?>[]{Class.class},type);
        if(result instanceof Optional<?> o)return o.orElseThrow(()->new IllegalStateException("Spawner API unavailable"));
        if(result==null)throw new IllegalStateException("Spawner API unavailable");
        return result;
    }
    private static Object spawnerInvoke(Object api,String name,Class<?>[] types,Object... args)throws ReflectiveOperationException{
        Class<?> type=Class.forName("com.mira.spawners.api.MiraSpawnersApi",false,owner("ValkyriaSpawners").getClass().getClassLoader());
        return type.getMethod(name,types).invoke(api,args);
    }
    static Object itemsApi()throws ReflectiveOperationException{
        var r=service("com.mira.items.api.MiraItemsApi");if(r!=null)return r.getProvider();
        var core=service("com.mira.core.api.MiraCore");if(core==null)throw new IllegalStateException("Core unavailable");
        Object registry=core.getService().getMethod("services").invoke(core.getProvider());
        Class<?> type=Class.forName("com.mira.items.api.MiraItemsApi",false,owner("ValkyriaItems").getClass().getClassLoader());
        Object result=invoke(registry,"get",new Class<?>[]{Class.class},type);
        return result instanceof Optional<?> o?o.orElseThrow():Objects.requireNonNull(result);
    }
    static ItemStack create(Map<?,?> row,org.bukkit.entity.Player player){
        String kind=String.valueOf(row.get("factory"));
        String id=String.valueOf(row.get("id"));
        try{
            Object result;
            switch(kind){
                case "custom-item" -> result=invoke(itemsApi(),"issueTwilightReward",new Class<?>[]{org.bukkit.entity.Player.class,String.class},player,id);
                case "unopened-rune" -> result=invoke(owner("ValkyriaEnchantments"),"createUnopenedRune",new Class<?>[]{int.class},(int)positiveLong(row,"level",3));
                case "rune" -> result=invoke(owner("ValkyriaEnchantments"),"createTwilightRune",new Class<?>[]{String.class,int.class},id,(int)positiveLong(row,"level",100));
                case "booster" -> result=invoke(owner("ValkyriaBoosters"),"createTwilightBooster",new Class<?>[]{String.class,double.class,long.class},id,boosterMultiplier(row),positiveLong(row,"seconds",604800));
                case "money-note" -> result=invoke(owner("ValkyriaWithdraw"),"createTwilightMoneyReward",new Class<?>[]{double.class},(double)positiveLong(row,"value",1_000_000_000_000L));
                case "xp-voucher" -> result=invoke(owner("ValkyriaWithdraw"),"createTwilightXpReward",new Class<?>[]{long.class},positiveLong(row,"value",10000));
                case "spawner" -> {
                    Object api=spawnersApi();
                    int max=(int)spawnerInvoke(api,"maxSpawnerStack",new Class<?>[]{});
                    int units=row.containsKey("spawner-stack")?(int)positiveLong(row,"spawner-stack",max):1;
                    result=spawnerInvoke(api,"createSpawner",new Class<?>[]{EntityType.class,int.class},EntityType.valueOf(id.toUpperCase(Locale.ROOT)),units);
                }
                case "crate-key" -> {
                    var r=service("com.mira.crates.api.MiraCratesApi");
                    if(r==null)throw new IllegalStateException("Crate API unavailable");
                    result=r.getService().getMethod("createKey",String.class,int.class).invoke(r.getProvider(),id,1);
                    if(result instanceof Optional<?> o)result=o.orElse(null);
                }
                default -> throw new IllegalArgumentException("Unsupported reward factory "+kind);
            }
            if(result instanceof Optional<?> optional)result=optional.orElse(null);
            if(!(result instanceof ItemStack item)||item.getType().isAir())throw new IllegalArgumentException("Reward factory returned no item: "+kind+"/"+id);
            return item.clone();
        }catch(ReflectiveOperationException e){throw new IllegalArgumentException("Reward factory failed: "+kind+"/"+id,e);}
    }
}
