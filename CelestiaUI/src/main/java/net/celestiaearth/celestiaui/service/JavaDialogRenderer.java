package net.celestiaearth.celestiaui.service;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.body.PlainMessageDialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.SingleOptionDialogInput;
import io.papermc.paper.registry.data.dialog.input.TextDialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.celestiaearth.celestiaui.config.ConfigManager;
import net.celestiaearth.celestiaui.config.GuideTopicConfig;
import net.celestiaearth.celestiaui.config.LeaderboardConfig;
import net.celestiaearth.celestiaui.config.MenuButtonConfig;
import net.celestiaearth.celestiaui.config.PersonalWaypoint;
import net.celestiaearth.celestiaui.config.RankTierConfig;
import net.celestiaearth.celestiaui.config.VoteLinkConfig;
import net.celestiaearth.celestiaui.config.WaypointConfig;
import net.celestiaearth.celestiaui.data.PlayerDataStore;
import net.celestiaearth.celestiaui.util.DirectionUtil;
import net.celestiaearth.celestiaui.util.InputValidator;
import net.celestiaearth.celestiaui.util.TextUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Renders 100% non-inventory Java Edition UIs using Paper 1.21.7+ Dialog API.
 * Keeps the native Minecraft font (minecraft:default) and never applies
 * CustomModelData to PLAYER_HEAD (avoids CelestiaEarth 3.4x scale override).
 */
@SuppressWarnings("UnstableApiUsage")
public final class JavaDialogRenderer {
    private static final int BODY_WIDTH = 456;
    private static final int EXIT_WIDTH = 148;
    private static final ClickCallback.Options SINGLE_USE = ClickCallback.Options.builder()
            .uses(1)
            .lifetime(Duration.ofMinutes(15))
            .build();

    private final Plugin plugin;
    private final ConfigManager config;
    private final UIRouter router;
    private final JavaCanvasScreenRenderer canvasRenderer;

    public JavaDialogRenderer(Plugin plugin, ConfigManager config, UIRouter router) {
        this.plugin = plugin;
        this.config = config;
        this.router = router;
        this.canvasRenderer = new JavaCanvasScreenRenderer(plugin, config, router);
    }

    private boolean useCanvas() {
        boolean active = config.useUiSpriteIcons() && config.javaCanvasUi();
        if (active) {
            JavaCanvasBuilder.setCustomFontEnabled(config.javaCustomFont());
        }
        return active;
    }

    private String sprite(char codePoint) {
        if (!config.useUiSpriteIcons()) {
            return "";
        }
        return "<font:celestiaearth:ui><white>" + codePoint + "</white></font> ";
    }

    private String dividerLine(String label) {
        if (config.useUiSpriteIcons()) {
            return "<#94A3B8><bold>" + label + "</bold></#94A3B8>\n"
                    + "<font:celestiaearth:ui><white>\uE80F</white></font>";
        }
        return "<#2A3A52>──────────</#2A3A52>  <#94A3B8><bold>" + label + "</bold></#94A3B8>  <#2A3A52>──────────</#2A3A52>";
    }

    private DialogBody navBarBody(String activeKey) {
        String[][] tabs = {
                {"menu", "Menu", "Buka Menu Cepat (/cmenu)"},
                {"profile", "Profil", "Buka Paspor Pemain (/profile)"},
                {"map", "Peta", "Buka Peta Dunia (/cmap)"},
                {"settings", "Atur", "Buka Pengaturan UI (/csettings)"}
        };
        Component bar = Component.empty();
        for (int i = 0; i < tabs.length; i++) {
            if (i > 0) {
                bar = bar.append(Component.text("   |   ", TextColor.color(0x2A3A52)));
            }
            String key = tabs[i][0];
            String label = tabs[i][1];
            String tip = tabs[i][2];
            if (key.equals(activeKey)) {
                bar = bar.append(Component.text("[ ", TextColor.color(0x60A5FA))
                        .append(Component.text(label.toUpperCase(java.util.Locale.ROOT), TextColor.color(0xF8FAFC))
                                .decoration(TextDecoration.BOLD, true))
                        .append(Component.text(" ]", TextColor.color(0x60A5FA))));
            } else {
                bar = bar.append(Component.text(label, TextColor.color(0x94A3B8))
                        .hoverEvent(HoverEvent.showText(Component.text(tip, TextColor.color(0xE2E8F0))))
                        .clickEvent(ClickEvent.callback(audience -> {
                            if (audience instanceof Player p) {
                                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                                    if (p.isOnline()) {
                                        router.executeSimpleAction(p, "open_module", key);
                                    }
                                }, 1L);
                            }
                        }, SINGLE_USE)));
            }
        }
        if (config.useUiSpriteIcons()) {
            bar = bar.appendNewline().append(TextUtil.mm("<font:celestiaearth:ui><white>\uE80F</white></font>"));
        } else {
            bar = bar.appendNewline().append(Component.text("────────────────────────────────────────────", TextColor.color(0x222E40)));
        }
        return DialogBody.plainMessage(bar, BODY_WIDTH);
    }

    private List<DialogBody> withNav(String activeKey, List<DialogBody> bodies) {
        List<DialogBody> out = new ArrayList<>(bodies.size() + 1);
        out.add(navBarBody(activeKey));
        out.addAll(bodies);
        return out;
    }

    private String buttonSpriteFor(String id) {
        if (!config.useUiSpriteIcons() || id == null) {
            return "";
        }
        return switch (id.toLowerCase(java.util.Locale.ROOT)) {
            case "profile" -> sprite('\uE80E');
            case "map", "pw" -> sprite('\uE80B');
            case "rtp", "spawn" -> sprite('\uE80A');
            case "skills" -> sprite('\uE806');
            case "jobs" -> sprite('\uE807');
            case "quests", "guide" -> sprite('\uE80E');
            case "backpack" -> sprite('\uE801');
            case "team", "team_info", "team_home" -> sprite('\uE804');
            case "pay", "shop", "ah" -> sprite('\uE802');
            case "tpa" -> sprite('\uE80A');
            case "msg", "discord" -> sprite('\uE801');
            case "crates", "vote" -> sprite('\uE808');
            case "warps" -> sprite('\uE805');
            case "rules" -> sprite('\uE80E');
            case "settings" -> sprite('\uE801');
            case "teleport", "tpa_list", "home" -> sprite('\uE80A');
            case "tpa_accept" -> sprite('\uE808');
            case "tpa_deny" -> sprite('\uE809');
            case "report", "bug" -> sprite('\uE80D');
            case "top", "leaderboard" -> sprite('\uE808');
            case "rank", "ranks", "store" -> sprite('\uE803');
            case "start", "commands" -> sprite('\uE80E');
            case "claim" -> sprite('\uE805');
            case "economy" -> sprite('\uE802');
            default -> "";
        };
    }

    public void showProfile(Player viewer, ProfileSnapshot snap) {
        if (useCanvas()) { canvasRenderer.showProfile(viewer, snap); return; }
        List<DialogBody> bodies = new ArrayList<>();

        // Header item: PLAYER_HEAD without CustomModelData
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        head.editMeta(SkullMeta.class, meta -> meta.setOwningPlayer(snap.target()));

        Component status = TextUtil.mm(snap.online()
                ? config.string("profile.status_online", "<#4ADE80>● Online</#4ADE80>")
                : config.string("profile.status_offline", "<#94A3B8>○ Offline</#94A3B8>"));
        Component rankComp = TextUtil.fromExternal(snap.rank());
        Component tagComp = snap.tag().isBlank()
                ? Component.empty()
                : Component.text(" ").append(TextUtil.fromExternal(snap.tag()));
        Component badgeComp = snap.levelBadge().isBlank()
                ? Component.empty()
                : Component.text(" ").append(TextUtil.fromExternal(snap.levelBadge()));

        Component headerText = TextUtil.mm(
                "<rank> <#F1F5F9><bold><name></bold></#F1F5F9><tag><badge>\n"
                        + "<status>  <#475569>|</#475569>  <#94A3B8>Waktu Main:</#94A3B8> <#F1F5F9><playtime></#F1F5F9>",
                Placeholder.component("rank", rankComp),
                Placeholder.unparsed("name", snap.name()),
                Placeholder.component("tag", tagComp),
                Placeholder.component("badge", badgeComp),
                Placeholder.component("status", status),
                Placeholder.unparsed("playtime", snap.playtime())
        );
        PlainMessageDialogBody headerDesc = DialogBody.plainMessage(headerText, 410);
        bodies.add(DialogBody.item(head, headerDesc, false, false, 16, 16));

        // Compact horizontal landscape groups separated by sleek obsidian hairline dividers
        Component econGroup = TextUtil.mm(
                dividerLine("EKONOMI & WILAYAH") + "\n"
                        + sprite('\uE802') + "<#94A3B8>Saldo:</#94A3B8> <#4ADE80><money></#4ADE80>  <#64748B>·</#64748B>  "
                        + sprite('\uE803') + "<#94A3B8>Koin:</#94A3B8> <#60A5FA><coins></#60A5FA>  <#64748B>·</#64748B>  "
                        + sprite('\uE804') + "<#94A3B8>Tim:</#94A3B8> <#F1F5F9><team></#F1F5F9>  <#64748B>·</#64748B>  "
                        + sprite('\uE805') + "<#94A3B8>Klaim:</#94A3B8> <#F1F5F9><claim></#F1F5F9>",
                Placeholder.component("money", TextUtil.fromExternal(snap.money())),
                Placeholder.component("coins", TextUtil.fromExternal(snap.coins())),
                Placeholder.component("team", TextUtil.fromExternal(snap.team())),
                Placeholder.component("claim", TextUtil.fromExternal(snap.claimBlocks()))
        );
        bodies.add(DialogBody.plainMessage(econGroup, BODY_WIDTH));

        Component progGroup = TextUtil.mm(
                dividerLine("PROGRES") + "\n"
                        + sprite('\uE806') + "<#94A3B8>Daya Keahlian:</#94A3B8> <#93C5FD><power></#93C5FD>  <#64748B>·</#64748B>  "
                        + sprite('\uE807') + "<#94A3B8>Pekerjaan:</#94A3B8> <#F1F5F9><jobs></#F1F5F9>  <#64748B>·</#64748B>  "
                        + sprite('\uE808') + "<#94A3B8>Vote:</#94A3B8> <#4ADE80><votes></#4ADE80>  <#64748B>·</#64748B>  "
                        + sprite('\uE809') + "<#94A3B8>K/D:</#94A3B8> <#F1F5F9><kills></#F1F5F9><#94A3B8>/</#94A3B8><#F1F5F9><deaths></#F1F5F9>",
                Placeholder.component("power", TextUtil.fromExternal(snap.auraPower())),
                Placeholder.component("votes", TextUtil.fromExternal(snap.votes())),
                Placeholder.component("jobs", TextUtil.fromExternal(snap.jobs())),
                Placeholder.unparsed("kills", snap.kills()),
                Placeholder.unparsed("deaths", snap.deaths())
        );
        bodies.add(DialogBody.plainMessage(progGroup, BODY_WIDTH));

        int width = clampBtnWidth(config.integer("profile.button_width", 146));
        int cols = clampCols(config.integer("profile.columns", 3));
        List<ActionButton> actions = new ArrayList<>();
        for (MenuButtonConfig btn : config.profileButtons()) {
            if (!btn.isVisibleFor(snap.self())) {
                continue;
            }
            actions.add(buildMenuButton(btn, width, snap));
        }

        Component title = TextUtil.mm(config.string("profile.title", "<#F1F5F9><bold>PASPOR PEMAIN</bold></#F1F5F9>"));
        ActionButton exit = closeButton(config.string("profile.exit_label", "<#94A3B8>Tutup</#94A3B8>"), EXIT_WIDTH);
        openMultiOrNotice(viewer, title, bodies, actions, cols, exit, snap.self() ? "profile" : "");
    }

    public void showWelcome(Player viewer) {
        if (useCanvas()) { canvasRenderer.showWelcome(viewer); return; }
        List<DialogBody> bodies = new ArrayList<>();
        if (config.useServerPackLogo() && !config.logoGlyph().isEmpty()) {
            bodies.add(DialogBody.plainMessage(Component.text(config.logoGlyph()), BODY_WIDTH));
        }
        StringBuilder sb = new StringBuilder();
        for (String line : config.stringList("welcome.lines")) {
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(line.replace("{player}", TextUtil.escapeTags(viewer.getName())));
        }
        bodies.add(DialogBody.plainMessage(TextUtil.mm(sb.toString()), BODY_WIDTH));

        int width = clampBtnWidth(config.integer("welcome.button_width", 108));
        int cols = clampCols(config.integer("welcome.columns", 4));
        List<ActionButton> actions = new ArrayList<>();
        for (MenuButtonConfig btn : config.welcomeButtons()) {
            actions.add(buildMenuButton(btn, width, null));
        }

        Component title = TextUtil.mm(config.string("welcome.title", "<#F1F5F9><bold>SELAMAT DATANG</bold></#F1F5F9>"));
        ActionButton exit = closeButton(config.string("welcome.exit_label", "<#4ADE80><bold>Mulai Main</bold></#4ADE80>"), 200);
        openMultiOrNotice(viewer, title, bodies, actions, cols, exit);
    }

    public void showQuickHub(Player viewer) {
        if (useCanvas()) { canvasRenderer.showQuickHub(viewer, 0); return; }
        List<DialogBody> bodies = new ArrayList<>();
        Component sub = TextUtil.mm(config.string("quick_hub.subtitle",
                "<#94A3B8>Pilih pintasan menuju fitur utama CelestiaEarth.</#94A3B8>"));
        bodies.add(DialogBody.plainMessage(sub, BODY_WIDTH));

        int width = clampBtnWidth(config.integer("quick_hub.button_width", 108));
        int cols = clampCols(config.integer("quick_hub.columns", 4));
        List<ActionButton> actions = new ArrayList<>();
        for (MenuButtonConfig btn : config.quickHubButtons()) {
            actions.add(buildMenuButton(btn, width, null));
        }

        Component title = TextUtil.mm(config.string("quick_hub.title", "<#F1F5F9><bold>MENU CEPAT</bold></#F1F5F9>"));
        ActionButton exit = closeButton(config.string("quick_hub.exit_label", "<#94A3B8>Tutup</#94A3B8>"), EXIT_WIDTH);
        openMultiOrNotice(viewer, title, bodies, actions, cols, exit, "menu");
    }

    public void showRules(Player viewer) {
        if (useCanvas()) { canvasRenderer.showRules(viewer); return; }
        Component body = joinLines(config.stringList("rules.lines"));
        Component title = TextUtil.mm(config.string("rules.title", "<#F1F5F9><bold>ATURAN SERVER</bold></#F1F5F9>"));

        ActionButton agree = ActionButton.builder(
                        TextUtil.mm(config.string("rules.agree_label", "<#4ADE80><bold>Saya Setuju</bold></#4ADE80>")))
                .tooltip(Component.text("Konfirmasi bahwa kamu menyetujui aturan server"))
                .width(156)
                .action(callback(p -> router.handleAgreeRules(p)))
                .build();
        ActionButton exit = closeButton(config.string("rules.exit_label", "<#94A3B8>Tutup</#94A3B8>"), 156);

        openMultiOrNotice(viewer, title, List.of(DialogBody.plainMessage(body, BODY_WIDTH)), List.of(agree), 1, exit);
    }

    public void showVote(Player viewer, String totalVotes) {
        if (useCanvas()) { canvasRenderer.showVote(viewer, totalVotes); return; }
        StringBuilder sb = new StringBuilder();
        for (String line : config.stringList("vote.lines")) {
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(line.replace("{votes}", TextUtil.escapeTags(totalVotes)));
        }
        Component body = TextUtil.mm(sb.toString());
        Component title = TextUtil.mm(config.string("vote.title", "<#F1F5F9><bold>VOTE SERVER</bold></#F1F5F9>"));

        List<ActionButton> actions = new ArrayList<>();
        for (VoteLinkConfig link : config.voteLinks()) {
            if (!InputValidator.isSafeHttpUrl(link.url())) {
                continue;
            }
            ActionButton.Builder b = ActionButton.builder(TextUtil.mm("<#F1F5F9>" + link.label() + "</#F1F5F9>"))
                    .width(156)
                    .action(DialogAction.staticAction(ClickEvent.openUrl(link.url())));
            if (!link.tooltip().isBlank()) {
                b.tooltip(Component.text(link.tooltip()));
            }
            actions.add(b.build());
        }
        ActionButton exit = closeButton(config.string("vote.exit_label", "<#94A3B8>Tutup</#94A3B8>"), EXIT_WIDTH);
        openMultiOrNotice(viewer, title, List.of(DialogBody.plainMessage(body, BODY_WIDTH)), actions, 2, exit);
    }

    public void showChangelog(Player viewer) {
        if (useCanvas()) { canvasRenderer.showChangelog(viewer); return; }
        Component body = joinLines(config.stringList("changelog.lines"));
        Component title = TextUtil.mm(config.string("changelog.title", "<#F1F5F9><bold>CATATAN PEMBARUAN</bold></#F1F5F9>"));

        List<ActionButton> actions = new ArrayList<>();
        String discord = config.discordUrl();
        if (InputValidator.isSafeHttpUrl(discord)) {
            actions.add(ActionButton.builder(TextUtil.mm(config.string("changelog.discord_label", "<#60A5FA>Discord</#60A5FA>")))
                    .tooltip(Component.text("Buka Discord CelestiaEarth"))
                    .width(156)
                    .action(DialogAction.staticAction(ClickEvent.openUrl(discord)))
                    .build());
        }
        String store = config.storeUrl();
        if (InputValidator.isSafeHttpUrl(store)) {
            actions.add(ActionButton.builder(TextUtil.mm(config.string("changelog.store_label", "<#4ADE80>Toko</#4ADE80>")))
                    .tooltip(Component.text("Buka Toko Web CelestiaEarth"))
                    .width(156)
                    .action(DialogAction.staticAction(ClickEvent.openUrl(store)))
                    .build());
        }
        ActionButton exit = closeButton(config.string("changelog.exit_label", "<#94A3B8>Tutup</#94A3B8>"), EXIT_WIDTH);
        openMultiOrNotice(viewer, title, List.of(DialogBody.plainMessage(body, BODY_WIDTH)), actions, 2, exit);
    }

    public void showMap(Player viewer, List<PersonalWaypoint> personalWaypoints) {
        if (useCanvas()) { canvasRenderer.showMap(viewer, personalWaypoints, 0); return; }
        Location loc = viewer.getLocation();
        String worldName = loc.getWorld() == null ? "world" : loc.getWorld().getName();
        String mapUrl = DirectionUtil.buildSquaremapUrl(config, loc);

        List<DialogBody> bodies = new ArrayList<>();
        Component pos = TextUtil.mm(
                dividerLine("POSISI SAAT INI") + "\n"
                        + sprite('\uE80A') + "<#94A3B8>Koordinat:</#94A3B8> <#F1F5F9><bold>X <x> · Y <y> · Z <z></bold></#F1F5F9>  <#64748B>·</#64748B>  "
                        + sprite('\uE80B') + "<#94A3B8>Dunia:</#94A3B8> <#F1F5F9><world></#F1F5F9>  <#64748B>·</#64748B>  "
                        + "<#94A3B8>Arah:</#94A3B8> <#60A5FA><facing></#60A5FA>  <#64748B>·</#64748B>  "
                        + sprite('\uE80C') + "<#94A3B8>Bioma:</#94A3B8> <#4ADE80><biome></#4ADE80>",
                Placeholder.unparsed("x", String.valueOf(loc.getBlockX())),
                Placeholder.unparsed("y", String.valueOf(loc.getBlockY())),
                Placeholder.unparsed("z", String.valueOf(loc.getBlockZ())),
                Placeholder.unparsed("world", DirectionUtil.formatWorld(worldName)),
                Placeholder.unparsed("facing", DirectionUtil.shortFacing(loc.getYaw()) + " (" + DirectionUtil.fullFacing(loc.getYaw()) + ")"),
                Placeholder.unparsed("biome", DirectionUtil.formatBiome(loc))
        );
        bodies.add(DialogBody.plainMessage(pos, BODY_WIDTH));

        if (!personalWaypoints.isEmpty()) {
            StringBuilder wpLines = new StringBuilder(
                    dividerLine("TITIK PRIBADI (" + personalWaypoints.size() + "/" + config.maxPersonalWaypoints() + ")"));
            for (PersonalWaypoint wp : personalWaypoints) {
                String dist = wp.world().equals(worldName)
                        ? " (" + DirectionUtil.horizontalDistance(loc, wp.x(), wp.z()) + " blok)"
                        : " (" + DirectionUtil.formatWorld(wp.world()) + ")";
                wpLines.append("\n<#60A5FA>•</#60A5FA> <#F1F5F9>")
                        .append(wp.name())
                        .append("</#F1F5F9> <#94A3B8>X ")
                        .append(wp.x()).append(", Y ").append(wp.y()).append(", Z ").append(wp.z())
                        .append(dist).append("</#94A3B8>");
            }
            bodies.add(DialogBody.plainMessage(TextUtil.mm(wpLines.toString()), BODY_WIDTH));
        }

        int width = clampBtnWidth(config.integer("map.button_width", 146));
        int cols = clampCols(config.integer("map.columns", 3));
        List<ActionButton> actions = new ArrayList<>();

        if (InputValidator.isSafeHttpUrl(mapUrl)) {
            actions.add(ActionButton.builder(TextUtil.mm(sprite('\uE80B') + "<#4ADE80><bold>Buka Peta Web</bold></#4ADE80>"))
                    .tooltip(Component.text("Buka Squaremap di browser (" + mapUrl + ")"))
                    .width(width)
                    .action(DialogAction.staticAction(ClickEvent.openUrl(mapUrl)))
                    .build());
        }

        String shareMsg = router.formatShareCoords(viewer);
        actions.add(ActionButton.builder(TextUtil.mm(sprite('\uE80A') + "<#60A5FA>Bagikan Koordinat</#60A5FA>"))
                .tooltip(Component.text("Siapkan pesan koordinatmu di chat (opsional)"))
                .width(width)
                .action(DialogAction.staticAction(ClickEvent.suggestCommand(shareMsg)))
                .build());

        for (WaypointConfig wp : config.serverWaypoints()) {
            String labelText = buttonSpriteFor(wp.id()) + wp.label();
            if (wp.showDistance() && !wp.world().isBlank() && wp.world().equalsIgnoreCase(worldName)) {
                int dist = DirectionUtil.horizontalDistance(loc, wp.x(), wp.z());
                labelText = labelText + " <#94A3B8>(" + dist + "m)</#94A3B8>";
            }
            ActionButton.Builder b = ActionButton.builder(TextUtil.mm(labelText))
                    .width(width)
                    .action(callback(p -> router.executePlayerCommand(p, wp.command())));
            if (!wp.tooltip().isBlank()) {
                b.tooltip(Component.text(wp.tooltip()));
            }
            actions.add(b.build());
        }

        if (config.maxPersonalWaypoints() > 0) {
            actions.add(ActionButton.builder(TextUtil.mm(sprite('\uE80D') + "<#F1F5F9>Simpan Lokasi Ini</#F1F5F9>"))
                    .tooltip(Component.text("Simpan koordinat sekarang sebagai catatan pribadi (tanpa teleport)"))
                    .width(width)
                    .action(callback(router::openAddWaypoint))
                    .build());
            if (!personalWaypoints.isEmpty()) {
                actions.add(ActionButton.builder(TextUtil.mm("<#94A3B8>Hapus Titik Pribadi</#94A3B8>"))
                        .tooltip(Component.text("Kelola atau hapus titik lokasi pribadi yang tersimpan"))
                        .width(width)
                        .action(callback(router::openManageWaypoints))
                        .build());
            }
        }

        Component title = TextUtil.mm(config.string("map.title", "<#F1F5F9><bold>PETA DUNIA & LOKASI</bold></#F1F5F9>"));
        ActionButton exit = closeButton(config.string("map.exit_label", "<#94A3B8>Tutup</#94A3B8>"), EXIT_WIDTH);
        openMultiOrNotice(viewer, title, bodies, actions, cols, exit, "map");
    }

    public void showManageWaypoints(Player viewer, List<PersonalWaypoint> waypoints) {
        if (useCanvas()) { canvasRenderer.showManageWaypoints(viewer, waypoints); return; }
        List<DialogBody> bodies = List.of(DialogBody.plainMessage(
                TextUtil.mm("<#94A3B8>Pilih titik lokasi pribadi yang ingin dihapus. (Hanya catatan, tanpa teleport.)</#94A3B8>"),
                BODY_WIDTH));
        List<ActionButton> actions = new ArrayList<>();
        for (int i = 0; i < waypoints.size(); i++) {
            final int index = i;
            PersonalWaypoint wp = waypoints.get(i);
            actions.add(ActionButton.builder(TextUtil.mm("<#F87171>Hapus: </#F87171><#F1F5F9>" + wp.name() + "</#F1F5F9>"))
                    .tooltip(Component.text("X " + wp.x() + ", Y " + wp.y() + ", Z " + wp.z()))
                    .width(220)
                    .action(callback(p -> router.deleteWaypoint(p, index)))
                    .build());
        }
        ActionButton back = ActionButton.builder(TextUtil.mm("<#94A3B8>Kembali</#94A3B8>"))
                .width(156)
                .action(callback(router::openMap))
                .build();
        openMultiOrNotice(viewer, TextUtil.mm("<#F1F5F9><bold>KELOLA TITIK PRIBADI</bold></#F1F5F9>"), bodies, actions, 1, back);
    }

    public void showPayDialog(Player viewer, String targetName) {
        showTextInputDialog(
                viewer,
                TextUtil.mm("<#F1F5F9><bold>KIRIM SALDO</bold></#F1F5F9>"),
                TextUtil.mm("<#94A3B8>Masukkan nominal saldo yang ingin dikirim ke <#F1F5F9><bold><target></bold></#F1F5F9>.</#94A3B8>",
                        Placeholder.unparsed("target", targetName)),
                "amount",
                Component.text("Nominal (angka positif)"),
                "",
                20,
                TextUtil.mm("<#4ADE80><bold>Kirim</bold></#4ADE80>"),
                (player, value) -> router.submitPay(player, targetName, value)
        );
    }

    public void showMessageDialog(Player viewer, String targetName) {
        showTextInputDialog(
                viewer,
                TextUtil.mm("<#F1F5F9><bold>KIRIM PESAN</bold></#F1F5F9>"),
                TextUtil.mm("<#94A3B8>Tulis pesan pribadi untuk <#F1F5F9><bold><target></bold></#F1F5F9>.</#94A3B8>",
                        Placeholder.unparsed("target", targetName)),
                "message",
                Component.text("Isi pesan"),
                "",
                config.messageMaxLength(),
                TextUtil.mm("<#60A5FA><bold>Kirim</bold></#60A5FA>"),
                (player, value) -> router.submitMessage(player, targetName, value)
        );
    }

    public void showAddWaypointDialog(Player viewer) {
        Location loc = viewer.getLocation();
        showTextInputDialog(
                viewer,
                TextUtil.mm("<#F1F5F9><bold>SIMPAN TITIK LOKASI</bold></#F1F5F9>"),
                TextUtil.mm("<#94A3B8>Lokasi: <#F1F5F9>X <x>, Y <y>, Z <z></#F1F5F9>. Catatan ini hanya untuk penunjuk jarak (tanpa teleport gratis).</#94A3B8>",
                        Placeholder.unparsed("x", String.valueOf(loc.getBlockX())),
                        Placeholder.unparsed("y", String.valueOf(loc.getBlockY())),
                        Placeholder.unparsed("z", String.valueOf(loc.getBlockZ()))),
                "wp_name",
                Component.text("Nama lokasi (contoh: Rumah Utama)"),
                "",
                config.waypointMaxNameLength(),
                TextUtil.mm("<#4ADE80><bold>Simpan</bold></#4ADE80>"),
                router::submitAddWaypoint
        );
    }

    public void showSettingsDialog(Player viewer, PlayerDataStore.PlayerSettings settings) {
        Component title = TextUtil.mm(config.string("settings.title", "<#F1F5F9><bold>PENGATURAN PRIBADI</bold></#F1F5F9>"));
        Component body = TextUtil.mm(
                dividerLine("PREFERENSI & PRIVASI") + "\n"
                        + "<#94A3B8>Centang fitur yang ingin kamu aktifkan, lalu tekan <#4ADE80>Simpan</#4ADE80>.</#94A3B8>");

        List<DialogInput> inputs = List.of(
                DialogInput.bool("coords", TextUtil.mm("<#F1F5F9>Bilah Koordinat (/coords)</#F1F5F9>"), settings.coords(), "true", "false"),
                DialogInput.bool("sound", TextUtil.mm("<#F1F5F9>Efek Suara UI (buka menu & aksi)</#F1F5F9>"), settings.sound(), "true", "false"),
                DialogInput.bool("inspect", TextUtil.mm("<#F1F5F9>Izinkan Pemain Lain Inspect Profil</#F1F5F9>"), settings.allowInspect(), "true", "false"),
                DialogInput.bool("tpa", TextUtil.mm("<#F1F5F9>Izinkan Pintasan TPA dari Profil</#F1F5F9>"), settings.allowTpaShortcut(), "true", "false")
        );

        ActionButton save = ActionButton.builder(TextUtil.mm("<#4ADE80><bold>Simpan</bold></#4ADE80>"))
                .width(136)
                .action(DialogAction.customClick((view, audience) -> {
                    if (!(audience instanceof Player player)) {
                        return;
                    }
                    boolean coords = Boolean.TRUE.equals(view.getBoolean("coords"));
                    boolean sound = Boolean.TRUE.equals(view.getBoolean("sound"));
                    boolean inspect = Boolean.TRUE.equals(view.getBoolean("inspect"));
                    boolean tpa = Boolean.TRUE.equals(view.getBoolean("tpa"));
                    Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        if (player.isOnline()) {
                            router.applySettings(player, coords, sound, inspect, tpa);
                        }
                    }, 1L);
                }, SINGLE_USE))
                .build();
        ActionButton cancel = ActionButton.builder(TextUtil.mm("<#94A3B8>Batal</#94A3B8>"))
                .width(136)
                .build();

        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(title)
                        .canCloseWithEscape(true)
                        .afterAction(DialogBase.DialogAfterAction.CLOSE)
                        .body(List.of(DialogBody.plainMessage(body, 360)))
                        .inputs(inputs)
                        .build())
                .type(DialogType.confirmation(save, cancel)));
        viewer.showDialog(dialog);
    }

    public void showTpaConfirm(Player viewer, String targetName) {
        if (useCanvas()) { canvasRenderer.showTpaConfirm(viewer, targetName); return; }
        Component title = TextUtil.mm("<#F1F5F9><bold>KONFIRMASI TPA</bold></#F1F5F9>");
        Component body = TextUtil.mm(
                "<#F1F5F9>Kirim permintaan teleport ke <#60A5FA><bold><target></bold></#60A5FA>?</#F1F5F9>\n"
                        + "<#94A3B8>Pemain tersebut harus menyetujui permintaanmu terlebih dahulu.</#94A3B8>",
                Placeholder.unparsed("target", targetName));

        ActionButton yes = ActionButton.builder(TextUtil.mm("<#4ADE80><bold>Ya, Kirim</bold></#4ADE80>"))
                .width(130)
                .action(callback(p -> router.submitTpa(p, targetName)))
                .build();
        ActionButton no = ActionButton.builder(TextUtil.mm("<#94A3B8>Batal</#94A3B8>"))
                .width(130)
                .build();

        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(title)
                        .canCloseWithEscape(true)
                        .afterAction(DialogBase.DialogAfterAction.CLOSE)
                        .body(List.of(DialogBody.plainMessage(body, 300)))
                        .build())
                .type(DialogType.confirmation(yes, no)));
        viewer.showDialog(dialog);
    }

    public void showGuideMenu(Player viewer, List<GuideTopicConfig> topics) {
        if (useCanvas()) { canvasRenderer.showGuideMenu(viewer, topics, 0); return; }
        Component title = TextUtil.mm(config.string("guide.title", "<#F1F5F9><bold>PANDUAN SERVER</bold></#F1F5F9>"));
        Component sub = TextUtil.mm(
                dividerLine("PILIH TOPIK") + "\n"
                        + config.string("guide.subtitle",
                        "<#94A3B8>Pilih topik panduan untuk membaca penjelasan singkat cara bermain.</#94A3B8>"));

        int width = clampBtnWidth(config.integer("guide.button_width", 146));
        int cols = clampCols(config.integer("guide.columns", 3));
        List<ActionButton> actions = new ArrayList<>();
        for (int i = 0; i < topics.size(); i++) {
            final int idx = i;
            GuideTopicConfig topic = topics.get(i);
            String icon = buttonSpriteFor(topic.id());
            if (icon.isEmpty()) {
                icon = sprite('\uE80E');
            }
            ActionButton.Builder b = ActionButton.builder(TextUtil.mm(icon + topic.label()))
                    .width(width)
                    .action(callback(p -> router.openGuideTopic(p, idx)));
            if (!topic.tooltip().isBlank()) {
                b.tooltip(Component.text(topic.tooltip()));
            }
            actions.add(b.build());
        }
        ActionButton exit = closeButton(config.string("guide.exit_label", "<#94A3B8>Tutup</#94A3B8>"), EXIT_WIDTH);
        openMultiOrNotice(viewer, title, List.of(DialogBody.plainMessage(sub, BODY_WIDTH)), actions, cols, exit);
    }

    public void showGuideTopic(Player viewer, GuideTopicConfig topic) {
        if (useCanvas()) { canvasRenderer.showGuideTopic(viewer, topic); return; }
        Component title = TextUtil.mm(topic.title());
        String safePlayer = TextUtil.escapeTags(viewer.getName());
        StringBuilder sb = new StringBuilder(dividerLine("RINGKASAN"));
        for (String line : topic.lines()) {
            sb.append('\n').append(line
                    .replace("{player}", safePlayer)
                    .replace("{server_name}", config.serverName()));
        }
        List<DialogBody> bodies = List.of(DialogBody.plainMessage(TextUtil.mm(sb.toString()), BODY_WIDTH));

        List<ActionButton> actions = new ArrayList<>();
        ActionButton opt = buildSimpleActionButton(topic.actionLabel(), topic.actionType(), topic.actionCommand(), 176);
        if (opt != null) {
            actions.add(opt);
        }
        ActionButton back = ActionButton.builder(TextUtil.mm("<#94A3B8>Kembali ke Panduan</#94A3B8>"))
                .width(176)
                .action(callback(router::openGuide))
                .build();
        openMultiOrNotice(viewer, title, bodies, actions, Math.max(1, actions.size()), back);
    }

    public void showTeleportHub(Player viewer) {
        if (useCanvas()) { canvasRenderer.showTeleportHub(viewer, 0); return; }
        Component title = TextUtil.mm(config.string("teleport.title", "<#F1F5F9><bold>HUB TELEPORT & TPA</bold></#F1F5F9>"));
        Component body = TextUtil.mm(
                dividerLine("NAVIGASI CEPAT") + "\n"
                        + config.string("teleport.subtitle",
                        "<#94A3B8>Pilih tujuan teleport atau kelola permintaan TPA pemain.</#94A3B8>")
                        + "\n<#F59E0B>Tip:</#F59E0B> <#94A3B8>Ketik <#F1F5F9>/ctpa \\<nama></#F1F5F9> untuk langsung kirim TPA.</#94A3B8>");

        int width = clampBtnWidth(config.integer("teleport.button_width", 146));
        int cols = clampCols(config.integer("teleport.columns", 3));
        List<ActionButton> actions = new ArrayList<>();

        actions.add(ActionButton.builder(TextUtil.mm(sprite('\uE80A') + "<#60A5FA><bold>Minta TPA Pemain</bold></#60A5FA>"))
                .tooltip(Component.text("Pilih pemain online untuk dikirim permintaan TPA"))
                .width(width)
                .action(callback(p -> router.openTpaPlayerList(p, 0)))
                .build());
        actions.add(ActionButton.builder(TextUtil.mm(sprite('\uE808') + "<#4ADE80>Terima TPA</#4ADE80>"))
                .tooltip(Component.text("Terima permintaan teleport masuk"))
                .width(width)
                .action(callback(p -> router.executePlayerCommand(p, config.string("teleport.accept_command", "tpaccept"))))
                .build());
        actions.add(ActionButton.builder(TextUtil.mm(sprite('\uE809') + "<#F87171>Tolak TPA</#F87171>"))
                .tooltip(Component.text("Tolak permintaan teleport masuk"))
                .width(width)
                .action(callback(p -> router.executePlayerCommand(p, config.string("teleport.deny_command", "tpdeny"))))
                .build());

        for (MenuButtonConfig btn : config.teleportShortcuts()) {
            actions.add(buildMenuButton(btn, width, null));
        }

        ActionButton exit = closeButton(config.string("teleport.exit_label", "<#94A3B8>Tutup</#94A3B8>"), EXIT_WIDTH);
        openMultiOrNotice(viewer, title, List.of(DialogBody.plainMessage(body, BODY_WIDTH)), actions, cols, exit);
    }

    public void showTpaPlayerList(Player viewer, List<String> names, int page, int totalPages, int totalOnline) {
        if (useCanvas()) { canvasRenderer.showTpaPlayerList(viewer, names, page, totalPages, totalOnline); return; }
        Component title = TextUtil.mm("<#F1F5F9><bold>PILIH PEMAIN TPA</bold></#F1F5F9>");
        String info = dividerLine("PEMAIN ONLINE (" + totalOnline + ")") + "\n"
                + (names.isEmpty()
                ? "<#94A3B8>Tidak ada pemain online lain yang bisa dikirimi TPA saat ini.</#94A3B8>"
                : "<#94A3B8>Halaman <#60A5FA>" + (page + 1) + "/" + totalPages
                + "</#60A5FA> — klik nama pemain untuk membuka konfirmasi TPA.</#94A3B8>");

        int width = 146;
        List<ActionButton> actions = new ArrayList<>();
        for (String name : names) {
            actions.add(ActionButton.builder(TextUtil.mm(
                            sprite('\uE80A') + "<#F1F5F9><p></#F1F5F9>",
                            Placeholder.unparsed("p", name)))
                    .tooltip(Component.text("Kirim permintaan TPA ke " + name))
                    .width(width)
                    .action(callback(p -> router.openTpaDirect(p, name)))
                    .build());
        }
        if (page > 0) {
            actions.add(ActionButton.builder(TextUtil.mm("<#94A3B8>« Sebelumnya</#94A3B8>"))
                    .width(width)
                    .action(callback(p -> router.openTpaPlayerList(p, page - 1)))
                    .build());
        }
        if (page + 1 < totalPages) {
            actions.add(ActionButton.builder(TextUtil.mm("<#60A5FA>Berikutnya »</#60A5FA>"))
                    .width(width)
                    .action(callback(p -> router.openTpaPlayerList(p, page + 1)))
                    .build());
        }
        ActionButton back = ActionButton.builder(TextUtil.mm("<#94A3B8>Kembali</#94A3B8>"))
                .width(EXIT_WIDTH)
                .action(callback(router::openTeleportHub))
                .build();
        openMultiOrNotice(viewer, title, List.of(DialogBody.plainMessage(TextUtil.mm(info), BODY_WIDTH)), actions, 3, back);
    }

    public void showReportDialog(Player viewer, List<String> categories, int defaultIdx, String prefillTarget) {
        List<String> safeCats = (categories == null || categories.isEmpty())
                ? List.of("Pemain / Cheat", "Bug / Error")
                : categories;
        int defIdx = Math.max(0, Math.min(defaultIdx, safeCats.size() - 1));
        int maxLen = config.reportMaxDetailLength();

        List<SingleOptionDialogInput.OptionEntry> entries = new ArrayList<>(safeCats.size());
        for (int i = 0; i < safeCats.size(); i++) {
            entries.add(SingleOptionDialogInput.OptionEntry.create(
                    String.valueOf(i),
                    Component.text(safeCats.get(i)),
                    i == defIdx));
        }

        List<DialogInput> inputs = List.of(
                DialogInput.singleOption("category", 280, entries, Component.text("Kategori Laporan"), true),
                DialogInput.text("target", 280, Component.text("Target / Lokasi (opsional)"), true,
                        prefillTarget == null ? "" : prefillTarget, 48, null),
                DialogInput.text("detail", 280, Component.text("Kronologi / Detail"), true,
                        "", maxLen, TextDialogInput.MultilineOptions.create(4, 72))
        );

        Component title = TextUtil.mm(config.string("report.title", "<#F1F5F9><bold>LAPORAN & BUG</bold></#F1F5F9>"));
        Component body = TextUtil.mm(
                dividerLine("FORMULIR LAPORAN") + "\n"
                        + "<#94A3B8>Isi laporan dengan jelas dan jujur. Laporan palsu dapat dikenai sanksi.</#94A3B8>");

        final int fallbackIdx = defIdx;
        ActionButton send = ActionButton.builder(TextUtil.mm("<#4ADE80><bold>Kirim Laporan</bold></#4ADE80>"))
                .width(140)
                .action(DialogAction.customClick((view, audience) -> {
                    if (!(audience instanceof Player player)) {
                        return;
                    }
                    int catIdx = fallbackIdx;
                    String rawCat = view.getText("category");
                    if (rawCat != null) {
                        try {
                            catIdx = Integer.parseInt(rawCat.trim());
                        } catch (NumberFormatException ignored) {
                        }
                    }
                    final int finalCat = catIdx;
                    final String target = view.getText("target");
                    final String detail = view.getText("detail");
                    Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        if (player.isOnline()) {
                            router.submitReport(player, finalCat, target == null ? "" : target, detail == null ? "" : detail);
                        }
                    }, 1L);
                }, SINGLE_USE))
                .build();
        ActionButton cancel = ActionButton.builder(TextUtil.mm("<#94A3B8>Batal</#94A3B8>"))
                .width(140)
                .build();

        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(title)
                        .canCloseWithEscape(true)
                        .afterAction(DialogBase.DialogAfterAction.CLOSE)
                        .body(List.of(DialogBody.plainMessage(body, 360)))
                        .inputs(inputs)
                        .build())
                .type(DialogType.confirmation(send, cancel)));
        viewer.showDialog(dialog);
    }

    public void showTop(Player viewer, LeaderboardSnapshot snap, List<LeaderboardConfig> boards, int activeIndex) {
        if (useCanvas()) { canvasRenderer.showTop(viewer, snap, boards, activeIndex); return; }
        Component title = TextUtil.mm(config.string("top.title", "<#F1F5F9><bold>PAPAN PERINGKAT</bold></#F1F5F9>"));
        List<DialogBody> bodies = new ArrayList<>();
        bodies.add(DialogBody.plainMessage(TextUtil.mm(dividerLine(TextUtil.plain(snap.board().title()).toUpperCase(java.util.Locale.ROOT))), BODY_WIDTH));

        Component listComp = Component.empty();
        for (int i = 0; i < snap.rows().size(); i++) {
            LeaderboardSnapshot.Row row = snap.rows().get(i);
            String rankColor = switch (row.rank()) {
                case 1 -> "<#F59E0B><bold>";
                case 2 -> "<#F1F5F9><bold>";
                case 3 -> "<#FB923C><bold>";
                default -> "<#94A3B8>";
            };
            String rankClose = row.rank() <= 3 ? "</bold></#F59E0B>" : "</#94A3B8>";
            if (row.rank() == 2) {
                rankClose = "</bold></#F1F5F9>";
            } else if (row.rank() == 3) {
                rankClose = "</bold></#FB923C>";
            }
            Component line = TextUtil.mm(
                    rankColor + "#" + row.rank() + rankClose + "  <#F1F5F9><name></#F1F5F9>  <#64748B>—</#64748B>  <#4ADE80><val></#4ADE80>",
                    Placeholder.component("name", TextUtil.fromExternal(row.name())),
                    Placeholder.component("val", TextUtil.fromExternal(row.value()))
            );
            listComp = (i == 0) ? line : listComp.appendNewline().append(line);
        }
        String selfRankDisplay = snap.selfRank().equals("-") || snap.selfRank().isBlank() || snap.selfRank().startsWith("#")
                ? snap.selfRank() : "#" + snap.selfRank();
        listComp = listComp.appendNewline().append(TextUtil.mm(
                "<#2A3A52>────────────────────────</#2A3A52>\n"
                        + "<#94A3B8>Posisi Kamu:</#94A3B8> <#60A5FA><bold><sr></bold></#60A5FA>  <#64748B>·</#64748B>  <#F1F5F9><sv></#F1F5F9>",
                Placeholder.component("sr", TextUtil.fromExternal(selfRankDisplay)),
                Placeholder.component("sv", TextUtil.fromExternal(snap.selfValue()))
        ));
        if (!snap.hasAnyData()) {
            String hint = config.string("top.empty_hint",
                    "<#94A3B8>Belum ada data peringkat (pasang ajLeaderboards atau atur placeholder di config.yml).</#94A3B8>");
            if (!hint.isBlank()) {
                listComp = listComp.appendNewline().append(TextUtil.mm(hint));
            }
        }
        bodies.add(DialogBody.plainMessage(listComp, BODY_WIDTH));

        int cols = Math.min(4, Math.max(1, boards.size()));
        int width = cols >= 4 ? 108 : (cols == 3 ? 146 : 168);
        List<ActionButton> actions = new ArrayList<>();
        for (int i = 0; i < boards.size(); i++) {
            final int idx = i;
            LeaderboardConfig b = boards.get(i);
            String prefix = (i == activeIndex) ? "<#60A5FA>▸ </#60A5FA>" : "";
            ActionButton.Builder ab = ActionButton.builder(TextUtil.mm(prefix + b.label()))
                    .width(width)
                    .action(callback(p -> router.openTop(p, idx)));
            if (!b.tooltip().isBlank()) {
                ab.tooltip(Component.text(b.tooltip()));
            }
            actions.add(ab.build());
        }
        ActionButton exit = closeButton(config.string("top.exit_label", "<#94A3B8>Tutup</#94A3B8>"), EXIT_WIDTH);
        openMultiOrNotice(viewer, title, bodies, actions, cols, exit);
    }

    public void showRanks(Player viewer, String currentRank, List<RankTierConfig> tiers) {
        if (useCanvas()) { canvasRenderer.showRanks(viewer, currentRank, tiers, 0); return; }
        Component title = TextUtil.mm(config.string("rank.title", "<#F1F5F9><bold>DAFTAR RANK & KEUNTUNGAN</bold></#F1F5F9>"));
        Component header = TextUtil.mm(
                "<#94A3B8>Rank Aktif Kamu:</#94A3B8> <rank>\n"
                        + dividerLine("PILIH TINGKAT RANK") + "\n"
                        + config.string("rank.subtitle",
                        "<#94A3B8>Klik salah satu rank di bawah untuk melihat keuntungan lengkapnya.</#94A3B8>"),
                Placeholder.component("rank", TextUtil.fromExternal(currentRank))
        );
        List<DialogBody> bodies = new ArrayList<>();
        bodies.add(DialogBody.plainMessage(header, BODY_WIDTH));

        if (!tiers.isEmpty()) {
            StringBuilder ov = new StringBuilder();
            for (RankTierConfig tier : tiers) {
                if (ov.length() > 0) {
                    ov.append('\n');
                }
                ov.append("<#60A5FA>•</#60A5FA> ").append(tier.badge());
                if (!tier.price().isBlank()) {
                    ov.append(" <#94A3B8>(</#94A3B8><#4ADE80>").append(tier.price()).append("</#4ADE80><#94A3B8>)</#94A3B8>");
                }
                if (!tier.summary().isBlank()) {
                    ov.append(" <#64748B>—</#64748B> <#94A3B8>").append(tier.summary()).append("</#94A3B8>");
                }
            }
            bodies.add(DialogBody.plainMessage(TextUtil.mm(ov.toString()), BODY_WIDTH));
        }

        int cols = clampCols(config.integer("rank.columns", Math.min(4, Math.max(1, tiers.size()))));
        int width = clampBtnWidth(config.integer("rank.button_width", cols >= 4 ? 108 : 146));
        List<ActionButton> actions = new ArrayList<>();
        for (int i = 0; i < tiers.size(); i++) {
            final int idx = i;
            RankTierConfig tier = tiers.get(i);
            ActionButton.Builder ab = ActionButton.builder(TextUtil.mm(sprite('\uE803') + tier.name()))
                    .tooltip(Component.text("Lihat keuntungan rank " + TextUtil.plain(tier.name())))
                    .width(width)
                    .action(callback(p -> router.openRankDetail(p, idx)));
            actions.add(ab.build());
        }
        String store = config.storeUrl();
        if (config.bool("rank.show_store_button", false) && InputValidator.isSafeHttpUrl(store)) {
            actions.add(ActionButton.builder(TextUtil.mm(sprite('\uE802') + "<#4ADE80><bold>Buka Toko</bold></#4ADE80>"))
                    .tooltip(Component.text("Buka toko resmi " + config.serverName()))
                    .width(width)
                    .action(DialogAction.staticAction(ClickEvent.openUrl(store)))
                    .build());
        }
        ActionButton exit = closeButton(config.string("rank.exit_label", "<#94A3B8>Tutup</#94A3B8>"), EXIT_WIDTH);
        openMultiOrNotice(viewer, title, bodies, actions, cols, exit);
    }

    public void showRankDetail(Player viewer, String currentRank, RankTierConfig tier) {
        if (useCanvas()) { canvasRenderer.showRankDetail(viewer, currentRank, tier); return; }
        Component title = TextUtil.mm("<#F1F5F9><bold>RANK " + TextUtil.escapeTags(TextUtil.plain(tier.name()).toUpperCase(java.util.Locale.ROOT)) + "</bold></#F1F5F9>");
        String pricePart = tier.price().isBlank() ? "" : "  <#64748B>·</#64748B>  <#94A3B8>Harga:</#94A3B8> <#4ADE80>" + tier.price() + "</#4ADE80>";
        Component header = TextUtil.mm(
                tier.badge() + pricePart + "\n<#94A3B8>Rank Aktif Kamu:</#94A3B8> <rank>\n" + dividerLine("KEUNTUNGAN"),
                Placeholder.component("rank", TextUtil.fromExternal(currentRank))
        );
        StringBuilder perks = new StringBuilder();
        for (String perk : tier.perks()) {
            if (perks.length() > 0) {
                perks.append('\n');
            }
            perks.append("<#4ADE80>✓</#4ADE80> ").append(perk);
        }
        List<DialogBody> bodies = List.of(
                DialogBody.plainMessage(header, BODY_WIDTH),
                DialogBody.plainMessage(TextUtil.mm(perks.toString()), BODY_WIDTH)
        );

        List<ActionButton> actions = new ArrayList<>();
        ActionButton opt = buildSimpleActionButton(tier.actionLabel(), tier.actionType(), tier.actionValue(), 176);
        if (opt != null) {
            actions.add(opt);
            if (!tier.actionValue().equalsIgnoreCase("store")) {
                actions.add(ActionButton.builder(TextUtil.mm("<#60A5FA>Beli Coins (/store)</#60A5FA>"))
                        .tooltip(Component.text("Buka info store server untuk beli Coins"))
                        .width(176)
                        .action(callback(p -> router.executePlayerCommand(p, "store")))
                        .build());
            }
        }
        ActionButton back = ActionButton.builder(TextUtil.mm("<#94A3B8>Kembali ke Daftar Rank</#94A3B8>"))
                .width(176)
                .action(callback(router::openRanks))
                .build();
        openMultiOrNotice(viewer, title, bodies, actions, Math.max(1, Math.min(2, actions.size())), back);
    }

    private ActionButton buildSimpleActionButton(String label, String actionType, String actionValue, int width) {
        if (label == null || label.isBlank() || actionType == null || actionValue == null || actionValue.isBlank()) {
            return null;
        }
        String type = actionType.trim().toLowerCase(java.util.Locale.ROOT);
        if (type.equals("none")) {
            return null;
        }
        if (type.equals("open_url")) {
            String url = router.resolveConfiguredUrl(actionValue);
            if (!InputValidator.isSafeHttpUrl(url)) {
                return null;
            }
            return ActionButton.builder(TextUtil.mm(label))
                    .width(width)
                    .action(DialogAction.staticAction(ClickEvent.openUrl(url)))
                    .build();
        }
        return ActionButton.builder(TextUtil.mm(label))
                .width(width)
                .action(callback(p -> router.executeSimpleAction(p, type, actionValue)))
                .build();
    }

    private interface TextSubmitHandler {
        void onSubmit(Player player, String value);
    }

    private void showTextInputDialog(
            Player viewer,
            Component title,
            Component description,
            String key,
            Component inputLabel,
            String initial,
            int maxLength,
            Component confirmLabel,
            TextSubmitHandler handler
    ) {
        DialogInput input = DialogInput.text(key, 260, inputLabel, true, initial, maxLength, null);
        ActionButton confirm = ActionButton.builder(confirmLabel)
                .width(130)
                .action(DialogAction.customClick((view, audience) -> {
                    if (!(audience instanceof Player player)) {
                        return;
                    }
                    String text = view.getText(key);
                    Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        if (player.isOnline()) {
                            handler.onSubmit(player, text == null ? "" : text);
                        }
                    }, 1L);
                }, SINGLE_USE))
                .build();
        ActionButton cancel = ActionButton.builder(TextUtil.mm("<#94A3B8>Batal</#94A3B8>"))
                .width(130)
                .build();

        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(title)
                        .canCloseWithEscape(true)
                        .afterAction(DialogBase.DialogAfterAction.CLOSE)
                        .body(List.of(DialogBody.plainMessage(description, 300)))
                        .inputs(List.of(input))
                        .build())
                .type(DialogType.confirmation(confirm, cancel)));
        viewer.showDialog(dialog);
    }

    private ActionButton buildMenuButton(MenuButtonConfig btn, int width, ProfileSnapshot snap) {
        String targetName = snap == null ? "" : snap.name();
        String tooltipRaw = btn.tooltip().replace("{target}", targetName);
        ActionButton.Builder builder = ActionButton.builder(TextUtil.mm(buttonSpriteFor(btn.id()) + btn.label())).width(width);
        if (!tooltipRaw.isBlank()) {
            builder.tooltip(Component.text(tooltipRaw));
        }

        if (btn.actionType().equalsIgnoreCase("open_url")) {
            String url = router.resolveConfiguredUrl(btn.command());
            if (InputValidator.isSafeHttpUrl(url)) {
                builder.action(DialogAction.staticAction(ClickEvent.openUrl(url)));
                return builder.build();
            }
        }
        builder.action(callback(p -> router.handleButton(p, btn, snap)));
        return builder.build();
    }

    private DialogAction callback(Consumer<Player> handler) {
        return DialogAction.customClick((view, audience) -> {
            if (!(audience instanceof Player player)) {
                return;
            }
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline()) {
                    handler.accept(player);
                }
            }, 2L);
        }, SINGLE_USE);
    }

    private ActionButton closeButton(String labelMm, int width) {
        return ActionButton.builder(TextUtil.mm(labelMm)).width(width).build();
    }

    private void openMultiOrNotice(
            Player viewer,
            Component title,
            List<DialogBody> bodies,
            List<ActionButton> actions,
            int columns,
            ActionButton exit
    ) {
        openMultiOrNotice(viewer, title, bodies, actions, columns, exit, "");
    }

    private void openMultiOrNotice(
            Player viewer,
            Component title,
            List<DialogBody> bodies,
            List<ActionButton> actions,
            int columns,
            ActionButton exit,
            String activeTab
    ) {
        DialogType type = actions.isEmpty()
                ? DialogType.notice(exit)
                : DialogType.multiAction(actions).columns(columns).exitAction(exit).build();
        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(title)
                        .canCloseWithEscape(true)
                        .afterAction(DialogBase.DialogAfterAction.CLOSE)
                        .body(withNav(activeTab, bodies))
                        .build())
                .type(type));
        viewer.showDialog(dialog);
    }

    private Component joinLines(List<String> lines) {
        StringBuilder sb = new StringBuilder();
        for (String line : lines) {
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(line);
        }
        return TextUtil.mm(sb.toString());
    }

    private static int clampBtnWidth(int width) {
        return Math.max(80, Math.min(300, width));
    }

    private static int clampCols(int cols) {
        return Math.max(1, Math.min(4, cols));
    }
}
