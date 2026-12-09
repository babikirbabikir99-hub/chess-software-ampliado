package software.ulpgc.chess;

import org.junit.jupiter.api.Test;

import software.ulpgc.chess.core.rules.ChessRules;

import software.ulpgc.chess.backend.application.service.RoomException;
import software.ulpgc.chess.backend.application.service.RoomService;
import software.ulpgc.chess.backend.application.port.out.RoomStore;
import software.ulpgc.chess.backend.domain.Player;
import software.ulpgc.chess.backend.domain.Room;
import software.ulpgc.chess.core.model.*;
import software.ulpgc.chess.core.model.board.Color;
import software.ulpgc.chess.core.model.board.Piece;
import software.ulpgc.chess.core.model.board.Square;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class RoomServiceTest {
    @Test
    void roomFlowUsesItsPort() {
        Clock clock = Clock.fixed(Instant.parse("2026-01-01T10:00:00Z"), ZoneOffset.UTC);
        MemoryStore store = new MemoryStore();
        var service = new RoomService(store, ChessRules.instance(), clock);

        expect(IllegalArgumentException.class, () -> service.create("  "));
        expect(RoomException.class, () -> service.read("00000000"));
        var white = service.create("Lucía");
        String code = white.view().room().code();
        check(white.view().status() == GameStatus.WAITING, "La sala debe esperar al segundo jugador.");
        expect(RoomException.class, () -> service.play(code, white.session(), 0, Move.parse("e2", "e4")));

        var black = service.join(code, "Mateo");
        check(black.color() == Color.Black, "El invitado debe tener las negras.");
        expect(RoomException.class, () -> service.join(code, "Otro"));
        expect(RoomException.class, () -> service.play(code, UUID.randomUUID(), 0, Move.parse("e2", "e4")));
        expect(RoomException.class, () -> service.play(code, black.session(), 0, Move.parse("e7", "e5")));
        expect(IllegalArgumentException.class, () -> service.play(code, white.session(), 0, Move.parse("e2", "e5")));
        check(store.find(code).orElseThrow().history().isEmpty(), "Los rechazos no deben modificar el historial.");

        service.play(code, white.session(), 0, Move.parse("f2", "f3"));
        expect(RoomException.class, () -> service.play(code, black.session(), 0, Move.parse("e7", "e5")));
        service.play(code, black.session(), 1, Move.parse("e7", "e5"));
        service.play(code, white.session(), 2, Move.parse("g2", "g4"));
        var mate = service.play(code, black.session(), 3, Move.parse("d8", "h4"));
        check(mate.status() == GameStatus.CHECKMATE, "El mate del loco debe terminar la partida.");
        check(mate.room().history().size() == 4, "Deben guardarse las cuatro jugadas.");
        check(mate.room().history().getFirst().at().equals(clock.instant()), "Se usa el reloj inyectado.");
        expect(RoomException.class, () -> service.play(code, white.session(), 4, Move.parse("e2", "e3")));
    }

    @Test
    void rejectsMovesThatExposeTheKing() {
        var rules = ChessRules.instance();
        Board board = new Board(Map.of(
                Square.of("e1"), Piece.WhiteKing,
                Square.of("e2"), Piece.WhiteRook,
                Square.of("e8"), Piece.BlackRook,
                Square.of("a8"), Piece.BlackKing
        ));
        expect(IllegalArgumentException.class, () -> rules.play(position(board, Color.White), Move.parse("e2", "f2")));
        expect(IllegalArgumentException.class, () -> Move.parse("e22", "e4"));
        expect(IllegalArgumentException.class, () -> rules.play(Position.initial(), Move.parse("a1", "a3")));
        expect(IllegalArgumentException.class, () -> rules.play(Position.initial(), Move.parse("e2", "f3")));
        Board captured = rules.play(position(board, Color.White), Move.parse("e2", "e8")).board();
        check(captured.pieceAt(Square.of("e8")).orElseThrow() == Piece.WhiteRook, "La captura debe reemplazar la pieza.");
    }

    @Test
    void promotesAndDetectsStalemate() {
        var rules = ChessRules.instance();
        Board promotion = new Board(Map.of(
                Square.of("a7"), Piece.WhitePawn, Square.of("h1"), Piece.WhiteKing, Square.of("h8"), Piece.BlackKing
        ));
        Board promoted = rules.play(position(promotion, Color.White), Move.parse("a7", "a8")).board();
        check(promoted.pieceAt(Square.of("a8")).orElseThrow() == Piece.WhiteQueen, "El peón se corona a dama.");

        Board stalemate = new Board(Map.of(
                Square.of("h8"), Piece.BlackKing, Square.of("f7"), Piece.WhiteQueen, Square.of("g6"), Piece.WhiteKing
        ));
        check(rules.status(position(stalemate, Color.Black)) == GameStatus.STALEMATE, "Se debe detectar el ahogado.");
    }

    private static Position position(Board board, Color turn) {
        return new Position(board, turn, java.util.Set.of(), null, 0);
    }

    private static void check(boolean condition, String reason) {
        if (!condition) throw new AssertionError(reason);
    }

    private static void expect(Class<? extends RuntimeException> expected, Runnable action) {
        try {
            action.run();
        } catch (RuntimeException error) {
            if (expected.isInstance(error)) return;
            throw new AssertionError("Excepción inesperada.", error);
        }
        throw new AssertionError("Se esperaba " + expected.getSimpleName());
    }

    private static final class MemoryStore implements RoomStore {
        private final Map<String, Room> rooms = new HashMap<>();

        @Override
        public Optional<Room> find(String code) {
            return Optional.ofNullable(rooms.get(code));
        }

        @Override
        public void save(Room room) {
            rooms.put(room.code(), room);
        }
    }
}
