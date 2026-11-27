package nl.flowerdev.neoteams.teams;

public record TeamMember(
        String uuid,
        String name,
        int teamId,
        int roleId,
        String title,   // may be null
        long joinedAt
) {
}