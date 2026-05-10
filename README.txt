IT 114 - Multi-Client Chat Room Application
Milestone 3 Final Submission

----

What this project is:

This is a chat room app built in Java where multiple people can connect to
a server and talk to each other in real time. You can join different rooms,
send private messages to specific people, and ping someone with @theirname.
The server also saves chat history so if it restarts the messages are still there.

----

How to compile:

You need Java installed. Open a terminal in the project folder and run:

    javac *.java

That compiles everything at once.

----

How to run it:

First start the server in one terminal:

    java ChatServer

Then open a new terminal for each person connecting:

    java ChatClient

It will ask you to pick a username. Once you do youre automatically put in #general.

If you want to connect to a different machine instead of localhost:

    java ChatClient <ip-address>

----

Commands you can use:

/join #roomname             switch to a different room
/msg <username> <message>   send a private message to someone
/users                      see whos currently online
/rooms                      see the available rooms
/history                    see recent messages in your current room
/help                       show the command list
/quit                       disconnect

You can also type @username anywhere in a message and that person gets a ping notification.

----

The rooms:

There are 3 default rooms:
  #general  (everyone starts here)
  #random
  #help

You can also /join a room name that doesnt exist yet and it just creates it.

----

Files in this project:

ChatServer.java      starts the server and accepts incoming connections
ClientHandler.java   manages one connected client on its own thread
RoomManager.java     handles rooms, broadcasting, and saving history
UserRegistry.java    keeps track of who is online
ChatClient.java      the client side, connects to the server
MessageProtocol.java shared constants and message formatting
README.txt           this file

The server creates a chat_history folder automatically to save messages to disk.

----

Quick example to test it:

Terminal 1:   java ChatServer

Terminal 2:   java ChatClient
              type: alice
              type: hello!
              type: /join #random
              type: /msg bob hey

Terminal 3:   java ChatClient
              type: bob
              type: /users
              type: /msg alice hey back

