package gg.valkyria.twilight;

import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

public final class TwilightPlugin extends JavaPlugin {
    private RingLayout layout;
    private MobEngine mobs;
    private TravelService travel;
    private PortalService portals;
    private final CombatBridge combat=new CombatBridge();
    private final FactionBridge factions=new FactionBridge();
    FactionBridge factions(){return factions;}
    private BackpackBridge backpacks;
    CombatBridge combat(){return combat;}
    TravelService travel(){return travel;}
    boolean inWorld(Location l){return l!=null&&l.getWorld()!=null&&l.getWorld().getName().equals(getConfig().getString("world"));}
    @Override public void onEnable() {
        saveDefaultConfig();
        try { loadLayout(); } catch (IllegalArgumentException e) {
            getLogger().severe(e.getMessage()); getServer().getPluginManager().disablePlugin(this); return;
        }
        travel=new TravelService(this,combat);
        backpacks=new BackpackBridge(this);
        var restrictions=new PlayerRestrictions(this);
        getServer().getPluginManager().registerEvents(restrictions,this);
        getServer().getPluginManager().registerEvents(new DeathPolicy(this,backpacks),this);
        getServer().getScheduler().runTaskTimer(this,restrictions::tick,20L,20L);
        portals=new PortalService(this,travel);
        getServer().getPluginManager().registerEvents(travel,this);
        getServer().getPluginManager().registerEvents(portals,this);
        getServer().getPluginManager().registerEvents(new ZoneProtection(this), this);
        getServer().getScheduler().runTaskTimer(this,portals::tick,20L,20L);
        try {
            var loot=new ConfiguredLoot(getConfig().getConfigurationSection("loot"));
            mobs=new MobEngine(this,loot,new RewardDelivery(backpacks));
            getServer().getPluginManager().registerEvents(mobs,this);
            long interval=20L;
            getServer().getScheduler().runTaskTimer(this,mobs::tick,interval,interval);
        } catch(RuntimeException e){
            getLogger().severe("Invalid mob/loot configuration: "+e.getMessage());
            getServer().getPluginManager().disablePlugin(this);return;
        }
        getLogger().warning("Development foundation only. Entry remains disabled until protection and integrations are implemented.");
    }
    @Override public void onDisable(){if(mobs!=null)mobs.clear();if(travel!=null)travel.close();}
    private void loadLayout() {
        layout = new RingLayout(getConfig().getDouble("center.x"),getConfig().getDouble("center.z"),getConfig().getDoubleList("radii"));
    }
    public int ring(Location loc) {
        return loc.getWorld()!=null && loc.getWorld().getName().equals(getConfig().getString("world")) ? layout.ring(loc.getX(),loc.getZ()) : -1;
    }
    @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args) {
        if(command.getName().equals("vtz") && args.length==1 && args[0].equalsIgnoreCase("status")) {
            sender.sendMessage("ValkyriaTwilight: development foundation; entry disabled. World: "+getConfig().getString("world")+" | Tracked mobs: "+(mobs==null?0:mobs.count())); return true;
        }
        if(command.getName().equals("twilight")){
            if(args.length==1&&args[0].equalsIgnoreCase("portals")){portals.list(sender);return true;}
            if(sender instanceof org.bukkit.entity.Player player){
                if(args.length==0){travel.entry(player);return true;}
                if(args.length==1&&args[0].equalsIgnoreCase("leave")){if(!travel.extract(player,false))sender.sendMessage("Return to the sanctuary or use a portal.");return true;}
            }
        }
        if(command.getName().equals("vtz")){
            String action=args.length==0?"":args[0].toLowerCase(java.util.Locale.ROOT);
            if(action.equals("evacuate")||action.equals("disable")){
                getConfig().set("development.travel-testing",false);getConfig().set("development.mob-testing",false);getConfig().set("enabled",false);saveConfig();
                travel.close();mobs.clear();
                int moved=0,failed=0;
                for(var player:getServer().getOnlinePlayers())if(inWorld(player.getLocation())){
                    if(travel.evacuate(player))moved++;else failed++;
                }
                sender.sendMessage("Twilight closed. Evacuated "+moved+"; failed "+failed+".");return true;
            }
            if(action.equals("killmobs")){mobs.clear();sender.sendMessage("Tracked mobs removed.");return true;}
            if(action.equals("rotateportals")){sender.sendMessage(portals.rotate()?"Portals relocated.":"No complete set of safe loaded locations found.");return true;}
            if(action.equals("portals")){portals.list(sender);return true;}
            if(sender instanceof org.bukkit.entity.Player player){
                switch(action){
                    case "setspawn" -> {if(ring(player.getLocation())!=0){sender.sendMessage("Stand in the sanctuary.");return true;}travel.setLocation("entry.location",player.getLocation());}
                    case "setexit" -> {if(inWorld(player.getLocation())){sender.sendMessage("Exit must be outside Twilight.");return true;}travel.setLocation("exit",player.getLocation());}
                    case "addportal" -> {sender.sendMessage(portals.add(player.getLocation())?"Portal added.":"Stand in a combat ring.");return true;}
                    case "removeportal" -> {sender.sendMessage(portals.remove(player.getLocation())?"Portal removed.":"No permanent portal nearby.");return true;}
                    default -> {sender.sendMessage("Command not implemented yet.");return true;}
                }
                sender.sendMessage("Location saved.");return true;
            }
        }
        sender.sendMessage("Twilight Zone is not yet open."); return true;
    }
}
