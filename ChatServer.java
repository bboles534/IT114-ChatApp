import java.io.*;
import java.net.*;

// Main server class - starts everything up and listens for clients
public class ChatServer {

    public static final int PORT = 9001;

    // these are shared across all client threads so they need to be static
    private static UserRegistry userRegistry = new UserRegistry();
    private static RoomManager roomManager = new RoomManager();

    public static void main(String[] args) {
        System.out.println("Chat server starting on port " + PORT + "...");

        // load any saved chat history from previous sessions
        roomManager.loadHistory();

        try (ServerSocket serverSocket = new ServerSocket(PORT)) {
            System.out.println("Server is running. Waiting for clients...");

            // keep accepting new clients forever until server is shut down
            while (true) {
                Socket clientSocket = serverSocket.accept();
                System.out.println("New connection from: " + clientSocket.getInetAddress());

                // spin up a new thread for each client so they dont block each other
                ClientHandler handler = new ClientHandler(clientSocket, userRegistry, roomManager);
                new Thread(handler).start();
            }

        } catch (IOException e) {
            System.err.println("Server crashed: " + e.getMessage());
        }
    }
}
