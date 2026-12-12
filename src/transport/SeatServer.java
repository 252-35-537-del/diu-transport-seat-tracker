package transport;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class SeatServer implements AutoCloseable {
    private final HttpServer server;
    private final Path file;
    private List<Bus> buses;

    public SeatServer(InetSocketAddress address, Path dataDirectory) throws IOException {
        Files.createDirectories(dataDirectory);
        file = dataDirectory.resolve("bus-seats.tsv").toAbsolutePath();
        try {
            buses = Files.exists(file) ? Files.readAllLines(file).stream().map(Bus::fromRow).toList()
                    : demoFleet();
        } catch (IllegalArgumentException ex) {
            throw new IOException("Check the bus records in " + file.getFileName() + ".", ex);
        }
        server = HttpServer.create(address, 0);
        server.createContext("/buses", exchange -> respond(exchange, "GET", this::list));
        server.createContext("/login", exchange -> respond(exchange, "POST", this::login));
        server.createContext("/update", exchange -> respond(exchange, "POST", this::update));
        server.start();
    }

    public int port() {
        return server.getAddress().getPort();
    }

    private synchronized String list(String body) {
        return String.join("\n", buses.stream().map(Bus::toRow).toList());
    }

    private synchronized String login(String body) throws RequestError {
        String[] fields = fields(body, 2);
        return authorizedBus(fields[0], fields[1]).toRow();
    }

    private synchronized String update(String body) throws IOException, RequestError {
        String[] fields = fields(body, 4);
        Bus bus = authorizedBus(fields[0], fields[1]);
        if (!fields[2].equals(Long.toString(bus.updatedAt()))) {
            throw new RequestError(409, "Another admin already updated this bus. Sign in again for the latest map.");
        }
        if (fields[3].length() != bus.seats().length() || !fields[3].matches("[FO?]+")) {
            throw new RequestError(400, "The seat map is invalid.");
        }
        if (fields[3].matches("[?]+")) {
            throw new RequestError(400, "Report the status of at least one seat.");
        }
        Bus updated = bus.withSeats(fields[3]);
        List<Bus> revised = new ArrayList<>(buses);
        revised.set(buses.indexOf(bus), updated);
        save(revised);
        buses = revised;
        return updated.toRow();
    }

    private Bus authorizedBus(String id, String pin) throws RequestError {
        for (Bus bus : buses) {
            if (bus.id().equals(id) && pin.equals("4" + bus.id().substring(4))) {
                return bus;
            }
        }
        throw new RequestError(403, "The PIN does not match this bus.");
    }

    private static String[] fields(String body, int count) throws RequestError {
        String[] fields = body.split("\t", -1);
        if (fields.length != count) {
            throw new RequestError(400, "The request is incomplete.");
        }
        return fields;
    }

    private static void respond(HttpExchange exchange, String method, Action action) throws IOException {
        try (exchange) {
            int status = 200;
            String message;
            try {
                if (!method.equals(exchange.getRequestMethod())) {
                    throw new RequestError(405, "Request method not supported.");
                }
                byte[] input = exchange.getRequestBody().readNBytes(4097);
                if (input.length > 4096) {
                    throw new RequestError(413, "The request is too large.");
                }
                message = action.run(new String(input, StandardCharsets.UTF_8));
            } catch (RequestError ex) {
                status = ex.status;
                message = ex.getMessage();
            } catch (IOException ex) {
                status = 500;
                message = "The server could not save the seat report. Try again.";
            }
            byte[] bytes = message.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
            exchange.getResponseHeaders().set("Cache-Control", "no-store");
            exchange.sendResponseHeaders(status, bytes.length);
            try (OutputStream output = exchange.getResponseBody()) {
                output.write(bytes);
            }
        }
    }

    private void save(List<Bus> revised) throws IOException {
        Path temporary = Files.createTempFile(file.getParent(), "seat-update-", ".tmp");
        try {
            Files.write(temporary, revised.stream().map(Bus::toRow).toList());
            try {
                Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static List<Bus> demoFleet() {
        List<Bus> fleet = new ArrayList<>();
        addRoute(fleet, "Mirpur", "MIR", 101, 8);
        addRoute(fleet, "Dhanmondi", "DHA", 201, 2);
        addRoute(fleet, "Uttara", "UTT", 301, 2);
        addRoute(fleet, "Savar", "SAV", 401, 2);
        return fleet;
    }

    private static void addRoute(List<Bus> fleet, String route, String prefix, int first, int count) {
        for (int i = 0; i < count; i++) {
            String departure = String.format(Locale.ROOT, "16:%02d", i * 5);
            fleet.add(new Bus(prefix + "-" + (first + i), route, departure, "?".repeat(24), 0));
        }
    }

    @Override
    public void close() {
        server.stop(0);
    }

    @FunctionalInterface
    private interface Action {
        String run(String body) throws IOException, RequestError;
    }

    private static class RequestError extends Exception {
        private static final long serialVersionUID = 1L;
        private final int status;

        RequestError(int status, String message) {
            super(message);
            this.status = status;
        }
    }
}
