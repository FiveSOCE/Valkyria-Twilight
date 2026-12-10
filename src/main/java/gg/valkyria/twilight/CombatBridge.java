package gg.valkyria.twilight;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.plugin.RegisteredServiceProvider;

/** Runtime service lookup without bundling a duplicate API class. Missing API fails closed. */
final class CombatBridge {
    private static final String API="com.mira.combattag.api.CombatTagApi";
    private RegisteredServiceProvider<?> registration(){
        for(Class<?> c:Bukkit.getServicesManager().getKnownServices())
            if(c.getName().equals(API))return Bukkit.getServicesManager().getRegistration(c);
        return null;
    }
    boolean ready(){return registration()!=null;}
    boolean tagged(UUID player){
        var r=registration();if(r==null)return true;
        try{return (boolean)r.getService().getMethod("inCombat",UUID.class).invoke(r.getProvider(),player);}
        catch(ReflectiveOperationException|RuntimeException e){return true;}
    }
    boolean clear(UUID player){
        var r=registration();if(r==null)return false;
        try{r.getService().getMethod("clear",UUID.class).invoke(r.getProvider(),player);return !tagged(player);}
        catch(ReflectiveOperationException|RuntimeException e){return false;}
    }
}
