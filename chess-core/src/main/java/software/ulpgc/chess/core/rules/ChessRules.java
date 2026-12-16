package software.ulpgc.chess.core.rules;

import software.ulpgc.chess.core.model.GameStatus;
import software.ulpgc.chess.core.model.Move;
import software.ulpgc.chess.core.model.Position;

import java.util.List;
import java.util.stream.Stream;

public final class ChessRules {
    private static final ChessRules INSTANCE = new ChessRules();

    private ChessRules() {}

    /** El motor es inmutable y se comparte entre salas y pruebas. */
    public static ChessRules instance() { return INSTANCE; }

    /** Comprueba la legalidad y devuelve una posición nueva. */
    public Position play(Position position, Move move) {
        return MoveLegality.legalSuccessor(position, move)
                .orElseThrow(() -> new IllegalArgumentException("Movimiento ilegal para esa pieza o para su rey."));
    }

    public List<Move> legalMoves(Position position) {
        return MoveLegality.legalMoves(position).toList();
    }

    /** Reconstruye una jugada que ya se validó cuando se guardó. */
    public static Position advance(Position position, Move move) {
        return PositionTransition.apply(position, move);
    }

    public GameStatus status(Position position, Stream<Position> history) {
        GameStatus boardStatus = status(position);
        if (boardStatus.finished()) return boardStatus;
        return DrawRules.repeatedFiveTimes(history, position) ? GameStatus.DRAW_REPETITION : boardStatus;
    }

    public GameStatus status(Position position) {
        boolean check = MoveLegality.inCheck(position.board(), position.turn());
        if (!MoveLegality.hasLegalMove(position)) {
            return check ? GameStatus.CHECKMATE : GameStatus.STALEMATE;
        }
        if (DrawRules.insufficientMaterial(position.board())) return GameStatus.DRAW_MATERIAL;
        if (DrawRules.seventyFiveMoves(position)) return GameStatus.DRAW_75_MOVES;
        return check ? GameStatus.CHECK : GameStatus.PLAYING;
    }
}
