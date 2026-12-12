package gg.valkyria.twilight;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.inventory.ItemStack;
import java.util.*;

final class DeathPolicy implements Listener {
    private final TwilightPlugin plugin;
    private final BackpackBridge backpacks;
    private final NamespacedKey respawn;
    DeathPolicy(TwilightPlugin plugin,BackpackBridge backpacks){
        this.plugin=plugin;this.backpacks=backpacks;respawn=new NamespacedKey(plugin,"twilight_respawn");
    }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void death(PlayerDeathEvent e){
        Player p=e.getEntity();if(!plugin.inWorld(p.getLocation()))return;
        plugin.statistics().record(p,Map.of("deaths",1L));
        Player killer=p.getKiller();
        if(killer!=null&&!killer.getUniqueId().equals(p.getUniqueId())&&RingLayout.pvp(plugin.ring(killer.getLocation()))&&RingLayout.pvp(plugin.ring(p.getLocation())))plugin.statistics().record(killer,Map.of("player_kills",1L));
        var items=backpacks.drain(p);
        if(e.getKeepInventory()){
            e.getDrops().clear();
            for(ItemStack item:p.getInventory().getContents())if(item!=null&&!item.getType().isAir())e.getDrops().add(item.clone());
        }
        e.setKeepInventory(false);e.setKeepLevel(false);
        e.setNewLevel(0);e.setNewExp(0);e.setNewTotalExp(0);
        e.getDrops().addAll(items);
        p.getPersistentDataContainer().set(respawn,PersistentDataType.BYTE,(byte)1);
    }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void respawn(PlayerRespawnEvent e){
        Player p=e.getPlayer();if(!p.getPersistentDataContainer().has(respawn,PersistentDataType.BYTE)&&!plugin.inWorld(p.getLocation()))return;
        Location exit=plugin.travel().exit();
        if(exit==null||plugin.inWorld(exit)){Location fallback=e.getRespawnLocation();exit=plugin.inWorld(fallback)?null:fallback;}
        if(exit==null)exit=Bukkit.getWorlds().stream().map(World::getSpawnLocation).filter(l->!plugin.inWorld(l)).findFirst().orElse(null);
        if(exit==null){plugin.getLogger().severe("No outside Twilight respawn world");return;}
        e.setRespawnLocation(exit);
        p.getPersistentDataContainer().remove(respawn);
    }
}
