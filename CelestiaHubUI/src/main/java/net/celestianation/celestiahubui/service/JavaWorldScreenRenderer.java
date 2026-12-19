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
import org.bukkit.Input;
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
 * Celestia Console Showcase custom-UI renderer for Java Edition (1.19.4+ / 1.21.7-1.21.11).
 *
 * - ZERO Paper Dialog API (no gray vanilla dialog buttons).
 * - ZERO inventory / chest GUIs.
 * - ZERO GLSL core shaders or assets/minecraft/ overrides.
 * - Layout (440x248): sleek rounded obsidian frame, golden "CELESTIA" wordmark,
 *   wide rounded Hero Stage with smooth left scrim + golden pill CTA, 5 rounded carousel
 *   thumbnails (Survival, Skyblock, KitPvP, Wardrobe, Skills).
 * - Controls: crosshair hover/click on any card or PLAY pill, A/D cycle carousel,
 *   SPACE launch active card (via Paper 1.21+ PlayerInputEvent), F or X or walk-away close.
 */
public final class JavaWorldScreenRenderer {
    public static final float BOARD_W = 440f;
    public static final float BOARD_H = 248f;
    private static final float PX = 0.0082f;           // 440px = 3.61m, 248px = 2.03m
    private static final float BOARD_DISTANCE = 2.85f;
    private static final float MAX_WALK_SQ = 20.25f;   // auto-close if player walks > 4.5 blocks
    private static final long CLICK_DEDUPE_MS = 140L;

    // Console Showcase palette
    private static final TextColor COL_GOLD_HI = TextColor.color(0xFFE07D);
    private static final TextColor COL_EYEBROW = TextColor.color(0xD6BA7A);
    private static final TextColor COL_TEXT = TextColor.color(0xF5F7FB);
    private static final TextColor COL_DESC = TextColor.color(0xE0E6F0);
    private static final TextColor COL_SUBTLE = TextColor.color(0x7B879B);
    private static final TextColor COL_INK = TextColor.color(0x14100A);
    private static final TextColor COL_EM = TextColor.color(0x66BD4B);
    private static final TextColor COL_PERI = TextColor.color(0x7AA7FF);

    // Fallback flat dark colors if player declined resource pack (still NO vanilla dialog!)
    private static final Color BG_TRANSPARENT = Color.fromARGB(0, 0, 0, 0);
    private static final Color FB_BG = Color.fromARGB(242, 10, 13, 20);
    private static final Color FB_HERO = Color.fromARGB(240, 20, 26, 38);
    private static final Color FB_TILE = Color.fromARGB(235, 22, 28, 40);
    private static final Color FB_TILE_ACT = Color.fromARGB(248, 46, 38, 18);
    private static final Color FB_TILE_HOV = Color.fromARGB(248, 34, 42, 58);
    private static final Color FB_GOLD = Color.fromARGB(250, 240, 184, 52);
    private static final Color FB_GOLD_HOV = Color.fromARGB(255, 255, 214, 92);
    private static final Color FB_CHIP = Color.fromARGB(240, 22, 27, 38);
    private static final Color FB_CHIP_HOV = Color.fromARGB(250, 68, 34, 40);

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
        int initialIndex = switch (tab) {
            case INFO -> 3;
            case LINKS -> 4;
            case GAMES -> 0;
        };
        HubTab viewTab = (tab == HubTab.GAMES) ? HubTab.GAMES : HubTab.GAMES;

        ScreenSession existing = sessions.get(player.getUniqueId());
        if (existing != null && existing.world.equals(player.getWorld())
                && existing.useCustomPack == useCustomPack
                && player.getLocation().distanceSquared(existing.anchorPlayerLoc) <= MAX_WALK_SQ) {
            existing.activeTab = viewTab;
            existing.selectedIndex = Math.min(initialIndex, Math.max(0, buildEntries(plugin.hubConfig()).size() - 1));
            existing.hoveredId = null;
            rebuildContent(player, existing);
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.3f, 1.15f);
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
                origin, right, up, normal, boardYaw, viewTab, useCustomPack
        );
        List<ShowcaseEntry> entries = buildEntries(plugin.hubConfig());
        session.selectedIndex = Math.min(initialIndex, Math.max(0, entries.size() - 1));
        sessions.put(player.getUniqueId(), session);

        if (useCustomPack) {
            session.allEntities.add(spawnItem(world, player, session, 0f, 0f, BOARD_W, BOARD_H, 0.00f,
                    customModelItem("celestiahub:panel_showcase")));
            session.allEntities.add(spawnItem(world, player, session, 19f, 12f, 108f, 17f, 0.015f,
                    customModelItem("celestiahub:wordmark_celestia")));
        } else {
            session.allEntities.add(spawnText(world, player, session, 0f, 0f, BOARD_W, BOARD_H, 0.00f,
                    Component.text(" "), FB_BG, 1.0f, 440));
            session.allEntities.add(addRawLabel(world, player, session, 19f, 12f, 140f, 16f, 0.025f,
                    Component.text(plugin.hubConfig().title(), COL_GOLD_HI, TextDecoration.BOLD),
                    0.78f, TextDisplay.TextAlignment.LEFT, true));
        }

        Interaction hitbox = world.spawn(toWorldLocation(session, BOARD_W / 2f, BOARD_H, 0.02f), Interaction.class, inter -> {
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

    public boolean handleInput(Player player, Input input) {
        ScreenSession session = sessions.get(player.getUniqueId());
        if (session == null || input == null) {
            return false;
        }
        boolean left = input.isLeft();
        boolean right = input.isRight();
        boolean jump = input.isJump();

        boolean leftEdge = left && !session.prevLeft;
        boolean rightEdge = right && !session.prevRight;
        boolean jumpEdge = jump && !session.prevJump;

        session.prevLeft = left;
        session.prevRight = right;
        session.prevJump = jump;

        if (session.activeTab != HubTab.GAMES) {
            if (jumpEdge) {
                session.activeTab = HubTab.GAMES;
                rebuildContent(player, session);
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.3f, 1.0f);
                return true;
            }
            return false;
        }

        List<ShowcaseEntry> entries = buildEntries(plugin.hubConfig());
        if (entries.isEmpty()) {
            return false;
        }

        if (leftEdge) {
            session.selectedIndex = (session.selectedIndex - 1 + entries.size()) % entries.size();
            session.hoveredId = null;
            rebuildContent(player, session);
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.2f, 1.35f);
            return true;
        }
        if (rightEdge) {
            session.selectedIndex = (session.selectedIndex + 1) % entries.size();
            session.hoveredId = null;
            rebuildContent(player, session);
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.2f, 1.5f);
            return true;
        }
        if (jumpEdge) {
            activateEntry(player, session, entries.get(session.selectedIndex));
            return true;
        }
        return false;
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

        int online = Bukkit.getOnlinePlayers().size();
        addLabel(world, player, session, 336f, 17f, 58f, 12f, 0.036f,
                Component.text(online + " online", COL_SUBTLE),
                0.36f, TextDisplay.TextAlignment.RIGHT, false);

        addButton(world, player, session, "btn_close", 402f, 12f, 20f, 20f,
                "×", rp ? "celestiahub:btn_close_x" : null, rp ? "celestiahub:btn_close_x_hover" : null,
                FB_CHIP, FB_CHIP_HOV, COL_DESC, 0.50f, false,
                () -> {
                    player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.3f, 0.9f);
                    close(player.getUniqueId());
                });

        switch (session.activeTab) {
            case GAMES -> renderShowcaseView(world, player, session, cfg);
            case INFO -> renderInfoView(world, player, session, cfg);
            case LINKS -> renderLinksView(world, player, session, cfg);
        }
    }

    private void renderShowcaseView(World world, Player player, ScreenSession session, HubConfig cfg) {
        boolean rp = session.useCustomPack;
        List<ShowcaseEntry> entries = buildEntries(cfg);
        if (entries.isEmpty()) {
            return;
        }
        if (session.selectedIndex < 0 || session.selectedIndex >= entries.size()) {
            session.selectedIndex = 0;
        }
        ShowcaseEntry active = entries.get(session.selectedIndex);

        // Wide rounded cinematic Hero Stage (x=18, y=42, w=404, h=118)
        if (rp) {
            trackContent(session, spawnItem(world, player, session, 18f, 42f, 404f, 118f, 0.014f,
                    customModelItem("celestiahub:hero_" + active.artKey)));
        } else {
            trackContent(session, spawnText(world, player, session, 18f, 42f, 404f, 118f, 0.012f,
                    Component.text(" "), FB_HERO, 1.0f, 404));
        }

        // Hero copy overlay on left scrim
        addLabel(world, player, session, 35f, 55f, 180f, 10f, 0.036f,
                Component.text(active.eyebrow, COL_EYEBROW, TextDecoration.BOLD),
                0.36f, TextDisplay.TextAlignment.LEFT, true);
        addLabel(world, player, session, 35f, 67f, 200f, 22f, 0.036f,
                Component.text(active.title, COL_GOLD_HI, TextDecoration.BOLD),
                0.86f, TextDisplay.TextAlignment.LEFT, true);
        String[] lines = active.description.split("\\n");
        float dy = 91f;
        for (int i = 0; i < Math.min(2, lines.length); i++) {
            addLabel(world, player, session, 35f, dy, 196f, 10f, 0.036f,
                    Component.text(lines[i].trim(), COL_DESC),
                    0.38f, TextDisplay.TextAlignment.LEFT, true);
            dy += 10.5f;
        }

        // Golden pill CTA button
        addButton(world, player, session, "btn_cta", 35f, 121f, 104f, 24f,
                cfg.playButtonLabel(),
                rp ? "celestiahub:btn_cta_gold" : null,
                rp ? "celestiahub:btn_cta_gold_hover" : null,
                FB_GOLD, FB_GOLD_HOV, COL_INK, 0.40f, false,
                () -> activateEntry(player, session, active));

        // 5 rounded carousel thumbnail cards underneath (76x58 each, 6px gap -> 404px exact!)
        float ty = 170f;
        for (int i = 0; i < entries.size(); i++) {
            final int idx = i;
            ShowcaseEntry ent = entries.get(i);
            float tx = 18f + i * (76f + 6f);
            boolean isAct = (i == session.selectedIndex);

            String defMod = rp ? ("celestiahub:thumb_" + ent.artKey + (isAct ? "_active" : "")) : null;
            String hovMod = rp ? ("celestiahub:thumb_" + ent.artKey + (isAct ? "_active" : "_hover")) : null;
            ItemDisplay tileBg = null;
            TextDisplay tileFb = null;
            if (rp) {
                tileBg = spawnItem(world, player, session, tx, ty, 76f, 58f, 0.018f, customModelItem(defMod));
                trackContent(session, tileBg);
            } else {
                tileFb = spawnText(world, player, session, tx, ty, 76f, 58f, 0.016f,
                        Component.text(" "), isAct ? FB_TILE_ACT : FB_TILE, 1.0f, 76);
                trackContent(session, tileFb);
            }

            addLabel(world, player, session, tx + 2f, ty + 45f, 72f, 10f, 0.036f,
                    isAct ? Component.text(ent.title, COL_GOLD_HI, TextDecoration.BOLD)
                          : Component.text(ent.title, COL_TEXT),
                    0.34f, TextDisplay.TextAlignment.CENTER, true);

            session.hitRegions.add(new HitRegion("tile_" + idx, tx, ty, 76f, 58f,
                    tileBg, tileFb, defMod, hovMod, isAct ? FB_TILE_ACT : FB_TILE, FB_TILE_HOV,
                    () -> {
                        if (session.selectedIndex == idx) {
                            activateEntry(player, session, ent);
                        } else {
                            session.selectedIndex = idx;
                            session.hoveredId = null;
                            rebuildContent(player, session);
                            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.22f, 1.45f);
                        }
                    }));
        }

        // Quiet bottom keybind hint bar
        addLabel(world, player, session, 40f, 234f, 360f, 10f, 0.036f,
                Component.text("A / D  pick mode  ·  SPACE / Click  play  ·  F  close", COL_SUBTLE),
                0.31f, TextDisplay.TextAlignment.CENTER, false);
    }

    private void renderInfoView(World world, Player player, ScreenSession session, HubConfig cfg) {
        TabConfig.InfoTab info = cfg.infoTab();
        addLabel(world, player, session, 22f, 50f, 300f, 16f, 0.036f,
                Component.text(info.title(), COL_GOLD_HI, TextDecoration.BOLD),
                0.68f, TextDisplay.TextAlignment.LEFT, true);
        float ly = 78f;
        for (String line : info.lines()) {
            addLabel(world, player, session, 22f, ly, 396f, 12f, 0.036f,
                    Component.text(plugin.placeholders().apply(player, line), COL_DESC),
                    0.42f, TextDisplay.TextAlignment.LEFT, false);
            ly += 18f;
            if (ly > 180f) {
                break;
            }
        }
        renderBackPill(world, player, session);
    }

    private void renderLinksView(World world, Player player, ScreenSession session, HubConfig cfg) {
        TabConfig.LinksTab links = cfg.linksTab();
        boolean rp = session.useCustomPack;
        addLabel(world, player, session, 22f, 50f, 300f, 16f, 0.036f,
                Component.text(links.title(), COL_GOLD_HI, TextDecoration.BOLD),
                0.68f, TextDisplay.TextAlignment.LEFT, true);
        float by = 78f;
        for (TabConfig.LinkItem item : links.items()) {
            addLabel(world, player, session, 24f, by + 6f, 250f, 12f, 0.036f,
                    Component.text(item.label() + (item.description().isBlank() ? "" : " · " + item.description()), COL_DESC),
                    0.40f, TextDisplay.TextAlignment.LEFT, false);
            addButton(world, player, session, "link_" + item.id(), 326f, by, 92f, 22f,
                    HubConfig.isSafeHttpUrl(item.url()) ? "Open" : "Unset",
                    rp ? "celestiahub:btn_cta_gold" : null,
                    rp ? "celestiahub:btn_cta_gold_hover" : null,
                    FB_GOLD, FB_GOLD_HOV, COL_INK, 0.38f, false,
                    () -> {
                        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.4f, 1.1f);
                        actions.sendLinkToChat(player, item, false);
                    });
            by += 32f;
            if (by > 182f) {
                break;
            }
        }
        renderBackPill(world, player, session);
    }

    private void renderBackPill(World world, Player player, ScreenSession session) {
        boolean rp = session.useCustomPack;
        addButton(world, player, session, "btn_back", 22f, 206f, 92f, 22f,
                "Back",
                rp ? "celestiahub:btn_cta_gold" : null,
                rp ? "celestiahub:btn_cta_gold_hover" : null,
                FB_GOLD, FB_GOLD_HOV, COL_INK, 0.38f, false,
                () -> {
                    session.activeTab = HubTab.GAMES;
                    rebuildContent(player, session);
                    player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.35f, 1.0f);
                });
    }

    private void activateEntry(Player player, ScreenSession session, ShowcaseEntry entry) {
        HubConfig cfg = plugin.hubConfig();
        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.45f, 1.18f);
        switch (entry.kind) {
            case GAME -> {
                close(player.getUniqueId());
                actions.executeGameAction(player, entry.game, false);
            }
            case WARDROBE -> {
                if (!cfg.infoTab().command().isBlank()) {
                    close(player.getUniqueId());
                    actions.executePlayerCommand(player, cfg.infoTab().command());
                } else {
                    session.activeTab = HubTab.INFO;
                    rebuildContent(player, session);
                }
            }
            case SKILLS -> {
                if (!cfg.linksTab().command().isBlank()) {
                    close(player.getUniqueId());
                    actions.executePlayerCommand(player, cfg.linksTab().command());
                } else {
                    session.activeTab = HubTab.LINKS;
                    rebuildContent(player, session);
                }
            }
        }
    }

    private List<ShowcaseEntry> buildEntries(HubConfig cfg) {
        List<ShowcaseEntry> list = new ArrayList<>();
        for (GameCard g : cfg.enabledGames()) {
            if (list.size() >= 3) {
                break;
            }
            String eye = g.features().isBlank() ? "REALM" : g.features();
            String key = switch (g.id().toLowerCase()) {
                case "survival", "skyblock", "kitpvp" -> g.id().toLowerCase();
                default -> "survival";
            };
            list.add(new ShowcaseEntry(EntryKind.GAME, key, g.name(), eye, g.description(), g));
        }
        list.add(new ShowcaseEntry(
                EntryKind.WARDROBE, "wardrobe", cfg.infoTab().label(), "COSMETICS",
                "Equip royal armor sets, glowing elytra\nwings, crowns, and hub cosmetics.", null
        ));
        list.add(new ShowcaseEntry(
                EntryKind.SKILLS, "skills", cfg.linksTab().label(), "PROGRESSION",
                "Level up abilities, unlock arcane buffs,\nand track seasonal milestones.", null
        ));
        return list;
    }

    private void addButton(
            World world, Player player, ScreenSession session, String id,
            float x, float y, float w, float h, String label,
            String defModel, String hovModel, Color fbDef, Color fbHov,
            TextColor textColor, float textScale, boolean shadowed, Runnable action
    ) {
        ItemDisplay bgItem = null;
        TextDisplay fbBg = null;
        if (defModel != null) {
            bgItem = spawnItem(world, player, session, x, y, w, h, 0.026f, customModelItem(defModel));
            trackContent(session, bgItem);
        } else {
            fbBg = spawnText(world, player, session, x, y, w, h, 0.024f,
                    Component.text(" "), fbDef, 1.0f, (int) w);
            trackContent(session, fbBg);
        }
        addLabel(world, player, session, x + 2f, y + (h - 7f) / 2f, w - 4f, 9f, 0.040f,
                Component.text(label, textColor, TextDecoration.BOLD),
                textScale, TextDisplay.TextAlignment.CENTER, shadowed);
        session.hitRegions.add(new HitRegion(id, x, y, w, h, bgItem, fbBg,
                defModel, hovModel, fbDef, fbHov, action));
    }

    private TextDisplay addLabel(
            World world, Player player, ScreenSession session,
            float x, float y, float w, float h, float dz,
            Component text, float scale, TextDisplay.TextAlignment align, boolean shadowed
    ) {
        TextDisplay td = addRawLabel(world, player, session, x, y, w, h, dz, text, scale, align, shadowed);
        session.contentEntities.add(td);
        return td;
    }

    private TextDisplay addRawLabel(
            World world, Player player, ScreenSession session,
            float x, float y, float w, float h, float dz,
            Component text, float scale, TextDisplay.TextAlignment align, boolean shadowed
    ) {
        TextDisplay td = spawnText(world, player, session, x, y, w, h, dz, text, BG_TRANSPARENT, scale, 320);
        td.setAlignment(align);
        td.setShadowed(shadowed);
        session.allEntities.add(td);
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
            disp.setViewRange(0.85f);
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
            disp.setViewRange(0.85f);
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
                .append(Component.text(cfg.title(), COL_GOLD_HI, TextDecoration.BOLD))
                .append(Component.text(" · " + online + " online", COL_SUBTLE)));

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
                                    .hoverEvent(HoverEvent.showText(Component.text(item.url().trim(), COL_SUBTLE))))
                            .append(Component.text(" · " + item.description(), COL_SUBTLE)));
                } else {
                    player.sendMessage(Component.text(item.label() + " (not configured)", COL_SUBTLE));
                }
            }
        } else {
            for (GameCard card : cfg.enabledGames()) {
                player.sendMessage(Component.empty()
                        .append(Component.text("[PLAY]", COL_EM, TextDecoration.BOLD)
                                .clickEvent(ClickEvent.runCommand("/chub play " + card.id()))
                                .hoverEvent(HoverEvent.showText(Component.text(card.description().replace("\n", " "), COL_SUBTLE))))
                        .append(Component.text(" " + card.name() + " · ", COL_TEXT))
                        .append(Component.text(card.description().replace("\n", " "), COL_SUBTLE)));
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

    private enum EntryKind {
        GAME,
        WARDROBE,
        SKILLS
    }

    private record ShowcaseEntry(
            EntryKind kind,
            String artKey,
            String title,
            String eyebrow,
            String description,
            GameCard game
    ) {
    }

    private static final class HitRegion {
        final String id;
        final float hitX, hitY, hitW, hitH;
        final ItemDisplay bgItem;
        final TextDisplay fbBg;
        final String defModel;
        final String hovModel;
        final Color fbDef;
        final Color fbHov;
        final Runnable action;

        HitRegion(String id, float x, float y, float w, float h,
                  ItemDisplay bgItem, TextDisplay fbBg,
                  String defModel, String hovModel, Color fbDef, Color fbHov, Runnable action) {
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
        int selectedIndex = 0;
        boolean prevLeft;
        boolean prevRight;
        boolean prevJump;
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
