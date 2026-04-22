import java.util.*;
import java.util.concurrent.*;
import java.io.*;

// handles everything related to rooms: joining, leaving, broadcasting, and saving history
public class RoomManager {

    // the three global rooms everyone can join
    public static final String[] DEFAULT_ROOMS = {"#general", "#random", "#help"};
    private static final String HISTORY_DIR = "chat_history";
    private static final int MAX_HISTORY = 50; // how many messages to store per room/dm

    // room name -> set of ClientHandlers currently in that room
    private final ConcurrentHashMap<String, Set<ClientHandler>> rooms = new ConcurrentHashMap<>();

    // room/dm key -> list of past messages (for persistence)
    private final ConcurrentHashMap<String, List<String>> messageHistory = new ConcurrentHashMap<>();

    public RoomManager() {
        // set up the default rooms on startup
        for (String room : DEFAULT_ROOMS) {
            rooms.put(room, ConcurrentHashMap.newKeySet());
            messageHistory.put(room, new ArrayList<>());
        }
    }

    // add a user to a room
    public void joinRoom(String roomName, ClientHandler handler) {
        rooms.computeIfAbsent(roomName, k -> ConcurrentHashMap.newKeySet()).add(handler);
    }

    // remove a user from a specific room
    public void leaveRoom(String roomName, ClientHandler handler) {
        Set<ClientHandler> members = rooms.get(roomName);
        if (members != null) {
            members.remove(handler);
        }
    }

    // remove a user from ALL rooms (used on disconnect)
    public void leaveAllRooms(ClientHandler handler) {
        for (Set<ClientHandler> members : rooms.values()) {
            members.remove(handler);
        }
    }

    // send a message to everyone in a room
    public void broadcast(String roomName, String message, ClientHandler sender) {
        Set<ClientHandler> members = rooms.get(roomName);
        if (members == null) return;

        // save to history first
        saveMessage(roomName, message);

        for (ClientHandler member : members) {
            member.sendMessage(message);
        }
    }

    // send a private message between two users, only they can see it
    public void sendDM(String fromUser, String toUser, String message) {
        // create a consistent key for the DM conversation regardless of who sends first
        String dmKey = getDMKey(fromUser, toUser);
        saveMessage(dmKey, "[DM] " + message);
    }

    // get the history for a room or DM when a user joins/reconnects
    public List<String> getHistory(String roomOrKey) {
        return messageHistory.getOrDefault(roomOrKey, new ArrayList<>());
    }

    // get DM history between two specific users
    public List<String> getDMHistory(String user1, String user2) {
        return getHistory(getDMKey(user1, user2));
    }

    // save a message to in-memory history and also write it to disk
    private void saveMessage(String key, String message) {
        synchronized (messageHistory) {
            List<String> history = messageHistory.computeIfAbsent(key, k -> new ArrayList<>());
            history.add(message);
            // trim if we have too many messages stored
            if (history.size() > MAX_HISTORY) {
                history.remove(0);
            }
        }
        // persist to file so it survives server restart
        writeToFile(key, message);
    }

    // write a single message to the appropriate history file
    private void writeToFile(String key, String message) {
        try {
            File dir = new File(HISTORY_DIR);
            if (!dir.exists()) dir.mkdir();

            // sanitize the key to make it a valid filename
            String filename = key.replaceAll("[^a-zA-Z0-9_#]", "_") + ".txt";
            File file = new File(HISTORY_DIR + "/" + filename);

            // append mode so we dont overwrite old messages
            try (PrintWriter writer = new PrintWriter(new FileWriter(file, true))) {
                writer.println(message);
            }
        } catch (IOException e) {
            System.err.println("Could not save message history: " + e.getMessage());
        }
    }

    // load all history from disk when the server starts back up
    public void loadHistory() {
        File dir = new File(HISTORY_DIR);
        if (!dir.exists()) return;

        File[] files = dir.listFiles((d, name) -> name.endsWith(".txt"));
        if (files == null) return;

        for (File file : files) {
            // convert filename back to room/dm key
            String key = file.getName().replace(".txt", "");
            // handle the # character for room names
            if (key.startsWith("_")) {
                key = "#" + key.substring(1);
            }

            List<String> lines = new ArrayList<>();
            try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    lines.add(line);
                }
            } catch (IOException e) {
                System.err.println("Could not load history for " + key + ": " + e.getMessage());
            }

            if (!lines.isEmpty()) {
                messageHistory.put(key, lines);
                System.out.println("Loaded " + lines.size() + " messages for: " + key);
            }
        }
    }

    // helper to get a consistent DM key for two users (alphabetical so A->B and B->A use same file)
    public String getDMKey(String user1, String user2) {
        if (user1.compareTo(user2) < 0) {
            return "dm_" + user1 + "_" + user2;
        }
        return "dm_" + user2 + "_" + user1;
    }

    // get the rooms a handler is currently in
    public List<String> getRoomsForHandler(ClientHandler handler) {
        List<String> result = new ArrayList<>();
        for (Map.Entry<String, Set<ClientHandler>> entry : rooms.entrySet()) {
            if (entry.getValue().contains(handler)) {
                result.add(entry.getKey());
            }
        }
        return result;
    }
}
