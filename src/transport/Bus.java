package transport;

import java.time.Duration;
import java.time.Instant;

/** The latest reported seats for one bus. Seats use F, O, or ? in seat-number order. */
public record Bus(String id, String route, String departure, String seats, long updatedAt) {
    public static final int UPDATE_MINUTES = 5;

    public int freeSeats() {
        return (int) seats.chars().filter(seat -> seat == 'F').count();
    }

    public int occupiedSeats() {
        return (int) seats.chars().filter(seat -> seat == 'O').count();
    }

    public int unreportedSeats() {
        return seats.length() - freeSeats() - occupiedSeats();
    }

    public boolean needsUpdate(Instant now) {
        return updatedAt == 0 || !now.isBefore(nextUpdate());
    }

    public Instant nextUpdate() {
        return Instant.ofEpochMilli(updatedAt).plus(Duration.ofMinutes(UPDATE_MINUTES));
    }

    public Bus withSeats(String newSeats) {
        long timestamp = Math.max(System.currentTimeMillis(), updatedAt + 1);
        return new Bus(id, route, departure, newSeats, timestamp);
    }

    public String toRow() {
        return String.join("\t", id, route, departure, seats, Long.toString(updatedAt));
    }

    public static Bus fromRow(String line) {
        String[] fields = line.split("\t", -1);
        if (fields.length != 5 || !fields[0].matches("[A-Z]{3}-[0-9]{3}")
                || fields[1].isBlank() || !fields[2].matches("(?:[01][0-9]|2[0-3]):[0-5][0-9]")
                || !fields[3].matches("[FO?]{1,60}")) {
            throw new IllegalArgumentException("Invalid bus row.");
        }
        long updated = Long.parseLong(fields[4]);
        if (updated < 0 || (updated == 0 && !fields[3].matches("[?]+"))) {
            throw new IllegalArgumentException("Invalid update timestamp.");
        }
        return new Bus(fields[0], fields[1], fields[2], fields[3], updated);
    }
}
