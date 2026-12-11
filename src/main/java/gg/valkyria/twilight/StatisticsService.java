package gg.valkyria.twilight;
import java.util.*;
import org.bukkit.*;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

final class StatisticsService {
    private final TwilightPlugin plugin;
    private final StatisticsStore store;
    private final Map<UUID,Long> seen=new HashMap<>();
    private static final Set<String> METRICS=Set.of("mob_kills","ring_1_kills","ring_2_kills","ring_3_kills","ring_4_kills","elite_kills","player_kills","deaths","extractions","time_seconds","rare_rewards");
    StatisticsService(TwilightPlugin plugin){
        this.plugin=plugin;store=new StatisticsStore(plugin.getDataFolder().toPath().resolve("statistics.db"),plugin.getLogger());
    }
    void record(Player p,Map<String,Long> values){store.increment(p.getUniqueId(),p.getName(),values);}
    void mob(Player p,int ring,boolean elite){
        var values=new HashMap<String,Long>();values.put("mob_kills",1L);values.put("ring_"+ring+"_kills",1L);
        if(elite)values.put("elite_kills",1L);record(p,values);
    }
    void tick(){
        long now=System.nanoTime();var present=new HashSet<UUID>();
        for(Player p:Bukkit.getOnlinePlayers()){
            if(!plugin.inWorld(p.getLocation())||p.isDead())continue;
            UUID id=p.getUniqueId();present.add(id);Long previous=seen.get(id);
            if(previous==null){seen.put(id,now);continue;}
            long elapsed=(now-previous)/1_000_000_000L;
            if(elapsed>=1){record(p,Map.of("time_seconds",elapsed));seen.put(id,previous+elapsed*1_000_000_000L);}
        }
        seen.keySet().retainAll(present);
    }
    void stats(Player p,String scope){
        store.player(p.getUniqueId(),scope).whenComplete((rows,error)->deliver(p,()->{
            if(error!=null){p.sendMessage(plugin.message("statistics-service-1","Statistics unavailable."));return;}
            p.sendMessage("Twilight statistics | "+scope);
            var values=new HashMap<String,Long>();for(var row:rows)values.put(row.metric(),row.value());
            METRICS.stream().sorted().forEach(key->p.sendMessage(key.replace('_',' ')+": "+values.getOrDefault(key,0L)));
        }));
    }
    void top(CommandSender sender,String scope,String metric){
        if(!METRICS.contains(metric)){sender.sendMessage("Metrics: "+String.join(", ",new TreeSet<>(METRICS)));return;}
        store.top(scope,metric,10).whenComplete((rows,error)->deliver(sender,()->{
            if(error!=null){sender.sendMessage(plugin.message("statistics-service-2","Leaderboard unavailable."));return;}
            sender.sendMessage("Twilight top | "+scope+" | "+metric);
            int rank=1;for(var row:rows)sender.sendMessage(rank+++". "+row.name()+": "+row.value());
            if(rows.isEmpty())sender.sendMessage(plugin.message("statistics-service-3","No records yet."));
        }));
    }
    private void deliver(CommandSender sender,Runnable action){
        if(!plugin.isEnabled())return;
        Bukkit.getScheduler().runTask(plugin,()->{if(!(sender instanceof Player p)||p.isOnline())action.run();});
    }
    boolean ready(){return store.ready();}
    void resetSeason(String id)throws Exception{store.resetSeason(id).get(30,java.util.concurrent.TimeUnit.SECONDS);seen.clear();}
    void offlineDeath(UUID victim,String name,UUID killer,int ring)throws Exception{
        store.increment(victim,name,Map.of("deaths",1L)).get(30,java.util.concurrent.TimeUnit.SECONDS);
        if(killer!=null&&!victim.equals(killer)&&RingLayout.pvp(ring)){
            String killerName=Bukkit.getOfflinePlayer(killer).getName();
            store.increment(killer,killerName==null?killer.toString():killerName,Map.of("player_kills",1L)).get(30,java.util.concurrent.TimeUnit.SECONDS);
        }
    }
    void close(){store.close();}
}
