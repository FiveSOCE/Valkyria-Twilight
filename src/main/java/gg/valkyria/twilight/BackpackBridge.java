package gg.valkyria.twilight;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.RegisteredServiceProvider;

final class BackpackBridge implements RewardDelivery.BackpackDeposit {
    private final TwilightPlugin plugin;
    BackpackBridge(TwilightPlugin plugin){this.plugin=plugin;}
    private RegisteredServiceProvider<?> registration(){
        for(Class<?> service:Bukkit.getServicesManager().getKnownServices())
            if(service.getName().equals("gg.mira.backpacks.MiraBackpacksPlugin$BackpacksApi"))return Bukkit.getServicesManager().getRegistration(service);
        return null;
    }
    boolean ready(){
        var r=registration();if(r==null)return false;
        try{r.getService().getMethod("depositWorn",Player.class,ItemStack.class);return true;}
        catch(NoSuchMethodException e){return false;}
    }
    @Override public ItemStack depositWorn(Player player,ItemStack reward){
        var r=registration();if(r==null)return reward;
        try{
            return (ItemStack)r.getService().getMethod("depositWorn",Player.class,ItemStack.class).invoke(r.getProvider(),player,reward);
        }catch(NoSuchMethodException|IllegalAccessException e){return reward;}
        catch(java.lang.reflect.InvocationTargetException e){
            // The owning API may have persisted a deposit before an unexpected exception.
            // Never retry the same item blindly.
            plugin.getLogger().severe("Backpack reward outcome uncertain for "+player.getUniqueId()+": "+e.getCause());
            throw new IllegalStateException("Uncertain backpack deposit",e.getCause());
        }
    }
}
