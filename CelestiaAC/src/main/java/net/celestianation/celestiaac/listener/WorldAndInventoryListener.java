package net.celestianation.celestiaac.listener;

import net.celestianation.celestiaac.check.CheckEngine;
import net.celestianation.celestiaac.check.CheckType;
import net.celestianation.celestiaac.check.CompatExemptions;
import net.celestianation.celestiaac.config.ACConfig;
import net.celestianation.celestiaac.data.PlayerState;
import net.celestianation.celestiaac.data.PlayerStateManager;
import net.celestianation.celestiaac.util.VoxelRaycaster;
import net.celestianation.celestiaac.visual.AntiEspService;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityResurrectEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerEditBookEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.Locale;

/**
 * Handles World, Freecam/GhostHand, AutoTotem (Anarchy priority!), InvMove, and BookBan anti-exploit checks.
 */
public final class WorldAndInventoryListener implements Listener {
    private final ACConfig config;
    private final PlayerStateManager states;
    private final CheckEngine engine;
    private final CompatExemptions exemptions;
    private final AntiEspService antiEsp;

    public WorldAndInventoryListener(
            ACConfig config,
            PlayerStateManager states,
            CheckEngine engine,
            CompatExemptions exemptions,
            AntiEspService antiEsp
    ) {
        this.config = config;
        this.states = states;
        this.engine = engine;
        this.exemptions = exemptions;
        this.antiEsp = antiEsp;
    }

    // -------------------------------------------------------------------------
    // AUTOTOTEM (Anarchy flagship check — Java + Bedrock ping-aware!)
    // -------------------------------------------------------------------------

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTotemPop(EntityResurrectEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        states.getOrCreate(player).markTotemPop();
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSwapHand(PlayerSwapHandItemsEvent event) {
        Player player = event.getPlayer();
        PlayerState state = states.getOrCreate(player);
        if (exemptions.isGloballyExempt(player, state)) return;
        ItemStack toOff = event.getOffHandItem();
        Material curOff = player.getInventory().getItemInOffHand().getType();
        if (toOff != null && toOff.getType() == Material.TOTEM_OF_UNDYING && curOff != Material.TOTEM_OF_UNDYING) {
            long sincePop = System.currentTimeMillis() - state.lastTotemPopMs();
            int minMs = state.isBedrock() ? config.autoTotemMinEquipMsBedrock() : config.autoTotemMinEquipMsJava();
            if (sincePop >= 0 && sincePop < minMs) {
                boolean cancel = engine.flag(player, state, CheckType.AUTOTOTEM, 1.5, 2.0,
                        "SwapHandTotem " + sincePop + "ms < " + minMs + "ms (prevOff=" + curOff.name() + ")");
                if (cancel) {
                    event.setCancelled(true);
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInventoryOpen(InventoryOpenEvent event) {
        if (event.getPlayer() instanceof Player p) {
            states.getOrCreate(p).setInventoryOpen(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInventoryClose(InventoryCloseEvent event) {
        if (event.getPlayer() instanceof Player p) {
            PlayerState s = states.getOrCreate(p);
            s.setInventoryOpen(false);
            s.setInvMoveStreak(0);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        PlayerState state = states.getOrCreate(player);
        if (exemptions.isGloballyExempt(player, state)) return;

        long now = System.currentTimeMillis();
        state.markInvClick();

        // 1. AUTOTOTEM: inhuman re-equip to offhand (slot 40) after totem pop
        ItemStack moved = event.getCurrentItem();
        ItemStack cursor = event.getCursor();
        boolean isTotem = (moved != null && moved.getType() == Material.TOTEM_OF_UNDYING)
                || (cursor != null && cursor.getType() == Material.TOTEM_OF_UNDYING);
        boolean targetsOffhand = event.getSlot() == 40
                || event.getRawSlot() == 45
                || (event.getSlotType() == InventoryType.SlotType.QUICKBAR && event.getClick().isKeyboardClick() && event.getHotbarButton() == 40);

        Material curOff = player.getInventory().getItemInOffHand().getType();
        if (isTotem && targetsOffhand && curOff != Material.TOTEM_OF_UNDYING) {
            long sincePop = now - state.lastTotemPopMs();
            int minMs = state.isBedrock() ? config.autoTotemMinEquipMsBedrock() : config.autoTotemMinEquipMsJava();
            String diag = "slot=" + event.getRawSlot()
                    + " click=" + event.getClick().name()
                    + " act=" + event.getAction().name()
                    + " inv=" + state.isInventoryOpen();
            if (sincePop >= 0 && sincePop < minMs) {
                boolean cancel = engine.flag(player, state, CheckType.AUTOTOTEM, 2.0, 2.5,
                        "InvAutoTotem " + sincePop + "ms < " + minMs + "ms (" + diag + ")");
                if (cancel) {
                    event.setCancelled(true);
                    return;
                }
            } else if (!player.isOnGround() && player.isSprinting() && state.airTicks() > 3 && !state.isInventoryOpen()) {
                boolean cancel = engine.flag(player, state, CheckType.AUTOTOTEM, 1.2, 1.2,
                        "SilentTotemSwapWhileSprinting (" + diag + ")");
                if (cancel) {
                    event.setCancelled(true);
                    return;
                }
            } else {
                // Rapid double-click totem pattern across pops
                long betweenClicks = now - state.lastTotemClickMs();
                if (betweenClicks > 0 && betweenClicks < 70L) {
                    engine.flag(player, state, CheckType.AUTOTOTEM, 1.0, 1.0,
                            "RapidTotemClick=" + betweenClicks + "ms (" + diag + ")");
                }
            }
            state.markTotemClick();
        }

        // 2. INVENTORY_MOVE: clicking inventory while actively sprinting/jumping with sustained movement
        if (!state.isBedrock() && player.isSprinting() && player.getVelocity().length() > 0.16) {
            int streak = state.invMoveStreak() + 1;
            state.setInvMoveStreak(streak);
            if (streak >= 4) {
                boolean cancel = engine.flag(player, state, CheckType.INVENTORY_MOVE, 1.2, 1.0,
                        "InvClickWhileSprinting streak=" + streak);
                if (cancel) {
                    event.setCancelled(true);
                }
                state.setInvMoveStreak(0);
            }
        } else {
            state.setInvMoveStreak(Math.max(0, state.invMoveStreak() - 1));
        }
    }

    // -------------------------------------------------------------------------
    // FREECAM / GHOSTHAND (blocks opening containers/blocks through solid walls!)
    // -------------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Block block = event.getClickedBlock();
        if (block == null) return;

        // Always reveal masked Anti-ESP container when actually interacted with legitimately
        antiEsp.revealBlockIfHidden(block.getWorld(), block);

        Player player = event.getPlayer();
        PlayerState state = states.getOrCreate(player);
        if (exemptions.isGloballyExempt(player, state)) return;

        Location eye = player.getEyeLocation();
        double dist = eye.distance(block.getLocation().add(0.5, 0.5, 0.5));
        double maxReach = exemptions.effectiveBlockReach(player, state);

        if (dist > maxReach) {
            boolean cancel = engine.flag(player, state, CheckType.FREECAM, 1.5, 1.8,
                    String.format(Locale.ROOT, "InteractReach=%.2f > %.2f (%s)", dist, maxReach, block.getType().name()));
            if (cancel) {
                event.setCancelled(true);
                return;
            }
        }
        // Wall-piercing GhostHand/Freecam container check
        if (dist > 2.2 && isContainerOrInteractive(block.getType())
                && VoxelRaycaster.isOccludedToBlock(block.getWorld(), eye, block)) {
            boolean cancel = engine.flag(player, state, CheckType.FREECAM, 2.0, 2.0,
                    "GhostHand " + block.getType().name() + " d=" + String.format(Locale.ROOT, "%.2f", dist));
            if (cancel) {
                event.setCancelled(true);
            }
        }
    }

    // -------------------------------------------------------------------------
    // FASTBREAK, NUKER, SCAFFOLD & BLOCK FREECAM
    // -------------------------------------------------------------------------

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockDamage(BlockDamageEvent event) {
        PlayerState state = states.getOrCreate(event.getPlayer());
        state.startBlockDamage(event.getBlock().getLocation());
        antiEsp.revealBlockIfHidden(event.getBlock().getWorld(), event.getBlock());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        antiEsp.revealBlockIfHidden(block.getWorld(), block);

        Player player = event.getPlayer();
        PlayerState state = states.getOrCreate(player);
        if (exemptions.isGloballyExempt(player, state)) return;

        Location eye = player.getEyeLocation();
        double dist = eye.distance(block.getLocation().add(0.5, 0.5, 0.5));
        double maxReach = exemptions.effectiveBlockReach(player, state);

        long now = System.currentTimeMillis();
        int burst = state.pushBlockBreak(now, 500L);
        boolean instamine = false;
        try {
            instamine = block.getBreakSpeed(player) >= 1.0f;
        } catch (Throwable ignored) {
        }

        // 1. Freecam reach/wall break (skip wall raycast on rapid instamine of ordinary blocks where the
        //    front block may not have cleared on the server tick yet; always enforce for containers & hard blocks!)
        if (dist > maxReach) {
            boolean cancel = engine.flag(player, state, CheckType.FREECAM, 1.5, 1.6,
                    String.format(Locale.ROOT, "BreakReach=%.2f > %.2f", dist, maxReach));
            if (cancel) {
                event.setCancelled(true);
                return;
            }
        } else {
            boolean skipWallCheckForInstamine = instamine && burst >= 2
                    && block.getType().getHardness() <= 2.5f
                    && !isContainerOrInteractive(block.getType());
            if (!skipWallCheckForInstamine && dist > 2.75 && VoxelRaycaster.isOccludedToBlock(block.getWorld(), eye, block)) {
                boolean cancel = engine.flag(player, state, CheckType.FREECAM, 1.5, 1.5,
                        "BreakThroughWall " + block.getType().name());
                if (cancel) {
                    event.setCancelled(true);
                    return;
                }
            }
        }

        // 2. NUKER (scales allowance up cleanly for vanilla Haste/Eff V instamine and ExcellentEnchants)
        int hasteBonus = 0;
        PotionEffect haste = player.getPotionEffect(PotionEffectType.HASTE);
        if (haste != null) {
            hasteBonus = Math.min(8, (haste.getAmplifier() + 1) * 3);
        }
        if (instamine) {
            hasteBonus = Math.max(hasteBonus, 5);
        }
        int maxBurst = config.integer("checks.nuker.max-breaks-per-500ms", 13)
                + hasteBonus
                + (state.isBedrock() ? 3 : 0);
        if (burst > maxBurst && block.getType().getHardness() > 0.35f) {
            boolean cancel = engine.flag(player, state, CheckType.NUKER, 1.4, 1.5,
                    "BreakBurst=" + burst + "/500ms (max " + maxBurst + ")");
            if (cancel) {
                event.setCancelled(true);
                return;
            }
        } else {
            engine.rewardPass(state, CheckType.NUKER, 0.05);
        }

        // 3. FASTBREAK (coarse server-side minimum time check for hard blocks like Obsidian/Stone)
        if (block.getType() == Material.OBSIDIAN || block.getType() == Material.CRYING_OBSIDIAN
                || block.getType() == Material.ANCIENT_DEBRIS) {
            Location started = state.blockDamageLoc();
            if (started != null && started.equals(block.getLocation())) {
                long elapsed = now - state.blockDamageStartMs();
                long minMs = config.integer("checks.fastbreak.obsidian-min-ms", 1200);
                if (elapsed > 0 && elapsed < minMs) {
                    boolean cancel = engine.flag(player, state, CheckType.FASTBREAK, 1.5, 1.6,
                            "Obsidian=" + elapsed + "ms < " + minMs + "ms");
                    if (cancel) {
                        event.setCancelled(true);
                    }
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        Player player = event.getPlayer();
        PlayerState state = states.getOrCreate(player);
        if (exemptions.isGloballyExempt(player, state)) return;

        Block placed = event.getBlockPlaced();
        Block against = event.getBlockAgainst();
        Location eye = player.getEyeLocation();
        double dist = eye.distance(placed.getLocation().add(0.5, 0.5, 0.5));
        double maxReach = exemptions.effectiveBlockReach(player, state);

        if (dist > maxReach) {
            boolean cancel = engine.flag(player, state, CheckType.FREECAM, 1.5, 1.6,
                    String.format(Locale.ROOT, "PlaceReach=%.2f > %.2f", dist, maxReach));
            if (cancel) {
                event.setCancelled(true);
                return;
            }
        }

        // SCAFFOLD: placing blocks directly underneath while looking far away/upward (Bedrock allowed front-bridging!)
        if (!state.isBedrock() && placed.getY() < player.getLocation().getBlockY()
                && against.getFace(placed) != BlockFace.UP && player.isSprinting()) {
            Vector look = eye.getDirection().normalize();
            Vector toFace = placed.getLocation().add(0.5, 0.5, 0.5).toVector().subtract(eye.toVector()).normalize();
            double angleDeg = Math.toDegrees(look.angle(toFace));
            if (angleDeg > 82.0) {
                boolean cancel = engine.flag(player, state, CheckType.SCAFFOLD, 1.3, 1.1,
                        String.format(Locale.ROOT, "ScaffoldAngle=%.1f°", angleDeg));
                if (cancel) {
                    event.setCancelled(true);
                }
            } else {
                engine.rewardPass(state, CheckType.SCAFFOLD, 0.08);
            }
        }
    }

    // -------------------------------------------------------------------------
    // BOOKBAN / OVERSIZED BOOK EXPLOIT PROTECTION
    // -------------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBookEdit(PlayerEditBookEvent event) {
        BookMeta meta = event.getNewBookMeta();
        int maxPages = config.integer("checks.bad_packets.max-book-pages", 50);
        int maxChars = config.integer("checks.bad_packets.max-book-page-chars", 1024);
        if (meta.getPageCount() > maxPages) {
            event.setCancelled(true);
            engine.flag(event.getPlayer(), states.getOrCreate(event.getPlayer()), CheckType.BAD_PACKETS,
                    3.0, 2.5, "BookPages=" + meta.getPageCount());
            return;
        }
        for (int i = 1; i <= meta.getPageCount(); i++) {
            String page = meta.getPage(i);
            if (page.length() > maxChars) {
                event.setCancelled(true);
                engine.flag(event.getPlayer(), states.getOrCreate(event.getPlayer()), CheckType.BAD_PACKETS,
                        3.0, 2.5, "BookPageChars=" + page.length());
                return;
            }
        }
    }

    private static boolean isContainerOrInteractive(Material m) {
        return switch (m) {
            case CHEST, TRAPPED_CHEST, BARREL, ENDER_CHEST, HOPPER, DISPENSER, DROPPER,
                 FURNACE, BLAST_FURNACE, SMOKER, BREWING_STAND, LEVER, CRAFTING_TABLE,
                 ANVIL, CHIPPED_ANVIL, DAMAGED_ANVIL, ENCHANTING_TABLE -> true;
            default -> m.name().endsWith("SHULKER_BOX") || m.name().endsWith("BUTTON");
        };
    }
}
