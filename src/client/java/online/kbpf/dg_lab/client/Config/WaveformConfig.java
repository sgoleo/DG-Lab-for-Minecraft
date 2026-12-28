package online.kbpf.dg_lab.client.Config;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import online.kbpf.dg_lab.client.entity.Waveform.Waveform;

import java.io.*;
import java.util.HashMap;
import java.util.Map;

public class WaveformConfig {

    private WaveformConfig(){}

    public static Map<String, Waveform> LoadWaveform() {
        Gson gson = new Gson();
        File file = new File("config/dg-lab/WaveformData.json");
        //读取文件
        Map<String, Waveform> waveform = new HashMap<>();
        waveform.put("ADamage", new Waveform("\"0a0a0a0a64646400\",\"0a0a0a0a00646464\",\"0a0a0a0a64646464\",\"0a0a0a0a64000000\"").DataToGraph());
        waveform.put("BDamage", new Waveform("\"0a0a0a0a64646400\",\"0a0a0a0a00646464\",\"0a0a0a0a64646464\",\"0a0a0a0a64000000\"").DataToGraph());
        waveform.put("AHealing", new Waveform("\"0a0a0a0a1921282f\",\"0a0a0a0a363d444b\",\"0a0a0a0a4b004b35\",\"0a0a0a0a2e272020\"").DataToGraph());
        waveform.put("BHealing", new Waveform("\"0A0A0A0A1921282F\",\"0A0A0A0A363D444B\",\"0A0A0A0A4B433C35\",\"0A0A0A0A2E272019\"").DataToGraph());
        if (file.exists()) {
            try (Reader reader = new FileReader(file)) {
                Map<String, Waveform> saved = gson.fromJson(reader, new TypeToken<Map<String, Waveform>>() {}.getType());
                if (saved != null) saved.forEach((id, wave) -> {
                    if (wave != null && !wave.updateDuration()) waveform.put(id, wave.DataToGraph());
                });
            } catch (IOException | com.google.gson.JsonParseException e) {
                System.err.println("Cannot load waveform data: " + e.getMessage());
            }
        }
        return waveform;
    }


    // 保存 Waveform 配置数据到文件
    public static void saveWaveform(Map<String, Waveform> waveformData) {
        Gson gson = new Gson();
        File file = new File("config/dg-lab/WaveformData.json");

        // 确保文件存在
        if (!file.exists()) {
            file.getParentFile().mkdirs(); // 创建父目录
            try {
                file.createNewFile(); // 创建文件
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        }

        try (Writer writer = new FileWriter(file)) {
            // 将 Map 转换为 JSON 字符串，并写入文件
            gson.toJson(waveformData, writer);
        } catch (IOException e) {
            e.printStackTrace(); // 处理异常
        }
    }

}
