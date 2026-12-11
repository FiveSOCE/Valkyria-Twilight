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
        try{r.getService().getMethod("depositWorn",Player.class,ItemStack.class);r.getService().getMethod("drainOnDeath",Player.class);r.getService().getMethod("drainEscrowOnDeath",ItemStack[].class);return true;}
        catch(NoSuchMethodException e){return false;}
    }
    java.util.List<ItemStack> drain(Player player){
        var r=registration();
        if(r==null){plugin.getLogger().severe("Backpack service missing at Twilight death");return java.util.List.of();}
        try{
            Object result=r.getService().getMethod("drainOnDeath",Player.class).invoke(r.getProvider(),player);
            if(!(result instanceof java.util.List<?> list))throw new IllegalStateException("Invalid drain result");
            return list.stream().map(ItemStack.class::cast).toList();
        }catch(ReflectiveOperationException|RuntimeException e){plugin.getLogger().severe("Backpack drain failed for "+player.getUniqueId()+": "+e);return java.util.List.of();}
    }
    java.util.List<ItemStack> drainEscrow(ItemStack[] escrow){
        var r=registration();if(!ready()||r==null)throw new IllegalStateException("Backpack escrow API unavailable");
        try{
            Object result=r.getService().getMethod("drainEscrowOnDeath",ItemStack[].class).invoke(r.getProvider(),(Object)escrow);
            if(!(result instanceof java.util.List<?> list))throw new IllegalStateException("Invalid escrow result");
            return list.stream().map(ItemStack.class::cast).toList();
        }catch(ReflectiveOperationException e){throw new IllegalStateException("Escrow drain failed",e);}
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
