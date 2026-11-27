package nl.flowerdev.neoteams.storage.mysql;

import nl.flowerdev.neoteams.NeoTeams;
import nl.flowerdev.neoteams.storage.Storage;
import nl.flowerdev.neoteams.teams.Invite;
import nl.flowerdev.neoteams.teams.PlayerData;
import nl.flowerdev.neoteams.teams.Role;
import nl.flowerdev.neoteams.teams.Team;
import nl.flowerdev.neoteams.teams.TeamMember;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;

import java.sql.*;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

public class MySQLStorage implements Storage { // Already sorry for the heavily commented code, hehe
    NeoTeams neoTeams;
    Connection connection;
    FileConfiguration config;

    // Columns used whenever a Team is read, keep in sync with mapTeam()
    private static final String TEAM_COLUMNS =
            "t.id, t.name, t.tag, t.color, t.description, t.owner_uuid, t.created_at, t.open, t.friendly_fire";

    // Default roles that every new team gets - Quick note, priority is the weight
    private static final Set<String> OWNER_PERMISSIONS = Set.of("invite", "kick", "promote", "ban", "edit");
    private static final Set<String> OFFICER_PERMISSIONS = Set.of("invite", "kick");
    private static final Set<String> MEMBER_PERMISSIONS = Set.of();

    public MySQLStorage(NeoTeams neoTeams) {
        this.neoTeams = neoTeams;
    }

    // Load the driver
    static {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            throw new RuntimeException();
        }
    }

    @Override
    public void init() throws SQLException {
        this.config = neoTeams.getConfig();

        String jdbc = config.getString("storage.mysql.jdbc");
        String user = config.getString("storage.mysql.user");
        String password = config.getString("storage.mysql.password");

        if (jdbc == null || user == null || password == null) {
            neoTeams.logger.severe(neoTeams.langHandler.translate("messages.errors.storage.mysql.config_not_set"));
            Bukkit.getPluginManager().disablePlugin(neoTeams);
            return;
        }

        // IntelliJ marks that jdbc may be null?? I don't think it can
        this.connection = DriverManager.getConnection(
                jdbc, user, password
        );

        try {
            setup();
        } catch (SQLException e) {
            neoTeams.logger.severe(neoTeams.langHandler.translate("messages.errors.storage.mysql.sqlexception_setup"));
            Bukkit.getPluginManager().disablePlugin(neoTeams);
        }
    }

    public void setup() throws SQLException {
        try (Statement statement = connection.createStatement()) {
            // Users table - Quick note, the left_team_at and created_team_at are both for cooldowns
            statement.executeUpdate("""
            CREATE TABLE IF NOT EXISTS players (
                 uuid            CHAR(36)    PRIMARY KEY,
                 last_name       VARCHAR(16) NOT NULL,
                 first_seen      BIGINT      NOT NULL,
                 last_seen       BIGINT      NOT NULL,
                 kills           INTEGER     NOT NULL DEFAULT 0,
                 deaths          INTEGER     NOT NULL DEFAULT 0,
                 team_chat       BOOLEAN     NOT NULL DEFAULT FALSE,
                 left_team_at    BIGINT      NULL,
                 created_team_at BIGINT      NULL
             );
            """);

            // Teams table - Quick note, team_leader is the UUID of the team owner & open is public or private
            statement.executeUpdate("""
            CREATE TABLE IF NOT EXISTS teams (
                 id             INTEGER      PRIMARY KEY AUTO_INCREMENT,
                 name           VARCHAR(32)  NOT NULL UNIQUE,
                 tag            VARCHAR(8)   NULL,
                 color          VARCHAR(16)  NULL,
                 description    VARCHAR(256) NULL,
                 owner_uuid     CHAR(36)     NOT NULL,
                 created_at     BIGINT       NOT NULL,
                 open           BOOLEAN      NOT NULL DEFAULT FALSE,
                 friendly_fire  BOOLEAN      NOT NULL DEFAULT FALSE,
                 FOREIGN KEY (owner_uuid) REFERENCES players(uuid)
             );
            """);

            // Team roles table - Quick note, priority is like a weight :)
            statement.executeUpdate("""
            CREATE TABLE IF NOT EXISTS team_roles (
                id       INTEGER     PRIMARY KEY AUTO_INCREMENT,
                team_id  INTEGER     NOT NULL,
                name     VARCHAR(16) NOT NULL,
                priority INTEGER     NOT NULL DEFAULT 0,
                UNIQUE (team_id, name),
                FOREIGN KEY (team_id) REFERENCES teams(id) ON DELETE CASCADE
            );
            """);

            // Team permissions table - Quick note, there is no quick note here
            statement.executeUpdate("""
            CREATE TABLE IF NOT EXISTS role_permissions (
                role_id    INTEGER     NOT NULL,
                permission VARCHAR(48) NOT NULL,
                PRIMARY KEY (role_id, permission),
                FOREIGN KEY (role_id) REFERENCES team_roles(id) ON DELETE CASCADE
            );
            """);

            // Team members - Quick note, player_uuid as PK means one team per player
            // (MySQL creates an index on team_id by itself because of the foreign key)
            statement.executeUpdate("""
            CREATE TABLE IF NOT EXISTS team_members (
                player_uuid CHAR(36)    PRIMARY KEY,
                team_id     INTEGER     NOT NULL,
                role_id     INTEGER     NOT NULL,
                title       VARCHAR(24) NULL,
                joined_at   BIGINT      NOT NULL,
                FOREIGN KEY (player_uuid) REFERENCES players(uuid) ON DELETE CASCADE,
                FOREIGN KEY (team_id)     REFERENCES teams(id)     ON DELETE CASCADE,
                FOREIGN KEY (role_id)     REFERENCES team_roles(id)
            );
            """);

            // Team invites - Quick note, expires_at lets you clean up old invites
            statement.executeUpdate("""
            CREATE TABLE IF NOT EXISTS team_invites (
                team_id      INTEGER  NOT NULL,
                player_uuid  CHAR(36) NOT NULL,
                inviter_uuid CHAR(36) NOT NULL,
                created_at   BIGINT   NOT NULL,
                expires_at   BIGINT   NOT NULL,
                PRIMARY KEY (team_id, player_uuid),
                FOREIGN KEY (team_id)      REFERENCES teams(id)     ON DELETE CASCADE,
                FOREIGN KEY (player_uuid)  REFERENCES players(uuid) ON DELETE CASCADE,
                FOREIGN KEY (inviter_uuid) REFERENCES players(uuid) ON DELETE CASCADE
            );
            """);

            // Team bans - Quick note, stops a player from rejoining a specific team
            statement.executeUpdate("""
            CREATE TABLE IF NOT EXISTS team_bans (
                team_id     INTEGER      NOT NULL,
                player_uuid CHAR(36)     NOT NULL,
                banned_by   CHAR(36)     NOT NULL,
                reason      VARCHAR(128) NULL,
                created_at  BIGINT       NOT NULL,
                PRIMARY KEY (team_id, player_uuid),
                FOREIGN KEY (team_id)     REFERENCES teams(id)     ON DELETE CASCADE,
                FOREIGN KEY (player_uuid) REFERENCES players(uuid) ON DELETE CASCADE
            );
            """);

            // Audit log - Quick note, no foreign key on team_id so history survives a disband
            statement.executeUpdate("""
            CREATE TABLE IF NOT EXISTS team_audit_log (
                id          BIGINT       PRIMARY KEY AUTO_INCREMENT,
                team_id     INTEGER      NULL,
                team_name   VARCHAR(32)  NULL,
                actor_uuid  CHAR(36)     NULL,
                target_uuid CHAR(36)     NULL,
                action      VARCHAR(32)  NOT NULL,
                details     VARCHAR(256) NULL,
                created_at  BIGINT       NOT NULL
            );
            """);
        }
    }

    // ------------------------------------------------------------------
    // Players
    // ------------------------------------------------------------------

    // Call on join: inserts the player, or refreshes name and last_seen if they already exist
    @Override
    public void upsertPlayer(String uuid, String name) throws SQLException {
        long now = System.currentTimeMillis();
        update("""
        INSERT INTO players (uuid, last_name, first_seen, last_seen)
        VALUES (?, ?, ?, ?)
        ON DUPLICATE KEY UPDATE last_name = ?, last_seen = ?
        """, uuid, name, now, now, name, now);
    }

    @Override
    public Optional<PlayerData> getPlayer(String uuid) throws SQLException {
        String sql = """
        SELECT uuid, last_name, first_seen, last_seen, kills, deaths,
               team_chat, left_team_at, created_team_at
        FROM players
        WHERE uuid = ?
        """;

        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, uuid);

            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }

                return Optional.of(new PlayerData(
                        rs.getString("uuid"),
                        rs.getString("last_name"),
                        rs.getLong("first_seen"),
                        rs.getLong("last_seen"),
                        rs.getInt("kills"),
                        rs.getInt("deaths"),
                        rs.getBoolean("team_chat"),
                        getNullableLong(rs, "left_team_at"),
                        getNullableLong(rs, "created_team_at")
                ));
            }
        }
    }

    // For commands like /team invite <offline player>
    @Override
    public Optional<String> getUuidByName(String name) throws SQLException {
        String sql = "SELECT uuid FROM players WHERE last_name = ? ORDER BY last_seen DESC LIMIT 1";

        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, name);

            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(rs.getString("uuid")) : Optional.empty();
            }
        }
    }

    @Override
    public void updateLastSeen(String uuid, long time) throws SQLException {
        update("UPDATE players SET last_seen = ? WHERE uuid = ?", time, uuid);
    }

    @Override
    public void addKill(String uuid) throws SQLException {
        update("UPDATE players SET kills = kills + 1 WHERE uuid = ?", uuid);
    }

    @Override
    public void addDeath(String uuid) throws SQLException {
        update("UPDATE players SET deaths = deaths + 1 WHERE uuid = ?", uuid);
    }

    @Override
    public void setTeamChat(String uuid, boolean enabled) throws SQLException {
        update("UPDATE players SET team_chat = ? WHERE uuid = ?", enabled, uuid);
    }

    // Cooldown, set when a player leaves a team
    @Override
    public void setLeftTeamAt(String uuid, long time) throws SQLException {
        update("UPDATE players SET left_team_at = ? WHERE uuid = ?", time, uuid);
    }

    // Cooldown, set when a player creates a team
    @Override
    public void setCreatedTeamAt(String uuid, long time) throws SQLException {
        update("UPDATE players SET created_team_at = ? WHERE uuid = ?", time, uuid);
    }

    // ------------------------------------------------------------------
    // Teams
    // ------------------------------------------------------------------

    @Override
    public Optional<Team> getPlayerTeam(String playerUuid) throws SQLException {
        String sql = "SELECT " + TEAM_COLUMNS + """
         FROM team_members m
         JOIN teams t ON t.id = m.team_id
         WHERE m.player_uuid = ?
        """;

        return queryTeam(sql, playerUuid);
    }

    @Override
    public Optional<Team> getTeamById(int teamId) throws SQLException {
        return queryTeam("SELECT " + TEAM_COLUMNS + " FROM teams t WHERE t.id = ?", teamId);
    }

    // Name lookup is case-insensitive with MySQL's default collation
    @Override
    public Optional<Team> getTeamByName(String name) throws SQLException {
        return queryTeam("SELECT " + TEAM_COLUMNS + " FROM teams t WHERE t.name = ?", name);
    }

    @Override
    public List<Team> getAllTeams() throws SQLException {
        List<Team> teams = new ArrayList<>();

        try (Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("SELECT " + TEAM_COLUMNS + " FROM teams t")) {
            while (rs.next()) {
                teams.add(mapTeam(rs));
            }
        }

        return teams;
    }

    @Override
    public boolean teamNameExists(String name) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("SELECT 1 FROM teams WHERE name = ?")) {
            ps.setString(1, name);

            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    // Creates the team, its default roles and the owner's membership in one transaction
    // Returns empty if the name is taken (or the owner is missing from the players table)
    @Override
    public Optional<Team> createTeam(String name, String ownerUuid) throws SQLException {
        long now = System.currentTimeMillis();

        try {
            int teamId = inTransaction(() -> {
                int id;

                try (PreparedStatement ps = connection.prepareStatement(
                        "INSERT INTO teams (name, owner_uuid, created_at) VALUES (?, ?, ?)",
                        Statement.RETURN_GENERATED_KEYS)) {
                    ps.setString(1, name);
                    ps.setString(2, ownerUuid);
                    ps.setLong(3, now);
                    ps.executeUpdate();

                    try (ResultSet keys = ps.getGeneratedKeys()) {
                        keys.next();
                        id = keys.getInt(1);
                    }
                }

                int ownerRoleId = insertRole(id, "Owner", 100, OWNER_PERMISSIONS);
                insertRole(id, "Officer", 50, OFFICER_PERMISSIONS);
                insertRole(id, "Member", 0, MEMBER_PERMISSIONS);

                update("INSERT INTO team_members (player_uuid, team_id, role_id, joined_at) VALUES (?, ?, ?, ?)",
                        ownerUuid, id, ownerRoleId, now);
                update("UPDATE players SET created_team_at = ? WHERE uuid = ?", now, ownerUuid);

                return id;
            });

            return Optional.of(new Team(teamId, name, null, null, null, ownerUuid, now, false, false));
        } catch (SQLIntegrityConstraintViolationException e) {
            return Optional.empty();
        }
    }

    // Persists the editable fields of a team (tag, color, description, open, friendly fire)
    @Override
    public void updateTeam(Team team) throws SQLException {
        update("""
        UPDATE teams
        SET tag = ?, color = ?, description = ?, open = ?, friendly_fire = ?
        WHERE id = ?
        """, team.getTag(), team.getColor(), team.getDescription(),
                team.isOpen(), team.isFriendlyFire(), team.getId());
    }

    @Override
    public void transferOwnership(int teamId, String newOwnerUuid) throws SQLException {
        update("UPDATE teams SET owner_uuid = ? WHERE id = ?", newOwnerUuid, teamId);
    }

    // Members are removed first, so the role foreign key can never block the cascade
    @Override
    public void deleteTeam(int teamId) throws SQLException {
        inTransaction(() -> {
            update("DELETE FROM team_members WHERE team_id = ?", teamId);
            update("DELETE FROM teams WHERE id = ?", teamId);
            return null;
        });
    }

    // ------------------------------------------------------------------
    // Members
    // ------------------------------------------------------------------

    @Override
    public List<TeamMember> getMembers(int teamId) throws SQLException {
        String sql = """
        SELECT m.player_uuid, p.last_name, m.team_id, m.role_id, m.title, m.joined_at
        FROM team_members m
        JOIN players p ON p.uuid = m.player_uuid
        WHERE m.team_id = ?
        ORDER BY m.joined_at
        """;

        List<TeamMember> members = new ArrayList<>();

        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setInt(1, teamId);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    members.add(new TeamMember(
                            rs.getString("player_uuid"),
                            rs.getString("last_name"),
                            rs.getInt("team_id"),
                            rs.getInt("role_id"),
                            rs.getString("title"),
                            rs.getLong("joined_at")
                    ));
                }
            }
        }

        return members;
    }

    @Override
    public int getMemberCount(int teamId) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("SELECT COUNT(*) FROM team_members WHERE team_id = ?")) {
            ps.setInt(1, teamId);

            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    @Override
    public void addMember(int teamId, String playerUuid, int roleId) throws SQLException {
        update("INSERT INTO team_members (player_uuid, team_id, role_id, joined_at) VALUES (?, ?, ?, ?)",
                playerUuid, teamId, roleId, System.currentTimeMillis());
    }

    @Override
    public void removeMember(String playerUuid) throws SQLException {
        update("DELETE FROM team_members WHERE player_uuid = ?", playerUuid);
    }

    @Override
    public void setMemberRole(String playerUuid, int roleId) throws SQLException {
        update("UPDATE team_members SET role_id = ? WHERE player_uuid = ?", roleId, playerUuid);
    }

    @Override
    public void setMemberTitle(String playerUuid, String title) throws SQLException {
        update("UPDATE team_members SET title = ? WHERE player_uuid = ?", title, playerUuid);
    }

    // ------------------------------------------------------------------
    // Roles and permissions
    // ------------------------------------------------------------------

    // The role of a player, with its permissions - use this on join to fill your cache
    @Override
    public Optional<Role> getPlayerRole(String playerUuid) throws SQLException {
        OptionalInt roleId = getPlayerRoleId(playerUuid);
        return roleId.isPresent() ? getPlayerTeamRole(roleId.getAsInt()) : Optional.empty();
    }

    @Override
    public Optional<Role> getPlayerTeamRole(int roleId) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT id, team_id, name, priority FROM team_roles WHERE id = ?")) {
            ps.setInt(1, roleId);

            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRole(rs)) : Optional.empty();
            }
        }
    }

    @Override
    public List<Role> getRoles(int teamId) throws SQLException {
        List<Role> roles = new ArrayList<>();

        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT id, team_id, name, priority FROM team_roles WHERE team_id = ? ORDER BY priority DESC")) {
            ps.setInt(1, teamId);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    roles.add(mapRole(rs));
                }
            }
        }

        return roles;
    }

    @Override
    public Optional<Role> getRoleByName(int teamId, String name) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT id, team_id, name, priority FROM team_roles WHERE team_id = ? AND name = ?")) {
            ps.setInt(1, teamId);
            ps.setString(2, name);

            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRole(rs)) : Optional.empty();
            }
        }
    }

    // The role new members get: the one with the lowest priority
    @Override
    public Optional<Role> getDefaultRole(int teamId) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT id, team_id, name, priority FROM team_roles WHERE team_id = ? ORDER BY priority ASC LIMIT 1")) {
            ps.setInt(1, teamId);

            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRole(rs)) : Optional.empty();
            }
        }
    }

    @Override
    public Role createRole(int teamId, String name, int priority) throws SQLException {
        int roleId = insertRole(teamId, name, priority, Set.of());
        return new Role(roleId, teamId, name, priority);
    }

    // Only persists name and priority, permissions go through addPermission / removePermission
    @Override
    public void updateRole(Role role) throws SQLException {
        update("UPDATE team_roles SET name = ?, priority = ? WHERE id = ?",
                role.getName(), role.getPriority(), role.getId());
    }

    // Members of the deleted role are moved to the fallback role first
    @Override
    public void deleteRole(int roleId, int fallbackRoleId) throws SQLException {
        inTransaction(() -> {
            update("UPDATE team_members SET role_id = ? WHERE role_id = ?", fallbackRoleId, roleId);
            update("DELETE FROM team_roles WHERE id = ?", roleId);
            return null;
        });
    }

    @Override
    public void addPermission(int roleId, String permission) throws SQLException {
        update("INSERT IGNORE INTO role_permissions (role_id, permission) VALUES (?, ?)", roleId, permission);
    }

    @Override
    public void removePermission(int roleId, String permission) throws SQLException {
        update("DELETE FROM role_permissions WHERE role_id = ? AND permission = ?", roleId, permission);
    }

    // ------------------------------------------------------------------
    // Invites
    // ------------------------------------------------------------------

    // Inviting someone again just refreshes the existing invite
    @Override
    public void createInvite(int teamId, String playerUuid, String inviterUuid, long expiresAt) throws SQLException {
        long now = System.currentTimeMillis();
        update("""
        INSERT INTO team_invites (team_id, player_uuid, inviter_uuid, created_at, expires_at)
        VALUES (?, ?, ?, ?, ?)
        ON DUPLICATE KEY UPDATE inviter_uuid = ?, created_at = ?, expires_at = ?
        """, teamId, playerUuid, inviterUuid, now, expiresAt, inviterUuid, now, expiresAt);
    }

    // Only returns invites that have not expired yet
    @Override
    public Optional<Invite> getInvite(int teamId, String playerUuid) throws SQLException {
        String sql = """
        SELECT team_id, player_uuid, inviter_uuid, created_at, expires_at
        FROM team_invites
        WHERE team_id = ? AND player_uuid = ? AND expires_at > ?
        """;

        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setInt(1, teamId);
            ps.setString(2, playerUuid);
            ps.setLong(3, System.currentTimeMillis());

            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapInvite(rs)) : Optional.empty();
            }
        }
    }

    // All pending invites of a player
    @Override
    public List<Invite> getInvites(String playerUuid) throws SQLException {
        String sql = """
        SELECT team_id, player_uuid, inviter_uuid, created_at, expires_at
        FROM team_invites
        WHERE player_uuid = ? AND expires_at > ?
        """;

        List<Invite> invites = new ArrayList<>();

        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, playerUuid);
            ps.setLong(2, System.currentTimeMillis());

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    invites.add(mapInvite(rs));
                }
            }
        }

        return invites;
    }

    @Override
    public void deleteInvite(int teamId, String playerUuid) throws SQLException {
        update("DELETE FROM team_invites WHERE team_id = ? AND player_uuid = ?", teamId, playerUuid);
    }

    // Run this on a repeating async task
    @Override
    public void deleteExpiredInvites() throws SQLException {
        update("DELETE FROM team_invites WHERE expires_at <= ?", System.currentTimeMillis());
    }

    // ------------------------------------------------------------------
    // Bans
    // ------------------------------------------------------------------

    @Override
    public void banPlayer(int teamId, String playerUuid, String bannedBy, String reason) throws SQLException {
        update("""
        INSERT INTO team_bans (team_id, player_uuid, banned_by, reason, created_at)
        VALUES (?, ?, ?, ?, ?)
        ON DUPLICATE KEY UPDATE banned_by = ?, reason = ?, created_at = ?
        """, teamId, playerUuid, bannedBy, reason, System.currentTimeMillis(),
                bannedBy, reason, System.currentTimeMillis());
    }

    @Override
    public void unbanPlayer(int teamId, String playerUuid) throws SQLException {
        update("DELETE FROM team_bans WHERE team_id = ? AND player_uuid = ?", teamId, playerUuid);
    }

    @Override
    public boolean isBanned(int teamId, String playerUuid) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT 1 FROM team_bans WHERE team_id = ? AND player_uuid = ?")) {
            ps.setInt(1, teamId);
            ps.setString(2, playerUuid);

            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    // ------------------------------------------------------------------
    // Audit log
    // ------------------------------------------------------------------

    // teamId, teamName, actor, target and details may all be null
    @Override
    public void log(Integer teamId, String teamName, String actorUuid, String targetUuid,
                    String action, String details) throws SQLException {
        update("""
        INSERT INTO team_audit_log (team_id, team_name, actor_uuid, target_uuid, action, details, created_at)
        VALUES (?, ?, ?, ?, ?, ?, ?)
        """, teamId, teamName, actorUuid, targetUuid, action, details, System.currentTimeMillis());
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    // Runs a simple INSERT / UPDATE / DELETE with parameters
    private int update(String sql, Object... params) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                ps.setObject(i + 1, params[i]);
            }

            return ps.executeUpdate();
        }
    }

    @FunctionalInterface
    private interface SqlAction<T> {
        T run() throws SQLException;
    }

    // Everything inside the action is committed together, or rolled back if anything fails
    private <T> T inTransaction(SqlAction<T> action) throws SQLException {
        connection.setAutoCommit(false);

        try {
            T result = action.run();
            connection.commit();
            return result;
        } catch (SQLException | RuntimeException e) {
            connection.rollback();
            throw e;
        } finally {
            connection.setAutoCommit(true);
        }
    }

    private Optional<Team> queryTeam(String sql, Object param) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setObject(1, param);

            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapTeam(rs)) : Optional.empty();
            }
        }
    }

    private Team mapTeam(ResultSet rs) throws SQLException {
        return new Team(
                rs.getInt("id"),
                rs.getString("name"),
                rs.getString("tag"),
                rs.getString("color"),
                rs.getString("description"),
                rs.getString("owner_uuid"),
                rs.getLong("created_at"),
                rs.getBoolean("open"),
                rs.getBoolean("friendly_fire")
        );
    }

    private Role mapRole(ResultSet rs) throws SQLException {
        int roleId = rs.getInt("id");

        return new Role(
                roleId,
                rs.getInt("team_id"),
                rs.getString("name"),
                rs.getInt("priority"),
                loadPermissions(roleId)
        );
    }

    private Set<String> loadPermissions(int roleId) throws SQLException {
        Set<String> permissions = new HashSet<>();

        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT permission FROM role_permissions WHERE role_id = ?")) {
            ps.setInt(1, roleId);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    permissions.add(rs.getString("permission"));
                }
            }
        }

        return permissions;
    }

    // Inserts a role and its permissions, returns the new role id
    private int insertRole(int teamId, String name, int priority, Set<String> permissions) throws SQLException {
        int roleId;

        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT INTO team_roles (team_id, name, priority) VALUES (?, ?, ?)",
                Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, teamId);
            ps.setString(2, name);
            ps.setInt(3, priority);
            ps.executeUpdate();

            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                roleId = keys.getInt(1);
            }
        }

        for (String permission : permissions) {
            update("INSERT INTO role_permissions (role_id, permission) VALUES (?, ?)", roleId, permission);
        }

        return roleId;
    }

    private OptionalInt getPlayerRoleId(String playerUuid) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT role_id FROM team_members WHERE player_uuid = ?")) {
            ps.setString(1, playerUuid);

            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? OptionalInt.of(rs.getInt("role_id")) : OptionalInt.empty();
            }
        }
    }

    private Invite mapInvite(ResultSet rs) throws SQLException {
        return new Invite(
                rs.getInt("team_id"),
                rs.getString("player_uuid"),
                rs.getString("inviter_uuid"),
                rs.getLong("created_at"),
                rs.getLong("expires_at")
        );
    }

    // getLong() returns 0 for NULL, so check wasNull() to keep the difference
    private Long getNullableLong(ResultSet rs, String column) throws SQLException {
        long value = rs.getLong(column);
        return rs.wasNull() ? null : value;
    }
}