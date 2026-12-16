package software.ulpgc.chess.core.model;

import software.ulpgc.chess.core.model.board.Square;

import java.util.Objects;

public record Move(Square from, Square to, Promotion promotion) {
    public Move {
        Objects.requireNonNull(from);
        Objects.requireNonNull(to);
    }

    public Move(Square from, Square to) {
        this(from, to, null);
    }

    public static Move parse(String from, String to) {
        return parse(from, to, null);
    }

    public static Move parse(String from, String to, String promotion) {
        return new Move(Square.of(from), Square.of(to), Promotion.parse(promotion));
    }

    public int fileDifference() {
        return Math.abs(to.fileIndex() - from.fileIndex());
    }

    public int rankDifference() {
        return Math.abs(to.rankIndex() - from.rankIndex());
    }

    public boolean isStraight() {
        return !from.equals(to) && (fileDifference() == 0 || rankDifference() == 0);
    }

    public boolean isDiagonal() {
        return fileDifference() > 0 && fileDifference() == rankDifference();
    }

    public boolean isSingleStep() {
        return Math.max(fileDifference(), rankDifference()) == 1;
    }

    public boolean isLShape() {
        return fileDifference() * rankDifference() == 2;
    }

    public boolean isCastlingStep() {
        return rankDifference() == 0 && fileDifference() == 2;
    }

    public enum Promotion {
        Q, R, B, N;

        private static Promotion parse(String value) {
            if (value == null || value.isEmpty()) return null;
            try {
                return Promotion.valueOf(value);
            } catch (IllegalArgumentException error) {
                throw new IllegalArgumentException("La promoción debe ser a dama, torre, alfil o caballo.");
            }
        }
    }
}
