package software.ulpgc.chess.core.model;

import software.ulpgc.chess.core.model.board.Color;
import software.ulpgc.chess.core.model.board.Piece;
import software.ulpgc.chess.core.model.board.Square;

import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;

public record Position(Board board, Color turn, Set<Castling> castling,
                       Square enPassant, int halfmoves) {
    public Position {
        castling = Set.copyOf(castling);
        if (enPassant != null) validateEnPassant(board, turn, enPassant);
    }

    // El último avance doble deja libre tanto la casilla de origen como la de paso.
    private static void validateEnPassant(Board board, Color turn, Square target) {
        int forward = turn == Color.White ? 1 : -1;
        int rank = turn == Color.White ? 5 : 2;
        Square pawn = Square.of(target.fileIndex(), rank - forward);
        Square origin = Square.of(target.fileIndex(), rank + forward);
        if (target.rankIndex() != rank || board.pieceAt(target).isPresent()
                || board.pieces().get(pawn) != Piece.of(turn.opposite(), 'P')
                || board.pieceAt(origin).isPresent()) {
            throw new IllegalArgumentException("casilla de captura al paso inconsistente");
        }
    }

    public static Position initial() {
        return new Position(Board.startingPosition(), Color.White,
                EnumSet.allOf(Castling.class), null, 0);
    }

    public Optional<Castling> castlingTo(Square destination) {
        return castling.stream()
                .filter(right -> right.color() == turn && right.kingDestination().equals(destination))
                .findFirst();
    }

    public enum Castling {
        WHITE_SHORT(Color.White, 7), WHITE_LONG(Color.White, 0),
        BLACK_SHORT(Color.Black, 7), BLACK_LONG(Color.Black, 0);

        private final Color color;
        private final int rookFile;

        Castling(Color color, int rookFile) {
            this.color = color;
            this.rookFile = rookFile;
        }

        public Color color() {
            return color;
        }

        public Square kingHome() {
            return Square.of(4, rookHome().rankIndex());
        }

        public boolean hasStartingPieces(Board board) {
            return board.pieces().get(kingHome()) == Piece.of(color, 'K')
                    && board.pieces().get(rookHome()) == Piece.of(color, 'R');
        }

        public Square rookHome() {
            return Square.of(rookFile, color == Color.White ? 0 : 7);
        }

        public Square rookDestination() {
            return Square.of(rookFile == 7 ? 5 : 3, rookHome().rankIndex());
        }

        public Square kingDestination() {
            return Square.of(rookFile == 7 ? 6 : 2, rookHome().rankIndex());
        }
    }
}
