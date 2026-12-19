package net.celestianation.celestiahubui.service;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.celestianation.celestiahubui.CelestiaHubUIPlugin;
import net.celestianation.celestiahubui.config.GameCard;
import net.celestianation.celestiahubui.config.HubConfig;
import net.celestianation.celestiahubui.config.TabConfig;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.event.ClickCallback;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Native Paper Dialog API renderer (MC 1.21.6+ / Paper 1.21.7+).
 *
 * Honest tradeoff note:
 * Paper Dialog is a native modal dialog screen, NOT a freeform fullscreen canvas
 * like LocoUI's proprietary boss-bar core-shader renderer. When the separate
 * CelestiaHubUI Java resource pack is loaded, celestiahub:ui bitmap banners are
 * shown side-by-side above a 3-column Play button grid. Without the pack, it
 * falls back cleanly to vanilla ItemStack bodies. Older Java clients (< 1.21.6
 * via ViaBackwards) fall back to clickable Adventure chat components.
 */
@SuppressWarnings("UnstableApiUsage")
public final class JavaDialogRenderer {
    private static final Key DEFAULT_FONT = Key.key("minecraft", "default");
    private static final TextColor COLOR_PARCHMENT = TextColor.color(0xF5F7FA);
    private static final TextColor COLOR_MUTED = TextColor.color(0x9EA7B8);
    private static final TextColor COLOR_PERIWINKLE = TextColor.color(0xCBD5E6);
    private static final TextColor COLOR_GREEN = TextColor.color(0x6BE875);
    private static final TextColor COLOR_OAK = TextColor.color(0xC7CFDC);

    private static final String GAP_8PX = "\uE922";

    private static final Duration CALLBACK_LIFETIME = Duration.ofMinutes(30);

    private final CelestiaHubUIPlugin plugin;
    private final ActionDispatcher actions;

    public JavaDialogRenderer(CelestiaHubUIPlugin plugin, ActionDispatcher actions) {
        this.plugin = plugin;
        this.actions = actions;
    }

    public void openGames(Player player, boolean useBannerPack) {
        HubConfig cfg = plugin.hubConfig();
        List<GameCard> cards = cfg.enabledGames();
        Key uiFont = parseKeyOrDefault(cfg.fontKey());

        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(buildHeaderLine(cfg, HubTab.GAMES, useBannerPack, uiFont), cfg.dialogBodyWidth()));

        if (useBannerPack && !cards.isEmpty()) {
            // Render 144x81 (exact 16:9) branded pixel-art banners from celestiahub:ui side-by-side.
            // 81px-tall bitmap glyphs (ascent 72) extend ~72px above baseline and ~9px below,
            // so reserve 9 blank space-filled lines above (~81px) and 1 below to prevent overlap.
            Component bannerRow = Component.text(" \n \n \n \n \n \n \n \n \n").font(DEFAULT_FONT);
            for (int i = 0; i < cards.size(); i++) {
                GameCard card = cards.get(i);
                if (i > 0) {
                    bannerRow = bannerRow.append(Component.text(GAP_8PX).font(uiFont));
                }
                String glyph = card.javaBannerGlyph();
                if (!glyph.isEmpty()) {
                    bannerRow = bannerRow.append(
                            Component.text(glyph)
                                    .font(uiFont)
                                    .color(NamedTextColor.WHITE)
                    );
                }
            }
            bannerRow = bannerRow.append(Component.text("\n ").font(DEFAULT_FONT));
            body.add(DialogBody.plainMessage(bannerRow, cfg.dialogBodyWidth()));

            // Text summary row keeping all letters on native minecraft:default
            Component summary = Component.empty();
            for (int i = 0; i < cards.size(); i++) {
                GameCard card = cards.get(i);
                if (i > 0) {
                    summary = summary.append(Component.text("   |   ").color(COLOR_OAK).font(DEFAULT_FONT));
                }
                TextColor accent = parseHexColor(card.accentColor(), COLOR_PERIWINKLE);
                summary = summary
                        .append(Component.text(card.name(), accent, TextDecoration.BOLD).font(DEFAULT_FONT));
                if (!card.description().isBlank()) {
                    summary = summary
                            .append(Component.text(" - " + card.description(), COLOR_MUTED).font(DEFAULT_FONT));
                }
                if (!card.features().isBlank()) {
                    summary = summary
                            .append(Component.text(" (" + card.features() + ")", TextColor.color(0x6E7789)).font(DEFAULT_FONT));
                }
            }
            body.add(DialogBody.plainMessage(summary, cfg.dialogBodyWidth()));
        } else {
            // Clean vanilla fallback using ItemStack icons (no custom glyphs, zero tofu)
            for (GameCard card : cards) {
                ItemStack icon = new ItemStack(card.javaVanillaMaterial());
                TextColor accent = parseHexColor(card.accentColor(), COLOR_PERIWINKLE);
                Component desc = Component.empty()
                        .append(Component.text(card.name(), accent, TextDecoration.BOLD).font(DEFAULT_FONT));
                if (!card.description().isBlank()) {
                    desc = desc.append(Component.newline())
                            .append(Component.text(card.description(), COLOR_MUTED).font(DEFAULT_FONT));
                }
                body.add(DialogBody.item(
                        icon,
                        DialogBody.plainMessage(desc, Math.max(160, cfg.dialogBodyWidth() - 40)),
                        false,
                        false,
                        18,
                        18
                ));
            }
        }

        List<ActionButton> buttons = new ArrayList<>();
        int playWidth = cfg.playButtonWidth();

        for (GameCard card : cards) {
            TextColor accent = parseHexColor(card.accentColor(), COLOR_GREEN);
            Component label = Component.empty()
                    .append(Component.text(cfg.playButtonLabel() + " ", COLOR_PARCHMENT, TextDecoration.BOLD).font(DEFAULT_FONT))
                    .append(Component.text(card.name(), accent, TextDecoration.BOLD).font(DEFAULT_FONT))
                    .append(card.hotkey().isBlank() ? Component.empty()
                            : Component.text("  " + card.hotkey(), COLOR_MUTED).font(DEFAULT_FONT));
            Component tooltip = Component.empty()
                    .append(Component.text(card.name(), accent, TextDecoration.BOLD).font(DEFAULT_FONT));
            if (!card.detail().isBlank()) {
                tooltip = tooltip.append(Component.newline())
                        .append(Component.text(card.detail(), COLOR_PARCHMENT).font(DEFAULT_FONT));
            } else if (!card.description().isBlank()) {
                tooltip = tooltip.append(Component.newline())
                        .append(Component.text(card.description(), COLOR_MUTED).font(DEFAULT_FONT));
            }
            if (!card.features().isBlank()) {
                tooltip = tooltip.append(Component.newline())
                        .append(Component.text(card.features(), COLOR_MUTED).font(DEFAULT_FONT));
            }
            tooltip = tooltip.append(Component.newline())
                    .append(Component.text("Click to join", accent).font(DEFAULT_FONT));

            ActionButton playButton = ActionButton.builder(label)
                    .width(playWidth)
                    .tooltip(tooltip)
                    .action(DialogAction.customClick(
                            (view, audience) -> {
                                if (audience instanceof Player target) {
                                    actions.executeGameAction(target, card, false);
                                }
                            },
                            onceCallback()
                    ))
                    .build();
            buttons.add(playButton);
        }

        appendNavButtons(buttons, cfg, HubTab.GAMES, useBannerPack, playWidth);

        int columns = Math.max(1, Math.min(3, Math.max(cards.size(), 3)));
        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Component.text(cfg.title(), COLOR_PARCHMENT, TextDecoration.BOLD).font(DEFAULT_FONT))
                        .canCloseWithEscape(true)
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .body(body)
                        .inputs(List.of())
                        .build())
                .type(DialogType.multiAction(buttons)
                        .columns(columns)
                        .exitAction(buildCloseButton(cfg))
                        .build())
        );

        player.showDialog(dialog);
    }

    public void openInfo(Player player, boolean useBannerPack) {
        HubConfig cfg = plugin.hubConfig();
        TabConfig.InfoTab info = cfg.infoTab();
        Key uiFont = parseKeyOrDefault(cfg.fontKey());

        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(buildHeaderLine(cfg, HubTab.INFO, useBannerPack, uiFont), cfg.dialogBodyWidth()));

        for (String line : info.lines()) {
            String resolved = plugin.placeholders().apply(player, line);
            body.add(DialogBody.plainMessage(
                    Component.text(resolved, COLOR_PARCHMENT).font(DEFAULT_FONT),
                    cfg.dialogBodyWidth()
            ));
        }

        List<ActionButton> buttons = new ArrayList<>();
        appendNavButtons(buttons, cfg, HubTab.INFO, useBannerPack, cfg.playButtonWidth());

        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Component.text(info.title(), COLOR_PARCHMENT, TextDecoration.BOLD).font(DEFAULT_FONT))
                        .canCloseWithEscape(true)
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .body(body)
                        .inputs(List.of())
                        .build())
                .type(DialogType.multiAction(buttons)
                        .columns(Math.max(1, buttons.size()))
                        .exitAction(buildCloseButton(cfg))
                        .build())
        );

        player.showDialog(dialog);
    }

    public void openLinks(Player player, boolean useBannerPack) {
        HubConfig cfg = plugin.hubConfig();
        TabConfig.LinksTab links = cfg.linksTab();
        Key uiFont = parseKeyOrDefault(cfg.fontKey());

        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(buildHeaderLine(cfg, HubTab.LINKS, useBannerPack, uiFont), cfg.dialogBodyWidth()));

        List<ActionButton> buttons = new ArrayList<>();
        int width = cfg.playButtonWidth();

        for (TabConfig.LinkItem item : links.items()) {
            boolean configured = HubConfig.isSafeHttpUrl(item.url());
            Component label = Component.text(item.label(), configured ? COLOR_PERIWINKLE : COLOR_MUTED, TextDecoration.BOLD)
                    .font(DEFAULT_FONT);
            Component tooltip = Component.empty()
                    .append(Component.text(item.description().isBlank() ? item.label() : item.description(), COLOR_PARCHMENT).font(DEFAULT_FONT))
                    .append(Component.newline())
                    .append(Component.text(configured ? item.url() : "URL not configured yet", COLOR_MUTED).font(DEFAULT_FONT));

            DialogAction action;
            if (configured) {
                action = DialogAction.staticAction(ClickEvent.openUrl(item.url().trim()));
            } else {
                action = DialogAction.customClick(
                        (view, audience) -> {
                            if (audience instanceof Player target) {
                                actions.sendLinkToChat(target, item, false);
                            }
                        },
                        onceCallback()
                );
            }
            buttons.add(ActionButton.builder(label)
                    .width(width)
                    .tooltip(tooltip)
                    .action(action)
                    .build());
        }

        appendNavButtons(buttons, cfg, HubTab.LINKS, useBannerPack, width);

        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Component.text(links.title(), COLOR_PARCHMENT, TextDecoration.BOLD).font(DEFAULT_FONT))
                        .canCloseWithEscape(true)
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .body(body)
                        .inputs(List.of())
                        .build())
                .type(DialogType.multiAction(buttons)
                        .columns(Math.max(1, Math.min(3, Math.max(links.items().size(), 1))))
                        .exitAction(buildCloseButton(cfg))
                        .build())
        );

        player.showDialog(dialog);
    }

    public void openLegacyChatFallback(Player player, HubTab activeTab) {
        HubConfig cfg = plugin.hubConfig();
        player.sendMessage(Component.empty()
                .append(Component.text("=== " + cfg.title(), COLOR_PARCHMENT, TextDecoration.BOLD))
                .append(Component.text(" (" + cfg.subtitle() + ") ===", COLOR_MUTED)));

        if (activeTab == HubTab.INFO && cfg.infoTab().enabled()) {
            for (String line : cfg.infoTab().lines()) {
                player.sendMessage(Component.text(" - " + plugin.placeholders().apply(player, line), COLOR_PARCHMENT));
            }
        } else if (activeTab == HubTab.LINKS && cfg.linksTab().enabled()) {
            for (TabConfig.LinkItem item : cfg.linksTab().items()) {
                if (HubConfig.isSafeHttpUrl(item.url())) {
                    player.sendMessage(Component.empty()
                            .append(Component.text(" [", COLOR_OAK))
                            .append(Component.text(item.label(), COLOR_PERIWINKLE, TextDecoration.UNDERLINED)
                                    .clickEvent(ClickEvent.openUrl(item.url().trim()))
                                    .hoverEvent(HoverEvent.showText(Component.text(item.url().trim(), COLOR_MUTED))))
                            .append(Component.text("] ", COLOR_OAK))
                            .append(Component.text(item.description(), COLOR_MUTED)));
                } else {
                    player.sendMessage(Component.text(" [" + item.label() + "] (not configured)", COLOR_MUTED));
                }
            }
        } else {
            Component row = Component.empty();
            for (GameCard card : cfg.enabledGames()) {
                TextColor accent = parseHexColor(card.accentColor(), COLOR_GREEN);
                row = row.append(Component.text(" [", COLOR_OAK))
                        .append(Component.text(cfg.playButtonLabel() + " " + card.name(), accent, TextDecoration.BOLD)
                                .clickEvent(ClickEvent.runCommand("/chub play " + card.id()))
                                .hoverEvent(HoverEvent.showText(Component.text(card.description(), COLOR_MUTED))))
                        .append(Component.text("]", COLOR_OAK));
            }
            player.sendMessage(row);
        }

        Component nav = Component.text("Tabs:", COLOR_MUTED);
        if (cfg.gamesTab().enabled()) {
            nav = nav.append(Component.text(" "))
                    .append(Component.text("[" + cfg.gamesTab().label() + "]", activeTab == HubTab.GAMES ? COLOR_PERIWINKLE : COLOR_PARCHMENT)
                            .clickEvent(ClickEvent.runCommand("/chub games")));
        }
        if (cfg.infoTab().enabled()) {
            nav = nav.append(Component.text(" "))
                    .append(Component.text("[" + cfg.infoTab().label() + "]", activeTab == HubTab.INFO ? COLOR_PERIWINKLE : COLOR_PARCHMENT)
                            .clickEvent(ClickEvent.runCommand("/chub info")));
        }
        if (cfg.linksTab().enabled()) {
            nav = nav.append(Component.text(" "))
                    .append(Component.text("[" + cfg.linksTab().label() + "]", activeTab == HubTab.LINKS ? COLOR_PERIWINKLE : COLOR_PARCHMENT)
                            .clickEvent(ClickEvent.runCommand("/chub links")));
        }
        player.sendMessage(nav);
    }

    private Component buildHeaderLine(HubConfig cfg, HubTab activeTab, boolean useBannerPack, Key uiFont) {
        Component header = Component.empty();
        if (!cfg.subtitle().isBlank()) {
            int online = org.bukkit.Bukkit.getOnlinePlayers().size();
            String sub = cfg.subtitle().replace("{online}", String.valueOf(online));
            header = header.append(Component.text(sub, COLOR_MUTED).font(DEFAULT_FONT));
        }
        return header;
    }

    private void appendNavButtons(List<ActionButton> buttons, HubConfig cfg, HubTab activeTab, boolean useBannerPack, int width) {
        if (cfg.gamesTab().enabled()) {
            boolean active = activeTab == HubTab.GAMES;
            buttons.add(ActionButton.builder(
                            Component.text(active ? "• " + cfg.gamesTab().label() + " •" : cfg.gamesTab().label(),
                                    active ? COLOR_GREEN : COLOR_OAK)
                                    .decoration(TextDecoration.BOLD, active)
                                    .font(DEFAULT_FONT))
                    .width(width)
                    .tooltip(Component.text("View available games", COLOR_MUTED).font(DEFAULT_FONT))
                    .action(DialogAction.customClick(
                            (view, audience) -> {
                                if (audience instanceof Player target) {
                                    openGames(target, useBannerPack);
                                }
                            },
                            onceCallback()
                    ))
                    .build());
        }
        if (cfg.infoTab().enabled()) {
            boolean active = activeTab == HubTab.INFO;
            buttons.add(ActionButton.builder(
                            Component.text(active ? "• " + cfg.infoTab().label() + " •" : cfg.infoTab().label(),
                                    active ? COLOR_PERIWINKLE : COLOR_OAK)
                                    .decoration(TextDecoration.BOLD, active)
                                    .font(DEFAULT_FONT))
                    .width(width)
                    .tooltip(Component.text(cfg.infoTab().title(), COLOR_MUTED).font(DEFAULT_FONT))
                    .action(DialogAction.customClick(
                            (view, audience) -> {
                                if (audience instanceof Player target) {
                                    if (!cfg.infoTab().command().isBlank()) {
                                        target.closeDialog();
                                        actions.executePlayerCommand(target, cfg.infoTab().command());
                                    } else {
                                        openInfo(target, useBannerPack);
                                    }
                                }
                            },
                            onceCallback()
                    ))
                    .build());
        }
        if (cfg.linksTab().enabled()) {
            boolean active = activeTab == HubTab.LINKS;
            buttons.add(ActionButton.builder(
                            Component.text(active ? "• " + cfg.linksTab().label() + " •" : cfg.linksTab().label(),
                                    active ? COLOR_PERIWINKLE : COLOR_OAK)
                                    .decoration(TextDecoration.BOLD, active)
                                    .font(DEFAULT_FONT))
                    .width(width)
                    .tooltip(Component.text(cfg.linksTab().title(), COLOR_MUTED).font(DEFAULT_FONT))
                    .action(DialogAction.customClick(
                            (view, audience) -> {
                                if (audience instanceof Player target) {
                                    if (!cfg.linksTab().command().isBlank()) {
                                        target.closeDialog();
                                        actions.executePlayerCommand(target, cfg.linksTab().command());
                                    } else {
                                        openLinks(target, useBannerPack);
                                    }
                                }
                            },
                            onceCallback()
                    ))
                    .build());
        }
    }

    private ActionButton buildCloseButton(HubConfig cfg) {
        return ActionButton.builder(Component.text(cfg.closeButtonLabel(), COLOR_MUTED).font(DEFAULT_FONT))
                .width(100)
                .action(DialogAction.customClick(
                        (view, audience) -> {
                            if (audience instanceof Player target) {
                                target.closeDialog();
                            }
                        },
                        onceCallback()
                ))
                .build();
    }

    private static ClickCallback.Options onceCallback() {
        return ClickCallback.Options.builder()
                .uses(1)
                .lifetime(CALLBACK_LIFETIME)
                .build();
    }

    private static Key parseKeyOrDefault(String raw) {
        try {
            return Key.key(raw);
        } catch (Exception ignored) {
            return Key.key("celestiahub", "ui");
        }
    }

    private static TextColor parseHexColor(String hex, TextColor fallback) {
        if (hex == null || hex.isBlank()) {
            return fallback;
        }
        TextColor parsed = TextColor.fromHexString(hex.trim());
        return parsed != null ? parsed : fallback;
    }

    public enum HubTab {
        GAMES,
        INFO,
        LINKS
    }
}
