package software.ulpgc.chess.core.rules;

import software.ulpgc.chess.core.model.Difficulty;
import software.ulpgc.chess.core.model.Move;
import software.ulpgc.chess.core.model.Position;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** Elige entre las jugadas que ya valida el motor del dominio. */
public final class ComputerOpponent {
    private static final int MATE = 100_000;
    private final ChessRules rules;

    public ComputerOpponent(ChessRules rules) {
        this.rules = rules;
    }

    public Move choose(Position position, Difficulty difficulty) {
        List<Move> moves = rules.legalMoves(position);
        if (moves.isEmpty()) throw new IllegalStateException("La máquina no tiene jugadas legales.");
        if (difficulty == Difficulty.FACIL) {
            return moves.get(ThreadLocalRandom.current().nextInt(moves.size()));
        }

        int depth = difficulty == Difficulty.MEDIA ? 1 : 3;
        Move best = moves.getFirst();
        int bestScore = -MATE - 1;
        for (Move move : ordered(position, moves)) {
            int score = -search(ChessRules.advance(position, move), depth - 1, -MATE - 1, -bestScore, 1);
            if (score > bestScore) {
                best = move;
                bestScore = score;
            }
        }
        return best;
    }

    // Negamax. Cada nodo puntúa desde la perspectiva del color al que le toca jugar.
    private int search(Position position, int depth, int alpha, int beta, int distance) {
        if (depth == 0) {
            return switch (rules.status(position)) {
                case CHECKMATE -> -MATE + distance;
                case STALEMATE, DRAW_MATERIAL, DRAW_75_MOVES -> 0;
                default -> evaluate(position);
            };
        }

        List<Move> moves = rules.legalMoves(position);
        if (moves.isEmpty()) return MoveLegality.inCheck(position.board(), position.turn()) ? -MATE + distance : 0;
        if (DrawRules.seventyFiveMoves(position) || DrawRules.insufficientMaterial(position.board())) return 0;
        int best = -MATE - 1;
        for (Move move : ordered(position, moves)) {
            int score = -search(ChessRules.advance(position, move), depth - 1, -beta, -alpha, distance + 1);
            best = Math.max(best, score);
            alpha = Math.max(alpha, score);
            if (alpha >= beta) break;
        }
        return best;
    }

    private List<Move> ordered(Position position, List<Move> moves) {
        var ordered = new ArrayList<>(moves);
        ordered.sort(Comparator.comparingInt((Move move) -> {
            var captured = position.board().pieces().get(move.to());
            return (captured == null ? 0 : value(captured.symbol())) + (move.promotion() == null ? 0 : 800);
        }).reversed().thenComparing(move -> move.from().value()).thenComparing(move -> move.to().value()));
        return ordered;
    }

    private int evaluate(Position position) {
        int score = 0;
        for (var entry : position.board().pieces().entrySet()) {
            var piece = entry.getValue();
            var square = entry.getKey();
            int center = 14 - Math.abs(7 - 2 * square.fileIndex()) - Math.abs(7 - 2 * square.rankIndex());
            int placement = piece.isKing() ? 0 : center * 3;
            int points = value(piece.symbol()) + placement;
            score += piece.color() == position.turn() ? points : -points;
        }
        return score;
    }

    private int value(char piece) {
        return switch (Character.toUpperCase(piece)) {
            case 'P' -> 100;
            case 'N' -> 320;
            case 'B' -> 330;
            case 'R' -> 500;
            case 'Q' -> 900;
            default -> 0;
        };
    }
}
