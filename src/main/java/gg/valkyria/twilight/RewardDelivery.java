package gg.valkyria.twilight;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import java.util.Objects;

/** Main-thread reward delivery. A backpack adapter must return only the undeposited remainder. */
final class RewardDelivery {
    interface BackpackDeposit { ItemStack depositWorn(Player player, ItemStack reward); }
    private final BackpackDeposit backpacks;
    RewardDelivery(BackpackDeposit backpacks) { this.backpacks=Objects.requireNonNull(backpacks); }
    void give(Player player,ItemStack reward) {
        if(!org.bukkit.Bukkit.isPrimaryThread()) throw new IllegalStateException("Rewards must be delivered on server thread");
        if(reward==null||reward.getType().isAir()||reward.getAmount()<=0)return;
        ItemStack remaining=backpacks.depositWorn(player,reward.clone());
        if(remaining==null||remaining.getAmount()<=0||remaining.getType().isAir())return;
        for(ItemStack overflow:player.getInventory().addItem(remaining).values()) {
            org.bukkit.entity.Item dropped=player.getWorld().dropItemNaturally(player.getLocation(),overflow);
            dropped.setOwner(null);
            dropped.setPickupDelay(0);
        }
    }
}
