package software.ulpgc.chess;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import software.ulpgc.chess.backend.adapter.in.web.RoomHttpHandler;
import software.ulpgc.chess.backend.adapter.out.persistence.SqliteRoomStore;
import software.ulpgc.chess.backend.application.service.RoomService;
import software.ulpgc.chess.core.rules.ChessRules;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

final class RoomHttpHandlerTest {
    private final HttpClient client = HttpClient.newHttpClient();
    private HttpServer server;
    private URI base;

    @BeforeEach
    void start(@TempDir Path directory) throws IOException {
        var store = new SqliteRoomStore(directory.resolve("partidas.db"));
        var rooms = new RoomService(store, ChessRules.instance(), Clock.systemUTC());
        var handler = new RoomHttpHandler(rooms, "http://localhost:5180");
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/health", handler);
        server.createContext("/api/rooms", handler);
        server.start();
        base = URI.create("http://127.0.0.1:" + server.getAddress().getPort());
    }

    @AfterEach
    void stop() {
        if (server != null) server.stop(0);
        client.close();
    }

    @Test
    void exposesHealthAndNode() throws Exception {
        var response = send("/health", null);
        assertEquals(200, response.statusCode());
        assertFalse(response.headers().firstValue("X-Node").orElseThrow().isBlank());
        assertEquals("OK", response.body());
    }

    @Test
    void publicRoomViewOmitsPrivateSession() throws Exception {
        var created = send("/api/rooms", "name=Ana+Mar%C3%ADa");
        assertEquals(201, created.statusCode());
        assertTrue(created.body().startsWith("SESSION\t"));
        String view = created.body().substring(created.body().indexOf('\n') + 1);
        String code = view.split("\t")[1];
        var read = send("/api/rooms/" + code, null);
        assertEquals(200, read.statusCode());
        assertEquals(view, read.body());
        assertTrue(view.contains("Ana María"));
        assertFalse(view.contains("SESSION"));
    }

    @ParameterizedTest
    @CsvSource({
            "/api/rooms, name=Ana&name=Eva, 400",
            "/api/rooms, name=Ana&minutes=2, 400",
            "/api/rooms, , 405",
            "/api/rooms/00000000, , 404",
            "/api/rooms/00000000/moves, from=e2&to=e4&ply=0, 403"
    })
    void rejectsInvalidRequests(String path, String form, int status) throws Exception {
        var response = send(path, form);
        assertEquals(status, response.statusCode());
        assertFalse(response.body().isBlank());
        assertTrue(response.headers().firstValue("Content-Type").orElseThrow().startsWith("text/plain"));
    }

    private HttpResponse<String> send(String path, String body) throws IOException, InterruptedException {
        var request = HttpRequest.newBuilder(base.resolve(path)).timeout(Duration.ofSeconds(5));
        if (body != null) {
            request.header("Content-Type", "application/x-www-form-urlencoded");
            request.POST(HttpRequest.BodyPublishers.ofString(body));
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
