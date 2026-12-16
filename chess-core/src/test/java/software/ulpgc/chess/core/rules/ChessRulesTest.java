package software.ulpgc.chess.core.rules;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import software.ulpgc.chess.core.model.GameStatus;
import software.ulpgc.chess.core.model.Move;
import software.ulpgc.chess.core.model.Position;
import software.ulpgc.chess.core.model.board.Piece;
import software.ulpgc.chess.core.model.board.Square;
import software.ulpgc.chess.core.notation.FenDeserializer;

import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

final class ChessRulesTest {
    private final ChessRules rules = ChessRules.instance();
    private final FenDeserializer fen = new FenDeserializer();

    @ParameterizedTest
    @CsvSource({"e2,e4", "b1,c3", "g1,h3"})
    void playingAndReplayingAgreeAndKeepTheSourceBoard(String from, String to) {
        Position before = Position.initial();
        Move move = Move.parse(from, to);
        Position after = rules.play(before, move);
        assertEquals(ChessRules.advance(before, move), after);
        assertTrue(after.board().pieceAt(move.from()).isEmpty());
        assertEquals(before.board().pieceAt(move.from()), after.board().pieceAt(move.to()));
        assertEquals(Position.initial(), before);
    }

    @ParameterizedTest
    @CsvSource({"e2,e2", "e3,e4", "e7,e5", "e1,e2", "a1,a3", "c1,h6", "b1,b3"})
    void invalidMovesAreNeitherGeneratedNorAccepted(String from, String to) {
        Position position = Position.initial();
        Move move = Move.parse(from, to);
        assertFalse(rules.legalMoves(position).contains(move));
        assertThrows(IllegalArgumentException.class, () -> rules.play(position, move));
    }

    @Test
    void countsLegalRepliesFromTheInitialPosition() {
        var initial = Position.initial();
        var firstMoves = rules.legalMoves(initial);
        assertEquals(20, firstMoves.size());
        assertEquals(400, firstMoves.stream()
                .mapToInt(move -> rules.legalMoves(rules.play(initial, move)).size()).sum());
    }

    @Test
    void aSlidingPieceCanCaptureAtTheDestinationOnlyIfThePathIsClear() {
        var position = fen.deserialize("r3k3/8/8/8/8/8/8/R3K3 w - - 0 1");
        Move capture = Move.parse("a1", "a8");
        assertTrue(rules.legalMoves(position).contains(capture));
        assertEquals(Piece.WhiteRook, rules.play(position, capture).board().pieceAt(capture.to()).orElseThrow());
        var blocked = fen.deserialize("r3k3/8/8/8/p7/8/8/R3K3 w - - 0 1");
        assertThrows(IllegalArgumentException.class, () -> rules.play(blocked, capture));
    }

    @Test
    void emptySourceIsRejectedBeforeBuildingTheNextBoard() {
        var board = Position.initial().board();
        assertThrows(IllegalArgumentException.class, () -> board.next(Square.of("a3"), Square.of("a4")));
    }

    @ParameterizedTest
    @CsvSource({"w,e1,g1,f1,WhiteRook", "w,e1,c1,d1,WhiteRook", "b,e8,g8,f8,BlackRook", "b,e8,c8,d8,BlackRook"})
    void castlingMovesTheRookAndRevokesBothRightsForTheMovingSide(
            String side, String from, String to, String rookDestination, Piece rook) {
        var position = fen.deserialize("r3k2r/8/8/8/8/8/8/R3K2R " + side + " KQkq - 0 1");
        var next = rules.play(position, Move.parse(from, to));
        assertEquals(rook, next.board().pieceAt(Square.of(rookDestination)).orElseThrow());
        assertEquals(2, next.castling().size());
        assertTrue(next.castling().stream().allMatch(right -> right.color() == next.turn()));
    }

    @ParameterizedTest
    @CsvSource({"149, PLAYING", "150, DRAW_75_MOVES", "151, DRAW_75_MOVES"})
    void automaticDrawDependsOnTheHalfmoveClockAlone(int halfmoves, GameStatus expected) {
        var position = fen.deserialize("4k3/8/8/8/8/8/8/R3K3 w - - " + halfmoves + " 80");
        assertEquals(expected, rules.status(position));
        assertEquals(expected, rules.status(position, Stream.of(position)));
    }

    @Test
    void mateTakesPriorityOverTheAutomaticDraw() {
        var position = fen.deserialize("7k/6Q1/6K1/8/8/8/8/8 b - - 150 80");
        assertEquals(GameStatus.CHECKMATE, rules.status(position));
    }

    @ParameterizedTest
    @CsvSource({"4k3, PLAYING", "k3r3, DRAW_REPETITION"})
    void onlyALegalEnPassantCaptureDistinguishesPositions(String backRank, GameStatus expected) {
        String placement = backRank + "/8/8/3pP3/8/8/8/4K3 w - ";
        Position first = fen.deserialize(placement + "d6 0 2");
        Position later = fen.deserialize(placement + "- 4 4");
        assertEquals(expected, rules.status(later, Stream.of(first, later, later, later, later)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"8", "3P4", "3n4"})
    void enPassantRequiresAnOpposingPawnEvenForHandBuiltPositions(String fifthRank) {
        var position = fen.deserialize("4k3/8/8/" + fifthRank + "/8/8/8/4K3 w - - 0 2");
        var board = position.board().with(Square.of("e5"), Piece.WhitePawn);
        assertThrows(IllegalArgumentException.class, () -> new Position(
                board, position.turn(), position.castling(), Square.of("d6"), 0));
    }
}
