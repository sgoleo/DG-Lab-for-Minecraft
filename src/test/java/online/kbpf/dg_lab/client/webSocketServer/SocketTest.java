package online.kbpf.dg_lab.client.webSocketServer;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

@Timeout(15)
class SocketTest {
    private static class App extends WebSocketClient {
        final BlockingQueue<JsonObject> received = new LinkedBlockingQueue<>();
        final CountDownLatch closed = new CountDownLatch(1);
        App(String address) { super(URI.create(address)); }
        public void onOpen(ServerHandshake handshake) {}
        public void onClose(int code, String reason, boolean remote) { closed.countDown(); }
        public void onMessage(String message) { received.add(JsonParser.parseString(message).getAsJsonObject()); }
        public void onError(Exception e) { closed.countDown(); }
        JsonObject next() throws InterruptedException {
            var frame = received.poll(3, TimeUnit.SECONDS);
            assertNotNull(frame);
            return frame;
        }
    }

    static void await(BooleanSupplier condition) throws InterruptedException {
        for (int n=0;n<200 && !condition.getAsBoolean();n++) Thread.sleep(10);
        assertTrue(condition.getAsBoolean());
    }

    @Test void localV3PairStopAndReplay() throws Exception {
        var server = new webSocketServer(new InetSocketAddress("127.0.0.1",0));
        try {
            server.ensureStarted();
            await(() -> server.getPort() > 0);
            String qr = server.newQr("127.0.0.1",server.getPort(),false);
            String ws = qr.substring(qr.lastIndexOf('#')+1);
            App app = new App(ws);
            assertTrue(app.connectBlocking(3,TimeUnit.SECONDS));
            assertEquals("bind",app.next().get("type").getAsString());
            JsonObject frame = app.next();
            assertEquals("200",frame.get("message").getAsString());
            assertFalse(server.getConnected());
            frame.addProperty("type","msg");
            frame.addProperty("message","strength-0+0+10+10");
            app.send(frame.toString());
            await(() -> server.getStrength().getBMaxStrength() == 10);
            assertTrue(server.arm(1,1));
            server.emergencyStop();
            for (int c=1;c<=2;c++) {
                assertEquals("clear-"+c,app.next().get("message").getAsString());
                assertEquals("strength-"+c+"+2+0",app.next().get("message").getAsString());
            }
            assertTrue(app.closed.await(3,TimeUnit.SECONDS));
            App replay = new App(ws);
            replay.connectBlocking(3,TimeUnit.SECONDS);
            assertTrue(replay.closed.await(3,TimeUnit.SECONDS));
            assertTrue(replay.received.isEmpty());
        } finally { server.shutdown(); }
    }

    @Test void localV4DeviceLossDisarmsAndCloses() throws Exception {
        var server = new webSocketServer(new InetSocketAddress("127.0.0.1",0));
        try {
            server.ensureStarted();
            await(() -> server.getPort() > 0);
            String qr = server.newQr("127.0.0.1",server.getPort(),true);
            App app = new App(URLDecoder.decode(qr.split("url=")[1], StandardCharsets.UTF_8));
            assertTrue(app.connectBlocking(3,TimeUnit.SECONDS));
            assertEquals("hello",app.next().get("type").getAsString());
            assertEquals("controller_attached",app.next().get("type").getAsString());
            assertEquals("devices.get",app.next().getAsJsonObject("data").get("m").getAsString());
            app.send("""
                    {"type":"message","data":{"t":"ev","ev":"devices.snapshot","devices":[%s]}}
                    """.formatted(ProtocolTest.DEVICE));
            await(() -> server.getStrength().getBMaxStrength() == 15);
            assertTrue(server.arm(0,1));
            app.send("""
                    {"type":"message","data":{"t":"ev","ev":"slots.patch","slots":[{"slotId":"s1","slotState":{"hasDevice":false}}]}}
                    """);
            assertTrue(app.closed.await(3,TimeUnit.SECONDS));
            assertFalse(server.getConnected());
        } finally { server.shutdown(); }
    }
}
