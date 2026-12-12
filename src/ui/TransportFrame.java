package ui;

import java.awt.*;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import transport.Bus;
import transport.SeatClient;

public final class TransportFrame extends JFrame {
    private static final long serialVersionUID = 1L;
    private static final Color NAVY = new Color(22, 41, 62);
    private static final Color TEAL = new Color(13, 100, 91);
    private static final Color INK = new Color(28, 50, 69);
    private static final Color MUTED = new Color(70, 91, 106);
    private static final Color LIGHT = new Color(242, 247, 248);
    private static final Color FREE = new Color(211, 242, 226);
    private static final Color OCCUPIED = new Color(251, 226, 212);
    private static final Color UNKNOWN = new Color(231, 237, 243);
    private static final String ALL_ROUTES = "All routes";
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("h:mm:ss a")
            .withZone(ZoneId.of("Asia/Dhaka"));

    private final SeatClient client;
    private final JComboBox<String> routes = new JComboBox<>();
    private final JCheckBox freeOnly = new JCheckBox("Recent reports with free seats");
    private final JButton refresh = new JButton("Refresh");
    private final JLabel studentStatus = new JLabel("Connecting to the seat server...");
    private final JLabel mapTitle = new JLabel("Select a bus to view its seats");
    private final JPanel studentMap = new JPanel(new GridLayout(0, 4, 6, 6));
    private final DefaultTableModel tableModel = new DefaultTableModel(
            new String[] { "Bus", "Route", "Departure", "Free / Seats", "Last reported", "Status" }, 0) {
        private static final long serialVersionUID = 1L;
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final JTable table = new JTable(tableModel);
    private List<Bus> buses = List.of();
    private List<Bus> visibleBuses = List.of();
    private boolean refreshing;
    private boolean rebuilding;

    private final JComboBox<String> adminBuses = new JComboBox<>();
    private final JPasswordField pinField = new JPasswordField(8);
    private final JButton signIn = new JButton("Sign In");
    private final JButton signOut = new JButton("Sign Out");
    private final JButton publish = new JButton("Publish Seat Report");
    private final JButton markFree = new JButton("Mark Unreported Seats Free");
    private final JLabel adminStatus = new JLabel("Sign in to report seats for your assigned bus.");
    private final JLabel deadline = new JLabel("Each bus should report its seats every five minutes.");
    private final JPanel adminMap = new JPanel(new GridLayout(0, 4, 6, 6));
    private final List<JButton> seatButtons = new ArrayList<>();
    private Bus assignedBus;
    private String adminPin;
    private char[] draft;
    private boolean adminBusy;
    private final Timer refreshTimer = new Timer(5000, event -> refreshBuses());
    private final Timer deadlineTimer = new Timer(1000, event -> updateDeadline());

    public TransportFrame(SeatClient client) {
        super("DIU Transport Seat Tracker");
        this.client = client;
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(1150, 710);
        setMinimumSize(new Dimension(1000, 650));
        setLocationRelativeTo(null);

        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(NAVY);
        header.setBorder(BorderFactory.createEmptyBorder(18, 22, 17, 22));
        JLabel title = heading("DIU Transport Seat Tracker", 26);
        title.setForeground(Color.WHITE);
        JLabel subtitle = new JLabel("Classroom demo  /  Sample campus departure board");
        subtitle.setForeground(new Color(203, 225, 231));
        header.add(title, BorderLayout.NORTH);
        header.add(subtitle, BorderLayout.SOUTH);
        add(header, BorderLayout.NORTH);

        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Students", studentPanel());
        tabs.addTab("Bus Admin", adminPanel());
        add(tabs, BorderLayout.CENTER);
        routes.addActionListener(event -> rebuildTable());
        freeOnly.addActionListener(event -> rebuildTable());
        refresh.addActionListener(event -> refreshBuses());
        signIn.addActionListener(event -> signIn());
        pinField.addActionListener(event -> signIn());
        signOut.addActionListener(event -> endSession());
        publish.addActionListener(event -> publish());
        markFree.addActionListener(event -> {
            for (int i = 0; i < draft.length; i++) {
                if (draft[i] == '?') {
                    draft[i] = 'F';
                    styleSeat(seatButtons.get(i), i, 'F');
                }
            }
        });
        startRefresh();
        updateAdminControls();
    }

    private JPanel studentPanel() {
        JPanel filters = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        filters.setOpaque(false);
        filters.add(new JLabel("Route"));
        filters.add(routes);
        filters.add(freeOnly);
        filters.add(refresh);

        table.setRowHeight(29);
        table.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setFillsViewportHeight(true);
        table.getSelectionModel().addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting() && !rebuilding) {
                showSelectedBus();
            }
        });
        int[] widths = { 70, 90, 55, 74, 100, 115 };
        for (int i = 0; i < widths.length; i++) {
            table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        }

        JScrollPane rows = new JScrollPane(table);
        JPanel floor = mapPanel(mapTitle, studentMap);
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, rows, floor);
        split.setBorder(null);
        split.setResizeWeight(0.61);
        split.setDividerLocation(648);
        return page(filters, split, studentStatus);
    }

    private JPanel adminPanel() {
        JPanel form = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        form.setOpaque(false);
        form.add(new JLabel("Assigned bus"));
        form.add(adminBuses);
        form.add(new JLabel("Bus PIN"));
        form.add(pinField);
        form.add(signIn);
        form.add(signOut);

        JPanel editor = mapPanel(heading("Seat Report", 17), adminMap);
        JPanel instructions = new JPanel(new BorderLayout(6, 6));
        instructions.setOpaque(false);
        instructions.add(deadline, BorderLayout.NORTH);
        instructions.add(new JLabel("Click a seat to mark it occupied or free. Check the bus before publishing."),
                BorderLayout.SOUTH);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        actions.setOpaque(false);
        actions.add(markFree);
        actions.add(publish);
        JPanel center = new JPanel(new BorderLayout(10, 10));
        center.setOpaque(false);
        center.add(instructions, BorderLayout.NORTH);
        center.add(editor, BorderLayout.CENTER);
        center.add(actions, BorderLayout.SOUTH);
        return page(form, center, adminStatus);
    }

    private void startRefresh() {
        refreshBuses();
        refreshTimer.start();
        deadlineTimer.start();
    }

    private void refreshBuses() {
        if (refreshing) {
            return;
        }
        refreshing = true;
        refresh.setEnabled(false);
        request(client::buses, incoming -> {
            rebuilding = true;
            if (!buses.stream().map(Bus::id).toList().equals(incoming.stream().map(Bus::id).toList())) {
                loadFilters(incoming);
            }
            rebuilding = false;
            buses = incoming;
            rebuildTable();
        }, message -> {
            rebuildTable();
            studentStatus.setText("Showing the last loaded reports. " + message);
        }, () -> {
            refreshing = false;
            refresh.setEnabled(true);
        });
    }

    private void loadFilters(List<Bus> incoming) {
        Object route = routes.getSelectedItem();
        Object bus = adminBuses.getSelectedItem();
        routes.removeAllItems();
        routes.addItem(ALL_ROUTES);
        incoming.stream().map(Bus::route).distinct().sorted().forEach(routes::addItem);
        if (route != null) {
            routes.setSelectedItem(route);
        }
        adminBuses.removeAllItems();
        for (Bus row : incoming) {
            adminBuses.addItem(row.id());
        }
        if (bus != null) {
            adminBuses.setSelectedItem(bus);
        }
        updateAdminControls();
    }

    private void rebuildTable() {
        if (rebuilding) {
            return;
        }
        rebuilding = true;
        Bus selected = selectedBus();
        Object route = routes.getSelectedItem();
        Instant now = Instant.now();
        visibleBuses = buses.stream()
                .filter(bus -> ALL_ROUTES.equals(route) || bus.route().equals(route))
                .filter(bus -> !freeOnly.isSelected() || (bus.freeSeats() > 0 && !bus.needsUpdate(now)))
                .sorted(Comparator.comparing((Bus bus) -> bus.needsUpdate(now))
                        .thenComparing(Comparator.comparingInt(Bus::freeSeats).reversed())
                        .thenComparing(Bus::departure).thenComparing(Bus::id))
                .toList();
        tableModel.setRowCount(0);
        int nextSelection = 0;
        for (int i = 0; i < visibleBuses.size(); i++) {
            Bus bus = visibleBuses.get(i);
            if (selected != null && bus.id().equals(selected.id())) {
                nextSelection = i;
            }
            String status = bus.updatedAt() == 0 ? "Unreported"
                    : bus.needsUpdate(now) ? "Update overdue" : "Recent report";
            String availability = bus.updatedAt() == 0 ? "— / " + bus.seats().length()
                    : bus.freeSeats() + " / " + bus.seats().length();
            tableModel.addRow(new Object[] { bus.id(), bus.route(), bus.departure(), availability,
                    bus.updatedAt() == 0 ? "—" : time(bus), status });
        }
        if (!visibleBuses.isEmpty()) {
            table.setRowSelectionInterval(nextSelection, nextSelection);
        }
        rebuilding = false;
        showSelectedBus();
        studentStatus.setText(visibleBuses.size() + " buses shown. Refreshes every 5 seconds."
                + " Reports 5 minutes old are marked overdue.");
    }

    private Bus selectedBus() {
        int row = table.getSelectedRow();
        return row < 0 || row >= visibleBuses.size() ? null : visibleBuses.get(row);
    }

    private void showSelectedBus() {
        Bus bus = selectedBus();
        studentMap.removeAll();
        if (bus == null) {
            mapTitle.setText("No seats to display");
        } else {
            mapTitle.setText(bus.id() + "  /  " + bus.route());
            for (int i = 0; i < bus.seats().length(); i++) {
                JLabel seat = new JLabel("", SwingConstants.CENTER);
                seat.setOpaque(true);
                seat.setBorder(BorderFactory.createEmptyBorder(7, 6, 7, 6));
                styleSeat(seat, i, bus.seats().charAt(i));
                studentMap.add(seat);
            }
        }
        studentMap.revalidate();
        studentMap.repaint();
    }

    private void signIn() {
        if (adminBusy || assignedBus != null || adminBuses.getSelectedItem() == null) {
            return;
        }
        String id = (String) adminBuses.getSelectedItem();
        char[] entered = pinField.getPassword();
        String pin = new String(entered);
        java.util.Arrays.fill(entered, '\0');
        pinField.setText("");
        if (!pin.matches("[0-9]{4}")) {
            adminStatus.setText("Enter the four-digit PIN for the assigned bus.");
            return;
        }
        adminBusy = true;
        updateAdminControls();
        request(() -> client.login(id, pin), loggedIn -> {
            assignedBus = loggedIn;
            adminPin = pin;
            draft = loggedIn.seats().toCharArray();
            buildAdminMap();
            adminStatus.setText("Signed in for " + loggedIn.id() + " on the " + loggedIn.route() + " route.");
        }, adminStatus::setText, this::finishAdminAction);
    }

    private void publish() {
        if (assignedBus == null || adminBusy) {
            return;
        }
        Bus original = assignedBus;
        String currentPin = adminPin;
        String seats = new String(draft);
        adminBusy = true;
        updateAdminControls();
        request(() -> client.update(original, currentPin, seats), saved -> {
            assignedBus = saved;
            adminStatus.setText("Published at " + time(saved) + ". " + saved.freeSeats() + " seats reported free.");
            refreshBuses();
        }, adminStatus::setText, this::finishAdminAction);
    }

    private void buildAdminMap() {
        adminMap.removeAll();
        seatButtons.clear();
        if (draft != null) {
            for (int i = 0; i < draft.length; i++) {
                int index = i;
                JButton seat = new JButton() {
                    private static final long serialVersionUID = 1L;

                    @Override
                    protected void paintComponent(Graphics graphics) {
                        graphics.setColor(getBackground());
                        graphics.fillRect(0, 0, getWidth(), getHeight());
                        super.paintComponent(graphics);
                    }
                };
                seat.setOpaque(true);
                seat.setContentAreaFilled(false);
                styleSeat(seat, index, draft[index]);
                seat.addActionListener(event -> {
                    draft[index] = draft[index] == 'O' ? 'F' : 'O';
                    styleSeat(seat, index, draft[index]);
                });
                seatButtons.add(seat);
                adminMap.add(seat);
            }
        }
        adminMap.revalidate();
        adminMap.repaint();
    }

    private void endSession() {
        assignedBus = null;
        adminPin = null;
        draft = null;
        buildAdminMap();
        updateAdminControls();
        adminStatus.setText("Signed out. Sign in to report seats for your assigned bus.");
    }

    private void finishAdminAction() {
        adminBusy = false;
        updateAdminControls();
    }

    private void updateAdminControls() {
        boolean editing = assignedBus != null;
        adminBuses.setEnabled(!editing && !adminBusy);
        pinField.setEnabled(!editing && !adminBusy);
        signIn.setEnabled(!editing && !adminBusy && adminBuses.getItemCount() > 0);
        signOut.setEnabled(editing && !adminBusy);
        publish.setEnabled(editing && !adminBusy);
        markFree.setEnabled(editing && !adminBusy);
        for (JButton button : seatButtons) {
            button.setEnabled(!adminBusy);
        }
        updateDeadline();
    }

    private void updateDeadline() {
        if (assignedBus == null) {
            deadline.setText("Each bus should report its seats every five minutes.");
        } else if (assignedBus.updatedAt() == 0) {
            deadline.setText("First seat report due for " + assignedBus.id() + ".");
        } else {
            long seconds = Duration.between(Instant.now(), assignedBus.nextUpdate()).toSeconds();
            deadline.setText(seconds <= 0 ? "Update due for " + assignedBus.id() + "."
                    : String.format("Next update for %s in %d:%02d", assignedBus.id(), seconds / 60, seconds % 60));
        }
    }

    private static <T> void request(Callable<T> task, Consumer<T> success, Consumer<String> error, Runnable finish) {
        new SwingWorker<T, Void>() {
            @Override
            protected T doInBackground() throws Exception {
                return task.call();
            }

            @Override
            protected void done() {
                try {
                    success.accept(get());
                } catch (InterruptedException ex) {
                    error.accept("The request was interrupted. Try again.");
                } catch (ExecutionException ex) {
                    error.accept(ex.getCause().getMessage());
                } finally {
                    finish.run();
                }
            }
        }.execute();
    }

    private static JPanel page(JComponent controls, JComponent content, JLabel status) {
        JPanel panel = new JPanel(new BorderLayout(12, 13));
        panel.setBorder(BorderFactory.createEmptyBorder(15, 18, 14, 18));
        panel.setBackground(LIGHT);
        status.setForeground(MUTED);
        panel.add(controls, BorderLayout.NORTH);
        panel.add(content, BorderLayout.CENTER);
        panel.add(status, BorderLayout.SOUTH);
        return panel;
    }

    private static JPanel mapPanel(JLabel title, JPanel seats) {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setBackground(Color.WHITE);
        panel.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        title.setFont(title.getFont().deriveFont(Font.BOLD, 17f));
        title.setForeground(TEAL);
        JPanel board = new JPanel(new BorderLayout());
        board.setOpaque(false);
        seats.setOpaque(false);
        board.add(seats, BorderLayout.NORTH);
        JLabel legend = new JLabel("F Free      O Occupied      ? Unreported");
        legend.setForeground(MUTED);
        panel.add(title, BorderLayout.NORTH);
        panel.add(new JScrollPane(board), BorderLayout.CENTER);
        panel.add(legend, BorderLayout.SOUTH);
        return panel;
    }

    private static void styleSeat(JComponent component, int index, char state) {
        component.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        String label = String.format("%02d  %s", index + 1, state);
        if (component instanceof JLabel seat) {
            seat.setText(label);
        } else if (component instanceof JButton seat) {
            seat.setText(label);
        }
        String status = state == 'F' ? "Free" : state == 'O' ? "Occupied" : "Unreported";
        component.getAccessibleContext().setAccessibleName("Seat " + (index + 1) + ", " + status);
        component.setToolTipText(status);
        component.setBackground(state == 'F' ? FREE : state == 'O' ? OCCUPIED : UNKNOWN);
        component.setForeground(INK);
    }

    private static JLabel heading(String text, int size) {
        JLabel label = new JLabel(text);
        label.setFont(new Font("Segoe UI", Font.BOLD, size));
        return label;
    }

    private static String time(Bus bus) {
        return TIME.format(Instant.ofEpochMilli(bus.updatedAt()));
    }

    @Override
    public void dispose() {
        refreshTimer.stop();
        deadlineTimer.stop();
        super.dispose();
    }
}
