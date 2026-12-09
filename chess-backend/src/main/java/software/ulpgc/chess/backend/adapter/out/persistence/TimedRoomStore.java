package software.ulpgc.chess.backend.adapter.out.persistence;

import software.ulpgc.chess.backend.application.port.out.RoomStore;
import software.ulpgc.chess.backend.domain.Room;

import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/** Decorator que añade medición sin cambiar los datos ni los errores del almacenamiento. */
public final class TimedRoomStore implements RoomStore {
    private static final System.Logger LOGGER = System.getLogger(TimedRoomStore.class.getName());
    private final RoomStore delegate;

    public TimedRoomStore(RoomStore delegate) {
        this.delegate = delegate;
    }

    @Override public Optional<Room> find(String code) {
        return timed("Consultar sala", () -> delegate.find(code));
    }

    @Override public void save(Room room) {
        timed("Guardar sala", () -> {
            delegate.save(room);
            return null;
        });
    }

    private <T> T timed(String operation, Supplier<T> action) {
        long start = System.nanoTime();
        try {
            return action.get();
        } finally {
            long micros = TimeUnit.NANOSECONDS.toMicros(System.nanoTime() - start);
            LOGGER.log(System.Logger.Level.INFO, "{0} en {1} µs", operation, micros);
        }
    }
}
