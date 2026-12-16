package software.ulpgc.chess.core.rules;

import software.ulpgc.chess.core.model.Board;
import software.ulpgc.chess.core.model.Move;
import software.ulpgc.chess.core.model.Position;
import software.ulpgc.chess.core.model.board.Color;
import software.ulpgc.chess.core.model.board.Piece;
import software.ulpgc.chess.core.model.board.Square;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import java.util.stream.Stream;

final class MoveLegality {
    private MoveLegality() {}

    private static final List<Square> SQUARES = IntStream.range(0, 64)
            .mapToObj(index -> Square.of(index % 8, index / 8)).toList();

    static boolean hasLegalMove(Position position) {
        return legalMoves(position).findAny().isPresent();
    }

    static Stream<Move> legalMoves(Position position) {
        return position.board().pieces().entrySet().stream()
                .filter(entry -> entry.getValue().color() == position.turn())
                .flatMap(entry -> SQUARES.stream().flatMap(to -> {
                    Square from = entry.getKey();
                    if (entry.getValue().isPawn() && to.isLastRank()) {
                        return Arrays.stream(Move.Promotion.values()).map(promotion -> new Move(from, to, promotion));
                    }
                    return Stream.of(new Move(from, to));
                }))
                .filter(move -> legalSuccessor(position, move).isPresent());
    }

    static Optional<Position> legalSuccessor(Position position, Move move) {
        Board board = position.board();
        Piece piece = board.pieces().get(move.from());
        if (piece == null || piece.color() != position.turn() || move.from().equals(move.to())) return Optional.empty();
        Piece target = board.pieces().get(move.to());
        if (target != null && (target.color() == piece.color() || target.isKing())) return Optional.empty();
        if (move.promotion() != null && (!piece.isPawn() || !move.to().isLastRank())) return Optional.empty();
        if (!canReach(position, move, piece, target != null)) return Optional.empty();

        Position next = PositionTransition.apply(position, move);
        return inCheck(next.board(), piece.color()) ? Optional.empty() : Optional.of(next);
    }

    private static boolean canReach(Position position, Move move, Piece piece, boolean capture) {
        if (piece.isPawn()) return pawnMove(position, move, capture);
        if (piece.isKing() && move.isCastlingStep()) return canCastle(position, move);
        return attacks(position.board(), piece, move);
    }

    private static boolean pawnMove(Position position, Move move, boolean capture) {
        int ranks = move.to().rankIndex() - move.from().rankIndex();
        int forward = position.turn() == Color.White ? 1 : -1;
        if (capture || move.to().equals(position.enPassant())) {
            return move.fileDifference() == 1 && ranks == forward;
        }
        if (move.fileDifference() != 0) return false;
        int home = position.turn() == Color.White ? 1 : 6;
        return ranks == forward || (move.from().rankIndex() == home
                && ranks == 2 * forward && position.board().isPathClear(move.from(), move.to()));
    }

    private static boolean canCastle(Position position, Move move) {
        Position.Castling right = position.castlingTo(move.to()).orElse(null);
        Board board = position.board();
        if (right == null || !move.from().equals(right.kingHome()) || !right.hasStartingPieces(board)
                || !board.isPathClear(move.from(), right.rookHome()) || inCheck(board, position.turn())) return false;
        Square crossing = move.from().towards(move.to());
        return !inCheck(board.next(move.from(), crossing), position.turn());
    }

    static Square legalEnPassant(Position position) {
        Square target = position.enPassant();
        if (target == null) return null;
        boolean legal = position.board().pieces().entrySet().stream().anyMatch(entry ->
                entry.getValue() == Piece.of(position.turn(), 'P')
                        && entry.getKey().fileIndex() != target.fileIndex()
                        && legalSuccessor(position, new Move(entry.getKey(), target)).isPresent());
        return legal ? target : null;
    }

    static boolean inCheck(Board board, Color side) {
        Square king = board.find(Piece.of(side, 'K')).orElseThrow();
        return board.pieces().entrySet().stream().anyMatch(entry ->
                entry.getValue().color() != side && attacks(board, entry.getValue(), new Move(entry.getKey(), king)));
    }

    private static boolean attacks(Board board, Piece piece, Move move) {
        return switch (piece) {
            case WhitePawn, BlackPawn -> move.fileDifference() == 1
                    && move.to().rankIndex() - move.from().rankIndex() == (piece.isWhite() ? 1 : -1);
            case WhiteKnight, BlackKnight -> move.isLShape();
            case WhiteKing, BlackKing -> move.isSingleStep();
            case WhiteBishop, BlackBishop -> move.isDiagonal() && board.isPathClear(move.from(), move.to());
            case WhiteRook, BlackRook -> move.isStraight() && board.isPathClear(move.from(), move.to());
            case WhiteQueen, BlackQueen -> (move.isStraight() || move.isDiagonal())
                    && board.isPathClear(move.from(), move.to());
        };
    }
}
