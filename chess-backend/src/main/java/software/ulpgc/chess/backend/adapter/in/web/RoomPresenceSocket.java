package software.ulpgc.chess.backend.adapter.in.web;

import org.java_websocket.WebSocket;
import org.java_websocket.handshake.ClientHandshake;
import org.java_websocket.server.WebSocketServer;
import software.ulpgc.chess.backend.application.port.in.ChessRooms;
import software.ulpgc.chess.backend.application.service.RoomException;
import software.ulpgc.chess.core.model.board.Color;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** Un canal de presencia por jugador. Las jugadas siguen entrando por HTTP. */
public final class RoomPresenceSocket extends WebSocketServer implements AutoCloseable {
    private record Seat(String room, Color color) {}

    private final ChessRooms rooms;
    private final String origin;
    private final CompletableFuture<Void> started = new CompletableFuture<>();
    private final Map<WebSocket, Seat> seats = new HashMap<>();

    public RoomPresenceSocket(InetSocketAddress address, ChessRooms rooms, String origin) {
        super(address, 2);
        this.rooms = rooms;
        this.origin = origin;
        setConnectionLostTimeout(15);
    }

    public void startAndAwait() throws IOException {
        start();
        try {
            started.get(5, TimeUnit.SECONDS);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new IOException("Arranque de presencia interrumpido.", error);
        } catch (ExecutionException | TimeoutException error) {
            throw new IOException("No se pudo abrir el puerto de presencia WebSocket " + getAddress().getPort(), error);
        }
    }

    @Override public void onStart() { started.complete(null); }

    @Override public void onOpen(WebSocket connection, ClientHandshake request) {
        if (!"/presence".equals(request.getResourceDescriptor()) || !origin.equals(request.getFieldValue("Origin"))) {
            connection.close(1008, "Origen o ruta no permitido.");
        }
    }

    @Override public synchronized void onMessage(WebSocket connection, String message) {
        if (seats.containsKey(connection) || message.length() != 45 || message.charAt(8) != ' ') {
            connection.close(1008, "Suscripción de presencia inválida.");
            return;
        }
        try {
            String code = message.substring(0, 8);
            var room = rooms.read(code).room();
            Color color = room.sideOf(UUID.fromString(message.substring(9)));
            if (color == null || room.difficulty() != null) {
                connection.close(1008, "Se necesita un asiento de una sala de dos jugadores.");
                return;
            }
            if (!connection.isOpen()) return;
            seats.put(connection, new Seat(room.code(), color));
            broadcastPresence(room.code());
        } catch (IllegalArgumentException | RoomException error) {
            connection.close(1008, "Suscripción de presencia inválida.");
        }
    }

    @Override public synchronized void onClose(WebSocket connection, int code, String reason, boolean remote) {
        Seat previous = seats.remove(connection);
        if (previous != null) broadcastPresence(previous.room());
    }

    private void broadcastPresence(String room) {
        boolean white = false;
        boolean black = false;
        for (var entry : seats.entrySet()) {
            if (!entry.getKey().isOpen() || !room.equals(entry.getValue().room())) continue;
            if (entry.getValue().color() == Color.White) white = true;
            else black = true;
        }
        String message = (white ? "1" : "0") + " " + (black ? "1" : "0");
        for (var entry : seats.entrySet()) {
            if (room.equals(entry.getValue().room()) && entry.getKey().isOpen()) {
                try {
                    entry.getKey().send(message);
                } catch (org.java_websocket.exceptions.WebsocketNotConnectedException ignored) {
                    // El cierre puede llegar entre isOpen() y send().
                }
            }
        }
    }

    @Override public void onError(WebSocket connection, Exception error) {
        if (connection == null && !started.isDone()) started.completeExceptionally(error);
    }

    @Override public void close() {
        try {
            stop(500);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
        }
    }
}
