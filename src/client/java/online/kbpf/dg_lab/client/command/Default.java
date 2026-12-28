package online.kbpf.dg_lab.client.command;

import online.kbpf.dg_lab.client.entity.DGStrength;
import online.kbpf.dg_lab.client.Tool.DGWaveformTool;
import online.kbpf.dg_lab.client.Config.ModConfig;
import online.kbpf.dg_lab.client.Config.StrengthConfig;
import online.kbpf.dg_lab.client.webSocketServer.webSocketServer;
import online.kbpf.dg_lab.client.createQR.ToolQR;
import com.google.gson.Gson;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.minecraft.network.chat.Component;

import java.net.InetAddress;
import java.net.UnknownHostException;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;


public class Default {

    private Default(){}

    public static void register(ModConfig modConfig, StrengthConfig StrengthConfig, webSocketServer webSocketServer){
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> dispatcher.register(literal("dglab")
                        .executes(context -> {
                                    context.getSource().sendFeedback(Component.literal("掃碼後確認雙通道歸零，使用 /dglab arm <A上限> <B上限>，按 P 停止"));
                                    context.getSource().sendFeedback(Component.literal("默认使用按键O打开配置页面"));
                                    return 1;
                                }
                        )
                        .then(literal("stop").executes(context -> {
                            webSocketServer.emergencyStop();
                            context.getSource().sendFeedback(Component.literal("已停止，重新啟用須掃碼配對"));
                            return 1;
                        }))
                        .then(literal("arm").then(argument("maxA", IntegerArgumentType.integer(0, 200))
                                .then(argument("maxB", IntegerArgumentType.integer(0, 200)).executes(context -> {
                                    boolean ok = webSocketServer.arm(IntegerArgumentType.getInteger(context,"maxA"),
                                            IntegerArgumentType.getInteger(context,"maxB"));
                                    context.getSource().sendFeedback(Component.literal(ok ? "已啟用，按 P 停止" :
                                            webSocketServer.status() + "。請確認配對、雙通道歸零及上限"));
                                    return ok ? 1 : 0;
                                }))))
                        .then(literal("createQR")
                                .executes(context -> {
                                    ToolQR.CreateQR();
                                    return 1;
                                }))
                        .then(literal("Strength").then(literal("get")
                                        .executes(context -> {
                                            context.getSource().sendFeedback(Component.literal(new Gson().toJson(webSocketServer.getStrength(), DGStrength.class)));
                                            return 1;
                                        }))
                                .then(literal("set").then(argument("AStrength", IntegerArgumentType.integer()).then(argument("BStrength", IntegerArgumentType.integer()).executes(context -> {
                                    webSocketServer.sendStrengthToClient(IntegerArgumentType.getInteger(context, "AStrength"), 2, 1);
                                    webSocketServer.sendStrengthToClient(IntegerArgumentType.getInteger(context, "BStrength"), 2, 2);
                                    return 1;
                                })))))
                        .then(literal("WebSocketServer")
                                .then(literal("start").executes(context -> {
                                    try {
                                        InetAddress localhost = InetAddress.getLocalHost();
                                        String ipAddress = localhost.getHostAddress();
                                        context.getSource().sendFeedback(Component.literal("本地ip:" + ipAddress));
                                        context.getSource().sendFeedback(Component.literal("请确保连接的手机和此客户端在同一局域网下"));
                                    } catch (UnknownHostException e) {
                                        throw new RuntimeException(e);
                                    }

                                    webSocketServer.ensureStarted();
                                    return 1;
                                }))
                                .then(literal("AutoStart")
                                        .executes(context -> {
                                            if (modConfig.getAutoStartWebSocketServer()) context.getSource().sendFeedback(Component.literal("自动启动已开启"));
                                            else context.getSource().sendFeedback(Component.literal("自动启动未开启"));
                                            return 1;
                                        })
                                        .then(argument("boolean", BoolArgumentType.bool())
                                                .executes(context -> {
                                                    modConfig.setAutoStartWebSocketServer(BoolArgumentType.getBool(context, "boolean"));
                                                    modConfig.savaFile();
                                                    return 1;
                                                }))
                                )


                        )
                        .then(literal("config")
                                .executes(context -> {
                                    context.getSource().sendFeedback(Component.literal("受伤时每半心增加的强度值A:" + StrengthConfig.getADamageStrength() + "B:" + StrengthConfig.getBDamageStrength()));
                                    context.getSource().sendFeedback(Component.literal("没受伤多长时间开始下降强度A:" + StrengthConfig.getADelayTime() + "B:" + StrengthConfig.getBDelayTime()));
                                    context.getSource().sendFeedback(Component.literal("下降强度时每次的间隔时间A:" + StrengthConfig.getADownTime() + "B:" + StrengthConfig.getBDownTime()));
                                    context.getSource().sendFeedback(Component.literal("下降强度时每次的降低强度数值A:" + StrengthConfig.getADownValue() + "B:" + StrengthConfig.getBDownValue()));
                                    context.getSource().sendFeedback(Component.literal("一般遊戲刻為 50ms"));
                                    return 1;
                                })
                                .then(literal("set")
                                        .then(literal("DamageStrength")
                                                .then(argument("ADamageStrength", FloatArgumentType.floatArg()).then(argument("BDamageStrength", FloatArgumentType.floatArg())
                                                        .executes(context -> {
                                                            StrengthConfig.setADamageStrength(FloatArgumentType.getFloat(context, "ADamageStrength"));
                                                            StrengthConfig.setBDamageStrength(FloatArgumentType.getFloat(context, "BDamageStrength"));
                                                            StrengthConfig.savaFile();
                                                            return 1;
                                                        })
                                                ))
                                        )
                                        .then(literal("DelayTime")
                                                .then(argument("ADelayTime", IntegerArgumentType.integer()).then(argument("BDelayTime", IntegerArgumentType.integer())
                                                        .executes(context -> {
                                                            StrengthConfig.setADelayTime(IntegerArgumentType.getInteger(context, "ADelayTime"));
                                                            StrengthConfig.setBDelayTime(IntegerArgumentType.getInteger(context, "BDelayTime"));
                                                            StrengthConfig.savaFile();
                                                            return 1;
                                                        })
                                                ))
                                        )
                                        .then(literal("DownTime")
                                                .then(argument("ADownTime", IntegerArgumentType.integer()).then(argument("BDownTime", IntegerArgumentType.integer())
                                                        .executes(context -> {
                                                            StrengthConfig.setADownTime(IntegerArgumentType.getInteger(context, "ADownTime"));
                                                            StrengthConfig.setBDownTime(IntegerArgumentType.getInteger(context, "BDownTime"));
                                                            StrengthConfig.savaFile();
                                                            return 1;
                                                        })
                                                ))
                                        )
                                        .then(literal("DownValue")
                                                .then(argument("ADownValue", IntegerArgumentType.integer()).then(argument("BDownValue", IntegerArgumentType.integer())
                                                        .executes(context -> {
                                                            StrengthConfig.setADownValue(IntegerArgumentType.getInteger(context, "ADownValue"));
                                                            StrengthConfig.setBDownValue(IntegerArgumentType.getInteger(context, "BDownValue"));
                                                            StrengthConfig.savaFile();
                                                            return 1;
                                                        })
                                                ))
                                        )
                                )
                        )
                        .then(literal("test")
                                .then(argument(("text"), StringArgumentType.string()).executes(context -> {
                                    context.getSource().sendFeedback(Component.literal(DGWaveformTool.TextToWaveform(StringArgumentType.getString(context, "text"))));
                                    return 1;
                                }))
                                .then(literal("send").then(argument(("text"), StringArgumentType.string()).executes(context -> {

                                    webSocketServer.sendDGWaveForm(DGWaveformTool.TextToWaveform(StringArgumentType.getString(context, "text")), 1);
                                    return 1;
                                }))))


        ));
    }
}
