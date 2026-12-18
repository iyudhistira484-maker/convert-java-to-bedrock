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

    public JavaDialogRenderer(Plugin plugin, ConfigManager config, UIRouter router) {
        this.plugin = plugin;
        this.config = config;
        this.router = router;
    }

    private String sprite(char codePoint) {
        if (!config.useUiSpriteIcons()) {
            return "";
        }
        return "<font:celestiaearth:ui><white>" + codePoint + "</white></font> ";
    }

    private String dividerLine(String label) {
        if (config.useUiSpriteIcons()) {
            return "<font:celestiaearth:ui><white>\uE801</white></font> <#C9BC9C><bold>"
                    + label + "</bold></#C9BC9C> <font:celestiaearth:ui><white>\uE801</white></font>\n"
                    + "<font:celestiaearth:ui><white>\uE80F</white></font>";
        }
        return "<#C9BC9C>◇ ────────── " + label + " ────────── ◇</#C9BC9C>";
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
        List<DialogBody> bodies = new ArrayList<>();

        // Header item: PLAYER_HEAD without CustomModelData
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        head.editMeta(SkullMeta.class, meta -> meta.setOwningPlayer(snap.target()));

        Component status = TextUtil.mm(snap.online()
                ? config.string("profile.status_online", "<#48C76E>● Online</#48C76E>")
                : config.string("profile.status_offline", "<#90BFB1>○ Offline</#90BFB1>"));
        Component rankComp = TextUtil.fromExternal(snap.rank());
        Component tagComp = snap.tag().isBlank()
                ? Component.empty()
                : Component.text(" ").append(TextUtil.fromExternal(snap.tag()));
        Component badgeComp = snap.levelBadge().isBlank()
                ? Component.empty()
                : Component.text(" ").append(TextUtil.fromExternal(snap.levelBadge()));

        Component headerText = TextUtil.mm(
                "<rank> <#F3ECDC><bold><name></bold></#F3ECDC><tag><badge>\n"
                        + "<status>  <#C9BC9C>◇</#C9BC9C>  <#90BFB1>Waktu Main:</#90BFB1> <#F3ECDC><playtime></#F3ECDC>",
                Placeholder.component("rank", rankComp),
                Placeholder.unparsed("name", snap.name()),
                Placeholder.component("tag", tagComp),
                Placeholder.component("badge", badgeComp),
                Placeholder.component("status", status),
                Placeholder.unparsed("playtime", snap.playtime())
        );
        PlainMessageDialogBody headerDesc = DialogBody.plainMessage(headerText, 410);
        bodies.add(DialogBody.item(head, headerDesc, false, false, 16, 16));

        // Compact horizontal landscape groups separated by Deep Jade & Cedar meridian dividers
        Component econGroup = TextUtil.mm(
                dividerLine("EKONOMI & WILAYAH") + "\n"
                        + sprite('\uE802') + "<#90BFB1>Saldo:</#90BFB1> <#48C76E><money></#48C76E>  <#C9BC9C>·</#C9BC9C>  "
                        + sprite('\uE803') + "<#90BFB1>Koin:</#90BFB1> <#6CE5C7><coins></#6CE5C7>  <#C9BC9C>·</#C9BC9C>  "
                        + sprite('\uE804') + "<#90BFB1>Tim:</#90BFB1> <#F3ECDC><team></#F3ECDC>  <#C9BC9C>·</#C9BC9C>  "
                        + sprite('\uE805') + "<#90BFB1>Klaim:</#90BFB1> <#F3ECDC><claim></#F3ECDC>",
                Placeholder.component("money", TextUtil.fromExternal(snap.money())),
                Placeholder.component("coins", TextUtil.fromExternal(snap.coins())),
                Placeholder.component("team", TextUtil.fromExternal(snap.team())),
                Placeholder.component("claim", TextUtil.fromExternal(snap.claimBlocks()))
        );
        bodies.add(DialogBody.plainMessage(econGroup, BODY_WIDTH));

        Component progGroup = TextUtil.mm(
                dividerLine("PROGRES") + "\n"
                        + sprite('\uE806') + "<#90BFB1>Daya Keahlian:</#90BFB1> <#A3F5E0><power></#A3F5E0>  <#C9BC9C>·</#C9BC9C>  "
                        + sprite('\uE807') + "<#90BFB1>Pekerjaan:</#90BFB1> <#F3ECDC><jobs></#F3ECDC>  <#C9BC9C>·</#C9BC9C>  "
                        + sprite('\uE808') + "<#90BFB1>Vote:</#90BFB1> <#48C76E><votes></#48C76E>  <#C9BC9C>·</#C9BC9C>  "
                        + sprite('\uE809') + "<#90BFB1>K/D:</#90BFB1> <#F3ECDC><kills></#F3ECDC><#90BFB1>/</#90BFB1><#F3ECDC><deaths></#F3ECDC>",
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

        Component title = TextUtil.mm(config.string("profile.title", "<#F3ECDC><bold>PASPOR PEMAIN</bold></#F3ECDC>"));
        ActionButton exit = closeButton(config.string("profile.exit_label", "<#C9BC9C>Tutup</#C9BC9C>"), EXIT_WIDTH);
        openMultiOrNotice(viewer, title, bodies, actions, cols, exit);
    }

    public void showWelcome(Player viewer) {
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

        Component title = TextUtil.mm(config.string("welcome.title", "<#F3ECDC><bold>SELAMAT DATANG</bold></#F3ECDC>"));
        ActionButton exit = closeButton(config.string("welcome.exit_label", "<#48C76E><bold>Mulai Main</bold></#48C76E>"), 200);
        openMultiOrNotice(viewer, title, bodies, actions, cols, exit);
    }

    public void showQuickHub(Player viewer) {
        List<DialogBody> bodies = new ArrayList<>();
        Component sub = TextUtil.mm(config.string("quick_hub.subtitle",
                "<#90BFB1>Pilih pintasan menuju fitur utama CelestiaEarth.</#90BFB1>"));
        bodies.add(DialogBody.plainMessage(sub, BODY_WIDTH));

        int width = clampBtnWidth(config.integer("quick_hub.button_width", 108));
        int cols = clampCols(config.integer("quick_hub.columns", 4));
        List<ActionButton> actions = new ArrayList<>();
        for (MenuButtonConfig btn : config.quickHubButtons()) {
            actions.add(buildMenuButton(btn, width, null));
        }

        Component title = TextUtil.mm(config.string("quick_hub.title", "<#F3ECDC><bold>MENU CEPAT</bold></#F3ECDC>"));
        ActionButton exit = closeButton(config.string("quick_hub.exit_label", "<#C9BC9C>Tutup</#C9BC9C>"), EXIT_WIDTH);
        openMultiOrNotice(viewer, title, bodies, actions, cols, exit);
    }

    public void showRules(Player viewer) {
        Component body = joinLines(config.stringList("rules.lines"));
        Component title = TextUtil.mm(config.string("rules.title", "<#F3ECDC><bold>ATURAN SERVER</bold></#F3ECDC>"));

        ActionButton agree = ActionButton.builder(
                        TextUtil.mm(config.string("rules.agree_label", "<#48C76E><bold>Saya Setuju</bold></#48C76E>")))
                .tooltip(Component.text("Konfirmasi bahwa kamu menyetujui aturan server"))
                .width(156)
                .action(callback(p -> router.handleAgreeRules(p)))
                .build();
        ActionButton exit = closeButton(config.string("rules.exit_label", "<#C9BC9C>Tutup</#C9BC9C>"), 156);

        openMultiOrNotice(viewer, title, List.of(DialogBody.plainMessage(body, BODY_WIDTH)), List.of(agree), 1, exit);
    }

    public void showVote(Player viewer, String totalVotes) {
        StringBuilder sb = new StringBuilder();
        for (String line : config.stringList("vote.lines")) {
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(line.replace("{votes}", TextUtil.escapeTags(totalVotes)));
        }
        Component body = TextUtil.mm(sb.toString());
        Component title = TextUtil.mm(config.string("vote.title", "<#F3ECDC><bold>VOTE SERVER</bold></#F3ECDC>"));

        List<ActionButton> actions = new ArrayList<>();
        for (VoteLinkConfig link : config.voteLinks()) {
            if (!InputValidator.isSafeHttpUrl(link.url())) {
                continue;
            }
            ActionButton.Builder b = ActionButton.builder(TextUtil.mm("<#F3ECDC>" + link.label() + "</#F3ECDC>"))
                    .width(156)
                    .action(DialogAction.staticAction(ClickEvent.openUrl(link.url())));
            if (!link.tooltip().isBlank()) {
                b.tooltip(Component.text(link.tooltip()));
            }
            actions.add(b.build());
        }
        ActionButton exit = closeButton(config.string("vote.exit_label", "<#C9BC9C>Tutup</#C9BC9C>"), EXIT_WIDTH);
        openMultiOrNotice(viewer, title, List.of(DialogBody.plainMessage(body, BODY_WIDTH)), actions, 2, exit);
    }

    public void showChangelog(Player viewer) {
        Component body = joinLines(config.stringList("changelog.lines"));
        Component title = TextUtil.mm(config.string("changelog.title", "<#F3ECDC><bold>CATATAN PEMBARUAN</bold></#F3ECDC>"));

        List<ActionButton> actions = new ArrayList<>();
        String discord = config.discordUrl();
        if (InputValidator.isSafeHttpUrl(discord)) {
            actions.add(ActionButton.builder(TextUtil.mm(config.string("changelog.discord_label", "<#6CE5C7>Discord</#6CE5C7>")))
                    .tooltip(Component.text("Buka Discord CelestiaEarth"))
                    .width(156)
                    .action(DialogAction.staticAction(ClickEvent.openUrl(discord)))
                    .build());
        }
        String store = config.storeUrl();
        if (InputValidator.isSafeHttpUrl(store)) {
            actions.add(ActionButton.builder(TextUtil.mm(config.string("changelog.store_label", "<#48C76E>Toko</#48C76E>")))
                    .tooltip(Component.text("Buka Toko Web CelestiaEarth"))
                    .width(156)
                    .action(DialogAction.staticAction(ClickEvent.openUrl(store)))
                    .build());
        }
        ActionButton exit = closeButton(config.string("changelog.exit_label", "<#C9BC9C>Tutup</#C9BC9C>"), EXIT_WIDTH);
        openMultiOrNotice(viewer, title, List.of(DialogBody.plainMessage(body, BODY_WIDTH)), actions, 2, exit);
    }

    public void showMap(Player viewer, List<PersonalWaypoint> personalWaypoints) {
        Location loc = viewer.getLocation();
        String worldName = loc.getWorld() == null ? "world" : loc.getWorld().getName();
        String mapUrl = DirectionUtil.buildSquaremapUrl(config, loc);

        List<DialogBody> bodies = new ArrayList<>();
        Component pos = TextUtil.mm(
                dividerLine("POSISI SAAT INI") + "\n"
                        + sprite('\uE80A') + "<#90BFB1>Koordinat:</#90BFB1> <#F3ECDC><bold>X <x> · Y <y> · Z <z></bold></#F3ECDC>  <#C9BC9C>·</#C9BC9C>  "
                        + sprite('\uE80B') + "<#90BFB1>Dunia:</#90BFB1> <#F3ECDC><world></#F3ECDC>  <#C9BC9C>·</#C9BC9C>  "
                        + "<#90BFB1>Arah:</#90BFB1> <#6CE5C7><facing></#6CE5C7>  <#C9BC9C>·</#C9BC9C>  "
                        + sprite('\uE80C') + "<#90BFB1>Bioma:</#90BFB1> <#48C76E><biome></#48C76E>",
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
                wpLines.append("\n<#6CE5C7>•</#6CE5C7> <#F3ECDC>")
                        .append(wp.name())
                        .append("</#F3ECDC> <#90BFB1>X ")
                        .append(wp.x()).append(", Y ").append(wp.y()).append(", Z ").append(wp.z())
                        .append(dist).append("</#90BFB1>");
            }
            bodies.add(DialogBody.plainMessage(TextUtil.mm(wpLines.toString()), BODY_WIDTH));
        }

        int width = clampBtnWidth(config.integer("map.button_width", 146));
        int cols = clampCols(config.integer("map.columns", 3));
        List<ActionButton> actions = new ArrayList<>();

        if (InputValidator.isSafeHttpUrl(mapUrl)) {
            actions.add(ActionButton.builder(TextUtil.mm(sprite('\uE80B') + "<#48C76E><bold>Buka Peta Web</bold></#48C76E>"))
                    .tooltip(Component.text("Buka Squaremap di browser (" + mapUrl + ")"))
                    .width(width)
                    .action(DialogAction.staticAction(ClickEvent.openUrl(mapUrl)))
                    .build());
        }

        String shareMsg = router.formatShareCoords(viewer);
        actions.add(ActionButton.builder(TextUtil.mm(sprite('\uE80A') + "<#6CE5C7>Bagikan Koordinat</#6CE5C7>"))
                .tooltip(Component.text("Siapkan pesan koordinatmu di chat (opsional)"))
                .width(width)
                .action(DialogAction.staticAction(ClickEvent.suggestCommand(shareMsg)))
                .build());

        for (WaypointConfig wp : config.serverWaypoints()) {
            String labelText = buttonSpriteFor(wp.id()) + wp.label();
            if (wp.showDistance() && !wp.world().isBlank() && wp.world().equalsIgnoreCase(worldName)) {
                int dist = DirectionUtil.horizontalDistance(loc, wp.x(), wp.z());
                labelText = labelText + " <#90BFB1>(" + dist + "m)</#90BFB1>";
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
            actions.add(ActionButton.builder(TextUtil.mm(sprite('\uE80D') + "<#F3ECDC>Simpan Lokasi Ini</#F3ECDC>"))
                    .tooltip(Component.text("Simpan koordinat sekarang sebagai catatan pribadi (tanpa teleport)"))
                    .width(width)
                    .action(callback(router::openAddWaypoint))
                    .build());
            if (!personalWaypoints.isEmpty()) {
                actions.add(ActionButton.builder(TextUtil.mm("<#C9BC9C>Hapus Titik Pribadi</#C9BC9C>"))
                        .tooltip(Component.text("Kelola atau hapus titik lokasi pribadi yang tersimpan"))
                        .width(width)
                        .action(callback(router::openManageWaypoints))
                        .build());
            }
        }

        Component title = TextUtil.mm(config.string("map.title", "<#F3ECDC><bold>PETA DUNIA & LOKASI</bold></#F3ECDC>"));
        ActionButton exit = closeButton(config.string("map.exit_label", "<#C9BC9C>Tutup</#C9BC9C>"), EXIT_WIDTH);
        openMultiOrNotice(viewer, title, bodies, actions, cols, exit);
    }

    public void showManageWaypoints(Player viewer, List<PersonalWaypoint> waypoints) {
        List<DialogBody> bodies = List.of(DialogBody.plainMessage(
                TextUtil.mm("<#90BFB1>Pilih titik lokasi pribadi yang ingin dihapus. (Hanya catatan, tanpa teleport.)</#90BFB1>"),
                BODY_WIDTH));
        List<ActionButton> actions = new ArrayList<>();
        for (int i = 0; i < waypoints.size(); i++) {
            final int index = i;
            PersonalWaypoint wp = waypoints.get(i);
            actions.add(ActionButton.builder(TextUtil.mm("<#E8929B>Hapus: </#E8929B><#F3ECDC>" + wp.name() + "</#F3ECDC>"))
                    .tooltip(Component.text("X " + wp.x() + ", Y " + wp.y() + ", Z " + wp.z()))
                    .width(220)
                    .action(callback(p -> router.deleteWaypoint(p, index)))
                    .build());
        }
        ActionButton back = ActionButton.builder(TextUtil.mm("<#C9BC9C>Kembali</#C9BC9C>"))
                .width(156)
                .action(callback(router::openMap))
                .build();
        openMultiOrNotice(viewer, TextUtil.mm("<#F3ECDC><bold>KELOLA TITIK PRIBADI</bold></#F3ECDC>"), bodies, actions, 1, back);
    }

    public void showPayDialog(Player viewer, String targetName) {
        showTextInputDialog(
                viewer,
                TextUtil.mm("<#F3ECDC><bold>KIRIM SALDO</bold></#F3ECDC>"),
                TextUtil.mm("<#90BFB1>Masukkan nominal saldo yang ingin dikirim ke <#F3ECDC><bold><target></bold></#F3ECDC>.</#90BFB1>",
                        Placeholder.unparsed("target", targetName)),
                "amount",
                Component.text("Nominal (angka positif)"),
                "",
                20,
                TextUtil.mm("<#48C76E><bold>Kirim</bold></#48C76E>"),
                (player, value) -> router.submitPay(player, targetName, value)
        );
    }

    public void showMessageDialog(Player viewer, String targetName) {
        showTextInputDialog(
                viewer,
                TextUtil.mm("<#F3ECDC><bold>KIRIM PESAN</bold></#F3ECDC>"),
                TextUtil.mm("<#90BFB1>Tulis pesan pribadi untuk <#F3ECDC><bold><target></bold></#F3ECDC>.</#90BFB1>",
                        Placeholder.unparsed("target", targetName)),
                "message",
                Component.text("Isi pesan"),
                "",
                config.messageMaxLength(),
                TextUtil.mm("<#6CE5C7><bold>Kirim</bold></#6CE5C7>"),
                (player, value) -> router.submitMessage(player, targetName, value)
        );
    }

    public void showAddWaypointDialog(Player viewer) {
        Location loc = viewer.getLocation();
        showTextInputDialog(
                viewer,
                TextUtil.mm("<#F3ECDC><bold>SIMPAN TITIK LOKASI</bold></#F3ECDC>"),
                TextUtil.mm("<#90BFB1>Lokasi: <#F3ECDC>X <x>, Y <y>, Z <z></#F3ECDC>. Catatan ini hanya untuk penunjuk jarak (tanpa teleport gratis).</#90BFB1>",
                        Placeholder.unparsed("x", String.valueOf(loc.getBlockX())),
                        Placeholder.unparsed("y", String.valueOf(loc.getBlockY())),
                        Placeholder.unparsed("z", String.valueOf(loc.getBlockZ()))),
                "wp_name",
                Component.text("Nama lokasi (contoh: Rumah Utama)"),
                "",
                config.waypointMaxNameLength(),
                TextUtil.mm("<#48C76E><bold>Simpan</bold></#48C76E>"),
                router::submitAddWaypoint
        );
    }

    public void showSettingsDialog(Player viewer, PlayerDataStore.PlayerSettings settings) {
        Component title = TextUtil.mm(config.string("settings.title", "<#F3ECDC><bold>PENGATURAN PRIBADI</bold></#F3ECDC>"));
        Component body = TextUtil.mm(
                dividerLine("PREFERENSI & PRIVASI") + "\n"
                        + "<#90BFB1>Centang fitur yang ingin kamu aktifkan, lalu tekan <#48C76E>Simpan</#48C76E>.</#90BFB1>");

        List<DialogInput> inputs = List.of(
                DialogInput.bool("coords", TextUtil.mm("<#F3ECDC>Bilah Koordinat (/coords)</#F3ECDC>"), settings.coords(), "true", "false"),
                DialogInput.bool("sound", TextUtil.mm("<#F3ECDC>Efek Suara Atlas (buka menu & aksi)</#F3ECDC>"), settings.sound(), "true", "false"),
                DialogInput.bool("inspect", TextUtil.mm("<#F3ECDC>Izinkan Pemain Lain Inspect Profil</#F3ECDC>"), settings.allowInspect(), "true", "false"),
                DialogInput.bool("tpa", TextUtil.mm("<#F3ECDC>Izinkan Pintasan TPA dari Profil</#F3ECDC>"), settings.allowTpaShortcut(), "true", "false")
        );

        ActionButton save = ActionButton.builder(TextUtil.mm("<#48C76E><bold>Simpan</bold></#48C76E>"))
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
        ActionButton cancel = ActionButton.builder(TextUtil.mm("<#C9BC9C>Batal</#C9BC9C>"))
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
        Component title = TextUtil.mm("<#F3ECDC><bold>KONFIRMASI TPA</bold></#F3ECDC>");
        Component body = TextUtil.mm(
                "<#F3ECDC>Kirim permintaan teleport ke <#6CE5C7><bold><target></bold></#6CE5C7>?</#F3ECDC>\n"
                        + "<#90BFB1>Pemain tersebut harus menyetujui permintaanmu terlebih dahulu.</#90BFB1>",
                Placeholder.unparsed("target", targetName));

        ActionButton yes = ActionButton.builder(TextUtil.mm("<#48C76E><bold>Ya, Kirim</bold></#48C76E>"))
                .width(130)
                .action(callback(p -> router.submitTpa(p, targetName)))
                .build();
        ActionButton no = ActionButton.builder(TextUtil.mm("<#C9BC9C>Batal</#C9BC9C>"))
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
        Component title = TextUtil.mm(config.string("guide.title", "<#F3ECDC><bold>PANDUAN SERVER</bold></#F3ECDC>"));
        Component sub = TextUtil.mm(
                dividerLine("PILIH TOPIK") + "\n"
                        + config.string("guide.subtitle",
                        "<#90BFB1>Pilih topik panduan untuk membaca penjelasan singkat cara bermain.</#90BFB1>"));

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
        ActionButton exit = closeButton(config.string("guide.exit_label", "<#C9BC9C>Tutup</#C9BC9C>"), EXIT_WIDTH);
        openMultiOrNotice(viewer, title, List.of(DialogBody.plainMessage(sub, BODY_WIDTH)), actions, cols, exit);
    }

    public void showGuideTopic(Player viewer, GuideTopicConfig topic) {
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
        ActionButton back = ActionButton.builder(TextUtil.mm("<#C9BC9C>Kembali ke Panduan</#C9BC9C>"))
                .width(176)
                .action(callback(router::openGuide))
                .build();
        openMultiOrNotice(viewer, title, bodies, actions, Math.max(1, actions.size()), back);
    }

    public void showTeleportHub(Player viewer) {
        Component title = TextUtil.mm(config.string("teleport.title", "<#F3ECDC><bold>HUB TELEPORT & TPA</bold></#F3ECDC>"));
        Component body = TextUtil.mm(
                dividerLine("NAVIGASI CEPAT") + "\n"
                        + config.string("teleport.subtitle",
                        "<#90BFB1>Pilih tujuan teleport atau kelola permintaan TPA pemain.</#90BFB1>")
                        + "\n<#C9BC9C>Tip:</#C9BC9C> <#90BFB1>Ketik <#F3ECDC>/ctpa \\<nama></#F3ECDC> untuk langsung kirim TPA.</#90BFB1>");

        int width = clampBtnWidth(config.integer("teleport.button_width", 146));
        int cols = clampCols(config.integer("teleport.columns", 3));
        List<ActionButton> actions = new ArrayList<>();

        actions.add(ActionButton.builder(TextUtil.mm(sprite('\uE80A') + "<#6CE5C7><bold>Minta TPA Pemain</bold></#6CE5C7>"))
                .tooltip(Component.text("Pilih pemain online untuk dikirim permintaan TPA"))
                .width(width)
                .action(callback(p -> router.openTpaPlayerList(p, 0)))
                .build());
        actions.add(ActionButton.builder(TextUtil.mm(sprite('\uE808') + "<#48C76E>Terima TPA</#48C76E>"))
                .tooltip(Component.text("Terima permintaan teleport masuk"))
                .width(width)
                .action(callback(p -> router.executePlayerCommand(p, config.string("teleport.accept_command", "tpaccept"))))
                .build());
        actions.add(ActionButton.builder(TextUtil.mm(sprite('\uE809') + "<#E8929B>Tolak TPA</#E8929B>"))
                .tooltip(Component.text("Tolak permintaan teleport masuk"))
                .width(width)
                .action(callback(p -> router.executePlayerCommand(p, config.string("teleport.deny_command", "tpdeny"))))
                .build());

        for (MenuButtonConfig btn : config.teleportShortcuts()) {
            actions.add(buildMenuButton(btn, width, null));
        }

        ActionButton exit = closeButton(config.string("teleport.exit_label", "<#C9BC9C>Tutup</#C9BC9C>"), EXIT_WIDTH);
        openMultiOrNotice(viewer, title, List.of(DialogBody.plainMessage(body, BODY_WIDTH)), actions, cols, exit);
    }

    public void showTpaPlayerList(Player viewer, List<String> names, int page, int totalPages, int totalOnline) {
        Component title = TextUtil.mm("<#F3ECDC><bold>PILIH PEMAIN TPA</bold></#F3ECDC>");
        String info = dividerLine("PEMAIN ONLINE (" + totalOnline + ")") + "\n"
                + (names.isEmpty()
                ? "<#90BFB1>Tidak ada pemain online lain yang bisa dikirimi TPA saat ini.</#90BFB1>"
                : "<#90BFB1>Halaman <#6CE5C7>" + (page + 1) + "/" + totalPages
                + "</#6CE5C7> — klik nama pemain untuk membuka konfirmasi TPA.</#90BFB1>");

        int width = 146;
        List<ActionButton> actions = new ArrayList<>();
        for (String name : names) {
            actions.add(ActionButton.builder(TextUtil.mm(
                            sprite('\uE80A') + "<#F3ECDC><p></#F3ECDC>",
                            Placeholder.unparsed("p", name)))
                    .tooltip(Component.text("Kirim permintaan TPA ke " + name))
                    .width(width)
                    .action(callback(p -> router.openTpaDirect(p, name)))
                    .build());
        }
        if (page > 0) {
            actions.add(ActionButton.builder(TextUtil.mm("<#C9BC9C>« Sebelumnya</#C9BC9C>"))
                    .width(width)
                    .action(callback(p -> router.openTpaPlayerList(p, page - 1)))
                    .build());
        }
        if (page + 1 < totalPages) {
            actions.add(ActionButton.builder(TextUtil.mm("<#6CE5C7>Berikutnya »</#6CE5C7>"))
                    .width(width)
                    .action(callback(p -> router.openTpaPlayerList(p, page + 1)))
                    .build());
        }
        ActionButton back = ActionButton.builder(TextUtil.mm("<#C9BC9C>Kembali</#C9BC9C>"))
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

        Component title = TextUtil.mm(config.string("report.title", "<#F3ECDC><bold>LAPORAN & BUG</bold></#F3ECDC>"));
        Component body = TextUtil.mm(
                dividerLine("FORMULIR LAPORAN") + "\n"
                        + "<#90BFB1>Isi laporan dengan jelas dan jujur. Laporan palsu dapat dikenai sanksi.</#90BFB1>");

        final int fallbackIdx = defIdx;
        ActionButton send = ActionButton.builder(TextUtil.mm("<#48C76E><bold>Kirim Laporan</bold></#48C76E>"))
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
        ActionButton cancel = ActionButton.builder(TextUtil.mm("<#C9BC9C>Batal</#C9BC9C>"))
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
        Component title = TextUtil.mm(config.string("top.title", "<#F3ECDC><bold>PAPAN PERINGKAT</bold></#F3ECDC>"));
        List<DialogBody> bodies = new ArrayList<>();
        bodies.add(DialogBody.plainMessage(TextUtil.mm(dividerLine(TextUtil.plain(snap.board().title()).toUpperCase(java.util.Locale.ROOT))), BODY_WIDTH));

        Component listComp = Component.empty();
        for (int i = 0; i < snap.rows().size(); i++) {
            LeaderboardSnapshot.Row row = snap.rows().get(i);
            String rankColor = switch (row.rank()) {
                case 1 -> "<#F5D576><bold>";
                case 2 -> "<#F3ECDC><bold>";
                case 3 -> "<#D49B6A><bold>";
                default -> "<#90BFB1>";
            };
            String rankClose = row.rank() <= 3 ? "</bold></#F5D576>" : "</#90BFB1>";
            if (row.rank() == 2) {
                rankClose = "</bold></#F3ECDC>";
            } else if (row.rank() == 3) {
                rankClose = "</bold></#D49B6A>";
            }
            Component line = TextUtil.mm(
                    rankColor + "#" + row.rank() + rankClose + "  <#F3ECDC><name></#F3ECDC>  <#C9BC9C>—</#C9BC9C>  <#48C76E><val></#48C76E>",
                    Placeholder.component("name", TextUtil.fromExternal(row.name())),
                    Placeholder.component("val", TextUtil.fromExternal(row.value()))
            );
            listComp = (i == 0) ? line : listComp.appendNewline().append(line);
        }
        String selfRankDisplay = snap.selfRank().equals("-") || snap.selfRank().isBlank() || snap.selfRank().startsWith("#")
                ? snap.selfRank() : "#" + snap.selfRank();
        listComp = listComp.appendNewline().append(TextUtil.mm(
                "<#C9BC9C>◇ ──────────────── ◇</#C9BC9C>\n"
                        + "<#90BFB1>Posisi Kamu:</#90BFB1> <#6CE5C7><bold><sr></bold></#6CE5C7>  <#C9BC9C>·</#C9BC9C>  <#F3ECDC><sv></#F3ECDC>",
                Placeholder.component("sr", TextUtil.fromExternal(selfRankDisplay)),
                Placeholder.component("sv", TextUtil.fromExternal(snap.selfValue()))
        ));
        if (!snap.hasAnyData()) {
            String hint = config.string("top.empty_hint",
                    "<#90BFB1>Belum ada data peringkat (pasang ajLeaderboards atau atur placeholder di config.yml).</#90BFB1>");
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
            String prefix = (i == activeIndex) ? "<#6CE5C7>▸ </#6CE5C7>" : "";
            ActionButton.Builder ab = ActionButton.builder(TextUtil.mm(prefix + b.label()))
                    .width(width)
                    .action(callback(p -> router.openTop(p, idx)));
            if (!b.tooltip().isBlank()) {
                ab.tooltip(Component.text(b.tooltip()));
            }
            actions.add(ab.build());
        }
        ActionButton exit = closeButton(config.string("top.exit_label", "<#C9BC9C>Tutup</#C9BC9C>"), EXIT_WIDTH);
        openMultiOrNotice(viewer, title, bodies, actions, cols, exit);
    }

    public void showRanks(Player viewer, String currentRank, List<RankTierConfig> tiers) {
        Component title = TextUtil.mm(config.string("rank.title", "<#F3ECDC><bold>DAFTAR RANK & KEUNTUNGAN</bold></#F3ECDC>"));
        Component header = TextUtil.mm(
                "<#90BFB1>Rank Aktif Kamu:</#90BFB1> <rank>\n"
                        + dividerLine("PILIH TINGKAT RANK") + "\n"
                        + config.string("rank.subtitle",
                        "<#90BFB1>Klik salah satu rank di bawah untuk melihat keuntungan lengkapnya.</#90BFB1>"),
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
                ov.append("<#6CE5C7>•</#6CE5C7> ").append(tier.badge());
                if (!tier.price().isBlank()) {
                    ov.append(" <#90BFB1>(</#90BFB1><#48C76E>").append(tier.price()).append("</#48C76E><#90BFB1>)</#90BFB1>");
                }
                if (!tier.summary().isBlank()) {
                    ov.append(" <#C9BC9C>—</#C9BC9C> <#90BFB1>").append(tier.summary()).append("</#90BFB1>");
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
        if (config.bool("rank.show_store_button", true) && InputValidator.isSafeHttpUrl(store)) {
            actions.add(ActionButton.builder(TextUtil.mm(sprite('\uE802') + "<#48C76E><bold>Buka Toko</bold></#48C76E>"))
                    .tooltip(Component.text("Buka toko resmi " + config.serverName()))
                    .width(width)
                    .action(DialogAction.staticAction(ClickEvent.openUrl(store)))
                    .build());
        }
        ActionButton exit = closeButton(config.string("rank.exit_label", "<#C9BC9C>Tutup</#C9BC9C>"), EXIT_WIDTH);
        openMultiOrNotice(viewer, title, bodies, actions, cols, exit);
    }

    public void showRankDetail(Player viewer, String currentRank, RankTierConfig tier) {
        Component title = TextUtil.mm(tier.badge());
        String pricePart = tier.price().isBlank() ? "" : "  <#C9BC9C>·</#C9BC9C>  <#90BFB1>Info:</#90BFB1> <#48C76E>" + tier.price() + "</#48C76E>";
        Component header = TextUtil.mm(
                "<#90BFB1>Rank Aktif Kamu:</#90BFB1> <rank>" + pricePart + "\n" + dividerLine("KEUNTUNGAN"),
                Placeholder.component("rank", TextUtil.fromExternal(currentRank))
        );
        StringBuilder perks = new StringBuilder();
        for (String perk : tier.perks()) {
            if (perks.length() > 0) {
                perks.append('\n');
            }
            perks.append("<#48C76E>✓</#48C76E> ").append(perk);
        }
        List<DialogBody> bodies = List.of(
                DialogBody.plainMessage(header, BODY_WIDTH),
                DialogBody.plainMessage(TextUtil.mm(perks.toString()), BODY_WIDTH)
        );

        List<ActionButton> actions = new ArrayList<>();
        ActionButton opt = buildSimpleActionButton(tier.actionLabel(), tier.actionType(), tier.actionValue(), 176);
        if (opt != null) {
            actions.add(opt);
        }
        ActionButton back = ActionButton.builder(TextUtil.mm("<#C9BC9C>Kembali ke Daftar Rank</#C9BC9C>"))
                .width(176)
                .action(callback(router::openRanks))
                .build();
        openMultiOrNotice(viewer, title, bodies, actions, Math.max(1, actions.size()), back);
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
        ActionButton cancel = ActionButton.builder(TextUtil.mm("<#C9BC9C>Batal</#C9BC9C>"))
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
            }, 1L);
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
        DialogType type = actions.isEmpty()
                ? DialogType.notice(exit)
                : DialogType.multiAction(actions).columns(columns).exitAction(exit).build();
        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(title)
                        .canCloseWithEscape(true)
                        .afterAction(DialogBase.DialogAfterAction.CLOSE)
                        .body(bodies)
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
