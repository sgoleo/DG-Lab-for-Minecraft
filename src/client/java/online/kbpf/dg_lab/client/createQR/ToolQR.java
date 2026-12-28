package online.kbpf.dg_lab.client.createQR;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.HashMap;
import java.util.Map;

import online.kbpf.dg_lab.client.Dg_labClient;
import online.kbpf.dg_lab.client.Config.ModConfig;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.MultiFormatWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import javax.imageio.ImageIO;


public class ToolQR {
    private ToolQR() {
    }

    public static void CreateQR() {
        ModConfig modConfig = Dg_labClient.modConfig;
        String ipAddress = modConfig.getAddress();
        if(ipAddress.equals("error")) {
            Minecraft client = Minecraft.getInstance();
            if (client.player != null) {
                client.player.sendSystemMessage(Component.literal("没有指定的ip地址").withColor(0xFF5555));
            }
        }
        else {
            int port = modConfig.getPort();

            String filePath = "QR.png";
            try {
                String url = Dg_labClient.getServer().newQr(ipAddress, port, modConfig.isV4());
                Map<EncodeHintType, Object> hints = new HashMap<>();
                hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.H);
                hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");

                BitMatrix bitMatrix = new MultiFormatWriter().encode(url, BarcodeFormat.QR_CODE, 300, 300, hints);

                BufferedImage image = new BufferedImage(300, 300, BufferedImage.TYPE_INT_RGB);
                for (int x = 0; x < 300; x++) {
                    for (int y = 0; y < 300; y++) {
                        image.setRGB(x, y, bitMatrix.get(x, y) ? 0xFF000000 : 0xFFFFFFFF);
                    }
                }

                File qrCodeFile = new File(filePath);
                ImageIO.write(image, "png", qrCodeFile);


                if (java.awt.Desktop.isDesktopSupported() && java.awt.Desktop.getDesktop().isSupported(java.awt.Desktop.Action.OPEN)) {
                    java.awt.Desktop.getDesktop().open(qrCodeFile);
                } else if (Minecraft.getInstance().player != null) {
                    Minecraft.getInstance().player.sendSystemMessage(Component.literal(qrCodeFile.getAbsolutePath()));
                }


            } catch (Exception e) {
                if (Minecraft.getInstance().player != null)
                    Minecraft.getInstance().player.sendSystemMessage(Component.literal("QR 產生失敗 " + e.getMessage()));
            }
        }


    }
}
