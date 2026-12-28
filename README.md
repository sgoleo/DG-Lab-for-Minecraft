# DG-LAB for Minecraft · 1.4.0

本分支採用 Gradle 9.8.2 與 Loom 1.19.7，對應 Minecraft 26.4.1、Java 25、Fabric Loader 0.20.1、Fabric API 0.170.1+26.4.1。請安裝 build/libs 中沒有 sources 後綴的 JAR。其他遊戲版本請選擇對應分支。

## 配對與停止

請先閱讀[官方安全須知](https://github.com/dungeonlab-open/dglab-bluetooth-protocol/blob/main/safety-notices/coyote.md)。使用者須清醒、同意且能隨時停止。若程式無回應或連線中斷，請直接關閉裝置電源。通訊失敗時無法保證最後的停止指令送達。

1. 在遊戲內按 O，開啟連接設定。傳統協定使用 V3，新版 DG-LAB 4 App 可選 V4。這兩個選項都只處理一個 App 和一台郊狼 3.0。
2. 確認區域網路位址與連接埠。內建服務使用明文 WebSocket，預設監聽 9999，僅在可信任的私有網路使用，請勿轉發至公網。變更監聽埠後須儲存並重啟。
3. 建立 QR 即會啟動服務。用 App 掃描遊戲目錄的 QR.png，配對碼兩分鐘內有效。每次停止、失聯或重新啟動後都要重新產生。請勿分享 QR。
4. 先在 App 將兩通道歸零。閱讀強度設定後在遊戲輸入 `/dglab arm <A上限> <B上限>`。上限不得超過 App 回報值，設為 0 可停用該通道。每次連線都須重新授權，從最低強度開始。
5. 在遊戲中按 P、使用 `/dglab stop` 或按設定頁的停止按鈕。雙人模式的第二位玩家離線、離開世界及客戶端關閉也會停止。雙人模式需先啟用連線並確認第二位玩家在線。

V4 依據 [dglab-kit](https://github.com/dungeonlab-open/dglab-kit/tree/8a60e21dbbfc422de84583cdeef6190a36716df5/src/socket/v4) 與 [SDK 伺服器](https://github.com/dungeonlab-open/dglab-websocket-server) 實作。支援會話握手、裝置快照、增量更新、RPC 逾時及清除。官方將 props 定義為開放物件，現有解析接受 intensity 或 strength、softLimit 或 intensityLimit 的 A/B 物件或雙元素陣列。未收到完整數值、裝置不相容或有多台郊狼時不會啟用。若 App 版本未提供這些欄位，請使用 V3 相容模式。

V3 依據[簡易 WebSocket 協定](https://github.com/dungeonlab-open/dglab-websocket-simple/blob/main/socket/v2/README.md)。按鈕回饋不改變強度。每個波形最多 100 幀，送出時拆包以符合 1950 字元限制。設定檔位於 config/dg-lab。

## 建置及驗證

以 JDK 25 執行 `./gradlew build`，Windows 使用 `.\gradlew.bat build`。測試包含 V3、V4 模擬 App、本機 TCP 連線和波形驗證，不需要硬體。開發客戶端可使用 `./gradlew runClient`。測試不代表官方認證或實體裝置驗證。

## 設定畫面

以下為舊版畫面參考，按鈕可能有異動。

### Mod Main Screen

*   Open with O by default.

*   模組控制介面 - 預設按 O，可在按鍵設定中更改

    ![主界面](https://media.forgecdn.net/attachments/description/1233394/description_ef8b7ac2-2f7a-47f2-a29b-aef98a69dd5c.png)


### Strength Configuration Screen

*   Configure all strength options for the mod here.

*   強度設定界面 - 可以配置模组所有强度相關設定

    ![强度设置界面](https://media.forgecdn.net/attachments/description/1233394/description_82352ad5-36c3-4e84-a0c9-a2b62ae6f887.png)


### Connection Settings Screen

*   Configure and manage links to DG_LAB terminals.
*   連接設定界面 - 管理與DG_LAB终端的連接設定
    ![连接设置界面](https://media.forgecdn.net/attachments/description/1233394/description_11790b39-1f10-4d15-aee8-48967c894144.png)

### Waveform Settings

*   Configure waveforms to be sent under different conditions.

*   波形設定界面 - 設定各種情況下發送的波形

    ![波形设置界面](https://media.forgecdn.net/attachments/description/1233394/description_7be6e87c-5e7f-44e2-ba5e-ca039a8d8ba8.png)


### Waveform Customization

*   Set detailed waveform parameters. Accessible from the Waveform Settings screen.

*   波形自定義界面 - 設定發送的波形具體參數。在波形設定界面内打開

    ![波形自定义界面](https://media.forgecdn.net/attachments/description/1233394/description_f2ab6882-1783-40d8-86f2-35e8b1a3a8aa.png)
