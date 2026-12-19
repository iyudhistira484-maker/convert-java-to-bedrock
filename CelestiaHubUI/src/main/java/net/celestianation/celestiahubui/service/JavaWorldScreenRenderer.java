package net.celestianation.celestiahubui.service;

import net.celestianation.celestiahubui.CelestiaHubUIPlugin;
import net.celestianation.celestiahubui.config.GameCard;
import net.celestianation.celestiahubui.config.HubConfig;
import net.celestianation.celestiahubui.config.TabConfig;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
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
 * Modern Minecraft Ore-UI custom-button renderer for Java Edition (1.19.4+ / 1.21.7-1.21.11).
 *
 * - ZERO Paper Dialog API (no gray vanilla dialog buttons).
 * - ZERO inventory / chest GUIs.
 * - ZERO GLSL core shaders or assets/minecraft/ overrides.
 * - Uses ONLY authentic vanilla item icons (GRASS_BLOCK, OAK_SAPLING, IRON_SWORD,
 *   LEATHER_CHESTPLATE, ENCHANTED_BOOK) + tactile custom Ore-UI panels & buttons.
 * - Private per-player ItemDisplay + TextDisplay + Interaction (visibleByDefault = false,
 *   persistent = false). Crosshair acts as a zero-latency cursor with hover swap & click sound.
 */
public final class JavaWorldScreenRenderer {
    public static final float BOARD_W = 380f;
    public static final float BOARD_H = 210f;
    private static final float PX = 0.0090f;           // 380px = 3.42m, 210px = 1.89m
    private static final float BOARD_DISTANCE = 2.75f;
    private static final float MAX_WALK_SQ = 20.25f;   // auto-close if player walks > 4.5 blocks
    private static final long CLICK_DEDUPE_MS = 140L;

    // Neutral modern Ore-UI text palette
    private static final TextColor COL_TEXT = TextColor.color(0xF2F4F7);
    private static final TextColor COL_MUTED = TextColor.color(0x929AA8);
    private static final TextColor COL_EM = TextColor.color(0x66BD4B);
    private static final TextColor COL_PERI = TextColor.color(0x7AA7FF);

    // Fallback flat colors if player declined resource pack (still NO vanilla dialog!)
    private static final Color BG_TRANSPARENT = Color.fromARGB(0, 0, 0, 0);
    private static final Color FB_CHASSIS = Color.fromARGB(240, 30, 34, 43);
    private static final Color FB_ROW = Color.fromARGB(240, 39, 44, 54);
    private static final Color FB_ROW_HOV = Color.fromARGB(248, 47, 53, 65);
    private static final Color FB_EM = Color.fromARGB(245, 60, 133, 39);
    private static final Color FB_EM_HOV = Color.fromARGB(252, 71, 153, 47);
    private static final Color FB_BTN = Color.fromARGB(245, 50, 56, 69);
    private static final Color FB_BTN_HOV = Color.fromARGB(250, 60, 133, 39);
    private static final Color FB_UTIL_HOV = Color.fromARGB(250, 63, 71, 87);
    private static final Color FB_RED_HOV = Color.fromARGB(250, 163, 56, 56);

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
            existing.activeTab = tab;
            existing.hoveredId = null;
            rebuildContent(player, existing);
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.35f, 1.1f);
            return;
        }

        close(player.getUniqueId());
        World world = player.getWorld();
        Location eye = player.getEyeLocation();

        float yawRad = (float) Math.toRadians(eye.getYaw());
        Vector forward = new Vector(-Math.sin(yawRad), 0.0, Math.cos(yawRad)).normalize();
        Vector normal = forward.clone().multiply(-1.0);
        Vector up = new Vector(0.0, 1.0, 0.0);
        Vector right = forward.clone().crossProduct(up).normalize();

        Vector origin = eye.toVector().add(forward.clone().multiply(BOARD_DISTANCE)).add(new Vector(0.0, -0.05, 0.0));
        float boardYaw = (eye.getYaw() + 180.0f) % 360.0f;

        ScreenSession session = new ScreenSession(
                player.getUniqueId(), world, player.getLocation().clone(),
                origin, right, up, normal, boardYaw, tab, useCustomPack
        );
        sessions.put(player.getUniqueId(), session);

        if (useCustomPack) {
            session.allEntities.add(spawnItem(world, player, session, 0f, 0f, BOARD_W, BOARD_H, 0.00f,
                    customModelItem("celestiahub:panel_ore")));
        } else {
            session.allEntities.add(spawnText(world, player, session, 0f, 0f, BOARD_W, BOARD_H, 0.00f,
                    Component.text(" "), FB_CHASSIS, 1.0f, 380));
        }

        // Interaction entity anchors at bottom-center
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
        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.35f, 1.05f);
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

        // Clean minimal header: title left, plain online count + square close button right
        String headerTitle = switch (session.activeTab) {
            case INFO -> cfg.infoTab().title();
            case LINKS -> cfg.linksTab().title();
            case GAMES -> cfg.title();
        };
        addLabel(world, player, session, 18f, 14f, 200f, 16f, 0.036f,
                Component.text(headerTitle, COL_TEXT, TextDecoration.BOLD),
                0.62f, TextDisplay.TextAlignment.LEFT, true);

        int online = Bukkit.getOnlinePlayers().size();
        addLabel(world, player, session, 266f, 18f, 68f, 12f, 0.036f,
                Component.text(online + " online", COL_MUTED),
                0.40f, TextDisplay.TextAlignment.RIGHT, false);

        addButton(world, player, session, "btn_close", 342f, 11f, 22f, 22f,
                "×", rp ? "celestiahub:btn_close" : null, rp ? "celestiahub:btn_close_hover" : null,
                FB_BTN, FB_RED_HOV, COL_TEXT, 0.56f, null, null,
                () -> {
                    player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.35f, 0.9f);
                    close(player.getUniqueId());
                });

        switch (session.activeTab) {
            case GAMES -> renderModeRows(world, player, session, cfg);
            case INFO -> renderInfoView(world, player, session, cfg);
            case LINKS -> renderLinksView(world, player, session, cfg);
        }

        // Bottom 2-up utility strip (Wardrobe | Skills) — or single Back button on sub-pages
        if (session.activeTab == HubTab.GAMES) {
            addUtilButton(world, player, session, "util_info", 16f, 177f, 171f, 21f,
                    cfg.infoTab().label(), Material.LEATHER_CHESTPLATE,
                    () -> {
                        if (!cfg.infoTab().command().isBlank()) {
                            close(player.getUniqueId());
                            actions.executePlayerCommand(player, cfg.infoTab().command());
                        } else {
                            open(player, HubTab.INFO, session.useCustomPack);
                        }
                    });
            addUtilButton(world, player, session, "util_links", 193f, 177f, 171f, 21f,
                    cfg.linksTab().label(), Material.ENCHANTED_BOOK,
                    () -> {
                        if (!cfg.linksTab().command().isBlank()) {
                            close(player.getUniqueId());
                            actions.executePlayerCommand(player, cfg.linksTab().command());
                        } else {
                            open(player, HubTab.LINKS, session.useCustomPack);
                        }
                    });
        } else {
            addUtilButton(world, player, session, "util_back", 16f, 177f, 348f, 21f,
                    "Back", Material.COMPASS,
                    () -> open(player, HubTab.GAMES, session.useCustomPack));
        }
    }

    private void renderModeRows(World world, Player player, ScreenSession session, HubConfig cfg) {
        List<GameCard> cards = cfg.enabledGames();
        boolean rp = session.useCustomPack;
        float y = 49f;
        for (int i = 0; i < Math.min(3, cards.size()); i++) {
            GameCard card = cards.get(i);
            boolean primary = (i == 0);

            ItemDisplay rowBg = null;
            TextDisplay rowFb = null;
            if (rp) {
                rowBg = spawnItem(world, player, session, 16f, y, 348f, 36f, 0.014f,
                        customModelItem("celestiahub:row_ore"));
                trackContent(session, rowBg);
            } else {
                rowFb = spawnText(world, player, session, 16f, y, 348f, 36f, 0.012f,
                        Component.text(" "), FB_ROW, 1.0f, 348);
                trackContent(session, rowFb);
            }

            // Authentic vanilla Minecraft block/item icon inside recessed slot (never redrawn!)
            trackContent(session, spawnItem(world, player, session, 25f, y + 8f, 20f, 20f, 0.026f,
                    new ItemStack(card.javaVanillaMaterial())));

            addLabel(world, player, session, 58f, y + 7f, 200f, 12f, 0.036f,
                    Component.text(card.name(), COL_TEXT, TextDecoration.BOLD),
                    0.50f, TextDisplay.TextAlignment.LEFT, true);
            if (!card.description().isBlank()) {
                addLabel(world, player, session, 58f, y + 20f, 200f, 10f, 0.036f,
                        Component.text(card.description(), COL_MUTED),
                        0.36f, TextDisplay.TextAlignment.LEFT, false);
            }

            String btnDef = rp ? (primary ? "celestiahub:btn_play_primary" : "celestiahub:btn_play_secondary") : null;
            String btnHov = rp ? (primary ? "celestiahub:btn_play_primary_hover" : "celestiahub:btn_play_secondary_hover") : null;
            Color fbDef = primary ? FB_EM : FB_BTN;
            Color fbHov = primary ? FB_EM_HOV : FB_BTN_HOV;

            // Entire horizontal row is clickable AND visually lifts both row + button on hover!
            addButton(world, player, session, "row_" + card.id(), 292f, y + 7f, 62f, 22f,
                    cfg.playButtonLabel(), btnDef, btnHov, fbDef, fbHov, COL_TEXT, 0.44f,
                    rowBg, rowFb,
                    () -> {
                        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.45f, 1.15f);
                        close(player.getUniqueId());
                        actions.executeGameAction(player, card, false);
                    });

            // Extend the hitRegion across the whole row width (x=16..364) so clicking anywhere on the row works
            HitRegion last = session.hitRegions.get(session.hitRegions.size() - 1);
            last.hitX = 16f;
            last.hitY = y;
            last.hitW = 348f;
            last.hitH = 36f;

            y += 42f;
        }
    }

    private void renderInfoView(World world, Player player, ScreenSession session, HubConfig cfg) {
        TabConfig.InfoTab info = cfg.infoTab();
        float ly = 60f;
        for (String line : info.lines()) {
            addLabel(world, player, session, 20f, ly, 340f, 14f, 0.036f,
                    Component.text(plugin.placeholders().apply(player, line), COL_TEXT),
                    0.42f, TextDisplay.TextAlignment.LEFT, false);
            ly += 20f;
            if (ly > 158f) {
                break;
            }
        }
    }

    private void renderLinksView(World world, Player player, ScreenSession session, HubConfig cfg) {
        TabConfig.LinksTab links = cfg.linksTab();
        boolean rp = session.useCustomPack;
        float by = 54f;
        for (TabConfig.LinkItem item : links.items()) {
            addLabel(world, player, session, 22f, by + 6f, 220f, 12f, 0.036f,
                    Component.text(item.label() + (item.description().isBlank() ? "" : " · " + item.description()), COL_TEXT),
                    0.40f, TextDisplay.TextAlignment.LEFT, false);
            addButton(world, player, session, "link_" + item.id(), 280f, by, 80f, 22f,
                    HubConfig.isSafeHttpUrl(item.url()) ? "Open" : "Unset",
                    rp ? "celestiahub:btn_play_secondary" : null,
                    rp ? "celestiahub:btn_play_secondary_hover" : null,
                    FB_BTN, FB_BTN_HOV, COL_TEXT, 0.40f, null, null,
                    () -> {
                        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.4f, 1.1f);
                        actions.sendLinkToChat(player, item, false);
                    });
            by += 34f;
            if (by > 154f) {
                break;
            }
        }
    }

    private void addUtilButton(
            World world, Player player, ScreenSession session, String id,
            float x, float y, float w, float h, String label, Material iconMat, Runnable action
    ) {
        boolean rp = session.useCustomPack;
        ItemDisplay bgItem = null;
        TextDisplay fbBg = null;
        if (rp) {
            bgItem = spawnItem(world, player, session, x, y, w, h, 0.020f, customModelItem("celestiahub:btn_util"));
            trackContent(session, bgItem);
        } else {
            fbBg = spawnText(world, player, session, x, y, w, h, 0.018f,
                    Component.text(" "), FB_ROW, 1.0f, (int) w);
            trackContent(session, fbBg);
        }

        // Authentic vanilla Material icon beside concise label
        float iconX = x + (w / 2f) - 28f;
        trackContent(session, spawnItem(world, player, session, iconX, y + 4.5f, 12f, 12f, 0.030f, new ItemStack(iconMat)));
        addLabel(world, player, session, iconX + 15f, y + 6.5f, 52f, 10f, 0.036f,
                Component.text(label, COL_TEXT), 0.38f, TextDisplay.TextAlignment.LEFT, false);

        session.hitRegions.add(new HitRegion(id, x, y, w, h, bgItem, fbBg,
                rp ? "celestiahub:btn_util" : null,
                rp ? "celestiahub:btn_util_hover" : null,
                FB_ROW, FB_UTIL_HOV, null, null, action));
    }

    private void addButton(
            World world, Player player, ScreenSession session, String id,
            float x, float y, float w, float h, String label,
            String defModel, String hovModel, Color fbDef, Color fbHov,
            TextColor textColor, float textScale,
            ItemDisplay rowBgItem, TextDisplay rowBgFb, Runnable action
    ) {
        ItemDisplay bgItem = null;
        TextDisplay fbBg = null;
        if (defModel != null) {
            bgItem = spawnItem(world, player, session, x, y, w, h, 0.024f, customModelItem(defModel));
            trackContent(session, bgItem);
        } else {
            fbBg = spawnText(world, player, session, x, y, w, h, 0.022f,
                    Component.text(" "), fbDef, 1.0f, (int) w);
            trackContent(session, fbBg);
        }

        addLabel(world, player, session, x + 2f, y + (h - 7f) / 2f, w - 4f, 9f, 0.038f,
                Component.text(label, textColor, TextDecoration.BOLD),
                textScale, TextDisplay.TextAlignment.CENTER, true);

        session.hitRegions.add(new HitRegion(id, x, y, w, h, bgItem, fbBg,
                defModel, hovModel, fbDef, fbHov, rowBgItem, rowBgFb, action));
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
                if (pt[0] >= r.hitX && pt[0] <= r.hitX + r.hitW && pt[1] >= r.hitY && pt[1] <= r.hitY + r.hitH) {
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
            if (r.rowBgItem != null && r.rowBgItem.isValid()) {
                r.rowBgItem.setItemStack(customModelItem(hovered ? "celestiahub:row_ore_hover" : "celestiahub:row_ore"));
            }
            if (r.rowBgFb != null && r.rowBgFb.isValid()) {
                r.rowBgFb.setBackgroundColor(hovered ? FB_ROW_HOV : FB_ROW);
            }
        }
        if (hit != null) {
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.14f, 1.9f);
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
            if (pt[0] >= r.hitX && pt[0] <= r.hitX + r.hitW && pt[1] >= r.hitY && pt[1] <= r.hitY + r.hitH) {
                r.action.run();
                return true;
            }
        }
        return true;
    }

    public void openLegacyChatFallback(Player player, HubTab activeTab) {
        HubConfig cfg = plugin.hubConfig();
        int online = Bukkit.getOnlinePlayers().size();
        player.sendMessage(Component.empty()
                .append(Component.text(cfg.title(), COL_TEXT, TextDecoration.BOLD))
                .append(Component.text(" · " + online + " online", COL_MUTED)));

        if (activeTab == HubTab.INFO && cfg.infoTab().enabled()) {
            for (String line : cfg.infoTab().lines()) {
                player.sendMessage(Component.text(" - " + plugin.placeholders().apply(player, line), COL_TEXT));
            }
        } else if (activeTab == HubTab.LINKS && cfg.linksTab().enabled()) {
            for (TabConfig.LinkItem item : cfg.linksTab().items()) {
                if (HubConfig.isSafeHttpUrl(item.url())) {
                    player.sendMessage(Component.empty()
                            .append(Component.text(item.label(), COL_PERI, TextDecoration.UNDERLINED)
                                    .clickEvent(ClickEvent.openUrl(item.url().trim()))
                                    .hoverEvent(HoverEvent.showText(Component.text(item.url().trim(), COL_MUTED))))
                            .append(Component.text(" · " + item.description(), COL_MUTED)));
                } else {
                    player.sendMessage(Component.text(item.label() + " (not configured)", COL_MUTED));
                }
            }
        } else {
            for (GameCard card : cfg.enabledGames()) {
                player.sendMessage(Component.empty()
                        .append(Component.text("[" + cfg.playButtonLabel() + "]", COL_EM, TextDecoration.BOLD)
                                .clickEvent(ClickEvent.runCommand("/chub play " + card.id()))
                                .hoverEvent(HoverEvent.showText(Component.text(card.description(), COL_MUTED))))
                        .append(Component.text(" " + card.name() + " · ", COL_TEXT))
                        .append(Component.text(card.description(), COL_MUTED)));
            }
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

    private static final class HitRegion {
        final String id;
        float hitX, hitY, hitW, hitH;
        final ItemDisplay bgItem;
        final TextDisplay fbBg;
        final String defModel;
        final String hovModel;
        final Color fbDef;
        final Color fbHov;
        final ItemDisplay rowBgItem;
        final TextDisplay rowBgFb;
        final Runnable action;

        HitRegion(String id, float x, float y, float w, float h,
                  ItemDisplay bgItem, TextDisplay fbBg,
                  String defModel, String hovModel, Color fbDef, Color fbHov,
                  ItemDisplay rowBgItem, TextDisplay rowBgFb, Runnable action) {
            this.id = id;
            this.hitX = x;
            this.hitY = y;
            this.hitW = w;
            this.hitH = h;
            this.bgItem = bgItem;
            this.fbBg = fbBg;
            this.defModel = defModel;
            this.hovModel = hovModel;
            this.fbDef = fbDef;
            this.fbHov = fbHov;
            this.rowBgItem = rowBgItem;
            this.rowBgFb = rowBgFb;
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
