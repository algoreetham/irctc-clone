package railway.service;

/**
 * Simulated payment processor implementation.
 * Never requests or stores real banking credentials or card details.
 * Demonstrates interface implementation and polymorphism.
 */
public class DemoPaymentService implements PaymentService {
    private volatile boolean simulateFailure = false;
    private int successfulTransactions = 0;
    private int failedTransactions = 0;
    private double totalProcessedAmount = 0.0;

    public DemoPaymentService() {
    }

    public DemoPaymentService(boolean simulateFailure) {
        this.simulateFailure = simulateFailure;
    }

    public void setSimulateFailure(boolean simulateFailure) {
        this.simulateFailure = simulateFailure;
    }

    /**
     * Returns true when failure simulation mode is active.
     */
    public boolean isSimulateFailure() {
        return simulateFailure;
    }

    @Override
    public synchronized boolean pay(double amount) {
        if (Double.isNaN(amount) || Double.isInfinite(amount) || amount <= 0) {
            failedTransactions++;
            System.out.println("[Payment Gate] Rejected: Amount must be greater than zero.");
            return false;
        }

        if (simulateFailure) {
            failedTransactions++;
            System.out.println("[Payment Gate] Simulated failure: Transaction declined by bank.");
            return false;
        }

        successfulTransactions++;
        totalProcessedAmount = Math.round((totalProcessedAmount + amount) * 100.0) / 100.0;
        System.out.printf("[Payment Gate] SUCCESS: Demo payment of ₹%.2f processed successfully.%n", amount);
        return true;
    }

    /**
     * Returns the count of successful simulated payments processed by this instance.
     */
    public synchronized int getSuccessfulTransactionCount() {
        return successfulTransactions;
    }

    /**
     * Returns the count of rejected or failed payment attempts processed by this instance.
     */
    public synchronized int getFailedTransactionCount() {
        return failedTransactions;
    }

    /**
     * Returns the cumulative amount collected across successful demo payments.
     */
    public synchronized double getTotalProcessedAmount() {
        return totalProcessedAmount;
    }

    /**
     * Resets all payment telemetry counters back to zero.
     */
    public synchronized void resetMetrics() {
        successfulTransactions = 0;
        failedTransactions = 0;
        totalProcessedAmount = 0.0;
    }
}
