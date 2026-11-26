package nl.flowerdev.neoteams.hook;

import nl.flowerdev.neoteams.NeoTeams;
import nl.flowerdev.neoteams.hook.papi.NeoTeamsExpansion;
import org.bukkit.Bukkit;

public class PapiHook {
    NeoTeams neoTeams;

    public PapiHook(NeoTeams neoTeams) {
        this.neoTeams = neoTeams;
    }

    public void init() {
        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            new NeoTeamsExpansion(neoTeams).register();
        }
    }
}
