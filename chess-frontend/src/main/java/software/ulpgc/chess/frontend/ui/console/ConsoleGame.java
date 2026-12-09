package software.ulpgc.chess.frontend.ui.console;

import software.ulpgc.chess.core.model.Board;
import software.ulpgc.chess.core.model.Move;
import software.ulpgc.chess.core.model.board.Square;
import software.ulpgc.chess.frontend.application.port.GameService;

import java.io.PrintStream;
import java.util.Locale;
import java.util.Map;
import java.util.Scanner;

public final class ConsoleGame {
    private static final String HELP = "Usa origen destino y, para promover, Q, R, B o N.";
    private static final Map<String, Command> COMMANDS = Map.of(
            "ayuda", (game, output) -> { output.println(HELP); return true; },
            "salir", (game, output) -> false);
    private final GameService game;

    public ConsoleGame(GameService game) {
        this.game = game;
    }

    public void run(Scanner input, PrintStream output) {
        while (true) {
            printBoard(game.position().board(), output);
            var status = game.status();
            output.printf("%s · %s%n", game.position().turn(), status);
            if (status.finished()) return;

            output.println("Indica origen y destino, por ejemplo e2 e4. Comandos disponibles: ayuda, salir.");
            if (!input.hasNextLine()) return;
            try {
                if (!commandFor(input.nextLine().strip()).execute(game, output)) return;
            } catch (IllegalArgumentException | IllegalStateException error) {
                output.println(error.getMessage());
            }
        }
    }

    private Command commandFor(String line) {
        Command named = COMMANDS.get(line.toLowerCase(Locale.ROOT));
        if (named != null) return named;
        String[] fields = line.split("\\s+");
        if (fields.length < 2 || fields.length > 3) throw new IllegalArgumentException(HELP);
        return new Play(Move.parse(fields[0], fields[1], fields.length == 3 ? fields[2] : null));
    }

    @FunctionalInterface
    private interface Command {
        boolean execute(GameService game, PrintStream output);
    }

    private record Play(Move move) implements Command {
        @Override public boolean execute(GameService game, PrintStream output) {
            game.play(move);
            return true;
        }
    }

    private void printBoard(Board board, PrintStream output) {
        for (int rank = 7; rank >= 0; rank--) {
            output.print((rank + 1) + " ");
            for (int file = 0; file < 8; file++) {
                char symbol = board.pieceAt(Square.of(file, rank)).map(piece -> piece.symbol()).orElse('.');
                output.print(symbol + " ");
            }
            output.println();
        }
        output.println("  a b c d e f g h");
    }
}
