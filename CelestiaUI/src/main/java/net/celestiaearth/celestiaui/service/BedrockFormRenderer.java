package net.celestiaearth.celestiaui.service;

import net.celestiaearth.celestiaui.config.ConfigManager;
import net.celestiaearth.celestiaui.config.MenuButtonConfig;
import net.celestiaearth.celestiaui.config.PersonalWaypoint;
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

/**
 * Renders Bedrock Edition forms via the isolated BedrockBridge (Floodgate/Cumulus).
 * Invisible title tags (§b§c§e§p and §b§c§e§m) gate the companion ui/server_form.json
 * skin so other plugins' forms remain untouched.
 */
public final class BedrockFormRenderer {
    private final ConfigManager config;
    private final BedrockBridge bridge;
    private final UIRouter router;

    public BedrockFormRenderer(ConfigManager config, BedrockBridge bridge, UIRouter router) {
        this.config = config;
        this.bridge = bridge;
        this.router = router;
    }

    public void showProfile(Player viewer, ProfileSnapshot snap) {
        String title = config.bedrockProfileTag() + config.string("profile.bedrock_title", "\u00A7r\u00A7lPASPOR PEMAIN");
        String status = snap.online() ? "\u00A7a● Online" : "\u00A77○ Offline";
        String rank = TextUtil.externalToBedrock(snap.rank());
        String tag = snap.tag().isBlank() ? "" : " " + TextUtil.externalToBedrock(snap.tag());
        String badge = snap.levelBadge().isBlank() ? "" : " " + TextUtil.externalToBedrock(snap.levelBadge());

        String content = rank + " \u00A7f\u00A7l" + snap.name() + "\u00A7r" + tag + badge + "\n"
                + status + " \u00A78◇ \u00A77Waktu Main: \u00A7f" + snap.playtime() + "\n"
                + "\u00A7e◇ ── EKONOMI & WILAYAH ── ◇\n"
                + "\u00A77Saldo Uang: \u00A7a" + TextUtil.externalToBedrock(snap.money()) + "\n"
                + "\u00A77Koin: \u00A7b" + TextUtil.externalToBedrock(snap.coins()) + "\n"
                + "\u00A77Tim: \u00A7f" + TextUtil.externalToBedrock(snap.team()) + "\n"
                + "\u00A77Blok Klaim: \u00A7f" + TextUtil.externalToBedrock(snap.claimBlocks()) + "\n"
                + "\u00A7e◇ ─────── PROGRES ─────── ◇\n"
                + "\u00A77Daya Keahlian: \u00A7b" + TextUtil.externalToBedrock(snap.auraPower()) + "\n"
                + "\u00A77Pekerjaan: \u00A7f" + TextUtil.externalToBedrock(snap.jobs()) + "\n"
                + "\u00A77Total Vote: \u00A7a" + TextUtil.externalToBedrock(snap.votes()) + "\n"
                + "\u00A77Kill / Death: \u00A7f" + snap.kills() + " \u00A77/ \u00A7f" + snap.deaths();

        List<MenuButtonConfig> visible = new ArrayList<>();
        List<BedrockBridge.FormButtonSpec> specs = new ArrayList<>();
        for (MenuButtonConfig btn : config.profileButtons()) {
            if (!btn.isVisibleFor(snap.self())) {
                continue;
            }
            visible.add(btn);
            specs.add(new BedrockBridge.FormButtonSpec(TextUtil.plain(btn.label()), btn.bedrockIcon()));
        }

        bridge.sendSimpleForm(viewer, title, content, specs, idx -> {
            if (idx >= 0 && idx < visible.size()) {
                router.handleButton(viewer, visible.get(idx), snap);
            }
        });
    }

    public void showWelcome(Player viewer) {
        String title = config.bedrockMenuTag() + config.string("welcome.bedrock_title", "\u00A7r\u00A7lSELAMAT DATANG");
        StringBuilder sb = new StringBuilder();
        for (String line : config.stringList("welcome.lines")) {
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(TextUtil.mmToBedrock(line.replace("{player}", viewer.getName())));
        }

        List<MenuButtonConfig> buttons = config.welcomeButtons();
        List<BedrockBridge.FormButtonSpec> specs = new ArrayList<>();
        for (MenuButtonConfig btn : buttons) {
            specs.add(new BedrockBridge.FormButtonSpec(TextUtil.plain(btn.label()), btn.bedrockIcon()));
        }
        specs.add(new BedrockBridge.FormButtonSpec(TextUtil.plain(config.string("welcome.exit_label", "Mulai Main")), ""));

        bridge.sendSimpleForm(viewer, title, sb.toString(), specs, idx -> {
            if (idx >= 0 && idx < buttons.size()) {
                router.handleButton(viewer, buttons.get(idx), null);
            }
        });
    }

    public void showQuickHub(Player viewer) {
        String title = config.bedrockMenuTag() + config.string("quick_hub.bedrock_title", "\u00A7r\u00A7lMENU CEPAT");
        List<String> leftLines = config.stringList("quick_hub.bedrock_left_lines");
        String content;
        if (!leftLines.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            String safePlayer = TextUtil.escapeTags(viewer.getName());
            for (String line : leftLines) {
                if (sb.length() > 0) {
                    sb.append('\n');
                }
                sb.append(TextUtil.mmToBedrock(line.replace("{player}", safePlayer)));
            }
            content = sb.toString();
        } else {
            content = TextUtil.mmToBedrock(config.string("quick_hub.subtitle", ""));
        }

        List<MenuButtonConfig> buttons = config.quickHubButtons();
        List<BedrockBridge.FormButtonSpec> specs = new ArrayList<>();
        for (MenuButtonConfig btn : buttons) {
            specs.add(new BedrockBridge.FormButtonSpec(TextUtil.plain(btn.label()), btn.bedrockIcon()));
        }

        bridge.sendSimpleForm(viewer, title, content, specs, idx -> {
            if (idx >= 0 && idx < buttons.size()) {
                router.handleButton(viewer, buttons.get(idx), null);
            }
        });
    }

    public void showRules(Player viewer) {
        String title = config.bedrockMenuTag() + config.string("rules.bedrock_title", "\u00A7r\u00A7lATURAN SERVER");
        String content = joinBedrock(config.stringList("rules.lines"));
        List<BedrockBridge.FormButtonSpec> specs = List.of(
                new BedrockBridge.FormButtonSpec(TextUtil.plain(config.string("rules.agree_label", "Saya Setuju")), "textures/items/emerald"),
                new BedrockBridge.FormButtonSpec(TextUtil.plain(config.string("rules.exit_label", "Tutup")), "textures/items/paper")
        );
        bridge.sendSimpleForm(viewer, title, content, specs, idx -> {
            if (idx == 0) {
                router.handleAgreeRules(viewer);
            }
        });
    }

    public void showVote(Player viewer, String totalVotes) {
        String title = config.bedrockMenuTag() + config.string("vote.bedrock_title", "\u00A7r\u00A7lVOTE SERVER");
        StringBuilder sb = new StringBuilder();
        for (String line : config.stringList("vote.lines")) {
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(TextUtil.mmToBedrock(line.replace("{votes}", totalVotes)));
        }

        List<VoteLinkConfig> links = config.voteLinks();
        List<BedrockBridge.FormButtonSpec> specs = new ArrayList<>();
        for (VoteLinkConfig link : links) {
            specs.add(new BedrockBridge.FormButtonSpec(link.label(), "textures/items/nether_star"));
        }
        bridge.sendSimpleForm(viewer, title, sb.toString(), specs, idx -> {
            if (idx >= 0 && idx < links.size()) {
                router.sendBedrockLink(viewer, links.get(idx).url());
            }
        });
    }

    public void showChangelog(Player viewer) {
        String title = config.bedrockMenuTag() + config.string("changelog.bedrock_title", "\u00A7r\u00A7lCATATAN PEMBARUAN");
        String content = joinBedrock(config.stringList("changelog.lines"));
        List<BedrockBridge.FormButtonSpec> specs = List.of(
                new BedrockBridge.FormButtonSpec(TextUtil.plain(config.string("changelog.discord_label", "Discord")), "textures/items/paper"),
                new BedrockBridge.FormButtonSpec(TextUtil.plain(config.string("changelog.store_label", "Toko")), "textures/items/emerald")
        );
        bridge.sendSimpleForm(viewer, title, content, specs, idx -> {
            if (idx == 0) {
                router.sendBedrockLink(viewer, config.discordUrl());
            } else if (idx == 1) {
                router.sendBedrockLink(viewer, config.storeUrl());
            }
        });
    }

    public void showMap(Player viewer, List<PersonalWaypoint> personalWaypoints) {
        Location loc = viewer.getLocation();
        String worldName = loc.getWorld() == null ? "world" : loc.getWorld().getName();
        String mapUrl = DirectionUtil.buildSquaremapUrl(config, loc);

        String title = config.bedrockMapTag() + config.string("map.bedrock_title", "\u00A7r\u00A7lPETA DUNIA");
        StringBuilder sb = new StringBuilder();
        sb.append("\u00A7e◇ ── POSISI SAAT INI ── ◇\n")
                .append("\u00A77Koordinat: \u00A7f\u00A7lX ").append(loc.getBlockX())
                .append(" · Y ").append(loc.getBlockY())
                .append(" · Z ").append(loc.getBlockZ()).append("\u00A7r\n")
                .append("\u00A77Dunia: \u00A7f").append(DirectionUtil.formatWorld(worldName)).append("\n")
                .append("\u00A77Arah: \u00A7b").append(DirectionUtil.shortFacing(loc.getYaw()))
                .append(" (").append(DirectionUtil.fullFacing(loc.getYaw())).append(")\n")
                .append("\u00A77Bioma: \u00A7a").append(DirectionUtil.formatBiome(loc));

        if (!personalWaypoints.isEmpty()) {
            sb.append("\n\u00A7e◇ ── TITIK PRIBADI (").append(personalWaypoints.size())
                    .append("/").append(config.maxPersonalWaypoints()).append(") ── ◇");
            for (PersonalWaypoint wp : personalWaypoints) {
                String dist = wp.world().equals(worldName)
                        ? " (" + DirectionUtil.horizontalDistance(loc, wp.x(), wp.z()) + " blok)"
                        : " (" + DirectionUtil.formatWorld(wp.world()) + ")";
                sb.append("\n\u00A7b• \u00A7f").append(wp.name())
                        .append(" \u00A77X ").append(wp.x()).append(", Y ").append(wp.y()).append(", Z ").append(wp.z())
                        .append(dist);
            }
        }

        List<BedrockBridge.FormButtonSpec> specs = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();

        specs.add(new BedrockBridge.FormButtonSpec("Buka Peta Web", "textures/items/map_filled"));
        actions.add(() -> router.sendBedrockLink(viewer, mapUrl));

        specs.add(new BedrockBridge.FormButtonSpec("Bagikan Koordinat", "textures/items/feather"));
        actions.add(() -> router.sendPrefixed(viewer,
                "<#90BFB1>Salin & kirim jika ingin berbagi:</#90BFB1> <#F3ECDC>" + router.formatShareCoords(viewer) + "</#F3ECDC>"));

        for (WaypointConfig wp : config.serverWaypoints()) {
            String label = TextUtil.plain(wp.label());
            if (wp.showDistance() && !wp.world().isBlank() && wp.world().equalsIgnoreCase(worldName)) {
                label = label + " (" + DirectionUtil.horizontalDistance(loc, wp.x(), wp.z()) + "m)";
            }
            specs.add(new BedrockBridge.FormButtonSpec(label, wp.bedrockIcon()));
            actions.add(() -> router.executePlayerCommand(viewer, wp.command()));
        }

        if (config.maxPersonalWaypoints() > 0) {
            specs.add(new BedrockBridge.FormButtonSpec("Simpan Lokasi Ini", "textures/items/book_writable"));
            actions.add(() -> router.openAddWaypoint(viewer));
            if (!personalWaypoints.isEmpty()) {
                specs.add(new BedrockBridge.FormButtonSpec("Hapus Titik Pribadi", "textures/items/paper"));
                actions.add(() -> router.openManageWaypoints(viewer));
            }
        }

        bridge.sendSimpleForm(viewer, title, sb.toString(), specs, idx -> {
            if (idx >= 0 && idx < actions.size()) {
                actions.get(idx).run();
            }
        });
    }

    public void showManageWaypoints(Player viewer, List<PersonalWaypoint> waypoints) {
        String title = config.bedrockMapTag() + "\u00A7r\u00A7lKELOLA TITIK PRIBADI";
        List<BedrockBridge.FormButtonSpec> specs = new ArrayList<>();
        for (PersonalWaypoint wp : waypoints) {
            specs.add(new BedrockBridge.FormButtonSpec(
                    "Hapus: " + wp.name() + " (X " + wp.x() + ", Z " + wp.z() + ")",
                    "textures/items/paper"));
        }
        bridge.sendSimpleForm(viewer, title, "\u00A77Pilih titik lokasi pribadi untuk dihapus:", specs, idx -> {
            if (idx >= 0 && idx < waypoints.size()) {
                router.deleteWaypoint(viewer, idx);
            }
        });
    }

    public void showPayForm(Player viewer, String targetName) {
        bridge.sendInputForm(
                viewer,
                config.bedrockFormTag() + "\u00A7r\u00A7lKIRIM SALDO",
                "\u00A77Kirim saldo uang ke \u00A7f" + targetName,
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
                "\u00A77Pesan pribadi untuk \u00A7f" + targetName,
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
                new BedrockBridge.ToggleSpec("Efek Suara Atlas", settings.sound()),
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
        // Routed through isolated ui/server_form.json confirm tag (§b§c§e§k) so
        // Bedrock's global popup_dialog.json (system popups) remains untouched.
        String title = config.bedrockConfirmTag() + "\u00A7r\u00A7lKONFIRMASI TPA";
        String content = "\u00A7fKirim permintaan teleport ke \u00A7b\u00A7l" + targetName
                + "\u00A7r\u00A7f?\n\n\u00A77Pemain harus menyetujui permintaanmu terlebih dahulu.";
        List<BedrockBridge.FormButtonSpec> specs = List.of(
                new BedrockBridge.FormButtonSpec("Ya, Kirim", "textures/items/emerald"),
                new BedrockBridge.FormButtonSpec("Batal", "textures/items/paper")
        );
        bridge.sendSimpleForm(viewer, title, content, specs, idx -> {
            if (idx == 0) {
                router.submitTpa(viewer, targetName);
            }
        });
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
