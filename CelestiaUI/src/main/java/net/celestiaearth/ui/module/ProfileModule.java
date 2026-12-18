package net.celestiaearth.ui.module;
import org.bukkit.*;
import org.bukkit.entity.Player;
import net.celestiaearth.ui.*;
public final class ProfileModule {
    private final CelestiaUI plugin;
    public ProfileModule(CelestiaUI plugin) { this.plugin = plugin; }
    public void open(Player viewer, OfflinePlayer target) {
        Player online = target.getPlayer();
        String device = online == null ? "Tidak diketahui" : plugin.bedrock(online) ? "Bedrock" : "Java";
        String time = online == null ? "-" : (online.getStatistic(Statistic.PLAY_ONE_MINUTE) / 72000) + " jam";
        String kills = online == null ? "-" : Integer.toString(online.getStatistic(Statistic.PLAYER_KILLS));
        String deaths = online == null ? "-" : Integer.toString(online.getStatistic(Statistic.DEATHS));
        String text = "IDENTITAS\nNama: " + target.getName() + "\nPangkat: " + plugin.placeholder(target, "rank")
            + "\nGelar: " + plugin.placeholder(target, "tag") + "\nStatus: " + (online == null ? "Luring" : "Daring") + " · " + device
            + "\nWaktu main: " + time + " · Lencana: " + plugin.placeholder(target, "level-badge")
            + "\n\nEKONOMI & WILAYAH\nSaldo: " + plugin.placeholder(target, "balance") + " · Koin: " + plugin.placeholder(target, "coins")
            + "\nTim: " + plugin.placeholder(target, "team") + "\nBlok klaim tersisa: " + plugin.placeholder(target, "claims")
            + "\n\nPROGRES & PERTARUNGAN\nKekuatan: " + plugin.placeholder(target, "power") + " · Pekerjaan: " + plugin.placeholder(target, "jobs")
            + "\nTotal vote: " + plugin.placeholder(target, "votes") + " · Membunuh: " + kills + " · Mati: " + deaths;
        plugin.show(viewer, new Screen("profile", "PASPOR PEMAIN", text, target, plugin.buttons("profile.buttons", viewer, target)));
    }
}
