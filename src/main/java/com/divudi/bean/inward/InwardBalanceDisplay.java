package com.divudi.bean.inward;

import com.divudi.bean.common.ConfigOptionApplicationController;
import java.io.Serializable;
import javax.enterprise.context.ApplicationScoped;
import javax.inject.Inject;
import javax.inject.Named;

/**
 * Shows a small inward balance (due or refund due) as zero.
 *
 * A charge line with more than two decimals can leave a balance of a few
 * cents after the patient paid the full amount shown (#26397). A balance
 * whose absolute value is below the configured amount is shown as 0.00.
 * Display only: stored totals and saved bills keep their exact values.
 */
@Named
@ApplicationScoped
public class InwardBalanceDisplay implements Serializable {

    private static final long serialVersionUID = 1L;

    public static final String THRESHOLD_KEY = "Inward - Show Balance Below This Amount As Zero";
    public static final double DEFAULT_THRESHOLD = 1.0;

    @Inject
    private ConfigOptionApplicationController configOptionApplicationController;

    /**
     * The balance to show: zero when its absolute value is below the
     * configured amount, otherwise the balance itself.
     */
    public double shown(Double balance) {
        if (balance == null) {
            return 0.0;
        }
        return shown(balance, getThreshold());
    }

    /**
     * The amount below which a balance is shown as zero. Zero or a negative
     * value turns the rule off.
     */
    public double getThreshold() {
        Double threshold = configOptionApplicationController.getDoubleValueByKey(THRESHOLD_KEY, DEFAULT_THRESHOLD);
        if (threshold == null || threshold < 0) {
            return 0.0;
        }
        return threshold;
    }

    static double shown(double balance, double threshold) {
        if (threshold > 0 && Math.abs(balance) < threshold) {
            return 0.0;
        }
        return balance;
    }
}
