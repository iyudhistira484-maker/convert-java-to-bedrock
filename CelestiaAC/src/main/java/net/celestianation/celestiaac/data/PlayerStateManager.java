package net.celestianation.celestiaac.data;

import net.celestianation.celestiaac.check.CheckType;
import net.celestianation.celestiaac.config.ACConfig;
import net.celestianation.celestiaac.hook.BedrockDetector;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class PlayerStateManager {
    private final ACConfig config;
    private final BedrockDetector bedrock;
    private final Map<UUID, PlayerState> states = new ConcurrentHashMap<>();

    public PlayerStateManager(ACConfig config, BedrockDetector bedrock) {
        this.config = config;
        this.bedrock = bedrock;
    }

    public PlayerState getOrCreate(Player player) {
        return states.computeIfAbsent(player.getUniqueId(), id -> {
            PlayerState s = new PlayerState(
                    id,
                    player.getName(),
                    bedrock.isBedrock(player),
                    bedrock.deviceLabel(player)
            );
            s.setLastSafeLocation(player.getLocation());
            s.setLastLocation(player.getLocation());
            return s;
        });
    }

    public PlayerState get(UUID uuid) {
        return uuid == null ? null : states.get(uuid);
    }

    public void remove(UUID uuid) {
        if (uuid != null) {
            states.remove(uuid);
        }
    }

    public void clear() {
        states.clear();
    }

    public List<PlayerState> topSuspects(int limit) {
        List<PlayerState> list = new ArrayList<>();
        for (PlayerState s : states.values()) {
            if (s.totalVl() > 0.05) {
                list.add(s);
            }
        }
        list.sort(Comparator.comparingDouble(PlayerState::totalVl).reversed());
        return list.size() > limit ? list.subList(0, limit) : list;
    }

    public List<PlayerState> allStates() {
        return new ArrayList<>(states.values());
    }

    public void decayAll() {
        for (PlayerState s : states.values()) {
            for (CheckType type : CheckType.values()) {
                ACConfig.CheckSettings cs = config.check(type);
                if (cs != null) {
                    // Task runs every 15s (0.25 min)
                    s.decayVls(type, cs.vlDecayPerMinute() * 0.25);
                    s.decayBuffer(type, 0.5);
                }
            }
        }
    }

    public int countOnlineJava() {
        int c = 0;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!getOrCreate(p).isBedrock()) c++;
        }
        return c;
    }

    public int countOnlineBedrock() {
        int c = 0;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (getOrCreate(p).isBedrock()) c++;
        }
        return c;
    }

    public double currentTps() {
        double[] tps = Bukkit.getTPS();
        return tps.length > 0 ? Math.min(20.0, tps[0]) : 20.0;
    }
}
