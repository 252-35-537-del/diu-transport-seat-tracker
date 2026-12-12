package main;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.file.Path;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import transport.SeatClient;
import transport.SeatServer;
import ui.TransportFrame;

public class Main {
    public static void main(String[] args) {
        Path data = Path.of(System.getProperty("diu.transport.data", "data"));
        try {
            if (args.length >= 1 && args[0].equals("--server")) {
                int port = args.length == 2 ? Integer.parseInt(args[1]) : 8080;
                if (args.length > 2 || port < 1 || port > 65535) {
                    throw new IllegalArgumentException("Use --server followed by a port from 1 to 65535.");
                }
                SeatServer server = new SeatServer(new InetSocketAddress(port), data);
                Runtime.getRuntime().addShutdownHook(new Thread(server::close));
                System.out.println("Demo seat server listening on port " + server.port() + ".");
                return;
            }

            URI address;
            if (args.length == 0) {
                SeatServer server = new SeatServer(new InetSocketAddress("127.0.0.1", 0), data);
                Runtime.getRuntime().addShutdownHook(new Thread(server::close));
                address = URI.create("http://127.0.0.1:" + server.port());
            } else if (args.length == 2 && args[0].equals("--connect")) {
                address = URI.create(args[1]);
                if (address.getHost() == null || !"http".equals(address.getScheme())) {
                    throw new IllegalArgumentException("Use --connect with an HTTP address such as http://localhost:8080.");
                }
            } else {
                throw new IllegalArgumentException("Use --server [port], --connect http://host:port, or no arguments.");
            }
            SeatClient client = new SeatClient(address);
            SwingUtilities.invokeLater(() -> {
                try {
                    UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
                } catch (Exception ex) {
                    // Swing's default look and feel is available if this one cannot load.
                }
                new TransportFrame(client).setVisible(true);
            });
        } catch (IOException | IllegalArgumentException ex) {
            if (args.length > 0 && args[0].equals("--server")) {
                System.err.println(ex.getMessage());
                System.exit(1);
            }
            JOptionPane.showMessageDialog(null, ex.getMessage(), "Cannot start seat tracker", JOptionPane.ERROR_MESSAGE);
        }
    }
}
