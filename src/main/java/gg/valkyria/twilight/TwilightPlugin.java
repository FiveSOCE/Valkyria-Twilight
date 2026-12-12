package gg.valkyria.twilight;

import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

public final class TwilightPlugin extends JavaPlugin {
    private RingLayout layout;
    private MobEngine mobs;
    private boolean lootReady;
    private String lootProblem="Awaiting reward providers";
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
        return lootReady&&core!=null&&core.ready()&&combat.ready()&&factions.ready()&&factions.worldExcluded(getConfig().getString("world"))&&backpacks!=null&&backpacks.ready()&&statistics!=null&&statistics.ready()&&tag instanceof JavaPlugin jp&&tag.isEnabled()&&jp.getConfig().getBoolean("combat-logging.enabled",false)&&travel!=null&&travel.exit()!=null&&travel.location("entry.location")!=null&&ring(travel.location("entry.location"))==0;
    }
    boolean travelOpen(){return lootReady&&(accessOpen()||getConfig().getBoolean("development.travel-testing",false));}
    boolean mobOpen(){return lootReady&&(accessOpen()||getConfig().getBoolean("development.mob-testing",false));}
    boolean canEnter(org.bukkit.entity.Player p){return lootReady&&(accessOpen()||(getConfig().getBoolean("development.travel-testing",false)&&p.hasPermission("valkyriatwilight.bypass")));}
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
        migrateLayout();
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
        // Defer provider-dependent validation until all plugins have enabled.
        mobs=new MobEngine(this,new ConfiguredLoot(null),new RewardDelivery(backpacks));
        getServer().getPluginManager().registerEvents(mobs,this);
        getServer().getScheduler().runTaskTimer(this,mobs::tick,20L,20L);
        getServer().getScheduler().runTask(this,()->{
            if(!validateLootProviders())getLogger().severe("Twilight remains closed: "+lootProblem+"; use /vtz debug and /vtz reload after fixing providers.");
            else getLogger().info("Twilight reward providers validated.");
        });
        registerSeasonEvents();
        getLogger().info("Twilight loaded. Public entry "+(accessOpen()?"enabled":"closed; configure map and complete staging approval before opening")+".");
    }
    private boolean validateLootProviders(){
        try{
            validateMobs();
            mobs.replaceLoot(new ConfiguredLoot(getConfig().getConfigurationSection("loot")));
            lootReady=true;lootProblem="";return true;
        }catch(RuntimeException ex){
            lootReady=false;lootProblem=String.valueOf(ex.getMessage());mobs.clear();return false;
        }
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
            if(key.startsWith("loot.")){mobs.replaceLoot(next);lootReady=true;lootProblem="";}
        }catch(RuntimeException e){getConfig().set(key,previous);throw e;}
    }
    private static java.util.Map<String,Object> presetReward(String factory,String id,String field,Object value,double weight){
        var row=new java.util.LinkedHashMap<String,Object>();row.put("factory",factory);
        if(id!=null)row.put("id",id);if(field!=null)row.put(field,value);
        row.put("weight",weight);row.put("min",1);row.put("max",1);row.put("rare",true);return row;
    }
    private static String rewardIdentity(java.util.Map<?,?> row){
        if(row.containsKey("factory"))return java.util.List.of("factory","id","level","value","spawner-stack","multiplier","seconds").stream().map(k->String.valueOf(row.get(k))).collect(java.util.stream.Collectors.joining("|"));
        if(row.containsKey("material"))return "material:"+row.get("material");
        return null;
    }
    private void importLoot(org.bukkit.command.CommandSender sender,boolean apply){
        if(!emptyAndClosed())throw new IllegalStateException("Close and evacuate Twilight first.");
        var config=getConfig();var defaults=config.getDefaults();
        if(defaults==null)throw new IllegalStateException("Bundled loot defaults unavailable");
        var changes=new java.util.LinkedHashMap<String,java.util.List<java.util.Map<?,?>>>();
        var skipped=new java.util.LinkedHashSet<String>();int added=0;
        for(int ring=1;ring<=3;ring++)for(String type:java.util.List.of("normal","elite")){
            String key="loot."+ring+"."+type+".entries";
            var current=new java.util.ArrayList<java.util.Map<?,?>>(config.getMapList(key));
            var candidates=new java.util.ArrayList<java.util.Map<?,?>>(defaults.getMapList(key));
            double bonus=type.equals("elite")?2:1;
            for(int level=1;level<=ring;level++)candidates.add(presetReward("unopened-rune",null,"level",level,(level==ring?1.2:2.0)*bonus));
            for(long amount:new long[]{ring==1?1000:ring==2?5000:25000,ring==1?5000:ring==2?25000:100000})candidates.add(presetReward("money-note",null,"value",amount,(amount<=5000?2:0.8)*bonus));
            for(long amount:new long[]{ring==1?5:ring==2?10:25,ring==1?10:ring==2?25:50})candidates.add(presetReward("xp-voucher",null,"value",amount,1.2*bonus));
            String[] spawners=ring==1?new String[]{"ZOMBIE","SKELETON","SPIDER"}:ring==2?new String[]{"BLAZE","CREEPER","ENDERMAN"}:new String[]{"IRON_GOLEM","PIG_ZOMBIE","BLAZE"};
            for(String id:spawners)candidates.add(presetReward("spawner",id.equals("PIG_ZOMBIE")?"ZOMBIFIED_PIGLIN":id,"spawner-stack",1,0.3*bonus));
            if(ring>=2)for(String tool:java.util.List.of("pickaxe","axe","shovel","hoe","fishing_rod"))candidates.add(presetReward("custom-item","twilight_"+tool,null,null,(ring==2?0.08:0.2)*bonus));
            if(ring>=2)for(String id:ring==2?new String[]{"gladius","blessed"}:new String[]{"gladius","blessed","kyrie"})candidates.add(presetReward("crate-key",id,null,null,(id.equals("gladius")?0.4:id.equals("blessed")?0.15:0.04)*bonus));
            if(ring==3)for(String id:java.util.List.of("xp","mob_drops","shop_sell","spawner_rate","crate_chance")){
                var row=presetReward("booster",id,"multiplier",1.5,0.15*bonus);row.put("seconds",1800);candidates.add(row);
            }
            var identities=new java.util.HashSet<String>();for(var row:current){String id=rewardIdentity(row);if(id!=null)identities.add(id);}
            int before=current.size();
            for(var row:candidates){
                String id=rewardIdentity(row);if(id==null||identities.contains(id))continue;
                try{if(row.containsKey("factory"))SuiteRewards.preview(row);else{var material=org.bukkit.Material.matchMaterial(String.valueOf(row.get("material")));if(material==null||!material.isItem()||material.isAir()||((Number)row.get("max")).intValue()>material.getMaxStackSize())throw new IllegalArgumentException("invalid material or quantity");}}
                catch(RuntimeException ex){skipped.add(String.valueOf(row.get("factory"))+" "+String.valueOf(row.get("id"))+" "+String.valueOf(row.get("level"))+": "+ex.getMessage());continue;}
                current.add(row);identities.add(id);
            }
            changes.put(key,current);added+=current.size()-before;
            sender.sendMessage(key+": "+before+" -> "+current.size()+" entries");
        }
        sender.sendMessage("New entries: "+added+"; unavailable reward variants: "+skipped.size());
        skipped.forEach(sender::sendMessage);
        if(!apply){sender.sendMessage("Preview only. Use /vtz importloot confirm to append these rewards.");return;}
        String previous=config.saveToString();
        try{
            java.nio.file.Files.copy(new java.io.File(getDataFolder(),"config.yml").toPath(),new java.io.File(getDataFolder(),"config-before-loot-"+System.currentTimeMillis()+".yml").toPath());
            changes.forEach(config::set);
            var next=new ConfiguredLoot(config.getConfigurationSection("loot"));
            saveConfig();mobs.replaceLoot(next);lootReady=true;lootProblem="";
            sender.sendMessage("Loot import complete. Existing entries and other settings preserved.");
        }catch(Exception ex){
            try{config.loadFromString(previous);}catch(Exception recovery){ex.addSuppressed(recovery);}
            throw new IllegalStateException("Loot import failed: "+ex.getMessage(),ex);
        }
    }
    private void validateMobs(){
        var root=getConfig().getConfigurationSection("mobs");if(root==null)throw new IllegalArgumentException("Missing mobs");
        for(String key:root.getKeys(false)){
            var c=root.getConfigurationSection(key);if(c==null)throw new IllegalArgumentException("Invalid mob "+key);
            new MobStats(c.getDouble("health"),c.getDouble("damage"),c.getDouble("speed"),c.getInt("xp"));
            if(c.getDouble("cooldown",15)<=0||c.getInt("min-ring")<1||c.getInt("min-ring")>3)throw new IllegalArgumentException("Invalid cooldown or ring for "+key);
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
            loadLayout();travel.close();mobs.replaceLoot(next);lootReady=true;lootProblem="";portals.invalidateLayout();saveConfig();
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
            getConfig().set("sanctuary",null);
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
    private void migrateLayout(){
        var c=getConfig();var old=c.getDoubleList("radii");
        if(old.size()!=5)return;
        c.set("radii",java.util.List.of(old.get(1),old.get(2),old.get(4)));
        for(String key:java.util.List.of("spawning.local-caps","spawning.elite-chances")){
            var v=c.getList(key);if(v!=null&&v.size()==4)c.set(key,java.util.List.of(v.get(0),v.get(1),v.get(3)));
        }
        var root=c.getConfigurationSection("mobs");if(root!=null)for(String k:root.getKeys(false))if(root.getInt(k+".min-ring")>3)root.set(k+".min-ring",3);
        c.set("entry.location",null);c.set("enabled",false);c.set("development.travel-testing",false);c.set("development.mob-testing",false);c.set("production.live-tests-approved",false);
        saveConfig();
    }
    boolean sanctuaryColumn(int x,int z){
        var c=getConfig();return c.contains("sanctuary.min-y")&&x>=c.getInt("sanctuary.min-x")&&x<=c.getInt("sanctuary.max-x")&&z>=c.getInt("sanctuary.min-z")&&z<=c.getInt("sanctuary.max-z");
    }
    int combatSurfaceY(org.bukkit.World w,int x,int z){
        int y=w.getHighestBlockYAt(x,z)+1;
        if(sanctuaryColumn(x,z)){
            y=Math.min(y,getConfig().getInt("sanctuary.min-y")-2);
            while(y>w.getMinHeight()+1&&!w.getBlockAt(x,y-1,z).getType().isSolid())y--;
        }
        return y;
    }
    private void selectSanctuary(org.bukkit.entity.Player p)throws Exception{
        if(!inWorld(p.getLocation())||travelOpen()||getConfig().getBoolean("enabled")||getServer().getOnlinePlayers().stream().anyMatch(q->!q.equals(p)&&inWorld(q.getLocation())))throw new IllegalStateException("Close Twilight and evacuate other players first.");
        var we=getServer().getPluginManager().getPlugin("WorldEdit");if(we==null)we=getServer().getPluginManager().getPlugin("FastAsyncWorldEdit");
        if(we==null||!we.isEnabled())throw new IllegalStateException("WorldEdit/FAWE is required.");
        ClassLoader cl=we.getClass().getClassLoader();
        Class<?> adapter=Class.forName("com.sk89q.worldedit.bukkit.BukkitAdapter",true,cl);
        Object actor=adapter.getMethod("adapt",org.bukkit.entity.Player.class).invoke(null,p);
        Object world=adapter.getMethod("adapt",org.bukkit.World.class).invoke(null,p.getWorld());
        Class<?> api=Class.forName("com.sk89q.worldedit.WorldEdit",true,cl);
        Object instance=api.getMethod("getInstance").invoke(null);
        Object manager=api.getMethod("getSessionManager").invoke(instance);
        Class<?> sessionOwnerType=Class.forName("com.sk89q.worldedit.session.SessionOwner",true,cl);
        Object session=manager.getClass().getMethod("get",sessionOwnerType).invoke(manager,actor);
        Object region=session.getClass().getMethod("getSelection",Class.forName("com.sk89q.worldedit.world.World",true,cl)).invoke(session,world);
        if(!Class.forName("com.sk89q.worldedit.regions.CuboidRegion",true,cl).isInstance(region))throw new IllegalArgumentException("Select a cuboid.");
        Object min=region.getClass().getMethod("getMinimumPoint").invoke(region),max=region.getClass().getMethod("getMaximumPoint").invoke(region);
        int[] a=new int[3],b=new int[3];String[] axes={"x","y","z"};
        for(int i=0;i<3;i++){String method="getBlock"+axes[i].toUpperCase(java.util.Locale.ROOT);a[i]=((Number)min.getClass().getMethod(method).invoke(min)).intValue();b[i]=((Number)max.getClass().getMethod(method).invoke(max)).intValue();}
        for(int x:new int[]{a[0],b[0]})for(int z:new int[]{a[2],b[2]})if(layout.ring(x,z)!=1)throw new IllegalArgumentException("Sanctuary must fit above Ring 1.");
        for(int i=0;i<3;i++){getConfig().set("sanctuary.min-"+axes[i],a[i]);getConfig().set("sanctuary.max-"+axes[i],b[i]);}
        getConfig().set("entry.location",null);getConfig().set("production.live-tests-approved",false);saveConfig();portals.invalidateLayout();mobs.clear();
    }
    public int ring(Location loc) {
        if(!inWorld(loc))return -1;
        if(sanctuaryColumn(loc.getBlockX(),loc.getBlockZ())&&loc.getBlockY()>=getConfig().getInt("sanctuary.min-y")&&loc.getBlockY()<=getConfig().getInt("sanctuary.max-y"))return 0;
        return layout.ring(loc.getX(),loc.getZ());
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
                sender.sendMessage(message("twilight-plugin-1","Twilight: floating sanctuary; Ring 1 PvE, Rings 2–3 PvPvE."));
                sender.sendMessage("Radii: "+getConfig().getDoubleList("radii")+" | Portals: "+portals.count()+" | "+(accessOpen()?"OPEN":"CLOSED"));return true;
            }
            if(args.length==1&&args[0].equalsIgnoreCase("loot")&&sender instanceof org.bukkit.entity.Player p){menus.loot(p,false);return true;}
            if(args.length==1&&args[0].equalsIgnoreCase("portals")){portals.list(sender);return true;}
            if(sender instanceof org.bukkit.entity.Player player){
                if(args.length==0){travel.entry(player);return true;}
                if(args.length==1&&args[0].equalsIgnoreCase("leave")){if(!travel.extract(player,false))sender.sendMessage(message("twilight-plugin-2","Use an extraction portal after dropping in."));return true;}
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
            if(action.equals("importloot")){if(args.length!=2||!java.util.Set.of("preview","confirm").contains(args[1].toLowerCase(java.util.Locale.ROOT))){sender.sendMessage("/vtz importloot <preview|confirm>");return true;}try{importLoot(sender,args[1].equalsIgnoreCase("confirm"));}catch(RuntimeException ex){sender.sendMessage(ex.getMessage());}return true;}
            if(action.equals("reload")){try{reloadClosed();sender.sendMessage(message("twilight-plugin-4","Twilight configuration reloaded; zone remains closed."));}catch(RuntimeException ex){sender.sendMessage("Reload rejected: "+ex.getMessage());}return true;}
            if(action.equals("rings")&&sender instanceof org.bukkit.entity.Player p){menus.rings(p);return true;}
            if(action.equals("enable")){
                if(!(sender instanceof org.bukkit.command.ConsoleCommandSender)){sender.sendMessage(message("twilight-plugin-5","Console only."));return true;}
                if(!getConfig().getBoolean("production.live-tests-approved",false)){sender.sendMessage(message("twilight-plugin-6","Production tests must be approved in configuration first."));return true;}
                if(!validateLootProviders()){sender.sendMessage("Opening blocked: "+lootProblem);return true;}
                var spawn=travel.location("entry.location");var exit=travel.exit();
                if(!factions.worldExcluded(getConfig().getString("world"))){sender.sendMessage("Opening blocked: add the Twilight world to ValkyriaFactions excluded-worlds and reload Factions.");return true;}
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
            if(action.equals("debug")){sender.sendMessage("LootReady="+lootReady+" "+lootProblem+" CombatTag="+combat.ready()+" Factions="+factions.ready()+" Backpacks="+backpacks.ready()+" Portals="+portals.count()+" Mobs="+mobs.count());return true;}
            if(action.equals("loot")&&sender instanceof org.bukkit.entity.Player p){menus.loot(p,true);return true;}
            if(action.equals("mobs")&&sender instanceof org.bukkit.entity.Player p){menus.mobs(p);return true;}
            if(sender instanceof org.bukkit.entity.Player player){
                switch(action){
                    case "spawnmob" -> {if(args.length<2||args.length>3||(args.length==3&&!args[2].equalsIgnoreCase("elite"))){sender.sendMessage("/vtz spawnmob <type> [elite]");return true;}boolean spawned=mobs.manualSpawn(player,args[1].toLowerCase(java.util.Locale.ROOT),args.length==3);sender.sendMessage(spawned?"Mob spawned.":"Spawn rejected: ring, cap, loot table, safe ground or mob access.");if(spawned)core.audit("MOB_SPAWN",player,args[1],"Manual mob spawn",java.util.Map.of("elite",Boolean.toString(args.length==3)));return true;}
                    case "setcenter" -> {try{setCenter(player);}catch(RuntimeException ex){sender.sendMessage(ex.getMessage());return true;}}
                    case "setsafezone" -> {try{selectSanctuary(player);}catch(Exception ex){sender.sendMessage("Selection rejected: "+ex.getMessage());return true;}}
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
