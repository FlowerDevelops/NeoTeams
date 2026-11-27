package nl.flowerdev.neoteams.teams;

public record PlayerData(
        String uuid,
        String name,
        long firstSeen,
        long lastSeen,
        int kills,
        int deaths,
        boolean teamChat,
        Long leftTeamAt,     // null if never left a team
        Long createdTeamAt   // null if never created a team
) {
}