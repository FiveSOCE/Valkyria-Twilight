package gg.valkyria.twilight;
import java.io.File;
import java.io.IOException;
import java.util.*;
import org.bukkit.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.PlayerMoveEvent;
import net.kyori.adventure.text.Component;

final class PortalService implements Listener {
    private final TwilightPlugin plugin;
    private final TravelService travel;
    private final Random random=new Random();
    private final List<Location> active=new ArrayList<>(), permanent=new ArrayList<>();
    private final File file;
    private long nextRotation;
    private boolean warned;
    private int chunkLoadsRemaining;
    private String lastReset="";
    private final Map<Location,org.bukkit.entity.TextDisplay> holograms=new HashMap<>();
    private final Map<Location,List<org.bukkit.entity.BlockDisplay>> frames=new HashMap<>();
    private void removeFrame(List<org.bukkit.entity.BlockDisplay> frame){frame.forEach(org.bukkit.entity.Entity::remove);}
    private void refreshFrames(){
        var locations=new HashSet<>(all());
        for(var it=frames.entrySet().iterator();it.hasNext();){var entry=it.next();if(!locations.contains(entry.getKey())||entry.getValue().stream().anyMatch(d->!d.isValid())){removeFrame(entry.getValue());it.remove();}}
        for(Location l:locations){
            if(frames.containsKey(l)||!l.getWorld().isChunkLoaded(l.getBlockX()>>4,l.getBlockZ()>>4))continue;
            var frame=new ArrayList<org.bukkit.entity.BlockDisplay>();
            for(int x=-1;x<=1;x++)for(int y=0;y<=3;y++){
                boolean border=x!=0||y==0||y==3;
                Location at=l.clone().add(x-.5,y,-.5);
                frame.add(l.getWorld().spawn(at,org.bukkit.entity.BlockDisplay.class,d->{d.setBlock((border?Material.CRYING_OBSIDIAN:Material.PURPLE_STAINED_GLASS).createBlockData());d.setPersistent(false);d.setBrightness(new org.bukkit.entity.Display.Brightness(15,15));}));
            }
            frames.put(l,frame);
        }
    }
    PortalService(TwilightPlugin plugin,TravelService travel){
        this.plugin=plugin;this.travel=travel;file=new File(plugin.getDataFolder(),"portals.yml");
        var y=YamlConfiguration.loadConfiguration(file);
        for(String key:List.of("active","permanent")){
            var list=y.getList(key,List.of());
            for(Object o:list)if(o instanceof Location l&&plugin.ring(l)>0)(key.equals("active")?active:permanent).add(l);
        }
        nextRotation=y.getLong("next-rotation",0);lastReset=y.getString("last-reset","");
    }
    private void save(){
        var y=new YamlConfiguration();y.set("active",active);y.set("permanent",permanent);y.set("next-rotation",nextRotation);y.set("last-reset",lastReset);
        try{saveAtomic(y);}catch(IOException e){plugin.getLogger().severe("Portal save failed: "+e.getMessage());}
    }
    private void saveAtomic(YamlConfiguration y)throws IOException{
        var target=file.toPath();var tmp=java.nio.file.Files.createTempFile(target.getParent(),"portals-",".tmp");
        try{y.save(tmp.toFile());java.nio.file.Files.move(tmp,target,java.nio.file.StandardCopyOption.REPLACE_EXISTING,java.nio.file.StandardCopyOption.ATOMIC_MOVE);}
        finally{try{java.nio.file.Files.deleteIfExists(tmp);}catch(IOException ignored){}}
    }
    void resetSeason(String id)throws IOException{
        if(id.equals(lastReset))return;
        var y=new YamlConfiguration();y.set("active",List.of());y.set("permanent",permanent);y.set("next-rotation",0L);y.set("last-reset",id);
        saveAtomic(y);close();active.clear();nextRotation=0;warned=false;lastReset=id;
    }
    void close(){holograms.values().forEach(org.bukkit.entity.Entity::remove);holograms.clear();frames.values().forEach(this::removeFrame);frames.clear();}
    void switchWorld()throws IOException{
        var y=new YamlConfiguration();y.set("active",List.of());y.set("permanent",List.of());y.set("next-rotation",0L);y.set("last-reset",lastReset);
        saveAtomic(y);close();active.clear();permanent.clear();nextRotation=0;warned=false;
    }
    void invalidateLayout(){close();active.clear();permanent.removeIf(l->plugin.ring(l)<=0);nextRotation=0;warned=false;save();}
    private void refreshHolograms(){
        var locations=new HashSet<>(all());
        for(var iterator=holograms.entrySet().iterator();iterator.hasNext();){
            var entry=iterator.next();
            if(!locations.contains(entry.getKey())||!entry.getValue().isValid()){entry.getValue().remove();iterator.remove();}
        }
        for(Location l:locations){
            if(!l.getWorld().isChunkLoaded(l.getBlockX()>>4,l.getBlockZ()>>4)||holograms.containsKey(l))continue;
            var display=l.getWorld().spawn(l.clone().add(0,4.3,0),org.bukkit.entity.TextDisplay.class,d->{
                d.text(net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection().deserialize(plugin.message("portal-hologram","&5&lEXTRACTION PORTAL\n&7Ring &f{ring}\n&aWalk through to extract",Map.of("ring",Integer.toString(plugin.ring(l)))).replace("\\n","\n")));
                d.setBillboard(org.bukkit.entity.Display.Billboard.CENTER);d.setPersistent(false);d.setSeeThrough(false);
            });
            holograms.put(l,display);
        }
    }
    private List<Location> all(){var result=new ArrayList<>(active);result.addAll(permanent);return result;}
    void list(org.bukkit.command.CommandSender s){
        if(all().isEmpty())s.sendMessage(plugin.message("portal-service-1","No active extraction portals."));
        for(Location l:all())s.sendMessage(plugin.message("portal-coordinate","Ring {ring}: {x}, {y}, {z}",Map.of("ring",Integer.toString(plugin.ring(l)),"x",Integer.toString(l.getBlockX()),"y",Integer.toString(l.getBlockY()),"z",Integer.toString(l.getBlockZ()))));
    }
    boolean add(Location l){if(plugin.ring(l)<=0)return false;permanent.add(l.clone());save();return true;}
    boolean remove(Location l){boolean result=permanent.removeIf(p->p.getWorld().equals(l.getWorld())&&p.distanceSquared(l)<25);if(result)save();return result;}
    private Location candidate(World w,int ring,List<Location> replacement){
        var radii=plugin.getConfig().getDoubleList("radii");
        double buffer=plugin.getConfig().getDouble("portals.minimum-boundary-distance",10);
        double lo=(ring==1?0:radii.get(ring-2))+buffer,hi=radii.get(ring-1)-buffer;
        if(hi<=lo)return null;
        double cx=plugin.getConfig().getDouble("center.x"),cz=plugin.getConfig().getDouble("center.z");
        for(int i=0;i<256;i++){
            double a=random.nextDouble()*Math.PI*2,r=Math.sqrt(lo*lo+random.nextDouble()*(hi*hi-lo*lo));
            int x=(int)Math.floor(cx+Math.cos(a)*r),z=(int)Math.floor(cz+Math.sin(a)*r);
            int scan=Math.max(0,Math.min(8,plugin.getConfig().getInt("portals.structure-scan-radius",3)));
            if(plugin.getConfig().getBoolean("portals.avoid-structures",true)&&((x&15)<scan||(x&15)>15-scan||(z&15)<scan||(z&15)>15-scan))continue;
            if(!w.isChunkLoaded(x>>4,z>>4)){
                if(!plugin.getConfig().getBoolean("portals.load-existing-chunks",true)||!w.isChunkGenerated(x>>4,z>>4))continue;
                if(chunkLoadsRemaining<=0)continue;
                chunkLoadsRemaining--;
                if(!w.loadChunk(x>>4,z>>4,false))continue;
            }
            int y=plugin.combatSurfaceY(w,x,z);
            Location l=new Location(w,x+.5,y,z+.5);
            if(plugin.ring(l)!=ring||l.getBlock().isLiquid()||!l.getBlock().isPassable()||!l.clone().add(0,1,0).getBlock().isPassable())continue;
            var floor=l.clone().subtract(0,1,0).getBlock();
            if(!floor.getType().isSolid()||floor.isLiquid())continue;
            double min=plugin.getConfig().getDouble("portals.minimum-player-distance",15);
            if(w.getPlayers().stream().anyMatch(p->p.getLocation().distanceSquared(l)<min*min))continue;
            if(all().stream().anyMatch(p->p.getWorld().equals(w)&&p.distanceSquared(l)<100)||replacement.stream().anyMatch(p->p.distanceSquared(l)<100)||excluded(l))continue;
            return l;
        }
        return null;
    }
    private boolean excluded(Location l){
        for(var area:plugin.getConfig().getMapList("portals.excluded-regions")){
            if(!(area.get("min-x") instanceof Number ax)||!(area.get("max-x") instanceof Number bx)||!(area.get("min-z") instanceof Number az)||!(area.get("max-z") instanceof Number bz))continue;
            if(l.getX()>=Math.min(ax.doubleValue(),bx.doubleValue())&&l.getX()<=Math.max(ax.doubleValue(),bx.doubleValue())&&l.getZ()>=Math.min(az.doubleValue(),bz.doubleValue())&&l.getZ()<=Math.max(az.doubleValue(),bz.doubleValue()))return true;
        }
        var allowed=plugin.getConfig().getStringList("portals.allowed-floor-materials");
        if(!allowed.isEmpty()&&!allowed.contains(l.clone().subtract(0,1,0).getBlock().getType().name()))return true;
        if(!plugin.getConfig().getBoolean("portals.avoid-structures",true))return false;
        int radius=Math.max(0,Math.min(8,plugin.getConfig().getInt("portals.structure-scan-radius",3)));
        var deny=plugin.getConfig().getStringList("portals.structure-materials");
        for(int x=-radius;x<=radius;x++)for(int z=-radius;z<=radius;z++){
            Location at=l.clone().add(x,0,z);
            if(!at.getWorld().isChunkLoaded(at.getBlockX()>>4,at.getBlockZ()>>4))return true;
            for(int dy=-2;dy<=3;dy++){
                String material=at.clone().add(0,dy,0).getBlock().getType().name();
                if(deny.contains(material)||material.endsWith("_BRICKS")||material.endsWith("_PLANKS")||material.endsWith("_STAIRS")||material.endsWith("_WALL")||material.endsWith("_SLAB")||material.endsWith("_FENCE"))return true;
            }
        }return false;
    }
    boolean rotate(){
        World w=Bukkit.getWorld(plugin.getConfig().getString("world","twilight"));if(w==null)return false;
        chunkLoadsRemaining=Math.max(0,Math.min(32,plugin.getConfig().getInt("portals.max-chunk-loads-per-rotation",16)));
        var replacement=new ArrayList<Location>();
        for(int ring=1;ring<=3;ring++)for(int i=0;i<plugin.getConfig().getInt("portals.per-ring",2);i++){
            Location l=candidate(w,ring,replacement);
            if(l==null||replacement.stream().anyMatch(p->p.distanceSquared(l)<100))return false;
            replacement.add(l);
        }
        long next=System.currentTimeMillis()+Math.max(1,plugin.getConfig().getLong("portals.rotation-seconds",1800))*1000;
        var y=new YamlConfiguration();y.set("active",replacement);y.set("permanent",permanent);y.set("next-rotation",next);y.set("last-reset",lastReset);
        try{saveAtomic(y);}catch(IOException ex){plugin.getLogger().severe("Portal rotation persistence failed: "+ex.getMessage());return false;}
        close();active.clear();active.addAll(replacement);nextRotation=next;warned=false;
        for(Player p:w.getPlayers()){p.sendMessage(plugin.message("portal-service-2","Twilight extraction portals have relocated."));list(p);}return true;
    }
    void tick(){
        if(!plugin.travelOpen()){close();return;}
        refreshHolograms();refreshFrames();
        long now=System.currentTimeMillis();
        if(now>=nextRotation){if(!rotate())nextRotation=now+10000;}
        else if(!warned&&nextRotation-now<=plugin.getConfig().getLong("portals.warning-seconds",60)*1000){
            warned=true;World w=Bukkit.getWorld(plugin.getConfig().getString("world","twilight"));if(w!=null)for(Player p:w.getPlayers())p.sendMessage(plugin.message("portal-warning","Twilight portals will relocate in {seconds} seconds.",Map.of("seconds",Long.toString(Math.max(0,(nextRotation-now+999)/1000)))));
        }
        for(Location l:all()){
            if(!l.getWorld().isChunkLoaded(l.getBlockX()>>4,l.getBlockZ()>>4))continue;
            l.getWorld().spawnParticle(Particle.PORTAL,l.clone().add(0,1,0),30,.6,1,.6,.05);
        }
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void move(PlayerMoveEvent e){
        if(e instanceof org.bukkit.event.player.PlayerTeleportEvent||e.getTo()==null||!plugin.travelOpen()||plugin.ring(e.getTo())<=0)return;
        for(Location l:all())if(l.getWorld().equals(e.getTo().getWorld())&&l.distanceSquared(e.getTo())<=2.25){
            Player p=e.getPlayer();Bukkit.getScheduler().runTask(plugin,()->{
                if(plugin.travelOpen()&&p.isOnline()&&p.getWorld().equals(l.getWorld())&&p.getLocation().distanceSquared(l)<=2.25&&all().contains(l)&&travel.extract(p,true))p.playSound(p.getLocation(),Sound.ENTITY_ENDERMAN_TELEPORT,1,1);
            });break;
        }
    }
    int count(){return active.size()+permanent.size();}
}
