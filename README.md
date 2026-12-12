# DIU Transport Seat Tracker

**Check seats before walking from the classroom to the bus stand.** This Java Swing classroom project shares the latest report for each bus on a sample Daffodil International University transport board.

![Student view showing eight Mirpur buses and the selected seat map](docs/screenshots/students.png)

## How it works

| Students | Bus admins |
| --- | --- |
| Choose a route, compare bus IDs, and select a row to see its numbered seats. | Choose the assigned bus and enter its demo PIN. |
| See the confirmed free count and the time of the last report. | Click the seats to mark them free or occupied, then publish the report. |
| Filter for recent reports with free seats. The screen refreshes every five seconds. | Use the countdown to submit an updated report every five minutes. |

A bus that has never reported displays **Unreported**. At five minutes, its previous report is marked **Update overdue**. A report shows what the admin saw at that time. Seats are not reserved by the application.

## Run in Eclipse

1. Install or select **JDK 17 or later** in Eclipse.
2. Choose **File → Import → General → Existing Projects into Workspace** and select the project folder.
3. Under `src/main`, right-click `Main.java` and select **Run As → Java Application**.

The default launch starts a local server and opens Swing. Seeded buses start without a seat report. To try both tabs, sign in for **MIR-101** with demo PIN **4101** and publish a few seat states. **MIR-102** uses **4102**. Demo PINs are formed by adding `4` before the three-digit bus number.

## Share the demo over a local network

In the Eclipse Java application run configuration, set **Program arguments** on one machine to:

```text
--server 8080
```

On the student and admin machines, run the same entry point with the server machine's local network address. For a same-machine demonstration, use:

```text
--connect http://localhost:8080
```

The server saves reports in `data/bus-seats.tsv`. Run one server per data directory. The sample routes are Mirpur, Dhanmondi, Uttara and Savar. Bus numbers, times and PINs are demonstration values. The HTTP mode is for a trusted classroom network.

<details>
<summary>View the bus admin screen</summary>

![Bus admin screen with numbered seat controls and the update countdown](docs/screenshots/admin.png)

</details>

## Source map

- `Main` starts the built-in server or connects to an existing one.
- `Bus` tracks one seat map and determines when it is overdue.
- `SeatServer` checks bus PINs, stores reports and serves the latest data.
- `SeatClient` sends requests from the Java Swing application.
- `TransportFrame` builds the student board and the admin seat editor.

The application uses only the Java standard library. The route examples were informed by the [DIU Students Hub](https://studentshub.daffodilvarsity.edu.bd/orientation/foundation-class).
