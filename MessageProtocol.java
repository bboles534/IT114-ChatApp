// all the command strings and helper methods for parsing messages
// having this in one place makes it easier to change commands later
public class MessageProtocol {

    public static final int PORT = 9001;

    // commands the client can send
    public static final String CMD_JOIN    = "/join";    // /join #roomname
    public static final String CMD_MSG     = "/msg";     // /msg username message
    public static final String CMD_QUIT    = "/quit";    // disconnect
    public static final String CMD_USERS   = "/users";   // list online users
    public static final String CMD_HISTORY = "/history"; // get chat history for current room

    // server prefixes so client can tell what kind of message it is
    public static final String PREFIX_SERVER = "[SERVER] ";
    public static final String PREFIX_DM     = "[DM] ";
    public static final String PREFIX_PING   = "[PING] ";

    // check if a message contains a ping (@username)
    public static boolean hasPing(String message) {
        return message.contains("@");
    }

    // pull out the pinged username from a message like "hey @john you there?"
    // returns null if no valid ping found
    public static String extractPingedUser(String message) {
        int atIndex = message.indexOf("@");
        if (atIndex == -1) return null;

        // grab everything after the @ until we hit a space or end of string
        String rest = message.substring(atIndex + 1);
        int spaceIndex = rest.indexOf(" ");
        if (spaceIndex == -1) {
            return rest; // @ is at the end, whole remaining string is the username
        }
        return rest.substring(0, spaceIndex);
    }

    // builds a formatted chat message like "[#general] alice: hello!"
    public static String formatRoomMessage(String room, String username, String message) {
        return "[" + room + "] " + username + ": " + message;
    }

    // builds a formatted DM message
    public static String formatDM(String fromUser, String message) {
        return PREFIX_DM + "from " + fromUser + ": " + message;
    }

    // builds a ping notification
    public static String formatPing(String fromUser, String room, String message) {
        return PREFIX_PING + fromUser + " mentioned you in " + room + ": " + message;
    }

    // check if a string is a valid username (no spaces, no @, reasonable length)
    public static boolean isValidUsername(String username) {
        if (username == null || username.isEmpty()) return false;
        if (username.length() > 20) return false;
        if (username.contains(" ") || username.contains("@")) return false;
        return true;
    }
}
