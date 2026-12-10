package gg.valkyria.twilight;

import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

public final class TwilightPlugin extends JavaPlugin {
    private RingLayout layout;
    @Override public void onEnable() {
        saveDefaultConfig();
        try { loadLayout(); } catch (IllegalArgumentException e) {
            getLogger().severe(e.getMessage()); getServer().getPluginManager().disablePlugin(this); return;
        }
        getServer().getPluginManager().registerEvents(new ZoneProtection(this), this);
        getLogger().warning("Development foundation only. Entry remains disabled until protection and integrations are implemented.");
    }
    private void loadLayout() {
        layout = new RingLayout(getConfig().getDouble("center.x"),getConfig().getDouble("center.z"),getConfig().getDoubleList("radii"));
    }
    public int ring(Location loc) {
        return loc.getWorld()!=null && loc.getWorld().getName().equals(getConfig().getString("world")) ? layout.ring(loc.getX(),loc.getZ()) : -1;
    }
    @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args) {
        if(command.getName().equals("vtz") && args.length==1 && args[0].equalsIgnoreCase("status")) {
            sender.sendMessage("ValkyriaTwilight: development foundation; entry disabled. World: "+getConfig().getString("world")); return true;
        }
        sender.sendMessage("Twilight Zone is not yet open."); return true;
    }
}
