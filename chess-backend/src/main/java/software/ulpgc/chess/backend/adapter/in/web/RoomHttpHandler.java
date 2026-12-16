package software.ulpgc.chess.backend.adapter.in.web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import software.ulpgc.chess.backend.application.service.RoomException;
import software.ulpgc.chess.backend.application.port.in.ChessRooms;
import software.ulpgc.chess.core.model.Difficulty;
import software.ulpgc.chess.core.model.Move;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class RoomHttpHandler implements HttpHandler {
    private static final int MAX_BODY_BYTES = 4096;
    private static final String ROOT = "/api/rooms";
    private final ChessRooms rooms;
    private final String frontendOrigin;
    private final String node = System.getenv().getOrDefault("CHESS_NODE", "chess");

    public RoomHttpHandler(ChessRooms rooms, String frontendOrigin) {
        this.rooms = rooms;
        this.frontendOrigin = frontendOrigin;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        try (exchange) {
            var headers = exchange.getResponseHeaders();
            headers.set("Cache-Control", "no-store");
            headers.set("X-Node", node);
            headers.set("Vary", "Origin");
            if (frontendOrigin.equals(exchange.getRequestHeaders().getFirst("Origin"))) {
                headers.set("Access-Control-Allow-Origin", frontendOrigin);
                headers.set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
                headers.set("Access-Control-Allow-Headers", "Authorization, Content-Type");
            }
            if (exchange.getRequestMethod().equals("OPTIONS")) {
                exchange.sendResponseHeaders(204, -1);
                return;
            }

            try {
                dispatch(exchange);
            } catch (RoomException e) {
                int status = switch (e.reason()) {
                    case NOT_FOUND -> 404;
                    case FORBIDDEN -> 403;
                    case CONFLICT -> 409;
                };
                send(exchange, status, e.getMessage());
            } catch (IllegalArgumentException e) {
                send(exchange, 400, e.getMessage());
            } catch (UncheckedIOException | IllegalStateException e) {
                System.getLogger(getClass().getName()).log(System.Logger.Level.ERROR, "Error de almacenamiento", e);
                send(exchange, 500, "No se pudo acceder al almacenamiento de partidas.");
            }
        }
    }

    private void dispatch(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        String method = exchange.getRequestMethod();
        if (path.equals("/health")) {
            if (method.equals("GET")) send(exchange, 200, "OK");
            else wrongMethod(exchange, "GET");
            return;
        }
        if (path.equals(ROOT)) {
            if (!method.equals("POST")) { wrongMethod(exchange, "POST"); return; }
            var body = form(exchange);
            send(exchange, 201, RoomTextResponse.encode(rooms.create(body.get("name"),
                    difficulty(body.get("difficulty")), minutes(body.get("minutes")))));
            return;
        }
        if (!path.startsWith(ROOT + "/")) {
            send(exchange, 404, "Ruta inexistente.");
            return;
        }

        String[] route = path.substring(ROOT.length() + 1).split("/", -1);
        String code = route[0].toUpperCase(Locale.ROOT);
        if (route.length == 1) {
            if (!method.equals("GET")) { wrongMethod(exchange, "GET"); return; }
            send(exchange, 200, RoomTextResponse.encode(rooms.read(code)));
        } else if (route.length == 2 && route[1].equals("join")) {
            if (!method.equals("POST")) { wrongMethod(exchange, "POST"); return; }
            send(exchange, 200, RoomTextResponse.encode(rooms.join(code, form(exchange).get("name"))));
        } else if (route.length == 2 && route[1].equals("moves")) {
            if (!method.equals("POST")) { wrongMethod(exchange, "POST"); return; }
            var body = form(exchange);
            Move move = Move.parse(body.get("from"), body.get("to"), body.get("promotion"));
            send(exchange, 200, RoomTextResponse.encode(rooms.play(code, session(exchange), ply(body), move)));
        } else {
            send(exchange, 404, "Ruta inexistente.");
        }
    }

    private Map<String, String> form(HttpExchange exchange) throws IOException {
        String contentType = exchange.getRequestHeaders().getFirst("Content-Type");
        if (contentType == null || !contentType.split(";", 2)[0].strip()
                .equalsIgnoreCase("application/x-www-form-urlencoded")) {
            throw new IllegalArgumentException("Se esperaba un formulario codificado como URL.");
        }
        byte[] bytes = exchange.getRequestBody().readNBytes(MAX_BODY_BYTES + 1);
        if (bytes.length > MAX_BODY_BYTES) throw new IllegalArgumentException("Formulario demasiado largo.");
        Map<String, String> fields = new HashMap<>();
        for (String part : new String(bytes, StandardCharsets.UTF_8).split("&")) {
            String[] pair = part.split("=", 2);
            if (pair.length != 2) throw new IllegalArgumentException("Formulario incompleto.");
            String key = URLDecoder.decode(pair[0], StandardCharsets.UTF_8);
            String value = URLDecoder.decode(pair[1], StandardCharsets.UTF_8);
            if (fields.putIfAbsent(key, value) != null) throw new IllegalArgumentException("Campo duplicado.");
        }
        return fields;
    }

    private Difficulty difficulty(String value) {
        if (value == null) return null;
        try {
            return Difficulty.valueOf(value);
        } catch (IllegalArgumentException error) {
            throw new IllegalArgumentException("Elige una dificultad válida.");
        }
    }

    private int minutes(String value) {
        if (value == null) return 0;
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException("Elige 1, 3, 5, 10 minutos o sin reloj.");
        }
    }

    private int ply(Map<String, String> body) {
        try {
            int ply = Integer.parseInt(body.get("ply"));
            if (ply >= 0) return ply;
        } catch (NumberFormatException ignored) {
            // El mismo mensaje cubre un campo ausente o inválido.
        }
        throw new IllegalArgumentException("Indica el número de movimientos ya registrados.");
    }

    private UUID session(HttpExchange exchange) {
        String authorization = exchange.getRequestHeaders().getFirst("Authorization");
        if (authorization != null && authorization.startsWith("Bearer ")) {
            try {
                UUID session = UUID.fromString(authorization.substring(7));
                if (authorization.substring(7).equalsIgnoreCase(session.toString())) return session;
            } catch (IllegalArgumentException ignored) {
                // La cabecera inválida se trata como una sesión ausente.
            }
        }
        throw new RoomException(RoomException.Reason.FORBIDDEN, "Falta una sesión válida de jugador.");
    }

    private void wrongMethod(HttpExchange exchange, String method) throws IOException {
        exchange.getResponseHeaders().set("Allow", method);
        send(exchange, 405, "Método no permitido.");
    }

    private void send(HttpExchange exchange, int status, String text) throws IOException {
        byte[] body = text.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=UTF-8");
        exchange.sendResponseHeaders(status, body.length);
        exchange.getResponseBody().write(body);
    }
}
