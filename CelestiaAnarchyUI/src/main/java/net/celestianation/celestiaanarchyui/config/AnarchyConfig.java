package net.celestianation.celestiaanarchyui.config;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class AnarchyConfig {
    private final String title;
    private final String prefix;
    private final String hubServer;
    private final String bedrockMainTag;
    private final String bedrockUtilTag;
    private final String bedrockProfilTag;
    private final String bedrockSpawnTag;
    private final String bedrockWarpsTag;
    private final String bedrockTeamTag;
    private final String bedrockHubTag;
    private final String bedrockInfoTag;
    private final String bedrockTpaTag;
    private final String bedrockTpaPopupTag;
    private final String bedrockTpaPickerTag;
    private final String bedrockTpaHerePickerTag;
    private final boolean rpEnabled;
    private final String rpUrl;
    private final String rpSha1;
    private final boolean rpRequired;
    private final String rpPrompt;
    private final boolean combatGuardEnabled;
    private final int combatDurationSeconds;
    private final Set<String> combatBlockedFeatures;
    private final String liveStatusFormat;
    private final Map<String, String> commands;
    private final boolean tpaEnabled;
    private final boolean tpaBedrockAutoPopup;
    private final int tpaPopupDelayTicks;
    private final int tpaExpireSeconds;
    private final Map<String, String> tpaCommands;
    private final List<String> profileLines;
    private final List<String> rulesLines;

    private AnarchyConfig(
            String title, String prefix, String hubServer,
            String bedrockMainTag, String bedrockUtilTag, String bedrockProfilTag,
            String bedrockSpawnTag, String bedrockWarpsTag, String bedrockTeamTag, String bedrockHubTag, String bedrockInfoTag,
            String bedrockTpaTag, String bedrockTpaPopupTag, String bedrockTpaPickerTag, String bedrockTpaHerePickerTag,
            boolean rpEnabled, String rpUrl, String rpSha1, boolean rpRequired, String rpPrompt,
            boolean combatGuardEnabled, int combatDurationSeconds, Set<String> combatBlockedFeatures,
            String liveStatusFormat,
            Map<String, String> commands,
            boolean tpaEnabled, boolean tpaBedrockAutoPopup, int tpaPopupDelayTicks, int tpaExpireSeconds,
            Map<String, String> tpaCommands,
            List<String> profileLines, List<String> rulesLines
    ) {
        this.title = title;
        this.prefix = prefix;
        this.hubServer = hubServer;
        this.bedrockMainTag = bedrockMainTag;
        this.bedrockUtilTag = bedrockUtilTag;
        this.bedrockProfilTag = bedrockProfilTag;
        this.bedrockSpawnTag = bedrockSpawnTag;
        this.bedrockWarpsTag = bedrockWarpsTag;
        this.bedrockTeamTag = bedrockTeamTag;
        this.bedrockHubTag = bedrockHubTag;
        this.bedrockInfoTag = bedrockInfoTag;
        this.bedrockTpaTag = bedrockTpaTag;
        this.bedrockTpaPopupTag = bedrockTpaPopupTag;
        this.bedrockTpaPickerTag = bedrockTpaPickerTag;
        this.bedrockTpaHerePickerTag = bedrockTpaHerePickerTag;
        this.rpEnabled = rpEnabled;
        this.rpUrl = rpUrl;
        this.rpSha1 = rpSha1;
        this.rpRequired = rpRequired;
        this.rpPrompt = rpPrompt;
        this.combatGuardEnabled = combatGuardEnabled;
        this.combatDurationSeconds = combatDurationSeconds;
        this.combatBlockedFeatures = combatBlockedFeatures;
        this.liveStatusFormat = liveStatusFormat;
        this.commands = commands;
        this.tpaEnabled = tpaEnabled;
        this.tpaBedrockAutoPopup = tpaBedrockAutoPopup;
        this.tpaPopupDelayTicks = tpaPopupDelayTicks;
        this.tpaExpireSeconds = tpaExpireSeconds;
        this.tpaCommands = tpaCommands;
        this.profileLines = profileLines;
        this.rulesLines = rulesLines;
    }

    public static AnarchyConfig load(FileConfiguration cfg) {
        String title = cfg.getString("title", "Celestia Anarchy");
        String prefix = cfg.getString("prefix", "<#94BCFC><bold>ᴄᴇʟᴇꜱᴛɪᴀ</bold> <#DC5CEB><bold>ᴀɴᴀʀᴄʜʏ</bold> <dark_gray>→</dark_gray> ");
        String hubServer = cfg.getString("hub-server", "Hub");

        String mainTag = cfg.getString("bedrock-tags.main", "§c§a§u§m");
        String utilTag = cfg.getString("bedrock-tags.util", "§c§a§u§u");
        String profilTag = cfg.getString("bedrock-tags.profil", "§c§a§u§p");
        String spawnTag = cfg.getString("bedrock-tags.spawn", "§c§a§u§s");
        String warpsTag = cfg.getString("bedrock-tags.warps", "§c§a§u§w");
        String teamTag = cfg.getString("bedrock-tags.team", "§c§a§u§t");
        String hubTag = cfg.getString("bedrock-tags.hub", "§c§a§u§h");
        String infoTag = cfg.getString("bedrock-tags.info", "§c§a§u§i");
        String tpaTag = cfg.getString("bedrock-tags.tpa", "§c§a§u§a");
        String tpaPopupTag = cfg.getString("bedrock-tags.tpa-popup", "§c§a§u§q");
        String tpaPickerTag = cfg.getString("bedrock-tags.tpa-picker", "§c§a§u§v");
        String tpaHerePickerTag = cfg.getString("bedrock-tags.tpahere-picker", "§c§a§u§x");

        boolean rpEnabled = cfg.getBoolean("resource-pack.enabled", false);
        String rpUrl = cfg.getString("resource-pack.url", "").trim();
        String rpSha1 = cfg.getString("resource-pack.sha1", "").trim().toLowerCase(Locale.ROOT);
        boolean rpRequired = cfg.getBoolean("resource-pack.required", false);
        String rpPrompt = cfg.getString("resource-pack.prompt", "<#94BCFC>Memuat Celestia Anarchy...");

        boolean combatEnabled = cfg.getBoolean("combat-guard.enabled", true);
        int combatSecs = Math.max(1, cfg.getInt("combat-guard.duration-seconds", 15));
        Set<String> blocked = new HashSet<>();
        List<String> rawBlocked = cfg.getStringList("combat-guard.blocked-features");
        if (rawBlocked.isEmpty()) {
            blocked.addAll(List.of("spawn", "afk", "rtp", "home", "warp", "warpshop", "warpbillford", "warprtpzone", "warpnether", "warpend", "warpoverworld", "crates", "teamhome", "hub"));
        } else {
            for (String b : rawBlocked) {
                if (b != null && !b.isBlank()) {
                    blocked.add(b.trim().toLowerCase(Locale.ROOT));
                }
            }
        }

        String liveStatus = cfg.getString("live-status-format",
                "<#9A9CBA>{online} Online <dark_gray>• <#94BCFC>{ping}ms <dark_gray>• <#C6DEFF>${balance} <dark_gray>• <#DC5CEB>{shards} Shards <dark_gray>• {combat}");

        Map<String, String> cmds = new LinkedHashMap<>();
        cmds.put("auction", "ah");
        cmds.put("orders", "order");
        cmds.put("bounty", "bounty");
        cmds.put("duels", "duel");
        cmds.put("shards", "shard shop");
        cmds.put("rtp", "rtp");
        cmds.put("spawn", "spawn");
        cmds.put("afk", "afk");
        cmds.put("team", "team");
        cmds.put("teamhome", "team home");
        cmds.put("teamsethome", "team sethome");
        cmds.put("teamchat", "team chat");
        cmds.put("shop", "shop");
        cmds.put("warpshop", "warp shop");
        cmds.put("warpbillford", "warp billford");
        cmds.put("warprtpzone", "warp rtpzone");
        cmds.put("warpnether", "warp nether");
        cmds.put("warpend", "warp end");
        cmds.put("warpoverworld", "warp overworld");
        cmds.put("nv", "nv");
        cmds.put("discord", "discord");
        cmds.put("media", "media");
        cmds.put("rules", "rules");
        cmds.put("worth", "worth");
        cmds.put("billford", "billford");
        cmds.put("sell", "sell");
        cmds.put("crates", "warp crates");
        cmds.put("home", "home");
        cmds.put("warp", "warp");
        cmds.put("ec", "ec");
        cmds.put("lb", "leaderboard");
        cmds.put("settings", "settings");
        cmds.put("stats", "stats");
        ConfigurationSection cSec = cfg.getConfigurationSection("commands");
        if (cSec != null) {
            for (String key : cSec.getKeys(false)) {
                String val = cSec.getString(key, "").trim();
                if (!val.isBlank()) {
                    cmds.put(key.toLowerCase(Locale.ROOT), val.startsWith("/") ? val.substring(1) : val);
                }
            }
        }

        boolean tpaEnabled = cfg.getBoolean("tpa.enabled", true);
        boolean tpaAutoPopup = cfg.getBoolean("tpa.bedrock-auto-popup", true);
        int tpaDelay = Math.max(1, cfg.getInt("tpa.popup-delay-ticks", 10));
        int tpaExpire = Math.max(10, cfg.getInt("tpa.expire-seconds", 60));
        Map<String, String> tpaCmds = new LinkedHashMap<>();
        tpaCmds.put("tpa", "tpa {player}");
        tpaCmds.put("tpahere", "tpahere {player}");
        tpaCmds.put("tpaccept", "tpaccept {player}");
        tpaCmds.put("tpaccept-plain", "tpaccept");
        tpaCmds.put("tpdeny", "tpadeny {player}");
        tpaCmds.put("tpdeny-alt", "tpdeny {player}");
        tpaCmds.put("tpacancel", "tpacancel");
        tpaCmds.put("tpatoggle", "tpatoggle");
        tpaCmds.put("tpaheretoggle", "tpaheretoggle");
        tpaCmds.put("tpaauto", "tpaauto");
        tpaCmds.put("tpaguitoggle", "tpaguitoggle");
        ConfigurationSection tSec = cfg.getConfigurationSection("tpa.commands");
        if (tSec != null) {
            for (String key : tSec.getKeys(false)) {
                String val = tSec.getString(key, "").trim();
                if (!val.isBlank()) {
                    tpaCmds.put(key.toLowerCase(Locale.ROOT), val.startsWith("/") ? val.substring(1) : val);
                }
            }
        }

        List<String> profile = new ArrayList<>(cfg.getStringList("profile-lines"));
        if (profile.isEmpty()) {
            profile.addAll(cfg.getStringList("stats-lines"));
        }
        List<String> rules = new ArrayList<>(cfg.getStringList("rules-lines"));

        return new AnarchyConfig(
                title, prefix, hubServer,
                mainTag, utilTag, profilTag, spawnTag, warpsTag, teamTag, hubTag, infoTag,
                tpaTag, tpaPopupTag, tpaPickerTag, tpaHerePickerTag,
                rpEnabled, rpUrl, rpSha1, rpRequired, rpPrompt,
                combatEnabled, combatSecs, Set.copyOf(blocked),
                liveStatus,
                Map.copyOf(cmds),
                tpaEnabled, tpaAutoPopup, tpaDelay, tpaExpire, Map.copyOf(tpaCmds),
                List.copyOf(profile), List.copyOf(rules)
        );
    }

    public String title() { return title; }
    public String prefix() { return prefix; }
    public String hubServer() { return hubServer; }
    public String bedrockMainTag() { return bedrockMainTag; }
    public String bedrockUtilTag() { return bedrockUtilTag; }
    public String bedrockProfilTag() { return bedrockProfilTag; }
    public String bedrockSpawnTag() { return bedrockSpawnTag; }
    public String bedrockWarpsTag() { return bedrockWarpsTag; }
    public String bedrockTeamTag() { return bedrockTeamTag; }
    public String bedrockHubTag() { return bedrockHubTag; }
    public String bedrockInfoTag() { return bedrockInfoTag; }
    public String bedrockTpaTag() { return bedrockTpaTag; }
    public String bedrockTpaPopupTag() { return bedrockTpaPopupTag; }
    public String bedrockTpaPickerTag() { return bedrockTpaPickerTag; }
    public String bedrockTpaHerePickerTag() { return bedrockTpaHerePickerTag; }
    public boolean rpEnabled() { return rpEnabled; }
    public String rpUrl() { return rpUrl; }
    public String rpSha1() { return rpSha1; }
    public boolean rpRequired() { return rpRequired; }
    public String rpPrompt() { return rpPrompt; }
    public boolean combatGuardEnabled() { return combatGuardEnabled; }
    public int combatDurationSeconds() { return combatDurationSeconds; }
    public boolean isCombatBlocked(String featureId) {
        return featureId != null && combatBlockedFeatures.contains(featureId.toLowerCase(Locale.ROOT));
    }
    public String liveStatusFormat() { return liveStatusFormat; }
    public List<String> profileLines() { return profileLines; }
    public List<String> rulesLines() { return rulesLines; }

    public String commandFor(String id) {
        return commands.getOrDefault(id.toLowerCase(Locale.ROOT), "");
    }

    public boolean tpaEnabled() { return tpaEnabled; }
    public boolean tpaBedrockAutoPopup() { return tpaBedrockAutoPopup; }
    public int tpaPopupDelayTicks() { return tpaPopupDelayTicks; }
    public int tpaExpireSeconds() { return tpaExpireSeconds; }
    public String tpaCommand(String id) {
        return tpaCommands.getOrDefault(id.toLowerCase(Locale.ROOT), "");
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
