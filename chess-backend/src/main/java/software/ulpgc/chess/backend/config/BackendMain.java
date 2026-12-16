package software.ulpgc.chess.backend.config;

import com.sun.net.httpserver.HttpServer;
import software.ulpgc.chess.backend.adapter.in.web.RoomHttpHandler;
import software.ulpgc.chess.backend.adapter.in.web.RoomPresenceSocket;
import software.ulpgc.chess.backend.adapter.out.persistence.LegacyRoomImporter;
import software.ulpgc.chess.backend.adapter.out.persistence.SqliteRoomStore;
import software.ulpgc.chess.backend.adapter.out.persistence.TimedRoomStore;
import software.ulpgc.chess.backend.application.service.RoomService;
import software.ulpgc.chess.core.rules.ChessRules;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.time.Clock;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class BackendMain {
    private BackendMain() {}

    public static void main(String[] args) throws IOException {
        Running backend = start();
        Runtime.getRuntime().addShutdownHook(new Thread(backend::close, "chess-backend-shutdown"));
    }

    public static Running start() throws IOException {
        var config = System.getenv();
        String host = config.getOrDefault("CHESS_BACKEND_HOST", "127.0.0.1");
        int port = Integer.parseInt(config.getOrDefault("CHESS_BACKEND_PORT", "8090"));
        int presencePort = Integer.parseInt(config.getOrDefault("CHESS_PRESENCE_PORT", "8092"));
        String origin = config.getOrDefault("CHESS_FRONTEND_ORIGIN", "http://localhost:5180");
        Path directory = Path.of(config.getOrDefault("CHESS_DATA_DIR", "data"));

        Path database = directory.resolve("chess.db");
        var store = new SqliteRoomStore(database);
        int imported = LegacyRoomImporter.importFrom(directory, store);
        if (imported > 0) System.out.printf("Partidas importadas a SQLite: %d%n", imported);
        var roomStore = Boolean.parseBoolean(config.getOrDefault("CHESS_STORAGE_TIMING", "false"))
                ? new TimedRoomStore(store) : store;
        var service = new RoomService(roomStore, ChessRules.instance(), Clock.systemUTC());
        var presence = new RoomPresenceSocket(new InetSocketAddress(host, presencePort), service, origin);
        var executor = Executors.newVirtualThreadPerTaskExecutor();
        try {
            presence.startAndAwait();
            HttpServer server = HttpServer.create(new InetSocketAddress(host, port), 0);
            var handler = new RoomHttpHandler(service, origin);
            server.createContext("/api/rooms", handler);
            server.createContext("/health", handler);
            server.setExecutor(executor);
            server.start();
            System.out.printf("Backend en http://%s:%d · partidas en %s%n", host, server.getAddress().getPort(), database.toAbsolutePath().normalize());
            System.out.printf("Presencia en ws://%s:%d/presence%n", host, presence.getPort());
            return new Running(server, presence, executor);
        } catch (IOException | RuntimeException error) {
            presence.close();
            executor.shutdownNow();
            throw error;
        }
    }

    public record Running(HttpServer http, RoomPresenceSocket presence,
                          ExecutorService executor) implements AutoCloseable {
        @Override public void close() {
            presence.close();
            http.stop(0);
            executor.shutdownNow();
        }
    }
}
