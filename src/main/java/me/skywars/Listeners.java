package me.skywars;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.weather.WeatherChangeEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public class Listeners implements Listener {
    private final SkyWarsPlugin pl;
    private final Map<UUID, Long> cooldown = new HashMap<>();

    public Listeners(SkyWarsPlugin pl) {
        this.pl = pl;
    }

    // ------------------------------------------------------------ yardımcılar
    private Arena arena(Player p) {
        return pl.arenas.of(p);
    }

    private boolean admin(Player p) {
        return p.hasPermission("skywars.admin");
    }

    private boolean bypass(Player p) {
        return p.getGameMode() == GameMode.CREATIVE && admin(p);
    }

    private boolean inEdit(Player p) {
        return p.getWorld().getName().startsWith("swedit_");
    }

    private boolean lobbyProt(Player p) {
        return arena(p) == null && !inEdit(p) && !bypass(p);
    }

    private boolean managed(World w) {
        if (w == null) return false;
        String n = w.getName();
        return n.startsWith("sw_") || n.startsWith("swedit_") || w.equals(pl.lobby.getLobby().getWorld());
    }

    private Player attackerOf(Entity d) {
        if (d instanceof Player p) return p;
        if (d instanceof Projectile pr && pr.getShooter() instanceof Player sp) return sp;
        if (d instanceof TNTPrimed t && t.getSource() instanceof Player sp) return sp;
        return null;
    }

    private boolean cooled(Player p) {
        long now = System.currentTimeMillis();
        Long last = cooldown.get(p.getUniqueId());
        if (last != null && now - last < 300) return false;
        cooldown.put(p.getUniqueId(), now);
        return true;
    }

    // ------------------------------------------------------------ giriş / çıkış
    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        e.setJoinMessage(null);
        pl.stats.get(p);
        Bukkit.getScheduler().runTaskLater(pl, () -> {
            if (!p.isOnline()) return;
            if (arena(p) == null) pl.lobby.sendToLobby(p);
            if (admin(p) && pl.lobby.getNpcLoc() == null) {
                pl.send(p, "&eKurulum için lobide durup &6/sw kurulum &eyaz. (Lobi + NPC + arenalar tek komutla hazır olur)");
            }
        }, 3L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        e.setQuitMessage(null);
        Arena a = arena(p);
        if (a != null) a.leave(p, true);
        pl.boards.remove(p);
        cooldown.remove(p.getUniqueId());
        pl.stats.save();
    }

    // ------------------------------------------------------------ etkileşim
    private void handleItem(Player p, String tag) {
        switch (tag) {
            case "menu" -> Menus.openArenas(pl, p);
            case "kits" -> Menus.openKits(pl, p);
            case "stats" -> {
                StatsManager.PlayerStats s = pl.stats.get(p);
                pl.send(p, "&7İstatistiklerin: &aGalibiyet " + s.wins + " &8| &aÖldürme " + s.kills + " &8| &cÖlüm " + s.deaths + " &8| &fOyun " + s.games);
            }
            case "leave" -> {
                Arena a = arena(p);
                if (a != null) a.leave(p, false);
            }
            case "quick" -> pl.arenas.quickJoin(p);
            default -> { }
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        if (e.getHand() != null && e.getHand() != EquipmentSlot.HAND) return;
        ItemStack it = e.getItem();
        Action act = e.getAction();
        if (it != null && (act == Action.RIGHT_CLICK_AIR || act == Action.RIGHT_CLICK_BLOCK)) {
            String tag = Util.tag(it, pl.keyItem);
            if (tag != null) {
                e.setCancelled(true);
                if (cooled(p)) handleItem(p, tag);
                return;
            }
        }
        Arena a = arena(p);
        if (a != null) {
            if (a.getState() != Arena.State.ACTIVE) e.setCancelled(true);
            return;
        }
        if (lobbyProt(p)) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteractEntity(PlayerInteractEntityEvent e) {
        Player p = e.getPlayer();
        if (pl.npc.isNpc(e.getRightClicked())) {
            e.setCancelled(true);
            openNpc(p);
            return;
        }
        if (lobbyProt(p)) e.setCancelled(true);
    }

    private void openNpc(Player p) {
        if (!cooled(p)) return;
        if (arena(p) != null) {
            pl.send(p, "&cZaten bir oyundasın!");
            return;
        }
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1f);
        Menus.openArenas(pl, p);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onNpcHit(EntityDamageByEntityEvent e) {
        if (!pl.npc.isNpc(e.getEntity())) return;
        e.setCancelled(true);
        if (e.getDamager() instanceof Player p) openNpc(p);
    }

    // ------------------------------------------------------------ hasar
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDamage(EntityDamageEvent e) {
        Entity en = e.getEntity();
        if (pl.npc.isNpc(en)) {
            e.setCancelled(true);
            return;
        }
        if (!(en instanceof Player p)) return;
        Arena a = arena(p);
        if (a == null) {
            if (lobbyProt(p)) {
                e.setCancelled(true);
                if (e.getCause() == DamageCause.VOID) p.teleport(pl.lobby.getLobby());
            }
            return;
        }
        Arena.State s = a.getState();
        if (!a.isAlive(p)) {
            e.setCancelled(true);
            if (e.getCause() == DamageCause.VOID) p.teleport(a.spectatorSpawn());
            return;
        }
        if (s != Arena.State.ACTIVE) {
            e.setCancelled(true);
            return;
        }
        Player attacker = null;
        if (e instanceof EntityDamageByEntityEvent be) {
            attacker = attackerOf(be.getDamager());
            if (attacker != null) {
                if (!a.isAlive(attacker) || a.getGameTime() < a.graceSeconds()) {
                    e.setCancelled(true);
                    return;
                }
                a.recordHit(p, attacker);
            }
        }
        if (e.getCause() == DamageCause.VOID) {
            e.setCancelled(true);
            a.onFatalDamage(p, DamageCause.VOID);
            return;
        }
        if (p.getHealth() - e.getFinalDamage() <= 0) {
            e.setCancelled(true);
            a.onFatalDamage(p, e.getCause());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDeath(PlayerDeathEvent e) {
        Player p = e.getEntity();
        Arena a = arena(p);
        if (a == null) return;
        e.setDeathMessage(null);
        DamageCause cause = p.getLastDamageCause() == null ? null : p.getLastDamageCause().getCause();
        if (a.getState() != Arena.State.ACTIVE || !a.isAlive(p)) {
            e.setKeepInventory(true);
            e.getDrops().clear();
            e.setKeepLevel(true);
            e.setDroppedExp(0);
        }
        a.afterRealDeath(p, cause);
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        Arena a = arena(p);
        if (a != null && a.getWorld() != null) e.setRespawnLocation(a.spectatorSpawn());
        else if (!inEdit(p)) e.setRespawnLocation(pl.lobby.getLobby());
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (e.getTo() == null) return;
        Player p = e.getPlayer();
        Arena a = arena(p);
        if (a == null) return;
        if (a.getState() == Arena.State.ACTIVE && a.isAlive(p) && e.getTo().getY() < a.voidY) {
            a.onFatalDamage(p, DamageCause.VOID);
        }
    }

    @EventHandler
    public void onFood(FoodLevelChangeEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        Arena a = arena(p);
        if (a == null ? lobbyProt(p) : a.getState() != Arena.State.ACTIVE) e.setCancelled(true);
    }

    // ------------------------------------------------------------ blok
    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        Arena a = arena(p);
        if (a != null) {
            if (a.getState() != Arena.State.ACTIVE || !a.isAlive(p)) e.setCancelled(true);
            return;
        }
        if (lobbyProt(p)) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        Player p = e.getPlayer();
        Arena a = arena(p);
        if (a != null) {
            if (a.getState() != Arena.State.ACTIVE || !a.isAlive(p)) {
                e.setCancelled(true);
                return;
            }
            if (e.getBlockPlaced().getType() == Material.TNT && pl.getConfig().getBoolean("game.tnt-auto-ignite", true)) {
                e.setCancelled(true);
                Location loc = e.getBlockPlaced().getLocation().add(0.5, 0, 0.5);
                TNTPrimed t = loc.getWorld().spawn(loc, TNTPrimed.class);
                t.setFuseTicks(40);
                t.setSource(p);
                if (p.getGameMode() != GameMode.CREATIVE) {
                    ItemStack hand = p.getInventory().getItem(e.getHand());
                    if (hand != null) {
                        if (hand.getAmount() <= 1) p.getInventory().setItem(e.getHand(), null);
                        else hand.setAmount(hand.getAmount() - 1);
                    }
                }
            }
            return;
        }
        if (lobbyProt(p)) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent e) {
        bucket(e.getPlayer(), e);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent e) {
        bucket(e.getPlayer(), e);
    }

    private void bucket(Player p, org.bukkit.event.Cancellable e) {
        Arena a = arena(p);
        if (a != null) {
            if (a.getState() != Arena.State.ACTIVE || !a.isAlive(p)) e.setCancelled(true);
        } else if (lobbyProt(p)) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent e) {
        World w = e.getLocation().getWorld();
        Arena a = pl.arenas.byWorld(w);
        if (a != null) {
            if (a.getState() != Arena.State.ACTIVE) e.blockList().clear();
        } else if (managed(w)) e.blockList().clear();
    }

    // ------------------------------------------------------------ eşya
    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent e) {
        Player p = e.getPlayer();
        Arena a = arena(p);
        if (a != null) {
            if (a.getState() != Arena.State.ACTIVE || !a.isAlive(p)) e.setCancelled(true);
        } else if (lobbyProt(p)) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        Arena a = arena(p);
        if (a != null) {
            if (a.getState() != Arena.State.ACTIVE || !a.isAlive(p)) e.setCancelled(true);
        } else if (lobbyProt(p)) e.setCancelled(true);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        Inventory top = e.getView().getTopInventory();
        if (top.getHolder() instanceof Menus.Holder h) {
            e.setCancelled(true);
            if (e.getClickedInventory() != top) return;
            ItemStack it = e.getCurrentItem();
            if (it == null || it.getType() == Material.AIR) return;
            Menus.click(pl, p, h, it);
            return;
        }
        Arena a = arena(p);
        if (a != null) {
            if (a.getState() != Arena.State.ACTIVE || !a.isAlive(p)) e.setCancelled(true);
        } else if (lobbyProt(p)) e.setCancelled(true);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getView().getTopInventory().getHolder() instanceof Menus.Holder) {
            e.setCancelled(true);
            return;
        }
        Arena a = arena(p);
        if (a != null) {
            if (a.getState() != Arena.State.ACTIVE || !a.isAlive(p)) e.setCancelled(true);
        } else if (lobbyProt(p)) e.setCancelled(true);
    }

    // ------------------------------------------------------------ dünya
    @EventHandler
    public void onSpawn(CreatureSpawnEvent e) {
        if (!managed(e.getLocation().getWorld())) return;
        CreatureSpawnEvent.SpawnReason r = e.getSpawnReason();
        if (r != CreatureSpawnEvent.SpawnReason.CUSTOM && r != CreatureSpawnEvent.SpawnReason.SPAWNER_EGG) e.setCancelled(true);
    }

    @EventHandler
    public void onWeather(WeatherChangeEvent e) {
        if (e.toWeatherState() && managed(e.getWorld())) e.setCancelled(true);
    }

    // ------------------------------------------------------------ komut / sohbet
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        Player p = e.getPlayer();
        if (arena(p) == null || admin(p)) return;
        String cmd = e.getMessage().substring(1).split(" ")[0].toLowerCase(Locale.ROOT);
        if (cmd.contains(":")) cmd = cmd.substring(cmd.indexOf(':') + 1);
        List<String> allowed = pl.getConfig().getStringList("game.allowed-commands");
        if (!allowed.contains(cmd)) {
            e.setCancelled(true);
            pl.send(p, "&cOyundayken bu komutu kullanamazsın. &7(/sw leave)");
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onChat(AsyncPlayerChatEvent e) {
        Player p = e.getPlayer();
        Arena a = arena(p);
        e.getRecipients().removeIf(r -> {
            Arena ra = arena(r);
            if (a == null) return ra != null;
            if (ra != a) return true;
            if (a.getState() == Arena.State.ACTIVE && !a.isAlive(p)) return a.isAlive(r);
            return false;
        });
        if (a != null) {
            String pre = a.getState() == Arena.State.ACTIVE && !a.isAlive(p) ? "&7[Seyirci] " : "";
            e.setFormat(Util.c(pre + "&f%1$s&7: &f%2$s"));
        } else {
            e.setFormat(Util.c("&7%1$s&8: &f%2$s"));
        }
    }
}
