package gg.valkyria.twilight;

import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

public final class TwilightPlugin extends JavaPlugin {
    private RingLayout layout;
    private MobEngine mobs;
    @Override public void onEnable() {
        saveDefaultConfig();
        try { loadLayout(); } catch (IllegalArgumentException e) {
            getLogger().severe(e.getMessage()); getServer().getPluginManager().disablePlugin(this); return;
        }
        getServer().getPluginManager().registerEvents(new ZoneProtection(this), this);
        try {
            var loot=new ConfiguredLoot(getConfig().getConfigurationSection("loot"));
            mobs=new MobEngine(this,loot,new RewardDelivery((player,item)->item));
            getServer().getPluginManager().registerEvents(mobs,this);
            long interval=Math.max(1,getConfig().getLong("spawning.interval-seconds",5))*20L;
            getServer().getScheduler().runTaskTimer(this,mobs::tick,interval,interval);
        } catch(RuntimeException e){
            getLogger().severe("Invalid mob/loot configuration: "+e.getMessage());
            getServer().getPluginManager().disablePlugin(this);return;
        }
        getLogger().warning("Development foundation only. Entry remains disabled until protection and integrations are implemented.");
    }
    @Override public void onDisable(){if(mobs!=null)mobs.clear();}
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
        sender.sendMessage("Twilight Zone is not yet open."); return true;
    }
}
