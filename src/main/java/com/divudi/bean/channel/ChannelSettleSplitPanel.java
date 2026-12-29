package com.divudi.bean.channel;

import com.divudi.bean.common.ControllerWithMultiplePayments;
import com.divudi.core.data.dataStructure.ComponentDetail;
import com.divudi.core.data.dataStructure.PaymentMethodData;
import com.divudi.service.channel.ChannelSettleSplitRules;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;

/**
 * The payment parts of the Settle panel on the By Date and By Month pages. The balance line and the
 * auto-fill of the panel follow the net total of the settle. The pages use the same payment data
 * for other panels, which keep the rules of the page itself.
 */
public class ChannelSettleSplitPanel implements ControllerWithMultiplePayments {

    private final Supplier<PaymentMethodData> data;
    private final Consumer<PaymentMethodData> dataChange;
    private final DoubleSupplier netTotal;

    ChannelSettleSplitPanel(Supplier<PaymentMethodData> data, Consumer<PaymentMethodData> dataChange, DoubleSupplier netTotal) {
        this.data = data;
        this.dataChange = dataChange;
        this.netTotal = netTotal;
    }

    @Override
    public double calculatRemainForMultiplePaymentTotal() {
        return ChannelSettleSplitRules.remaining(parts(), netTotal.getAsDouble());
    }

    @Override
    public void recieveRemainAmountAutomatically() {
        ChannelSettleSplitRules.fillRemaining(parts(), netTotal.getAsDouble());
    }

    @Override
    public PaymentMethodData getPaymentMethodData() {
        return data.get();
    }

    @Override
    public void setPaymentMethodData(PaymentMethodData paymentMethodData) {
        dataChange.accept(paymentMethodData);
    }

    private List<ComponentDetail> parts() {
        return data.get().getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails();
    }
}
