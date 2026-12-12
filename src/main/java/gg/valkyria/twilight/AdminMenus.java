package gg.valkyria.twilight;

import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.configuration.ConfigurationSection;
import net.kyori.adventure.text.Component;

/** Server-owned GUI actions. All edits are validated before applying to the live configuration. */
final class AdminMenus implements Listener {
    private final TwilightPlugin plugin;
    private record Menu(String type,int ring,boolean elite,int page,String mob,boolean edit,Map<Integer,String> actions,Inventory[] ref) implements InventoryHolder {
        @Override public Inventory getInventory(){return ref[0];}
    }
    AdminMenus(TwilightPlugin plugin){this.plugin=plugin;}
    private Menu menu(String type,int ring,boolean elite,int page,String mob,boolean edit,int size,String title){
        Menu m=new Menu(type,ring,elite,page,mob,edit,new HashMap<>(),new Inventory[1]);
        m.ref()[0]=Bukkit.createInventory(m,size,Component.text(plugin.getConfig().getString("gui-titles."+type,title).replace("{mob}",mob).replace("{ring}",Integer.toString(ring)).replace("{title}",title)));return m;
    }
    private void button(Menu m,int slot,Material material,String label,List<String> lore,String action){
        ItemStack item=new ItemStack(material);ItemMeta meta=item.getItemMeta();
        String key="gui-text."+m.type()+"."+action.split(":")[0];
        meta.displayName(Component.text(plugin.getConfig().getString(key+".name","{name}").replace("{name}",label)));
        var configured=plugin.getConfig().getStringList(key+".lore");
        var lines=new ArrayList<String>();
        if(!plugin.getConfig().contains(key+".lore"))lines.addAll(lore);
        else for(String line:configured){if(line.equals("{lore}"))lines.addAll(lore);else lines.add(line.replace("{name}",label));}
        meta.lore(lines.stream().map(Component::text).toList());item.setItemMeta(meta);
        m.getInventory().setItem(slot,item);m.actions().put(slot,action);
    }
    private String table(int ring,boolean elite){return "loot."+ring+"."+(elite?"elite":"normal");}
    void loot(Player p,boolean edit){
        Menu m=menu("tables",0,false,0,"",edit,27,"Twilight | Loot tables");
        for(int ring=1;ring<=3;ring++)for(boolean elite:List.of(false,true)){
            String key=table(ring,elite);
            button(m,(ring-1)*2+(elite?1:0),elite?Material.GOLD_BLOCK:Material.CHEST,"Ring "+ring+" | "+(elite?"Elite":"Normal"),
            List.of("Entries: "+plugin.getConfig().getMapList(key+".entries").size(),plugin.getConfig().getBoolean(key+".enabled",true)?"Enabled":"Disabled"),"table:"+ring+":"+elite);
        }
        p.openInventory(m.getInventory());
    }
    private void tableMenu(Player p,int ring,boolean elite,int page,boolean edit){
        String key=table(ring,elite);var rows=plugin.getConfig().getMapList(key+".entries");
        int pages=Math.max(1,(rows.size()+44)/45);page=Math.max(0,Math.min(pages-1,page));
        Menu m=menu("entries",ring,elite,page,"",edit,54,"Twilight | Ring "+ring+(elite?" Elite":" Normal"));
        double total=rows.stream().mapToDouble(r->number(r,"weight",1)).sum();
        for(int i=page*45;i<Math.min(rows.size(),(page+1)*45);i++){
            Map<?,?> row=rows.get(i);ItemStack item=stack(row);
            if(item==null)continue;
            item=item.clone();item.setAmount(1);ItemMeta meta=item.getItemMeta();
            var lore=new ArrayList<Component>();if(meta.lore()!=null)lore.addAll(meta.lore());
            double weight=number(row,"weight",1);
            lore.add(Component.text("Weight: "+weight+" | Chance: "+String.format(Locale.ROOT,"%.3f%%",total>0?100*weight/total:0)));
            lore.add(Component.text("Quantity: "+number(row,"min",1)+"–"+number(row,"max",1)));
            if(Boolean.TRUE.equals(row.get("rare")))lore.add(Component.text("Rare reward announcement enabled"));
            if(edit)lore.add(Component.text("Click to edit reward"));
            meta.lore(lore);item.setItemMeta(meta);int slot=i%45;
            m.getInventory().setItem(slot,item);if(edit)m.actions().put(slot,"entry:"+i);
        }
        button(m,45,Material.ARROW,"Back",List.of(),"back");
        button(m,46,Material.PAPER,"Previous page",List.of(),"prev");
        button(m,52,Material.PAPER,"Next page",List.of(),"next");
        if(edit){
            button(m,49,Material.NETHER_STAR,"Add native reward",List.of("Configure a reward factory"),"factory");
            button(m,48,Material.LIME_DYE,"Add held item",List.of("Copies main hand with all metadata.","Or shift-click any item in your inventory."),"add");
            button(m,50,Material.LEVER,"Toggle table",List.of(plugin.getConfig().getBoolean(key+".enabled",true)?"Enabled":"Disabled"),"toggle");
        }
        p.openInventory(m.getInventory());
    }
    private final Map<UUID,FactoryDraft> drafts=new HashMap<>();
    private record FactoryDraft(int ring,boolean elite,Map<String,Object> row,String field){}
    private void factoryMenu(Player p,int ring,boolean elite){
        Menu m=menu("factory",ring,elite,0,"",true,27,"Twilight | Native rewards");
        int slot=0;
        for(String kind:List.of("spawner","rune","money-note","xp-voucher","custom-item","crate-key","booster")){
            if((kind.equals("booster")&&ring<3)||((kind.equals("custom-item")||kind.equals("crate-key"))&&ring<2))continue;
            button(m,slot++,Material.PAPER,kind,List.of("Click to configure"),"kind:"+kind);
        }
        button(m,26,Material.ARROW,"Back",List.of(),"back");p.openInventory(m.getInventory());
    }
    private void snapshotDraft(Player p,Menu m,ItemStack original){
        if(original==null||original.getType().isAir())return;
        ItemStack copy=original.clone();
        var row=new LinkedHashMap<String,Object>();row.put("item",copy);row.put("weight",1.0);row.put("min",copy.getAmount());row.put("max",copy.getAmount());
        var draft=new FactoryDraft(m.ring(),m.elite(),row,"");drafts.put(p.getUniqueId(),draft);factoryEdit(p,draft);
    }
    private void factoryEdit(Player p,FactoryDraft draft){
        var row=draft.row();boolean snapshot=row.get("item") instanceof ItemStack;String kind=snapshot?"Item snapshot":(String)row.get("factory");
        Menu m=menu("factory-edit",draft.ring(),draft.elite(),0,"",true,27,"Twilight | "+kind);
        int slot=0;
        var fields=new ArrayList<String>();if(snapshot){fields.add("min");fields.add("max");m.getInventory().setItem(13,((ItemStack)row.get("item")).clone());}else if(!Set.of("money-note","xp-voucher").contains(kind))fields.add("id");
        if(kind.equals("spawner"))fields.add("spawner-stack");
        if(kind.equals("rune"))fields.add("level");
        if(Set.of("money-note","xp-voucher").contains(kind))fields.add("value");
        if(kind.equals("booster"))fields.addAll(List.of("multiplier","seconds"));
        fields.add("weight");
        for(String field:fields)button(m,slot++,Material.PAPER,field,List.of("Current: "+row.getOrDefault(field,"unset"),"Click then enter value in chat"),"field:"+field);
        button(m,21,Material.BELL,"Rare reward",List.of("Current: "+row.getOrDefault("rare",false)),"rare");
        button(m,23,Material.EMERALD,"Save reward",List.of("Validate and add to loot table"),"save");
        button(m,26,Material.ARROW,"Cancel",List.of(),"back");p.openInventory(m.getInventory());
    }
    @EventHandler(priority=EventPriority.LOWEST)
    public void factoryInput(org.bukkit.event.player.AsyncPlayerChatEvent event){
        UUID id=event.getPlayer().getUniqueId();
        FactoryDraft draft=awaiting.remove(id);if(draft==null)return;
        event.setCancelled(true);String raw=event.getMessage().trim();
        Bukkit.getScheduler().runTask(plugin,()->{
            Player p=event.getPlayer();if(!p.isOnline()||!p.hasPermission("valkyriatwilight.admin"))return;
            try{
                if(!raw.equalsIgnoreCase("cancel")){
                    Object value=switch(draft.field()){case "id"->raw;case "weight","multiplier"->Double.parseDouble(raw);default->Long.parseLong(raw);};
                    draft.row().put(draft.field(),value);
                }
            }catch(NumberFormatException ex){p.sendMessage("Invalid number.");}
            factoryEdit(p,draft);
        });
    }
    private final Map<UUID,FactoryDraft> awaiting=new java.util.concurrent.ConcurrentHashMap<>();
    @EventHandler public void quit(org.bukkit.event.player.PlayerQuitEvent e){drafts.remove(e.getPlayer().getUniqueId());awaiting.remove(e.getPlayer().getUniqueId());}
    private static double number(Map<?,?> row,String key,double fallback){Object v=row.get(key);return v instanceof Number n?n.doubleValue():fallback;}
    private ItemStack stack(Map<?,?> row){
        if(row.containsKey("factory"))return SuiteRewards.preview(row);
        if(row.get("item") instanceof ItemStack item)return item.clone();
        Material mat=Material.matchMaterial(String.valueOf(row.get("material")));
        return mat==null||!mat.isItem()||mat.isAir()?null:new ItemStack(mat);
    }
    private List<Map<String,Object>> entries(String key){
        var result=new ArrayList<Map<String,Object>>();
        for(Map<?,?> row:plugin.getConfig().getMapList(key+".entries")){
            Map<String,Object> copy=new LinkedHashMap<>();row.forEach((k,v)->copy.put(String.valueOf(k),v));result.add(copy);
        }return result;
    }
    private void entryMenu(Player p,int ring,boolean elite,int index){
        var rows=entries(table(ring,elite));if(index<0||index>=rows.size()){tableMenu(p,ring,elite,0,true);return;}
        var row=rows.get(index);Menu m=menu("entry",ring,elite,index,"",true,27,"Twilight | Edit reward");
        for(int i=0;i<3;i++){
            String field=List.of("weight","min","max").get(i);
            button(m,i*9,Material.RED_DYE,"Decrease "+field,List.of("Current: "+number(row,field,1)),"change:"+field+":-1");
            button(m,i*9+2,Material.LIME_DYE,"Increase "+field,List.of("Current: "+number(row,field,1)),"change:"+field+":1");
        }
        button(m,16,Material.BELL,"Toggle rare announcement",List.of("Current: "+Boolean.TRUE.equals(row.get("rare"))),"rare");
        button(m,7,Material.BARRIER,"Remove reward",List.of("Shift-click to confirm"),"delete");
        button(m,26,Material.ARROW,"Back",List.of(),"back");p.openInventory(m.getInventory());
    }
    void mobs(Player p){
        Menu m=menu("mobs",0,false,0,"",true,27,"Twilight | Mobs");
        var root=plugin.getConfig().getConfigurationSection("mobs");int i=0;
        if(root!=null)for(String key:root.getKeys(false)){
            if(i>=27)break;button(m,i++,Material.ZOMBIE_HEAD,key,List.of("Click to edit stats and abilities"),"mob:"+key);
        }p.openInventory(m.getInventory());
    }
    private void mobMenu(Player p,String mob,int page){
        var root=plugin.getConfig().getConfigurationSection("mobs."+mob);if(root==null)return;
        var keys=root.getKeys(false).stream().filter(k->root.get(k) instanceof Number||root.get(k) instanceof Boolean).sorted().toList();
        var all=new ArrayList<>(keys);if(!all.contains("ability-enabled"))all.add("ability-enabled");
        int max=Math.max(0,(all.size()-1)/45);page=Math.max(0,Math.min(max,page));
        Menu m=menu("mob",0,false,page,mob,true,54,"Twilight | "+mob);
        for(int i=page*45;i<Math.min(all.size(),(page+1)*45);i++){
            String field=all.get(i);
            button(m,i%45,Material.COMPARATOR,field,List.of("Current: "+root.get(field,true),"Left + / Right -","Shift: larger step"),"stat:"+field);
        }
        button(m,45,Material.ARROW,"Back",List.of(),"back");button(m,46,Material.PAPER,"Previous",List.of(),"prev");button(m,48,Material.DIAMOND_CHESTPLATE,"Equipment",List.of("Edit each ring"),"equipment");button(m,50,Material.POTION,"Potion effects",List.of("Edit permanent effects"),"effects");button(m,52,Material.PAPER,"Next",List.of(),"next");p.openInventory(m.getInventory());
    }
    private static final List<String> EQUIPMENT=List.of("helmet","chestplate","leggings","boots","main-hand","off-hand");
    private void equipmentMenu(Player p,String mob,int ring){
        Menu m=menu("equipment",ring,false,0,mob,true,27,"Twilight | "+mob+" equipment | Ring "+ring);
        for(int i=0;i<6;i++){
            String slot=EQUIPMENT.get(i),value=plugin.getConfig().getString("mobs."+mob+".equipment."+ring+"."+slot,"DEFAULT");
            Material material=Material.matchMaterial(value);if(material==null||material.isAir()||!material.isItem())material=Material.GRAY_DYE;
            button(m,10+i,material,slot,List.of("Current: "+value,"Left: copy main hand material","Right: empty slot","Shift-click: restore default"),"slot:"+slot);
        }
        for(int r=1;r<=3;r++)button(m,r-1,Material.COMPASS,"Ring "+r,List.of(),"ring:"+r);
        button(m,26,Material.ARROW,"Back",List.of(),"back");p.openInventory(m.getInventory());
    }
    private List<Map<String,Object>> copyEffects(String mob){
        var rows=new ArrayList<Map<String,Object>>();
        for(var row:plugin.getConfig().getMapList("mobs."+mob+".effects")){
            var copy=new LinkedHashMap<String,Object>();row.forEach((k,v)->copy.put(String.valueOf(k),v));rows.add(copy);
        }return rows;
    }
    private void effectsMenu(Player p,String mob,int page){
        var types=Registry.EFFECT.stream().sorted(Comparator.comparing(e->e.getKey().toString())).toList();
        int max=Math.max(0,(types.size()-1)/45);page=Math.max(0,Math.min(max,page));
        Menu m=menu("effects",0,false,page,mob,true,54,"Twilight | "+mob+" potion effects");
        var rows=copyEffects(mob);
        for(int i=page*45;i<Math.min(types.size(),(page+1)*45);i++){
            String key=types.get(i).getKey().toString();
            var row=rows.stream().filter(r->key.equals(String.valueOf(r.get("type")))).findFirst();
            button(m,i%45,row.isPresent()?Material.POTION:Material.GLASS_BOTTLE,key,List.of(row.map(r->"Level: "+((Number)r.getOrDefault("amplifier",0)).intValue()).orElse("Disabled"),"Left: enable/increase","Right: decrease/disable","Shift: remove"),"effect:"+key);
        }
        button(m,45,Material.ARROW,"Back",List.of(),"back");button(m,46,Material.PAPER,"Previous",List.of(),"prev");button(m,52,Material.PAPER,"Next",List.of(),"next");p.openInventory(m.getInventory());
    }
    void rings(Player p){
        Menu m=menu("rings",0,false,0,"",true,27,"Twilight | Ring boundaries");
        var radii=plugin.getConfig().getDoubleList("radii");
        for(int i=0;i<radii.size();i++)button(m,i,Material.COMPASS,"Ring "+(i+1),List.of("Outer radius: "+radii.get(i),"Left +10 / Right -10","Shift: 100 blocks","Close and evacuate before editing"),"radius:"+i);
        p.openInventory(m.getInventory());
    }
    void portals(Player p){
        Menu m=menu("portals",0,false,0,"",true,27,"Twilight | Portals");
        button(m,10,Material.ENDER_EYE,"List coordinates",List.of(),"list");
        button(m,12,Material.CLOCK,"Rotate portals",List.of("Shift-click to confirm"),"rotate");
        button(m,14,Material.ENDER_PEARL,"Add permanent portal here",List.of(),"addportal");
        button(m,16,Material.BARRIER,"Remove nearby permanent portal",List.of("Shift-click to confirm"),"removeportal");p.openInventory(m.getInventory());
    }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void click(InventoryClickEvent e){
        if(!(e.getView().getTopInventory().getHolder() instanceof Menu m))return;
        e.setCancelled(true);
        if(!(e.getWhoClicked() instanceof Player p))return;
        if(m.edit()&&!p.hasPermission("valkyriatwilight.admin")){p.closeInventory();return;}
        if(e.getRawSlot()<0)return;
        if(e.getRawSlot()>=m.getInventory().getSize()){
            if(m.edit()&&m.type().equals("entries")&&e.isShiftClick()&&e.getClickedInventory()==p.getInventory()){
                ItemStack item=e.getCurrentItem();if(item!=null&&!item.getType().isAir()){
                    ItemStack copy=item.clone();Bukkit.getScheduler().runTask(plugin,()->{if(p.isOnline()&&p.hasPermission("valkyriatwilight.admin")&&p.getOpenInventory().getTopInventory().getHolder()==m)snapshotDraft(p,m,copy);});
                }
            }
            return;
        }
        String action=m.actions().get(e.getRawSlot());if(action==null)return;
        String[] parts=action.split(":");
        try{
            switch(m.type()){
                case "tables" -> tableMenu(p,Integer.parseInt(parts[1]),Boolean.parseBoolean(parts[2]),0,m.edit());
                case "entries" -> {
                    String key=table(m.ring(),m.elite());
                    switch(parts[0]){
                        case "back" -> loot(p,m.edit());
                        case "prev" -> tableMenu(p,m.ring(),m.elite(),m.page()-1,m.edit());
                        case "next" -> tableMenu(p,m.ring(),m.elite(),m.page()+1,m.edit());
                        case "entry" -> {if(m.edit())entryMenu(p,m.ring(),m.elite(),Integer.parseInt(parts[1]));}
                        case "factory" -> factoryMenu(p,m.ring(),m.elite());
                        case "add" -> {
                            if(!m.edit())return;
                            ItemStack held=p.getInventory().getItemInMainHand();if(held.getType().isAir()){p.sendMessage(plugin.message("admin-menus-1","Hold a reward item first."));return;}
                            snapshotDraft(p,m,held);
                        }
                        case "toggle" -> {if(m.edit()){plugin.editConfig(key+".enabled",!plugin.getConfig().getBoolean(key+".enabled",true));tableMenu(p,m.ring(),m.elite(),m.page(),true);}}
                    }
                }
                case "entry" -> {
                    String key=table(m.ring(),m.elite());var rows=entries(key);int index=m.page();
                    if(index>=rows.size())return;var row=rows.get(index);
                    if(action.equals("back")){tableMenu(p,m.ring(),m.elite(),index/45,true);return;}
                    if(action.equals("delete")){if(!e.isShiftClick())return;rows.remove(index);plugin.editConfig(key+".entries",rows);tableMenu(p,m.ring(),m.elite(),index/45,true);return;}
                    if(action.equals("rare")){row.put("rare",!Boolean.TRUE.equals(row.get("rare")));plugin.editConfig(key+".entries",rows);entryMenu(p,m.ring(),m.elite(),index);return;}
                    String field=parts[1];double delta=Integer.parseInt(parts[2])*(e.isShiftClick()?10:1);
                    if(field.equals("weight"))row.put(field,Math.max(.01,Math.min(100000,number(row,field,1)+delta*(e.isRightClick()?.1:1))));
                    else {
                        ItemStack item=stack(row);if(item==null)return;
                        int v=(int)Math.max(1,Math.min(item.getMaxStackSize(),number(row,field,1)+delta));
                        row.put(field,v);if(field.equals("min")&&v>number(row,"max",1))row.put("max",v);
                        if(field.equals("max")&&v<number(row,"min",1))row.put("min",v);
                    }
                    plugin.editConfig(key+".entries",rows);entryMenu(p,m.ring(),m.elite(),index);
                }
                case "mobs" -> mobMenu(p,parts[1],0);
                case "mob" -> {
                    if(action.equals("equipment")){equipmentMenu(p,m.mob(),1);return;}
                    if(action.equals("effects")){effectsMenu(p,m.mob(),0);return;}
                    if(action.equals("back")){mobs(p);return;}
                    if(action.equals("prev")||action.equals("next")){mobMenu(p,m.mob(),m.page()+(action.equals("next")?1:-1));return;}
                    String field=parts[1],key="mobs."+m.mob()+"."+field;Object old=plugin.getConfig().get(key,true);
                    if(old instanceof Boolean b)plugin.editConfig(key,!b);
                    else if(old instanceof Number n){
                        double step=Set.of("speed","heal-fraction","rage-threshold","rage-damage","rage-speed","strike-multiplier").contains(field)?.01:1;
                        double v=n.doubleValue()+(e.isRightClick()?-1:1)*step*(e.isShiftClick()?10:1);
                        if(field.equals("min-ring"))v=Math.max(1,Math.min(3,v));
                        else if(field.equals("speed"))v=Math.max(.01,Math.min(1,v));
                        else if(Set.of("heal-fraction","rage-threshold").contains(field))v=Math.max(.01,Math.min(1,v));
                        else v=Math.max(0,Math.min(10000,v));
                        if(n instanceof Integer||n instanceof Long)plugin.editConfig(key,(int)Math.round(v));else plugin.editConfig(key,v);
                    }
                    mobMenu(p,m.mob(),m.page());
                }
                case "factory" -> {
                    if(action.equals("back")){tableMenu(p,m.ring(),m.elite(),0,true);return;}
                    var row=new LinkedHashMap<String,Object>();row.put("factory",parts[1]);row.put("weight",1.0);row.put("min",1);row.put("max",1);
                    var draft=new FactoryDraft(m.ring(),m.elite(),row,"");drafts.put(p.getUniqueId(),draft);factoryEdit(p,draft);
                }
                case "factory-edit" -> {
                    var draft=drafts.get(p.getUniqueId());if(draft==null)return;
                    if(action.equals("back")){drafts.remove(p.getUniqueId());if(draft.row().containsKey("item"))tableMenu(p,m.ring(),m.elite(),0,true);else factoryMenu(p,m.ring(),m.elite());return;}
                    if(action.equals("rare")){draft.row().put("rare",!Boolean.TRUE.equals(draft.row().get("rare")));factoryEdit(p,draft);return;}
                    if(action.equals("save")){
                        String key=table(draft.ring(),draft.elite());var rows=entries(key);rows.add(new LinkedHashMap<>(draft.row()));
                        plugin.editConfig(key+".entries",rows);plugin.core().audit("LOOT_EDIT",p,key,"Reward added",Map.of("kind",String.valueOf(draft.row().getOrDefault("factory","item-snapshot"))));
                        drafts.remove(p.getUniqueId());tableMenu(p,m.ring(),m.elite(),0,true);return;
                    }
                    if(parts[0].equals("field")){
                        var input=new FactoryDraft(draft.ring(),draft.elite(),draft.row(),parts[1]);awaiting.put(p.getUniqueId(),input);p.closeInventory();p.sendMessage("Enter "+parts[1]+" in chat, or cancel.");
                        Bukkit.getScheduler().runTaskLater(plugin,()->awaiting.remove(p.getUniqueId(),input),1200L);
                    }
                }
                case "equipment" -> {
                    if(action.equals("back")){mobMenu(p,m.mob(),0);return;}
                    if(parts[0].equals("ring")){equipmentMenu(p,m.mob(),Integer.parseInt(parts[1]));return;}
                    if(!EQUIPMENT.contains(parts[1]))return;
                    String key="mobs."+m.mob()+".equipment."+m.ring()+"."+parts[1];
                    Object value=e.isShiftClick()?null:e.isRightClick()?"AIR":p.getInventory().getItemInMainHand().getType().name();
                    plugin.editConfig(key,value);plugin.core().audit("MOB_EQUIPMENT_EDIT",p,key,"Equipment updated",Map.of());equipmentMenu(p,m.mob(),m.ring());
                }
                case "effects" -> {
                    if(action.equals("back")){mobMenu(p,m.mob(),0);return;}
                    if(action.equals("prev")||action.equals("next")){effectsMenu(p,m.mob(),m.page()+(action.equals("next")?1:-1));return;}
                    String key=action.substring("effect:".length());
                    var namespaced=NamespacedKey.fromString(key);if(namespaced==null||Registry.EFFECT.get(namespaced)==null)return;
                    var rows=copyEffects(m.mob());var found=rows.stream().filter(r->key.equals(String.valueOf(r.get("type")))).findFirst();
                    int old=found.map(r->((Number)r.getOrDefault("amplifier",0)).intValue()).orElse(-1);
                    rows.removeIf(r->key.equals(String.valueOf(r.get("type"))));
                    int next=e.isShiftClick()?-1:Math.min(10,old+(e.isRightClick()?-1:1));
                    if(next>=0)rows.add(new LinkedHashMap<>(Map.of("type",key,"amplifier",next)));
                    plugin.editConfig("mobs."+m.mob()+".effects",rows);plugin.core().audit("MOB_EFFECT_EDIT",p,m.mob(),"Potion effect updated",Map.of("effect",key));effectsMenu(p,m.mob(),m.page());
                }
                case "rings" -> {
                    int index=Integer.parseInt(parts[1]);var radii=new ArrayList<>(plugin.getConfig().getDoubleList("radii"));
                    radii.set(index,radii.get(index)+(e.isRightClick()?-1:1)*(e.isShiftClick()?100:10));
                    plugin.editRadii(radii);rings(p);
                }
                case "portals" -> {
                    switch(action){
                        case "list" -> {p.closeInventory();plugin.portals().list(p);}
                        case "rotate" -> {if(e.isShiftClick())p.sendMessage(plugin.portals().rotate()?"Rotated.":"No safe complete set found.");}
                        case "addportal" -> p.sendMessage(plugin.portals().add(p.getLocation())?"Added.":"Stand in a combat ring.");
                        case "removeportal" -> {if(e.isShiftClick())p.sendMessage(plugin.portals().remove(p.getLocation())?"Removed.":"No nearby permanent portal.");}
                    }
                }
            }
        }catch(RuntimeException ex){p.sendMessage("Edit rejected: "+ex.getMessage());}
    }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void drag(InventoryDragEvent e){if(e.getView().getTopInventory().getHolder() instanceof Menu)e.setCancelled(true);}
}
