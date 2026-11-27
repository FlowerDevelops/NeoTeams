package nl.flowerdev.neoteams.teams;

public class Team {
    private final int id;
    private final String name;
    private final String ownerUUID;
    private final long createdAt;

    private String tag;
    private String color;
    private String description;
    private boolean open;
    private boolean friendlyFire;

    public Team(int id, String name, String tag, String color, String description,
                String ownerUUID, long createdAt, boolean open, boolean friendlyFire) {
        this.id = id;
        this.name = name;
        this.tag = tag;
        this.color = color;
        this.description = description;
        this.ownerUUID = ownerUUID;
        this.createdAt = createdAt;
        this.open = open;
        this.friendlyFire = friendlyFire;
    }

    public int getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getTag() {
        return tag;
    }

    public void setTag(String tag) {
        this.tag = tag;
    }

    public String getColor() {
        return color;
    }

    public void setColor(String color) {
        this.color = color;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getOwnerUUID() {
        return ownerUUID;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public boolean isOpen() {
        return open;
    }

    public void setOpen(boolean open) {
        this.open = open;
    }

    public boolean isFriendlyFire() {
        return friendlyFire;
    }

    public void setFriendlyFire(boolean friendlyFire) {
        this.friendlyFire = friendlyFire;
    }
}