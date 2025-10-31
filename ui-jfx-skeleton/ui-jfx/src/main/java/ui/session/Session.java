package ui.session;

public class Session {
    private static final Session INSTANCE = new Session();

    private String username = "anonymous";

    private Session() {}

    public static Session getInstance() {
        return INSTANCE;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        if (username == null || username.isBlank()) {
            this.username = "anonymous";
        } else {
            this.username = username.trim();
        }
    }

    public void clear() {
        this.username = "anonymous";
    }
}
