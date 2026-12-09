package software.ulpgc.chess;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import software.ulpgc.chess.core.rules.ChessRules;

import software.ulpgc.chess.backend.adapter.out.persistence.SqliteRoomStore;
import software.ulpgc.chess.backend.application.service.RoomService;
import software.ulpgc.chess.backend.domain.Player;
import software.ulpgc.chess.backend.domain.Room;
import software.ulpgc.chess.core.model.*;
import software.ulpgc.chess.core.model.board.Color;
import software.ulpgc.chess.core.model.board.Piece;
import software.ulpgc.chess.core.model.board.Square;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

public final class StudioRulesTest {
    private static final ChessRules RULES = ChessRules.instance();

    @Test
    void castlingMovesTwoPiecesAndRequiresRights() {
        var pieces = Map.of("e1", Piece.WhiteKing, "h1", Piece.WhiteRook, "a1", Piece.WhiteRook,
                "e8", Piece.BlackKing, "a8", Piece.BlackRook);
        var rights = EnumSet.allOf(Position.Castling.class);
        Position initial = setup(Color.White, pieces, rights, null);
        Position shortCastle = play(initial, "e1", "g1");
        pieceAt(shortCastle, "g1", Piece.WhiteKing);
        pieceAt(shortCastle, "f1", Piece.WhiteRook);
        pieceAt(shortCastle, "h1", null);
        check(!shortCastle.castling().contains(Position.Castling.WHITE_LONG), "Mover el rey cancela ambos derechos.");
        Position longCastle = play(setup(Color.Black, pieces, rights, null), "e8", "c8");
        pieceAt(longCastle, "c8", Piece.BlackKing);
        pieceAt(longCastle, "d8", Piece.BlackRook);

        Position returned = play(initial, "h1", "h2");
        returned = play(returned, "e8", "e7");
        returned = play(returned, "h2", "h1");
        returned = play(returned, "e7", "e8");
        reject(returned, "e1", "g1");
        Position permitted = play(returned, "e1", "c1");
        pieceAt(permitted, "d1", Piece.WhiteRook);

        var attacked = new HashMap<>(pieces);
        attacked.put("f8", Piece.BlackRook);
        reject(setup(Color.White, attacked, rights, null), "e1", "g1");
        attacked.remove("f8");
        attacked.put("g8", Piece.BlackRook);
        reject(setup(Color.White, attacked, rights, null), "e1", "g1");
        var blocked = new HashMap<>(pieces);
        blocked.put("b1", Piece.WhiteKnight);
        reject(setup(Color.White, blocked, rights, null), "e1", "c1");
    }

    @Test
    void enPassantExpiresAndCannotExposeKing() {
        Position position = Position.initial();
        for (String[] move : new String[][]{{"e2", "e4"}, {"a7", "a6"}, {"e4", "e5"}, {"d7", "d5"}}) {
            position = play(position, move[0], move[1]);
        }
        Position captured = play(position, "e5", "d6");
        pieceAt(captured, "d6", Piece.WhitePawn);
        pieceAt(captured, "d5", null);
        Position expired = play(play(position, "h2", "h3"), "a6", "a5");
        reject(expired, "e5", "d6");

        var pieces = Map.of("e1", Piece.WhiteKing, "a8", Piece.BlackKing, "e8", Piece.BlackRook,
                "e5", Piece.WhitePawn, "d5", Piece.BlackPawn);
        reject(setup(Color.White, pieces, Set.of(), Square.of("d6")), "e5", "d6");
    }

    @Test
    void choosePromotionAndDetectDraws() {
        var pieces = Map.of("a7", Piece.WhitePawn, "h1", Piece.WhiteKing, "h8", Piece.BlackKing);
        Position initial = setup(Color.White, pieces, Set.of(), null);
        Position promoted = RULES.play(initial, Move.parse("a7", "a8", "N"));
        pieceAt(promoted, "a8", Piece.WhiteKnight);
        check(RULES.status(promoted) == GameStatus.DRAW_MATERIAL, "Rey y caballo contra rey es tablas.");

        var board = Position.initial().board();
        var position = new Position(board, Color.White, Set.of(), null, 150);
        Room room = new Room("12345678", Player.register("A"), Player.register("B"),
                Clock.systemUTC().instant(), java.util.List.of());
        room = room.record(Move.parse("e2", "e4"), position, Clock.systemUTC().instant());
        check(RULES.status(room.position(), room.positions()) == GameStatus.DRAW_75_MOVES, "150 medias jugadas equivalen a 75 por jugador.");
    }

    @Test
    void storeRebuildsSpecialPositions(@TempDir Path directory) throws Exception {
        Files.createDirectories(directory);
        var store = new SqliteRoomStore(directory.resolve("chess.db"));
        var service = new RoomService(store, RULES, Clock.systemUTC());
        var white = service.create("A");
        String code = white.view().room().code();
        var black = service.join(code, "B");
        String[][] moves = {
                {"e2", "e4"}, {"a7", "a6"}, {"e4", "e5"}, {"d7", "d5"}, {"e5", "d6"},
                {"a6", "a5"}, {"g1", "f3"}, {"a5", "a4"}, {"f1", "e2"}, {"a4", "a3"}, {"e1", "g1"}
        };
        for (int i = 0; i < moves.length; i++) {
            var seat = i % 2 == 0 ? white : black;
            service.play(code, seat.session(), i, Move.parse(moves[i][0], moves[i][1]));
        }
        var reopened = new SqliteRoomStore(directory.resolve("chess.db")).find(code).orElseThrow();
        pieceAt(reopened.position(), "f1", Piece.WhiteRook);
        pieceAt(reopened.position(), "d6", Piece.WhitePawn);
        pieceAt(reopened.position(), "d5", null);

        var first = service.create("A");
        String repeatedCode = first.view().room().code();
        var second = service.join(repeatedCode, "B");
        String[][] cycle = {{"g1", "f3"}, {"g8", "f6"}, {"f3", "g1"}, {"f6", "g8"}};
        for (int i = 0; i < 16; i++) {
            var seat = i % 2 == 0 ? first : second;
            service.play(repeatedCode, seat.session(), i, Move.parse(cycle[i % 4][0], cycle[i % 4][1]));
        }
        check(service.read(repeatedCode).status() == GameStatus.DRAW_REPETITION, "La quinta posición idéntica acaba la partida.");
    }

    private static Position setup(Color turn, Map<String, Piece> pieces, Set<Position.Castling> rights, Square enPassant) {
        Map<Square, Piece> board = new HashMap<>();
        pieces.forEach((square, piece) -> board.put(Square.of(square), piece));
        return new Position(new Board(board), turn, rights, enPassant, 0);
    }

    private static Position play(Position position, String from, String to) {
        return RULES.play(position, Move.parse(from, to));
    }

    private static void reject(Position position, String from, String to) {
        try {
            play(position, from, to);
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError("El movimiento debía rechazarse: " + from + " → " + to);
    }

    private static void pieceAt(Position position, String square, Piece expected) {
        check(position.board().pieces().get(Square.of(square)) == expected, "Pieza inesperada en " + square);
    }

    private static void check(boolean condition, String reason) {
        if (!condition) throw new AssertionError(reason);
    }
}
