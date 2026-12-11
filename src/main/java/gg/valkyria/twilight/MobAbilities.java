package gg.valkyria.twilight;

import java.util.*;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.*;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;
import org.bukkit.configuration.ConfigurationSection;

/** Main-thread ability scheduler. All damage uses normal Bukkit damage events. */
final class MobAbilities {
    private final TwilightPlugin plugin;
    private final MobEngine engine;
    private final Map<UUID,Long> next=new HashMap<>();
    private final Map<UUID,Long> healed=new HashMap<>();
    MobAbilities(TwilightPlugin plugin,MobEngine engine){this.plugin=plugin;this.engine=engine;}
    void remove(UUID id){next.remove(id);healed.remove(id);}
    void clear(){next.clear();healed.clear();}
    private double power(MobEngine.Tracked t){return t.elite()?plugin.getConfig().getDouble("elite.ability-strength",1.5):1;}
    private ConfigurationSection config(MobEngine.Tracked t){return plugin.getConfig().getConfigurationSection("mobs."+t.type());}
    private boolean rage(MobEngine.Tracked t){
        var c=config(t);var a=t.entity().getAttribute(Attribute.MAX_HEALTH);
        return t.type().equals("berserker")&&c!=null&&a!=null&&t.entity().getHealth()<=a.getValue()*c.getDouble("rage-threshold",.2);
    }
    double attackDamage(MobEngine.Tracked t){return t.stats().damage()*(rage(t)?1+config(t).getDouble("rage-damage",.15)*power(t):1);}
    private List<Player> nearby(MobEngine.Tracked t,Location at,double radius){
        return at.getWorld().getPlayers().stream().filter(p->!p.isDead()&&p.getGameMode()==GameMode.SURVIVAL&&plugin.ring(p.getLocation())==t.ring()&&p.getLocation().distanceSquared(at)<=radius*radius).toList();
    }
    private void signal(Location at){at.getWorld().spawnParticle(Particle.PORTAL,at.clone().add(0,1,0),15,.5,.5,.5,0);at.getWorld().playSound(at,Sound.ENTITY_ENDERMAN_TELEPORT,.5f,1.2f);}
    void tick(MobEngine.Tracked t){
        var e=t.entity();var c=config(t);if(c==null||!c.getBoolean("ability-enabled",true))return;
        if(t.type().equals("berserker")){
            var speed=e.getAttribute(Attribute.MOVEMENT_SPEED);if(speed!=null)speed.setBaseValue(t.stats().speed()*(rage(t)?1+c.getDouble("rage-speed",.15)*power(t):1));return;
        }
        long now=System.currentTimeMillis();if(now<next.getOrDefault(e.getUniqueId(),0L))return;
        var candidates=nearby(t,e.getLocation(),12);
        Player target=candidates.stream().min(Comparator.comparingDouble(p->p.getLocation().distanceSquared(e.getLocation()))).orElse(null);
        if(target==null)return;
        double strength=power(t);
        boolean used=true;
        switch(t.type()){
            case "warrior" -> {
                if(e.getLocation().distanceSquared(target.getLocation())>9){used=false;break;}
                target.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS,(int)Math.round(c.getDouble("weakness-seconds",3)*20*strength),0));
            }
            case "archer" -> {
                int count=Math.max(1,c.getInt("arrows",5));
                Vector direction=target.getEyeLocation().toVector().subtract(e.getEyeLocation().toVector()).normalize();
                for(int i=0;i<count;i++){
                    double spread=(i-(count-1)/2.0)*.10;
                    Vector velocity=direction.clone().rotateAroundY(spread).multiply(1.6);
                    Arrow arrow=e.launchProjectile(Arrow.class,velocity);arrow.setDamage(t.stats().damage()*strength);arrow.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
                    arrow.getPersistentDataContainer().set(new NamespacedKey(plugin,"ability_arrow"),org.bukkit.persistence.PersistentDataType.BYTE,(byte)1);
                }
            }
            case "assassin" -> {
                if(!e.hasLineOfSight(target)){used=false;break;}
                Vector dir=target.getLocation().toVector().subtract(e.getLocation().toVector());if(dir.lengthSquared()>0)e.setVelocity(dir.normalize().multiply(.9).setY(.15));
                double damage=t.stats().damage()*c.getDouble("strike-multiplier",1.25)*strength;
                Bukkit.getScheduler().runTaskLater(plugin,()->{
                    if(!engine.tracked(e.getUniqueId())||!e.isValid()||e.isDead()||target.isDead()||!target.isOnline()||!target.getWorld().equals(e.getWorld())||plugin.ring(e.getLocation())!=t.ring()||plugin.ring(target.getLocation())!=t.ring())return;
                    if(e.hasLineOfSight(target)&&e.getLocation().distanceSquared(target.getLocation())<=9)engine.abilityHit(t,target,damage);
                },6L);
            }
            case "guardian" -> {
                var victims=nearby(t,e.getLocation(),c.getDouble("radius",4));if(victims.isEmpty()){used=false;break;}
                for(Player p:victims){engine.abilityHit(t,p,c.getDouble("slam-damage",6)*strength);Vector dir=p.getLocation().toVector().subtract(e.getLocation().toVector());if(dir.lengthSquared()>0)p.setVelocity(dir.normalize().multiply(c.getDouble("knockback",1)*strength).setY(.35));}
            }
            case "priest" -> {
                boolean any=false;
                for(var other:engine.tracked()){
                    if(other.ring()!=t.ring()||other.type().equals("priest")||other.entity().isDead()||!other.entity().isValid())continue;
                    if(other.entity().getLocation().distanceSquared(e.getLocation())>Math.pow(c.getDouble("radius",5),2))continue;
                    var max=other.entity().getAttribute(Attribute.MAX_HEALTH);if(max==null||other.entity().getHealth()>=max.getValue()||now<healed.getOrDefault(other.entity().getUniqueId(),0L))continue;
                    other.entity().setHealth(Math.min(max.getValue(),other.entity().getHealth()+max.getValue()*c.getDouble("heal-fraction",.05)*strength));
                    healed.put(other.entity().getUniqueId(),now+Math.round(c.getDouble("cooldown",20)*1000));any=true;
                }
                used=any;
            }
            case "sorcerer" -> {
                Location area=target.getLocation().clone();double radius=c.getDouble("radius",3),damage=c.getDouble("blast-damage",8)*strength;
                signal(area);
                Bukkit.getScheduler().runTaskLater(plugin,()->{if(!engine.tracked(e.getUniqueId())||!e.isValid()||e.isDead()||plugin.ring(e.getLocation())!=t.ring())return;signal(area);for(Player p:nearby(t,area,radius))engine.abilityHit(t,p,damage);},Math.max(1,Math.round(c.getDouble("warning-seconds",2)*20)));
            }
            case "stalker" -> {
                var victims=nearby(t,e.getLocation(),c.getDouble("radius",3));if(victims.isEmpty()){used=false;break;}
                for(Player p:victims)p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS,(int)Math.round(c.getDouble("slow-seconds",3)*20*strength),0));
            }
            default -> used=false;
        }
        if(used){signal(e.getLocation());next.put(e.getUniqueId(),now+Math.max(1000,Math.round(c.getDouble("cooldown",15)*1000*(t.elite()?plugin.getConfig().getDouble("elite.cooldown",.8):1))));}
    }
}
