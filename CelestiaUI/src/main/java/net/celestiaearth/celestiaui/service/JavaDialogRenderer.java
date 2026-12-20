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
import net.celestiaearth.celestiaui.config.EarthRtpDestination;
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
            return "<#9A9184><bold>" + label + "</bold></#9A9184>\n"
                    + "<font:celestiaearth:ui><white>\uE80F</white></font>";
        }
        return "<#2E2923>──────────</#2E2923>  <#9A9184><bold>" + label + "</bold></#9A9184>  <#2E2923>──────────</#2E2923>";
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
                ? config.string("profile.status_online", "<#82B088>● Online</#82B088>")
                : config.string("profile.status_offline", "<#9A9184>○ Offline</#9A9184>"));
        Component rankComp = TextUtil.fromExternal(snap.rank());
        Component tagComp = snap.tag().isBlank()
                ? Component.empty()
                : Component.text(" ").append(TextUtil.fromExternal(snap.tag()));
        Component badgeComp = snap.levelBadge().isBlank()
                ? Component.empty()
                : Component.text(" ").append(TextUtil.fromExternal(snap.levelBadge()));

        Component headerText = TextUtil.mm(
                "<rank> <#F3EFE8><bold><name></bold></#F3EFE8><tag><badge>\n"
                        + "<status>  <#635C52>|</#635C52>  <#9A9184>Waktu Main:</#9A9184> <#F3EFE8><playtime></#F3EFE8>",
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
                        + sprite('\uE802') + "<#9A9184>Saldo:</#9A9184> <#82B088><money></#82B088>  <#635C52>·</#635C52>  "
                        + sprite('\uE803') + "<#9A9184>Koin:</#9A9184> <#89A8C2><coins></#89A8C2>  <#635C52>·</#635C52>  "
                        + sprite('\uE804') + "<#9A9184>Tim:</#9A9184> <#F3EFE8><team></#F3EFE8>  <#635C52>·</#635C52>  "
                        + sprite('\uE805') + "<#9A9184>Klaim:</#9A9184> <#F3EFE8><claim></#F3EFE8>",
                Placeholder.component("money", TextUtil.fromExternal(snap.money())),
                Placeholder.component("coins", TextUtil.fromExternal(snap.coins())),
                Placeholder.component("team", TextUtil.fromExternal(snap.team())),
                Placeholder.component("claim", TextUtil.fromExternal(snap.claimBlocks()))
        );
        bodies.add(DialogBody.plainMessage(econGroup, BODY_WIDTH));

        Component progGroup = TextUtil.mm(
                dividerLine("PROGRES") + "\n"
                        + sprite('\uE806') + "<#9A9184>Daya Keahlian:</#9A9184> <#89A8C2><power></#89A8C2>  <#635C52>·</#635C52>  "
                        + sprite('\uE807') + "<#9A9184>Pekerjaan:</#9A9184> <#F3EFE8><jobs></#F3EFE8>  <#635C52>·</#635C52>  "
                        + sprite('\uE808') + "<#9A9184>Vote:</#9A9184> <#82B088><votes></#82B088>  <#635C52>·</#635C52>  "
                        + sprite('\uE809') + "<#9A9184>K/D:</#9A9184> <#F3EFE8><kills></#F3EFE8><#9A9184>/</#9A9184><#F3EFE8><deaths></#F3EFE8>",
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

        Component title = TextUtil.mm(config.string("profile.title", "<#F3EFE8><bold>PASPOR PEMAIN</bold></#F3EFE8>"));
        ActionButton exit = closeButton(config.string("profile.exit_label", "<#9A9184>Tutup</#9A9184>"), EXIT_WIDTH);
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

        Component title = TextUtil.mm(config.string("welcome.title", "<#F3EFE8><bold>SELAMAT DATANG</bold></#F3EFE8>"));
        ActionButton exit = closeButton(config.string("welcome.exit_label", "<#82B088><bold>Mulai Main</bold></#82B088>"), 200);
        openMultiOrNotice(viewer, title, bodies, actions, cols, exit);
    }

    public void showQuickHub(Player viewer) {
        if (useCanvas()) { canvasRenderer.showQuickHub(viewer, 0); return; }
        List<DialogBody> bodies = new ArrayList<>();
        Component sub = TextUtil.mm(config.string("quick_hub.subtitle",
                "<#9A9184>Pilih pintasan menuju fitur utama CelestiaEarth.</#9A9184>"));
        bodies.add(DialogBody.plainMessage(sub, BODY_WIDTH));

        int width = clampBtnWidth(config.integer("quick_hub.button_width", 108));
        int cols = clampCols(config.integer("quick_hub.columns", 4));
        List<ActionButton> actions = new ArrayList<>();
        for (MenuButtonConfig btn : config.quickHubButtons()) {
            actions.add(buildMenuButton(btn, width, null));
        }

        Component title = TextUtil.mm(config.string("quick_hub.title", "<#F3EFE8><bold>MENU CEPAT</bold></#F3EFE8>"));
        ActionButton exit = closeButton(config.string("quick_hub.exit_label", "<#9A9184>Tutup</#9A9184>"), EXIT_WIDTH);
        openMultiOrNotice(viewer, title, bodies, actions, cols, exit, "menu");
    }

    public void showRules(Player viewer) {
        if (useCanvas()) { canvasRenderer.showRules(viewer); return; }
        Component body = joinLines(config.stringList("rules.lines"));
        Component title = TextUtil.mm(config.string("rules.title", "<#F3EFE8><bold>ATURAN SERVER</bold></#F3EFE8>"));

        ActionButton agree = ActionButton.builder(
                        TextUtil.mm(config.string("rules.agree_label", "<#82B088><bold>Saya Setuju</bold></#82B088>")))
                .tooltip(Component.text("Konfirmasi bahwa kamu menyetujui aturan server"))
                .width(156)
                .action(callback(p -> router.handleAgreeRules(p)))
                .build();
        ActionButton exit = closeButton(config.string("rules.exit_label", "<#9A9184>Tutup</#9A9184>"), 156);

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
        Component title = TextUtil.mm(config.string("vote.title", "<#F3EFE8><bold>VOTE SERVER</bold></#F3EFE8>"));

        List<ActionButton> actions = new ArrayList<>();
        for (VoteLinkConfig link : config.voteLinks()) {
            if (!InputValidator.isSafeHttpUrl(link.url())) {
                continue;
            }
            ActionButton.Builder b = ActionButton.builder(TextUtil.mm("<#F3EFE8>" + link.label() + "</#F3EFE8>"))
                    .width(156)
                    .action(DialogAction.staticAction(ClickEvent.openUrl(link.url())));
            if (!link.tooltip().isBlank()) {
                b.tooltip(Component.text(link.tooltip()));
            }
            actions.add(b.build());
        }
        ActionButton exit = closeButton(config.string("vote.exit_label", "<#9A9184>Tutup</#9A9184>"), EXIT_WIDTH);
        openMultiOrNotice(viewer, title, List.of(DialogBody.plainMessage(body, BODY_WIDTH)), actions, 2, exit);
    }

    public void showChangelog(Player viewer) {
        if (useCanvas()) { canvasRenderer.showChangelog(viewer); return; }
        Component body = joinLines(config.stringList("changelog.lines"));
        Component title = TextUtil.mm(config.string("changelog.title", "<#F3EFE8><bold>CATATAN PEMBARUAN</bold></#F3EFE8>"));

        List<ActionButton> actions = new ArrayList<>();
        String discord = config.discordUrl();
        if (InputValidator.isSafeHttpUrl(discord)) {
            actions.add(ActionButton.builder(TextUtil.mm(config.string("changelog.discord_label", "<#89A8C2>Discord</#89A8C2>")))
                    .tooltip(Component.text("Buka Discord CelestiaEarth"))
                    .width(156)
                    .action(DialogAction.staticAction(ClickEvent.openUrl(discord)))
                    .build());
        }
        String store = config.storeUrl();
        if (InputValidator.isSafeHttpUrl(store)) {
            actions.add(ActionButton.builder(TextUtil.mm(config.string("changelog.store_label", "<#82B088>Toko</#82B088>")))
                    .tooltip(Component.text("Buka Toko Web CelestiaEarth"))
                    .width(156)
                    .action(DialogAction.staticAction(ClickEvent.openUrl(store)))
                    .build());
        }
        ActionButton exit = closeButton(config.string("changelog.exit_label", "<#9A9184>Tutup</#9A9184>"), EXIT_WIDTH);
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
                        + sprite('\uE80A') + "<#9A9184>Koordinat:</#9A9184> <#F3EFE8><bold>X <x> · Y <y> · Z <z></bold></#F3EFE8>  <#635C52>·</#635C52>  "
                        + sprite('\uE80B') + "<#9A9184>Dunia:</#9A9184> <#F3EFE8><world></#F3EFE8>  <#635C52>·</#635C52>  "
                        + "<#9A9184>Arah:</#9A9184> <#89A8C2><facing></#89A8C2>  <#635C52>·</#635C52>  "
                        + sprite('\uE80C') + "<#9A9184>Bioma:</#9A9184> <#82B088><biome></#82B088>",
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
                wpLines.append("\n<#89A8C2>•</#89A8C2> <#F3EFE8>")
                        .append(wp.name())
                        .append("</#F3EFE8> <#9A9184>X ")
                        .append(wp.x()).append(", Y ").append(wp.y()).append(", Z ").append(wp.z())
                        .append(dist).append("</#9A9184>");
            }
            bodies.add(DialogBody.plainMessage(TextUtil.mm(wpLines.toString()), BODY_WIDTH));
        }

        int width = clampBtnWidth(config.integer("map.button_width", 146));
        int cols = clampCols(config.integer("map.columns", 3));
        List<ActionButton> actions = new ArrayList<>();

        if (InputValidator.isSafeHttpUrl(mapUrl)) {
            actions.add(ActionButton.builder(TextUtil.mm(sprite('\uE80B') + "<#82B088><bold>Buka Peta Web</bold></#82B088>"))
                    .tooltip(Component.text("Buka Squaremap di browser (" + mapUrl + ")"))
                    .width(width)
                    .action(DialogAction.staticAction(ClickEvent.openUrl(mapUrl)))
                    .build());
        }

        String shareMsg = router.formatShareCoords(viewer);
        actions.add(ActionButton.builder(TextUtil.mm(sprite('\uE80A') + "<#89A8C2>Bagikan Koordinat</#89A8C2>"))
                .tooltip(Component.text("Siapkan pesan koordinatmu di chat (opsional)"))
                .width(width)
                .action(DialogAction.staticAction(ClickEvent.suggestCommand(shareMsg)))
                .build());

        for (WaypointConfig wp : config.serverWaypoints()) {
            String labelText = buttonSpriteFor(wp.id()) + wp.label();
            if (wp.showDistance() && !wp.world().isBlank() && wp.world().equalsIgnoreCase(worldName)) {
                int dist = DirectionUtil.horizontalDistance(loc, wp.x(), wp.z());
                labelText = labelText + " <#9A9184>(" + dist + "m)</#9A9184>";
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
            actions.add(ActionButton.builder(TextUtil.mm(sprite('\uE80D') + "<#F3EFE8>Simpan Lokasi Ini</#F3EFE8>"))
                    .tooltip(Component.text("Simpan koordinat sekarang sebagai catatan pribadi (tanpa teleport)"))
                    .width(width)
                    .action(callback(router::openAddWaypoint))
                    .build());
            if (!personalWaypoints.isEmpty()) {
                actions.add(ActionButton.builder(TextUtil.mm("<#9A9184>Hapus Titik Pribadi</#9A9184>"))
                        .tooltip(Component.text("Kelola atau hapus titik lokasi pribadi yang tersimpan"))
                        .width(width)
                        .action(callback(router::openManageWaypoints))
                        .build());
            }
        }

        Component title = TextUtil.mm(config.string("map.title", "<#F3EFE8><bold>PETA DUNIA & LOKASI</bold></#F3EFE8>"));
        ActionButton exit = closeButton(config.string("map.exit_label", "<#9A9184>Tutup</#9A9184>"), EXIT_WIDTH);
        openMultiOrNotice(viewer, title, bodies, actions, cols, exit, "map");
    }

    public void showManageWaypoints(Player viewer, List<PersonalWaypoint> waypoints) {
        if (useCanvas()) { canvasRenderer.showManageWaypoints(viewer, waypoints); return; }
        List<DialogBody> bodies = List.of(DialogBody.plainMessage(
                TextUtil.mm("<#9A9184>Pilih titik lokasi pribadi yang ingin dihapus. (Hanya catatan, tanpa teleport.)</#9A9184>"),
                BODY_WIDTH));
        List<ActionButton> actions = new ArrayList<>();
        for (int i = 0; i < waypoints.size(); i++) {
            final int index = i;
            PersonalWaypoint wp = waypoints.get(i);
            actions.add(ActionButton.builder(TextUtil.mm("<#C98270>Hapus: </#C98270><#F3EFE8>" + wp.name() + "</#F3EFE8>"))
                    .tooltip(Component.text("X " + wp.x() + ", Y " + wp.y() + ", Z " + wp.z()))
                    .width(220)
                    .action(callback(p -> router.deleteWaypoint(p, index)))
                    .build());
        }
        ActionButton back = ActionButton.builder(TextUtil.mm("<#9A9184>Kembali</#9A9184>"))
                .width(156)
                .action(callback(router::openMap))
                .build();
        openMultiOrNotice(viewer, TextUtil.mm("<#F3EFE8><bold>KELOLA TITIK PRIBADI</bold></#F3EFE8>"), bodies, actions, 1, back);
    }

    public void showPayDialog(Player viewer, String targetName) {
        showTextInputDialog(
                viewer,
                TextUtil.mm("<#F3EFE8><bold>KIRIM SALDO</bold></#F3EFE8>"),
                TextUtil.mm("<#9A9184>Masukkan nominal saldo yang ingin dikirim ke <#F3EFE8><bold><target></bold></#F3EFE8>.</#9A9184>",
                        Placeholder.unparsed("target", targetName)),
                "amount",
                Component.text("Nominal (angka positif)"),
                "",
                20,
                TextUtil.mm("<#82B088><bold>Kirim</bold></#82B088>"),
                (player, value) -> router.submitPay(player, targetName, value)
        );
    }

    public void showMessageDialog(Player viewer, String targetName) {
        showTextInputDialog(
                viewer,
                TextUtil.mm("<#F3EFE8><bold>KIRIM PESAN</bold></#F3EFE8>"),
                TextUtil.mm("<#9A9184>Tulis pesan pribadi untuk <#F3EFE8><bold><target></bold></#F3EFE8>.</#9A9184>",
                        Placeholder.unparsed("target", targetName)),
                "message",
                Component.text("Isi pesan"),
                "",
                config.messageMaxLength(),
                TextUtil.mm("<#89A8C2><bold>Kirim</bold></#89A8C2>"),
                (player, value) -> router.submitMessage(player, targetName, value)
        );
    }

    public void showAddWaypointDialog(Player viewer) {
        Location loc = viewer.getLocation();
        showTextInputDialog(
                viewer,
                TextUtil.mm("<#F3EFE8><bold>SIMPAN TITIK LOKASI</bold></#F3EFE8>"),
                TextUtil.mm("<#9A9184>Lokasi: <#F3EFE8>X <x>, Y <y>, Z <z></#F3EFE8>. Catatan ini hanya untuk penunjuk jarak (tanpa teleport gratis).</#9A9184>",
                        Placeholder.unparsed("x", String.valueOf(loc.getBlockX())),
                        Placeholder.unparsed("y", String.valueOf(loc.getBlockY())),
                        Placeholder.unparsed("z", String.valueOf(loc.getBlockZ()))),
                "wp_name",
                Component.text("Nama lokasi (contoh: Rumah Utama)"),
                "",
                config.waypointMaxNameLength(),
                TextUtil.mm("<#82B088><bold>Simpan</bold></#82B088>"),
                router::submitAddWaypoint
        );
    }

    public void showSettingsDialog(Player viewer, PlayerDataStore.PlayerSettings settings) {
        Component title = TextUtil.mm(config.string("settings.title", "<#F3EFE8><bold>PENGATURAN PRIBADI</bold></#F3EFE8>"));
        Component body = TextUtil.mm(
                dividerLine("PREFERENSI & PRIVASI") + "\n"
                        + "<#9A9184>Centang fitur yang ingin kamu aktifkan, lalu tekan <#82B088>Simpan</#82B088>.</#9A9184>");

        List<DialogInput> inputs = List.of(
                DialogInput.bool("coords", TextUtil.mm("<#F3EFE8>Bilah Koordinat (/coords)</#F3EFE8>"), settings.coords(), "true", "false"),
                DialogInput.bool("sound", TextUtil.mm("<#F3EFE8>Efek Suara UI (buka menu & aksi)</#F3EFE8>"), settings.sound(), "true", "false"),
                DialogInput.bool("inspect", TextUtil.mm("<#F3EFE8>Izinkan Pemain Lain Inspect Profil</#F3EFE8>"), settings.allowInspect(), "true", "false"),
                DialogInput.bool("tpa", TextUtil.mm("<#F3EFE8>Izinkan Pintasan TPA dari Profil</#F3EFE8>"), settings.allowTpaShortcut(), "true", "false")
        );

        ActionButton save = ActionButton.builder(TextUtil.mm("<#82B088><bold>Simpan</bold></#82B088>"))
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
        ActionButton cancel = ActionButton.builder(TextUtil.mm("<#9A9184>Batal</#9A9184>"))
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
        Component title = TextUtil.mm("<#F3EFE8><bold>KONFIRMASI TPA</bold></#F3EFE8>");
        Component body = TextUtil.mm(
                "<#F3EFE8>Kirim permintaan teleport ke <#89A8C2><bold><target></bold></#89A8C2>?</#F3EFE8>\n"
                        + "<#9A9184>Pemain tersebut harus menyetujui permintaanmu terlebih dahulu.</#9A9184>",
                Placeholder.unparsed("target", targetName));

        ActionButton yes = ActionButton.builder(TextUtil.mm("<#82B088><bold>Ya, Kirim</bold></#82B088>"))
                .width(130)
                .action(callback(p -> router.submitTpa(p, targetName)))
                .build();
        ActionButton no = ActionButton.builder(TextUtil.mm("<#9A9184>Batal</#9A9184>"))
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

    public void showHubConfirm(Player viewer, String targetServer, int combatSecs) {
        if (useCanvas()) { canvasRenderer.showHubConfirm(viewer, targetServer, combatSecs); return; }
        Component title = TextUtil.mm("<#F3EFE8><bold>KEMBALI KE HUB</bold></#F3EFE8>");
        String statusLine = combatSecs > 0
                ? "<#DC5CEB>Status: <bold>COMBAT (" + combatSecs + "s)</bold> — tunggu selesai sebelum pindah!</#DC5CEB>"
                : "<#82B088>Status: <bold>AMAN</bold></#82B088>  <#635C52>•<#9A9184>  Ping: <#89A8C2>" + viewer.getPing() + "ms</#89A8C2>";
        Component body = TextUtil.mm(
                "<#F3EFE8>Pindah ke server <#DDA654><bold><target></bold></#DDA654>?</#F3EFE8>\n" + statusLine,
                Placeholder.unparsed("target", targetServer));

        ActionButton yes = ActionButton.builder(TextUtil.mm("<#82B088><bold>Ya, ke Hub</bold></#82B088>"))
                .width(130)
                .action(callback(router::submitHubTransfer))
                .build();
        ActionButton no = ActionButton.builder(TextUtil.mm("<#9A9184>Batal</#9A9184>"))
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
        Component title = TextUtil.mm(config.string("guide.title", "<#F3EFE8><bold>PANDUAN SERVER</bold></#F3EFE8>"));
        Component sub = TextUtil.mm(
                dividerLine("PILIH TOPIK") + "\n"
                        + config.string("guide.subtitle",
                        "<#9A9184>Pilih topik panduan untuk membaca penjelasan singkat cara bermain.</#9A9184>"));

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
        ActionButton exit = closeButton(config.string("guide.exit_label", "<#9A9184>Tutup</#9A9184>"), EXIT_WIDTH);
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
        ActionButton back = ActionButton.builder(TextUtil.mm("<#9A9184>Kembali ke Panduan</#9A9184>"))
                .width(176)
                .action(callback(router::openGuide))
                .build();
        openMultiOrNotice(viewer, title, bodies, actions, Math.max(1, actions.size()), back);
    }

    public void showTeleportHub(Player viewer) {
        if (useCanvas()) { canvasRenderer.showTeleportHub(viewer, 0); return; }
        Component title = TextUtil.mm(config.string("teleport.title", "<#F3EFE8><bold>HUB TELEPORT & TPA</bold></#F3EFE8>"));
        Component body = TextUtil.mm(
                dividerLine("NAVIGASI CEPAT") + "\n"
                        + config.string("teleport.subtitle",
                        "<#9A9184>Pilih tujuan teleport atau kelola permintaan TPA pemain.</#9A9184>")
                        + "\n<#DDA654>Tip:</#DDA654> <#9A9184>Ketik <#F3EFE8>/ctpa \\<nama></#F3EFE8> untuk langsung kirim TPA.</#9A9184>");

        int width = clampBtnWidth(config.integer("teleport.button_width", 146));
        int cols = clampCols(config.integer("teleport.columns", 3));
        List<ActionButton> actions = new ArrayList<>();

        actions.add(ActionButton.builder(TextUtil.mm(sprite('\uE80A') + "<#89A8C2><bold>Minta TPA Pemain</bold></#89A8C2>"))
                .tooltip(Component.text("Pilih pemain online untuk dikirim permintaan TPA"))
                .width(width)
                .action(callback(p -> router.openTpaPlayerList(p, 0)))
                .build());
        actions.add(ActionButton.builder(TextUtil.mm(sprite('\uE808') + "<#82B088>Terima TPA</#82B088>"))
                .tooltip(Component.text("Terima permintaan teleport masuk"))
                .width(width)
                .action(callback(p -> router.executePlayerCommand(p, config.string("teleport.accept_command", "tpaccept"))))
                .build());
        actions.add(ActionButton.builder(TextUtil.mm(sprite('\uE809') + "<#C98270>Tolak TPA</#C98270>"))
                .tooltip(Component.text("Tolak permintaan teleport masuk"))
                .width(width)
                .action(callback(p -> router.executePlayerCommand(p, config.string("teleport.deny_command", "tpdeny"))))
                .build());

        for (MenuButtonConfig btn : config.teleportShortcuts()) {
            actions.add(buildMenuButton(btn, width, null));
        }

        ActionButton exit = closeButton(config.string("teleport.exit_label", "<#9A9184>Tutup</#9A9184>"), EXIT_WIDTH);
        openMultiOrNotice(viewer, title, List.of(DialogBody.plainMessage(body, BODY_WIDTH)), actions, cols, exit);
    }

    public void showTpaPlayerList(Player viewer, List<String> names, int page, int totalPages, int totalOnline) {
        if (useCanvas()) { canvasRenderer.showTpaPlayerList(viewer, names, page, totalPages, totalOnline); return; }
        Component title = TextUtil.mm("<#F3EFE8><bold>PILIH PEMAIN TPA</bold></#F3EFE8>");
        String info = dividerLine("PEMAIN ONLINE (" + totalOnline + ")") + "\n"
                + (names.isEmpty()
                ? "<#9A9184>Tidak ada pemain online lain yang bisa dikirimi TPA saat ini.</#9A9184>"
                : "<#9A9184>Halaman <#89A8C2>" + (page + 1) + "/" + totalPages
                + "</#89A8C2> — klik nama pemain untuk membuka konfirmasi TPA.</#9A9184>");

        int width = 146;
        List<ActionButton> actions = new ArrayList<>();
        for (String name : names) {
            actions.add(ActionButton.builder(TextUtil.mm(
                            sprite('\uE80A') + "<#F3EFE8><p></#F3EFE8>",
                            Placeholder.unparsed("p", name)))
                    .tooltip(Component.text("Kirim permintaan TPA ke " + name))
                    .width(width)
                    .action(callback(p -> router.openTpaDirect(p, name)))
                    .build());
        }
        if (page > 0) {
            actions.add(ActionButton.builder(TextUtil.mm("<#9A9184>« Sebelumnya</#9A9184>"))
                    .width(width)
                    .action(callback(p -> router.openTpaPlayerList(p, page - 1)))
                    .build());
        }
        if (page + 1 < totalPages) {
            actions.add(ActionButton.builder(TextUtil.mm("<#89A8C2>Berikutnya »</#89A8C2>"))
                    .width(width)
                    .action(callback(p -> router.openTpaPlayerList(p, page + 1)))
                    .build());
        }
        ActionButton back = ActionButton.builder(TextUtil.mm("<#9A9184>Kembali</#9A9184>"))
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

        Component title = TextUtil.mm(config.string("report.title", "<#F3EFE8><bold>LAPORAN & BUG</bold></#F3EFE8>"));
        Component body = TextUtil.mm(
                dividerLine("FORMULIR LAPORAN") + "\n"
                        + "<#9A9184>Isi laporan dengan jelas dan jujur. Laporan palsu dapat dikenai sanksi.</#9A9184>");

        final int fallbackIdx = defIdx;
        ActionButton send = ActionButton.builder(TextUtil.mm("<#82B088><bold>Kirim Laporan</bold></#82B088>"))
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
        ActionButton cancel = ActionButton.builder(TextUtil.mm("<#9A9184>Batal</#9A9184>"))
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
        Component title = TextUtil.mm(config.string("top.title", "<#F3EFE8><bold>PAPAN PERINGKAT</bold></#F3EFE8>"));
        List<DialogBody> bodies = new ArrayList<>();
        bodies.add(DialogBody.plainMessage(TextUtil.mm(dividerLine(TextUtil.plain(snap.board().title()).toUpperCase(java.util.Locale.ROOT))), BODY_WIDTH));

        Component listComp = Component.empty();
        for (int i = 0; i < snap.rows().size(); i++) {
            LeaderboardSnapshot.Row row = snap.rows().get(i);
            String rankColor = switch (row.rank()) {
                case 1 -> "<#DDA654><bold>";
                case 2 -> "<#F3EFE8><bold>";
                case 3 -> "<#D49B4B><bold>";
                default -> "<#9A9184>";
            };
            String rankClose = row.rank() <= 3 ? "</bold></#DDA654>" : "</#9A9184>";
            if (row.rank() == 2) {
                rankClose = "</bold></#F3EFE8>";
            } else if (row.rank() == 3) {
                rankClose = "</bold></#D49B4B>";
            }
            Component line = TextUtil.mm(
                    rankColor + "#" + row.rank() + rankClose + "  <#F3EFE8><name></#F3EFE8>  <#635C52>—</#635C52>  <#82B088><val></#82B088>",
                    Placeholder.component("name", TextUtil.fromExternal(row.name())),
                    Placeholder.component("val", TextUtil.fromExternal(row.value()))
            );
            listComp = (i == 0) ? line : listComp.appendNewline().append(line);
        }
        String selfRankDisplay = snap.selfRank().equals("-") || snap.selfRank().isBlank() || snap.selfRank().startsWith("#")
                ? snap.selfRank() : "#" + snap.selfRank();
        listComp = listComp.appendNewline().append(TextUtil.mm(
                "<#2E2923>────────────────────────</#2E2923>\n"
                        + "<#9A9184>Posisi Kamu:</#9A9184> <#89A8C2><bold><sr></bold></#89A8C2>  <#635C52>·</#635C52>  <#F3EFE8><sv></#F3EFE8>",
                Placeholder.component("sr", TextUtil.fromExternal(selfRankDisplay)),
                Placeholder.component("sv", TextUtil.fromExternal(snap.selfValue()))
        ));
        if (!snap.hasAnyData()) {
            String hint = config.string("top.empty_hint",
                    "<#9A9184>Belum ada data peringkat (pasang ajLeaderboards atau atur placeholder di config.yml).</#9A9184>");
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
            String prefix = (i == activeIndex) ? "<#89A8C2>▸ </#89A8C2>" : "";
            ActionButton.Builder ab = ActionButton.builder(TextUtil.mm(prefix + b.label()))
                    .width(width)
                    .action(callback(p -> router.openTop(p, idx)));
            if (!b.tooltip().isBlank()) {
                ab.tooltip(Component.text(b.tooltip()));
            }
            actions.add(ab.build());
        }
        ActionButton exit = closeButton(config.string("top.exit_label", "<#9A9184>Tutup</#9A9184>"), EXIT_WIDTH);
        openMultiOrNotice(viewer, title, bodies, actions, cols, exit);
    }

    public void showEarthRtp(Player viewer, List<EarthRtpDestination> dests, int page) {
        if (useCanvas()) {
            canvasRenderer.showEarthRtp(viewer, dests, page);
            return;
        }
        Component title = TextUtil.mm(config.string("earth_rtp.title", "<#F3EFE8><bold>EARTH RTP</bold></#F3EFE8>"));
        Component header = TextUtil.mm(
                config.string("earth_rtp.subtitle",
                        "<#9A9184>Pilih benua di <#F3EFE8>Earth World</#F3EFE8> (24.000 x 12.000) atau dimensi lain.</#9A9184>")
                        + "\n<#635C52>Cooldown 1 menit per lokasi (LuckPerms · BetterRTP).</#635C52>"
        );
        List<DialogBody> bodies = List.of(DialogBody.plainMessage(header, BODY_WIDTH));
        List<ActionButton> actions = new ArrayList<>(dests.size());
        for (EarthRtpDestination dest : dests) {
            String rem = router.earthRtpCooldownRemaining(viewer, dest);
            String plainLbl = TextUtil.plain(dest.label()).trim();
            String labelMm;
            String tip;
            if (!rem.isEmpty()) {
                labelMm = "<#9A9184>" + TextUtil.escapeTags(plainLbl) + " (" + TextUtil.escapeTags(rem) + ")</#9A9184>";
                tip = "Cooldown masih aktif: " + rem;
            } else if ("amber".equalsIgnoreCase(dest.accent())) {
                labelMm = sprite('\uE80A') + "<#DDA654><bold>" + TextUtil.escapeTags(plainLbl) + "</bold></#DDA654>";
                tip = dest.tooltip().isBlank() ? dest.subtitle() : dest.tooltip();
            } else {
                labelMm = sprite('\uE80A') + "<#F3EFE8>" + TextUtil.escapeTags(plainLbl) + "</#F3EFE8>";
                tip = dest.tooltip().isBlank() ? dest.subtitle() : dest.tooltip();
            }
            actions.add(ActionButton.builder(TextUtil.mm(labelMm))
                    .tooltip(Component.text(TextUtil.plain(tip)))
                    .width(146)
                    .action(callback(p -> router.executeEarthRtp(p, dest)))
                    .build());
        }
        ActionButton exit = closeButton(config.string("earth_rtp.exit_label", "<#9A9184>Tutup</#9A9184>"), EXIT_WIDTH);
        openMultiOrNotice(viewer, title, bodies, actions, 3, exit);
    }

    public void showRanks(Player viewer, String currentRank, List<RankTierConfig> tiers) {
        if (useCanvas()) { canvasRenderer.showRanks(viewer, currentRank, tiers, 0); return; }
        Component title = TextUtil.mm(config.string("rank.title", "<#F3EFE8><bold>DAFTAR RANK & KEUNTUNGAN</bold></#F3EFE8>"));
        Component header = TextUtil.mm(
                "<#9A9184>Rank Aktif Kamu:</#9A9184> <rank>\n"
                        + dividerLine("PILIH TINGKAT RANK") + "\n"
                        + config.string("rank.subtitle",
                        "<#9A9184>Klik salah satu rank di bawah untuk melihat keuntungan lengkapnya.</#9A9184>"),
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
                ov.append("<#89A8C2>•</#89A8C2> ").append(tier.badge());
                if (!tier.price().isBlank()) {
                    ov.append(" <#9A9184>(</#9A9184><#82B088>").append(tier.price()).append("</#82B088><#9A9184>)</#9A9184>");
                }
                if (!tier.summary().isBlank()) {
                    ov.append(" <#635C52>—</#635C52> <#9A9184>").append(tier.summary()).append("</#9A9184>");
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
            actions.add(ActionButton.builder(TextUtil.mm(sprite('\uE802') + "<#82B088><bold>Buka Toko</bold></#82B088>"))
                    .tooltip(Component.text("Buka toko resmi " + config.serverName()))
                    .width(width)
                    .action(DialogAction.staticAction(ClickEvent.openUrl(store)))
                    .build());
        }
        ActionButton exit = closeButton(config.string("rank.exit_label", "<#9A9184>Tutup</#9A9184>"), EXIT_WIDTH);
        openMultiOrNotice(viewer, title, bodies, actions, cols, exit);
    }

    public void showRankDetail(Player viewer, String currentRank, RankTierConfig tier) {
        if (useCanvas()) { canvasRenderer.showRankDetail(viewer, currentRank, tier); return; }
        Component title = TextUtil.mm("<#F3EFE8><bold>RANK " + TextUtil.escapeTags(TextUtil.plain(tier.name()).toUpperCase(java.util.Locale.ROOT)) + "</bold></#F3EFE8>");
        String pricePart = tier.price().isBlank() ? "" : "  <#635C52>·</#635C52>  <#9A9184>Harga:</#9A9184> <#82B088>" + tier.price() + "</#82B088>";
        Component header = TextUtil.mm(
                tier.badge() + pricePart + "\n<#9A9184>Rank Aktif Kamu:</#9A9184> <rank>\n" + dividerLine("KEUNTUNGAN"),
                Placeholder.component("rank", TextUtil.fromExternal(currentRank))
        );
        StringBuilder perks = new StringBuilder();
        for (String perk : tier.perks()) {
            if (perks.length() > 0) {
                perks.append('\n');
            }
            perks.append("<#82B088>✓</#82B088> ").append(perk);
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
                actions.add(ActionButton.builder(TextUtil.mm("<#89A8C2>Beli Coins (/store)</#89A8C2>"))
                        .tooltip(Component.text("Buka info store server untuk beli Coins"))
                        .width(176)
                        .action(callback(p -> router.executePlayerCommand(p, "store")))
                        .build());
            }
        }
        ActionButton back = ActionButton.builder(TextUtil.mm("<#9A9184>Kembali ke Daftar Rank</#9A9184>"))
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
        ActionButton cancel = ActionButton.builder(TextUtil.mm("<#9A9184>Batal</#9A9184>"))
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
