package software.ulpgc.chess;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import software.ulpgc.chess.backend.adapter.out.persistence.SqliteRoomStore;
import software.ulpgc.chess.backend.application.service.RoomException;
import software.ulpgc.chess.backend.application.service.RoomService;
import software.ulpgc.chess.core.model.Difficulty;
import software.ulpgc.chess.core.model.GameStatus;
import software.ulpgc.chess.core.model.Move;
import software.ulpgc.chess.core.model.board.Color;
import software.ulpgc.chess.core.rules.ChessRules;

import java.nio.file.Path;
import java.sql.DriverManager;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.*;

final class RoomOptionsTest {
    @TempDir Path directory;

    @Test void countdownStartsOnJoinAndExpiresAfterRestart() throws Exception {
        var clock = new TestClock();
        var service = open(clock);
        var white = service.create("A", null, 1);
        String code = white.view().room().code();

        clock.advance(300);
        var waiting = service.read(code);
        assertEquals(GameStatus.WAITING, waiting.status());
        assertEquals(60_000, waiting.room().clock().remaining(Color.White, Color.White, clock.instant()));

        var black = service.join(code, "B");
        clock.advance(12);
        var played = service.play(code, white.session(), 0, Move.parse("e2", "e4"));
        assertEquals(48_000, played.room().clock().whiteMillis());
        assertEquals(60_000, played.room().clock().blackMillis());

        clock.advance(60);
        var reopened = open(clock);
        var expired = reopened.read(code);
        assertEquals(GameStatus.TIMEOUT, expired.status());
        assertEquals(Color.Black, expired.room().turn());
        assertEquals(0, expired.room().clock().remaining(Color.Black, Color.Black, clock.instant()));
        assertThrows(RoomException.class, () -> reopened.play(code, black.session(), 1, Move.parse("e7", "e5")));
        assertEquals(1, reopened.read(code).room().history().size());
    }

    @Test void machineRepliesAndItsDifficultySurvivesRestart() throws Exception {
        var clock = new TestClock();
        var service = open(clock);
        var white = service.create("A", Difficulty.MEDIA, 3);
        String code = white.view().room().code();
        assertEquals(GameStatus.PLAYING, white.view().status());
        assertThrows(RoomException.class, () -> service.join(code, "Intruso"));

        clock.advance(3);
        var played = service.play(code, white.session(), 0, Move.parse("e2", "e4")).room();
        assertEquals(2, played.history().size());
        assertEquals(Color.White, played.turn());
        assertEquals(177_000, played.clock().whiteMillis());
        assertEquals(Difficulty.MEDIA, open(clock).read(code).room().difficulty());
        assertEquals(played, open(clock).read(code).room());
    }

    @Test void opensExistingDatabaseWithoutTheOptionsTable() throws Exception {
        var clock = new TestClock();
        var service = open(clock);
        var white = service.create("A");
        String code = white.view().room().code();
        service.join(code, "B");
        try (var connection = DriverManager.getConnection("jdbc:sqlite:" + directory.resolve("chess.db"));
             var sql = connection.createStatement()) {
            sql.executeUpdate("DROP TABLE room_options");
        }
        clock.advance(10_000);
        var reopened = open(clock);
        assertNull(reopened.read(code).room().clock());
        assertEquals(GameStatus.PLAYING, reopened.read(code).status());
        assertThrows(IllegalArgumentException.class, () -> service.create("A", null, 2));
    }

    private RoomService open(Clock clock) throws Exception {
        return new RoomService(new SqliteRoomStore(directory.resolve("chess.db")), ChessRules.instance(), clock);
    }

    private static final class TestClock extends Clock {
        private Instant now = Instant.parse("2026-01-01T10:00:00Z");
        void advance(long seconds) { now = now.plusSeconds(seconds); }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return Clock.fixed(now, zone); }
        @Override public Instant instant() { return now; }
    }
}
