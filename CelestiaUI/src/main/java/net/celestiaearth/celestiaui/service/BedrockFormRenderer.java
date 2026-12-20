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
 * Renders Bedrock Edition forms with full 1:1 parity to Java CelestiaUI's
 * 576x296 Ore UI Dark canvas (scaled uniformly to 432x222 in ui/server_form.json).
 *
 * Fixed-index button contracts (v3.2.0 — zero static hardcodes, zero factory wrapping):
 *   - §b§c§e§m§1 / §2 (Quick Hub p1/p2):     [0] Hero CTA, [1..8] 2x4 tiles, [9] <, [10] >,
 *                                            [11..14] 4 tabs, [15] hero status+dot, [16] page label      (17)
 *   - §b§c§e§m§3 / §4 (Earth RTP p1/p2):     Same 17-slot contract w/ live cooldown dot & text           (17)
 *   - §b§c§e§m / §b§c§e§w (2x4 Wide Grid):   [0..7] 2x4 wide tiles, [8] <, [9] >, [10..13] 4 tabs,
 *                                            [14] page label                                             (15)
 *   - §b§c§e§p§1 / §2 (Profile self/other):  [0..5] 6 actions, [6..13] 8 KPI labels, [14..17] 4 tabs,
 *                                            [18] status strip + online/offline avatar dot               (19)
 *   - §b§c§e§p (Split View):                 [0..7] 8 right rows, [8..11] 4 tabs                         (12)
 *   - §b§c§e§k (Confirm Modal):              [0] Confirm, [1] Cancel                                     (2)
 *   - §b§c§e§f (Custom Form):                Ore UI Dark themed CustomForm
 */
public final class BedrockFormRenderer {
    private static final String ICON_PREFIX = "textures/celestiaui/icons/";

    // Strictly valid Minecraft color-code pairs (matched in ui/server_form.json, invisible before §r)
    private static final String ACC_GREEN = "\u00A71\u00A7a";
    private static final String ACC_AMBER = "\u00A71\u00A76";
    private static final String ACC_DIS   = "\u00A71\u00A78";
    private static final String ACC_SLATE = "";
    private static final String TAB_TAG   = "\u00A71\u00A79";
    private static final String TAB_ACT   = "\u00A71\u00A79\u00A71\u00A7f";
    private static final String EMPTY_TAG = "\u00A78\u00A70";
    private static final String PG_ON     = "\u00A71\u00A71";

    private final ConfigManager config;
    private final BedrockBridge bridge;
    private final UIRouter router;

    public BedrockFormRenderer(ConfigManager config, BedrockBridge bridge, UIRouter router) {
        this.config = config;
        this.bridge = bridge;
        this.router = router;
    }

    // -------------------------------------------------------------------------
    // Asymmetric Hub: Quick Hub (/cmenu) & Earth RTP (/cearthrtp) — 17 slots
    // -------------------------------------------------------------------------

    public void showQuickHub(Player viewer) {
        showQuickHub(viewer, 0);
    }

    public void showQuickHub(Player viewer, int page) {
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

        String tag = config.bedrockMenuTag() + (curPage == 0 ? "\u00A71" : "\u00A72");
        String title = tag + config.string("quick_hub.bedrock_title", "\u00A7r\u00A7lMENU CEPAT");
        String footer = "\u00A7f\u00A7l" + viewer.getName() + "\u00A7r   \u00A77/kits   /tags   /levels   /crules";

        List<BedrockBridge.FormButtonSpec> specs = new ArrayList<>(17);
        List<Runnable> actions = new ArrayList<>(17);

        // [0] Hero CTA
        String heroStatus;
        if (curPage == 0) {
            final MenuButtonConfig finalRtp = heroRtp;
            specs.add(new BedrockBridge.FormButtonSpec("\u00A7r\u00A7f\u00A7lPILIH LOKASI", ""));
            actions.add(() -> {
                if (finalRtp != null) {
                    router.handleButton(viewer, finalRtp, null);
                } else {
                    router.openEarthRtp(viewer, 0);
                }
            });
            heroStatus = ACC_GREEN + "\u00A7r\u00A7a6 benua siap";
        } else {
            final MenuButtonConfig finalRank = heroRank;
            specs.add(new BedrockBridge.FormButtonSpec("\u00A7r\u00A7f\u00A7lLIHAT RANK", ""));
            actions.add(() -> {
                if (finalRank != null) {
                    router.handleButton(viewer, finalRank, null);
                } else {
                    router.openRanks(viewer);
                }
            });
            int rankCount = config.rankTiers().size();
            heroStatus = ACC_GREEN + "\u00A7r\u00A7a" + (rankCount > 0 ? rankCount : 6) + " rank tersedia";
        }

        // [1..8] Right 2x4 tile buttons (quiet uniform Ore UI dark charcoal, matching Java image-29.png)
        for (int i = 0; i < 8; i++) {
            int idx = start + i;
            if (idx < end) {
                MenuButtonConfig btn = tileButtons.get(idx);
                specs.add(new BedrockBridge.FormButtonSpec(
                        hubTileLabel(ACC_SLATE, btn.label(), btn.displaySubtitle()),
                        iconPathFor(btn.id(), btn.bedrockIcon())
                ));
                actions.add(() -> router.handleButton(viewer, btn, null));
            } else {
                addEmptySlot(specs, actions);
            }
        }

        // [9] Prev '<', [10] Next '>'
        final int pPrev = Math.max(0, curPage - 1);
        final int pNext = Math.min(totalPages - 1, curPage + 1);
        specs.add(new BedrockBridge.FormButtonSpec(curPage > 0 ? PG_ON : EMPTY_TAG, ""));
        actions.add(() -> showQuickHub(viewer, pPrev));
        specs.add(new BedrockBridge.FormButtonSpec(curPage + 1 < totalPages ? PG_ON : EMPTY_TAG, ""));
        actions.add(() -> showQuickHub(viewer, pNext));

        // [11..14] Top-right 4 nav tabs
        appendNavTabs(viewer, specs, actions, "menu");

        // [15] Dynamic hero status + dot, [16] Dynamic page label
        specs.add(new BedrockBridge.FormButtonSpec(heroStatus, ""));
        actions.add(() -> showQuickHub(viewer, curPage));
        specs.add(new BedrockBridge.FormButtonSpec((curPage + 1) + " / " + totalPages, ""));
        actions.add(() -> showQuickHub(viewer, curPage));

        // [17] Bottom bar "Kembali ke Hub" button (next to Tutup)
        appendHubButton(viewer, specs, actions);

        send(viewer, title, footer, specs, actions);
    }

    public void showEarthRtp(Player viewer, List<EarthRtpDestination> dests) {
        showEarthRtp(viewer, dests, 0);
    }

    public void showEarthRtp(Player viewer, List<EarthRtpDestination> dests, int page) {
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

        String tag = config.bedrockMenuTag() + (curPage == 0 ? "\u00A73" : "\u00A74");
        String title = tag + config.string("earth_rtp.bedrock_title", "\u00A7r\u00A7lEARTH RTP");
        String footer = curPage == 0
                ? "\u00A77Pilih benua di kanan untuk teleport acak"
                : "\u00A77Mining, Nether, dan The End memakai BetterRTP";

        List<BedrockBridge.FormButtonSpec> specs = new ArrayList<>(17);
        List<Runnable> actions = new ArrayList<>(17);

        // [0] Hero CTA
        String heroStatus;
        if (curPage == 0) {
            final EarthRtpDestination finalEarthGui = earthGui;
            specs.add(new BedrockBridge.FormButtonSpec("\u00A7r\u00A7f\u00A7lGUI /EARTHRTP", ""));
            actions.add(() -> {
                if (finalEarthGui != null) {
                    router.executeEarthRtp(viewer, finalEarthGui);
                } else {
                    router.executePlayerCommand(viewer, "earthrtp");
                }
            });
            heroStatus = anyCd == 0
                    ? ACC_GREEN + "\u00A7r\u00A7aSemua benua siap"
                    : ACC_DIS + "\u00A7r\u00A7c" + anyCd + " lokasi cooldown";
        } else {
            specs.add(new BedrockBridge.FormButtonSpec("\u00A7r\u00A7f\u00A7lKE 6 BENUA", ""));
            actions.add(() -> showEarthRtp(viewer, dests, 0));
            heroStatus = ACC_GREEN + "\u00A7r\u00A7a" + dims.size() + " dimensi aktif";
        }

        // [1..8] Tiles
        int filled = 0;
        if (curPage == 0) {
            for (EarthRtpDestination d : continents) {
                if (filled >= 8) break;
                addEarthTile(viewer, dests, curPage, d, specs, actions);
                filled++;
            }
            if (!dims.isEmpty() && filled < 8) {
                specs.add(new BedrockBridge.FormButtonSpec(
                        hubTileLabel(ACC_SLATE, "Dimensi Lain", "Mining, Nether, End"),
                        ICON_PREFIX + "mines"
                ));
                actions.add(() -> showEarthRtp(viewer, dests, 1));
                filled++;
            }
            if (rtpGui != null && filled < 8) {
                addEarthTile(viewer, dests, curPage, rtpGui, specs, actions);
                filled++;
            }
        } else {
            for (EarthRtpDestination d : dims) {
                if (filled >= 8) break;
                addEarthTile(viewer, dests, curPage, d, specs, actions);
                filled++;
            }
            if (rtpGui != null && filled < 8) {
                addEarthTile(viewer, dests, curPage, rtpGui, specs, actions);
                filled++;
            }
        }
        while (filled < 8) {
            addEmptySlot(specs, actions);
            filled++;
        }

        // [9] Prev '<', [10] Next '>'
        specs.add(new BedrockBridge.FormButtonSpec(curPage > 0 ? PG_ON : EMPTY_TAG, ""));
        actions.add(() -> showEarthRtp(viewer, dests, 0));
        specs.add(new BedrockBridge.FormButtonSpec(curPage + 1 < totalPages ? PG_ON : EMPTY_TAG, ""));
        actions.add(() -> showEarthRtp(viewer, dests, totalPages - 1));

        // [11..14] Tabs
        appendNavTabs(viewer, specs, actions, "");

        // [15] Dynamic hero status + dot (green ready / rose cooldown), [16] Dynamic page label
        specs.add(new BedrockBridge.FormButtonSpec(heroStatus, ""));
        actions.add(() -> showEarthRtp(viewer, dests, curPage));
        specs.add(new BedrockBridge.FormButtonSpec((curPage + 1) + " / " + totalPages, ""));
        actions.add(() -> showEarthRtp(viewer, dests, curPage));

        // [17] Bottom bar "Kembali ke Hub" button (next to Tutup)
        appendHubButton(viewer, specs, actions);

        send(viewer, title, footer, specs, actions);
    }

    private void addEarthTile(
            Player viewer,
            List<EarthRtpDestination> dests,
            int page,
            EarthRtpDestination dest,
            List<BedrockBridge.FormButtonSpec> specs,
            List<Runnable> actions
    ) {
        String rem = dest.isRtpAction() ? router.earthRtpCooldownRemaining(viewer, dest) : "";
        boolean onCd = !rem.isEmpty();
        String acc;
        String sub;
        if (onCd) {
            acc = ACC_DIS;
            sub = "Tunggu " + rem;
        } else if (dest.isRtpAction()) {
            acc = ACC_GREEN;
            sub = "Siap teleport";
        } else {
            acc = ACC_SLATE;
            sub = dest.subtitle().isBlank() ? "Menu bawaan" : dest.subtitle();
        }
        String iconKey = switch (dest.id().toLowerCase(Locale.ROOT)) {
            case "northamerica" -> "cont_na";
            case "southamerica" -> "cont_sa";
            case "europe" -> "cont_eu";
            case "africa" -> "cont_af";
            case "asia" -> "cont_as";
            case "australia" -> "cont_au";
            case "rtp_gui" -> "warps";
            case "mining" -> "mines";
            case "nether" -> "nether";
            case "the_end" -> "pw";
            default -> "rtp";
        };
        specs.add(new BedrockBridge.FormButtonSpec(
                hubTileLabel(acc, dest.label(), sub, onCd),
                ICON_PREFIX + iconKey
        ));
        actions.add(() -> {
            router.executeEarthRtp(viewer, dest);
            if (onCd) {
                showEarthRtp(viewer, dests, page);
            }
        });
    }

    // -------------------------------------------------------------------------
    // Dedicated /profile Passport (§b§c§e§p§1 self live_player_renderer / §2 other) — 19 slots
    // -------------------------------------------------------------------------

    public void showProfile(Player viewer, ProfileSnapshot snap) {
        String subTag = snap.self() ? "\u00A71" : "\u00A72";
        String title = config.bedrockProfileTag() + subTag + config.string("profile.bedrock_title", "\u00A7r\u00A7lPROFIL PEMAIN");
        String rankClean = shortHint(TextUtil.externalToBedrock(snap.rank()), 18);
        String tagClean = snap.tag() == null || snap.tag().isBlank()
                ? ""
                : "  " + shortHint(TextUtil.externalToBedrock(snap.tag()), 14);
        String lvlClean = snap.levelBadge() == null || snap.levelBadge().isBlank()
                ? ""
                : "   " + shortHint(TextUtil.externalToBedrock(snap.levelBadge()), 12);

        // Top card: 2 lines (Name + Rank/Tag) — right of live_player_renderer pedestal
        String content = "\u00A7f\u00A7l" + shortHint(snap.name(), 22) + "\u00A7r\n"
                + "\u00A7f" + rankClean + tagClean;

        // Lower recessed status strip + avatar corner dot (button[18])
        String statusDotTag = snap.online() ? ACC_GREEN : ACC_DIS;
        String statusText = statusDotTag + "\u00A7r"
                + (snap.online() ? "\u00A7a\u00A7lOnline" : "\u00A77Offline")
                + "\u00A7r   \u00A77Main: \u00A7f" + shortHint(snap.playtime(), 14) + lvlClean;

        List<BedrockBridge.FormButtonSpec> specs = new ArrayList<>(19);
        List<Runnable> actions = new ArrayList<>(19);

        // [0..5] Up to 6 right horizontal action buttons
        List<MenuButtonConfig> visibleBtns = new ArrayList<>();
        for (MenuButtonConfig btn : config.profileButtons()) {
            if (btn.isVisibleFor(snap.self())) {
                visibleBtns.add(btn);
            }
        }
        for (int i = 0; i < 6; i++) {
            if (i < visibleBtns.size()) {
                MenuButtonConfig btn = visibleBtns.get(i);
                specs.add(new BedrockBridge.FormButtonSpec(
                        hubTileLabel(ACC_SLATE, btn.label(), btn.displaySubtitle()),
                        iconPathFor(btn.id(), btn.bedrockIcon())
                ));
                actions.add(() -> router.handleButton(viewer, btn, snap));
            } else {
                addEmptySlot(specs, actions);
            }
        }

        // [6..13] 8 KPI stat labels (mapped to baked Nautical 7x7 icons)
        String[] kpis = {
                "\u00A77SALDO\n\u00A7a\u00A7l" + shortHint(TextUtil.externalToBedrock(snap.money()), 14),
                "\u00A77KOIN\n\u00A76\u00A7l" + shortHint(TextUtil.externalToBedrock(snap.coins()), 14),
                "\u00A77TIM\n\u00A7f\u00A7l" + shortHint(TextUtil.externalToBedrock(snap.team()), 14),
                "\u00A77KLAIM\n\u00A7f\u00A7l" + shortHint(TextUtil.externalToBedrock(snap.claimBlocks()), 14),
                "\u00A77DAYA SKILL\n\u00A7b\u00A7l" + shortHint(TextUtil.externalToBedrock(snap.auraPower()), 14),
                "\u00A77PEKERJAAN\n\u00A7f\u00A7l" + shortHint(TextUtil.externalToBedrock(snap.jobs()), 14),
                "\u00A77TOTAL VOTE\n\u00A7f\u00A7l" + shortHint(TextUtil.externalToBedrock(snap.votes()), 14),
                "\u00A77KILL / DEATH\n\u00A7c\u00A7l" + snap.kills() + " / " + snap.deaths(),
        };
        for (String kpi : kpis) {
            specs.add(new BedrockBridge.FormButtonSpec(kpi, ""));
            actions.add(() -> showProfile(viewer, snap));
        }

        // [14..17] 4 nav tabs
        appendNavTabs(viewer, specs, actions, snap.self() ? "profile" : "");

        // [18] Status strip + online/offline avatar dot flag
        specs.add(new BedrockBridge.FormButtonSpec(statusText, ""));
        actions.add(() -> showProfile(viewer, snap));

        // [19] Bottom bar "Kembali ke Hub" button (next to Tutup)
        appendHubButton(viewer, specs, actions);

        send(viewer, title, content, specs, actions);
    }

    // -------------------------------------------------------------------------
    // Standalone 2x4 Wide Card Grid (§b§c§e§m / §b§c§e§w) — 16 slots
    // -------------------------------------------------------------------------

    private record TileEntry(String label, String icon, Runnable action) {}

    private void sendWideGrid(
            Player viewer,
            String title,
            String footer,
            List<TileEntry> allTiles,
            int page,
            String activeTab,
            java.util.function.IntConsumer onPage
    ) {
        int pageSize = 8;
        int totalPages = Math.max(1, (allTiles.size() + pageSize - 1) / pageSize);
        int curPage = Math.max(0, Math.min(page, totalPages - 1));
        int start = curPage * pageSize;
        int end = Math.min(allTiles.size(), start + pageSize);

        List<BedrockBridge.FormButtonSpec> specs = new ArrayList<>(15);
        List<Runnable> actions = new ArrayList<>(15);

        // [0..7] 8 wide tiles
        for (int i = 0; i < 8; i++) {
            int idx = start + i;
            if (idx < end) {
                TileEntry t = allTiles.get(idx);
                specs.add(new BedrockBridge.FormButtonSpec(t.label(), t.icon()));
                actions.add(t.action());
            } else {
                addEmptySlot(specs, actions);
            }
        }

        // [8] Prev '<', [9] Next '>'
        final int pPrev = Math.max(0, curPage - 1);
        final int pNext = Math.min(totalPages - 1, curPage + 1);
        specs.add(new BedrockBridge.FormButtonSpec(curPage > 0 ? PG_ON : EMPTY_TAG, ""));
        actions.add(() -> onPage.accept(pPrev));
        specs.add(new BedrockBridge.FormButtonSpec(curPage + 1 < totalPages ? PG_ON : EMPTY_TAG, ""));
        actions.add(() -> onPage.accept(pNext));

        // [10..13] 4 nav tabs
        appendNavTabs(viewer, specs, actions, activeTab);

        // [14] Dynamic page label centered between < and >
        specs.add(new BedrockBridge.FormButtonSpec((curPage + 1) + " / " + totalPages, ""));
        actions.add(() -> onPage.accept(curPage));

        // [15] Bottom bar "Kembali ke Hub" button (next to Tutup)
        appendHubButton(viewer, specs, actions);

        send(viewer, title, footer, specs, actions);
    }

    public void showWelcome(Player viewer) {
        String title = config.bedrockMenuTag() + config.string("welcome.bedrock_title", "\u00A7r\u00A7lSELAMAT DATANG");
        String footer = "\u00A76\u00A7l" + config.serverName().toUpperCase(Locale.ROOT)
                + "\u00A7r   \u00A77Halo, \u00A7f\u00A7l" + viewer.getName() + "!\n"
                + "\u00A7r\u00A77Jelajahi peta bumi, bangun tim, & buka /cmenu kapan saja.";

        List<TileEntry> tiles = new ArrayList<>();
        for (MenuButtonConfig btn : config.welcomeButtons()) {
            tiles.add(new TileEntry(
                    wideTileLabel(ACC_SLATE, btn.label(), btn.displaySubtitle()),
                    iconPathFor(btn.id(), btn.bedrockIcon()),
                    () -> router.handleButton(viewer, btn, null)
            ));
        }
        tiles.add(new TileEntry(
                wideTileLabel(ACC_GREEN, config.string("welcome.exit_label", "Mulai Main"), "Tutup & mulai main"),
                ICON_PREFIX + "farming",
                () -> {}
        ));
        sendWideGrid(viewer, title, footer, tiles, 0, "", p -> showWelcome(viewer));
    }

    public void showVote(Player viewer, String totalVotes) {
        String title = config.bedrockMenuTag() + config.string("vote.bedrock_title", "\u00A7r\u00A7lVOTE SERVER");
        String footer = "\u00A7a\u00A7lVOTE HARIAN\u00A7r   \u00A77Total Vote Kamu: \u00A7a\u00A7l" + totalVotes + "\n"
                + "\u00A7r\u00A77Klik kartu situs di atas untuk membuka tautan vote di browser.";

        List<VoteLinkConfig> links = config.voteLinks();
        List<TileEntry> tiles = new ArrayList<>();
        for (VoteLinkConfig link : links) {
            tiles.add(new TileEntry(
                    wideTileLabel(ACC_SLATE, link.label(), link.tooltip().isBlank() ? "Buka situs vote" : link.tooltip()),
                    ICON_PREFIX + "dailyrewards",
                    () -> router.sendBedrockLink(viewer, link.url())
            ));
        }
        sendWideGrid(viewer, title, footer, tiles, 0, "", p -> showVote(viewer, totalVotes));
    }

    public void showMap(Player viewer, List<PersonalWaypoint> personalWaypoints) {
        showMap(viewer, personalWaypoints, 0);
    }

    public void showMap(Player viewer, List<PersonalWaypoint> personalWaypoints, int page) {
        Location loc = viewer.getLocation();
        String worldName = loc.getWorld() == null ? "world" : loc.getWorld().getName();
        String mapUrl = DirectionUtil.buildSquaremapUrl(config, loc);

        String title = config.bedrockMapTag() + config.string("map.bedrock_title", "\u00A7r\u00A7lPETA DUNIA");

        // Exact 2-line Java showMap footer (coords + world + facing + biome + personal waypoints)
        StringBuilder line1 = new StringBuilder();
        line1.append("\u00A7a\u00A7lX ").append(loc.getBlockX())
                .append("  Y ").append(loc.getBlockY())
                .append("  Z ").append(loc.getBlockZ())
                .append("\u00A7r   \u00A7f").append(DirectionUtil.formatWorld(worldName))
                .append("   \u00A7b").append(DirectionUtil.shortFacing(loc.getYaw()))
                .append("   \u00A77").append(DirectionUtil.formatBiome(loc));

        StringBuilder line2 = new StringBuilder();
        if (!personalWaypoints.isEmpty()) {
            line2.append("\u00A76\u00A7lTitik (").append(personalWaypoints.size())
                    .append("/").append(config.maxPersonalWaypoints()).append("): \u00A7r\u00A77");
            for (int i = 0; i < personalWaypoints.size(); i++) {
                PersonalWaypoint wp = personalWaypoints.get(i);
                if (i > 0) line2.append("   ");
                String dist = wp.world().equals(worldName)
                        ? DirectionUtil.horizontalDistance(loc, wp.x(), wp.z()) + "m"
                        : DirectionUtil.formatWorld(wp.world());
                line2.append(wp.name()).append(" (").append(dist).append(")");
            }
        } else {
            line2.append("\u00A77Belum ada titik pribadi. Pilih Simpan Lokasi untuk mencatat.");
        }
        String footer = line1 + "\n" + line2;

        List<TileEntry> tiles = new ArrayList<>();
        tiles.add(new TileEntry(
                wideTileLabel(ACC_GREEN, "Buka Peta Web", "Squaremap interaktif"),
                ICON_PREFIX + "rtp",
                () -> router.sendBedrockLink(viewer, mapUrl)
        ));
        tiles.add(new TileEntry(
                wideTileLabel(ACC_SLATE, "Bagikan Lokasi", "Tampilkan di chat"),
                ICON_PREFIX + "warps",
                () -> router.sendPrefixed(viewer,
                        "<#94A3B8>Salin koordinatmu:</#94A3B8> <#F1F5F9>" + router.formatShareCoords(viewer) + "</#F1F5F9>")
        ));

        for (WaypointConfig wp : config.serverWaypoints()) {
            String sub = wp.tooltip();
            if (wp.showDistance() && !wp.world().isBlank() && wp.world().equalsIgnoreCase(worldName)) {
                sub = "Jarak " + DirectionUtil.horizontalDistance(loc, wp.x(), wp.z()) + " blok";
            }
            tiles.add(new TileEntry(
                    wideTileLabel(ACC_SLATE, wp.label(), sub),
                    iconPathFor(wp.id(), wp.bedrockIcon()),
                    () -> router.executePlayerCommand(viewer, wp.command())
            ));
        }

        if (config.maxPersonalWaypoints() > 0) {
            tiles.add(new TileEntry(
                    wideTileLabel(ACC_GREEN, "Simpan Lokasi", "Catat titik pribadi"),
                    ICON_PREFIX + "dungeon",
                    () -> router.openAddWaypoint(viewer)
            ));
            if (!personalWaypoints.isEmpty()) {
                tiles.add(new TileEntry(
                        wideTileLabel(ACC_SLATE, "Kelola Titik", "Hapus titik tersimpan"),
                        ICON_PREFIX + "help",
                        () -> router.openManageWaypoints(viewer)
                ));
            }
        }

        sendWideGrid(viewer, title, footer, tiles, page, "map", p -> showMap(viewer, personalWaypoints, p));
    }

    public void showGuideMenu(Player viewer, List<GuideTopicConfig> topics) {
        showGuideMenu(viewer, topics, 0);
    }

    public void showGuideMenu(Player viewer, List<GuideTopicConfig> topics, int page) {
        String title = config.bedrockMenuTag() + config.string("guide.bedrock_title", "\u00A7r\u00A7lPANDUAN SERVER");
        String footer = "\u00A76\u00A7lPANDUAN " + config.serverName().toUpperCase(Locale.ROOT)
                + "\u00A7r   \u00A77" + topics.size() + " topik tersedia\n"
                + "\u00A7r\u00A77Pilih kartu topik di atas untuk membaca ringkasan cara bermain.";

        List<TileEntry> tiles = new ArrayList<>();
        for (int i = 0; i < topics.size(); i++) {
            final int idx = i;
            GuideTopicConfig topic = topics.get(i);
            tiles.add(new TileEntry(
                    wideTileLabel(ACC_SLATE, topic.label(), topic.tooltip()),
                    iconPathFor(topic.id(), topic.bedrockIcon()),
                    () -> router.openGuideTopic(viewer, idx)
            ));
        }
        sendWideGrid(viewer, title, footer, tiles, page, "", p -> showGuideMenu(viewer, topics, p));
    }

    public void showTeleportHub(Player viewer) {
        showTeleportHub(viewer, 0);
    }

    public void showTeleportHub(Player viewer, int page) {
        String title = config.bedrockMenuTag() + config.string("teleport.bedrock_title", "\u00A7r\u00A7lHUB TELEPORT");
        String footer = "\u00A76\u00A7lNAVIGASI & TPA\u00A7r   \u00A77Ketik /ctpa <nama> untuk TPA langsung\n"
                + "\u00A7r\u00A77Pilih tujuan cepat atau kelola permintaan teleport di atas.";

        List<TileEntry> tiles = new ArrayList<>();
        tiles.add(new TileEntry(
                wideTileLabel(ACC_SLATE, "Minta TPA", "Pilih pemain online"),
                ICON_PREFIX + "pw",
                () -> router.openTpaPlayerList(viewer, 0)
        ));
        tiles.add(new TileEntry(
                wideTileLabel(ACC_GREEN, "Terima TPA", "Setujui permintaan"),
                ICON_PREFIX + "farming",
                () -> router.executePlayerCommand(viewer, config.string("teleport.accept_command", "tpaccept"))
        ));
        tiles.add(new TileEntry(
                wideTileLabel(ACC_SLATE, "Tolak TPA", "Tolak permintaan"),
                ICON_PREFIX + "weaponskins",
                () -> router.executePlayerCommand(viewer, config.string("teleport.deny_command", "tpdeny"))
        ));
        for (MenuButtonConfig btn : config.teleportShortcuts()) {
            tiles.add(new TileEntry(
                    wideTileLabel(ACC_SLATE, btn.label(), btn.displaySubtitle()),
                    iconPathFor(btn.id(), btn.bedrockIcon()),
                    () -> router.handleButton(viewer, btn, null)
            ));
        }
        sendWideGrid(viewer, title, footer, tiles, page, "", p -> showTeleportHub(viewer, p));
    }

    public void showRanks(Player viewer, String currentRank, List<RankTierConfig> tiers) {
        showRanks(viewer, currentRank, tiers, 0);
    }

    public void showRanks(Player viewer, String currentRank, List<RankTierConfig> tiers, int page) {
        String title = config.bedrockMenuTag() + config.string("rank.bedrock_title", "\u00A7r\u00A7lDAFTAR RANK");
        String footer = "\u00A77Rank Aktif: \u00A76\u00A7l" + TextUtil.externalToBedrock(currentRank)
                + "\u00A7r   \u00A78Beli: \u00A7f/coinshopranks - /store";

        List<TileEntry> tiles = new ArrayList<>();
        for (int i = 0; i < tiers.size(); i++) {
            final int idx = i;
            RankTierConfig tier = tiers.get(i);
            boolean isTopTier = "king".equalsIgnoreCase(tier.id());
            String acc = isTopTier ? ACC_AMBER : ACC_SLATE;
            String sub = !tier.price().isBlank() ? tier.price() : tier.summary();
            tiles.add(new TileEntry(
                    wideTileLabel(acc, tier.name(), sub),
                    rankIconPathFor(tier.id(), tier.bedrockIcon()),
                    () -> router.openRankDetail(viewer, idx)
            ));
        }
        String store = config.storeUrl();
        if (config.bool("rank.show_store_button", false) && !store.isBlank()) {
            tiles.add(new TileEntry(
                    wideTileLabel(ACC_GREEN, "Buka Toko Web", "Buka toko di browser"),
                    ICON_PREFIX + "store",
                    () -> router.sendBedrockLink(viewer, store)
            ));
        }
        sendWideGrid(viewer, title, footer, tiles, page, "", p -> showRanks(viewer, currentRank, tiers, p));
    }

    // -------------------------------------------------------------------------
    // Split View (§b§c§e§p): fixed 8 right rows + 4 tabs = 12 buttons
    // -------------------------------------------------------------------------

    private void sendSplit(
            Player viewer,
            String title,
            String leftContent,
            List<TileEntry> rows,
            String activeTab
    ) {
        List<BedrockBridge.FormButtonSpec> specs = new ArrayList<>(12);
        List<Runnable> actions = new ArrayList<>(12);

        for (int i = 0; i < 8; i++) {
            if (i < rows.size()) {
                TileEntry r = rows.get(i);
                specs.add(new BedrockBridge.FormButtonSpec(r.label(), r.icon()));
                actions.add(r.action());
            } else {
                addEmptySlot(specs, actions);
            }
        }
        appendNavTabs(viewer, specs, actions, activeTab);
        // [12] Bottom bar "Kembali ke Hub" button (next to Tutup)
        appendHubButton(viewer, specs, actions);
        send(viewer, title, leftContent, specs, actions);
    }

    public void showRules(Player viewer) {
        String title = config.bedrockProfileTag() + config.string("rules.bedrock_title", "\u00A7r\u00A7lATURAN SERVER");
        String content = "\u00A76\u00A7lATURAN " + config.serverName().toUpperCase(Locale.ROOT) + "\u00A7r\n\n"
                + joinBedrock(config.stringList("rules.lines"));

        List<TileEntry> rows = List.of(
                new TileEntry(rowLabel(ACC_AMBER, config.string("rules.agree_label", "Saya Setuju")), ICON_PREFIX + "farming", () -> router.handleAgreeRules(viewer)),
                new TileEntry(rowLabel(ACC_SLATE, config.string("rules.exit_label", "Tutup")), ICON_PREFIX + "help", () -> {})
        );
        sendSplit(viewer, title, content, rows, "");
    }

    public void showChangelog(Player viewer) {
        String title = config.bedrockProfileTag() + config.string("changelog.bedrock_title", "\u00A7r\u00A7lCATATAN PEMBARUAN");
        String content = "\u00A76\u00A7lPEMBARUAN TERBARU\u00A7r\n\n" + joinBedrock(config.stringList("changelog.lines"));

        List<TileEntry> rows = List.of(
                new TileEntry(rowLabel(ACC_SLATE, config.string("changelog.discord_label", "Discord")), ICON_PREFIX + "npc", () -> router.sendBedrockLink(viewer, config.discordUrl())),
                new TileEntry(rowLabel(ACC_AMBER, config.string("changelog.store_label", "Toko")), ICON_PREFIX + "store", () -> router.sendBedrockLink(viewer, config.storeUrl()))
        );
        sendSplit(viewer, title, content, rows, "");
    }

    public void showManageWaypoints(Player viewer, List<PersonalWaypoint> waypoints) {
        String title = config.bedrockProfileTag() + "\u00A7r\u00A7lKELOLA TITIK";
        StringBuilder sb = new StringBuilder("\u00A7b\u00A7lTITIK PRIBADI\u00A7r\n\n\u00A77Pilih titik di kanan untuk menghapusnya.\n\u00A78(Hanya catatan jarak, tanpa teleport gratis.)");
        for (PersonalWaypoint wp : waypoints) {
            sb.append("\n\u00A78• \u00A7f").append(wp.name())
                    .append(" \u00A77X ").append(wp.x()).append(", Z ").append(wp.z());
        }

        List<TileEntry> rows = new ArrayList<>();
        int maxWp = Math.min(7, waypoints.size());
        for (int i = 0; i < maxWp; i++) {
            final int idx = i;
            PersonalWaypoint wp = waypoints.get(i);
            rows.add(new TileEntry(rowLabel(ACC_SLATE, "Hapus: " + wp.name()), ICON_PREFIX + "dungeon", () -> router.deleteWaypoint(viewer, idx)));
        }
        rows.add(new TileEntry(rowLabel(ACC_AMBER, "Kembali ke Peta"), ICON_PREFIX + "rtp", () -> router.openMap(viewer)));
        sendSplit(viewer, title, sb.toString(), rows, "map");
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

        List<TileEntry> rows = new ArrayList<>();
        boolean hasAction = !topic.actionLabel().isBlank()
                && !topic.actionType().equalsIgnoreCase("none")
                && !topic.actionCommand().isBlank();
        if (hasAction) {
            rows.add(new TileEntry(rowLabel(ACC_AMBER, topic.actionLabel()), ICON_PREFIX + "levels", () -> router.executeSimpleAction(viewer, topic.actionType(), topic.actionCommand())));
        }
        rows.add(new TileEntry(rowLabel(ACC_SLATE, "Kembali ke Panduan"), ICON_PREFIX + "help", () -> router.openGuide(viewer)));
        sendSplit(viewer, title, sb.toString(), rows, "");
    }

    public void showTpaPlayerList(Player viewer, List<String> names, int page, int totalPages, int totalOnline) {
        String title = config.bedrockProfileTag() + "\u00A7r\u00A7lPILIH PEMAIN TPA";
        String content = "\u00A7b\u00A7lPEMAIN ONLINE\u00A7r\n"
                + "\u00A77Tersedia: \u00A7f" + totalOnline + " \u00A78| \u00A77Hal. \u00A7b" + (page + 1) + "\u00A77/\u00A7f" + totalPages + "\n\n"
                + (names.isEmpty()
                ? "\u00A77Tidak ada pemain online lain yang bisa dikirimi TPA saat ini."
                : "\u00A77Ketuk nama pemain di kanan untuk konfirmasi TPA.");

        List<TileEntry> rows = new ArrayList<>();
        int maxNames = Math.min(5, names.size());
        for (int i = 0; i < maxNames; i++) {
            final String name = names.get(i);
            rows.add(new TileEntry(rowLabel(ACC_SLATE, name), ICON_PREFIX + "user", () -> router.openTpaDirect(viewer, name)));
        }
        if (page > 0) {
            rows.add(new TileEntry(rowLabel(ACC_SLATE, "« Sebelumnya"), ICON_PREFIX + "warps", () -> router.openTpaPlayerList(viewer, page - 1)));
        }
        if (page + 1 < totalPages) {
            rows.add(new TileEntry(rowLabel(ACC_SLATE, "Berikutnya »"), ICON_PREFIX + "warps", () -> router.openTpaPlayerList(viewer, page + 1)));
        }
        rows.add(new TileEntry(rowLabel(ACC_AMBER, "Kembali"), ICON_PREFIX + "rtp", () -> router.openTeleportHub(viewer)));
        sendSplit(viewer, title, content, rows, "");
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

        List<TileEntry> rows = new ArrayList<>();
        int maxBoards = Math.min(7, boards.size());
        for (int i = 0; i < maxBoards; i++) {
            final int idx = i;
            LeaderboardConfig b = boards.get(i);
            boolean active = (i == activeIndex);
            String acc = active ? ACC_AMBER : ACC_SLATE;
            rows.add(new TileEntry(
                    rowLabel(acc, (active ? "▸ " : "") + TextUtil.plain(b.label())),
                    iconPathFor(b.id(), b.bedrockIcon()),
                    () -> router.openTop(viewer, idx)
            ));
        }
        rows.add(new TileEntry(rowLabel(ACC_SLATE, "GUI Lengkap"), ICON_PREFIX + "leaderboards", () -> router.executePlayerCommand(viewer, "leaderboards")));
        sendSplit(viewer, title, sb.toString(), rows, "");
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

        List<TileEntry> rows = new ArrayList<>();
        boolean hasAction = !tier.actionLabel().isBlank()
                && !tier.actionType().equalsIgnoreCase("none")
                && !tier.actionValue().isBlank();
        if (hasAction) {
            rows.add(new TileEntry(rowLabel(ACC_AMBER, tier.actionLabel()), ICON_PREFIX + "store", () -> router.executeSimpleAction(viewer, tier.actionType(), tier.actionValue())));
            if (!tier.actionValue().equalsIgnoreCase("store")) {
                rows.add(new TileEntry(rowLabel(ACC_SLATE, "Beli Coins (/store)"), ICON_PREFIX + "coinshop", () -> router.executePlayerCommand(viewer, "store")));
            }
        }
        rows.add(new TileEntry(rowLabel(ACC_SLATE, "Kembali ke Rank"), ICON_PREFIX + "crown", () -> router.openRanks(viewer)));
        sendSplit(viewer, title, sb.toString(), rows, "");
    }

    // -------------------------------------------------------------------------
    // Confirm Modal (§b§c§e§k) & Custom Forms (§b§c§e§f)
    // -------------------------------------------------------------------------

    public void showTpaConfirm(Player viewer, String targetName) {
        String title = config.bedrockConfirmTag() + "\u00A7r\u00A7lKONFIRMASI TPA";
        String content = "\u00A7fKirim permintaan teleport ke \u00A7b\u00A7l" + targetName
                + "\u00A7r\u00A7f?\n\u00A77Pemain harus menyetujui permintaanmu terlebih dahulu.";
        List<BedrockBridge.FormButtonSpec> specs = List.of(
                new BedrockBridge.FormButtonSpec("\u00A7r\u00A7f\u00A7lYa, Kirim", ""),
                new BedrockBridge.FormButtonSpec("\u00A7r\u00A7fBatal", "")
        );
        bridge.sendSimpleForm(viewer, title, content, specs, idx -> {
            if (idx == 0) {
                router.submitTpa(viewer, targetName);
            }
        });
    }

    public void showHubConfirm(Player viewer, String targetServer, int combatSecs) {
        String title = config.bedrockConfirmTag() + "\u00A7r\u00A7lKEMBALI KE HUB";
        String statusLine = combatSecs > 0
                ? "\u00A7dStatus: \u00A7lCOMBAT (" + combatSecs + "s)\u00A7r\u00A77 — tunggu selesai!"
                : "\u00A7aStatus: \u00A7lAMAN\u00A7r\u00A78   •   \u00A77Ping: \u00A7b" + viewer.getPing() + "ms";
        String content = "\u00A7fPindah ke server \u00A76\u00A7l" + targetServer
                + "\u00A7r\u00A7f?\n" + statusLine;
        List<BedrockBridge.FormButtonSpec> specs = List.of(
                new BedrockBridge.FormButtonSpec("\u00A7r\u00A7f\u00A7lYa, ke Hub", ""),
                new BedrockBridge.FormButtonSpec("\u00A7r\u00A7fBatal", "")
        );
        bridge.sendSimpleForm(viewer, title, content, specs, idx -> {
            if (idx == 0) {
                router.submitHubTransfer(viewer);
            }
        });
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
                "\u00A77Kirim pesan pribadi ke \u00A7f\u00A7l" + targetName,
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
                "\u00A77Koordinat saat ini: \u00A7aX " + loc.getBlockX() + "  Y " + loc.getBlockY() + "  Z " + loc.getBlockZ(),
                "Nama titik pribadi",
                "Contoh: Rumah Pantai",
                "",
                name -> router.submitAddWaypoint(viewer, name)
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

    public void showReportForm(Player viewer, List<String> categories, int defaultIdx, String prefillTarget) {
        String title = config.bedrockFormTag() + config.string("report.bedrock_title", "\u00A7r\u00A7lLAPORAN & BUG");
        String info = "\u00A77Isi laporan dengan jelas dan jujur. Laporan palsu dapat dikenai sanksi.";
        bridge.sendReportForm(viewer, title, info, categories, defaultIdx, prefillTarget,
                (catIdx, target, detail) -> router.submitReport(viewer, catIdx, target, detail));
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private void appendHubButton(
            Player viewer,
            List<BedrockBridge.FormButtonSpec> specs,
            List<Runnable> actions
    ) {
        if (config.hubEnabled()) {
            specs.add(new BedrockBridge.FormButtonSpec("\u00A7r\u00A76\u00A7l" + config.hubLabel(), ""));
            actions.add(() -> router.openHubConfirm(viewer));
        } else {
            specs.add(new BedrockBridge.FormButtonSpec(EMPTY_TAG, ""));
            actions.add(() -> {});
        }
    }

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

    private void addEmptySlot(List<BedrockBridge.FormButtonSpec> specs, List<Runnable> actions) {
        specs.add(new BedrockBridge.FormButtonSpec(EMPTY_TAG, ""));
        actions.add(() -> {});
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

    private static String iconPathFor(String id, String bedrockIcon) {
        if (id != null) {
            String mapped = switch (id.toLowerCase(Locale.ROOT)) {
                case "profile" -> "user";
                case "map", "pw" -> "rtp";
                case "rtp", "earthrtp", "earth_rtp", "spawn", "teleport" -> "warps";
                case "skills" -> "skills";
                case "jobs", "mined" -> "jobs";
                case "quests" -> "quests";
                case "guide", "start", "commands" -> "help";
                case "rules" -> "enchantedbook";
                case "backpack", "kits" -> "deliveries";
                case "team", "team_info", "claim" -> "teams";
                case "team_home", "home" -> "plot";
                case "shop", "economy" -> "shop";
                case "coinshop" -> "coinshop";
                case "coins" -> "bigmedal";
                case "ah" -> "auction";
                case "store" -> "store";
                case "pay", "money" -> "coinshop";
                case "tpa", "tpa_list" -> "pw";
                case "msg", "discord" -> "npc";
                case "crates" -> "rewards";
                case "rewards" -> "dailyrewards";
                case "vote", "votes" -> "weekendgrinder";
                case "top", "leaderboard" -> "leaderboards";
                case "warps", "tags" -> "tags";
                case "lottery" -> "dailyrewards";
                case "levels" -> "levels";
                case "settings" -> "gear";
                case "report", "bug" -> "dungeon";
                case "rank", "ranks" -> "crown";
                case "kills" -> "weaponskins";
                case "mining" -> "mines";
                case "nether" -> "nether";
                default -> "";
            };
            if (!mapped.isEmpty()) {
                return ICON_PREFIX + mapped;
            }
        }
        if (bedrockIcon != null) {
            String p = bedrockIcon.toLowerCase(Locale.ROOT);
            if (p.contains("emerald") || p.contains("gold_ingot")) return ICON_PREFIX + "coinshop";
            if (p.contains("diamond") && !p.contains("sword") && !p.contains("pick")) return ICON_PREFIX + "bigmedal";
            if (p.contains("sword")) return ICON_PREFIX + "skills";
            if (p.contains("pick")) return ICON_PREFIX + "jobs";
            if (p.contains("helmet")) return ICON_PREFIX + "crown";
            if (p.contains("map")) return ICON_PREFIX + "rtp";
            if (p.contains("compass")) return ICON_PREFIX + "warps";
            if (p.contains("pearl") || p.contains("ender_eye")) return ICON_PREFIX + "pw";
            if (p.contains("book")) return ICON_PREFIX + "quests";
            if (p.contains("bed")) return ICON_PREFIX + "plot";
            if (p.contains("nether_star")) return ICON_PREFIX + "levels";
            if (p.contains("setting")) return ICON_PREFIX + "gear";
            if (p.contains("multiplayer") || p.contains("name_tag")) return ICON_PREFIX + "user";
            if (p.contains("bundle")) return ICON_PREFIX + "deliveries";
            if (p.contains("lantern") || p.contains("blaze") || p.contains("totem")) return ICON_PREFIX + "weekendgrinder";
            if (p.contains("paper")) return ICON_PREFIX + "help";
        }
        return ICON_PREFIX + "levels";
    }

    private static String rankIconPathFor(String id, String bedrockIcon) {
        if (id != null) {
            String mapped = switch (id.toLowerCase(Locale.ROOT)) {
                case "member", "default" -> "user";
                case "knight" -> "teams";
                case "lord" -> "weaponskins";
                case "paladin" -> "bigmedal";
                case "duke" -> "levels";
                case "king" -> "crown";
                default -> "";
            };
            if (!mapped.isEmpty()) {
                return ICON_PREFIX + mapped;
            }
        }
        return iconPathFor("rank", bedrockIcon);
    }

    private static String hubTileLabel(String accent, String title, String subtitle) {
        return hubTileLabel(accent, title, subtitle, false);
    }

    private static String hubTileLabel(String accent, String title, String subtitle, boolean disabled) {
        String titleCol = disabled ? "\u00A78\u00A7l" : (ACC_AMBER.equals(accent) ? "\u00A76\u00A7l" : "\u00A7f\u00A7l");
        String subCol = disabled ? "\u00A7c" : "\u00A77";
        String cleanTitle = shortHint(TextUtil.plain(title == null ? "" : title).trim(), 16);
        String cleanSub = shortHint(subtitle, 22);
        if (cleanSub.isEmpty()) {
            return accent + "\u00A7r" + titleCol + cleanTitle;
        }
        return accent + "\u00A7r" + titleCol + cleanTitle + "\n\u00A7r" + subCol + cleanSub;
    }

    private static String wideTileLabel(String accent, String title, String subtitle) {
        String titleCol = ACC_AMBER.equals(accent) ? "\u00A76\u00A7l" : "\u00A7f\u00A7l";
        String cleanTitle = shortHint(TextUtil.plain(title == null ? "" : title).trim(), 24);
        String cleanSub = shortHint(subtitle, 28);
        if (cleanSub.isEmpty()) {
            return accent + "\u00A7r" + titleCol + cleanTitle;
        }
        return accent + "\u00A7r" + titleCol + cleanTitle + "\n\u00A7r\u00A77" + cleanSub;
    }

    private static String rowLabel(String accent, String title) {
        String col = ACC_AMBER.equals(accent) ? "\u00A76\u00A7l" : "\u00A7f";
        return accent + "\u00A7r" + col + shortHint(TextUtil.plain(title == null ? "" : title).trim(), 22);
    }

    private static String shortHint(String raw, int maxLen) {
        if (raw == null || raw.isBlank()) return "";
        String s = TextUtil.plain(raw)
                .replaceAll("\\s*\\(/[^)]*\\)", "")
                .replaceFirst("(?i)^(Buka|Lihat|Mulai|Kelola|Kembali ke|Pilih|Gabung|Panduan)\\s+", "")
                .trim();
        if (s.isEmpty()) s = TextUtil.plain(raw).trim();
        if (s.length() > 1) s = Character.toUpperCase(s.charAt(0)) + s.substring(1);
        if (s.length() <= maxLen) return s;
        int cut = s.lastIndexOf(' ', maxLen - 1);
        if (cut < maxLen / 2) cut = maxLen - 1;
        return s.substring(0, cut).trim() + "…";
    }

    private static String joinBedrock(List<String> lines) {
        StringBuilder sb = new StringBuilder();
        for (String line : lines) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(TextUtil.mmToBedrock(line));
        }
        return sb.toString();
    }
}
