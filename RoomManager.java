import java.util.*;
import java.util.concurrent.*;
import java.io.*;

// handles everything related to rooms: joining, leaving, broadcasting, and saving history
public class RoomManager {

    public static final String[] DEFAULT_ROOMS = {"#general", "#random", "#help"};
    private static final String HISTORY_DIR = "chat_history";
    private static final int MAX_HISTORY = 50;

    // room name -> set of ClientHandlers currently in that room
    private final ConcurrentHashMap<String, Set<ClientHandler>> rooms = new ConcurrentHashMap<>();

    // room/dm key -> list of past messages
    private final ConcurrentHashMap<String, List<String>> messageHistory = new ConcurrentHashMap<>();

    public RoomManager() {
        for (String room : DEFAULT_ROOMS) {
            rooms.put(room, ConcurrentHashMap.newKeySet());
            messageHistory.put(room, new ArrayList<>());
        }
    }

    public void joinRoom(String roomName, ClientHandler handler) {
        rooms.computeIfAbsent(roomName, k -> ConcurrentHashMap.newKeySet()).add(handler);
    }

    public void leaveRoom(String roomName, ClientHandler handler) {
        Set<ClientHandler> members = rooms.get(roomName);
        if (members != null) {
            members.remove(handler);
        }
    }

    public void leaveAllRooms(ClientHandler handler) {
        for (Set<ClientHandler> members : rooms.values()) {
            members.remove(handler);
        }
    }

    public void broadcast(String roomName, String message, ClientHandler sender) {
        Set<ClientHandler> members = rooms.get(roomName);
        if (members == null) return;

        saveMessage(roomName, message);

        for (ClientHandler member : members) {
            member.sendMessage(message);
        }
    }

    public void sendDM(String fromUser, String toUser, String message) {
        String dmKey = getDMKey(fromUser, toUser);
        saveMessage(dmKey, "[DM] " + message);
    }

    public List<String> getHistory(String roomOrKey) {
        return messageHistory.getOrDefault(roomOrKey, new ArrayList<>());
    }

    public List<String> getDMHistory(String user1, String user2) {
        return getHistory(getDMKey(user1, user2));
    }

    private void saveMessage(String key, String message) {
        synchronized (messageHistory) {
            List<String> history = messageHistory.computeIfAbsent(key, k -> new ArrayList<>());
            history.add(message);
            if (history.size() > MAX_HISTORY) {
                history.remove(0);
            }
        }
        writeToFile(key, message);
    }

    private void writeToFile(String key, String message) {
        try {
            File dir = new File(HISTORY_DIR);
            if (!dir.exists()) dir.mkdir();

            // sanitize key into a valid filename, preserving # as _hash_
            String filename = key.replace("#", "_hash_").replaceAll("[^a-zA-Z0-9_]", "_") + ".txt";
            File file = new File(HISTORY_DIR + "/" + filename);

            try (PrintWriter writer = new PrintWriter(new FileWriter(file, true))) {
                writer.println(message);
            }
        } catch (IOException e) {
            System.err.println("Could not save message history: " + e.getMessage());
        }
    }

    // load all history from disk when the server starts
    public void loadHistory() {
        File dir = new File(HISTORY_DIR);
        if (!dir.exists()) return;

        File[] files = dir.listFiles((d, name) -> name.endsWith(".txt"));
        if (files == null) return;

        for (File file : files) {
            // convert filename back to the original key
            String key = file.getName().replace(".txt", "").replace("_hash_", "#");

            List<String> lines = new ArrayList<>();
            try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    lines.add(line);
                }
            } catch (IOException e) {
                System.err.println("Could not load history for " + key + ": " + e.getMessage());
                continue;
            }

            if (!lines.isEmpty()) {
                // only keep the last MAX_HISTORY messages
                if (lines.size() > MAX_HISTORY) {
                    lines = lines.subList(lines.size() - MAX_HISTORY, lines.size());
                }
                messageHistory.put(key, new ArrayList<>(lines));
                System.out.println("Loaded " + lines.size() + " messages for: " + key);
            }
        }
    }

    public String getDMKey(String user1, String user2) {
        if (user1.compareTo(user2) < 0) {
            return "dm_" + user1 + "_" + user2;
        }
        return "dm_" + user2 + "_" + user1;
    }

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
