package gg.valkyria.twilight;
import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.scheduler.BukkitTask;

final class TravelService implements Listener {
    private final TwilightPlugin plugin;
    private final CombatBridge combat;
    private final Map<UUID,Location> authorized=new HashMap<>();
    private final Map<UUID,BukkitTask> pending=new HashMap<>();
    private final Map<UUID,Long> cooldown=new HashMap<>();
    TravelService(TwilightPlugin plugin,CombatBridge combat){this.plugin=plugin;this.combat=combat;}
    Location location(String key){
        var c=plugin.getConfig().getConfigurationSection(key);
        if(c==null)return null;
        World w=Bukkit.getWorld(c.getString("world",""));
        if(w==null)return null;
        return new Location(w,c.getDouble("x"),c.getDouble("y"),c.getDouble("z"),(float)c.getDouble("yaw"),(float)c.getDouble("pitch"));
    }
    Location exit(){
        Location local=location("exit");
        if(local!=null&&!plugin.inWorld(local))return local;
        return plugin.core().spawn();
    }
    void setLocation(String key,Location l){
        var c=plugin.getConfig();
        c.set(key+".world",l.getWorld().getName());c.set(key+".x",l.getX());c.set(key+".y",l.getY());c.set(key+".z",l.getZ());c.set(key+".yaw",l.getYaw());c.set(key+".pitch",l.getPitch());plugin.saveConfig();
    }
    boolean authorized(Player p,Location to){
        Location expected=authorized.get(p.getUniqueId());
        return expected!=null&&to!=null&&expected.equals(to);
    }
    boolean transfer(Player p,Location to){
        if(to==null)return false;
        UUID id=p.getUniqueId();authorized.put(id,to.clone());
        try{
            if(!p.teleport(to,PlayerTeleportEvent.TeleportCause.PLUGIN))return false;
            p.setFlying(false);p.setAllowFlight(false);
            return true;
        }finally{authorized.remove(id);}
    }
    boolean entry(Player p){
        UUID id=p.getUniqueId();
        if(!plugin.canEnter(p)){p.sendMessage(plugin.message("travel-service-1","Twilight Zone is currently closed."));return false;}
        if(plugin.inWorld(p.getLocation())||combat.tagged(id)||pending.containsKey(id)||System.currentTimeMillis()<cooldown.getOrDefault(id,0L)){p.sendMessage(plugin.message("travel-service-2","Entry unavailable: combat, cooldown or pending entry."));return false;}
        Location spawn=location("entry.location");
        if(spawn==null||plugin.ring(spawn)!=0){p.sendMessage(plugin.message("travel-service-3","Twilight sanctuary is not configured."));return false;}
        int seconds=Math.max(0,plugin.getConfig().getInt("entry.warmup-seconds",5));
        p.sendMessage(plugin.message("entry-countdown","&5&lValkyria &8>> &7Teleporting to &5&lTwilight &7in &f{seconds} &7seconds. Do not move.",Map.of("seconds",Integer.toString(seconds))));
        pending.put(id,Bukkit.getScheduler().runTaskLater(plugin,()->{
            pending.remove(id);
            if(!p.isOnline()||p.isDead()||combat.tagged(id)||!plugin.canEnter(p))return;
            Location current=location("entry.location");
            if(current==null||plugin.ring(current)!=0||!current.equals(spawn))return;
            if(transfer(p,current)){cooldown.put(id,System.currentTimeMillis()+Math.max(0,plugin.getConfig().getInt("entry.cooldown-seconds",30))*1000L);p.sendMessage(plugin.message("entry-success","&5&lValkyria &8>> &7Welcome to &5&lTwilight&7."));}
        },Math.max(1,seconds*20L)));return true;
    }
    boolean extract(Player p,boolean portal){
        if(plugin.ring(p.getLocation())<0||(!portal&&(plugin.ring(p.getLocation())!=0||combat.tagged(p.getUniqueId()))))return false;
        Location exit=exit();
        if(exit==null||plugin.inWorld(exit)){p.sendMessage(plugin.message("travel-service-4","Extraction destination is not configured."));return false;}
        if(!combat.ready()){p.sendMessage(plugin.message("travel-service-5","Extraction unavailable: CombatTag service missing."));return false;}
        if(!transfer(p,exit))return false;
        if(!combat.clear(p.getUniqueId()))plugin.getLogger().warning("Could not clear combat tag after extraction for "+p.getUniqueId());
        plugin.statistics().record(p,Map.of("extractions",1L));
        return true;
    }
    boolean evacuate(Player p){
        Location exit=exit();
        if(exit==null||plugin.inWorld(exit))return false;
        if(!transfer(p,exit))return false;
        combat.clear(p.getUniqueId());return true;
    }
    void cancel(Player p){var t=pending.remove(p.getUniqueId());if(t!=null){t.cancel();p.sendMessage(plugin.message("travel-service-6","&5&lValkyria &8>> &cTwilight teleport cancelled."));}}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void move(PlayerMoveEvent e){
        if(e.getTo()==null)return;
        if(!e.getFrom().getWorld().equals(e.getTo().getWorld())||e.getFrom().distanceSquared(e.getTo())>0.000001)cancel(e.getPlayer());
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void damage(EntityDamageEvent e){if(e.getEntity() instanceof Player p&&e.getFinalDamage()>0)cancel(p);}
    @EventHandler(priority=EventPriority.MONITOR)
    public void join(PlayerJoinEvent e){
        Player p=e.getPlayer();
        Bukkit.getScheduler().runTask(plugin,()->{
            if(!p.isOnline()||!plugin.inWorld(p.getLocation()))return;
            if(plugin.canEnter(p))return;
            if(!evacuate(p)){p.sendMessage(plugin.message("travel-service-7","Twilight is closed; exit unavailable. Contact staff."));plugin.getLogger().warning("Offline evacuation failed for "+p.getUniqueId());}
        });
    }
    @EventHandler public void quit(PlayerQuitEvent e){cancel(e.getPlayer());}
    void close(){pending.values().forEach(BukkitTask::cancel);pending.clear();}
}
