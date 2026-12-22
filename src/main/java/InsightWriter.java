import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Writes tips and alerts from fixed rules. Text uses {0}, {1} and so on for amounts, so the page can show
 * them in the student's display currency.
 */
public class InsightWriter {

    /** level is WARN, HIGH, GOOD or INFO. */
    public record Alert(String level, String title, String text, List<Double> amounts) {}

    public record Tip(String category, double spent, String status, String text, List<Double> amounts) {}

    private static final Map<String, String> SUGGESTIONS = Map.of(
            "Food", "Campus meals and fewer bought drinks are usually the quickest savings.",
            "Transportation", "Check whether a monthly pass costs less than single trips.",
            "School", "Look for second-hand books or shared supplies before buying new.",
            "Shopping", "Wait a day before buying anything you did not plan.",
            "Entertainment", "Pick one paid activity a week and look for free campus events.",
            "Others", "Rename or re-categorise these so you can see where the money goes."
    );

    public List<Tip> tips(BudgetStore.BudgetView budget) {
        List<Tip> tips = new ArrayList<>();
        for (BudgetStore.CategoryStatus c : budget.categories()) {
            String suggestion = " " + SUGGESTIONS.get(c.category());
            if (c.spent() == 0) {
                tips.add(tip(c, "NO_SPENDING", "Nothing spent on this category this month."));
            } else if (c.budget() == null) {
                tips.add(tip(c, "NO_BUDGET", "You spent {0}, which is " + Money.percentText(Money.percent(c.spent(), budget.spent()))
                        + " of this month's spending. Set a category budget to track it." + suggestion, c.spent()));
            } else if (c.spent() > c.budget()) {
                tips.add(tip(c, "OVER", "You are {0} over your {1} budget." + suggestion,
                        Money.round(c.spent() - c.budget()), c.budget()));
            } else if (c.percent() >= 80) {
                tips.add(tip(c, "NEAR", "You have used " + Money.percentText(c.percent()) + " of your budget, with {0} left." + suggestion,
                        Money.round(c.budget() - c.spent())));
            } else {
                tips.add(tip(c, "ON_TRACK", "You have used " + Money.percentText(c.percent()) + " of your budget, with {0} left. "
                        + "Keep it up.", Money.round(c.budget() - c.spent())));
            }
        }
        return tips;
    }

    private Tip tip(BudgetStore.CategoryStatus c, String status, String text, Double... amounts) {
        return new Tip(c.category(), c.spent(), status, text, List.of(amounts));
    }

    /** Alerts about the month's budget. */
    public List<Alert> budgetAlerts(BudgetStore.BudgetView budget, int threshold) {
        List<Alert> alerts = new ArrayList<>();
        if (budget.overspent()) {
            alerts.add(new Alert("HIGH", "Over your monthly budget", "You are {0} over your {1} limit.",
                    List.of(-budget.remaining(), budget.budget())));
        } else if (budget.budget() > 0 && budget.percentUsed() >= threshold) {
            alerts.add(new Alert("WARN", "Budget at " + Money.percentText(budget.percentUsed()),
                    "You have {0} left of your {1} limit.", List.of(budget.remaining(), budget.budget())));
        }
        for (BudgetStore.CategoryStatus c : budget.categories()) {
            if (c.level().equals("OK")) continue;
            alerts.add(new Alert(c.level(), c.category() + " at " + Money.percentText(c.percent()),
                    "{0} spent of your {1} " + c.category() + " budget.", List.of(c.spent(), c.budget())));
        }
        return alerts;
    }

    /** Returns null below 3 days. */
    public Alert streakAlert(int days) {
        if (days < 3) return null;
        return new Alert("GOOD", (days >= 5 ? 5 : 3) + "-day streak reached",
                days + " days in a row without spending.", List.of());
    }

    public Alert autoLogReminder(String name, double amount) {
        return new Alert("INFO", "Bill due tomorrow: " + name, "{0} will be logged automatically.", List.of(amount));
    }

    public Alert dailyReminder(double safeToSpend) {
        return new Alert("INFO", "Safe to spend today", "You can spend {0} today and stay within budget.",
                List.of(safeToSpend));
    }
}
