package software.ulpgc.chess;

import org.java_websocket.client.WebSocketClient;
import org.java_websocket.drafts.Draft_6455;
import org.java_websocket.handshake.ServerHandshake;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import software.ulpgc.chess.backend.adapter.in.web.RoomPresenceSocket;
import software.ulpgc.chess.backend.adapter.out.persistence.SqliteRoomStore;
import software.ulpgc.chess.backend.application.service.RoomService;
import software.ulpgc.chess.core.rules.ChessRules;

import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.file.Path;
import java.time.Clock;
import java.util.Map;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class RoomPresenceSocketTest {
    private static final String ORIGIN = "http://localhost:5180";

    @Test @Timeout(20)
    void reportsDisconnectAndReconnectAndCountsMultipleTabs(@TempDir Path directory) throws Exception {
        var rooms = new RoomService(new SqliteRoomStore(directory.resolve("chess.db")), ChessRules.instance(), Clock.systemUTC());
        var white = rooms.create("Blancas");
        String code = white.view().room().code();
        var black = rooms.join(code, "Negras");
        try (var server = new RoomPresenceSocket(new InetSocketAddress("127.0.0.1", 0), rooms, ORIGIN)) {
            server.startAndAwait();
            URI address = URI.create("ws://127.0.0.1:" + server.getPort() + "/presence");
            try (var first = new Peer(address); var second = new Peer(address); var extra = new Peer(address)) {
                first.subscribe(code + " " + white.session());
                assertEquals("1 0", first.next());
                second.subscribe(code + " " + black.session());
                assertEquals("1 1", first.next());
                assertEquals("1 1", second.next());
                extra.subscribe(code + " " + black.session());
                assertEquals("1 1", first.next());
                assertEquals("1 1", extra.next());
                second.closeBlocking();
                assertEquals("1 1", first.next());
                extra.closeBlocking();
                assertEquals("1 0", first.next());
                try (var returned = new Peer(address)) {
                    returned.subscribe(code + " " + black.session());
                    assertEquals("1 1", first.next());
                }
            }
        }
    }

    private static final class Peer extends WebSocketClient implements AutoCloseable {
        private final LinkedBlockingQueue<String> messages = new LinkedBlockingQueue<>();

        private Peer(URI address) {
            super(address, new Draft_6455(), Map.of("Origin", ORIGIN), 2000);
        }

        private void subscribe(String subscription) throws InterruptedException {
            assertTrue(connectBlocking(3, TimeUnit.SECONDS));
            send(subscription);
        }

        private String next() throws InterruptedException { return messages.poll(3, TimeUnit.SECONDS); }
        @Override public void onOpen(ServerHandshake handshake) {}
        @Override public void onMessage(String message) { messages.add(message); }
        @Override public void onClose(int code, String reason, boolean remote) {}
        @Override public void onError(Exception error) {}
        @Override public void close() { super.close(); }
    }
}
