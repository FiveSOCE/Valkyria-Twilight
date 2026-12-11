package gg.valkyria.twilight;
import java.util.*;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
final class CoreBridge {
    private final TwilightPlugin plugin;
    CoreBridge(TwilightPlugin plugin){this.plugin=plugin;}
    org.bukkit.Location spawn(){
        try{
            var owner=SuiteRewards.owner("ValkyriaCore");
            Object result=owner.getClass().getMethod("configuredSpawn").invoke(owner);
            if(result instanceof org.bukkit.Location l&&l.getWorld()!=null&&!plugin.inWorld(l))return l.clone();
        }catch(ReflectiveOperationException|RuntimeException e){plugin.getLogger().fine("Shared spawn unavailable: "+e.getMessage());}
        return null;
    }
    boolean ready(){return SuiteRewards.service("com.mira.core.api.MiraCore")!=null;}
    void audit(String action,CommandSender actor,String target,String message,Map<String,String> metadata){
        var r=SuiteRewards.service("com.mira.core.api.MiraCore");
        if(r==null){plugin.getLogger().warning("Core audit unavailable: "+action+" "+target);return;}
        try{
            Object audit=r.getService().getMethod("audit").invoke(r.getProvider());
            Class<?> type=r.getService().getMethod("audit").getReturnType();
            type.getMethod("record",String.class,String.class,UUID.class,String.class,String.class,String.class,Map.class)
                .invoke(audit,"ValkyriaTwilight",action,actor instanceof Player p?p.getUniqueId():null,actor.getName(),target,message,Map.copyOf(metadata));
        }catch(ReflectiveOperationException|RuntimeException e){plugin.getLogger().warning("Core audit failed: "+action+" "+e.getMessage());}
    }
}
