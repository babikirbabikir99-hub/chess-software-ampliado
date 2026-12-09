package software.ulpgc.chess.core.notation;

import org.junit.jupiter.api.Test;
import software.ulpgc.chess.core.model.Move;
import software.ulpgc.chess.core.model.Position;
import software.ulpgc.chess.core.model.board.Piece;
import software.ulpgc.chess.core.model.board.Square;
import software.ulpgc.chess.core.rules.ChessRules;

import static org.junit.jupiter.api.Assertions.*;

final class FenDeserializerTest {
    private final FenDeserializer fen = new FenDeserializer();

    @Test
    void readsStartingPosition() {
        var position = fen.deserialize("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1");
        assertEquals(Position.initial(), position);
    }

    @Test
    void readsEnPassantForTheRulesEngine() {
        var position = fen.deserialize("4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 2");
        var after = ChessRules.instance().play(position, Move.parse("e5", "d6"));
        assertEquals(Piece.WhitePawn, after.board().pieceAt(Square.of("d6")).orElseThrow());
        assertTrue(after.board().pieceAt(Square.of("d5")).isEmpty());
    }

    @Test
    void rejectsCastlingRightsWithoutTheRook() {
        assertThrows(IllegalArgumentException.class, () -> fen.deserialize("4k3/8/8/8/8/8/8/4K3 w K - 0 1"));
    }
}
