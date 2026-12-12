package transport;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;

public final class SeatClient {
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
    private final URI server;

    public SeatClient(URI server) {
        this.server = server;
    }

    public List<Bus> buses() throws IOException, InterruptedException {
        return call("/buses", null).lines().map(Bus::fromRow).toList();
    }

    public Bus login(String id, String pin) throws IOException, InterruptedException {
        return Bus.fromRow(call("/login", String.join("\t", id, pin)));
    }

    public Bus update(Bus bus, String pin, String seats) throws IOException, InterruptedException {
        return Bus.fromRow(call("/update",
                String.join("\t", bus.id(), pin, Long.toString(bus.updatedAt()), seats)));
    }

    private String call(String path, String body) throws IOException, InterruptedException {
        HttpRequest.Builder request = HttpRequest.newBuilder(server.resolve(path)).timeout(Duration.ofSeconds(5));
        if (body != null) {
            request.POST(HttpRequest.BodyPublishers.ofString(body));
        }
        HttpResponse<String> response;
        try {
            response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
        } catch (IOException ex) {
            throw new IOException("Cannot reach the seat server. Check the connection and try again.", ex);
        }
        if (response.statusCode() != 200) {
            throw new IOException(response.body());
        }
        return response.body();
    }
}
