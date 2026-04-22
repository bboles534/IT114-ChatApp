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
    private String currentRoom; // the room the user is currently active in

    public ClientHandler(Socket socket, UserRegistry userRegistry, RoomManager roomManager) {
        this.socket = socket;
        this.userRegistry = userRegistry;
        this.roomManager = roomManager;
    }

    @Override
    public void run() {
        try {
            // set up the reader and writer for this socket
            in  = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            out = new PrintWriter(socket.getOutputStream(), true); // autoFlush = true

            // first thing: ask them to pick a username
            out.println(MessageProtocol.PREFIX_SERVER + "Welcome! Please enter a username:");

            // keep asking until they pick a valid unique one
            while (true) {
                String name = in.readLine();
                if (name == null) return; // client disconnected before entering name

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

            // username is set, welcome them and put them in #general by default
            out.println(MessageProtocol.PREFIX_SERVER + "Welcome, " + username + "! You're in #general. Type /help for commands.");
            currentRoom = "#general";
            roomManager.joinRoom(currentRoom, this);

            // send them the recent history for #general so they can see what they missed
            sendRoomHistory(currentRoom);

            // announce to the room that someone joined
            roomManager.broadcast(currentRoom,
                MessageProtocol.PREFIX_SERVER + username + " has joined " + currentRoom, this);

            // main loop: read messages from this client until they quit or disconnect
            String line;
            while ((line = in.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;

                handleInput(line);
            }

        } catch (IOException e) {
            // this usually means the client closed their window unexpectedly
            System.out.println("Client disconnected unexpectedly: " + username);
        } finally {
            cleanup();
        }
    }

    // figure out if its a command or a regular message and handle it
    private void handleInput(String input) {
        if (input.startsWith("/")) {
            handleCommand(input);
        } else {
            handleChatMessage(input);
        }
    }

    private void handleCommand(String input) {
        String[] parts = input.split(" ", 3); // max 3 parts: command, arg1, rest
        String command = parts[0].toLowerCase();

        switch (command) {
            case MessageProtocol.CMD_JOIN:
                handleJoin(parts);
                break;

            case MessageProtocol.CMD_MSG:
                handlePrivateMessage(parts);
                break;

            case MessageProtocol.CMD_QUIT:
                cleanup();
                break;

            case MessageProtocol.CMD_USERS:
                // list everyone online
                String[] online = userRegistry.getOnlineUsers();
                out.println(MessageProtocol.PREFIX_SERVER + "Online users: " + String.join(", ", online));
                break;

            case MessageProtocol.CMD_HISTORY:
                sendRoomHistory(currentRoom);
                break;

            case "/help":
                out.println(MessageProtocol.PREFIX_SERVER + "Commands: /join #room | /msg <user> <message> | /users | /history | /quit");
                break;

            default:
                out.println(MessageProtocol.PREFIX_SERVER + "Unknown command. Type /help for available commands.");
        }
    }

    private void handleJoin(String[] parts) {
        if (parts.length < 2) {
            out.println(MessageProtocol.PREFIX_SERVER + "Usage: /join #roomname");
            return;
        }

        String newRoom = parts[1];
        if (!newRoom.startsWith("#")) newRoom = "#" + newRoom;

        // leave the old room
        roomManager.leaveRoom(currentRoom, this);
        roomManager.broadcast(currentRoom,
            MessageProtocol.PREFIX_SERVER + username + " left " + currentRoom, this);

        // join the new one
        currentRoom = newRoom;
        roomManager.joinRoom(currentRoom, this);
        out.println(MessageProtocol.PREFIX_SERVER + "Joined " + currentRoom);

        // show them what they missed in this room
        sendRoomHistory(currentRoom);

        roomManager.broadcast(currentRoom,
            MessageProtocol.PREFIX_SERVER + username + " joined " + currentRoom, this);
    }

    private void handlePrivateMessage(String[] parts) {
        if (parts.length < 3) {
            out.println(MessageProtocol.PREFIX_SERVER + "Usage: /msg <username> <message>");
            return;
        }

        String targetUser = parts[1];
        String message = parts[2];

        if (targetUser.equals(username)) {
            out.println(MessageProtocol.PREFIX_SERVER + "You can't DM yourself.");
            return;
        }

        ClientHandler target = userRegistry.getHandler(targetUser);
        if (target == null) {
            out.println(MessageProtocol.PREFIX_SERVER + "User '" + targetUser + "' is not online.");
            return;
        }

        // save to history and send to both parties
        roomManager.sendDM(username, targetUser, username + ": " + message);
        String formatted = MessageProtocol.formatDM(username, message);
        target.sendMessage(formatted);
        out.println(MessageProtocol.PREFIX_SERVER + "DM sent to " + targetUser + ": " + message);
    }

    // handle a regular chat message (not a command)
    private void handleChatMessage(String message) {
        String formatted = MessageProtocol.formatRoomMessage(currentRoom, username, message);

        // check if someone was pinged with @username
        if (MessageProtocol.hasPing(message)) {
            String pingedUser = MessageProtocol.extractPingedUser(message);

            if (pingedUser != null && userRegistry.isOnline(pingedUser)) {
                ClientHandler pingedHandler = userRegistry.getHandler(pingedUser);
                if (pingedHandler != null && !pingedUser.equals(username)) {
                    // send them a separate ping notification (acts like a DM too)
                    String pingMsg = MessageProtocol.formatPing(username, currentRoom, message);
                    pingedHandler.sendMessage(pingMsg);

                    // also save the ping as a DM so they can see it in DM history
                    roomManager.sendDM(username, pingedUser, "[ping in " + currentRoom + "] " + username + ": " + message);
                }
            } else if (pingedUser != null) {
                out.println(MessageProtocol.PREFIX_SERVER + "Note: @" + pingedUser + " is not online.");
            }
        }

        // broadcast to the whole room regardless of whether there was a ping
        roomManager.broadcast(currentRoom, formatted, null);
    }

    // replay room history to this client
    private void sendRoomHistory(String room) {
        List<String> history = roomManager.getHistory(room);
        if (history.isEmpty()) return;

        out.println(MessageProtocol.PREFIX_SERVER + "--- Last " + history.size() + " messages in " + room + " ---");
        for (String msg : history) {
            out.println(msg);
        }
        out.println(MessageProtocol.PREFIX_SERVER + "--- End of history ---");
    }

    // called by other threads to send a message to this client
    public synchronized void sendMessage(String message) {
        if (out != null) {
            out.println(message);
        }
    }

    // clean up when client disconnects (either by /quit or unexpected close)
    private void cleanup() {
        if (username != null) {
            userRegistry.deregister(username);
            roomManager.leaveAllRooms(this);

            // let the room know they left
            if (currentRoom != null) {
                roomManager.broadcast(currentRoom,
                    MessageProtocol.PREFIX_SERVER + username + " has disconnected.", null);
            }

            System.out.println(username + " disconnected.");
            username = null; // mark as cleaned up so we dont do this twice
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
