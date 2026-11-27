package nl.flowerdev.neoteams.teams;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

public class Role {
    private final int id;
    private final int teamId;
    private String name;
    private int priority;
    private final Set<String> permissions;

    public Role(int id, int teamId, String name, int priority, Set<String> permissions) {
        this.id = id;
        this.teamId = teamId;
        this.name = name;
        this.priority = priority;
        this.permissions = new HashSet<>(permissions);
    }

    public Role(int id, int teamId, String name, int priority) {
        this(id, teamId, name, priority, Set.of());
    }

    public int getId() {
        return id;
    }

    public int getTeamId() {
        return teamId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public int getPriority() {
        return priority;
    }

    public void setPriority(int priority) {
        this.priority = priority;
    }

    public Set<String> getPermissions() {
        return Collections.unmodifiableSet(permissions);
    }

    public boolean hasPermission(String permission) {
        return permissions.contains(permission);
    }

    public void addPermission(String permission) {
        permissions.add(permission);
    }

    public void removePermission(String permission) {
        permissions.remove(permission);
    }

    /** True if this role outranks the other (e.g. to check whether someone may kick someone else). */
    public boolean outranks(Role other) {
        return this.priority > other.priority;
    }
}