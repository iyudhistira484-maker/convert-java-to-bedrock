package net.celestianation.celestiahubui.service;

import net.celestianation.celestiahubui.CelestiaHubUIPlugin;
import net.celestianation.celestiahubui.config.GameCard;
import net.celestianation.celestiahubui.config.HubConfig;
import net.celestianation.celestiahubui.config.TabConfig;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 100% custom-button Java Edition renderer — NO Paper Dialog API, NO gray vanilla buttons,
 * NO inventory/chest GUIs, NO fragile GLSL core shaders.
 *
 * Spawns a private per-player floating "Astral Sea & Warm Oak Cartographer's Atlas"
 * (420x218 pixel coordinate space) locked straight in front of the player using
 * ItemDisplay + TextDisplay + Interaction entities (all setVisibleByDefault(false)
 * and setPersistent(false)).
 *
 * Crosshair acts as a zero-latency pointer via analytical ray-plane intersection:
 * hovering swaps custom RP button textures (or flat colored TextDisplay fallback
 * if the player declined the pack) + plays a subtle UI click sound.
 */
public final class JavaWorldScreenRenderer {
    public static final float BOARD_W = 420f;
    public static final float BOARD_H = 218f;
    private static final float PX = 0.0085f;           // 420px = 3.57m, 218px = 1.85m
    private static final float BOARD_DISTANCE = 2.75f; // comfortable FOV fill (~66 deg horizontal)
    private static final float MAX_WALK_SQ = 20.25f;   // auto-close if player walks > 4.5 blocks
    private static final long CLICK_DEDUPE_MS = 140L;

    // Color tokens matching Astral Sea & Warm Oak Atlas
    private static final TextColor COL_PARCH = TextColor.color(0xEFE5CE);
    private static final TextColor COL_PARCH_DK = TextColor.color(0xCBB994);
    private static final TextColor COL_INK = TextColor.color(0x2B1E14);
    private static final TextColor COL_PERI = TextColor.color(0x7AA7FF);
    private static final TextColor COL_EM = TextColor.color(0x58C14D);
    private static final TextColor COL_BRASS = TextColor.color(0xE3B44C);
    private static final TextColor COL_MUTED = TextColor.color(0xA6B8C9);

    private static final Color BG_TRANSPARENT = Color.fromARGB(0, 0, 0, 0);
    private static final Color BG_FALLBACK_OAK = Color.fromARGB(235, 107, 68, 45);
    private static final Color BG_FALLBACK_OAK_HOV = Color.fromARGB(245, 134, 88, 59);
    private static final Color BG_FALLBACK_SEA = Color.fromARGB(235, 22, 41, 59);
    private static final Color BG_FALLBACK_EM = Color.fromARGB(240, 88, 193, 77);
    private static final Color BG_FALLBACK_EM_HOV = Color.fromARGB(250, 112, 214, 98);
    private static final Color BG_FALLBACK_ASTRAL = Color.fromARGB(240, 62, 111, 184);
    private static final Color BG_FALLBACK_ASTRAL_HOV = Color.fromARGB(250, 83, 135, 212);
    private static final Color BG_FALLBACK_BRASS = Color.fromARGB(240, 179, 124, 42);
    private static final Color BG_FALLBACK_BRASS_HOV = Color.fromARGB(250, 207, 148, 56);
    private static final Color BG_FALLBACK_CLOSE = Color.fromARGB(235, 86, 40, 32);
    private static final Color BG_FALLBACK_CLOSE_HOV = Color.fromARGB(245, 138, 56, 46);

    private final CelestiaHubUIPlugin plugin;
    private final ActionDispatcher actions;
    private final Map<UUID, ScreenSession> sessions = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastClickAt = new ConcurrentHashMap<>();
    private BukkitTask hoverTask;

    public JavaWorldScreenRenderer(CelestiaHubUIPlugin plugin, ActionDispatcher actions) {
        this.plugin = plugin;
        this.actions = actions;
        startHoverTicker();
    }

    private void startHoverTicker() {
        hoverTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (ScreenSession session : List.copyOf(sessions.values())) {
                Player player = Bukkit.getPlayer(session.playerId);
                if (player == null || !player.isOnline() || !player.getWorld().equals(session.world)) {
                    close(session.playerId);
                    continue;
                }
                if (player.getLocation().distanceSquared(session.anchorPlayerLoc) > MAX_WALK_SQ) {
                    close(session.playerId);
                    continue;
                }
                updateHover(player, session);
            }
        }, 2L, 2L);
    }

    public void shutdown() {
        if (hoverTask != null) {
            hoverTask.cancel();
            hoverTask = null;
        }
        for (UUID id : List.copyOf(sessions.keySet())) {
            close(id);
        }
    }

    public boolean hasOpenScreen(UUID playerId) {
        return sessions.containsKey(playerId);
    }

    public boolean isInteractionEntity(UUID entityId) {
        for (ScreenSession s : sessions.values()) {
            if (s.interactionId != null && s.interactionId.equals(entityId)) {
                return true;
            }
        }
        return false;
    }

    public void close(UUID playerId) {
        ScreenSession session = sessions.remove(playerId);
        if (session == null) {
            return;
        }
        for (Entity entity : session.allEntities) {
            if (entity != null && entity.isValid()) {
                entity.remove();
            }
        }
        session.allEntities.clear();
        session.contentEntities.clear();
        session.hitRegions.clear();
    }

    public void open(Player player, HubTab tab, boolean useCustomPack) {
        ScreenSession existing = sessions.get(player.getUniqueId());
        if (existing != null && existing.world.equals(player.getWorld())
                && existing.useCustomPack == useCustomPack
                && player.getLocation().distanceSquared(existing.anchorPlayerLoc) <= MAX_WALK_SQ) {
            // Live tab switch inside the same board (no blink!)
            existing.activeTab = tab;
            existing.hoveredId = null;
            rebuildContent(player, existing);
            player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.45f, 1.15f);
            return;
        }

        close(player.getUniqueId());
        HubConfig cfg = plugin.hubConfig();
        World world = player.getWorld();
        Location eye = player.getEyeLocation();

        float yawRad = (float) Math.toRadians(eye.getYaw());
        Vector forward = new Vector(-Math.sin(yawRad), 0.0, Math.cos(yawRad)).normalize();
        Vector normal = forward.clone().multiply(-1.0); // points back at player
        Vector up = new Vector(0.0, 1.0, 0.0);
        Vector right = forward.clone().crossProduct(up).normalize();

        double verticalLift = -0.05;
        Vector origin = eye.toVector().add(forward.clone().multiply(BOARD_DISTANCE)).add(new Vector(0.0, verticalLift, 0.0));
        float boardYaw = (eye.getYaw() + 180.0f) % 360.0f;

        ScreenSession session = new ScreenSession(
                player.getUniqueId(),
                world,
                player.getLocation().clone(),
                origin,
                right,
                up,
                normal,
                boardYaw,
                tab,
                useCustomPack
        );
        sessions.put(player.getUniqueId(), session);

        // Background Atlas Board (single crisp 420x218 panel in RP mode, flat Astral plate in fallback mode)
        if (useCustomPack) {
            ItemDisplay bg = spawnItem(world, player, session, 0f, 0f, BOARD_W, BOARD_H, 0.00f,
                    customModelItem("celestiahub:panel_atlas"));
            session.allEntities.add(bg);
            // 24x24 Astral Compass Rose crest on top of the left oak rail
            ItemDisplay crest = spawnItem(world, player, session, 33f, 19f, 24f, 24f, 0.014f,
                    customModelItem("celestiahub:compass_crest"));
            session.allEntities.add(crest);
        } else {
            TextDisplay bg = spawnText(world, player, session, 0f, 0f, BOARD_W, BOARD_H, 0.00f,
                    Component.text(" "), BG_FALLBACK_SEA, 1.0f, 400);
            session.allEntities.add(bg);
            TextDisplay rail = spawnText(world, player, session, 10f, 10f, 84f, 198f, 0.008f,
                    Component.text(" "), BG_FALLBACK_OAK, 1.0f, 120);
            session.allEntities.add(rail);
        }

        // Backing invisible Interaction pane (Interaction entity anchors at its bottom-center!)
        Location bottomLoc = toWorldLocation(session, BOARD_W / 2f, BOARD_H, 0.02f);
        Interaction hitbox = world.spawn(bottomLoc, Interaction.class, inter -> {
            inter.setVisibleByDefault(false);
            inter.setPersistent(false);
            inter.setInteractionWidth(BOARD_W * PX);
            inter.setInteractionHeight(BOARD_H * PX);
            inter.setResponsive(true);
        });
        player.showEntity(plugin, hitbox);
        session.interactionId = hitbox.getUniqueId();
        session.allEntities.add(hitbox);

        rebuildContent(player, session);
        player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.5f, 1.0f);
    }

    private void rebuildContent(Player player, ScreenSession session) {
        for (Entity e : session.contentEntities) {
            if (e != null && e.isValid()) {
                e.remove();
                session.allEntities.remove(e);
            }
        }
        session.contentEntities.clear();
        session.hitRegions.clear();

        HubConfig cfg = plugin.hubConfig();
        World world = session.world;
        boolean rp = session.useCustomPack;

        // ----- Left Oak Rail Tabs (100% custom buttons!) -----
        addTabButton(world, player, session, "tab_games", 14f, 56f, 78f, 24f,
                cfg.gamesTab().label(), Material.COMPASS, session.activeTab == HubTab.GAMES,
                () -> open(player, HubTab.GAMES, session.useCustomPack));

        if (cfg.infoTab().enabled()) {
            addTabButton(world, player, session, "tab_info", 14f, 86f, 78f, 24f,
                    cfg.infoTab().label(), Material.LEATHER_CHESTPLATE, session.activeTab == HubTab.INFO,
                    () -> {
                        if (!cfg.infoTab().command().isBlank()) {
                            close(player.getUniqueId());
                            actions.executePlayerCommand(player, cfg.infoTab().command());
                        } else {
                            open(player, HubTab.INFO, session.useCustomPack);
                        }
                    });
        }

        if (cfg.linksTab().enabled()) {
            addTabButton(world, player, session, "tab_links", 14f, 116f, 78f, 24f,
                    cfg.linksTab().label(), Material.ENCHANTED_BOOK, session.activeTab == HubTab.LINKS,
                    () -> {
                        if (!cfg.linksTab().command().isBlank()) {
                            close(player.getUniqueId());
                            actions.executePlayerCommand(player, cfg.linksTab().command());
                        } else {
                            open(player, HubTab.LINKS, session.useCustomPack);
                        }
                    });
        }

        // Bottom Close [F] button on rail
        addButton(world, player, session, "btn_close", 14f, 180f, 78f, 22f,
                cfg.closeButtonLabel() + " [F]",
                rp ? "celestiahub:btn_close" : null,
                rp ? "celestiahub:btn_close_hover" : null,
                BG_FALLBACK_CLOSE, BG_FALLBACK_CLOSE_HOV,
                COL_PARCH, 0.42f,
                () -> {
                    player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.35f, 0.9f);
                    close(player.getUniqueId());
                });

        // ----- Header Parchment Ribbon + Brass Online Badge -----
        int online = Bukkit.getOnlinePlayers().size();
        addLabel(world, player, session, 120f, 21f, 122f, 14f, 0.036f,
                Component.text(cfg.title(), rp ? COL_INK : COL_PARCH, TextDecoration.BOLD),
                0.56f, TextDisplay.TextAlignment.LEFT, false);

        String onlineText = online + " online";
        addLabel(world, player, session, 342f, 22f, 52f, 12f, 0.036f,
                Component.text(onlineText, COL_PARCH),
                0.42f, TextDisplay.TextAlignment.CENTER, true);

        // ----- Right Canvas Body (depends on activeTab) -----
        switch (session.activeTab) {
            case GAMES -> renderGamesCanvas(world, player, session, cfg);
            case INFO -> renderInfoCanvas(world, player, session, cfg);
            case LINKS -> renderLinksCanvas(world, player, session, cfg);
        }
    }

    private void renderGamesCanvas(World world, Player player, ScreenSession session, HubConfig cfg) {
        List<GameCard> cards = cfg.enabledGames();
        boolean rp = session.useCustomPack;

        // Primary Hero Row: Survival (wide horizontal card!)
        if (!cards.isEmpty()) {
            GameCard hero = cards.get(0);
            if (rp) {
                trackContent(session, spawnItem(world, player, session, 114f, 58f, 128f, 64f, 0.018f,
                        customModelItem("celestiahub:scene_" + hero.id())));
            }
            addLabel(world, player, session, 250f, 59f, 142f, 14f, 0.036f,
                    Component.text(hero.name(), parseHex(hero.accentColor(), COL_EM), TextDecoration.BOLD),
                    0.58f, TextDisplay.TextAlignment.LEFT, true);
            addLabel(world, player, session, 250f, 75f, 142f, 10f, 0.036f,
                    Component.text(hero.description(), COL_PARCH),
                    0.38f, TextDisplay.TextAlignment.LEFT, true);
            if (!hero.features().isBlank()) {
                addLabel(world, player, session, 250f, 86f, 142f, 10f, 0.036f,
                        Component.text(hero.features(), COL_MUTED),
                        0.33f, TextDisplay.TextAlignment.LEFT, false);
            }
            addButton(world, player, session, "join_" + hero.id(), 250f, 99f, 142f, 20f,
                    cfg.playButtonLabel() + " " + hero.name(),
                    rp ? "celestiahub:btn_join_emerald" : null,
                    rp ? "celestiahub:btn_join_emerald_hover" : null,
                    BG_FALLBACK_EM, BG_FALLBACK_EM_HOV,
                    COL_INK, 0.44f,
                    () -> {
                        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.45f, 1.1f);
                        close(player.getUniqueId());
                        actions.executeGameAction(player, hero, false);
                    });
        }

        // Secondary Ticket Row: Skyblock (left) & KitPvP (right)
        if (cards.size() >= 2) {
            renderCompactTicket(world, player, session, cards.get(1), 108f, 134f,
                    "celestiahub:btn_join_astral", "celestiahub:btn_join_astral_hover",
                    BG_FALLBACK_ASTRAL, BG_FALLBACK_ASTRAL_HOV, COL_PARCH, cfg.playButtonLabel());
        }
        if (cards.size() >= 3) {
            renderCompactTicket(world, player, session, cards.get(2), 259f, 134f,
                    "celestiahub:btn_join_brass", "celestiahub:btn_join_brass_hover",
                    BG_FALLBACK_BRASS, BG_FALLBACK_BRASS_HOV, COL_INK, cfg.playButtonLabel());
        }
    }

    private void renderCompactTicket(
            World world, Player player, ScreenSession session, GameCard card,
            float x, float y, String modelDef, String modelHov,
            Color fbDef, Color fbHov, TextColor btnTextColor, String playLabel
    ) {
        boolean rp = session.useCustomPack;
        if (rp) {
            trackContent(session, spawnItem(world, player, session, x + 5f, y + 6f, 56f, 56f, 0.018f,
                    customModelItem("celestiahub:scene_" + card.id())));
        }
        float tx = x + 65f;
        addLabel(world, player, session, tx, y + 9f, 74f, 12f, 0.036f,
                Component.text(card.name(), parseHex(card.accentColor(), COL_PERI), TextDecoration.BOLD),
                0.48f, TextDisplay.TextAlignment.LEFT, true);
        addLabel(world, player, session, tx, y + 23f, 74f, 10f, 0.036f,
                Component.text(card.description(), COL_PARCH_DK),
                0.31f, TextDisplay.TextAlignment.LEFT, false);

        addButton(world, player, session, "join_" + card.id(), tx, y + 41f, 73f, 20f,
                playLabel,
                rp ? modelDef : null,
                rp ? modelHov : null,
                fbDef, fbHov,
                btnTextColor, 0.42f,
                () -> {
                    player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.45f, 1.15f);
                    close(player.getUniqueId());
                    actions.executeGameAction(player, card, false);
                });
    }

    private void renderInfoCanvas(World world, Player player, ScreenSession session, HubConfig cfg) {
        TabConfig.InfoTab info = cfg.infoTab();
        addLabel(world, player, session, 114f, 60f, 280f, 16f, 0.036f,
                Component.text(info.title(), COL_PERI, TextDecoration.BOLD),
                0.56f, TextDisplay.TextAlignment.LEFT, true);

        float ly = 82f;
        for (String line : info.lines()) {
            String resolved = plugin.placeholders().apply(player, line);
            addLabel(world, player, session, 114f, ly, 280f, 14f, 0.036f,
                    Component.text(resolved, COL_PARCH),
                    0.38f, TextDisplay.TextAlignment.LEFT, true);
            ly += 18f;
            if (ly > 175f) {
                break;
            }
        }
    }

    private void renderLinksCanvas(World world, Player player, ScreenSession session, HubConfig cfg) {
        TabConfig.LinksTab links = cfg.linksTab();
        boolean rp = session.useCustomPack;
        addLabel(world, player, session, 114f, 60f, 280f, 16f, 0.036f,
                Component.text(links.title(), COL_BRASS, TextDecoration.BOLD),
                0.56f, TextDisplay.TextAlignment.LEFT, true);

        float by = 86f;
        for (TabConfig.LinkItem item : links.items()) {
            addLabel(world, player, session, 114f, by + 5f, 165f, 12f, 0.036f,
                    Component.text(item.label() + (item.description().isBlank() ? "" : " - " + item.description()), COL_PARCH),
                    0.36f, TextDisplay.TextAlignment.LEFT, true);
            addButton(world, player, session, "link_" + item.id(), 292f, by, 102f, 20f,
                    HubConfig.isSafeHttpUrl(item.url()) ? "Send Link" : "Unset",
                    rp ? "celestiahub:btn_join_astral" : null,
                    rp ? "celestiahub:btn_join_astral_hover" : null,
                    BG_FALLBACK_ASTRAL, BG_FALLBACK_ASTRAL_HOV,
                    COL_PARCH, 0.38f,
                    () -> {
                        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.4f, 1.15f);
                        actions.sendLinkToChat(player, item, false);
                    });
            by += 28f;
            if (by > 180f) {
                break;
            }
        }
    }

    private void addTabButton(
            World world, Player player, ScreenSession session, String id,
            float x, float y, float w, float h,
            String label, Material vanillaIcon, boolean active, Runnable action
    ) {
        boolean rp = session.useCustomPack;
        String defModel = rp ? (active ? "celestiahub:btn_tab_active" : "celestiahub:btn_tab") : null;
        String hovModel = rp ? (active ? "celestiahub:btn_tab_active" : "celestiahub:btn_tab_hover") : null;
        Color fbDef = active ? BG_FALLBACK_ASTRAL : BG_FALLBACK_OAK;
        Color fbHov = active ? BG_FALLBACK_ASTRAL : BG_FALLBACK_OAK_HOV;

        ItemDisplay bgDisplay = null;
        TextDisplay fbDisplay = null;
        if (rp) {
            bgDisplay = spawnItem(world, player, session, x, y, w, h, 0.022f, customModelItem(defModel));
            trackContent(session, bgDisplay);
        } else {
            fbDisplay = spawnText(world, player, session, x, y, w, h, 0.020f,
                    Component.text(" "), fbDef, 1.0f, 100);
            trackContent(session, fbDisplay);
        }

        // Authentic vanilla Material icon on left side of tab button (never redrawn!)
        ItemDisplay icon = spawnItem(world, player, session, x + 6f, y + 6f, 12f, 12f, 0.032f, new ItemStack(vanillaIcon));
        trackContent(session, icon);

        TextDisplay txt = addLabel(world, player, session, x + 21f, y + 7f, w - 24f, 10f, 0.038f,
                Component.text(label, active ? COL_PARCH : COL_PARCH_DK)
                        .decoration(TextDecoration.BOLD, active),
                0.38f, TextDisplay.TextAlignment.LEFT, true);

        session.hitRegions.add(new HitRegion(id, x, y, w, h, bgDisplay, fbDisplay, txt,
                defModel, hovModel, fbDef, fbHov, active, action));
    }

    private void addButton(
            World world, Player player, ScreenSession session, String id,
            float x, float y, float w, float h,
            String label, String defModel, String hovModel,
            Color fbDef, Color fbHov, TextColor textColor, float textScale,
            Runnable action
    ) {
        ItemDisplay bgDisplay = null;
        TextDisplay fbDisplay = null;
        if (defModel != null) {
            bgDisplay = spawnItem(world, player, session, x, y, w, h, 0.022f, customModelItem(defModel));
            trackContent(session, bgDisplay);
        } else {
            fbDisplay = spawnText(world, player, session, x, y, w, h, 0.020f,
                    Component.text(" "), fbDef, 1.0f, (int) w);
            trackContent(session, fbDisplay);
        }

        TextDisplay txt = addLabel(world, player, session, x + 2f, y + (h - 7f) / 2f, w - 4f, 9f, 0.038f,
                Component.text(label, textColor, TextDecoration.BOLD),
                textScale, TextDisplay.TextAlignment.CENTER, textColor.value() != COL_INK.value());

        session.hitRegions.add(new HitRegion(id, x, y, w, h, bgDisplay, fbDisplay, txt,
                defModel, hovModel, fbDef, fbHov, false, action));
    }

    private TextDisplay addLabel(
            World world, Player player, ScreenSession session,
            float x, float y, float w, float h, float dz,
            Component text, float scale, TextDisplay.TextAlignment align, boolean shadowed
    ) {
        TextDisplay td = spawnText(world, player, session, x, y, w, h, dz, text, BG_TRANSPARENT, scale, 320);
        td.setAlignment(align);
        td.setShadowed(shadowed);
        trackContent(session, td);
        return td;
    }

    private void trackContent(ScreenSession session, Entity e) {
        session.contentEntities.add(e);
        session.allEntities.add(e);
    }

    private ItemDisplay spawnItem(
            World world, Player player, ScreenSession session,
            float x, float y, float w, float h, float dz, ItemStack item
    ) {
        Location loc = toWorldLocation(session, x + w / 2f, y + h / 2f, dz);
        ItemDisplay entity = world.spawn(loc, ItemDisplay.class, disp -> {
            disp.setVisibleByDefault(false);
            disp.setPersistent(false);
            disp.setBillboard(Display.Billboard.FIXED);
            disp.setBrightness(new Display.Brightness(15, 15));
            disp.setShadowRadius(0f);
            disp.setShadowStrength(0f);
            disp.setViewRange(0.75f);
            disp.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            disp.setItemStack(item);
            disp.setTransformation(new Transformation(
                    new Vector3f(0f, 0f, 0f),
                    new Quaternionf(),
                    new Vector3f(w * PX, h * PX, 1f),
                    new Quaternionf()
            ));
        });
        player.showEntity(plugin, entity);
        return entity;
    }

    private TextDisplay spawnText(
            World world, Player player, ScreenSession session,
            float x, float y, float w, float h, float dz,
            Component text, Color bg, float scale, int lineWidth
    ) {
        Location loc = toWorldLocation(session, x + w / 2f, y + h / 2f, dz);
        TextDisplay entity = world.spawn(loc, TextDisplay.class, disp -> {
            disp.setVisibleByDefault(false);
            disp.setPersistent(false);
            disp.setBillboard(Display.Billboard.FIXED);
            disp.setBrightness(new Display.Brightness(15, 15));
            disp.setShadowRadius(0f);
            disp.setShadowStrength(0f);
            disp.setViewRange(0.75f);
            disp.setDefaultBackground(false);
            disp.setBackgroundColor(bg);
            disp.setLineWidth(lineWidth);
            disp.setSeeThrough(false);
            disp.text(text);
            float sx = bg.getAlpha() > 0 ? (w * PX / 0.10f) : scale;
            float sy = bg.getAlpha() > 0 ? (h * PX / 0.225f) : scale;
            float ty = bg.getAlpha() > 0 ? (-h * PX / 2f) : (-0.025f * scale);
            disp.setTransformation(new Transformation(
                    new Vector3f(0f, ty, 0f),
                    new Quaternionf(),
                    new Vector3f(sx, sy, 1f),
                    new Quaternionf()
            ));
        });
        player.showEntity(plugin, entity);
        return entity;
    }

    private Location toWorldLocation(ScreenSession session, float px, float py, float dz) {
        float lx = (px - BOARD_W / 2f) * PX;
        float ly = (BOARD_H / 2f - py) * PX;
        Vector pos = session.origin.clone()
                .add(session.right.clone().multiply(lx))
                .add(session.up.clone().multiply(ly))
                .add(session.normal.clone().multiply(dz));
        return new Location(session.world, pos.getX(), pos.getY(), pos.getZ(), session.boardYaw, 0f);
    }

    /** Ray-plane intersection returning board pixel coordinates (px, py) or null if looking away. */
    private float[] raycastBoardPixel(Player player, ScreenSession session) {
        Location eye = player.getEyeLocation();
        Vector dir = eye.getDirection();
        double denom = dir.dot(session.normal);
        if (Math.abs(denom) < 1e-4) {
            return null;
        }
        double t = session.origin.clone().subtract(eye.toVector()).dot(session.normal) / denom;
        if (t <= 0.1 || t > 8.0) {
            return null;
        }
        Vector hit = eye.toVector().add(dir.clone().multiply(t));
        Vector rel = hit.subtract(session.origin);
        double lx = rel.dot(session.right);
        double ly = rel.dot(session.up);
        float px = (float) (lx / PX + BOARD_W / 2f);
        float py = (float) (BOARD_H / 2f - ly / PX);
        if (px < -6f || px > BOARD_W + 6f || py < -6f || py > BOARD_H + 6f) {
            return null;
        }
        return new float[]{px, py};
    }

    private void updateHover(Player player, ScreenSession session) {
        float[] pt = raycastBoardPixel(player, session);
        HitRegion hit = null;
        if (pt != null) {
            for (HitRegion r : session.hitRegions) {
                if (pt[0] >= r.x && pt[0] <= r.x + r.w && pt[1] >= r.y && pt[1] <= r.y + r.h) {
                    hit = r;
                    break;
                }
            }
        }
        String newHover = hit != null ? hit.id : null;
        if ((newHover == null && session.hoveredId == null)
                || (newHover != null && newHover.equals(session.hoveredId))) {
            return;
        }
        session.hoveredId = newHover;

        for (HitRegion r : session.hitRegions) {
            boolean hovered = r.id.equals(newHover);
            if (r.bgItem != null && r.bgItem.isValid() && r.defModel != null && r.hovModel != null) {
                r.bgItem.setItemStack(customModelItem(hovered ? r.hovModel : r.defModel));
            }
            if (r.fbBg != null && r.fbBg.isValid()) {
                r.fbBg.setBackgroundColor(hovered ? r.fbHov : r.fbDef);
            }
        }
        if (hit != null && !hit.active) {
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.16f, 1.85f);
        }
    }

    public boolean handleClick(Player player) {
        ScreenSession session = sessions.get(player.getUniqueId());
        if (session == null) {
            return false;
        }
        long now = System.currentTimeMillis();
        Long prev = lastClickAt.get(player.getUniqueId());
        if (prev != null && (now - prev) < CLICK_DEDUPE_MS) {
            return true;
        }
        lastClickAt.put(player.getUniqueId(), now);

        float[] pt = raycastBoardPixel(player, session);
        if (pt == null) {
            return false;
        }
        for (HitRegion r : List.copyOf(session.hitRegions)) {
            if (pt[0] >= r.x && pt[0] <= r.x + r.w && pt[1] >= r.y && pt[1] <= r.y + r.h) {
                r.action.run();
                return true;
            }
        }
        return true;
    }

    /** Ultra-legacy fallback only for ViaVersion clients older than Display entities (1.19.4 / proto 762). */
    public void openLegacyChatFallback(Player player, HubTab activeTab) {
        HubConfig cfg = plugin.hubConfig();
        int online = Bukkit.getOnlinePlayers().size();
        player.sendMessage(Component.empty()
                .append(Component.text("=== " + cfg.title(), COL_PARCH, TextDecoration.BOLD))
                .append(Component.text(" (" + online + " online) ===", COL_MUTED)));

        if (activeTab == HubTab.INFO && cfg.infoTab().enabled()) {
            for (String line : cfg.infoTab().lines()) {
                player.sendMessage(Component.text(" - " + plugin.placeholders().apply(player, line), COL_PARCH));
            }
        } else if (activeTab == HubTab.LINKS && cfg.linksTab().enabled()) {
            for (TabConfig.LinkItem item : cfg.linksTab().items()) {
                if (HubConfig.isSafeHttpUrl(item.url())) {
                    player.sendMessage(Component.empty()
                            .append(Component.text(" [", COL_PARCH_DK))
                            .append(Component.text(item.label(), COL_PERI, TextDecoration.UNDERLINED)
                                    .clickEvent(ClickEvent.openUrl(item.url().trim()))
                                    .hoverEvent(HoverEvent.showText(Component.text(item.url().trim(), COL_MUTED))))
                            .append(Component.text("] ", COL_PARCH_DK))
                            .append(Component.text(item.description(), COL_MUTED)));
                } else {
                    player.sendMessage(Component.text(" [" + item.label() + "] (not configured)", COL_MUTED));
                }
            }
        } else {
            Component row = Component.empty();
            for (GameCard card : cfg.enabledGames()) {
                TextColor accent = parseHex(card.accentColor(), COL_EM);
                row = row.append(Component.text(" [", COL_PARCH_DK))
                        .append(Component.text(cfg.playButtonLabel() + " " + card.name(), accent, TextDecoration.BOLD)
                                .clickEvent(ClickEvent.runCommand("/chub play " + card.id()))
                                .hoverEvent(HoverEvent.showText(Component.text(card.description(), COL_MUTED))))
                        .append(Component.text("]", COL_PARCH_DK));
            }
            player.sendMessage(row);
        }
    }

    private static ItemStack customModelItem(String keyStr) {
        ItemStack stack = new ItemStack(Material.PAPER);
        ItemMeta meta = stack.getItemMeta();
        NamespacedKey key = NamespacedKey.fromString(keyStr);
        if (meta != null && key != null) {
            meta.setItemModel(key);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private static TextColor parseHex(String hex, TextColor fallback) {
        if (hex == null || hex.isBlank()) {
            return fallback;
        }
        TextColor parsed = TextColor.fromHexString(hex.trim());
        return parsed != null ? parsed : fallback;
    }

    private static final class HitRegion {
        final String id;
        final float x, y, w, h;
        final ItemDisplay bgItem;
        final TextDisplay fbBg;
        final TextDisplay text;
        final String defModel;
        final String hovModel;
        final Color fbDef;
        final Color fbHov;
        final boolean active;
        final Runnable action;

        HitRegion(String id, float x, float y, float w, float h,
                  ItemDisplay bgItem, TextDisplay fbBg, TextDisplay text,
                  String defModel, String hovModel, Color fbDef, Color fbHov,
                  boolean active, Runnable action) {
            this.id = id;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            this.bgItem = bgItem;
            this.fbBg = fbBg;
            this.text = text;
            this.defModel = defModel;
            this.hovModel = hovModel;
            this.fbDef = fbDef;
            this.fbHov = fbHov;
            this.active = active;
            this.action = action;
        }
    }

    private static final class ScreenSession {
        final UUID playerId;
        final World world;
        final Location anchorPlayerLoc;
        final Vector origin;
        final Vector right;
        final Vector up;
        final Vector normal;
        final float boardYaw;
        HubTab activeTab;
        final boolean useCustomPack;
        UUID interactionId;
        String hoveredId;
        final List<Entity> allEntities = new ArrayList<>();
        final List<Entity> contentEntities = new ArrayList<>();
        final List<HitRegion> hitRegions = new ArrayList<>();

        ScreenSession(UUID playerId, World world, Location anchorPlayerLoc,
                      Vector origin, Vector right, Vector up, Vector normal,
                      float boardYaw, HubTab activeTab, boolean useCustomPack) {
            this.playerId = playerId;
            this.world = world;
            this.anchorPlayerLoc = anchorPlayerLoc;
            this.origin = origin;
            this.right = right;
            this.up = up;
            this.normal = normal;
            this.boardYaw = boardYaw;
            this.activeTab = activeTab;
            this.useCustomPack = useCustomPack;
        }
    }
}
