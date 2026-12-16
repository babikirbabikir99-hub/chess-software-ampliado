package software.ulpgc.chess.frontend.config;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.Executors;

public final class FrontendMain {
    private static final Map<String, String> TYPES = Map.of(
            "html", "text/html", "css", "text/css", "js", "text/javascript");

    public static void main(String[] args) throws IOException {
        start();
    }

    public static HttpServer start() throws IOException {
        var config = System.getenv();
        String host = config.getOrDefault("CHESS_FRONTEND_HOST", "127.0.0.1");
        int port = Integer.parseInt(config.getOrDefault("CHESS_FRONTEND_PORT", "5180"));
        URI backend = URI.create(config.getOrDefault("CHESS_API_URL", "http://localhost:8090"));
        String presencePort = config.getOrDefault("CHESS_PRESENCE_PORT", "8092");
        URI presence = URI.create(config.getOrDefault("CHESS_PRESENCE_URL", "ws://localhost:" + presencePort + "/presence"));
        if (backend.getHost() == null || !("http".equals(backend.getScheme()) || "https".equals(backend.getScheme()))) {
            throw new IllegalArgumentException("CHESS_API_URL debe ser una URL HTTP o HTTPS.");
        }
        if ((!"ws".equals(presence.getScheme()) && !"wss".equals(presence.getScheme())) || presence.getHost() == null) {
            throw new IllegalArgumentException("CHESS_PRESENCE_URL debe ser una URL WebSocket.");
        }

        HttpServer server = HttpServer.create(new InetSocketAddress(host, port), 0);
        server.createContext("/", exchange -> serve(exchange, backend, presence));
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.start();
        String browserHost = host.equals("127.0.0.1") ? "localhost" : host;
        System.out.printf("Tablero en http://%s:%d%nAPI configurada en %s%n",
                browserHost, server.getAddress().getPort(), backend);
        return server;
    }

    private static void serve(HttpExchange exchange, URI backend, URI presence) throws IOException {
        try (exchange) {
            if (!exchange.getRequestMethod().equals("GET")) {
                exchange.getResponseHeaders().set("Allow", "GET");
                exchange.sendResponseHeaders(405, -1);
                return;
            }

            String path = exchange.getRequestURI().getPath();
            exchange.getResponseHeaders().set("Cache-Control", "no-store");
            exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
            if (path.equals("/config")) {
                send(exchange, "text/plain", backend.toASCIIString().getBytes(StandardCharsets.UTF_8));
                return;
            }
            if (path.equals("/presence-config")) {
                send(exchange, "text/plain", presence.toASCIIString().getBytes(StandardCharsets.UTF_8));
                return;
            }

            if (path.equals("/")) path = "/index.html";
            String type = TYPES.get(path.substring(path.lastIndexOf('.') + 1));
            if (!path.matches("/[a-z/-]+\\.(html|css|js)")) {
                exchange.sendResponseHeaders(404, -1);
                return;
            }
            try (var asset = FrontendMain.class.getResourceAsStream("/web" + path)) {
                if (asset == null) {
                    exchange.sendResponseHeaders(404, -1);
                    return;
                }
                send(exchange, type, asset.readAllBytes());
            }
        }
    }

    private static void send(HttpExchange exchange, String type, byte[] body) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", type + "; charset=UTF-8");
        exchange.sendResponseHeaders(200, body.length);
        exchange.getResponseBody().write(body);
    }
}
