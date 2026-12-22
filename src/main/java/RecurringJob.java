import java.time.LocalDate;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** Logs due bills when the server starts, which catches up on missed days, and then every hour. */
public class RecurringJob {

    private final RecurringStore store = new RecurringStore();

    public void start() {
        ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "recurring-job");
            thread.setDaemon(true); // does not keep the program running after the server stops
            return thread;
        });
        timer.scheduleAtFixedRate(this::run, 0, 1, TimeUnit.HOURS);
    }

    private void run() {
        try {
            int logged = store.logDue(LocalDate.now());
            if (logged > 0) System.out.println("Logged " + logged + " recurring expense(s).");
        } catch (Exception ex) {
            // An uncaught error would stop every later run
            ex.printStackTrace();
        }
    }
}
