package software.ulpgc.chess.frontend.adapter.local;

import software.ulpgc.chess.core.model.GameStatus;
import software.ulpgc.chess.core.model.Move;
import software.ulpgc.chess.core.model.Position;
import software.ulpgc.chess.core.rules.ChessRules;
import software.ulpgc.chess.frontend.application.port.GameService;

import java.util.ArrayList;
import java.util.List;

public final class LocalGameService implements GameService {
    private final ChessRules rules = ChessRules.instance();
    private final List<Position> history = new ArrayList<>();

    public LocalGameService(Position initial) {
        history.add(initial);
    }

    @Override
    public Position position() {
        return history.getLast();
    }

    @Override
    public GameStatus status() {
        return rules.status(position(), history.stream());
    }

    @Override
    public void play(Move move) {
        if (status().finished()) throw new IllegalStateException("La partida ya terminó.");
        history.add(rules.play(position(), move));
    }
}
