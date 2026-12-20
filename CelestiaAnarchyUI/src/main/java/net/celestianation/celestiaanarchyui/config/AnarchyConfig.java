package net.celestianation.celestiaanarchyui.config;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class AnarchyConfig {
    private final String title;
    private final String prefix;
    private final String hubServer;
    private final String bedrockMainTag;
    private final String bedrockInfoTag;
    private final boolean rpEnabled;
    private final String rpUrl;
    private final String rpSha1;
    private final boolean rpRequired;
    private final String rpPrompt;
    private final Map<String, String> commands;
    private final List<String> statsLines;
    private final List<String> rulesLines;

    private AnarchyConfig(
            String title, String prefix, String hubServer,
            String bedrockMainTag, String bedrockInfoTag,
            boolean rpEnabled, String rpUrl, String rpSha1, boolean rpRequired, String rpPrompt,
            Map<String, String> commands, List<String> statsLines, List<String> rulesLines
    ) {
        this.title = title;
        this.prefix = prefix;
        this.hubServer = hubServer;
        this.bedrockMainTag = bedrockMainTag;
        this.bedrockInfoTag = bedrockInfoTag;
        this.rpEnabled = rpEnabled;
        this.rpUrl = rpUrl;
        this.rpSha1 = rpSha1;
        this.rpRequired = rpRequired;
        this.rpPrompt = rpPrompt;
        this.commands = commands;
        this.statsLines = statsLines;
        this.rulesLines = rulesLines;
    }

    public static AnarchyConfig load(FileConfiguration cfg) {
        String title = cfg.getString("title", "Celestia Anarchy");
        String prefix = cfg.getString("prefix", "<#F5C542><bold>ᴄᴇʟᴇꜱᴛɪᴀ ᴀɴᴀʀᴄʜʏ</bold> <dark_gray>→</dark_gray> ");
        String hubServer = cfg.getString("hub-server", "Hub");

        String mainTag = cfg.getString("bedrock-tags.main", "§c§a§u§m");
        String infoTag = cfg.getString("bedrock-tags.info", "§c§a§u§i");

        boolean rpEnabled = cfg.getBoolean("resource-pack.enabled", false);
        String rpUrl = cfg.getString("resource-pack.url", "").trim();
        String rpSha1 = cfg.getString("resource-pack.sha1", "").trim().toLowerCase(Locale.ROOT);
        boolean rpRequired = cfg.getBoolean("resource-pack.required", false);
        String rpPrompt = cfg.getString("resource-pack.prompt", "<#F5C542>Memuat Celestia Anarchy...");

        Map<String, String> cmds = new LinkedHashMap<>();
        cmds.put("auction", "ah");
        cmds.put("orders", "order");
        cmds.put("bounty", "bounty");
        cmds.put("duels", "duel");
        cmds.put("shards", "shard shop");
        cmds.put("rtp", "rtp");
        cmds.put("spawn", "spawn");
        cmds.put("team", "team");
        ConfigurationSection cSec = cfg.getConfigurationSection("commands");
        if (cSec != null) {
            for (String key : cSec.getKeys(false)) {
                String val = cSec.getString(key, "").trim();
                if (!val.isBlank()) {
                    cmds.put(key.toLowerCase(Locale.ROOT), val.startsWith("/") ? val.substring(1) : val);
                }
            }
        }

        List<String> stats = new ArrayList<>(cfg.getStringList("stats-lines"));
        List<String> rules = new ArrayList<>(cfg.getStringList("rules-lines"));

        return new AnarchyConfig(
                title, prefix, hubServer,
                mainTag, infoTag,
                rpEnabled, rpUrl, rpSha1, rpRequired, rpPrompt,
                Map.copyOf(cmds), List.copyOf(stats), List.copyOf(rules)
        );
    }

    public String title() { return title; }
    public String prefix() { return prefix; }
    public String hubServer() { return hubServer; }
    public String bedrockMainTag() { return bedrockMainTag; }
    public String bedrockInfoTag() { return bedrockInfoTag; }
    public boolean rpEnabled() { return rpEnabled; }
    public String rpUrl() { return rpUrl; }
    public String rpSha1() { return rpSha1; }
    public boolean rpRequired() { return rpRequired; }
    public String rpPrompt() { return rpPrompt; }
    public List<String> statsLines() { return statsLines; }
    public List<String> rulesLines() { return rulesLines; }

    public String commandFor(String id) {
        return commands.getOrDefault(id.toLowerCase(Locale.ROOT), "");
    }

    public static boolean isSafeHttpUrl(String url) {
        if (url == null || url.isBlank()) {
            return false;
        }
        String low = url.trim().toLowerCase(Locale.ROOT);
        return low.startsWith("https://") || low.startsWith("http://");
    }

    public static boolean isValidSha1(String sha1) {
        return sha1 != null && sha1.matches("[0-9a-f]{40}");
    }
}
