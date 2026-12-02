# RideKit

Android 手机记录骑行，小米手环 7 显示骑行数据。开始、暂停、继续和结束统一在手机操作。

**v0.2.3 预发布：已验证真机 BLE 双向数据通道，尚未完成全部功能验收。**

## 下载与安装

- [Android 手机 APK](releases/v0.2.3/RideKit-0.2.3-ble-handshake.apk)：Android 11 及以上。
- [小米手环 7 BIN](releases/v0.2.3/RideKit-Band7-0.2.0-test.bin)：手环端本轮未变更，版本号仍为 0.2.0。
- [SHA-256 校验](releases/v0.2.3/SHA256SUMS.txt)

下载 APK 到手机安装；在 Gadgetbridge 的文件安装程序中选择 BIN。设备忙于同步时，等待同步结束再安装。
此手环包针对小米手环 7（Zepp OS 1.0），其他型号未验证。无需解绑或恢复出厂。

## 必须配置的数据通道

1. 用 Gadgetbridge 配对手环，在设备设置 → 开发者设置打开 BLE Intent 的 GATT 交互与通知回传。
2. **「低功耗蓝牙特征」填写 `00000017-0000-3512-2118-0009af100700`。不要留空订阅全部特征。**
3. 「低功耗蓝牙 API 包」填写 `cn.william.ridekit`，随后断开重连；必要时重启 Gadgetbridge。
4. 在 RideKit 设置中填写手环蓝牙地址，选择实际安装的 Gadgetbridge 版本并保存。
5. 手环打开 RideKit，手机授权精确位置并开始骑行。只有出现「手环已确认同步」才代表收到了应用回执。

已验证组合：小米手环 7 固件 **2.2.0.1**、Gadgetbridge **2026.11.1**。
通知筛选为空时，该测试手机出现 BLUETOOTH_PRIVILEGED 异常，Gadgetbridge 工作线程退出并停在认证中；限定 0017 后初始化和数据往返恢复。
BLE Intent 是 Gadgetbridge 的可选接口，请仅在需要时启用。[官方接口说明](https://gadgetbridge.org/internals/automations/intents/)

## 功能与限制

- 深色手机码表：实时速度、里程、均速和时长；历史与 GPX 导出。
- 手环只读展示速度、里程、均速、时长、心率及踏频扩展位，含数据有效性和临时提醒。
- 踏频仅预留，未实现传感器接入。无有效传感器数据时显示 `--`。
- 补水、测试通知、导航通知转发集中在设置页。
- 超过约 6 秒没有新定位时速度显示 `--`。室内 GPS 容易丢失，时长仍累计，里程可能少计。
- 已实现快照恢复和亮屏管理；手环系统仍可能在熄屏后销毁应用。真实熄屏恢复、心率、震动、户外精度、长期后台运行及导航仍待验收。
- 数据保存在手机本地；无账号或自建云服务。GPS/蓝牙功能不等于专业安全设备。

## 构建与测试

Windows：Python 3.10+、Node.js、JDK 21、Android SDK Platform 35 / Build Tools 35.0.0。

```powershell
python -m pip install --target .build-deps Pillow qrcode==8.2
python build_windows.py --sdk C:/Android/Sdk --jdk C:/Java/jdk-21 --work build --output dist --pydeps .build-deps
javac -encoding UTF-8 -d build/tests android/src/cn/william/ridekit/BandProtocol.java tests/BandProtocolTest.java android/src/cn/william/ridekit/RideMath.java tests/RideMathTest.java android/src/cn/william/ridekit/BleDiagnostics.java tests/BleDiagnosticsTest.java
java -cp build/tests cn.william.ridekit.BandProtocolTest build/band-frame.bin
java -cp build/tests cn.william.ridekit.RideMathTest
java -cp build/tests cn.william.ridekit.BleDiagnosticsTest
node tests/band.test.cjs build/band-frame.bin
```

构建会在指定 work/private 生成本地开发签名密钥，密钥不在仓库中。自行构建的签名与下载包不同；签名冲突时先导出轨迹，不要直接卸载丢数据。当前下载包沿用 0.2.x 测试签名。
Linux 构建脚本和 windows/ 旧安装器保留供参考，本次发布请使用上述构建命令或直接安装文件。

## 验证与反馈

见 [验证范围](validation.json)、[协议说明](PROTOCOL.txt)、[更新记录](CHANGELOG.md)。反馈请附设备型号、固件、Gadgetbridge 版本及状态文字；不要公开认证密钥、MAC、定位轨迹或完整未脱敏日志。

## 授权

RideKit 主体代码的开源许可证尚未指定；公开仓库不代表已授予任意再分发许可。第三方 ZMake 保留原有 GPL-3.0 许可证，详见 [第三方说明](THIRD_PARTY_NOTICES.md)。
