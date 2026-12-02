package com.jiphyeonjeon.choseongschool.server;

import com.jiphyeonjeon.choseongschool.common.RoomConstants.Message;
import com.jiphyeonjeon.choseongschool.common.network.NetworkConstants;
import com.jiphyeonjeon.choseongschool.common.network.LineMessages;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** TCP 연결을 수락하고 클라이언트별 읽기 스레드와 소켓 종료를 관리한다. */
public final class GameSocketServer implements AutoCloseable {
    private final ServerSocket listener;
    private final List<Socket> sockets = new CopyOnWriteArrayList<>();
    private volatile boolean running = true;
    private final GameRoom room;

    public GameSocketServer(int port) throws IOException {
        this(InetAddress.getLoopbackAddress(), port, null);
    }

    public GameSocketServer(InetAddress bindAddress, int port, GameEvents gameEvents) throws IOException {
        room = new GameRoom(gameEvents, () -> running);
        listener = new ServerSocket();
        listener.bind(new InetSocketAddress(bindAddress, port));
        Thread accept = new Thread(this::acceptLoop, "game-socket-accept");
        accept.setDaemon(true);
        accept.start();
    }

    public int getPort() { return listener.getLocalPort(); }

    public boolean isClosed() { return listener.isClosed(); }

    private void acceptLoop() {
        while (running) {
            try {
                Socket socket = listener.accept();
                sockets.add(socket);
                Thread client = new Thread(() -> handle(socket), "game-client-session");
                client.setDaemon(true);
                client.start();
            } catch (IOException e) {
                if (running) System.err.println(e.getMessage());
            }
        }
    }

    /** 클라이언트 한 명을 맡는 Thread. 연결이 끊기면 정상 퇴장과 같게 처리한다. */
    private void handle(Socket socket) {
        GameRoom.Session session = null;
        boolean joined = false;
        try {
            BufferedReader input = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            PrintWriter output = new PrintWriter(
                    new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
            session = new GameRoom.Session(output::println);
            joined = room.join(session, LineMessages.read(input));
            String line;
            while (joined && (line = LineMessages.read(input)) != null) {
                if (line.equals(Message.QUIT)) break;
                room.processCommand(session, line);
            }
        } catch (IOException e) {
            // 연결 끊김과 너무 긴 줄은 아래 finally에서 퇴장으로 처리
        } finally {
            if (joined) room.leave(session);
            try { socket.close(); } catch (IOException ignored) { }
            sockets.remove(socket);
        }
    }

    @Override
    public void close() throws IOException {
        running = false;
        listener.close();
        for (Socket socket : sockets) socket.close();
    }

    public static void main(String[] args) throws Exception {
        int port = args.length == 0 ? NetworkConstants.DEFAULT_PORT : Integer.parseInt(args[0]);
        InetAddress bindAddress = InetAddress.getByName(args.length > 1 ? args[1] : "127.0.0.1");
        try (GameSocketServer server = new GameSocketServer(bindAddress, port, null)) {
            System.out.println("대기실 서버: " + bindAddress.getHostAddress() + ":" + server.getPort() + " (Enter로 종료)");
            new BufferedReader(new InputStreamReader(System.in)).readLine();
        }
    }
}
