
package nl.flowerdev.neoteams.storage;

import nl.flowerdev.neoteams.teams.Invite;
import nl.flowerdev.neoteams.teams.PlayerData;
import nl.flowerdev.neoteams.teams.Role;
import nl.flowerdev.neoteams.teams.Team;
import nl.flowerdev.neoteams.teams.TeamMember;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

public interface Storage {

    // Initialization
    void init() throws SQLException;

    // Players
    void upsertPlayer(String uuid, String name) throws SQLException;

    Optional<PlayerData> getPlayer(String uuid) throws SQLException;

    Optional<String> getUuidByName(String name) throws SQLException;

    void updateLastSeen(String uuid, long time) throws SQLException;

    void addKill(String uuid) throws SQLException;

    void addDeath(String uuid) throws SQLException;

    void setTeamChat(String uuid, boolean enabled) throws SQLException;

    void setLeftTeamAt(String uuid, long time) throws SQLException;

    void setCreatedTeamAt(String uuid, long time) throws SQLException;

    // Teams
    Optional<Team> getPlayerTeam(String playerUuid) throws SQLException;

    Optional<Team> getTeamById(int teamId) throws SQLException;

    Optional<Team> getTeamByName(String name) throws SQLException;

    List<Team> getAllTeams() throws SQLException;

    boolean teamNameExists(String name) throws SQLException;

    Optional<Team> createTeam(String name, String ownerUuid) throws SQLException;

    void updateTeam(Team team) throws SQLException;

    void transferOwnership(int teamId, String newOwnerUuid) throws SQLException;

    void deleteTeam(int teamId) throws SQLException;

    // Members
    List<TeamMember> getMembers(int teamId) throws SQLException;

    int getMemberCount(int teamId) throws SQLException;

    void addMember(int teamId, String playerUuid, int roleId) throws SQLException;

    void removeMember(String playerUuid) throws SQLException;

    void setMemberRole(String playerUuid, int roleId) throws SQLException;

    void setMemberTitle(String playerUuid, String title) throws SQLException;

    // Roles and permissions
    Optional<Role> getPlayerRole(String playerUuid) throws SQLException;

    Optional<Role> getPlayerTeamRole(int roleId) throws SQLException;

    List<Role> getRoles(int teamId) throws SQLException;

    Optional<Role> getRoleByName(int teamId, String name) throws SQLException;

    Optional<Role> getDefaultRole(int teamId) throws SQLException;

    Role createRole(int teamId, String name, int priority) throws SQLException;

    void updateRole(Role role) throws SQLException;

    void deleteRole(int roleId, int fallbackRoleId) throws SQLException;

    void addPermission(int roleId, String permission) throws SQLException;

    void removePermission(int roleId, String permission) throws SQLException;

    // Invites
    void createInvite(
            int teamId,
            String playerUuid,
            String inviterUuid,
            long expiresAt
    ) throws SQLException;

    Optional<Invite> getInvite(int teamId, String playerUuid) throws SQLException;

    List<Invite> getInvites(String playerUuid) throws SQLException;

    void deleteInvite(int teamId, String playerUuid) throws SQLException;

    void deleteExpiredInvites() throws SQLException;

    // Bans
    void banPlayer(
            int teamId,
            String playerUuid,
            String bannedBy,
            String reason
    ) throws SQLException;

    void unbanPlayer(int teamId, String playerUuid) throws SQLException;

    boolean isBanned(int teamId, String playerUuid) throws SQLException;

    // Audit log
    void log(
            Integer teamId,
            String teamName,
            String actorUuid,
            String targetUuid,
            String action,
            String details
    ) throws SQLException;
}
