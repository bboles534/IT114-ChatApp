import java.util.concurrent.*;

// keeps track of all connected users and their handlers
// needs to be thread safe since multiple threads access this at the same time
public class UserRegistry {

    // username -> their ClientHandler, using concurrent map to avoid race conditions
    private final ConcurrentHashMap<String, ClientHandler> users = new ConcurrentHashMap<>();

    // try to register a username, returns false if name is already taken
    public boolean register(String username, ClientHandler handler) {
        if (users.containsKey(username)) {
            return false; // name is taken
        }
        // putIfAbsent is atomic so two people cant grab the same name at the exact same time
        return users.putIfAbsent(username, handler) == null;
    }

    // remove user when they disconnect
    public void deregister(String username) {
        users.remove(username);
    }

    // look up a user's handler so we can send them a message
    public ClientHandler getHandler(String username) {
        return users.get(username);
    }

    // check if a username is currently online
    public boolean isOnline(String username) {
        return users.containsKey(username);
    }

    // get list of all online users (for listing who's here)
    public String[] getOnlineUsers() {
        return users.keySet().toArray(new String[0]);
    }
}
