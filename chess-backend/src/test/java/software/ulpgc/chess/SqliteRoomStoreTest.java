package software.ulpgc.chess;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import software.ulpgc.chess.backend.adapter.out.persistence.LegacyRoomImporter;
import software.ulpgc.chess.backend.adapter.out.persistence.SqliteRoomStore;
import software.ulpgc.chess.backend.application.service.RoomService;
import software.ulpgc.chess.core.model.Move;
import software.ulpgc.chess.core.rules.ChessRules;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.time.Clock;

import static org.junit.jupiter.api.Assertions.*;

final class SqliteRoomStoreTest {
    @TempDir Path directory;

    @Test
    void importsWithoutOverwritingLaterMoves() throws Exception {
        Path original = directory.resolve("ABC00001.txt");
        Files.writeString(original, """
                CHESS-ROOM-1\tABC00001\t2026-01-01T10:00:00Z
                WHITE\t00000000-0000-0000-0000-000000000001\tLucía
                BLACK\t00000000-0000-0000-0000-000000000002\tMateo
                MOVE\te2\te4\t2026-01-01T10:00:01Z
                """);
        String text = Files.readString(original);
        Path file = directory.resolve("chess.db");
        var store = new SqliteRoomStore(file);
        assertEquals(1, LegacyRoomImporter.importFrom(directory, store));
        var existing = store.find("ABC00001").orElseThrow();
        var service = new RoomService(store, ChessRules.instance(), Clock.systemUTC());
        service.play(existing.code(), existing.black().session(), 1, Move.parse("e7", "e5"));

        var reopened = new SqliteRoomStore(file);
        assertEquals(0, LegacyRoomImporter.importFrom(directory, reopened));
        var restored = reopened.find(existing.code()).orElseThrow();
        assertEquals(2, restored.history().size());
        assertEquals(existing.white(), restored.white());
        assertEquals(existing.black(), restored.black());
        assertEquals(text, Files.readString(original));
    }

    @Test
    void rollsBackWhenSavingTheNewHistoryFails() throws Exception {
        Path file = directory.resolve("chess.db");
        var store = new SqliteRoomStore(file);
        var service = new RoomService(store, ChessRules.instance(), Clock.systemUTC());
        var white = service.create("A");
        String code = white.view().room().code();
        var black = service.join(code, "B");
        service.play(code, white.session(), 0, Move.parse("e2", "e4"));
        var before = store.find(code).orElseThrow();

        try (var connection = DriverManager.getConnection("jdbc:sqlite:" + file);
             var statement = connection.createStatement()) {
            statement.executeUpdate("""
                    CREATE TRIGGER reject_second_move BEFORE INSERT ON moves
                    WHEN NEW.ply = 2 BEGIN
                        SELECT RAISE(ABORT, 'trigger de prueba');
                    END
                    """);
        }

        assertThrows(IllegalStateException.class,
                () -> service.play(code, black.session(), 1, Move.parse("e7", "e5")));
        assertEquals(before, store.find(code).orElseThrow());
    }
}
