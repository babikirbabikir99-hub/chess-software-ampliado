package software.ulpgc.chess.core.rules;

import org.junit.jupiter.api.Test;
import software.ulpgc.chess.core.model.Difficulty;
import software.ulpgc.chess.core.model.GameStatus;
import software.ulpgc.chess.core.model.Position;
import software.ulpgc.chess.core.notation.FenDeserializer;

import static org.junit.jupiter.api.Assertions.*;

final class ComputerOpponentTest {
    private final ChessRules rules = ChessRules.instance();
    private final ComputerOpponent computer = new ComputerOpponent(rules);

    @Test void everyLevelChoosesALegalMove() {
        var initial = Position.initial();
        for (Difficulty difficulty : Difficulty.values()) {
            var move = computer.choose(initial, difficulty);
            assertDoesNotThrow(() -> rules.play(initial, move));
        }
    }

    @Test void hardLevelFindsMateInOne() {
        var position = new FenDeserializer().deserialize("7k/5Q2/6K1/8/8/8/8/8 w - - 0 1");
        var move = computer.choose(position, Difficulty.DIFICIL);
        assertEquals(GameStatus.CHECKMATE, rules.status(rules.play(position, move)));
    }
}
