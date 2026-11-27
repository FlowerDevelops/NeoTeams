package nl.flowerdev.neoteams.handler;

import nl.flowerdev.neoteams.NeoTeams;
import nl.flowerdev.neoteams.storage.Storage;
import nl.flowerdev.neoteams.storage.StorageType;
import nl.flowerdev.neoteams.storage.mysql.MySQLStorage;

public class StorageHandler {
    private final Storage storage;

    public StorageHandler(NeoTeams neoTeams, StorageType storageType) {
        this.storage = switch (storageType) {
            case MYSQL -> new MySQLStorage(neoTeams);
        };
    }

    public Storage get() {
        return storage;
    }
}