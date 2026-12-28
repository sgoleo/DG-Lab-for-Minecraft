package online.kbpf.dg_lab.client.webSocketServer;

import online.kbpf.dg_lab.client.entity.DGStrength;
import org.java_websocket.WebSocket;
import org.java_websocket.handshake.ClientHandshake;
import org.java_websocket.server.WebSocketServer;

import java.net.InetSocketAddress;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.function.Consumer;

import static online.kbpf.dg_lab.client.Dg_labClient.waveformMap;

public class webSocketServer extends WebSocketServer {
    private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor(
            Thread.ofPlatform().daemon().name("DG-Lab heartbeat").factory());
    private String token;
    private boolean v4, starting, running;
    private WebSocket client;
    private Protocol session;
    private long opened, lastTick, heartbeat;
    private static final long SECOND = 1_000_000_000L;

    public webSocketServer(InetSocketAddress address) {
        super(address, 2);
        setConnectionLostTimeout(10);
    }

    public synchronized void ensureStarted() {
        if (!starting && !running) {
            starting = true;
            start();
        }
    }

    @Override
    public synchronized void onStart() {
        running = true;
        timer.scheduleAtFixedRate(this::check, 1, 1, TimeUnit.SECONDS);
    }

    public synchronized String newQr(String host, int port, boolean useV4) {
        if (client != null) throw new IllegalStateException("請先停止目前連線");
        ensureStarted();
        token = UUID.randomUUID().toString();
        v4 = useV4;
        opened = System.nanoTime();
        return Protocol.qr(host, port, token, v4);
    }

    private synchronized void check() {
        long now = System.nanoTime();
        if (session == null) {
            if (now - opened > 120 * SECOND) token = null;
            return;
        }
        if ((!session.paired() && now - opened > 10 * SECOND) || session.expired(now) ||
                (session.active() && now - lastTick > 3 * SECOND)) {
            emergencyStop();
        } else if (now - heartbeat >= 60 * SECOND) {
            heartbeat = now;
            perform(Protocol::heartbeat);
        }
    }

    @Override
    public synchronized void onOpen(WebSocket conn, ClientHandshake handshake) {
        String path = handshake.getResourceDescriptor();
        boolean pathBound = v4 ? ("/?tid=" + token).equals(path) : ("/" + token).equals(path);
        // Some legacy apps strip the controller ID from the URL and send it in bind.
        if (client != null || token == null || System.nanoTime() - opened > 120 * SECOND ||
                (!pathBound && (v4 || !"/".equals(path)))) {
            conn.close(4001, "Pairing unavailable");
            return;
        }
        client = conn;
        session = new Protocol(token, v4, conn::send);
        opened = heartbeat = System.nanoTime();
        perform(p -> p.open(pathBound));
    }

    @Override
    public synchronized void onMessage(WebSocket conn, String raw) {
        if (client == conn) perform(p -> p.receive(raw));
    }

    private void perform(Consumer<Protocol> action) {
        if (session == null) return;
        try {
            boolean active = session.active();
            action.accept(session);
            if (active && !session.active()) emergencyStop();
        } catch (RuntimeException e) {
            emergencyStop();
        }
    }

    @Override
    public synchronized void onClose(WebSocket conn, int code, String reason, boolean remote) {
        if (client == conn) {
            session = null;
            client = null;
            token = null;
        }
    }

    @Override
    public synchronized void onError(WebSocket conn, Exception error) {
        if (conn == null || client == conn) emergencyStop();
        System.err.println("DG-Lab socket: " + error.getClass().getSimpleName());
    }

    public synchronized void emergencyStop() {
        token = null;
        if (client == null) return;
        WebSocket peer = client;
        try {
            if (peer.isOpen()) session.halt();
        } catch (RuntimeException ignored) {
            // A broken transport cannot confirm that the final commands arrived.
        } finally {
            session = null;
            client = null;
            peer.close(1000, "Stopped");
        }
    }

    public void shutdown() {
        emergencyStop();
        timer.shutdownNow();
        if (starting) {
            try { stop(1000); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }
    }

    public synchronized String status() {
        if (session != null) return session.status();
        if (token != null) return "等待掃碼";
        return running ? "等待建立 QR" : "未連接";
    }

    public synchronized boolean arm(int a, int b) {
        lastTick = System.nanoTime();
        return session != null && session.arm(a, b);
    }

    public synchronized boolean getConnected() { return session != null && session.active(); }
    public synchronized void gameTick() { lastTick = System.nanoTime(); }
    public synchronized DGStrength getStrength() { return session == null ? new DGStrength() : session.state; }

    public synchronized void setDelayTime(int a, int b) {
        setADelayTime(a);
        setBDelayTime(b);
    }
    public synchronized void setADelayTime(int value) {
        if (getConnected()) session.state.setADelayTime(value);
    }
    public synchronized void setBDelayTime(int value) {
        if (getConnected()) session.state.setBDelayTime(value);
    }

    public synchronized void sendStrengthToClient(int value, int mode, int channel) {
        perform(p -> p.strength(value, mode, channel));
    }

    public synchronized void CleanFrequency(int channel) {
        perform(p -> p.clear(channel));
    }

    public synchronized void sendDgWaveform(int kind, boolean replace, int channel) {
        String key = (channel == 1 ? "A" : "B") + (kind == 2 ? "Damage" : "Healing");
        perform(p -> p.pulse(waveformMap.get(key).getWaveform(), channel, replace));
    }

    public synchronized void sendDGWaveForm(String raw, int channel) {
        perform(p -> p.pulse(raw, channel, true));
    }
}
