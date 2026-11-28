package com.shopsphere.common.events;
public final class KafkaTopics {
    private KafkaTopics() { }
    public static final String ORDER_EVENTS = "shopsphere.order.events";
    public static final String INVENTORY_EVENTS = "shopsphere.inventory.events";
    public static final String PAYMENT_EVENTS = "shopsphere.payment.events";
}
