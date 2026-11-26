package nl.flowerdev.neoteams.handler;

import nl.flowerdev.neoteams.NeoTeams;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;

public class LangHandler {
    private final NeoTeams neoTeams;
    File languageFile;
    YamlConfiguration languageConfiguration;

    public LangHandler(NeoTeams neoTeams) {
        this.neoTeams = neoTeams;
    }

    public void init() {
        // TODO: make it recursively save language files, for now it's fine
        neoTeams.saveResource("lang/en_us.yml", false);

        String language = neoTeams.getConfig().getString("lang");
        File languageFile = new File(neoTeams.getDataFolder(), "lang/" + language + ".yml");

        if (!languageFile.exists()) {
            neoTeams.logger.severe("[Critical Error] DecentTeams could not find the language file referred to in config.yml.");
            Bukkit.getPluginManager().disablePlugin(neoTeams);
            return;
        }

        this.languageFile = languageFile;
        this.languageConfiguration = YamlConfiguration.loadConfiguration(languageFile);
    }

    public String translate(String key) {
        if (key.length() > 250) {
            return "N/A";
        }

        String result = languageConfiguration.getString(key);
        if (result == null) {
            return "N/A";
        }

        return result;
    }
}
