package online.kbpf.dg_lab.client.webSocketServer;

import com.google.gson.*;
import online.kbpf.dg_lab.client.Tool.DGWaveformTool;
import online.kbpf.dg_lab.client.entity.Waveform.Waveform;
import org.junit.jupiter.api.Test;

import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class ProtocolTest {
    final String controller = UUID.randomUUID().toString();
    final List<String> out = new ArrayList<>();
    final Protocol v3 = new Protocol(controller, false, out::add);
    final Protocol v4 = new Protocol(controller, true, out::add);
    static final String FRAME = "\"0A0A0A0A00000000\"";
    static final String DEVICE = """
            {"slotId":"s1","type":"COYOTE_030","props":{"intensity":{"A":0,"B":0},"softLimit":{"A":20,"B":15}}}
            """;

    JsonObject packet(int i) { return JsonParser.parseString(out.get(i)).getAsJsonObject(); }
    JsonObject last() { return packet(out.size()-1); }

    void report(String type, String message) {
        String id = packet(0).get("clientId").getAsString();
        v3.receive(new Gson().toJson(Map.of("type",type,"message",message,"clientId",controller,"targetId",id)));
    }

    @Test void legacyBindRequiresBothIdentifiersAndExplicitConsent() {
        v3.open(false);
        report("msg","strength-0+0+20+15");
        assertFalse(v3.arm(1,1));
        v3.receive("{\"type\":\"bind\",\"clientId\":\"bad\",\"message\":\"DGLAB\"}");
        assertFalse(v3.paired());
        report("bind","DGLAB");
        assertTrue(v3.paired());
        assertFalse(v3.arm(1,1));
        report("msg","strength-0+0+20+15");
        assertFalse(v3.arm(0,0));
        assertFalse(v3.arm(21,1));
        assertTrue(v3.arm(1,1));
        v3.strength(200,1,1);
        assertEquals("strength-1+2+1",last().get("message").getAsString());
        v3.halt();
        assertFalse(v3.active());
        assertEquals("strength-2+2+0",last().get("message").getAsString());
        int sent = out.size();
        v3.pulse(FRAME,1,false);
        assertEquals(sent,out.size());
    }

    @Test void feedbackNeverChangesLimits() {
        v3.open(true);
        report("msg","strength-11+7+100+35");
        for (String m : List.of("feedback-1","feedback-9","strength-1+2","hello","")) report("msg",m);
        assertEquals(35,v3.state.getBMaxStrength());
        assertEquals(11,v3.state.getAStrength());
        assertFalse(v3.arm(10,10));
        assertThrows(IllegalArgumentException.class, () -> report("msg","strength-11+7+201+15"));
        v3.heartbeat();
        assertEquals("heartbeat", last().get("type").getAsString());
    }

    @Test void frameRangesAndEditorRoundTrip() {
        for (String invalid : List.of("\"0000000000000000\"", "\"F1F0F0F000000000\"", "\"0A0A0A0A65646464\"", FRAME+","))
            assertEquals(0,DGWaveformTool.checkAndCountValidSubstrings(invalid));
        Waveform wave = new Waveform("\"F0F00A0A64640000\"").DataToGraph();
        wave.GraphToData();
        assertEquals("\"f0f00a0a64640000\"",wave.getWaveform());
    }

    @Test void longestV3PulseIsSplitBeforeSerializationLimit() {
        v3.open(true);
        report("msg","strength-0+0+20+15");
        assertTrue(v3.arm(10,10));
        String frames = String.join(",",Collections.nCopies(100,FRAME));
        assertEquals(0,DGWaveformTool.checkAndCountValidSubstrings(frames+","+FRAME));
        v3.pulse(frames,2,true);
        assertEquals("clear-2",packet(2).get("message").getAsString());
        int received = 0;
        for (int i=3;i<out.size();i++) {
            assertTrue(out.get(i).length() <= 1950);
            String message = packet(i).get("message").getAsString();
            assertTrue(message.startsWith("pulse-B:"));
            received += JsonParser.parseString(message.substring(8)).getAsJsonArray().size();
        }
        assertEquals(100,received);
    }

    void event(String body) { v4.receive("{\"type\":\"message\",\"data\":"+body+"}"); }

    @Test void v4DiscoveryOperationsAndRemoval() {
        v4.open(true);
        assertEquals("hello",packet(0).get("type").getAsString());
        assertEquals("controller_attached",packet(1).get("type").getAsString());
        assertEquals("devices.get",last().getAsJsonObject("data").get("m").getAsString());
        event("{\"t\":\"resp\",\"reqId\":\"1\",\"result\":{\"devices\":["+DEVICE+"]}}");
        assertTrue(v4.arm(10,10));
        v4.strength(30,1,2);
        var op = last().getAsJsonObject("data").getAsJsonObject("data");
        assertEquals("s1",op.get("s").getAsString());
        assertEquals(1,op.get("c").getAsInt());
        assertEquals(10,op.get("v").getAsInt());
        v4.pulse(FRAME,1,true);
        op = last().getAsJsonObject("data").getAsJsonObject("data");
        assertEquals(100,op.get("d").getAsInt());
        assertEquals(0,op.get("c").getAsInt());
        assertEquals(1,op.getAsJsonArray("v").size());
        event("""
                {"t":"ev","ev":"slots.patch","slots":[{"slotId":"s1","props":{"intensity":{"A":2}}}]}
                """);
        assertEquals(2,v4.state.getAStrength());
        assertThrows(IllegalStateException.class, () -> event("""
                {"t":"ev","ev":"devices.patch","removed":["s1"]}
                """));
        v4.halt();
        assertFalse(v4.active());
    }

    @Test void v4RefusesMissingOrAmbiguousDeviceAndTimesOut() {
        v4.open(true);
        assertTrue(v4.expired(System.nanoTime()+9_000_000_000L));
        event("""
                {"t":"ev","ev":"devices.snapshot","devices":[{"slotId":"s1","type":"BMTR_1"}]}
                """);
        assertFalse(v4.arm(1,0));
        event("{\"t\":\"ev\",\"ev\":\"devices.snapshot\",\"devices\":["+DEVICE+"]}");
        assertThrows(IllegalStateException.class, () -> event("""
                {"t":"ev","ev":"devices.patch","added":[{"slotId":"s2","type":"COYOTE_030"}]}
                """));
    }

    @Test void qrHasOfficialFormat() {
        assertTrue(Protocol.qr("127.0.0.1",9999,controller,false).endsWith("#DGLAB-SOCKET#ws://127.0.0.1:9999/"+controller));
        assertTrue(Protocol.qr("127.0.0.1",9999,controller,true).endsWith("url=ws%3A%2F%2F127.0.0.1%3A9999%2F%3Ftid%3D"+controller));
        assertThrows(IllegalArgumentException.class, () -> Protocol.qr("invalid/path",9999,controller,true));
    }
}
