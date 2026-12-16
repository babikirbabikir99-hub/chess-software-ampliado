package software.ulpgc.chess.core.rules;

import software.ulpgc.chess.core.model.Board;
import software.ulpgc.chess.core.model.Position;
import software.ulpgc.chess.core.model.board.Square;

import java.util.Objects;
import java.util.stream.Stream;

final class DrawRules {
    private static final int PLIES_FOR_AUTOMATIC_DRAW = 150;
    private static final int REPETITIONS_FOR_AUTOMATIC_DRAW = 5;

    private DrawRules() {}

    static boolean seventyFiveMoves(Position position) {
        return position.halfmoves() >= PLIES_FOR_AUTOMATIC_DRAW;
    }

    static boolean insufficientMaterial(Board board) {
        var pieces = board.pieces().entrySet().stream().filter(entry -> !entry.getValue().isKing()).toList();
        if (pieces.isEmpty()) return true;
        if (pieces.size() == 1 && pieces.getFirst().getValue().isKnight()) return true;
        return pieces.stream().allMatch(entry -> entry.getValue().isBishop())
                && pieces.stream().map(entry -> squareColor(entry.getKey())).distinct().count() == 1;
    }

    private static int squareColor(Square square) {
        return (square.fileIndex() + square.rankIndex()) % 2;
    }

    static boolean repeatedFiveTimes(Stream<Position> history, Position current) {
        Square ep = MoveLegality.legalEnPassant(current);
        return history.filter(previous -> previous.turn() == current.turn()
                && previous.castling().equals(current.castling())
                && previous.board().equals(current.board())
                && Objects.equals(MoveLegality.legalEnPassant(previous), ep))
                .limit(REPETITIONS_FOR_AUTOMATIC_DRAW)
                .count() == REPETITIONS_FOR_AUTOMATIC_DRAW;
    }
}
