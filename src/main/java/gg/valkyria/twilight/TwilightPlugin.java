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
    private AdminMenus menus;
    private DiscordBridge discord;
    private CoreBridge core;
    CoreBridge core(){return core;}
    String message(String key,String fallback,java.util.Map<String,String> values){
        String result=message(key,fallback);
        for(var entry:values.entrySet())result=result.replace("{"+entry.getKey()+"}",entry.getValue());
        return result;
    }
    String message(String key,String fallback){
        return org.bukkit.ChatColor.translateAlternateColorCodes('&',getConfig().getString("messages."+key,fallback));
    }
    boolean accessOpen(){return getConfig().getBoolean("enabled",false)&&getConfig().getBoolean("production.live-tests-approved",false)&&requiredReady();}
    boolean requiredReady(){
        var tag=getServer().getPluginManager().getPlugin("ValkyriaCombatTag");
        return core!=null&&core.ready()&&combat.ready()&&factions.ready()&&backpacks!=null&&backpacks.ready()&&statistics!=null&&statistics.ready()&&tag instanceof JavaPlugin jp&&tag.isEnabled()&&jp.getConfig().getBoolean("combat-logging.enabled",false)&&travel!=null&&travel.exit()!=null&&travel.location("entry.location")!=null&&ring(travel.location("entry.location"))==0;
    }
    boolean travelOpen(){return accessOpen()||getConfig().getBoolean("development.travel-testing",false);}
    boolean mobOpen(){return accessOpen()||getConfig().getBoolean("development.mob-testing",false);}
    boolean canEnter(org.bukkit.entity.Player p){return accessOpen()||(getConfig().getBoolean("development.travel-testing",false)&&p.hasPermission("valkyriatwilight.bypass"));}
    void rareReward(org.bukkit.entity.Player player,org.bukkit.inventory.ItemStack item,int ring,boolean elite){
        statistics.record(player,java.util.Map.of("rare_rewards",1L));
        String reward=item.getAmount()+"x "+item.getType().name().toLowerCase(java.util.Locale.ROOT).replace('_',' ');
        String announcement=message("rare-reward","{player} found {reward} in Twilight Ring {ring}{elite}!",java.util.Map.of("player",player.getName(),"reward",reward,"ring",Integer.toString(ring),"elite",elite?" (Elite)":""));
        getServer().broadcast(net.kyori.adventure.text.Component.text(announcement));
        getLogger().info("Rare reward: "+announcement);
        core.audit("RARE_REWARD",player,reward,announcement,java.util.Map.of("ring",Integer.toString(ring)));
        discord.publish("Twilight rare reward",java.util.Map.of("Player",player.getName(),"Reward",reward,"Ring",Integer.toString(ring),"Elite",Boolean.toString(elite)));
    }
    PortalService portals(){return portals;}
    private final CombatBridge combat=new CombatBridge();
    private final FactionBridge factions=new FactionBridge();
    FactionBridge factions(){return factions;}
    private BackpackBridge backpacks;
    private StatisticsService statistics;
    StatisticsService statistics(){return statistics;}
    CombatBridge combat(){return combat;}
    TravelService travel(){return travel;}
    boolean inWorld(Location l){return l!=null&&l.getWorld()!=null&&l.getWorld().getName().equals(getConfig().getString("world"));}
    @Override public void onEnable() {
        saveDefaultConfig();
        discord=new DiscordBridge(this);
        core=new CoreBridge(this);
        try { loadLayout(); } catch (IllegalArgumentException e) {
            getLogger().severe(e.getMessage()); getServer().getPluginManager().disablePlugin(this); return;
        }
        try{statistics=new StatisticsService(this);}catch(RuntimeException e){getLogger().severe(e.toString());getServer().getPluginManager().disablePlugin(this);return;}
        getServer().getScheduler().runTaskTimer(this,statistics::tick,20L,20L);
        travel=new TravelService(this,combat);
        backpacks=new BackpackBridge(this);
        var restrictions=new PlayerRestrictions(this);
        getServer().getPluginManager().registerEvents(restrictions,this);
        getServer().getPluginManager().registerEvents(new DeathPolicy(this,backpacks),this);
        getServer().getScheduler().runTaskTimer(this,restrictions::tick,20L,20L);
        portals=new PortalService(this,travel);
        menus=new AdminMenus(this);
        getServer().getPluginManager().registerEvents(menus,this);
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
        registerSeasonEvents();
        getLogger().info("Twilight loaded. Public entry "+(accessOpen()?"enabled":"closed; configure map and complete staging approval before opening")+".");
    }
    public boolean isTwilightLogoutWorld(Location at){return inWorld(at);}
    public boolean twilightLogoutReady(){return backpacks!=null&&backpacks.ready()&&statistics!=null&&statistics.ready()&&travel.exit()!=null;}
    public boolean canAttackTwilightLogout(org.bukkit.entity.Player attacker,java.util.UUID victim,Location at){
        return inWorld(at)&&RingLayout.pvp(ring(at))&&RingLayout.pvp(ring(attacker.getLocation()))&&factions.canFight(attacker.getUniqueId(),victim);
    }
    public java.util.List<org.bukkit.inventory.ItemStack> drainTwilightLogout(org.bukkit.inventory.ItemStack[] inventory){
        if(!twilightLogoutReady())throw new IllegalStateException("Twilight logout integration unavailable");
        return backpacks.drainEscrow(inventory);
    }
    public void recordTwilightLogout(java.util.UUID victim,String name,java.util.UUID killer,Location at)throws Exception{
        statistics.offlineDeath(victim,name,killer,ring(at));
    }
    public boolean restoreTwilightLogout(org.bukkit.entity.Player player,Location at,boolean dead){
        if(dead){
            Location exit=travel.exit();if(exit==null||inWorld(exit))return false;
            if(!travel.transfer(player,exit))return false;
            player.setLevel(0);player.setExp(0);player.setTotalExperience(0);return true;
        }
        if(!inWorld(at))return false;
        return travel.transfer(player,at);
    }
    public void validateSeasonReset(String target,String id){
        if(!"TWILIGHT".equals(target)||id==null||id.isBlank())throw new IllegalArgumentException("Invalid Twilight reset request");
        if(statistics==null||!statistics.ready())throw new IllegalStateException("Twilight statistics unavailable");
        if(getConfig().getBoolean("enabled")||getConfig().getBoolean("development.travel-testing")||getConfig().getBoolean("development.mob-testing"))throw new IllegalStateException("Close Twilight using /vtz disable before reset");
        if(getServer().getOnlinePlayers().stream().anyMatch(p->inWorld(p.getLocation())))throw new IllegalStateException("Evacuate Twilight players before reset");
    }
    public void resetSeasonData(String target,String id)throws Exception{
        validateSeasonReset(target,id);
        travel.close();mobs.clear();statistics.resetSeason(id);portals.resetSeason(id);
        getLogger().info("Twilight seasonal reset completed: "+id);
    }
    @SuppressWarnings("unchecked")
    private void registerSeasonEvents(){
        var seasons=getServer().getPluginManager().getPlugin("ValkyriaSeasons");if(seasons==null||!seasons.isEnabled())return;
        try{
            Class<?> event=Class.forName("com.mira.seasons.api.event.MiraSeasonEndedEvent",false,seasons.getClass().getClassLoader());
            if(!org.bukkit.event.Event.class.isAssignableFrom(event))return;
            org.bukkit.event.Listener listener=new org.bukkit.event.Listener(){};
            getServer().getPluginManager().registerEvent((Class<? extends org.bukkit.event.Event>)event,listener,org.bukkit.event.EventPriority.NORMAL,(l,e)->{
                onCommand(getServer().getConsoleSender(),getCommand("vtz"),"vtz",new String[]{"disable"});
            },this);
        }catch(ReflectiveOperationException|RuntimeException e){getLogger().warning("Season end hook unavailable: "+e.getMessage());}
    }
    @Override public void onDisable(){if(mobs!=null)mobs.clear();if(travel!=null)travel.close();if(portals!=null)portals.close();if(statistics!=null)statistics.close();}
    void editConfig(String key,Object value){
        Object previous=getConfig().get(key);
        getConfig().set(key,value);
        try{
            var next=new ConfiguredLoot(getConfig().getConfigurationSection("loot"));
            validateMobs();
            saveConfig();
            if(key.startsWith("loot."))mobs.replaceLoot(next);
        }catch(RuntimeException e){getConfig().set(key,previous);throw e;}
    }
    private void validateMobs(){
        var root=getConfig().getConfigurationSection("mobs");if(root==null)throw new IllegalArgumentException("Missing mobs");
        for(String key:root.getKeys(false)){
            var c=root.getConfigurationSection(key);if(c==null)throw new IllegalArgumentException("Invalid mob "+key);
            new MobStats(c.getDouble("health"),c.getDouble("damage"),c.getDouble("speed"),c.getInt("xp"));
            if(c.getDouble("cooldown",15)<=0||c.getInt("min-ring")<1||c.getInt("min-ring")>4)throw new IllegalArgumentException("Invalid cooldown or ring for "+key);
            org.bukkit.entity.EntityType.valueOf(c.getString("entity"));
        }
    }
    private boolean emptyAndClosed(){
        return !travelOpen()&&!getConfig().getBoolean("enabled",false)&&getServer().getOnlinePlayers().stream().noneMatch(p->inWorld(p.getLocation()));
    }
    private void reloadClosed(){
        if(!emptyAndClosed())throw new IllegalStateException("Close and evacuate Twilight first.");
        String previous=getConfig().saveToString();
        String oldWorld=getConfig().getString("world");
        try{
            reloadConfig();
            if(!java.util.Objects.equals(oldWorld,getConfig().getString("world")))throw new IllegalArgumentException("World changes require a restart.");
            getConfig().set("development.travel-testing",false);
            getConfig().set("development.mob-testing",false);
            getConfig().set("enabled",false);
            validateMobs();
            var next=new ConfiguredLoot(getConfig().getConfigurationSection("loot"));
            loadLayout();travel.close();mobs.replaceLoot(next);portals.invalidateLayout();saveConfig();
        }catch(RuntimeException ex){
            try{getConfig().loadFromString(previous);loadLayout();}catch(org.bukkit.configuration.InvalidConfigurationException impossible){throw new IllegalStateException(impossible);}
            throw ex;
        }
    }
    void editRadii(java.util.List<Double> radii){
        if(!emptyAndClosed())throw new IllegalStateException("Close and evacuate Twilight first.");
        RingLayout next=new RingLayout(getConfig().getDouble("center.x"),getConfig().getDouble("center.z"),radii);
        getConfig().set("radii",radii);layout=next;saveConfig();mobs.clear();portals.invalidateLayout();
    }
    private void selectWorld(org.bukkit.World world)throws java.io.IOException{
        if(!emptyAndClosed())throw new IllegalStateException("Close and evacuate the current Twilight world first.");
        if(world.getName().equals(getConfig().getString("world")))return;
        if(!world.getPlayers().isEmpty())throw new IllegalStateException("The new Twilight world must be empty before selection.");
        String previous=getConfig().saveToString();
        String old=getConfig().getString("world");
        try{
            getConfig().set("world",world.getName());
            getConfig().set("entry.location",null);
            var exit=travel.location("exit");
            if(exit!=null&&world.equals(exit.getWorld()))getConfig().set("exit",null);
            loadLayout();
            travel.close();mobs.clear();
            portals.switchWorld();
            saveConfig();
        }catch(RuntimeException|java.io.IOException ex){
            try{getConfig().loadFromString(previous);loadLayout();saveConfig();}catch(Exception recovery){ex.addSuppressed(recovery);}
            throw ex;
        }
        getLogger().info("Twilight world changed from "+old+" to "+world.getName());
    }
    private void setCenter(org.bukkit.entity.Player actor){
        Location location=actor.getLocation();
        if(!inWorld(location)||travelOpen()||getConfig().getBoolean("enabled",false)||getServer().getOnlinePlayers().stream().anyMatch(p->!p.equals(actor)&&inWorld(p.getLocation())))throw new IllegalStateException("Close Twilight and evacuate other players before changing its centre.");
        var next=new RingLayout(location.getX(),location.getZ(),getConfig().getDoubleList("radii"));
        getConfig().set("center.x",location.getX());getConfig().set("center.z",location.getZ());layout=next;saveConfig();mobs.clear();portals.invalidateLayout();
    }
    private void loadLayout() {
        layout = new RingLayout(getConfig().getDouble("center.x"),getConfig().getDouble("center.z"),getConfig().getDoubleList("radii"));
    }
    public int ring(Location loc) {
        return loc.getWorld()!=null && loc.getWorld().getName().equals(getConfig().getString("world")) ? layout.ring(loc.getX(),loc.getZ()) : -1;
    }
    @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args) {
        if(command.getName().equals("vtz") && args.length==1 && args[0].equalsIgnoreCase("status")) {
            sender.sendMessage("ValkyriaTwilight: "+(accessOpen()?"OPEN":"CLOSED")+" | World: "+getConfig().getString("world")+" | Tracked mobs: "+(mobs==null?0:mobs.count())); return true;
        }
        if(command.getName().equals("twilight")){
            if(args.length>=1&&args[0].equalsIgnoreCase("top")){
                String metric=args.length>1?args[1].toLowerCase(java.util.Locale.ROOT):"mob_kills";
                String scope=args.length>2&&args[2].equalsIgnoreCase("lifetime")?"lifetime":"season";
                statistics.top(sender,scope,metric);return true;
            }
            if(args.length>=1&&args[0].equalsIgnoreCase("stats")&&sender instanceof org.bukkit.entity.Player player){
                statistics.stats(player,args.length>1&&args[1].equalsIgnoreCase("lifetime")?"lifetime":"season");return true;
            }
            if(args.length==1&&args[0].equalsIgnoreCase("info")){
                sender.sendMessage(message("twilight-plugin-1","Twilight: sanctuary + four combat rings. Rings 1–2 PvE, 3–4 PvPvE."));
                sender.sendMessage("Radii: "+getConfig().getDoubleList("radii")+" | Portals: "+portals.count()+" | "+(accessOpen()?"OPEN":"CLOSED"));return true;
            }
            if(args.length==1&&args[0].equalsIgnoreCase("loot")&&sender instanceof org.bukkit.entity.Player p){menus.loot(p,false);return true;}
            if(args.length==1&&args[0].equalsIgnoreCase("portals")){portals.list(sender);return true;}
            if(sender instanceof org.bukkit.entity.Player player){
                if(args.length==0){travel.entry(player);return true;}
                if(args.length==1&&args[0].equalsIgnoreCase("leave")){if(!travel.extract(player,false))sender.sendMessage(message("twilight-plugin-2","Return to the sanctuary or use a portal."));return true;}
            }
        }
        if(command.getName().equals("vtz")){
            String action=args.length==0?"":args[0].toLowerCase(java.util.Locale.ROOT);
            if(!action.isEmpty()&&!sender.hasPermission("valkyriatwilight.admin."+action)){sender.sendMessage(message("twilight-plugin-3","You do not have permission."));return true;}
            if(action.equals("evacuate")||action.equals("disable")){
                getConfig().set("development.travel-testing",false);getConfig().set("development.mob-testing",false);getConfig().set("enabled",false);saveConfig();
                travel.close();mobs.clear();
                int moved=0,failed=0;
                for(var player:getServer().getOnlinePlayers())if(inWorld(player.getLocation())){
                    if(travel.evacuate(player))moved++;else failed++;
                }
                core.audit("ZONE_CLOSED",sender,"twilight","Zone closed",java.util.Map.of("evacuated",Integer.toString(moved),"failed",Integer.toString(failed)));
                discord.publish("Twilight closed",java.util.Map.of("Evacuated",Integer.toString(moved),"Failed",Integer.toString(failed)));
                sender.sendMessage("Twilight closed. Evacuated "+moved+"; failed "+failed+".");return true;
            }
            if(action.equals("setworld")){
                if(args.length>2){sender.sendMessage("/vtz setworld <world>");return true;}
                org.bukkit.World world=args.length==2?getServer().getWorld(args[1]):sender instanceof org.bukkit.entity.Player player?player.getWorld():null;
                if(world==null){sender.sendMessage("Specify a loaded world: "+getServer().getWorlds().stream().map(org.bukkit.World::getName).toList());return true;}
                // Allow the selecting staff member to stand in the new world, but no other players.
                if(args.length==1&&sender instanceof org.bukkit.entity.Player){sender.sendMessage("Use /vtz setworld "+world.getName()+" from outside that world or console after evacuating it.");return true;}
                try{selectWorld(world);core.audit("WORLD_SELECTED",sender,world.getName(),"Twilight world selected",java.util.Map.of());sender.sendMessage("Twilight world: "+world.getName()+". Set centre, sanctuary and exit before opening.");}
                catch(java.io.IOException|RuntimeException ex){sender.sendMessage("World selection rejected: "+ex.getMessage());}return true;
            }
            if(action.equals("reload")){try{reloadClosed();sender.sendMessage(message("twilight-plugin-4","Twilight configuration reloaded; zone remains closed."));}catch(RuntimeException ex){sender.sendMessage("Reload rejected: "+ex.getMessage());}return true;}
            if(action.equals("rings")&&sender instanceof org.bukkit.entity.Player p){menus.rings(p);return true;}
            if(action.equals("enable")){
                if(!(sender instanceof org.bukkit.command.ConsoleCommandSender)){sender.sendMessage(message("twilight-plugin-5","Console only."));return true;}
                if(!getConfig().getBoolean("production.live-tests-approved",false)){sender.sendMessage(message("twilight-plugin-6","Production tests must be approved in configuration first."));return true;}
                var spawn=travel.location("entry.location");var exit=travel.exit();
                if(!requiredReady()||spawn==null||ring(spawn)!=0||exit==null||inWorld(exit)){sender.sendMessage(message("twilight-plugin-7","Opening blocked: required services or entry/exit configuration unavailable."));return true;}
                if(!portals.rotate()){sender.sendMessage(message("twilight-plugin-8","Opening blocked: could not establish all extraction portals."));return true;}
                getConfig().set("development.travel-testing",false);getConfig().set("development.mob-testing",false);getConfig().set("enabled",true);saveConfig();
                core.audit("ZONE_OPENED",sender,"twilight","Zone opened",java.util.Map.of());
                discord.publish("Twilight opened",java.util.Map.of("World",getConfig().getString("world","twilight")));
                sender.sendMessage(message("twilight-plugin-9","Twilight opened."));return true;
            }
            if(action.equals("killmobs")){mobs.clear();sender.sendMessage(message("twilight-plugin-10","Tracked mobs removed."));return true;}
            if(action.equals("rotateportals")){sender.sendMessage(portals.rotate()?"Portals relocated.":"No complete set of safe loaded locations found.");return true;}
            if(action.equals("portals")){if(sender instanceof org.bukkit.entity.Player p)menus.portals(p);else portals.list(sender);return true;}
            if(action.equals("debug")){sender.sendMessage("CombatTag="+combat.ready()+" Factions="+factions.ready()+" Backpacks="+backpacks.ready()+" Portals="+portals.count()+" Mobs="+mobs.count());return true;}
            if(action.equals("loot")&&sender instanceof org.bukkit.entity.Player p){menus.loot(p,true);return true;}
            if(action.equals("mobs")&&sender instanceof org.bukkit.entity.Player p){menus.mobs(p);return true;}
            if(sender instanceof org.bukkit.entity.Player player){
                switch(action){
                    case "spawnmob" -> {if(args.length<2||args.length>3||(args.length==3&&!args[2].equalsIgnoreCase("elite"))){sender.sendMessage("/vtz spawnmob <type> [elite]");return true;}boolean spawned=mobs.manualSpawn(player,args[1].toLowerCase(java.util.Locale.ROOT),args.length==3);sender.sendMessage(spawned?"Mob spawned.":"Spawn rejected: ring, cap, loot table, safe ground or mob access.");if(spawned)core.audit("MOB_SPAWN",player,args[1],"Manual mob spawn",java.util.Map.of("elite",Boolean.toString(args.length==3)));return true;}
                    case "setcenter" -> {try{setCenter(player);}catch(RuntimeException ex){sender.sendMessage(ex.getMessage());return true;}}
                    case "setspawn" -> {if(ring(player.getLocation())!=0){sender.sendMessage(message("twilight-plugin-11","Stand in the sanctuary."));return true;}travel.setLocation("entry.location",player.getLocation());}
                    case "setexit" -> {if(inWorld(player.getLocation())){sender.sendMessage(message("twilight-plugin-12","Exit must be outside Twilight."));return true;}travel.setLocation("exit",player.getLocation());}
                    case "addportal" -> {sender.sendMessage(portals.add(player.getLocation())?"Portal added.":"Stand in a combat ring.");return true;}
                    case "removeportal" -> {sender.sendMessage(portals.remove(player.getLocation())?"Portal removed.":"No permanent portal nearby.");return true;}
                    default -> {sender.sendMessage(message("twilight-plugin-13","Command not implemented yet."));return true;}
                }
                sender.sendMessage(message("twilight-plugin-14","Location saved."));return true;
            }
        }
        sender.sendMessage(message("twilight-plugin-15","Twilight Zone is not yet open.")); return true;
    }
}
