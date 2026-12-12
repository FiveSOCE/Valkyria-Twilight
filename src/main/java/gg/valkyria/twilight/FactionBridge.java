package gg.valkyria.twilight;
import java.util.*;
import org.bukkit.Bukkit;
import org.bukkit.plugin.RegisteredServiceProvider;
final class FactionBridge {
    private RegisteredServiceProvider<?> registration(){
        for(Class<?> c:Bukkit.getServicesManager().getKnownServices())
            if(c.getName().equals("com.mira.factions.api.MiraFactionsApi"))return Bukkit.getServicesManager().getRegistration(c);
        return null;
    }
    boolean ready(){return registration()!=null;}
    boolean worldExcluded(String world){
        var r=registration();
        return world!=null&&!world.isBlank()&&r!=null
                &&r.getPlugin() instanceof org.bukkit.plugin.java.JavaPlugin plugin
                &&plugin.isEnabled()
                &&plugin.getConfig().getStringList("excluded-worlds").stream().anyMatch(world::equalsIgnoreCase);
    }
    boolean canFight(UUID first,UUID second){
        var r=registration();if(r==null)return false;
        try{
            var method=r.getService().getMethod("factionId",UUID.class);
            var a=(Optional<?>)method.invoke(r.getProvider(),first);
            var b=(Optional<?>)method.invoke(r.getProvider(),second);
            return a.isEmpty()||b.isEmpty()||!a.equals(b);
        }catch(ReflectiveOperationException|RuntimeException e){return false;}
    }
}
