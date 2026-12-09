package software.ulpgc.chess.launcher;

import com.sun.net.httpserver.HttpServer;
import software.ulpgc.chess.backend.config.BackendMain;
import software.ulpgc.chess.frontend.config.FrontendMain;
import software.ulpgc.chess.core.model.Position;
import software.ulpgc.chess.core.notation.FenDeserializer;
import software.ulpgc.chess.frontend.adapter.local.LocalGameService;
import software.ulpgc.chess.frontend.ui.console.ConsoleGame;

import java.io.IOException;
import java.util.Scanner;

public final class StudioMain {
    private StudioMain() {}

    public static void main(String[] args) throws IOException {
        if (args.length > 0) {
            runConsole(args);
            return;
        }
        BackendMain.Running backend = BackendMain.start();
        HttpServer frontend;
        try {
            frontend = FrontendMain.start();
        } catch (IOException | RuntimeException error) {
            backend.close();
            throw error;
        }

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            frontend.stop(0);
            backend.close();
        }, "chess-studio-shutdown"));
    }

    private static void runConsole(String[] args) {
        if (!args[0].equals("--console") || args.length > 2) {
            throw new IllegalArgumentException("Uso: StudioMain [--console [FEN]]");
        }
        Position position = args.length == 2 ? new FenDeserializer().deserialize(args[1]) : Position.initial();
        try (Scanner input = new Scanner(System.in)) {
            new ConsoleGame(new LocalGameService(position)).run(input, System.out);
        }
    }
}
