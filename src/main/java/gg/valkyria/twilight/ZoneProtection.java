package gg.valkyria.twilight;

import java.util.Set;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.event.inventory.*;
import org.bukkit.projectiles.ProjectileSource;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.Material;

/** World-scoped baseline protections. Combat-tag and faction adapters are still required before opening. */
final class ZoneProtection implements Listener {
    private final TwilightPlugin plugin;
    ZoneProtection(TwilightPlugin plugin){this.plugin=plugin;}
    private boolean zone(Location l){return l!=null && l.getWorld()!=null && l.getWorld().getName().equals(plugin.getConfig().getString("world"));}
    private boolean bypass(Player p){return p.hasPermission("valkyriatwilight.bypass");}
    private boolean restricted(Player p){return zone(p.getLocation())&&!bypass(p);}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void breakBlock(BlockBreakEvent e){if(zone(e.getBlock().getLocation())&&!bypass(e.getPlayer()))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void place(BlockPlaceEvent e){if(zone(e.getBlock().getLocation())&&!bypass(e.getPlayer()))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void bucket(PlayerBucketEmptyEvent e){if(restricted(e.getPlayer()))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void fill(PlayerBucketFillEvent e){if(restricted(e.getPlayer()))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void fish(PlayerFishEvent e){if(restricted(e.getPlayer()))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void consume(PlayerItemConsumeEvent e){if(restricted(e.getPlayer())&&e.getItem().getType()==Material.CHORUS_FRUIT)e.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void fly(PlayerToggleFlightEvent e){if(restricted(e.getPlayer())&&e.isFlying())e.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void glide(EntityToggleGlideEvent e){if(e.getEntity() instanceof Player p&&restricted(p)&&e.isGliding())e.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void spawn(CreatureSpawnEvent e){if(zone(e.getLocation())&&(plugin.ring(e.getLocation())<=0||e.getSpawnReason()!=CreatureSpawnEvent.SpawnReason.CUSTOM||!e.getEntity().getPersistentDataContainer().has(new org.bukkit.NamespacedKey(plugin,"twilight_mob"),org.bukkit.persistence.PersistentDataType.BYTE)))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void terrain(EntityChangeBlockEvent e){if(zone(e.getBlock().getLocation())&&!(e.getEntity() instanceof Player p&&bypass(p)))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void explode(EntityExplodeEvent e){if(zone(e.getLocation()))e.blockList().clear();}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void blockExplode(BlockExplodeEvent e){if(zone(e.getBlock().getLocation()))e.blockList().clear();}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void open(InventoryOpenEvent e){if(e.getPlayer() instanceof Player p&&restricted(p)&&e.getInventory().getType()==InventoryType.ENDER_CHEST)e.setCancelled(true);}
    private boolean twilightMob(Entity entity){return entity.getPersistentDataContainer().has(new org.bukkit.NamespacedKey(plugin,"twilight_mob"),org.bukkit.persistence.PersistentDataType.BYTE);}
    private Entity source(Entity entity){
        if(entity instanceof Projectile projectile){ProjectileSource shooter=projectile.getShooter();if(shooter instanceof Entity s)return s;}
        if(entity instanceof TNTPrimed t&&t.getSource()!=null)return t.getSource();
        if(entity instanceof AreaEffectCloud c&&c.getSource() instanceof Entity s)return s;
        return entity;
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void damage(EntityDamageByEntityEvent e){
        Entity attacker=source(e.getDamager()),victim=e.getEntity();
        if(!zone(victim.getLocation())&&!zone(attacker.getLocation()))return;
        if(twilightMob(attacker)&&!(victim instanceof Player)){e.setCancelled(true);return;}
        int a=plugin.ring(attacker.getLocation()),v=plugin.ring(victim.getLocation());
        if(e.getDamager() instanceof Projectile && plugin.ring(e.getDamager().getLocation())==0){e.setCancelled(true);return;}
        if(a<0||v<0||v==0||a==0){e.setCancelled(true);return;}
        if(attacker instanceof Player&&victim instanceof Player){
            if(!RingLayout.pvp(a)||!RingLayout.pvp(v)||!plugin.factions().canFight(attacker.getUniqueId(),victim.getUniqueId()))e.setCancelled(true);
        }else if(a!=v)e.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void target(EntityTargetLivingEntityEvent e){if(zone(e.getEntity().getLocation())&&e.getTarget()!=null&&
        (plugin.ring(e.getEntity().getLocation())!=plugin.ring(e.getTarget().getLocation())||plugin.ring(e.getTarget().getLocation())<=0||
        (twilightMob(e.getEntity())&&(!(e.getTarget() instanceof Player p)||p.isDead()||p.getGameMode()!=org.bukkit.GameMode.SURVIVAL))))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void move(PlayerMoveEvent e){
        if(!zone(e.getFrom())||e.getTo()==null||bypass(e.getPlayer()))return;
        if(e instanceof PlayerTeleportEvent)return;
        if(!zone(e.getTo())||plugin.ring(e.getTo())<0||(plugin.ring(e.getFrom())>0&&plugin.ring(e.getTo())==0)|| (RingLayout.pvp(plugin.ring(e.getFrom()))&&!RingLayout.pvp(plugin.ring(e.getTo()))&&plugin.combat().tagged(e.getPlayer().getUniqueId())))e.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void pearl(ProjectileLaunchEvent e){
        if(e.getEntity().getShooter() instanceof Entity shooter && zone(shooter.getLocation())
                &&(e.getEntity() instanceof EnderPearl || plugin.ring(shooter.getLocation())==0))e.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void teleport(PlayerTeleportEvent e){
        if(e.getCause()==PlayerTeleportEvent.TeleportCause.ENDER_PEARL&&(zone(e.getFrom())||zone(e.getTo()))){e.setCancelled(true);return;}
        if(bypass(e.getPlayer()))return;
        if(plugin.travel().authorized(e.getPlayer(),e.getTo()))return;
        if(zone(e.getFrom())||zone(e.getTo()))e.setCancelled(true);
    }
}
