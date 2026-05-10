// all the command strings and helper methods for parsing messages
public class MessageProtocol {

    public static final int PORT = 9001;

    // commands the client can send
    public static final String CMD_JOIN    = "/join";
    public static final String CMD_MSG     = "/msg";
    public static final String CMD_QUIT    = "/quit";
    public static final String CMD_USERS   = "/users";
    public static final String CMD_ROOMS   = "/rooms";
    public static final String CMD_HISTORY = "/history";

    // server message prefixes
    public static final String PREFIX_SERVER = "[SERVER] ";
    public static final String PREFIX_DM     = "[DM] ";
    public static final String PREFIX_PING   = "[PING] ";

    public static boolean hasPing(String message) {
        return message.contains("@");
    }

    public static String extractPingedUser(String message) {
        int atIndex = message.indexOf("@");
        if (atIndex == -1) return null;

        String rest = message.substring(atIndex + 1);
        int spaceIndex = rest.indexOf(" ");
        if (spaceIndex == -1) return rest;
        return rest.substring(0, spaceIndex);
    }

    public static String formatRoomMessage(String room, String username, String message) {
        return "[" + room + "] " + username + ": " + message;
    }

    public static String formatDM(String fromUser, String message) {
        return PREFIX_DM + "from " + fromUser + ": " + message;
    }

    public static String formatPing(String fromUser, String room, String message) {
        return PREFIX_PING + fromUser + " mentioned you in " + room + ": " + message;
    }

    public static boolean isValidUsername(String username) {
        if (username == null || username.isEmpty()) return false;
        if (username.length() > 20) return false;
        if (username.contains(" ") || username.contains("@")) return false;
        return true;
    }
}
