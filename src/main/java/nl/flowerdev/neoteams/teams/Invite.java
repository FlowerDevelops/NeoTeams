package nl.flowerdev.neoteams.teams;

public record Invite(
        int teamId,
        String playerUuid,
        String inviterUuid,
        long createdAt,
        long expiresAt
) {
}