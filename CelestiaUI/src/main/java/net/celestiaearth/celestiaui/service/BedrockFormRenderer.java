package net.celestiaearth.celestiaui.service;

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
import net.celestiaearth.celestiaui.hook.BedrockBridge;
import net.celestiaearth.celestiaui.util.DirectionUtil;
import net.celestiaearth.celestiaui.util.TextUtil;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Renders Bedrock Edition forms via the isolated BedrockBridge (Floodgate/Cumulus)
 * using the Obsidian Multi modern dark layout in ui/server_form.json.
 *
 * Invisible 4-char title tags isolate CelestiaUI forms so other plugins stay vanilla:
 *   - menu/map tags: responsive full-width card list + 4 top-right pill tabs + bottom info strip
 *   - profile tag:   passport (scrollable compact stats + one-column action list) + 4 tabs
 *   - confirm tag:   compact modal (no tabs) with side-by-side buttons
 *   - form tag:      obsidian-styled CustomForm
 */
public final class BedrockFormRenderer {
    // Strictly valid Minecraft color-code pairs (stripped in server_form.json, invisible before §r on vanilla)
    private static final String ACC_GREEN = "\u00A71\u00A7a";
    private static final String ACC_BLUE  = "\u00A71\u00A7b";
    private static final String ACC_AMBER = "\u00A71\u00A76";
    private static final String ACC_SLATE = "";
    private static final String TAB_TAG   = "\u00A71\u00A79";
    private static final String TAB_ACT   = "\u00A71\u00A79\u00A71\u00A7f";

    private final ConfigManager config;
    private final BedrockBridge bridge;
    private final UIRouter router;

    public BedrockFormRenderer(ConfigManager config, BedrockBridge bridge, UIRouter router) {
        this.config = config;
        this.bridge = bridge;
        this.router = router;
    }

    public void showProfile(Player viewer, ProfileSnapshot snap) {
        // Sub-tag §1 selects the dedicated Passport stats + compact one-column action screen in mcpack 2.0.1+
        // (gracefully falls back to standard §b§c§e§p split dashboard on older cached 2.0.0 packs).
        String title = config.bedrockProfileTag() + "\u00A71" + config.string("profile.bedrock_title", "\u00A7r\u00A7lPROFIL PEMAIN");
        String status = snap.online() ? "\u00A7a● Online" : "\u00A77○ Offline";
        String rankLine = "\u00A77Rank: \u00A7f" + shortHint(TextUtil.externalToBedrock(snap.rank()), 14);
        String tagLine = snap.tag().isBlank()
                ? ""
                : "\u00A77Tag: " + shortHint(TextUtil.externalToBedrock(snap.tag()), 14);
        String statusLine = status + "  \u00A78|  \u00A77" + shortHint(snap.playtime(), 12);
        String levelLine = snap.levelBadge().isBlank()
                ? ""
                : "\u00A77Level: \u00A7e" + shortHint(snap.levelBadge(), 12);

        String content = "\u00A7f\u00A7l" + shortHint(snap.name(), 20) + "\u00A7r\n"
                + rankLine + "\u00A7r\n"
                + (tagLine.isBlank() ? "" : tagLine + "\u00A7r\n")
                + statusLine + "\u00A7r\n"
                + (levelLine.isBlank() ? "" : levelLine + "\u00A7r\n")
                + "\n\u00A7b\u00A7lEKONOMI & WILAYAH\u00A7r\n"
                + "\u00A77Saldo: \u00A7a\u00A7l" + shortHint(TextUtil.externalToBedrock(snap.money()), 14) + "\u00A7r\n"
                + "\u00A77Koin: \u00A7b\u00A7l" + shortHint(TextUtil.externalToBedrock(snap.coins()), 14) + "\u00A7r\n"
                + "\u00A77Tim: \u00A7f" + shortHint(TextUtil.externalToBedrock(snap.team()), 14) + "\u00A7r\n"
                + "\u00A77Klaim: \u00A7e" + shortHint(TextUtil.externalToBedrock(snap.claimBlocks()), 14) + "\u00A7r\n"
                + "\n\u00A76\u00A7lPROGRES\u00A7r\n"
                + "\u00A77Skill: \u00A7b\u00A7l" + shortHint(TextUtil.externalToBedrock(snap.auraPower()), 14) + "\u00A7r\n"
                + "\u00A77Kerja: \u00A7f" + shortHint(TextUtil.externalToBedrock(snap.jobs()), 14) + "\u00A7r\n"
                + "\u00A77Vote: \u00A7a\u00A7l" + shortHint(TextUtil.externalToBedrock(snap.votes()), 14) + "\u00A7r\n"
                + "\u00A77K/D: \u00A7f\u00A7l" + snap.kills() + " \u00A78/ \u00A7f\u00A7l" + snap.deaths();

        List<BedrockBridge.FormButtonSpec> specs = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        for (MenuButtonConfig btn : config.profileButtons()) {
            if (!btn.isVisibleFor(snap.self())) {
                continue;
            }
            String acc = accentFor(btn.id());
            specs.add(new BedrockBridge.FormButtonSpec(cardLabel(acc, btn.label(), btn.displaySubtitle()), btn.bedrockIcon()));
            actions.add(() -> router.handleButton(viewer, btn, snap));
        }

        appendNavTabs(viewer, specs, actions, snap.self() ? "profile" : "");
        send(viewer, title, content, specs, actions);
    }

    public void showWelcome(Player viewer) {
        String title = config.bedrockMenuTag() + config.string("welcome.bedrock_title", "\u00A7r\u00A7lSELAMAT DATANG");
        String content = "\u00A7b\u00A7l" + config.serverName().toUpperCase(Locale.ROOT)
                + "\u00A7r \u00A78| \u00A7fHalo, \u00A7l" + viewer.getName() + "\u00A7r\u00A7f!\n"
                + "\u00A77Jelajahi peta bumi, bangun tim, klaim wilayah, & buka \u00A7f/cmenu\u00A77 kapan saja.";

        List<BedrockBridge.FormButtonSpec> specs = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        for (MenuButtonConfig btn : config.welcomeButtons()) {
            String acc = accentFor(btn.id());
            specs.add(new BedrockBridge.FormButtonSpec(cardLabel(acc, btn.label(), btn.displaySubtitle()), btn.bedrockIcon()));
            actions.add(() -> router.handleButton(viewer, btn, null));
        }
        specs.add(new BedrockBridge.FormButtonSpec(
                cardLabel(ACC_GREEN, config.string("welcome.exit_label", "Mulai Main"), "Tutup & mulai bermain"),
                "textures/items/emerald"));
        actions.add(() -> {
        });

        appendNavTabs(viewer, specs, actions, "");
        send(viewer, title, content, specs, actions);
    }

    public void showQuickHub(Player viewer) {
        // §1 selects the compact two-column layout in the Bedrock resource pack; older packs fall back to the menu grid.
        String title = config.bedrockMenuTag() + "\u00A71" + config.string("quick_hub.bedrock_title", "\u00A7r\u00A7lMENU CEPAT");
        List<MenuButtonConfig> buttons = config.quickHubButtons();
        String content = "\u00A7b\u00A7l" + config.serverName()
                + "\u00A7r \u00A78| \u00A7fHalo, " + viewer.getName()
                + " \u00A78| \u00A77" + buttons.size() + " pintasan tersedia\n"
                + "\u00A77Perintah lain: \u00A7f/crules \u00A78| \u00A7f/creport \u00A78| \u00A7f/changelog \u00A78| \u00A7f/coords";

        List<BedrockBridge.FormButtonSpec> specs = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        for (MenuButtonConfig btn : buttons) {
            String acc = accentFor(btn.id());
            specs.add(new BedrockBridge.FormButtonSpec(compactCardLabel(acc, btn.label(), btn.displaySubtitle()), btn.bedrockIcon()));
            actions.add(() -> router.handleButton(viewer, btn, null));
        }

        appendNavTabs(viewer, specs, actions, "menu");
        send(viewer, title, content, specs, actions);
    }

    public void showRules(Player viewer) {
        String title = config.bedrockProfileTag() + config.string("rules.bedrock_title", "\u00A7r\u00A7lATURAN SERVER");
        String content = "\u00A7b\u00A7lATURAN " + config.serverName().toUpperCase(Locale.ROOT) + "\u00A7r\n\n"
                + joinBedrock(config.stringList("rules.lines"));

        List<BedrockBridge.FormButtonSpec> specs = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        specs.add(new BedrockBridge.FormButtonSpec(
                rowLabel(ACC_GREEN, config.string("rules.agree_label", "Saya Setuju")),
                "textures/items/emerald"));
        actions.add(() -> router.handleAgreeRules(viewer));
        specs.add(new BedrockBridge.FormButtonSpec(
                rowLabel(ACC_SLATE, config.string("rules.exit_label", "Tutup")),
                "textures/items/paper"));
        actions.add(() -> {
        });

        appendNavTabs(viewer, specs, actions, "");
        send(viewer, title, content, specs, actions);
    }

    public void showVote(Player viewer, String totalVotes) {
        String title = config.bedrockMenuTag() + config.string("vote.bedrock_title", "\u00A7r\u00A7lVOTE SERVER");
        String content = "\u00A7a\u00A7lVOTE HARIAN\u00A7r \u00A78| \u00A77Total Vote Kamu: \u00A7a\u00A7l" + totalVotes + "\u00A7r\n"
                + "\u00A77Pilih situs vote di atas untuk menerima tautan di chat & dapatkan hadiah.";

        List<VoteLinkConfig> links = config.voteLinks();
        String[] cycle = {ACC_GREEN, ACC_BLUE, ACC_AMBER};
        List<BedrockBridge.FormButtonSpec> specs = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        for (int i = 0; i < links.size(); i++) {
            VoteLinkConfig link = links.get(i);
            String acc = cycle[i % cycle.length];
            specs.add(new BedrockBridge.FormButtonSpec(
                    cardLabel(acc, link.label(), link.tooltip().isBlank() ? "Dapatkan tautan vote" : link.tooltip()),
                    "textures/items/nether_star"));
            actions.add(() -> router.sendBedrockLink(viewer, link.url()));
        }

        appendNavTabs(viewer, specs, actions, "");
        send(viewer, title, content, specs, actions);
    }

    public void showChangelog(Player viewer) {
        String title = config.bedrockProfileTag() + config.string("changelog.bedrock_title", "\u00A7r\u00A7lCATATAN PEMBARUAN");
        String content = "\u00A7b\u00A7lPEMBARUAN TERBARU\u00A7r\n\n" + joinBedrock(config.stringList("changelog.lines"));

        List<BedrockBridge.FormButtonSpec> specs = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        specs.add(new BedrockBridge.FormButtonSpec(
                rowLabel(ACC_BLUE, config.string("changelog.discord_label", "Discord")),
                "textures/items/paper"));
        actions.add(() -> router.sendBedrockLink(viewer, config.discordUrl()));
        specs.add(new BedrockBridge.FormButtonSpec(
                rowLabel(ACC_GREEN, config.string("changelog.store_label", "Toko")),
                "textures/items/emerald"));
        actions.add(() -> router.sendBedrockLink(viewer, config.storeUrl()));

        appendNavTabs(viewer, specs, actions, "");
        send(viewer, title, content, specs, actions);
    }

    public void showMap(Player viewer, List<PersonalWaypoint> personalWaypoints) {
        Location loc = viewer.getLocation();
        String worldName = loc.getWorld() == null ? "world" : loc.getWorld().getName();
        String mapUrl = DirectionUtil.buildSquaremapUrl(config, loc);

        String title = config.bedrockMapTag() + config.string("map.bedrock_title", "\u00A7r\u00A7lPETA DUNIA");
        StringBuilder sb = new StringBuilder();
        sb.append("\u00A7a\u00A7lX ").append(loc.getBlockX())
                .append(" \u00A78| \u00A7a\u00A7lY ").append(loc.getBlockY())
                .append(" \u00A78| \u00A7a\u00A7lZ ").append(loc.getBlockZ()).append("\u00A7r ")
                .append("\u00A78| \u00A7f").append(DirectionUtil.formatWorld(worldName))
                .append(" \u00A78| \u00A7b").append(DirectionUtil.shortFacing(loc.getYaw()))
                .append(" \u00A78| \u00A77").append(DirectionUtil.formatBiome(loc));

        if (!personalWaypoints.isEmpty()) {
            sb.append("\n\u00A76Titik (").append(personalWaypoints.size())
                    .append("/").append(config.maxPersonalWaypoints()).append("): \u00A77");
            for (int i = 0; i < personalWaypoints.size(); i++) {
                PersonalWaypoint wp = personalWaypoints.get(i);
                if (i > 0) {
                    sb.append(" \u00A78| \u00A77");
                }
                String dist = wp.world().equals(worldName)
                        ? DirectionUtil.horizontalDistance(loc, wp.x(), wp.z()) + "m"
                        : DirectionUtil.formatWorld(wp.world());
                sb.append("\u00A7f").append(wp.name()).append("\u00A77 (").append(dist).append(")");
            }
        } else if (config.maxPersonalWaypoints() > 0) {
            sb.append("\n\u00A77Belum ada titik pribadi. Pilih \u00A7fSimpan Lokasi\u00A77 untuk mencatat koordinat.");
        }

        List<BedrockBridge.FormButtonSpec> specs = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();

        specs.add(new BedrockBridge.FormButtonSpec(
                cardLabel(ACC_GREEN, "Buka Peta Web", "Tautan Squaremap"),
                "textures/items/map_filled"));
        actions.add(() -> router.sendBedrockLink(viewer, mapUrl));

        specs.add(new BedrockBridge.FormButtonSpec(
                cardLabel(ACC_BLUE, "Bagikan Lokasi", "Salin koordinat ke chat"),
                "textures/items/feather"));
        actions.add(() -> router.sendPrefixed(viewer,
                "<#94A3B8>Salin & kirim jika ingin berbagi:</#94A3B8> <#F1F5F9>" + router.formatShareCoords(viewer) + "</#F1F5F9>"));

        for (WaypointConfig wp : config.serverWaypoints()) {
            String sub = wp.tooltip();
            if (wp.showDistance() && !wp.world().isBlank() && wp.world().equalsIgnoreCase(worldName)) {
                sub = "Jarak " + DirectionUtil.horizontalDistance(loc, wp.x(), wp.z()) + " blok";
            }
            specs.add(new BedrockBridge.FormButtonSpec(
                    cardLabel(accentFor(wp.id()), wp.label(), sub),
                    wp.bedrockIcon()));
            actions.add(() -> router.executePlayerCommand(viewer, wp.command()));
        }

        if (config.maxPersonalWaypoints() > 0) {
            specs.add(new BedrockBridge.FormButtonSpec(
                    cardLabel(ACC_GREEN, "Simpan Lokasi", "Catat titik pribadi"),
                    "textures/items/book_writable"));
            actions.add(() -> router.openAddWaypoint(viewer));
            if (!personalWaypoints.isEmpty()) {
                specs.add(new BedrockBridge.FormButtonSpec(
                        cardLabel(ACC_SLATE, "Kelola Titik", "Hapus titik tersimpan"),
                        "textures/items/paper"));
                actions.add(() -> router.openManageWaypoints(viewer));
            }
        }

        appendNavTabs(viewer, specs, actions, "map");
        send(viewer, title, sb.toString(), specs, actions);
    }

    public void showManageWaypoints(Player viewer, List<PersonalWaypoint> waypoints) {
        String title = config.bedrockProfileTag() + "\u00A7r\u00A7lKELOLA TITIK";
        StringBuilder sb = new StringBuilder("\u00A7b\u00A7lTITIK PRIBADI\u00A7r\n\n\u00A77Pilih titik di sebelah kanan untuk menghapusnya.\n\u00A78(Hanya catatan jarak, tanpa teleport gratis.)");
        for (PersonalWaypoint wp : waypoints) {
            sb.append("\n\u00A78• \u00A7f").append(wp.name())
                    .append(" \u00A77X ").append(wp.x()).append(", Z ").append(wp.z());
        }

        List<BedrockBridge.FormButtonSpec> specs = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        for (int i = 0; i < waypoints.size(); i++) {
            final int idx = i;
            PersonalWaypoint wp = waypoints.get(i);
            specs.add(new BedrockBridge.FormButtonSpec(
                    rowLabel(ACC_AMBER, "Hapus: " + wp.name()),
                    "textures/items/paper"));
            actions.add(() -> router.deleteWaypoint(viewer, idx));
        }
        specs.add(new BedrockBridge.FormButtonSpec(rowLabel(ACC_BLUE, "Kembali ke Peta"), "textures/items/map_filled"));
        actions.add(() -> router.openMap(viewer));

        appendNavTabs(viewer, specs, actions, "map");
        send(viewer, title, sb.toString(), specs, actions);
    }

    public void showPayForm(Player viewer, String targetName) {
        bridge.sendInputForm(
                viewer,
                config.bedrockFormTag() + "\u00A7r\u00A7lKIRIM SALDO",
                "\u00A77Kirim saldo uang ke \u00A7f\u00A7l" + targetName,
                "Nominal (angka positif)",
                "Contoh: 500",
                "",
                value -> router.submitPay(viewer, targetName, value)
        );
    }

    public void showMessageForm(Player viewer, String targetName) {
        bridge.sendInputForm(
                viewer,
                config.bedrockFormTag() + "\u00A7r\u00A7lKIRIM PESAN",
                "\u00A77Pesan pribadi untuk \u00A7f\u00A7l" + targetName,
                "Isi pesan",
                "Tulis pesanmu di sini...",
                "",
                value -> router.submitMessage(viewer, targetName, value)
        );
    }

    public void showAddWaypointForm(Player viewer) {
        Location loc = viewer.getLocation();
        bridge.sendInputForm(
                viewer,
                config.bedrockFormTag() + "\u00A7r\u00A7lSIMPAN LOKASI",
                "\u00A77X " + loc.getBlockX() + ", Y " + loc.getBlockY() + ", Z " + loc.getBlockZ() + " (tanpa teleport gratis)",
                "Nama lokasi",
                "Contoh: Rumah Utama",
                "",
                value -> router.submitAddWaypoint(viewer, value)
        );
    }

    public void showSettingsForm(Player viewer, PlayerDataStore.PlayerSettings settings) {
        String title = config.bedrockFormTag() + config.string("settings.bedrock_title", "\u00A7r\u00A7lPENGATURAN UI");
        String info = "\u00A77Sesuaikan preferensi tampilan, suara, dan privasi \u00A7fCelestiaUI\u00A77:";
        List<BedrockBridge.ToggleSpec> toggles = List.of(
                new BedrockBridge.ToggleSpec("Bilah Koordinat (/coords)", settings.coords()),
                new BedrockBridge.ToggleSpec("Efek Suara UI", settings.sound()),
                new BedrockBridge.ToggleSpec("Izinkan Pemain Lain Inspect Profil", settings.allowInspect()),
                new BedrockBridge.ToggleSpec("Izinkan Pintasan TPA dari Profil", settings.allowTpaShortcut())
        );
        bridge.sendToggleForm(viewer, title, info, toggles, values -> {
            if (values.length == 4) {
                router.applySettings(viewer, values[0], values[1], values[2], values[3]);
            }
        });
    }

    public void showTpaConfirm(Player viewer, String targetName) {
        // Compact isolated modal (§b§c§e§k) without nav tabs; leaves global popup_dialog.json untouched.
        String title = config.bedrockConfirmTag() + "\u00A7r\u00A7lKONFIRMASI TPA";
        String content = "\u00A7fKirim permintaan teleport ke \u00A7b\u00A7l" + targetName
                + "\u00A7r\u00A7f?\n\u00A77Pemain harus menyetujui permintaanmu terlebih dahulu.";
        List<BedrockBridge.FormButtonSpec> specs = List.of(
                new BedrockBridge.FormButtonSpec(rowLabel(ACC_GREEN, "Ya, Kirim"), ""),
                new BedrockBridge.FormButtonSpec(rowLabel(ACC_SLATE, "Batal"), "")
        );
        bridge.sendSimpleForm(viewer, title, content, specs, idx -> {
            if (idx == 0) {
                router.submitTpa(viewer, targetName);
            }
        });
    }

    public void showGuideMenu(Player viewer, List<GuideTopicConfig> topics) {
        String title = config.bedrockMenuTag() + config.string("guide.bedrock_title", "\u00A7r\u00A7lPANDUAN SERVER");
        String content = "\u00A7b\u00A7lPANDUAN " + config.serverName().toUpperCase(Locale.ROOT)
                + "\u00A7r \u00A78| \u00A77" + topics.size() + " topik\n"
                + "\u00A77Pilih kartu topik di atas untuk membaca ringkasan cara bermain.";

        String[] cycle = {ACC_GREEN, ACC_BLUE, ACC_AMBER, ACC_SLATE};
        List<BedrockBridge.FormButtonSpec> specs = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        for (int i = 0; i < topics.size(); i++) {
            final int idx = i;
            GuideTopicConfig topic = topics.get(i);
            specs.add(new BedrockBridge.FormButtonSpec(
                    cardLabel(cycle[i % cycle.length], topic.label(), topic.tooltip()),
                    topic.bedrockIcon()));
            actions.add(() -> router.openGuideTopic(viewer, idx));
        }

        appendNavTabs(viewer, specs, actions, "");
        send(viewer, title, content, specs, actions);
    }

    public void showGuideTopic(Player viewer, GuideTopicConfig topic) {
        String title = config.bedrockProfileTag() + "\u00A7r\u00A7l" + TextUtil.plain(topic.title()).toUpperCase(Locale.ROOT);
        StringBuilder sb = new StringBuilder();
        sb.append(TextUtil.mmToBedrock(topic.title())).append("\n");
        String safePlayer = TextUtil.escapeTags(viewer.getName());
        for (String line : topic.lines()) {
            sb.append('\n').append(TextUtil.mmToBedrock(
                    line.replace("{player}", safePlayer)
                            .replace("{server_name}", config.serverName())));
        }

        List<BedrockBridge.FormButtonSpec> specs = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        boolean hasAction = !topic.actionLabel().isBlank()
                && !topic.actionType().equalsIgnoreCase("none")
                && !topic.actionCommand().isBlank();
        if (hasAction) {
            specs.add(new BedrockBridge.FormButtonSpec(
                    rowLabel(ACC_GREEN, topic.actionLabel()),
                    "textures/items/emerald"));
            actions.add(() -> router.executeSimpleAction(viewer, topic.actionType(), topic.actionCommand()));
        }
        specs.add(new BedrockBridge.FormButtonSpec(rowLabel(ACC_BLUE, "Kembali ke Panduan"), "textures/items/book_normal"));
        actions.add(() -> router.openGuide(viewer));

        appendNavTabs(viewer, specs, actions, "");
        send(viewer, title, sb.toString(), specs, actions);
    }

    public void showTeleportHub(Player viewer) {
        String title = config.bedrockMenuTag() + config.string("teleport.bedrock_title", "\u00A7r\u00A7lHUB TELEPORT");
        String content = "\u00A7b\u00A7lNAVIGASI & TPA\u00A7r\n"
                + "\u00A77Pilih tujuan teleport cepat atau ketik \u00A7f/ctpa <nama>\u00A77 untuk langsung TPA.";

        List<BedrockBridge.FormButtonSpec> specs = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();

        specs.add(new BedrockBridge.FormButtonSpec(
                cardLabel(ACC_BLUE, "Minta TPA", "Pilih pemain online"),
                "textures/items/ender_pearl"));
        actions.add(() -> router.openTpaPlayerList(viewer, 0));

        specs.add(new BedrockBridge.FormButtonSpec(
                cardLabel(ACC_GREEN, "Terima TPA", "Setujui permintaan"),
                "textures/items/emerald"));
        actions.add(() -> router.executePlayerCommand(viewer, config.string("teleport.accept_command", "tpaccept")));

        specs.add(new BedrockBridge.FormButtonSpec(
                cardLabel(ACC_AMBER, "Tolak TPA", "Tolak permintaan"),
                "textures/items/redstone_dust"));
        actions.add(() -> router.executePlayerCommand(viewer, config.string("teleport.deny_command", "tpdeny")));

        for (MenuButtonConfig btn : config.teleportShortcuts()) {
            specs.add(new BedrockBridge.FormButtonSpec(
                    cardLabel(accentFor(btn.id()), btn.label(), btn.displaySubtitle()),
                    btn.bedrockIcon()));
            actions.add(() -> router.handleButton(viewer, btn, null));
        }

        appendNavTabs(viewer, specs, actions, "");
        send(viewer, title, content, specs, actions);
    }

    public void showTpaPlayerList(Player viewer, List<String> names, int page, int totalPages, int totalOnline) {
        String title = config.bedrockProfileTag() + "\u00A7r\u00A7lPILIH PEMAIN TPA";
        String content = "\u00A7b\u00A7lPEMAIN ONLINE\u00A7r\n"
                + "\u00A77Tersedia: \u00A7f" + totalOnline + " \u00A78| \u00A77Halaman \u00A7b" + (page + 1) + "\u00A77/\u00A7f" + totalPages + "\n\n"
                + (names.isEmpty()
                ? "\u00A77Tidak ada pemain online lain yang bisa dikirimi TPA saat ini."
                : "\u00A77Ketuk nama pemain di sebelah kanan untuk membuka konfirmasi TPA.");

        List<BedrockBridge.FormButtonSpec> specs = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        for (String name : names) {
            specs.add(new BedrockBridge.FormButtonSpec(rowLabel(ACC_SLATE, name), "textures/items/name_tag"));
            actions.add(() -> router.openTpaDirect(viewer, name));
        }
        if (page > 0) {
            specs.add(new BedrockBridge.FormButtonSpec(rowLabel(ACC_BLUE, "« Sebelumnya"), "textures/items/paper"));
            actions.add(() -> router.openTpaPlayerList(viewer, page - 1));
        }
        if (page + 1 < totalPages) {
            specs.add(new BedrockBridge.FormButtonSpec(rowLabel(ACC_BLUE, "Berikutnya »"), "textures/items/paper"));
            actions.add(() -> router.openTpaPlayerList(viewer, page + 1));
        }
        specs.add(new BedrockBridge.FormButtonSpec(rowLabel(ACC_SLATE, "Kembali"), "textures/items/compass_item"));
        actions.add(() -> router.openTeleportHub(viewer));

        appendNavTabs(viewer, specs, actions, "");
        send(viewer, title, content, specs, actions);
    }

    public void showReportForm(Player viewer, List<String> categories, int defaultIdx, String prefillTarget) {
        String title = config.bedrockFormTag() + config.string("report.bedrock_title", "\u00A7r\u00A7lLAPORAN & BUG");
        String info = "\u00A77Isi laporan dengan jelas dan jujur. Laporan palsu dapat dikenai sanksi.";
        bridge.sendReportForm(viewer, title, info, categories, defaultIdx, prefillTarget,
                (catIdx, target, detail) -> router.submitReport(viewer, catIdx, target, detail));
    }

    public void showTop(Player viewer, LeaderboardSnapshot snap, List<LeaderboardConfig> boards, int activeIndex) {
        String title = config.bedrockProfileTag() + config.string("top.bedrock_title", "\u00A7r\u00A7lPAPAN PERINGKAT");
        StringBuilder sb = new StringBuilder();
        sb.append(TextUtil.mmToBedrock(snap.board().title())).append("\u00A7r\n");
        for (LeaderboardSnapshot.Row row : snap.rows()) {
            String medal = switch (row.rank()) {
                case 1 -> "\u00A7e\u00A7l#1\u00A7r ";
                case 2 -> "\u00A7f\u00A7l#2\u00A7r ";
                case 3 -> "\u00A76\u00A7l#3\u00A7r ";
                default -> "\u00A77#" + row.rank() + " ";
            };
            sb.append('\n').append(medal)
                    .append("\u00A7f").append(TextUtil.externalToBedrock(row.name()))
                    .append(" \u00A78— \u00A7a").append(TextUtil.externalToBedrock(row.value()));
        }
        String selfRankDisplay = snap.selfRank().equals("-") || snap.selfRank().isBlank() || snap.selfRank().startsWith("#")
                ? snap.selfRank() : "#" + snap.selfRank();
        sb.append("\n\n\u00A77Posisimu: \u00A7b").append(TextUtil.externalToBedrock(selfRankDisplay))
                .append(" \u00A78| \u00A7f").append(TextUtil.externalToBedrock(snap.selfValue()));
        if (!snap.hasAnyData()) {
            String hint = config.string("top.empty_hint",
                    "<#94A3B8>Belum ada data peringkat (pasang ajLeaderboards atau atur placeholder di config.yml).</#94A3B8>");
            if (!hint.isBlank()) {
                sb.append("\n\n").append(TextUtil.mmToBedrock(hint));
            }
        }

        List<BedrockBridge.FormButtonSpec> specs = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        for (int i = 0; i < boards.size(); i++) {
            final int idx = i;
            LeaderboardConfig b = boards.get(i);
            boolean active = (i == activeIndex);
            String acc = active ? ACC_AMBER : accentFor(b.id());
            String prefix = active ? "▸ " : "";
            specs.add(new BedrockBridge.FormButtonSpec(rowLabel(acc, prefix + TextUtil.plain(b.label())), b.bedrockIcon()));
            actions.add(() -> router.openTop(viewer, idx));
        }

        specs.add(new BedrockBridge.FormButtonSpec(rowLabel(ACC_SLATE, "GUI Lengkap (/leaderboards)"), "textures/items/book_normal"));
        actions.add(() -> router.executePlayerCommand(viewer, "leaderboards"));
        appendNavTabs(viewer, specs, actions, "");
        send(viewer, title, sb.toString(), specs, actions);
    }

    public void showEarthRtp(Player viewer, List<EarthRtpDestination> dests) {
        String title = config.bedrockMenuTag() + config.string("earth_rtp.bedrock_title", "\u00A7r\u00A7lEARTH RTP");
        String content = "\u00A7fEarth World \u00A78(24.000 x 12.000) \u00A77| Cooldown 1m per lokasi\n"
                + "\u00A77Pilih benua, dimensi lain, atau buka GUI \u00A7e/earthrtp \u00A77/ \u00A7e/rtp";

        List<BedrockBridge.FormButtonSpec> specs = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        for (EarthRtpDestination dest : dests) {
            String rem = router.earthRtpCooldownRemaining(viewer, dest);
            String acc = bedrockAccentFor(dest.accent());
            String sub = rem.isEmpty() ? dest.subtitle() : ("Cooldown " + rem);
            specs.add(new BedrockBridge.FormButtonSpec(cardLabel(acc, dest.label(), sub), dest.bedrockIcon()));
            actions.add(() -> router.executeEarthRtp(viewer, dest));
        }
        appendNavTabs(viewer, specs, actions, "");
        send(viewer, title, content, specs, actions);
    }

    private static String bedrockAccentFor(String raw) {
        if (raw == null) {
            return ACC_SLATE;
        }
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "amber", "brass" -> ACC_AMBER;
            case "green", "earth" -> ACC_GREEN;
            case "blue" -> ACC_BLUE;
            default -> ACC_SLATE;
        };
    }

    public void showRanks(Player viewer, String currentRank, List<RankTierConfig> tiers) {
        String title = config.bedrockMenuTag() + config.string("rank.bedrock_title", "\u00A7r\u00A7lDAFTAR RANK");
        String content = "\u00A77Rank Aktifmu: " + TextUtil.externalToBedrock(currentRank) + "\u00A7r\n"
                + "\u00A77Beli rank permanen di \u00A7e/coinshopranks \u00A78| \u00A77Beli Coins di \u00A7b/store";

        List<BedrockBridge.FormButtonSpec> specs = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        for (int i = 0; i < tiers.size(); i++) {
            final int idx = i;
            RankTierConfig tier = tiers.get(i);
            String acc = rankAccentFor(tier.id(), i);
            String sub = !tier.price().isBlank() ? tier.price() : tier.summary();
            specs.add(new BedrockBridge.FormButtonSpec(cardLabel(acc, tier.name(), sub), tier.bedrockIcon()));
            actions.add(() -> router.openRankDetail(viewer, idx));
        }
        String store = config.storeUrl();
        if (config.bool("rank.show_store_button", false) && !store.isBlank()) {
            specs.add(new BedrockBridge.FormButtonSpec(
                    cardLabel(ACC_GREEN, "Buka Toko Web", "Dapatkan tautan toko"),
                    "textures/items/emerald"));
            actions.add(() -> router.sendBedrockLink(viewer, store));
        }

        appendNavTabs(viewer, specs, actions, "");
        send(viewer, title, content, specs, actions);
    }

    public void showRankDetail(Player viewer, String currentRank, RankTierConfig tier) {
        String title = config.bedrockProfileTag() + "\u00A7r\u00A7lRANK " + TextUtil.plain(tier.name()).toUpperCase(Locale.ROOT);
        StringBuilder sb = new StringBuilder();
        sb.append(TextUtil.mmToBedrock(tier.badge()));
        if (!tier.price().isBlank()) {
            sb.append(" \u00A78— \u00A7a").append(TextUtil.plain(tier.price()));
        }
        sb.append("\n\u00A77Rank Aktifmu: ").append(TextUtil.externalToBedrock(currentRank));
        sb.append("\n\n\u00A76\u00A7lKEUNTUNGAN\u00A7r");
        for (String perk : tier.perks()) {
            sb.append("\n\u00A7a✓ \u00A7f").append(TextUtil.mmToBedrock(perk));
        }

        List<BedrockBridge.FormButtonSpec> specs = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        boolean hasAction = !tier.actionLabel().isBlank()
                && !tier.actionType().equalsIgnoreCase("none")
                && !tier.actionValue().isBlank();
        if (hasAction) {
            specs.add(new BedrockBridge.FormButtonSpec(rowLabel(ACC_GREEN, tier.actionLabel()), "textures/items/emerald"));
            actions.add(() -> router.executeSimpleAction(viewer, tier.actionType(), tier.actionValue()));
            if (!tier.actionValue().equalsIgnoreCase("store")) {
                specs.add(new BedrockBridge.FormButtonSpec(rowLabel(ACC_BLUE, "Beli Coins (/store)"), "textures/items/gold_ingot"));
                actions.add(() -> router.executePlayerCommand(viewer, "store"));
            }
        }
        specs.add(new BedrockBridge.FormButtonSpec(rowLabel(ACC_SLATE, "Kembali ke Rank"), "textures/items/nether_star"));
        actions.add(() -> router.openRanks(viewer));

        appendNavTabs(viewer, specs, actions, "");
        send(viewer, title, sb.toString(), specs, actions);
    }

    /**
     * Always appends 4 trailing nav-tab buttons so ui/server_form.json can slice them
     * cleanly out of the card grid via (#form_button_length - 4) and display them as
     * clickable pill tabs in the top-right header.
     */
    private void appendNavTabs(
            Player viewer,
            List<BedrockBridge.FormButtonSpec> specs,
            List<Runnable> actions,
            String activeKey
    ) {
        String[][] tabs = {
                {"menu", "Menu"},
                {"profile", "Profil"},
                {"map", "Peta"},
                {"settings", "Atur"}
        };
        for (String[] tab : tabs) {
            final String key = tab[0];
            boolean active = key.equals(activeKey);
            String lbl = active
                    ? TAB_ACT + "\u00A7r\u00A7f\u00A7l" + tab[1]
                    : TAB_TAG + "\u00A7r\u00A77" + tab[1];
            specs.add(new BedrockBridge.FormButtonSpec(lbl, ""));
            actions.add(() -> router.executeSimpleAction(viewer, "open_module", key));
        }
    }

    private void send(
            Player viewer,
            String title,
            String content,
            List<BedrockBridge.FormButtonSpec> specs,
            List<Runnable> actions
    ) {
        bridge.sendSimpleForm(viewer, title, content, specs, idx -> {
            if (idx >= 0 && idx < actions.size()) {
                actions.get(idx).run();
            }
        });
    }

    private static String accentFor(String id) {
        if (id == null) {
            return ACC_SLATE;
        }
        return switch (id.toLowerCase(Locale.ROOT)) {
            // Reserve the warm accent for Earth RTP; other pages use restrained neutral/green/blue states
            case "rtp", "earthrtp", "earth_rtp" -> ACC_AMBER;
            case "skills", "shop", "rewards", "guide", "home", "start", "money", "levels", "vote", "pay" -> ACC_GREEN;
            case "map", "quests", "crates", "team", "team_info", "team_home", "top", "discord", "votes", "kits", "tags", "tpa" -> ACC_BLUE;
            default -> ACC_SLATE;
        };
    }

    private static String rankAccentFor(String id, int index) {
        if (id != null) {
            return switch (id.toLowerCase(Locale.ROOT)) {
                case "member", "default", "duke" -> ACC_SLATE;
                case "king" -> ACC_AMBER;
                case "lord" -> ACC_GREEN;
                case "knight", "paladin" -> ACC_BLUE;
                default -> new String[]{ACC_SLATE, ACC_BLUE, ACC_GREEN, ACC_SLATE}[index % 4];
            };
        }
        return new String[]{ACC_SLATE, ACC_BLUE, ACC_GREEN, ACC_SLATE}[index % 4];
    }

    private static String cardLabel(String accent, String title, String subtitle) {
        // Ore UI Dark: bright neutral titles on standard cards; keep warm gold for Earth RTP accents
        String color = ACC_AMBER.equals(accent) ? "\u00A76\u00A7l" : "\u00A7f\u00A7l";
        String cleanTitle = shortHint(TextUtil.plain(title == null ? "" : title).trim(), 16);
        String cleanSub = shortHint(subtitle, 15);
        if (cleanSub.isEmpty()) {
            return accent + "\u00A7r" + color + cleanTitle;
        }
        return accent + "\u00A7r" + color + cleanTitle + "\n\u00A7r\u00A77" + cleanSub;
    }

    private static String compactCardLabel(String accent, String title, String subtitle) {
        String color = ACC_AMBER.equals(accent) ? "\u00A76\u00A7l" : "\u00A7f\u00A7l";
        String cleanTitle = TextUtil.plain(title == null ? "" : title).trim();
        if (cleanTitle.length() > 16) {
            cleanTitle = shortHint(cleanTitle, 16);
        }
        String cleanSub = shortHint(subtitle, 15);
        if (cleanSub.isEmpty()) {
            return accent + "\u00A7r" + color + cleanTitle;
        }
        return accent + "\u00A7r" + color + cleanTitle + "\n\u00A7r\u00A77" + cleanSub;
    }

    private static String rowLabel(String accent, String title) {
        String color = ACC_AMBER.equals(accent) ? "\u00A76\u00A7l" : "\u00A7f";
        return accent + "\u00A7r" + color + TextUtil.plain(title == null ? "" : title).trim();
    }

    private static String shortHint(String raw, int maxLen) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String s = TextUtil.plain(raw)
                .replaceAll("\\s*\\(/[^)]*\\)", "")
                .replaceFirst("(?i)^(Buka|Lihat|Mulai|Kelola|Kembali ke|Pilih|Gabung|Panduan)\\s+", "")
                .trim();
        if (s.isEmpty()) {
            s = TextUtil.plain(raw).trim();
        }
        if (s.length() > 1) {
            s = Character.toUpperCase(s.charAt(0)) + s.substring(1);
        }
        if (s.length() <= maxLen) {
            return s;
        }
        int cut = s.lastIndexOf(' ', maxLen - 1);
        if (cut < maxLen / 2) {
            cut = maxLen - 1;
        }
        return s.substring(0, cut).trim() + "…";
    }

    private static String joinBedrock(List<String> lines) {
        StringBuilder sb = new StringBuilder();
        for (String line : lines) {
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(TextUtil.mmToBedrock(line));
        }
        return sb.toString();
    }
}
