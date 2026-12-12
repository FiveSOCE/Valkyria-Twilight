package gg.valkyria.twilight;

import java.util.*;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.persistence.PersistentDataType;
import net.kyori.adventure.text.Component;

final class MobEngine implements Listener {
    private final TwilightPlugin plugin;
    private ConfiguredLoot loot;
    void replaceLoot(ConfiguredLoot next){this.loot=Objects.requireNonNull(next);clear();}
    private final RewardDelivery rewards;
    private final NamespacedKey marker;
    private final Random random = new Random();
    private final Map<UUID,Tracked> active = new HashMap<>();
    private final MobAbilities abilities;
    private int spawnTick;
    private final Set<UUID> abilityDamage = new HashSet<>();
    record Tracked(LivingEntity entity, int ring, String type, boolean elite, MobStats stats, Location origin) {}
    MobEngine(TwilightPlugin plugin,ConfiguredLoot loot,RewardDelivery rewards) {
        this.plugin=plugin; this.loot=loot; this.rewards=rewards;
        marker=new NamespacedKey(plugin,"twilight_mob");
        abilities=new MobAbilities(plugin,this);
    }
    void tick() {
        World world=Bukkit.getWorld(plugin.getConfig().getString("world","twilight"));
        if(world==null)return;
        var players=world.getPlayers().stream().filter(p->!p.isDead()&&p.getGameMode()==GameMode.SURVIVAL&&plugin.ring(p.getLocation())>0).toList();
        double despawn=plugin.getConfig().getDouble("spawning.despawn-distance",105);
        for(var it=active.values().iterator();it.hasNext();) {
            var t=it.next();var e=t.entity();
            if(!e.isValid()||e.isDead()){abilities.remove(e.getUniqueId());it.remove();continue;}
            if(players.stream().noneMatch(p->p.getLocation().distanceSquared(e.getLocation())<=despawn*despawn)){e.remove();abilities.remove(e.getUniqueId());it.remove();continue;}
            if(plugin.ring(e.getLocation())!=t.ring())e.teleport(t.origin());
            if(e instanceof Mob mob){
                Player target=players.stream().filter(p->plugin.ring(p.getLocation())==t.ring()&&p.getLocation().distanceSquared(e.getLocation())<=32*32 ).min(Comparator.comparingDouble(p->p.getLocation().distanceSquared(e.getLocation()))).orElse(null);
                if(target!=null){
                    if(mob.getTarget()==null||!mob.getTarget().equals(target))mob.setTarget(target);
                    mob.getPathfinder().moveTo(target,1.15);
                    // Guardians lack a native player attack goal; use normal damage events for melee.
                    if(t.type().equals("guardian")&&e.getLocation().distanceSquared(target.getLocation())<=9&&e.hasLineOfSight(target))abilityHit(t,target,t.stats().damage());
                }
                else {
                    if(mob.getTarget()!=null)mob.setTarget(null);
                    mob.getPathfinder().stopPathfinding();
                }
            }
            abilities.tick(t);
        }
        if(!plugin.mobOpen())return;
        if(++spawnTick<Math.max(1,plugin.getConfig().getInt("spawning.interval-seconds",5)))return;
        spawnTick=0;
        int cap=plugin.getConfig().getInt("spawning.global-cap",1000);
        var shuffled=new ArrayList<>(players);Collections.shuffle(shuffled,random);
        for(Player player:shuffled) {
            if(active.size()>=cap)break;
            int ring=plugin.ring(player.getLocation());
            var caps=plugin.getConfig().getIntegerList("spawning.local-caps");
            if(caps.size()!=3)continue;
            double range=plugin.getConfig().getDouble("spawning.max-distance",35);
            long local=active.values().stream().filter(t->t.ring()==ring&&t.entity().getLocation().distanceSquared(player.getLocation())<=range*range).count();
            int count=(int)Math.min(Math.min(cap-active.size(),caps.get(ring-1)-local),plugin.getConfig().getInt("spawning.pack-size",12));
            Location anchor=surface(player.getLocation(),ring,players);
            if(anchor==null)continue;
            for(int i=0;i<count;i++){
                Location point=anchor.clone().add(random.nextInt(9)-4,0,random.nextInt(9)-4);
                point=ground(point,ring,players);
                if(point!=null && point.distanceSquared(player.getLocation())<=range*range && active.size()<cap) {
                    Location candidate=point;
                    boolean allowed=players.stream().filter(q->plugin.ring(q.getLocation())==ring&&q.getLocation().distanceSquared(candidate)<=range*range).allMatch(q->active.values().stream().filter(t->t.ring()==ring&&t.entity().getLocation().distanceSquared(q.getLocation())<=range*range).count()<caps.get(ring-1));
                    if(allowed)spawn(point,ring);
                }
            }
        }
    }
    private Location surface(Location center,int ring,List<Player> players){
        double min=plugin.getConfig().getDouble("spawning.min-distance",15),max=plugin.getConfig().getDouble("spawning.max-distance",35);
        if(min<0||max<min)return null;
        for(int i=0;i<16;i++){
            double angle=random.nextDouble()*Math.PI*2,d=min+random.nextDouble()*(max-min);
            Location point=ground(center.clone().add(Math.cos(angle)*d,0,Math.sin(angle)*d),ring,players);
            if(point!=null)return point;
        }
        return null;
    }
    private Location ground(Location point,int ring,List<Player> players){
        World w=point.getWorld();int x=point.getBlockX(),z=point.getBlockZ();
        if(!w.isChunkLoaded(x>>4,z>>4))return null;
        int y=plugin.combatSurfaceY(w,x,z);
        Location loc=new Location(w,x+.5,y,z+.5);
        if(plugin.ring(loc)!=ring||!loc.getBlock().isPassable()||!loc.clone().add(0,1,0).getBlock().isPassable())return null;
        var floor=loc.clone().subtract(0,1,0).getBlock();
        if(!floor.getType().isSolid()||floor.isLiquid()||loc.getBlock().isLiquid())return null;
        double min=plugin.getConfig().getDouble("spawning.min-distance",15);
        if(players.stream().anyMatch(p->p.getLocation().distanceSquared(loc)<min*min))return null;
        return loc;
    }
    private MobStats.Multipliers multipliers(String path){
        var c=plugin.getConfig();
        return new MobStats.Multipliers(c.getDouble(path+".health",1),c.getDouble(path+".damage",1),c.getDouble(path+".speed",1),c.getDouble(path+".xp",1));
    }
    private void spawn(Location loc,int ring){
        var root=plugin.getConfig().getConfigurationSection("mobs");if(root==null)return;
        var types=root.getKeys(false).stream().filter(k->root.getInt(k+".min-ring")<=ring).toList();
        if(types.isEmpty())return;
        String type=types.get(random.nextInt(types.size()));
        var chances=plugin.getConfig().getDoubleList("spawning.elite-chances");
        boolean elite=chances.size()==3&&random.nextDouble()<chances.get(ring-1);
        spawnType(loc,ring,type,elite);
    }
    boolean manualSpawn(Player actor,String type,boolean elite){
        int ring=plugin.ring(actor.getLocation());
        if(ring<1||!plugin.mobOpen()||active.size()>=plugin.getConfig().getInt("spawning.global-cap",1000))return false;
        Location loc=surface(actor.getLocation(),ring,actor.getWorld().getPlayers());
        return loc!=null&&spawnType(loc,ring,type,elite);
    }
    private boolean spawnType(Location loc,int ring,String type,boolean elite){
        var c=plugin.getConfig().getConfigurationSection("mobs."+type);
        if(c==null||c.getInt("min-ring")>ring||!loot.available(ring,elite))return false;
        var stats=new MobStats(c.getDouble("health"),c.getDouble("damage"),c.getDouble("speed"),c.getInt("xp")).scale(multipliers("rings."+ring),elite?multipliers("elite"):new MobStats.Multipliers(1,1,1,1));
        EntityType entityType=EntityType.valueOf(c.getString("entity"));
        if(type.equals("stalker")&&entityType==EntityType.SPIDER)entityType=EntityType.HUSK;
        if(entityType==EntityType.SPIDER||entityType==EntityType.CAVE_SPIDER||entityType==EntityType.CREEPER)return false;
        Entity spawned=loc.getWorld().spawnEntity(loc,entityType,CreatureSpawnEvent.SpawnReason.CUSTOM,entity->{entity.getPersistentDataContainer().set(marker,PersistentDataType.BYTE,(byte)1);if(entity instanceof Zombie zombie)zombie.setAdult();});
        if(!(spawned instanceof LivingEntity e)||!e.isValid()){spawned.remove();return false;}
        e.getPersistentDataContainer().set(marker,PersistentDataType.BYTE,(byte)1);
        set(e,Attribute.MAX_HEALTH,Math.min(1024,stats.health()));
        set(e,Attribute.ATTACK_DAMAGE,stats.damage());
        set(e,Attribute.MOVEMENT_SPEED,stats.speed());
        var max=e.getAttribute(Attribute.MAX_HEALTH);
        if(max!=null)e.setHealth(max.getValue());
        e.setCanPickupItems(false);e.setPersistent(false);e.setCollidable(false);
        e.setGlowing(elite);e.setCustomNameVisible(true);
        var t=new Tracked(e,ring,type,elite,stats,loc.clone());
        active.put(e.getUniqueId(),t);equip(t);name(t);return true;
    }
    private void set(LivingEntity e,Attribute a,double value){var attr=e.getAttribute(a);if(attr!=null)attr.setBaseValue(value);}
    private void name(Tracked t){
        String type=t.type();t.entity().customName(Component.text((t.elite()?"✦ ELITE ":"")+"Twilight "+Character.toUpperCase(type.charAt(0))+type.substring(1)+" | "+(int)Math.ceil(t.entity().getHealth()*t.stats().health()/t.entity().getAttribute(Attribute.MAX_HEALTH).getValue())+" HP"));
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void damage(EntityDamageEvent e){
        var t=active.get(e.getEntity().getUniqueId());if(t==null)return;
        if(e.getCause()==EntityDamageEvent.DamageCause.FIRE_TICK||e.getCause()==EntityDamageEvent.DamageCause.FIRE)e.setCancelled(true);
        else {
            var max=t.entity().getAttribute(Attribute.MAX_HEALTH);
            if(max!=null&&max.getValue()<t.stats().health())e.setDamage(e.getDamage()*max.getValue()/t.stats().health());
            Bukkit.getScheduler().runTask(plugin,()->{if(t.entity().isValid()&&!t.entity().isDead())name(t);});
        }
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void assist(EntityDamageByEntityEvent e){
        var attacked=active.get(e.getEntity().getUniqueId());if(attacked==null)return;
        Entity source=e.getDamager();if(source instanceof Projectile projectile&&projectile.getShooter() instanceof Entity shooter)source=shooter;
        if(!(source instanceof Player player)||player.getGameMode()!=GameMode.SURVIVAL||plugin.ring(player.getLocation())!=attacked.ring())return;
        double radius=plugin.getConfig().getDouble("spawning.assist-radius",12);
        for(Entity nearby:attacked.entity().getNearbyEntities(radius,radius,radius)){
            var other=active.get(nearby.getUniqueId());
            if(other!=null&&other.ring()==attacked.ring()&&nearby instanceof Mob ally&&ally.isValid()&&!ally.isDead()&&ally.getTarget()==null&&ally.hasLineOfSight(player))ally.setTarget(player);
        }
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void hit(EntityDamageByEntityEvent e){
        Entity source=e.getDamager();
        if(source instanceof Projectile p&&p.getShooter() instanceof Entity shooter)source=shooter;
        var t=active.get(source.getUniqueId());
        if(t!=null&&!(e.getDamager() instanceof Arrow arrow&&arrow.getPersistentDataContainer().has(new NamespacedKey(plugin,"ability_arrow"),PersistentDataType.BYTE))&&!abilityDamage.contains(source.getUniqueId()))e.setDamage(abilities.attackDamage(t));
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void transform(EntityTransformEvent e){if(active.containsKey(e.getEntity().getUniqueId()))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGHEST)
    public void death(EntityDeathEvent e){
        var t=active.remove(e.getEntity().getUniqueId());
        abilities.remove(e.getEntity().getUniqueId());
        if(t==null){
            if(e.getEntity().getPersistentDataContainer().has(marker,PersistentDataType.BYTE)){e.getDrops().clear();e.setDroppedExp(0);}
            return;
        }
        e.getDrops().clear();e.setDroppedExp(0);
        Player killer=e.getEntity().getKiller();
        if(killer==null||plugin.ring(killer.getLocation())!=t.ring()||!loot.available(t.ring(),t.elite()))return;
        // Require a player-attributed final hit, not a delayed environmental death.
        if(!(e.getEntity().getLastDamageCause() instanceof EntityDamageByEntityEvent hit))return;
        Entity source=hit.getDamager();
        if(source instanceof Projectile projectile&&projectile.getShooter() instanceof Entity shooter)source=shooter;
        if(!source.getUniqueId().equals(killer.getUniqueId()))return;
        int rolls=t.elite()?plugin.getConfig().getInt("elite.loot-rolls",2):1;
        for(int i=0;i<rolls;i++){
            ConfiguredLoot.RewardItem reward;
            try{reward=loot.roll(t.ring(),t.elite(),random,killer);}catch(RuntimeException ex){plugin.getLogger().severe("Reward issuance failed for "+killer.getUniqueId()+": "+ex);continue;}
            rewards.give(killer,reward.item());
            if(reward.rare())plugin.rareReward(killer,reward.item(),t.ring(),t.elite());
        }
        killer.giveExp(t.stats().xp());
        plugin.statistics().mob(killer,t.ring(),t.elite());
    }
    void clear(){active.values().forEach(t->t.entity().remove());active.clear();abilities.clear();}
    Collection<Tracked> tracked(){return active.values();}
    boolean tracked(UUID id){return active.containsKey(id);}
    void abilityHit(Tracked t,Player player,double damage){
        if(!t.entity().isValid()||t.entity().isDead()||player.isDead()||plugin.ring(player.getLocation())!=t.ring())return;
        UUID id=t.entity().getUniqueId();abilityDamage.add(id);
        try{player.damage(damage,t.entity());}finally{abilityDamage.remove(id);}
    }
    private void equip(Tracked t){
        var eq=t.entity().getEquipment();if(eq==null)return;
        String tier=switch(t.ring()){case 1->"LEATHER";case 2->"CHAINMAIL";case 3->"DIAMOND";default->"IRON";};
        if(Set.of("warrior","archer","assassin","berserker").contains(t.type())){
            eq.setHelmet(new org.bukkit.inventory.ItemStack(Material.valueOf(tier+"_HELMET")));
            eq.setChestplate(new org.bukkit.inventory.ItemStack(Material.valueOf(tier+"_CHESTPLATE")));
            eq.setLeggings(new org.bukkit.inventory.ItemStack(Material.valueOf(tier+"_LEGGINGS")));
            eq.setBoots(new org.bukkit.inventory.ItemStack(Material.valueOf(tier+"_BOOTS")));
            String weaponTier=switch(t.ring()){case 1->"WOODEN";case 2->"STONE";case 3->"IRON";default->"DIAMOND";};
            Material weapon=t.type().equals("archer")?Material.BOW:Material.valueOf(weaponTier+(t.type().equals("berserker")?"_AXE":"_SWORD"));
            eq.setItemInMainHand(new org.bukkit.inventory.ItemStack(weapon));
        }
        var overrides=plugin.getConfig().getConfigurationSection("mobs."+t.type()+".equipment."+t.ring());
        if(overrides!=null)for(String slot:overrides.getKeys(false)){
            Material mat=Material.matchMaterial(overrides.getString(slot,"AIR"));if(mat==null||(!mat.isAir()&&!mat.isItem()))continue;
            var item=mat.isAir()?null:new org.bukkit.inventory.ItemStack(mat);
            switch(slot){case "helmet"->eq.setHelmet(item);case "chestplate"->eq.setChestplate(item);case "leggings"->eq.setLeggings(item);case "boots"->eq.setBoots(item);case "main-hand"->eq.setItemInMainHand(item);case "off-hand"->eq.setItemInOffHand(item);}
        }
        var effects=plugin.getConfig().getMapList("mobs."+t.type()+".effects");
        for(var effect:effects){
            var key=NamespacedKey.fromString(String.valueOf(effect.get("type")));
            var effectType=key==null?null:Registry.EFFECT.get(key);
            if(effectType==null)continue;
            int amplifier=effect.get("amplifier") instanceof Number n?Math.max(0,Math.min(10,n.intValue())):0;
            eapply(t.entity(),effectType,amplifier);
        }
        eq.setHelmetDropChance(0);eq.setChestplateDropChance(0);eq.setLeggingsDropChance(0);eq.setBootsDropChance(0);eq.setItemInMainHandDropChance(0);eq.setItemInOffHandDropChance(0);
    }
    private void eapply(LivingEntity entity,org.bukkit.potion.PotionEffectType type,int amplifier){entity.addPotionEffect(new org.bukkit.potion.PotionEffect(type,org.bukkit.potion.PotionEffect.INFINITE_DURATION,amplifier,false,false));}
    int count(){return active.size();}
}
