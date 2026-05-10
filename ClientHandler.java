import java.io.*;
import java.net.*;
import java.util.List;

// one of these runs per connected client on its own thread
// reads what the client sends and figures out what to do with it
public class ClientHandler implements Runnable {

    private final Socket socket;
    private final UserRegistry userRegistry;
    private final RoomManager roomManager;

    private PrintWriter out;
    private BufferedReader in;

    private String username;
    private String currentRoom;

    // flag to make sure cleanup only runs once even if called from multiple places
    private volatile boolean cleanedUp = false;

    public ClientHandler(Socket socket, UserRegistry userRegistry, RoomManager roomManager) {
        this.socket = socket;
        this.userRegistry = userRegistry;
        this.roomManager = roomManager;
    }

    @Override
    public void run() {
        try {
            in  = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            out = new PrintWriter(socket.getOutputStream(), true);

            out.println(MessageProtocol.PREFIX_SERVER + "Welcome! Please enter a username:");

            // keep asking until they pick a valid unique name
            while (true) {
                String name = in.readLine();
                if (name == null) return; // client disconnected before entering a name

                name = name.trim();
                if (!MessageProtocol.isValidUsername(name)) {
                    out.println(MessageProtocol.PREFIX_SERVER + "Invalid username. No spaces or @ allowed, max 20 chars. Try again:");
                    continue;
                }

                if (!userRegistry.register(name, this)) {
                    out.println(MessageProtocol.PREFIX_SERVER + "That username is taken. Try another:");
                    continue;
                }

                username = name;
                break;
            }

            // put them in #general by default
            out.println(MessageProtocol.PREFIX_SERVER + "Welcome, " + username + "! You're in #general. Type /help for commands.");
            currentRoom = "#general";
            roomManager.joinRoom(currentRoom, this);

            sendRoomHistory(currentRoom);

            roomManager.broadcast(currentRoom,
                MessageProtocol.PREFIX_SERVER + username + " has joined " + currentRoom, this);

            // main read loop
            String line;
            while ((line = in.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;
                handleInput(line);
            }

        } catch (IOException e) {
            if (username != null) {
                System.out.println("Client disconnected unexpectedly: " + username);
            }
        } finally {
            cleanup();
        }
    }

    private void handleInput(String input) {
        if (input.startsWith("/")) {
            handleCommand(input);
        } else {
            handleChatMessage(input);
        }
    }

    private void handleCommand(String input) {
        String[] parts = input.split(" ", 3);
        String command = parts[0].toLowerCase();

        switch (command) {
            case MessageProtocol.CMD_JOIN:
                handleJoin(parts);
                break;
            case MessageProtocol.CMD_MSG:
                handlePrivateMessage(parts);
                break;
            case MessageProtocol.CMD_QUIT:
                sendMessage(MessageProtocol.PREFIX_SERVER + "Goodbye, " + username + "!");
                cleanup();
                break;
            case MessageProtocol.CMD_USERS:
                String[] online = userRegistry.getOnlineUsers();
                out.println(MessageProtocol.PREFIX_SERVER + "Online users: " + String.join(", ", online));
                break;
            case MessageProtocol.CMD_ROOMS:
                out.println(MessageProtocol.PREFIX_SERVER + "Available rooms: " + String.join(", ", RoomManager.DEFAULT_ROOMS));
                break;
            case MessageProtocol.CMD_HISTORY:
                sendRoomHistory(currentRoom);
                break;
            case "/help":
                out.println(MessageProtocol.PREFIX_SERVER + "Commands: /join #room | /msg <user> <message> | /users | /rooms | /history | /quit");
                break;
            default:
                out.println(MessageProtocol.PREFIX_SERVER + "Unknown command. Type /help for available commands.");
        }
    }

    private void handleJoin(String[] parts) {
        if (parts.length < 2 || parts[1].trim().isEmpty()) {
            out.println(MessageProtocol.PREFIX_SERVER + "Usage: /join #roomname");
            return;
        }

        String newRoom = parts[1].trim();
        if (!newRoom.startsWith("#")) newRoom = "#" + newRoom;

        if (newRoom.equals(currentRoom)) {
            out.println(MessageProtocol.PREFIX_SERVER + "You're already in " + currentRoom);
            return;
        }

        roomManager.broadcast(currentRoom,
            MessageProtocol.PREFIX_SERVER + username + " left " + currentRoom, this);
        roomManager.leaveRoom(currentRoom, this);

        currentRoom = newRoom;
        roomManager.joinRoom(currentRoom, this);
        out.println(MessageProtocol.PREFIX_SERVER + "Joined " + currentRoom);

        sendRoomHistory(currentRoom);

        roomManager.broadcast(currentRoom,
            MessageProtocol.PREFIX_SERVER + username + " joined " + currentRoom, this);
    }

    private void handlePrivateMessage(String[] parts) {
        if (parts.length < 3 || parts[2].trim().isEmpty()) {
            out.println(MessageProtocol.PREFIX_SERVER + "Usage: /msg <username> <message>");
            return;
        }

        String targetUser = parts[1].trim();
        String message = parts[2].trim();

        if (targetUser.equals(username)) {
            out.println(MessageProtocol.PREFIX_SERVER + "You can't DM yourself.");
            return;
        }

        ClientHandler target = userRegistry.getHandler(targetUser);
        if (target == null) {
            out.println(MessageProtocol.PREFIX_SERVER + "User '" + targetUser + "' is not online.");
            return;
        }

        String formatted = MessageProtocol.formatDM(username, message);
        target.sendMessage(formatted);
        roomManager.sendDM(username, targetUser, username + ": " + message);
        out.println(MessageProtocol.PREFIX_SERVER + "DM sent to " + targetUser + ": " + message);
    }

    private void handleChatMessage(String message) {
        String formatted = MessageProtocol.formatRoomMessage(currentRoom, username, message);

        if (MessageProtocol.hasPing(message)) {
            String pingedUser = MessageProtocol.extractPingedUser(message);

            if (pingedUser != null && !pingedUser.equals(username)) {
                if (userRegistry.isOnline(pingedUser)) {
                    ClientHandler pingedHandler = userRegistry.getHandler(pingedUser);
                    if (pingedHandler != null) {
                        pingedHandler.sendMessage(MessageProtocol.formatPing(username, currentRoom, message));
                        roomManager.sendDM(username, pingedUser, "[ping in " + currentRoom + "] " + username + ": " + message);
                    }
                } else {
                    out.println(MessageProtocol.PREFIX_SERVER + "Note: @" + pingedUser + " is not online.");
                }
            }
        }

        roomManager.broadcast(currentRoom, formatted, null);
    }

    private void sendRoomHistory(String room) {
        List<String> history = roomManager.getHistory(room);
        if (history.isEmpty()) return;

        out.println(MessageProtocol.PREFIX_SERVER + "--- Last " + history.size() + " messages in " + room + " ---");
        for (String msg : history) {
            out.println(msg);
        }
        out.println(MessageProtocol.PREFIX_SERVER + "--- End of history ---");
    }

    public synchronized void sendMessage(String message) {
        if (out != null && !socket.isClosed()) {
            out.println(message);
        }
    }

    // safe to call multiple times - only actually runs once
    private void cleanup() {
        if (cleanedUp) return;
        cleanedUp = true;

        if (username != null) {
            userRegistry.deregister(username);

            if (currentRoom != null) {
                roomManager.leaveRoom(currentRoom, this);
                roomManager.broadcast(currentRoom,
                    MessageProtocol.PREFIX_SERVER + username + " has disconnected.", null);
            }

            roomManager.leaveAllRooms(this);
            System.out.println(username + " disconnected.");
            username = null;
        }

        try {
            if (socket != null && !socket.isClosed()) socket.close();
        } catch (IOException e) {
            System.err.println("Error closing socket: " + e.getMessage());
        }
    }

    public String getUsername() {
        return username;
    }
}
