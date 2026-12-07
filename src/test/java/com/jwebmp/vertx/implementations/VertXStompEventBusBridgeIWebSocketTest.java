package com.jwebmp.vertx.implementations;

import com.google.inject.Guice;
import io.vertx.core.Future;
import io.vertx.core.Vertx;
import io.vertx.core.eventbus.MessageConsumer;
import org.junit.jupiter.api.Test;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class VertXStompEventBusBridgeIWebSocketTest {
    @Test
    void publishesBothBroadcastVariantsToTheMatchingStompGroup() throws Exception {
        Vertx vertx = Vertx.vertx();
        try {
            var injector = Guice.createInjector(binder -> binder.bind(Vertx.class).toInstance(vertx));
            var bridge = injector.getInstance(VertXStompEventBusBridgeIWebSocket.class);

            BlockingQueue<String> orders = new LinkedBlockingQueue<>();
            BlockingQueue<String> inventory = new LinkedBlockingQueue<>();
            BlockingQueue<String> rawAddress = new LinkedBlockingQueue<>();
            var ordersConsumer = subscribe(vertx, "/toStomp/orders", orders);
            var inventoryConsumer = subscribe(vertx, "/toStomp/inventory", inventory);
            var rawConsumer = subscribe(vertx, "orders", rawAddress);

            bridge.broadcastMessage("orders", "{\"status\":\"accepted\"}");
            bridge.broadcastMessageSync("orders", "{\"status\":\"shipped\"}");
            bridge.broadcastMessage("inventory", "{\"available\":7}");

            assertEquals("{\"status\":\"accepted\"}", orders.poll(5, TimeUnit.SECONDS));
            assertEquals("{\"status\":\"shipped\"}", orders.poll(5, TimeUnit.SECONDS));
            assertEquals("{\"available\":7}", inventory.poll(5, TimeUnit.SECONDS));
            assertNull(orders.poll(200, TimeUnit.MILLISECONDS), "Inventory must stay in its own group");
            assertNull(inventory.poll(200, TimeUnit.MILLISECONDS), "Order updates must stay in their own group");
            assertNull(rawAddress.poll(200, TimeUnit.MILLISECONDS), "STOMP broadcasts require the prefixed address");

            await(ordersConsumer.unregister());
            await(inventoryConsumer.unregister());
            await(rawConsumer.unregister());
        } finally {
            await(vertx.close());
        }
    }

    private static MessageConsumer<String> subscribe(Vertx vertx, String address, BlockingQueue<String> messages)
            throws Exception {
        var consumer = vertx.eventBus().<String>localConsumer(address, message -> messages.add(message.body()));
        await(consumer.completion());
        return consumer;
    }

    private static void await(Future<Void> operation) throws Exception {
        operation.toCompletionStage().toCompletableFuture().get(5, TimeUnit.SECONDS);
    }
}
