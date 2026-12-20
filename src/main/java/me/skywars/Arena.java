package me.skywars;

import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Barrel;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Chest;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

public class Arena {
    public record Pos(double x, double y, double z, float yaw, float pitch) {
        public String ser() {
            return x + ";" + y + ";" + z + ";" + yaw + ";" + pitch;
        }

        public static Pos parse(String s) {
            String[] a = s.split(";");
            return new Pos(Double.parseDouble(a[0]), Double.parseDouble(a[1]), Double.parseDouble(a[2]),
                    a.length > 3 ? Float.parseFloat(a[3]) : 0f, a.length > 4 ? Float.parseFloat(a[4]) : 0f);
        }

        public Location at(World w) {
            return new Location(w, x, y, z, yaw, pitch);
        }
    }

    public enum State {
        DISABLED("&8Kapalı"), LOADING("&7Yükleniyor"), WAITING("&aBekliyor"),
        STARTING("&eBaşlıyor"), ACTIVE("&cOyunda"), ENDING("&6Bitiyor");

        public final String label;

        State(String label) {
            this.label = label;
        }
    }

    private record Hit(UUID attacker, long time) {}

    private final SkyWarsPlugin plugin;
    public final String name;
    public String map;
    public boolean temp, enabled = true, editing;
    public int min = 2, max = 12, midRadius = 28, borderSize = 150, scanRadius = 80, voidY = 0;
    public double centerX = 0.5, centerY = 65, centerZ = 0.5;
    public final List<Pos> spawns = new ArrayList<>();

    private State state = State.DISABLED;
    private World world;
    private String worldName;
    private final Map<UUID, Integer> slotOf = new ConcurrentHashMap<>();
    private final Set<UUID> alive = ConcurrentHashMap.newKeySet();
    private final Set<UUID> spectators = ConcurrentHashMap.newKeySet();
    private final Set<UUID> participants = new HashSet<>();
    private final Map<UUID, Integer> kills = new HashMap<>();
    private final Map<UUID, Hit> lastHit = new HashMap<>();
    private final List<Block> chests = new ArrayList<>();
    private final List<Block> cageBlocks = new ArrayList<>();
    private BukkitTask task;
    private int countdown, gameTime;

    public Arena(SkyWarsPlugin plugin, String name) {
        this.plugin = plugin;
        this.name = name;
        this.map = name.toLowerCase(Locale.ROOT);
    }

    // ------------------------------------------------------------ erişimciler
    public State getState() { return state; }
    public World getWorld() { return world; }
    public int getGameTime() { return gameTime; }
    public int alivePlayers() { return alive.size(); }
    public int effectiveMax() { return Math.min(max, spawns.size()); }
    public boolean isAlive(Player p) { return alive.contains(p.getUniqueId()); }
    public boolean isSpectator(Player p) { return spectators.contains(p.getUniqueId()); }
    public boolean isReady() { return enabled && !editing && spawns.size() >= 2; }
    public int graceSeconds() { return plugin.getConfig().getInt("game.grace-seconds", 10); }

    public Path templatePath() {
        return plugin.getDataFolder().toPath().resolve("maps").resolve(map);
    }

    public boolean templateExists() {
        return Util.looksLikeWorld(templatePath());
    }

    public Location spectatorSpawn() {
        if (world == null) return plugin.lobby.getLobby();
        return new Location(world, centerX, centerY + 12, centerZ);
    }

    public List<Player> players() {
        List<Player> l = new ArrayList<>();
        for (UUID id : alive) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) l.add(p);
        }
        for (UUID id : spectators) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) l.add(p);
        }
        return l;
    }

    // ------------------------------------------------------------ hazırlık
    public void prepare() {
        stopTask();
        clearRuntime();
        if (!isReady()) {
            state = State.DISABLED;
            return;
        }
        state = State.LOADING;
        worldName = "sw_" + name.toLowerCase(Locale.ROOT);
        try {
            World old = Bukkit.getWorld(worldName);
            if (old != null) {
                for (Player p : new ArrayList<>(old.getPlayers())) plugin.lobby.sendToLobby(p);
                Bukkit.unloadWorld(old, false);
            }
            Path wdir = Bukkit.getWorldContainer().toPath().resolve(worldName);
            Util.deleteDir(wdir);
            boolean hasTpl = templateExists();
            if (hasTpl) Util.copyDir(templatePath(), wdir);
            world = Util.createVoidWorld(worldName);
            if (world == null) throw new IllegalStateException("Dünya oluşturulamadı: " + worldName);
            if (!hasTpl && temp) TempMap.build(world);
            Util.setupWorld(world);
            world.getWorldBorder().setCenter(centerX, centerZ);
            world.getWorldBorder().setSize(borderSize);
            world.getWorldBorder().setDamageAmount(2.0);
            world.getWorldBorder().setWarningDistance(5);
            scanChests();
            buildCages();
            state = State.WAITING;
            task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
            plugin.getLogger().info("Arena hazır: " + name + " (" + chests.size() + " sandık, " + spawns.size() + " spawn)");
        } catch (Exception ex) {
            plugin.getLogger().log(Level.SEVERE, "Arena hazırlanamadı: " + name, ex);
            state = State.DISABLED;
        }
    }

    private void clearRuntime() {
        slotOf.clear();
        alive.clear();
        spectators.clear();
        participants.clear();
        kills.clear();
        lastHit.clear();
        chests.clear();
        cageBlocks.clear();
        countdown = 0;
        gameTime = 0;
    }

    private void stopTask() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    private void scanChests() {
        chests.clear();
        int r = Math.max(1, scanRadius >> 4);
        int cx0 = ((int) Math.floor(centerX)) >> 4;
        int cz0 = ((int) Math.floor(centerZ)) >> 4;
        for (int cx = cx0 - r; cx <= cx0 + r; cx++) {
            for (int cz = cz0 - r; cz <= cz0 + r; cz++) {
                Chunk ch = world.getChunkAt(cx, cz);
                for (BlockState st : ch.getTileEntities()) {
                    if (st instanceof Chest || st instanceof Barrel) chests.add(st.getBlock());
                }
            }
        }
    }

    private void buildCages() {
        cageBlocks.clear();
        for (Pos p : spawns) {
            int sx = (int) Math.floor(p.x()), sy = (int) Math.floor(p.y()), sz = (int) Math.floor(p.z());
            for (int dy = -1; dy <= 3; dy++) {
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        boolean shell = dy == -1 || dy == 3 || Math.abs(dx) == 1 || Math.abs(dz) == 1;
                        if (!shell) continue;
                        Block b = world.getBlockAt(sx + dx, sy + dy, sz + dz);
                        if (b.getType() == Material.AIR) {
                            b.setType(Material.GLASS, false);
                            cageBlocks.add(b);
                        }
                    }
                }
            }
        }
    }

    private void removeCages() {
        for (Block b : cageBlocks) if (b.getType() == Material.GLASS) b.setType(Material.AIR, false);
        cageBlocks.clear();
    }

    private void fillChests() {
        for (Block b : chests) {
            BlockState st = b.getState();
            Inventory inv = null;
            if (st instanceof Chest c) inv = c.getBlockInventory();
            else if (st instanceof Barrel br) inv = br.getInventory();
            if (inv == null) continue;
            double d = Math.hypot(b.getX() + 0.5 - centerX, b.getZ() + 0.5 - centerZ);
            plugin.loot.fill(inv, d <= midRadius ? "mid" : "island");
        }
    }

    // ------------------------------------------------------------ katılma / ayrılma
    private int freeSlot() {
        Set<Integer> used = new HashSet<>(slotOf.values());
        for (int i = 0; i < spawns.size(); i++) if (!used.contains(i)) return i;
        return -1;
    }

    public boolean join(Player p) {
        if (plugin.arenas.of(p) != null) {
            plugin.send(p, "&cZaten bir oyundasın! &7(/sw leave)");
            return false;
        }
        if (state != State.WAITING && state != State.STARTING) {
            plugin.send(p, "&cBu arena şu an katılıma açık değil.");
            return false;
        }
        if (alive.size() >= effectiveMax()) {
            plugin.send(p, "&cArena dolu!");
            return false;
        }
        int slot = freeSlot();
        if (slot < 0) {
            plugin.send(p, "&cBoş yer yok!");
            return false;
        }
        UUID id = p.getUniqueId();
        slotOf.put(id, slot);
        alive.add(id);
        plugin.arenas.bind(p, this);
        Util.reset(p, GameMode.ADVENTURE);
        p.teleport(spawns.get(slot).at(world));
        giveWaitingItems(p);
        broadcast("&e" + p.getName() + " &7arenaya katıldı! &8(&a" + alive.size() + "&8/&a" + effectiveMax() + "&8)");
        checkStart();
        updateBoards();
        return true;
    }

    private void giveWaitingItems(Player p) {
        p.getInventory().setItem(0, Util.item(Material.CHEST, "&e&lKit Seç &7(Sağ Tık)",
                List.of("&7Başlangıç kitini seç"), plugin.keyItem, "kits"));
        p.getInventory().setItem(8, Util.item(Material.RED_BED, "&c&lOyundan Çık &7(Sağ Tık)",
                List.of("&7Lobiye dön"), plugin.keyItem, "leave"));
        p.getInventory().setHeldItemSlot(0);
    }

    public boolean spectate(Player p) {
        if (plugin.arenas.of(p) != null) {
            plugin.send(p, "&cZaten bir oyundasın!");
            return false;
        }
        if (state != State.ACTIVE && state != State.ENDING) {
            plugin.send(p, "&cİzlemek için oyunun başlamış olması gerekir.");
            return false;
        }
        spectators.add(p.getUniqueId());
        plugin.arenas.bind(p, this);
        toSpectator(p);
        plugin.send(p, "&7Seyirci olarak izliyorsun. Çıkmak için &e/sw leave");
        updateBoards();
        return true;
    }

    public void leave(Player p, boolean quitting) {
        UUID id = p.getUniqueId();
        boolean wasAlive = alive.contains(id);
        boolean wasSpec = spectators.contains(id);
        if (!wasAlive && !wasSpec) return;
        if (state == State.ACTIVE && wasAlive) {
            eliminate(p, killerOf(id), "&c" + p.getName() + " &7oyundan ayrıldı!", true, false);
        }
        alive.remove(id);
        spectators.remove(id);
        slotOf.remove(id);
        plugin.arenas.unbind(p);
        if (quitting) plugin.boards.remove(p);
        else plugin.lobby.sendToLobby(p);
        if (state == State.WAITING || state == State.STARTING) {
            broadcast("&e" + p.getName() + " &7arenadan ayrıldı.");
            checkStart();
        } else if (state == State.ACTIVE) {
            checkWin();
        } else if (state == State.ENDING && players().isEmpty()) {
            resetNow();
            return;
        }
        updateBoards();
    }

    /** Ölüm sonrası (gerçek ölüm) oyuncuyu doğru duruma sokar. */
    public void restore(Player p) {
        if (state == State.WAITING || state == State.STARTING) {
            Integer slot = slotOf.get(p.getUniqueId());
            Util.reset(p, GameMode.ADVENTURE);
            if (slot != null && world != null) p.teleport(spawns.get(slot).at(world));
            giveWaitingItems(p);
        } else {
            toSpectator(p);
        }
    }

    private void toSpectator(Player p) {
        Util.reset(p, GameMode.SPECTATOR);
        p.teleport(spectatorSpawn());
    }

    // ------------------------------------------------------------ oyun akışı
    private void checkStart() {
        if (state == State.WAITING && alive.size() >= min) {
            state = State.STARTING;
            countdown = plugin.getConfig().getInt("game.countdown", 20);
            broadcast("&aYeterli oyuncu toplandı! Oyun &e" + countdown + " &asaniye içinde başlıyor.");
        } else if (state == State.STARTING && alive.size() < min) {
            state = State.WAITING;
            for (Player p : players()) p.setLevel(0);
            broadcast("&cYeterli oyuncu kalmadı, geri sayım durduruldu.");
        }
        if (state == State.STARTING && alive.size() >= effectiveMax()) {
            int full = plugin.getConfig().getInt("game.full-countdown", 10);
            if (countdown > full) countdown = full;
        }
    }

    public void forceStart() {
        if (state == State.WAITING && !alive.isEmpty()) state = State.STARTING;
        if (state == State.STARTING) countdown = Math.min(countdown <= 0 ? 3 : countdown, 3);
    }

    public void forceStop() {
        if (state == State.ACTIVE) endGame(null);
        else if (state == State.WAITING || state == State.STARTING || state == State.ENDING) resetNow();
    }

    private void tick() {
        try {
            switch (state) {
                case WAITING -> {
                    for (Player p : players()) Util.actionBar(p, "&eOyuncular bekleniyor... &7(" + alive.size() + "/" + min + ")");
                    updateBoards();
                }
                case STARTING -> {
                    countdown--;
                    if (countdown <= 0) {
                        startGame();
                        return;
                    }
                    for (Player p : players()) p.setLevel(countdown);
                    if (countdown <= 5 || countdown == 10 || countdown == 15 || countdown == 20 || countdown == 30) {
                        for (Player p : players()) {
                            p.sendTitle(Util.c("&e&l" + countdown), Util.c("&7Oyun başlıyor"), 0, 25, 5);
                            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, countdown <= 3 ? 2f : 1f);
                        }
                        broadcast("&eOyun &c" + countdown + " &esaniye içinde başlıyor!");
                    }
                    updateBoards();
                }
                case ACTIVE -> activeTick();
                case ENDING -> {
                    countdown--;
                    if (countdown <= 0 || players().isEmpty()) {
                        resetNow();
                        return;
                    }
                    updateBoards();
                }
                default -> { }
            }
        } catch (Exception ex) {
            plugin.getLogger().log(Level.SEVERE, "Arena tick hatası: " + name, ex);
        }
    }

    private void startGame() {
        state = State.ACTIVE;
        gameTime = 0;
        removeCages();
        fillChests();
        participants.addAll(alive);
        for (Player p : players()) {
            Util.reset(p, GameMode.SURVIVAL);
            plugin.kits.apply(p);
            p.sendTitle(Util.c("&a&lOYUN BAŞLADI!"), Util.c("&7Bol şans!"), 5, 40, 10);
            p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.5f, 1f);
        }
        broadcast("&a&lOyun başladı! &7İlk &e" + graceSeconds() + " &7saniye PvP kapalı.");
        updateBoards();
    }

    private List<Integer> refillTimes() {
        return plugin.getConfig().getIntegerList("game.refill-times");
    }

    private void activeTick() {
        FileConfiguration cfg = plugin.getConfig();
        gameTime++;
        world.setTime(6000);
        for (int t : refillTimes()) {
            if (gameTime == t - 30) broadcast("&eSandıklar &c30 &esaniye içinde yenilenecek!");
            if (gameTime == t) {
                fillChests();
                broadcast("&6&lSandıklar yenilendi!");
                for (Player p : players()) p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
            }
        }
        int shrinkStart = cfg.getInt("game.border-shrink-start", 480);
        if (gameTime == shrinkStart) {
            world.getWorldBorder().setSize(cfg.getDouble("game.border-final-size", 24), cfg.getInt("game.border-shrink-duration", 180));
            broadcast("&c&lHarita daralmaya başladı!");
            for (Player p : players()) p.playSound(p.getLocation(), Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 0.6f, 1f);
        }
        if (gameTime == graceSeconds()) broadcast("&cPvP artık açık!");
        int limit = cfg.getInt("game.time-limit", 840);
        if (gameTime >= limit) {
            UUID best = null;
            int bk = -1;
            boolean tie = false;
            for (UUID id : alive) {
                int k = kills.getOrDefault(id, 0);
                if (k > bk) {
                    bk = k;
                    best = id;
                    tie = false;
                } else if (k == bk) tie = true;
            }
            endGame(tie ? null : best);
            return;
        }
        for (Player p : players()) {
            if (isAlive(p)) Util.actionBar(p, "&7Kalan: &a" + alive.size() + " &8| &7Öldürme: &a" + kills.getOrDefault(p.getUniqueId(), 0));
        }
        updateBoards();
    }

    private void checkWin() {
        if (state != State.ACTIVE) return;
        if (alive.size() <= 1) endGame(alive.isEmpty() ? null : alive.iterator().next());
    }

    private void endGame(UUID winner) {
        if (state != State.ACTIVE) return;
        state = State.ENDING;
        countdown = plugin.getConfig().getInt("game.end-seconds", 10);
        for (UUID id : participants) {
            StatsManager.PlayerStats s = plugin.stats.get(id);
            s.games++;
            if (id.equals(winner)) s.wins++;
        }
        plugin.stats.save();
        Player w = winner == null ? null : Bukkit.getPlayer(winner);
        for (Player p : players()) {
            if (w != null) p.sendTitle(Util.c(p.equals(w) ? "&6&lZAFER!" : "&c&lOYUN BİTTİ"), Util.c("&e" + w.getName() + " &7kazandı!"), 5, 80, 20);
            else p.sendTitle(Util.c("&e&lBERABERLİK"), Util.c("&7Kazanan yok"), 5, 80, 20);
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
        }
        broadcast("&6&m------------------------------");
        broadcast("&e&lSkyWars &7- &fOyun Sonu");
        broadcast(w != null ? "&7Kazanan: &a" + w.getName() : "&7Kazanan: &eYok (beraberlik)");
        List<Map.Entry<UUID, Integer>> top = new ArrayList<>(kills.entrySet());
        top.sort((a, b) -> b.getValue() - a.getValue());
        for (int i = 0; i < Math.min(3, top.size()); i++) {
            broadcast("&7" + (i + 1) + ". &f" + plugin.stats.get(top.get(i).getKey()).name + " &8- &a" + top.get(i).getValue() + " öldürme");
        }
        broadcast("&6&m------------------------------");
        if (w != null) fireworks(w);
        updateBoards();
    }

    private void fireworks(Player w) {
        new BukkitRunnable() {
            int i = 0;

            @Override
            public void run() {
                if (i++ >= 10 || !w.isOnline() || state != State.ENDING) {
                    cancel();
                    return;
                }
                Firework fw = w.getWorld().spawn(w.getLocation(), Firework.class);
                FireworkMeta m = fw.getFireworkMeta();
                m.addEffect(FireworkEffect.builder().withColor(Color.ORANGE, Color.YELLOW).with(FireworkEffect.Type.BALL_LARGE).flicker(true).build());
                m.setPower(1);
                fw.setFireworkMeta(m);
            }
        }.runTaskTimer(plugin, 0L, 15L);
    }

    private void resetNow() {
        stopTask();
        for (Player p : players()) {
            plugin.arenas.unbind(p);
            plugin.lobby.sendToLobby(p);
        }
        clearRuntime();
        state = State.LOADING;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            unloadWorld();
            prepare();
        }, 20L);
    }

    /** Arenayı tamamen kapatır (edit modu, reload, sunucu kapanışı). */
    public void shutdown() {
        stopTask();
        for (Player p : players()) {
            plugin.arenas.unbind(p);
            plugin.lobby.sendToLobby(p);
        }
        clearRuntime();
        unloadWorld();
        state = State.DISABLED;
    }

    private void unloadWorld() {
        World w = world;
        world = null;
        if (w == null && worldName != null) w = Bukkit.getWorld(worldName);
        if (w != null) {
            for (Player p : new ArrayList<>(w.getPlayers())) plugin.lobby.sendToLobby(p);
            Bukkit.unloadWorld(w, false);
        }
        if (worldName != null) Util.deleteDir(Bukkit.getWorldContainer().toPath().resolve(worldName));
    }

    // ------------------------------------------------------------ ölüm / hasar
    public void recordHit(Player victim, Player attacker) {
        if (!victim.equals(attacker)) lastHit.put(victim.getUniqueId(), new Hit(attacker.getUniqueId(), System.currentTimeMillis()));
    }

    private Player killerOf(UUID victim) {
        Hit h = lastHit.get(victim);
        if (h == null || System.currentTimeMillis() - h.time() > 15000) return null;
        return Bukkit.getPlayer(h.attacker());
    }

    private String deathMessage(Player v, Player killer, DamageCause cause) {
        String n = "&c" + v.getName();
        if (killer != null) return n + " &7oyuncusu &a" + killer.getName() + " &7tarafından öldürüldü!";
        if (cause == null) return n + " &7öldü!";
        return switch (cause) {
            case VOID -> n + " &7boşluğa düştü!";
            case FALL -> n + " &7yüksekten düştü!";
            case FIRE, FIRE_TICK, LAVA -> n + " &7yanarak öldü!";
            case ENTITY_EXPLOSION, BLOCK_EXPLOSION -> n + " &7patlayarak öldü!";
            case DROWNING -> n + " &7boğuldu!";
            case STARVATION -> n + " &7açlıktan öldü!";
            default -> n + " &7öldü!";
        };
    }

    /** Hasar eventinde ölümcül darbe (event iptal edilmiş olarak) çağrılır. */
    public void onFatalDamage(Player victim, DamageCause cause) {
        if (state != State.ACTIVE || !alive.contains(victim.getUniqueId())) return;
        Player killer = killerOf(victim.getUniqueId());
        eliminate(victim, killer, deathMessage(victim, killer, cause), cause != DamageCause.VOID, true);
    }

    /** Gerçek PlayerDeathEvent (komut, setHealth(0) vb.) için yedek yol. */
    public void afterRealDeath(Player p, DamageCause cause) {
        UUID id = p.getUniqueId();
        boolean active = state == State.ACTIVE && alive.contains(id);
        Player killer = active ? killerOf(id) : null;
        String msg = active ? deathMessage(p, killer, cause) : null;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (p.isDead()) p.spigot().respawn();
            if (active) eliminate(p, killer, msg, false, true);
            else restore(p);
        });
    }

    private void eliminate(Player victim, Player killer, String message, boolean dropItems, boolean teleport) {
        UUID id = victim.getUniqueId();
        if (!alive.remove(id)) return;
        if (dropItems && world != null) {
            for (ItemStack it : victim.getInventory().getContents()) {
                if (it != null && it.getType() != Material.AIR) world.dropItemNaturally(victim.getLocation(), it);
            }
        }
        victim.getInventory().clear();
        victim.getInventory().setArmorContents(new ItemStack[4]);
        plugin.stats.get(victim).deaths++;
        if (killer != null && !killer.equals(victim)) {
            kills.merge(killer.getUniqueId(), 1, Integer::sum);
            plugin.stats.get(killer).kills++;
            killer.playSound(killer.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1f);
            Util.actionBar(killer, "&a+1 Öldürme");
        }
        spectators.add(id);
        broadcast(message);
        if (teleport) {
            toSpectator(victim);
            victim.sendTitle(Util.c("&c&lELENDİN!"), Util.c("&7Artık seyircisin"), 5, 50, 10);
            TextComponent again = new TextComponent(Util.c("&a&l[TEKRAR OYNA]"));
            again.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/sw quickjoin"));
            TextComponent lobby = new TextComponent(Util.c("&c&l[LOBİYE DÖN]"));
            lobby.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/sw leave"));
            victim.spigot().sendMessage(new TextComponent(" "), again, new TextComponent("  "), lobby);
        }
        checkWin();
        updateBoards();
    }

    // ------------------------------------------------------------ mesaj / scoreboard
    public void broadcast(String msg) {
        if (msg == null) return;
        String full = Util.c(plugin.prefix() + msg);
        for (Player p : players()) p.sendMessage(full);
    }

    private String nextEvent() {
        FileConfiguration cfg = plugin.getConfig();
        int best = Integer.MAX_VALUE;
        String label = "";
        for (int t : refillTimes()) {
            if (t > gameTime && t < best) {
                best = t;
                label = "Sandık Yenileme";
            }
        }
        int bs = cfg.getInt("game.border-shrink-start", 480);
        if (bs > gameTime && bs < best) {
            best = bs;
            label = "Daralma";
        }
        int tl = cfg.getInt("game.time-limit", 840);
        if (tl > gameTime && tl < best) {
            best = tl;
            label = "Oyun Sonu";
        }
        return best == Integer.MAX_VALUE ? "&f-" : "&f" + label + ": &a" + Util.time(best - gameTime);
    }

    public void updateBoards() {
        String footer = plugin.getConfig().getString("scoreboard.footer", "");
        for (Player p : players()) {
            List<String> l = new ArrayList<>();
            l.add("&7" + Util.date());
            l.add("");
            switch (state) {
                case WAITING, STARTING -> {
                    KitManager.Kit k = plugin.kits.selected(p);
                    l.add("&fHarita: &a" + name);
                    l.add("&fOyuncu: &a" + alive.size() + "/" + effectiveMax());
                    l.add("");
                    l.add(state == State.STARTING ? "&fBaşlıyor: &a" + countdown + "s" : "&fBekleniyor...");
                    l.add("");
                    l.add("&fKit: &a" + (k == null ? "-" : Util.c(k.name)));
                }
                case ACTIVE -> {
                    l.add("&fKalan: &a" + alive.size());
                    l.add(isAlive(p) ? "&fÖldürme: &a" + kills.getOrDefault(p.getUniqueId(), 0) : "&7Seyirci");
                    l.add("");
                    l.add(nextEvent());
                    l.add("");
                    l.add("&fHarita: &a" + name);
                }
                default -> {
                    l.add("&eOyun bitti!");
                    l.add("&fLobiye dönüş: &a" + Math.max(0, countdown) + "s");
                }
            }
            l.add("");
            l.add(footer);
            plugin.boards.set(p, l);
        }
    }
}
