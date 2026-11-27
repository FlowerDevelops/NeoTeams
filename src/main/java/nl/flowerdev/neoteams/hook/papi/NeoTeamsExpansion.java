package nl.flowerdev.neoteams.hook.papi;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import nl.flowerdev.neoteams.NeoTeams;
import nl.flowerdev.neoteams.storage.DatabaseStorage;
import nl.flowerdev.neoteams.teams.Team;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;

import java.sql.SQLException;

public class NeoTeamsExpansion extends PlaceholderExpansion {
    DatabaseStorage databaseStorage;
    NeoTeams neoTeams;

    public NeoTeamsExpansion(NeoTeams neoTeams) {
        this.neoTeams = neoTeams;
        databaseStorage = neoTeams.databaseStorage;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "neoteams";
    }

    @Override
    public @NotNull String getAuthor() {
        return "FlowerDevelops";
    }

    @Override
    public @NotNull String getVersion() {
        return "1.0"; // Perhaps replace with some wizardry that makes the compiler automagically replace it in the future
    }

    @Override
    public String onRequest(OfflinePlayer player, @NotNull String params) { // %neoteams_PARAMS%
        if (player == null) {
            return ""; // PAPI can call this without a player
        }

        switch (params) {
            case "team":
                try {
                    return databaseStorage.getPlayerTeam(player.getUniqueId().toString())
                            .map(Team::getName)
                            .orElse(neoTeams.langHandler.translate("messages.errors.storage.general.no_team_found"));
                } catch (SQLException e) {
                    neoTeams.logger.warning(neoTeams.langHandler.translate("messages.errors.storage.mysql.sqlexception_general"));
                    return "Error";
                }
        }

        return null; // unknown placeholder
    }
}
