package online.kbpf.dg_lab.client.webSocketServer;

import com.google.gson.*;
import online.kbpf.dg_lab.client.Tool.DGWaveformTool;
import online.kbpf.dg_lab.client.entity.DGStrength;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/** One app, one Coyote. The server serializes callbacks and game events. */
final class Protocol {
    private static final Pattern REPORT = Pattern.compile("strength-(\\d{1,3})\\+(\\d{1,3})\\+(\\d{1,3})\\+(\\d{1,3})");
    private static final long RPC_TIMEOUT = 8_000_000_000L;
    private static final Gson JSON = new Gson();
    private final String controller;
    private final String app = UUID.randomUUID().toString();
    private final Consumer<String> output;
    private final Map<String, Long> pending = new HashMap<>();
    private String slot, discovery;
    private long counter;
    private final boolean v4;
    private boolean paired, armed, reported;
    private final int[] current = {-1, -1}, limits = {-1, -1}, caps = {0, 0};
    final DGStrength state = new DGStrength();

    Protocol(String controller, boolean v4, Consumer<String> output) {
        this.controller = controller;
        this.v4 = v4;
        this.output = output;
    }

    static String qr(String host, int port, String id, boolean v4) {
        if (host == null || !host.matches("[a-zA-Z0-9.:-]+") || port < 1 || port > 65535)
            throw new IllegalArgumentException("無效的主機或連接埠");
        String address = host.contains(":") ? "[" + host + "]" : host;
        String ws = URI.create("ws://" + address + ":" + port + (v4 ? "/?tid=" : "/") + id).toASCIIString();
        return v4 ? "https://dungeon-lab.cn/s/?v=1&action=socket&url=" + URLEncoder.encode(ws, StandardCharsets.UTF_8)
                  : "https://www.dungeon-lab.com/app-download.php#DGLAB-SOCKET#" + ws;
    }

    void open(boolean pathBound) {
        if (v4) {
            emit(Map.of("type", "hello", "clientId", app));
            emit(Map.of("type", "controller_attached", "clientId", controller));
            paired = true;
            discovery = rpc("devices.get", null);
        } else {
            emit(Map.of("type", "bind", "clientId", app, "targetId", "", "message", "targetId"));
            if (pathBound) bind();
        }
    }

    private void bind() {
        paired = true;
        v3("bind", "200");
    }

    boolean active() { return armed && paired; }
    boolean paired() { return paired; }

    String status() {
        String prefix = v4 ? "V4 " : "V3 ";
        if (!paired) return prefix + "等待配對";
        if (v4 && slot == null) return prefix + "等待郊狼 V3";
        if (!reported) return prefix + "等待強度與上限";
        return prefix + (armed ? "已啟用" : "已配對，尚未啟用");
    }

    boolean arm(int a, int b) {
        if (armed || !paired || !reported || a < 0 || b < 0 || a > 200 || b > 200 ||
                a + b == 0 || current[0] != 0 || current[1] != 0 ||
                a > limits[0] || b > limits[1]) return false;
        caps[0] = a;
        caps[1] = b;
        armed = true;
        return true;
    }

    private void emit(Object frame) {
        String text = JSON.toJson(frame);
        if (!v4 && text.length() > 1950) throw new IllegalArgumentException("V3 message too long");
        output.accept(text);
    }

    private void v3(String type, String message) {
        emit(Map.of("type", type, "clientId", controller, "targetId", app, "message", message));
    }

    private String rpc(String method, Object data) {
        if (pending.size() >= 256) throw new IllegalStateException("RPC backlog");
        String id = Long.toString(++counter);
        JsonObject request = new JsonObject();
        request.addProperty("t", "req");
        request.addProperty("m", method);
        request.addProperty("reqId", id);
        if (data != null) request.add("data", JSON.toJsonTree(data));
        pending.put(id, System.nanoTime() + RPC_TIMEOUT);
        emit(Map.of("type", "message", "data", request));
        return id;
    }

    boolean expired(long now) {
        return pending.values().stream().anyMatch(deadline -> now - deadline >= 0);
    }

    void heartbeat() {
        if (v4) emit(Map.of("type","heartbeat"));
        else if (paired) v3("heartbeat", "200");
    }

    private static String text(JsonObject obj, String field) {
        JsonElement e = obj.get(field);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isString() ? e.getAsString() : "";
    }

    void receive(String raw) {
        if (raw.length() > (v4 ? 65536 : 1950)) throw new IllegalArgumentException("Message too long");
        JsonObject frame = JsonParser.parseString(raw).getAsJsonObject();
        String type = text(frame, "type");
        if (v4) {
            if ("ping".equals(type)) emit(Map.of("type", "pong"));
            if ("message".equals(type)) receiveV4(frame.getAsJsonObject("data"));
            return;
        }
        if (!controller.equals(text(frame, "clientId")) || !app.equals(text(frame, "targetId"))) return;
        String message = text(frame, "message");
        if ("bind".equals(type) && ("DGLAB".equals(message) || "targetId".equals(message))) {
            bind();
            return;
        }
        if (!paired) return;
        if ("break".equals(type) || "error".equals(type)) throw new IllegalStateException("Peer stopped");
        if (!"msg".equals(type)) return;
        var match = REPORT.matcher(message);
        if (!match.matches()) return; // feedback-* is an action, never a strength report.
        update(Integer.parseInt(match.group(1)), Integer.parseInt(match.group(2)),
                Integer.parseInt(match.group(3)), Integer.parseInt(match.group(4)));
    }

    private void update(int a, int b, int maxA, int maxB) {
        if (maxA > 200 || maxB > 200 || a > maxA || b > maxB || Math.min(a, b) < 0)
            throw new IllegalArgumentException("Invalid device state");
        current[0] = a;
        current[1] = b;
        limits[0] = maxA;
        limits[1] = maxB;
        state.setAStrength(a);
        state.setBStrength(b);
        state.setAMaxStrength(maxA);
        state.setBMaxStrength(maxB);
        reported = true;
        if (armed && (a > caps[0] || b > caps[1])) throw new IllegalStateException("Limit exceeded");
    }

    private void receiveV4(JsonObject data) {
        if ("resp".equals(text(data, "t"))) {
            String id = text(data, "reqId");
            if (id.isEmpty()) id = text(data, "requestId");
            if (pending.remove(id) == null) return;
            if (!text(data, "error").isEmpty()) throw new IllegalStateException("RPC rejected");
            if (id.equals(discovery) && slot == null) devices(data.getAsJsonObject("result").getAsJsonArray("devices"), true);
            return;
        }
        if (!"ev".equals(text(data, "t"))) return;
        switch (text(data, "ev")) {
            case "devices.snapshot" -> devices(data.getAsJsonArray("devices"), true);
            case "devices.patch" -> {
                if (data.has("removed")) for (JsonElement removed : data.getAsJsonArray("removed")) {
                    if (removed.getAsString().equals(slot)) throw new IllegalStateException("Device removed");
                }
                if (data.has("added")) devices(data.getAsJsonArray("added"), false);
            }
            case "slots.patch" -> {
                for (JsonElement patch : data.getAsJsonArray("slots")) {
                    JsonObject info = patch.getAsJsonObject();
                    if (text(info, "slotId").equals(slot)) properties(info);
                }
            }
        }
    }

    private void devices(JsonArray devices, boolean full) {
        boolean found = false;
        for (JsonElement entry : devices) {
            JsonObject device = entry.getAsJsonObject();
            if (!"COYOTE_030".equals(text(device, "type"))) continue;
            String id = text(device, "slotId");
            if (id.isBlank() || (slot != null && !slot.equals(id))) throw new IllegalStateException("Ambiguous device");
            slot = id;
            found = true;
            properties(device);
        }
        if (full && !found && slot != null) throw new IllegalStateException("Device unavailable");
    }

    private static int channel(JsonElement values, int i, int fallback) {
        if (values == null) return fallback;
        JsonElement entry = values.isJsonArray() ? values.getAsJsonArray().get(i)
                : values.getAsJsonObject().get(i == 0 ? "A" : "B");
        if (entry == null) return fallback;
        if (!entry.isJsonPrimitive() || !entry.getAsJsonPrimitive().isNumber()) throw new IllegalArgumentException();
        return entry.getAsBigDecimal().intValueExact();
    }

    private void properties(JsonObject info) {
        if (info.has("slotState")) {
            JsonObject status = info.getAsJsonObject("slotState");
            if (status.has("hasDevice") && !status.get("hasDevice").getAsBoolean())
                throw new IllegalStateException("Device disconnected");
        }
        if (!info.has("props")) return; // descriptors can precede the first state patch
        JsonObject props = info.getAsJsonObject("props");
        JsonElement strengths = props.has("intensity") ? props.get("intensity") : props.get("strength");
        JsonElement max = props.has("softLimit") ? props.get("softLimit") : props.get("intensityLimit");
        for (int i = 0; i < 2; i++) {
            current[i] = channel(strengths, i, current[i]);
            limits[i] = channel(max, i, limits[i]);
            if (current[i] < -1 || limits[i] < -1 || current[i] > 200 || limits[i] > 200 ||
                    (armed && (current[i] < 0 || limits[i] < 0))) throw new IllegalArgumentException("Invalid patch");
        }
        if (current[0] >= 0 && current[1] >= 0 && limits[0] >= 0 && limits[1] >= 0)
            update(current[0], current[1], limits[0], limits[1]);
    }

    void strength(int value, int mode, int channel) {
        if (!active() || channel < 1 || channel > 2 || mode < 0 || mode > 2 || value < 0) return;
        int i = channel - 1;
        int max = Math.min(caps[i], limits[i]);
        int target = switch (mode) {
            case 0 -> Math.max(0, current[i] - value);
            case 1 -> current[i] + Math.min(value, 200);
            default -> value;
        };
        // Absolute bounded commands also cap repeated events before the next report.
        absolute(channel, Math.min(target, max));
    }

    private void absolute(int channel, int target) {
        if (v4) rpc("device.op", Map.of("s",slot,"c",channel-1,"t",7,"v",target,"im",true));
        else v3("msg", "strength-" + channel + "+2+" + target);
    }

    void clear(int channel) {
        if (!active() || channel < 1 || channel > 2) return;
        if (v4) rpc("device.op.clear", Map.of("s",slot,"c",channel-1));
        else v3("msg", "clear-" + channel);
    }

    void pulse(String raw, int channel, boolean replace) {
        if (!active() || channel < 1 || channel > 2 || caps[channel-1] == 0) return;
        int count = DGWaveformTool.checkAndCountValidSubstrings(raw);
        if (count == 0) { halt(); return; }
        String[] waves = JSON.fromJson("[" + raw + "]", String[].class);
        if (v4) {
            rpc("device.op", Map.of("s",slot, "c",channel-1, "t",0, "ver",3, "im",replace,
                    "v",waves, "d",count*100));
        } else {
            if (replace) clear(channel);
            // 85 escaped frames plus both UUIDs fit in the 1950 character V3 envelope.
            for (int i = 0; i < count; i += 85) {
                String[] part = Arrays.copyOfRange(waves, i, Math.min(i+85, count));
                v3("msg", (channel == 1 ? "pulse-A:" : "pulse-B:") + JSON.toJson(part));
            }
        }
    }

    void halt() {
        if (!armed) return;
        try {
            pending.clear();
            for (int channel = 1; channel <= 2; channel++) {
                clear(channel);
                absolute(channel, 0);
            }
        } finally {
            armed = false;
            reported = false;
            state.setADelayTime(0);
            state.setBDelayTime(0);
        }
    }
}
