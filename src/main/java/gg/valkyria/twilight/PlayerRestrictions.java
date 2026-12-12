package gg.valkyria.twilight;
import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.event.entity.EntityDamageEvent;
import net.kyori.adventure.text.Component;

final class PlayerRestrictions implements Listener {
    private final TwilightPlugin plugin;
    private final Set<UUID> dropping=new HashSet<>();
    private final Map<UUID,Integer> lastRing=new HashMap<>();
    private static final Set<String> ALLOWED=Set.of("twilight","tz","backpack","fix","repair","feed","msg","tell","w","r","reply","f","factions","balance","bal","rules");
    PlayerRestrictions(TwilightPlugin plugin){this.plugin=plugin;}
    private boolean restricted(Player p){return plugin.inWorld(p.getLocation())&&!p.hasPermission("valkyriatwilight.bypass");}
    void tick(){
        Set<UUID> present=new HashSet<>();
        for(Player p:Bukkit.getOnlinePlayers()){
            if(!plugin.inWorld(p.getLocation()))continue;
            present.add(p.getUniqueId());
            if(restricted(p)){
                if(p.isFlying())p.setFlying(false);
                if(p.getAllowFlight())p.setAllowFlight(false);
                if(p.isGliding())p.setGliding(false);
            }
            int ring=plugin.ring(p.getLocation());
            String label=ring==0?"Sanctuary":ring<0?"Outside boundary":"Ring "+ring+(RingLayout.pvp(ring)?" | PvPvE":" | PvE");
            p.sendActionBar(net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection().deserialize(plugin.message("ring-actionbar","&5&lTwilight &8| &f{ring}",Map.of("ring",label))));
            Integer before=lastRing.put(p.getUniqueId(),ring);
            if(before!=null&&before!=ring)p.sendMessage(plugin.message("ring-enter","&5&lValkyria &8>> &7You have entered &5{ring}&7.",Map.of("ring",label)));
        }
        lastRing.keySet().retainAll(present);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void command(PlayerCommandPreprocessEvent e){
        if(!restricted(e.getPlayer()))return;
        String[] tokens=e.getMessage().substring(1).trim().toLowerCase(Locale.ROOT).split("\\s+");
        String root=tokens[0];
        if(root.contains(":")){e.setCancelled(true);return;}
        var registered=Bukkit.getPluginCommand(root);
        String canonical=registered==null?root:registered.getName().toLowerCase(Locale.ROOT);
        boolean allowed=ALLOWED.contains(root)&&ALLOWED.contains(canonical);
        if(registered!=null&&registered.getPlugin().getName().equalsIgnoreCase("ValkyriaFactions")
                &&Set.of("f","faction","factions").contains(root))allowed=true;
        if(canonical.equals("backpack")&&tokens.length>1)allowed=false;
        if(!allowed){e.setCancelled(true);e.getPlayer().sendMessage(plugin.message("restricted-command","That command is unavailable in Twilight."));}
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void drop(PlayerMoveEvent e){
        if(e.getTo()==null)return;
        UUID id=e.getPlayer().getUniqueId();
        if(e instanceof PlayerTeleportEvent){dropping.remove(id);return;}
        int from=plugin.ring(e.getFrom()),to=plugin.ring(e.getTo());
        if(from==0&&to==1)dropping.add(id);
        else if(to!=1)dropping.remove(id);
        // Ground state during move events can precede the landing damage event.
        // Expire unused protection on the next tick, after landing is processed.
        if(to==1&&dropping.contains(id)&&e.getPlayer().isOnGround()){
            Bukkit.getScheduler().runTask(plugin,()->{
                if(e.getPlayer().isOnGround())dropping.remove(id);
            });
        }
    }
    @EventHandler public void quit(PlayerQuitEvent e){dropping.remove(e.getPlayer().getUniqueId());}
    @EventHandler public void death(org.bukkit.event.entity.PlayerDeathEvent e){dropping.remove(e.getEntity().getUniqueId());}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void sanctuary(EntityDamageEvent e){
        if(e.getEntity() instanceof Player player){if(plugin.ring(player.getLocation())==0)e.setCancelled(true);else if(e.getCause()==EntityDamageEvent.DamageCause.FALL&&plugin.ring(player.getLocation())==1&&dropping.remove(player.getUniqueId()))e.setCancelled(true);}
    }
}
