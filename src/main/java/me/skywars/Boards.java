package me.skywars;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Paket kullanmadan, takım prefix hilesiyle titremeyen sidebar. */
public class Boards {
    private final SkyWarsPlugin plugin;
    private final Map<UUID, Board> map = new HashMap<>();

    public Boards(SkyWarsPlugin plugin) {
        this.plugin = plugin;
    }

    public void set(Player p, List<String> lines) {
        Board b = map.computeIfAbsent(p.getUniqueId(),
                k -> new Board(Util.c(plugin.getConfig().getString("scoreboard.title", "&e&lSKYWARS"))));
        if (p.getScoreboard() != b.sb) p.setScoreboard(b.sb);
        b.update(lines);
    }

    public void remove(Player p) {
        map.remove(p.getUniqueId());
        if (p.isOnline()) p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
    }

    private static class Board {
        final Scoreboard sb;
        final Objective obj;
        final Team[] teams = new Team[15];

        Board(String title) {
            sb = Bukkit.getScoreboardManager().getNewScoreboard();
            obj = sb.registerNewObjective("sw", Criteria.DUMMY, title);
            obj.setDisplaySlot(DisplaySlot.SIDEBAR);
            for (int i = 0; i < 15; i++) {
                teams[i] = sb.registerNewTeam("l" + i);
                teams[i].addEntry(entry(i));
            }
        }

        static String entry(int i) {
            return "\u00A7" + Integer.toHexString(i) + "\u00A7r";
        }

        void update(List<String> lines) {
            int n = Math.min(15, lines.size());
            for (int i = 0; i < n; i++) {
                String l = Util.c(lines.get(i));
                if (l.length() > 64) l = l.substring(0, 64);
                teams[i].setPrefix(l);
                obj.getScore(entry(i)).setScore(n - i);
            }
            for (int i = n; i < 15; i++) sb.resetScores(entry(i));
        }
    }
}
