import java.io.*;
import java.net.*;

// client side - connects to the server and lets the user type messages
public class ChatClient {

    public static void main(String[] args) {
        String host = args.length > 0 ? args[0] : "localhost";

        System.out.println("Connecting to server at " + host + ":" + MessageProtocol.PORT + "...");

        try (Socket socket = new Socket(host, MessageProtocol.PORT)) {
            System.out.println("Connected!");

            PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
            BufferedReader in  = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            BufferedReader userInput = new BufferedReader(new InputStreamReader(System.in));

            // spin up a background thread just for reading messages from the server
            // this way the user can type and receive messages at the same time
            Thread readerThread = new Thread(() -> {
                try {
                    String serverMessage;
                    while ((serverMessage = in.readLine()) != null) {
                        System.out.println(serverMessage);
                    }
                } catch (IOException e) {
                    System.out.println("Lost connection to server.");
                }
            });

            readerThread.setDaemon(true); // dies automatically when main thread exits
            readerThread.start();

            // main thread handles user typing
            String line;
            while ((line = userInput.readLine()) != null) {
                out.println(line);

                // if user typed /quit, wait a moment then exit
                if (line.trim().equalsIgnoreCase("/quit")) {
                    Thread.sleep(500); // give server a chance to send goodbye message
                    break;
                }
            }

        } catch (ConnectException e) {
            System.err.println("Could not connect to server. Is it running?");
        } catch (IOException e) {
            System.err.println("Connection error: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        System.out.println("Disconnected.");
    }
}
