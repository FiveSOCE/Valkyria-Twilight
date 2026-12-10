package gg.valkyria.twilight;
import java.util.*;
final class DiscordBridge {
    private final TwilightPlugin plugin;
    DiscordBridge(TwilightPlugin plugin){this.plugin=plugin;}
    void publish(String title,Map<String,String> fields){
        var service=SuiteRewards.service("gg.valkyria.discord.DiscordApi");
        if(service==null)return;
        try{service.getService().getMethod("publish",String.class,String.class,Map.class).invoke(service.getProvider(),plugin.getConfig().getString("discord.route","events"),title,Map.copyOf(fields));}
        catch(ReflectiveOperationException|RuntimeException e){plugin.getLogger().warning("Twilight Discord notification failed: "+e.getMessage());}
    }
}
