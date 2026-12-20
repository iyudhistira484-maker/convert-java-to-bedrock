package net.celestiaearth.celestiaui.service;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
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
import net.celestiaearth.celestiaui.service.JavaCanvasBuilder.CardSpec;
import net.celestiaearth.celestiaui.service.JavaCanvasBuilder.HeroSpec;
import net.celestiaearth.celestiaui.service.JavaCanvasBuilder.KpiSpec;
import net.celestiaearth.celestiaui.service.JavaCanvasBuilder.RowSpec;
import net.celestiaearth.celestiaui.service.JavaCanvasBuilder.Seg;
import net.celestiaearth.celestiaui.service.JavaCanvasBuilder.TabHooks;
import net.celestiaearth.celestiaui.util.DirectionUtil;
import net.celestiaearth.celestiaui.util.InputValidator;
import net.celestiaearth.celestiaui.util.TextUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static net.celestiaearth.celestiaui.service.JavaCanvasBuilder.*;

/**
 * Renders the 16 non-input CelestiaUI screens on Java 1.21.11 using the Obsidian Card-Canvas
 * bitmap-font engine ({@link JavaCanvasBuilder}), giving visual parity with Bedrock Edition
 * (full obsidian sheet, 3-col scenic banner cards, 4 clickable top-right pill tabs + [x],
 * bottom info strip, split dashboard, and compact confirm modal) without shaders or mods.
 *
 * Only invoked when {@code general.use_ui_sprite_icons && general.java_canvas_ui} is enabled.
 */
@SuppressWarnings("UnstableApiUsage")
final class JavaCanvasScreenRenderer {
    private static final int EXIT_WIDTH = 132;
    private static final int SPLIT_TEXT_WIDTH = 312;
    private static final ClickCallback.Options SINGLE_USE = ClickCallback.Options.builder()
            .uses(1)
            .lifetime(Duration.ofMinutes(15))
            .build();

    private final Plugin plugin;
    private final ConfigManager config;
    private final UIRouter router;

    JavaCanvasScreenRenderer(Plugin plugin, ConfigManager config, UIRouter router) {
        this.plugin = plugin;
        this.config = config;
        this.router = router;
    }

    // -------------------------------------------------------------------------
    // Grid screens (3-col banner cards)
    // -------------------------------------------------------------------------

    void showQuickHub(Player viewer, int page) {
        List<MenuButtonConfig> allButtons = config.quickHubButtons();
        MenuButtonConfig heroRtp = null;
        MenuButtonConfig heroRank = null;
        List<MenuButtonConfig> tileButtons = new ArrayList<>(allButtons.size());
        for (MenuButtonConfig btn : allButtons) {
            String id = btn.id() == null ? "" : btn.id().toLowerCase(Locale.ROOT);
            if (heroRtp == null && ("earthrtp".equals(id) || "earth_rtp".equals(id) || "rtp".equals(id))) {
                heroRtp = btn;
            } else if (heroRank == null && ("rank".equals(id) || "ranks".equals(id))) {
                heroRank = btn;
            } else {
                tileButtons.add(btn);
            }
        }
        int pageSize = 8;
        int totalPages = Math.max(1, (tileButtons.size() + pageSize - 1) / pageSize);
        if (heroRank != null && totalPages < 2) {
            totalPages = 2;
        }
        int curPage = Math.max(0, Math.min(page, totalPages - 1));
        int start = curPage * pageSize;
        int end = Math.min(tileButtons.size(), start + pageSize);

        List<CardSpec> tiles = new ArrayList<>(pageSize);
        for (int i = start; i < end; i++) {
            MenuButtonConfig btn = tileButtons.get(i);
            String lbl = TextUtil.plain(btn.label()).trim();
            String sub = cardSubtitle(btn, 22);
            tiles.add(new CardSpec(
                    ACC_SLATE, iconFor(btn.id(), btn.bedrockIcon()), lbl, sub, "",
                    buttonClick(viewer, btn, null),
                    cardHover(lbl, accentFor(btn.id()), btn.tooltip())
            ));
        }

        HeroSpec hero;
        if (curPage == 0) {
            ClickEvent rtpClick = heroRtp != null
                    ? buttonClick(viewer, heroRtp, null)
                    : switchClick(() -> router.openEarthRtp(viewer, 0));
            String rtpTip = heroRtp != null && !heroRtp.tooltip().isBlank()
                    ? heroRtp.tooltip()
                    : "Buka peta Earth RTP (6 benua & 3 dimensi)";
            hero = new HeroSpec(
                    HERO_ART_EARTH_MAP,
                    "Earth RTP",
                    "Jelajahi peta bumi",
                    "6 benua dan 3 dimensi",
                    "6 benua siap",
                    true,
                    COL_GREEN,
                    "PILIH LOKASI",
                    true,
                    rtpClick,
                    cardHover("Earth RTP", ACC_GREEN, rtpTip)
            );
        } else {
            ClickEvent rankClick = heroRank != null
                    ? buttonClick(viewer, heroRank, null)
                    : switchClick(() -> router.openRanks(viewer));
            String rankTip = heroRank != null && !heroRank.tooltip().isBlank()
                    ? heroRank.tooltip()
                    : "Lihat 6 tier rank resmi CelestiaEarth";
            hero = new HeroSpec(
                    HERO_ART_LOGO,
                    config.serverName(),
                    "Rank Member ke King",
                    "Lihat keuntungan tier",
                    "6 rank tersedia",
                    true,
                    COL_PRI,
                    "LIHAT RANK",
                    true,
                    rankClick,
                    cardHover("Rank Server", ACC_AMBER, rankTip)
            );
        }

        String title = TextUtil.plain(config.string("quick_hub.title", "MENU UTAMA")).toUpperCase(Locale.ROOT);
        String section = curPage == 0 ? "FITUR SERVER" : "SOSIAL & LAINNYA";
        List<Seg> footer = List.of(
                Seg.bold(viewer.getName(), COL_PRI),
                Seg.of("   /kits   /tags   /levels   /crules", COL_DIM)
        );
        Component canvas = renderAsymmetricHub(
                title, section, "menu", hero, tiles, curPage, totalPages,
                viewer, footer, tabsFor(viewer),
                nextPage -> switchClick(() -> showQuickHub(viewer, nextPage))
        );
        open(viewer, title, canvas, GRID_WIDTH);
    }

    void showWelcome(Player viewer) {
        List<CardSpec> cards = new ArrayList<>();
        for (MenuButtonConfig btn : config.welcomeButtons()) {
            int acc = accentFor(btn.id());
            String lbl = TextUtil.plain(btn.label()).trim();
            cards.add(new CardSpec(
                    acc, iconFor(btn.id(), btn.bedrockIcon()), lbl, cardSubtitle(btn, 24), "BUKA",
                    buttonClick(viewer, btn, null),
                    cardHover(lbl, acc, btn.tooltip())
            ));
        }
        String exitLbl = TextUtil.plain(config.string("welcome.exit_label", "Mulai Main")).trim();
        cards.add(new CardSpec(
                ACC_GREEN, IC_LEAF, exitLbl, "Tutup & mulai main", "MULAI",
                closeClick(viewer),
                cardHover(exitLbl, ACC_GREEN, "Tutup sambutan dan mulai menjelajah")
        ));
        String title = TextUtil.plain(config.string("welcome.title", "SELAMAT DATANG")).toUpperCase(Locale.ROOT);
        List<Seg> info1 = List.of(
                Seg.bold(config.serverName().toUpperCase(Locale.ROOT), COL_AMBER),
                Seg.of("   Halo, ", COL_MUTED),
                Seg.bold(viewer.getName() + "!", COL_PRI)
        );
        List<Seg> info2 = List.of(
                Seg.of("Jelajahi peta bumi, bangun tim, & buka /cmenu kapan saja.", COL_MUTED)
        );
        Component canvas = renderCardGrid(
                title, "Selamat bergabung di " + config.serverName(), "", cards, 0, info1, info2,
                tabsFor(viewer), ignored -> null
        );
        open(viewer, title, canvas, GRID_WIDTH);
    }

    void showVote(Player viewer, String totalVotes) {
        List<VoteLinkConfig> links = config.voteLinks();
        int[] cycle = {ACC_GREEN, ACC_BLUE, ACC_AMBER};
        List<CardSpec> cards = new ArrayList<>(links.size());
        for (int i = 0; i < links.size(); i++) {
            VoteLinkConfig link = links.get(i);
            int acc = cycle[i % cycle.length];
            String lbl = TextUtil.plain(link.label()).trim();
            String tip = link.tooltip().isBlank() ? "Buka situs vote di browser" : link.tooltip();
            ClickEvent click = safeUrlClick(viewer, link.url());
            cards.add(new CardSpec(
                    acc, IC_VOTE, lbl, shortHint(tip, 19), "VOTE",
                    click, cardHover(lbl, acc, tip)
            ));
        }
        String title = TextUtil.plain(config.string("vote.title", "VOTE SERVER")).toUpperCase(Locale.ROOT);
        List<Seg> info1 = List.of(
                Seg.bold("VOTE HARIAN", COL_GREEN),
                Seg.of("   Total Vote Kamu: ", COL_MUTED),
                Seg.bold(totalVotes, COL_GREEN)
        );
        List<Seg> info2 = List.of(
                Seg.of("Klik kartu situs di atas untuk membuka tautan vote di browser.", COL_MUTED)
        );
        Component canvas = renderCardGrid(
                title, "Dukung server & klaim hadiah", "", cards, 0, info1, info2,
                tabsFor(viewer), ignored -> null
        );
        open(viewer, title, canvas, GRID_WIDTH);
    }

    void showMap(Player viewer, List<PersonalWaypoint> personalWaypoints, int page) {
        Location loc = viewer.getLocation();
        String worldName = loc.getWorld() == null ? "world" : loc.getWorld().getName();
        String mapUrl = DirectionUtil.buildSquaremapUrl(config, loc);

        List<CardSpec> cards = new ArrayList<>();
        cards.add(new CardSpec(
                ACC_EARTH, IC_GLOBE, "Buka Peta Web", "Squaremap interaktif", "BUKA",
                safeUrlClick(viewer, mapUrl),
                cardHover("Buka Peta Web", ACC_GREEN, "Buka Squaremap di posisi kamu sekarang")
        ));
        cards.add(new CardSpec(
                ACC_BLUE, IC_COMPASS, "Bagikan Lokasi", "Tampilkan di chat", "SALIN",
                closeAndRunClick(viewer, () -> router.sendPrefixed(viewer,
                        "<#94A3B8>Salin koordinatmu:</#94A3B8> <#F1F5F9>" + router.formatShareCoords(viewer) + "</#F1F5F9>")),
                cardHover("Bagikan Lokasi", ACC_BLUE, "Tampilkan koordinat untuk disalin ke chat")
        ));
        for (WaypointConfig wp : config.serverWaypoints()) {
            int acc = accentFor(wp.id());
            String lbl = TextUtil.plain(wp.label()).trim();
            String sub = wp.tooltip();
            if (wp.showDistance() && !wp.world().isBlank() && wp.world().equalsIgnoreCase(worldName)) {
                sub = "Jarak " + DirectionUtil.horizontalDistance(loc, wp.x(), wp.z()) + " blok";
            }
            cards.add(new CardSpec(
                    acc, iconFor(wp.id(), wp.bedrockIcon()), lbl, shortHint(sub, 19), "MENUJU",
                    closeAndRunClick(viewer, () -> router.executePlayerCommand(viewer, wp.command())),
                    cardHover(lbl, acc, sub)
            ));
        }
        if (config.maxPersonalWaypoints() > 0) {
            cards.add(new CardSpec(
                    ACC_GREEN, IC_PIN, "Simpan Lokasi", "Catat titik pribadi", "SIMPAN",
                    switchClick(() -> router.openAddWaypoint(viewer)),
                    cardHover("Simpan Lokasi", ACC_GREEN, "Simpan koordinat saat ini (tanpa teleport gratis)")
            ));
            if (!personalWaypoints.isEmpty()) {
                cards.add(new CardSpec(
                        ACC_SLATE, IC_PAPER, "Kelola Titik", "Hapus titik tersimpan", "KELOLA",
                        switchClick(() -> router.openManageWaypoints(viewer)),
                        cardHover("Kelola Titik", ACC_SLATE, "Hapus salah satu titik pribadimu")
                ));
            }
        }

        List<Seg> info1 = List.of(
                Seg.bold("X " + loc.getBlockX() + "  Y " + loc.getBlockY() + "  Z " + loc.getBlockZ(), COL_GREEN),
                Seg.of("   " + DirectionUtil.formatWorld(worldName), COL_PRI),
                Seg.of("   " + DirectionUtil.shortFacing(loc.getYaw()), COL_BLUE),
                Seg.of("   " + DirectionUtil.formatBiome(loc), COL_MUTED)
        );
        List<Seg> info2 = new ArrayList<>();
        if (!personalWaypoints.isEmpty()) {
            info2.add(Seg.bold("Titik (" + personalWaypoints.size() + "/" + config.maxPersonalWaypoints() + "): ", COL_AMBER));
            for (int i = 0; i < personalWaypoints.size(); i++) {
                PersonalWaypoint wp = personalWaypoints.get(i);
                if (i > 0) {
                    info2.add(Seg.of("   ", COL_DIM));
                }
                String dist = wp.world().equals(worldName)
                        ? DirectionUtil.horizontalDistance(loc, wp.x(), wp.z()) + "m"
                        : DirectionUtil.formatWorld(wp.world());
                info2.add(Seg.of(wp.name() + " (" + dist + ")", COL_MUTED));
            }
        } else {
            info2.add(Seg.of("Belum ada titik pribadi. Pilih Simpan Lokasi untuk mencatat.", COL_MUTED));
        }

        String title = TextUtil.plain(config.string("map.title", "PETA DUNIA")).toUpperCase(Locale.ROOT);
        Component canvas = renderCardGrid(
                title, "Navigasi Squaremap & titik lokasi", "map", cards, page, info1, info2,
                tabsFor(viewer), nextPage -> switchClick(() -> showMap(viewer, personalWaypoints, nextPage))
        );
        open(viewer, title, canvas, GRID_WIDTH);
    }

    void showGuideMenu(Player viewer, List<GuideTopicConfig> topics, int page) {
        int[] cycle = {ACC_GREEN, ACC_BLUE, ACC_AMBER, ACC_SLATE};
        List<CardSpec> cards = new ArrayList<>(topics.size());
        for (int i = 0; i < topics.size(); i++) {
            final int idx = i;
            GuideTopicConfig topic = topics.get(i);
            int acc = cycle[i % cycle.length];
            String lbl = TextUtil.plain(topic.label()).trim();
            cards.add(new CardSpec(
                    acc, iconFor(topic.id(), topic.bedrockIcon()), lbl, shortHint(topic.tooltip(), 19), "BACA",
                    switchClick(() -> router.openGuideTopic(viewer, idx)),
                    cardHover(lbl, acc, topic.tooltip())
            ));
        }
        String title = TextUtil.plain(config.string("guide.title", "PANDUAN SERVER")).toUpperCase(Locale.ROOT);
        List<Seg> info1 = List.of(
                Seg.bold("PANDUAN " + config.serverName().toUpperCase(Locale.ROOT), COL_AMBER),
                Seg.of("   " + topics.size() + " topik tersedia", COL_MUTED)
        );
        List<Seg> info2 = List.of(Seg.of("Pilih kartu topik di atas untuk membaca ringkasan cara bermain.", COL_MUTED));
        Component canvas = renderCardGrid(
                title, "Ringkasan fitur & perintah dasar", "", cards, page, info1, info2,
                tabsFor(viewer), nextPage -> switchClick(() -> showGuideMenu(viewer, topics, nextPage))
        );
        open(viewer, title, canvas, GRID_WIDTH);
    }

    void showTeleportHub(Player viewer, int page) {
        List<CardSpec> cards = new ArrayList<>();
        cards.add(new CardSpec(
                ACC_BLUE, IC_PEARL, "Minta TPA", "Pilih pemain online", "PILIH",
                switchClick(() -> router.openTpaPlayerList(viewer, 0)),
                cardHover("Minta TPA", ACC_BLUE, "Pilih pemain online untuk dikirimi permintaan TPA")
        ));
        cards.add(new CardSpec(
                ACC_GREEN, IC_LEAF, "Terima TPA", "Setujui permintaan", "TERIMA",
                closeAndRunClick(viewer, () -> router.executePlayerCommand(viewer, config.string("teleport.accept_command", "tpaccept"))),
                cardHover("Terima TPA", ACC_GREEN, "Setujui permintaan TPA yang masuk")
        ));
        cards.add(new CardSpec(
                ACC_AMBER, IC_KD, "Tolak TPA", "Tolak permintaan", "TOLAK",
                closeAndRunClick(viewer, () -> router.executePlayerCommand(viewer, config.string("teleport.deny_command", "tpdeny"))),
                cardHover("Tolak TPA", ACC_AMBER, "Tolak permintaan TPA yang masuk")
        ));
        for (MenuButtonConfig btn : config.teleportShortcuts()) {
            int acc = accentFor(btn.id());
            String lbl = TextUtil.plain(btn.label()).trim();
            cards.add(new CardSpec(
                    acc, iconFor(btn.id(), btn.bedrockIcon()), lbl, cardSubtitle(btn, 24), "BUKA",
                    buttonClick(viewer, btn, null),
                    cardHover(lbl, acc, btn.tooltip())
            ));
        }
        String title = TextUtil.plain(config.string("teleport.title", "HUB TELEPORT")).toUpperCase(Locale.ROOT);
        List<Seg> info1 = List.of(
                Seg.bold("NAVIGASI & TPA", COL_AMBER),
                Seg.of("   Ketik /ctpa <nama> untuk TPA langsung", COL_MUTED)
        );
        List<Seg> info2 = List.of(Seg.of("Pilih tujuan cepat atau kelola permintaan teleport di atas.", COL_MUTED));
        Component canvas = renderCardGrid(
                title, "Pintasan teleport & TPA pemain", "", cards, page, info1, info2,
                tabsFor(viewer), nextPage -> switchClick(() -> showTeleportHub(viewer, nextPage))
        );
        open(viewer, title, canvas, GRID_WIDTH);
    }

    void showEarthRtp(Player viewer, List<EarthRtpDestination> dests, int page) {
        List<EarthRtpDestination> continents = new ArrayList<>();
        List<EarthRtpDestination> dims = new ArrayList<>();
        EarthRtpDestination earthGui = null;
        EarthRtpDestination rtpGui = null;
        int anyCd = 0;

        for (EarthRtpDestination d : dests) {
            String id = d.id().toLowerCase(Locale.ROOT);
            if ("earthrtp_gui".equals(id)) {
                earthGui = d;
            } else if ("rtp_gui".equals(id)) {
                rtpGui = d;
            } else if ("mining".equals(id) || "nether".equals(id) || "the_end".equals(id)) {
                dims.add(d);
            } else {
                continents.add(d);
                if (d.isRtpAction() && !router.earthRtpCooldownRemaining(viewer, d).isEmpty()) {
                    anyCd++;
                }
            }
        }

        int curPage = (page == 1 && !dims.isEmpty()) ? 1 : 0;
        int totalPages = dims.isEmpty() ? 1 : 2;
        List<CardSpec> tiles = new ArrayList<>(8);

        if (curPage == 0) {
            for (EarthRtpDestination d : continents) {
                tiles.add(buildEarthTile(viewer, d, curPage));
            }
            if (!dims.isEmpty()) {
                tiles.add(new CardSpec(
                        ACC_SLATE, IC_MINES, "Dimensi Lain", "Mining, Nether, End", COL_MUTED, "",
                        switchClick(() -> showEarthRtp(viewer, dests, 1)),
                        cardHover("Dimensi Lain", ACC_BLUE, "Buka pilihan Mining, Nether, dan The End")
                ));
            }
            if (rtpGui != null) {
                tiles.add(buildEarthTile(viewer, rtpGui, curPage));
            }
        } else {
            for (EarthRtpDestination d : dims) {
                tiles.add(buildEarthTile(viewer, d, curPage));
            }
            if (rtpGui != null) {
                tiles.add(buildEarthTile(viewer, rtpGui, curPage));
            }
        }

        final EarthRtpDestination finalEarthGui = earthGui;
        HeroSpec hero;
        if (curPage == 0) {
            ClickEvent guiClick = finalEarthGui != null
                    ? closeAndRunClick(viewer, () -> router.executeEarthRtp(viewer, finalEarthGui))
                    : closeAndRunClick(viewer, () -> router.executePlayerCommand(viewer, "earthrtp"));
            hero = new HeroSpec(
                    HERO_ART_EARTH_MAP,
                    "Peta Bumi",
                    "Skala 24.000 x 12.000",
                    "Cooldown 1m per lokasi",
                    anyCd == 0 ? "Semua benua siap" : anyCd + " lokasi cooldown",
                    anyCd == 0,
                    anyCd == 0 ? COL_GREEN : COL_ROSE,
                    "GUI /EARTHRTP",
                    false,
                    guiClick,
                    cardHover("GUI /earthrtp", ACC_SLATE, "Buka menu bawaan /earthrtp")
            );
        } else {
            hero = new HeroSpec(
                    HERO_ART_DIMENSIONS,
                    "Dimensi Lain",
                    "Mining, Nether, End",
                    "Dunia resource & loot",
                    dims.size() + " dimensi aktif",
                    true,
                    COL_GREEN,
                    "KE 6 BENUA",
                    false,
                    switchClick(() -> showEarthRtp(viewer, dests, 0)),
                    tooltip("Kembali ke daftar 6 benua")
            );
        }

        String title = TextUtil.plain(config.string("earth_rtp.title", "EARTH RTP")).toUpperCase(Locale.ROOT);
        String section = curPage == 0 ? "PILIH BENUA" : "PILIH DIMENSI";
        List<Seg> footer = List.of(
                Seg.of(curPage == 0
                        ? "Pilih benua di kanan untuk teleport acak"
                        : "Mining, Nether, dan The End memakai BetterRTP", COL_MUTED)
        );
        Component canvas = renderAsymmetricHub(
                title, section, "", hero, tiles, curPage, totalPages,
                null, footer, tabsFor(viewer),
                nextPage -> switchClick(() -> showEarthRtp(viewer, dests, nextPage))
        );
        open(viewer, title, canvas, GRID_WIDTH);
    }

    private CardSpec buildEarthTile(Player viewer, EarthRtpDestination dest, int page) {
        String lbl = TextUtil.plain(dest.label()).trim();
        String rem = dest.isRtpAction() ? router.earthRtpCooldownRemaining(viewer, dest) : "";
        boolean onCd = !rem.isEmpty();
        String sub;
        TextColor subCol;
        String flag;
        String tip;
        int acc;
        if (onCd) {
            sub = "Tunggu " + rem;
            subCol = COL_ROSE;
            flag = "TUNGGU";
            acc = ACC_SLATE;
            tip = "Cooldown " + lbl + " masih aktif (" + rem + ")";
        } else if (dest.isRtpAction()) {
            sub = "Siap teleport";
            subCol = COL_GREEN;
            flag = "READY";
            acc = ACC_GREEN;
            tip = dest.tooltip().isBlank() ? ("Teleport acak ke " + lbl) : dest.tooltip();
        } else {
            sub = dest.subtitle().isBlank() ? "Menu bawaan" : TextUtil.plain(dest.subtitle()).trim();
            subCol = COL_MUTED;
            flag = "";
            acc = ACC_SLATE;
            tip = dest.tooltip().isBlank() ? lbl : dest.tooltip();
        }
        int icon = switch (dest.id().toLowerCase(Locale.ROOT)) {
            case "northamerica" -> IC_CONT_NA;
            case "southamerica" -> IC_CONT_SA;
            case "europe" -> IC_CONT_EU;
            case "africa" -> IC_CONT_AF;
            case "asia" -> IC_CONT_AS;
            case "australia" -> IC_CONT_AU;
            case "rtp_gui" -> IC_COMPASS;
            case "mining" -> IC_MINES;
            case "nether" -> IC_NETHER;
            case "the_end" -> IC_PEARL;
            default -> IC_GLOBE;
        };
        ClickEvent click = onCd
                ? switchClick(() -> {
                    router.executeEarthRtp(viewer, dest);
                    showEarthRtp(viewer, config.earthRtpDestinations(), page);
                })
                : closeAndRunClick(viewer, () -> router.executeEarthRtp(viewer, dest));
        return new CardSpec(acc, icon, lbl, sub, subCol, flag, click, cardHover(lbl, acc, tip));
    }


    void showRanks(Player viewer, String currentRank, List<RankTierConfig> tiers, int page) {
        List<CardSpec> cards = new ArrayList<>();
        for (int i = 0; i < tiers.size(); i++) {
            final int idx = i;
            RankTierConfig tier = tiers.get(i);
            int acc = rankAccentFor(tier.id(), i);
            String lbl = TextUtil.plain(tier.name()).trim();
            String sub = !tier.price().isBlank() ? TextUtil.plain(tier.price()).trim() : shortHint(tier.summary(), 22);
            boolean isTopTier = "king".equalsIgnoreCase(tier.id());
            cards.add(new CardSpec(
                    acc, rankIconFor(tier.id(), tier.bedrockIcon()), lbl, sub, isTopTier ? "FEAT" : "DETAIL",
                    switchClick(() -> router.openRankDetail(viewer, idx)),
                    cardHover(lbl, acc, tier.summary().isBlank() ? "Lihat keuntungan rank" : tier.summary())
            ));
        }
        String store = config.storeUrl();
        if (config.bool("rank.show_store_button", false) && !store.isBlank()) {
            cards.add(new CardSpec(
                    ACC_SLATE, IC_STORE, "Buka Toko Web", "Buka toko di browser", "TOKO",
                    safeUrlClick(viewer, store),
                    cardHover("Buka Toko Web", ACC_GREEN, "Buka halaman toko resmi " + config.serverName())
            ));
        }
        String title = TextUtil.plain(config.string("rank.title", "DAFTAR RANK")).toUpperCase(Locale.ROOT);
        // Place the 13px-tall rank prefix badge on row 25 (single line) so it stays centered
        // inside the bottom info strip (y=212..241) with zero overlap against adjacent rows.
        List<Seg> info1 = List.of();
        List<Seg> info2 = List.of(
                Seg.of("Rank Aktif: ", COL_MUTED),
                Seg.bold(plainExt(currentRank), COL_AMBER),
                Seg.of("   Beli: ", COL_DIM),
                Seg.of("/coinshopranks - /store", COL_PRI)
        );
        Component canvas = renderCardGrid(
                title, "Pilih rank permanen (Coins)", "", cards, page, info1, info2,
                tabsFor(viewer), nextPage -> switchClick(() -> showRanks(viewer, currentRank, tiers, nextPage))
        );
        open(viewer, title, canvas, GRID_WIDTH);
    }

    // -------------------------------------------------------------------------
    // Split dashboard screens (left info + right accented rows)
    // -------------------------------------------------------------------------

    void showProfile(Player viewer, ProfileSnapshot snap) {
        List<Seg> rankAndTag = new ArrayList<>(flatten(TextUtil.fromExternal(snap.rank().trim()), COL_BLUE));
        String cleanTag = snap.tag() == null ? "" : snap.tag().trim();
        if (!cleanTag.isBlank()) {
            rankAndTag.add(Seg.of("  ", COL_DIM));
            rankAndTag.addAll(flatten(TextUtil.fromExternal(cleanTag), COL_AMBER));
        }

        List<Seg> statusLine = new ArrayList<>();
        statusLine.add(snap.online() ? Seg.bold("Online", COL_GREEN) : Seg.of("Offline", COL_MUTED));
        statusLine.add(Seg.of("   Main: ", COL_DIM));
        statusLine.add(Seg.of(snap.playtime(), COL_PRI));
        if (!snap.levelBadge().isBlank()) {
            statusLine.add(Seg.of("   ", COL_DIM));
            statusLine.addAll(flatten(TextUtil.fromExternal(snap.levelBadge()), COL_BLUE));
        }

        List<KpiSpec> kpis = List.of(
                new KpiSpec("SALDO", plainExt(snap.money()), COL_GREEN),
                new KpiSpec("KOIN", plainExt(snap.coins()), COL_AMBER),
                new KpiSpec("TIM", plainExt(snap.team()), COL_BRIGHT),
                new KpiSpec("KLAIM", plainExt(snap.claimBlocks()), COL_PRI),
                new KpiSpec("DAYA SKILL", plainExt(snap.auraPower()), COL_BLUE),
                new KpiSpec("PEKERJAAN", plainExt(snap.jobs()), COL_PRI),
                new KpiSpec("TOTAL VOTE", plainExt(snap.votes()), COL_BRIGHT),
                new KpiSpec("KILL / DEATH", snap.kills() + " / " + snap.deaths(), COL_ROSE)
        );

        List<CardSpec> cards = new ArrayList<>();
        for (MenuButtonConfig btn : config.profileButtons()) {
            if (!btn.isVisibleFor(snap.self())) {
                continue;
            }
            int acc = accentFor(btn.id());
            String lbl = TextUtil.plain(btn.label()).trim();
            cards.add(new CardSpec(
                    acc, iconFor(btn.id(), btn.bedrockIcon()), lbl, cardSubtitle(btn, 22), "",
                    buttonClick(viewer, btn, snap),
                    cardHover(lbl, acc, btn.tooltip())
            ));
        }

        String title = TextUtil.plain(config.string("profile.title", "PROFIL PEMAIN")).toUpperCase(Locale.ROOT);
        Component canvas = renderProfile(
                title, snap.target(), snap.name(), snap.online(), rankAndTag, statusLine, kpis, cards,
                tabsFor(viewer)
        );
        open(viewer, title, canvas, SPLIT_WIDTH);
    }

    void showRules(Player viewer) {
        List<List<Seg>> left = new ArrayList<>();
        left.add(List.of(Seg.bold("ATURAN " + config.serverName().toUpperCase(Locale.ROOT), COL_AMBER)));
        left.add(List.of());
        appendWrappedMmLines(left, config.stringList("rules.lines"), viewer, 24);

        String agree = TextUtil.plain(config.string("rules.agree_label", "Saya Setuju")).trim();
        String exit = TextUtil.plain(config.string("rules.exit_label", "Tutup")).trim();
        List<RowSpec> rows = List.of(
                new RowSpec(ACC_AMBER, IC_LEAF, agree,
                        closeAndRunClick(viewer, () -> router.handleAgreeRules(viewer)),
                        cardHover(agree, ACC_GREEN, "Konfirmasi bahwa kamu menyetujui aturan server")),
                new RowSpec(ACC_SLATE, IC_PAPER, exit, closeClick(viewer), tooltip("Tutup menu (ESC)"))
        );
        String title = TextUtil.plain(config.string("rules.title", "ATURAN SERVER")).toUpperCase(Locale.ROOT);
        open(viewer, title, renderSplit(title, "Baca & patuhi demi kenyamanan bersama", "", null, left, rows, tabsFor(viewer)), SPLIT_WIDTH);
    }

    void showChangelog(Player viewer) {
        List<List<Seg>> left = new ArrayList<>();
        appendWrappedMmLines(left, config.stringList("changelog.lines"), viewer, 24);

        String disc = TextUtil.plain(config.string("changelog.discord_label", "Discord")).trim();
        String store = TextUtil.plain(config.string("changelog.store_label", "Toko")).trim();
        List<RowSpec> rows = List.of(
                new RowSpec(ACC_BLUE, IC_MAIL, disc, safeUrlClick(viewer, config.discordUrl()),
                        cardHover(disc, ACC_BLUE, "Buka Discord resmi " + config.serverName())),
                new RowSpec(ACC_GREEN, IC_COIN, store, safeUrlClick(viewer, config.storeUrl()),
                        cardHover(store, ACC_GREEN, "Buka toko resmi " + config.serverName())),
                new RowSpec(ACC_SLATE, IC_STAR, "Menu Cepat", switchClick(() -> router.openQuickHub(viewer)),
                        tooltip("Kembali ke /cmenu"))
        );
        String title = TextUtil.plain(config.string("changelog.title", "CATATAN PEMBARUAN")).toUpperCase(Locale.ROOT);
        open(viewer, title, renderSplit(title, "Pembaruan terbaru server", "", null, left, rows, tabsFor(viewer)), SPLIT_WIDTH);
    }

    void showManageWaypoints(Player viewer, List<PersonalWaypoint> waypoints) {
        List<List<Seg>> left = new ArrayList<>();
        left.add(List.of(Seg.bold("TITIK PRIBADI", COL_AMBER)));
        left.add(List.of(Seg.of("Pilih titik di kanan untuk hapus.", COL_MUTED)));
        left.add(List.of(Seg.of("(Tanpa teleport gratis)", COL_DIM)));
        left.add(List.of());
        for (PersonalWaypoint wp : waypoints) {
            left.add(List.of(
                    Seg.of("- ", COL_AMBER),
                    Seg.of(wp.name(), COL_PRI),
                    Seg.of("  " + wp.x() + ", " + wp.z(), COL_MUTED)
            ));
        }

        List<RowSpec> rows = new ArrayList<>();
        for (int i = 0; i < Math.min(7, waypoints.size()); i++) {
            final int idx = i;
            PersonalWaypoint wp = waypoints.get(i);
            rows.add(new RowSpec(ACC_AMBER, IC_PAPER, "Hapus: " + wp.name(),
                    switchClick(() -> router.deleteWaypoint(viewer, idx)),
                    tooltip("Hapus " + wp.name(), COL_ROSE, "Klik untuk menghapus titik ini")));
        }
        rows.add(new RowSpec(ACC_BLUE, IC_GLOBE, "Kembali ke Peta",
                switchClick(() -> router.openMap(viewer)), tooltip("Kembali ke /cmap")));

        open(viewer, "KELOLA TITIK", renderSplit("KELOLA TITIK", "Kelola catatan lokasi pribadi", "map", null, left, rows, tabsFor(viewer)), SPLIT_WIDTH);
    }

    void showGuideTopic(Player viewer, GuideTopicConfig topic) {
        List<List<Seg>> left = new ArrayList<>();
        left.add(flatten(TextUtil.mm(topic.title()), COL_BLUE));
        left.add(List.of());
        appendWrappedMmLines(left, topic.lines(), viewer, 24);

        List<RowSpec> rows = new ArrayList<>();
        boolean hasAction = !topic.actionLabel().isBlank()
                && !topic.actionType().equalsIgnoreCase("none")
                && !topic.actionCommand().isBlank();
        if (hasAction) {
            String lbl = TextUtil.plain(topic.actionLabel()).trim();
            ClickEvent click = simpleActionClick(viewer, topic.actionType(), topic.actionCommand());
            rows.add(new RowSpec(ACC_GREEN, IC_LEAF, lbl, click, tooltip("Jalankan aksi cepat")));
        }
        rows.add(new RowSpec(ACC_BLUE, IC_BOOK, "Kembali ke Panduan",
                switchClick(() -> router.openGuide(viewer)), tooltip("Kembali ke daftar topik")));

        String title = TextUtil.plain(topic.title()).toUpperCase(Locale.ROOT);
        open(viewer, title, renderSplit(title, "Panduan " + config.serverName(), "", null, left, rows, tabsFor(viewer)), SPLIT_WIDTH);
    }

    void showTpaPlayerList(Player viewer, List<String> names, int page, int totalPages, int totalOnline) {
        List<List<Seg>> left = new ArrayList<>();
        left.add(List.of(Seg.bold("PEMAIN ONLINE", COL_AMBER)));
        left.add(List.of(Seg.of("Tersedia: ", COL_MUTED), Seg.of(String.valueOf(totalOnline), COL_PRI)));
        left.add(List.of(Seg.of("Halaman: ", COL_MUTED), Seg.of((page + 1) + " / " + totalPages, COL_AMBER)));
        left.add(List.of());
        if (names.isEmpty()) {
            left.add(List.of(Seg.of("Tidak ada pemain online lain", COL_MUTED)));
            left.add(List.of(Seg.of("yang bisa dikirimi TPA.", COL_MUTED)));
        } else {
            left.add(List.of(Seg.of("Klik nama pemain di kanan", COL_MUTED)));
            left.add(List.of(Seg.of("untuk membuka konfirmasi TPA.", COL_MUTED)));
        }

        // Fit up to 6 player rows + nav/back in 9 total split slots
        List<RowSpec> rows = new ArrayList<>();
        int shown = Math.min(5, names.size());
        for (int i = 0; i < shown; i++) {
            String name = names.get(i);
            rows.add(new RowSpec(ACC_SLATE, IC_USER, name,
                    switchClick(() -> router.openTpaDirect(viewer, name)),
                    cardHover("TPA ke " + name, ACC_BLUE, "Buka konfirmasi teleport")));
        }
        if (page > 0) {
            rows.add(new RowSpec(ACC_BLUE, IC_PAPER, "< Sebelumnya",
                    switchClick(() -> router.openTpaPlayerList(viewer, page - 1)), tooltip("Halaman sebelumnya")));
        }
        if (page + 1 < totalPages) {
            rows.add(new RowSpec(ACC_BLUE, IC_PAPER, "Berikutnya >",
                    switchClick(() -> router.openTpaPlayerList(viewer, page + 1)), tooltip("Halaman berikutnya")));
        }
        rows.add(new RowSpec(ACC_SLATE, IC_COMPASS, "Kembali",
                switchClick(() -> router.openTeleportHub(viewer)), tooltip("Kembali ke Hub Teleport")));

        open(viewer, "PILIH PEMAIN TPA", renderSplit("PILIH PEMAIN TPA", "Kirim permintaan teleport", "", null, left, rows, tabsFor(viewer)), SPLIT_WIDTH);
    }

    void showTop(Player viewer, LeaderboardSnapshot snap, List<LeaderboardConfig> boards, int activeIndex) {
        List<List<Seg>> left = new ArrayList<>();
        left.add(flatten(TextUtil.mm(snap.board().title()), COL_AMBER));
        for (LeaderboardSnapshot.Row row : snap.rows()) {
            TextColor medalCol = switch (row.rank()) {
                case 1 -> COL_AMBER;
                case 2 -> COL_BRIGHT;
                case 3 -> COL_ROSE;
                default -> COL_MUTED;
            };
            left.add(List.of(
                    Seg.bold("#" + row.rank() + " ", medalCol),
                    Seg.of(plainExt(row.name()), COL_PRI),
                    Seg.of(" - ", COL_DIM),
                    Seg.of(plainExt(row.value()), COL_GREEN)
            ));
        }
        left.add(List.of());
        String selfRank = snap.selfRank().equals("-") || snap.selfRank().isBlank() || snap.selfRank().startsWith("#")
                ? snap.selfRank() : "#" + snap.selfRank();
        left.add(List.of(
                Seg.of("Posisimu: ", COL_MUTED),
                Seg.bold(plainExt(selfRank), COL_BLUE),
                Seg.of("   " + plainExt(snap.selfValue()), COL_PRI)
        ));
        if (!snap.hasAnyData()) {
            String hint = config.string("top.empty_hint",
                    "<#94A3B8>Belum ada data peringkat (pasang ajLeaderboards).</#94A3B8>");
            if (!hint.isBlank()) {
                left.add(List.of());
                appendWrappedMmLines(left, List.of(hint), viewer, 24);
            }
        }

        List<RowSpec> rows = new ArrayList<>();
        for (int i = 0; i < Math.min(7, boards.size()); i++) {
            final int idx = i;
            LeaderboardConfig b = boards.get(i);
            boolean active = (i == activeIndex);
            String lbl = TextUtil.plain(b.label()).trim();
            rows.add(new RowSpec(
                    active ? ACC_AMBER : accentFor(b.id()),
                    iconFor(b.id(), b.bedrockIcon()),
                    lbl,
                    active ? null : switchClick(() -> router.openTop(viewer, idx)),
                    active ? tooltip("Kategori aktif") : cardHover(lbl, ACC_AMBER, "Tampilkan peringkat " + lbl)
            ));
        }

        rows.add(new RowSpec(
                ACC_SLATE, IC_BOOK, "GUI Lengkap",
                closeAndRunClick(viewer, () -> router.executePlayerCommand(viewer, "leaderboards")),
                cardHover("GUI Lengkap", ACC_BLUE, "Buka semua kategori di /leaderboards")
        ));
        String title = TextUtil.plain(config.string("top.title", "PAPAN PERINGKAT")).toUpperCase(Locale.ROOT);
        open(viewer, title, renderSplit(title, "Peringkat terbaik " + config.serverName(), "", null, left, rows, tabsFor(viewer)), SPLIT_WIDTH);
    }

    void showRankDetail(Player viewer, String currentRank, RankTierConfig tier) {
        List<List<Seg>> left = new ArrayList<>();
        List<Seg> hdr = new ArrayList<>(flatten(TextUtil.mm(tier.badge()), COL_AMBER));
        if (!tier.price().isBlank()) {
            hdr.add(Seg.of(" - ", COL_DIM));
            hdr.add(Seg.bold(TextUtil.plain(tier.price()), COL_GREEN));
        }
        left.add(hdr);
        left.add(List.of()); // 1 blank row keeps two 13px-tall rank prefix badges separated
        left.add(List.of(Seg.of("Rank Aktif: ", COL_MUTED), Seg.of(plainExt(currentRank), COL_PRI)));
        left.add(List.of());
        left.add(List.of(Seg.bold("KEUNTUNGAN", COL_AMBER)));
        for (String perk : tier.perks()) {
            if (left.size() >= 17) {
                break;
            }
            List<Seg> segs = new ArrayList<>();
            segs.add(Seg.bold("+ ", COL_GREEN));
            segs.addAll(flatten(TextUtil.mm(perk), COL_PRI));
            for (List<Seg> wl : wrapSegments(segs, SPLIT_TEXT_WIDTH)) {
                if (left.size() >= 17) {
                    break;
                }
                left.add(wl);
            }
        }

        List<RowSpec> rows = new ArrayList<>();
        boolean hasAction = !tier.actionLabel().isBlank()
                && !tier.actionType().equalsIgnoreCase("none")
                && !tier.actionValue().isBlank();
        if (hasAction) {
            String lbl = TextUtil.plain(tier.actionLabel()).trim();
            rows.add(new RowSpec(ACC_GREEN, IC_COIN, lbl,
                    simpleActionClick(viewer, tier.actionType(), tier.actionValue()),
                    tooltip("Lanjutkan ke " + lbl)));
            if (!tier.actionValue().equalsIgnoreCase("store")) {
                rows.add(new RowSpec(ACC_BLUE, IC_GEM, "Beli Coins",
                        closeAndRunClick(viewer, () -> router.executePlayerCommand(viewer, "store")),
                        cardHover("Beli Coins", ACC_BLUE, "Buka info toko resmi (/store)")));
            }
        }
        rows.add(new RowSpec(ACC_SLATE, IC_CROWN, "Kembali ke Rank",
                switchClick(() -> router.openRanks(viewer)), tooltip("Kembali ke daftar rank")));

        String title = ("RANK " + TextUtil.plain(tier.name())).toUpperCase(Locale.ROOT);
        open(viewer, title, renderSplit(title, "Rincian keuntungan tier", "", null, left, rows, tabsFor(viewer)), SPLIT_WIDTH);
    }

    // -------------------------------------------------------------------------
    // Compact confirm modal
    // -------------------------------------------------------------------------

    void showTpaConfirm(Player viewer, String targetName) {
        List<Seg> line1 = List.of(
                Seg.of("Kirim permintaan teleport ke ", COL_PRI),
                Seg.bold(targetName + "?", COL_AMBER)
        );
        List<Seg> line2 = List.of(Seg.of("Pemain harus menyetujui terlebih dahulu.", COL_MUTED));
        Component canvas = renderConfirm(
                "KONFIRMASI TPA",
                "Pastikan tindakan sebelum melanjutkan",
                line1, line2,
                "Ya, Kirim", "Batal",
                closeAndRunClick(viewer, () -> router.submitTpa(viewer, targetName)),
                closeClick(viewer)
        );
        open(viewer, "KONFIRMASI TPA", canvas, CONFIRM_WIDTH, false);
    }

    void showHubConfirm(Player viewer, String targetServer, int combatSecs) {
        List<Seg> line1 = List.of(
                Seg.of("Pindah ke server ", COL_PRI),
                Seg.bold(targetServer + "?", COL_AMBER)
        );
        List<Seg> line2 = combatSecs > 0
                ? List.of(
                        Seg.of("Status: ", COL_MUTED),
                        Seg.bold("COMBAT (" + combatSecs + "s)", COL_ROSE),
                        Seg.of(" — tunggu selesai!", COL_MUTED))
                : List.of(
                        Seg.of("Status: ", COL_MUTED),
                        Seg.bold("AMAN", COL_GREEN),
                        Seg.of("   •   Ping: ", COL_DIM),
                        Seg.of(viewer.getPing() + "ms", COL_BLUE));
        Component canvas = renderConfirm(
                "KEMBALI KE HUB",
                "Pastikan kamu tidak sedang combat",
                line1, line2,
                "Ya, ke Hub", "Batal",
                closeAndRunClick(viewer, () -> router.submitHubTransfer(viewer)),
                closeClick(viewer)
        );
        open(viewer, "KEMBALI KE HUB", canvas, CONFIRM_WIDTH, false);
    }

    // -------------------------------------------------------------------------
    // Dialog opening & click dispatch
    // -------------------------------------------------------------------------

    private void open(Player viewer, String headerTitle, Component canvas, int width) {
        open(viewer, headerTitle, canvas, width, true);
    }

    private void open(Player viewer, String headerTitle, Component canvas, int width, boolean showHubButton) {
        ActionButton exit = ActionButton.builder(styledText("Tutup", COL_MUTED, false))
                .width(EXIT_WIDTH)
                .action(DialogAction.customClick((view, audience) -> audience.closeDialog(), SINGLE_USE))
                .build();
        DialogType dialogType;
        if (showHubButton && config.hubEnabled()) {
            ActionButton hubBtn = ActionButton.builder(styledText(config.hubLabel(), COL_AMBER, true))
                    .width(142)
                    .action(DialogAction.customClick((view, audience) -> {
                        if (audience instanceof Player p) {
                            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                                if (p.isOnline()) {
                                    router.openHubConfirm(p);
                                }
                            }, 1L);
                        }
                    }, SINGLE_USE))
                    .build();
            dialogType = DialogType.confirmation(hubBtn, exit);
        } else {
            dialogType = DialogType.notice(exit);
        }
        Component titleComp = styledText(config.serverName(), COL_MUTED, false);
        Dialog dialog = Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(titleComp)
                        .canCloseWithEscape(true)
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        // width + 18 matches the opaque line-0 backdrop masks (594 for 576, 426 for 408)
                        // while keeping FocusableTextWidget's inner wrap width (W - 8) above maxW (577/409).
                        .body(List.of(DialogBody.plainMessage(canvas, Math.min(1024, width + 18))))
                        .build())
                .type(dialogType));
        viewer.showDialog(dialog);
    }

    private TabHooks tabsFor(Player viewer) {
        return new TabHooks(
                switchClick(() -> router.executeSimpleAction(viewer, "open_module", "menu")),
                switchClick(() -> router.executeSimpleAction(viewer, "open_module", "profile")),
                switchClick(() -> router.executeSimpleAction(viewer, "open_module", "map")),
                switchClick(() -> router.executeSimpleAction(viewer, "open_module", "settings")),
                closeClick(viewer)
        );
    }

    private ClickEvent switchClick(Runnable task) {
        return ClickEvent.callback(audience -> {
            if (audience instanceof Player p) {
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (p.isOnline()) {
                        task.run();
                    }
                }, 1L);
            }
        }, SINGLE_USE);
    }

    private ClickEvent closeClick(Player viewer) {
        return ClickEvent.callback(audience -> audience.closeDialog(), SINGLE_USE);
    }

    private ClickEvent closeAndRunClick(Player viewer, Runnable task) {
        return ClickEvent.callback(audience -> {
            audience.closeDialog();
            if (audience instanceof Player p) {
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (p.isOnline()) {
                        task.run();
                    }
                }, 2L);
            }
        }, SINGLE_USE);
    }

    private ClickEvent buttonClick(Player viewer, MenuButtonConfig btn, ProfileSnapshot snap) {
        String type = btn.actionType() == null ? "" : btn.actionType().toLowerCase(Locale.ROOT);
        if (type.equals("open_url")) {
            String resolved = router.resolveConfiguredUrl(btn.command());
            if (InputValidator.isSafeHttpUrl(resolved)) {
                return ClickEvent.openUrl(resolved);
            }
        }
        if (type.equals("open_module") || type.equals("dialog_pay") || type.equals("dialog_msg") || type.equals("confirm_tpa")) {
            return switchClick(() -> router.handleButton(viewer, btn, snap));
        }
        return closeAndRunClick(viewer, () -> router.handleButton(viewer, btn, snap));
    }

    private ClickEvent simpleActionClick(Player viewer, String type, String value) {
        String t = type == null ? "" : type.toLowerCase(Locale.ROOT);
        if (t.equals("open_url")) {
            String resolved = router.resolveConfiguredUrl(value);
            if (InputValidator.isSafeHttpUrl(resolved)) {
                return ClickEvent.openUrl(resolved);
            }
        }
        if (t.equals("open_module")) {
            return switchClick(() -> router.executeSimpleAction(viewer, type, value));
        }
        return closeAndRunClick(viewer, () -> router.executeSimpleAction(viewer, type, value));
    }

    private ClickEvent safeUrlClick(Player viewer, String url) {
        String resolved = router.resolveConfiguredUrl(url);
        if (InputValidator.isSafeHttpUrl(resolved)) {
            return ClickEvent.openUrl(resolved);
        }
        return closeAndRunClick(viewer, () -> router.sendBedrockLink(viewer, resolved));
    }

    // -------------------------------------------------------------------------
    // Helpers (shared accent/icon mapping matching BedrockFormRenderer)
    // -------------------------------------------------------------------------

    private void appendWrappedMmLines(List<List<Seg>> out, List<String> rawLines, Player viewer, int maxLines) {
        String safePlayer = TextUtil.escapeTags(viewer.getName());
        for (String line : rawLines) {
            if (out.size() >= maxLines) {
                break;
            }
            if (line == null || line.isBlank()) {
                out.add(List.of());
                continue;
            }
            String resolved = line.replace("{player}", safePlayer).replace("{server_name}", config.serverName());
            List<Seg> segs = flatten(TextUtil.mm(resolved), COL_MUTED);
            for (List<Seg> wrapped : wrapSegments(segs, SPLIT_TEXT_WIDTH)) {
                if (out.size() >= maxLines) {
                    break;
                }
                out.add(wrapped);
            }
        }
    }

    private static HoverEvent<Component> cardHover(String title, int accent, String detail) {
        String cleanDetail = (detail == null || detail.isBlank()) ? "Klik untuk membuka" : TextUtil.plain(detail).trim();
        return tooltip(title, accentColor(accent), cleanDetail);
    }

    private static String plainExt(String raw) {
        return TextUtil.plain(TextUtil.fromExternal(raw)).trim();
    }

    private static int accentFor(String id) {
        if (id == null) {
            return ACC_SLATE;
        }
        return switch (id.toLowerCase(Locale.ROOT)) {
            // Only 1 featured brass-trimmed card per page; all others use quiet uniform charcoal frames
            case "rtp", "earthrtp", "earth_rtp", "coinshop", "rank" -> ACC_AMBER;
            case "map" -> ACC_EARTH;
            case "skills", "shop", "rewards", "guide", "home", "start", "money", "levels", "vote", "pay" -> ACC_GREEN;
            case "quests", "crates", "team", "team_info", "team_home", "top", "discord", "votes", "kits", "tags", "tpa" -> ACC_BLUE;
            default -> ACC_SLATE;
        };
    }

    private static int rankAccentFor(String id, int index) {
        if (id != null) {
            return switch (id.toLowerCase(Locale.ROOT)) {
                case "member", "default", "duke" -> ACC_SLATE;
                case "king" -> ACC_AMBER;
                case "lord" -> ACC_GREEN;
                case "knight", "paladin" -> ACC_BLUE;
                default -> new int[]{ACC_SLATE, ACC_BLUE, ACC_GREEN, ACC_SLATE}[index % 4];
            };
        }
        return new int[]{ACC_SLATE, ACC_BLUE, ACC_GREEN, ACC_SLATE}[index % 4];
    }

    private static int rankIconFor(String id, String bedrockIcon) {
        if (id != null) {
            int mapped = switch (id.toLowerCase(Locale.ROOT)) {
                case "member", "default" -> IC_USER;
                case "knight" -> IC_SHIELD;
                case "lord" -> IC_KD;
                case "paladin" -> IC_GEM;
                case "duke" -> IC_STAR;
                case "king" -> IC_CROWN;
                default -> -1;
            };
            if (mapped >= 0) {
                return mapped;
            }
        }
        return iconFor("rank", bedrockIcon);
    }

    private static String cardSubtitle(MenuButtonConfig btn, int fallbackMaxLen) {
        if (btn.subtitle() != null && !btn.subtitle().isBlank()) {
            return TextUtil.plain(btn.subtitle()).trim();
        }
        return shortHint(btn.tooltip(), fallbackMaxLen);
    }

    private static int iconFor(String id, String bedrockIcon) {
        if (id != null) {
            int mapped = switch (id.toLowerCase(Locale.ROOT)) {
                case "profile" -> IC_USER;
                case "map", "pw" -> IC_GLOBE;
                case "rtp", "earthrtp", "earth_rtp", "spawn", "teleport" -> IC_COMPASS;
                case "skills" -> IC_SWORD;
                case "jobs", "mined" -> IC_PICK;
                case "quests" -> IC_BOOK;
                case "guide", "start", "commands" -> IC_PAPER;
                case "rules" -> IC_RULES;
                case "backpack", "kits" -> IC_BAG;
                case "team", "team_info", "claim" -> IC_SHIELD;
                case "team_home", "home" -> IC_HOME;
                case "shop", "economy" -> IC_SHOP;
                case "coinshop" -> IC_COIN;
                case "coins" -> IC_GEM;
                case "ah" -> IC_AUCTION;
                case "store" -> IC_STORE;
                case "pay", "money" -> IC_COIN;
                case "tpa", "tpa_list" -> IC_PEARL;
                case "msg", "discord" -> IC_MAIL;
                case "crates" -> IC_CHEST;
                case "rewards" -> IC_VOTE;
                case "vote", "votes" -> IC_VOTE_REAL;
                case "top", "leaderboard" -> IC_TOP;
                case "warps", "tags" -> IC_FLAG;
                case "lottery" -> IC_VOTE;
                case "levels" -> IC_STAR;
                case "settings" -> IC_GEAR;
                case "report", "bug" -> IC_PIN;
                case "rank", "ranks" -> IC_CROWN;
                case "kills" -> IC_KD;
                case "mining" -> IC_MINES;
                case "nether" -> IC_NETHER;
                default -> -1;
            };
            if (mapped >= 0) {
                return mapped;
            }
        }
        if (bedrockIcon != null) {
            String p = bedrockIcon.toLowerCase(Locale.ROOT);
            if (p.contains("emerald") || p.contains("gold_ingot")) return IC_COIN;
            if (p.contains("diamond") && !p.contains("sword") && !p.contains("pick")) return IC_GEM;
            if (p.contains("sword")) return IC_SWORD;
            if (p.contains("pick")) return IC_PICK;
            if (p.contains("helmet")) return IC_CROWN;
            if (p.contains("map")) return IC_GLOBE;
            if (p.contains("compass")) return IC_COMPASS;
            if (p.contains("pearl") || p.contains("ender_eye")) return IC_PEARL;
            if (p.contains("book")) return IC_BOOK;
            if (p.contains("bed")) return IC_HOME;
            if (p.contains("nether_star")) return IC_STAR;
            if (p.contains("setting")) return IC_GEAR;
            if (p.contains("multiplayer") || p.contains("name_tag")) return IC_USER;
            if (p.contains("bundle")) return IC_BAG;
            if (p.contains("lantern") || p.contains("blaze") || p.contains("totem")) return IC_VOTE_REAL;
            if (p.contains("paper")) return IC_PAPER;
        }
        return IC_STAR;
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
        return s.substring(0, cut).trim() + "...";
    }
}
