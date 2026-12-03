<p align="center">
  <img src="docs/assets/logo.svg" width="112" height="112" alt="漫流 QuietFlow" />
</p>

<h1 align="center">漫流 · QuietFlow</h1>

<p align="center">
  开源,零追踪，无妥协的基于 Material Design 3重新设计的独立漫步者蓝牙耳机控制客户端。
</p>

<p align="center">
  <a href="https://github.com/pgntgz/QuietFlow/releases/latest"><img src="https://img.shields.io/github/v/release/pgntgz/QuietFlow?label=Download%20APK&logo=github&color=006874" alt="Download Latest Release" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPLv3-blue.svg" alt="License: GPL v3" /></a>
  <img src="https://img.shields.io/badge/Language-Kotlin-7F52FF.svg?logo=kotlin&logoColor=white" alt="Language: Kotlin" />
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84.svg?logo=android&logoColor=white" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Telemetry-Zero-006874.svg" alt="Zero Telemetry" />
</p>

---

## 简介
漫流一款开源的蓝牙耳机控制软件，它在尝试成为臃肿的蓝牙耳机控制软件们的开源替代品。

漫流以GPL-3.0-or-later授权开放全部源代码，漫流的能实现只通过基本的蓝牙协议实现。作为自由软件漫流不含任何追踪器与广告（仅在需要时可选联网检查 GitHub 更新），漫流由此得以极致的轻量化。

漫流目前支持的目标是漫步者，**目前定位来看他是一个不错的漫步者替代前端。**因为找到比较多的机器做测试，并且从结果上来说他们大多使用非专有的协议，比较有利于适配工作。

*暂时无法确定对其他品类或漫步者本身可能存在的专有协议机器的适配计划。*

漫流的用户界面设计遵循Material Design 3设的计规范，采用Kotlin语言前端。漫流专为原生AOSP系统开发，你可以享受与andriod系统一致是设计语言的舒适体验。


---

## 界面预览

|                                音频控制                                |                                 设备页面                                  |                                 定制与设置                                  |
| :----------------------------------------------------------------: | :-------------------------------------------------------------------: | :--------------------------------------------------------------------: |
| <img src="docs/assets/preview_audio.png" width="240" alt="音频控制" /> | <img src="docs/assets/preview_device.png" width="240" alt="设备与防误触" /> | <img src="docs/assets/preview_settings.png" width="240" alt="定制与设置" /> |

---

## 功能概览

<!-- TODO: 按需删改功能要点 -->

* **模式切换**：降噪模式、EQ 预设、硬件游戏模式的切换。
* **设备接管**：锁定手机控制权（防误触回弹）、定时关机实时倒计时、提示音量。
* **本地自动化**：媒体播放联动降噪、应用前台感知、低电保护。
* **外观定制**：Material You 动态取色、5 套色板、纯黑深色模式与翻页动效切换。
* **ROOT增强**：虽然我知道用蓝牙耳机打音游有点弱智，但是我还是让他的延迟可以低一点

---
## ⚠️免责声明
漫流是由社区开发者支持的自由软件项目。**与漫步者或任何制造商品牌没有直接关系。** 漫流一个自由软件项目，探索蓝牙连接控制协议。**漫流没有任何可用性保障，也不负责使用过程中可能造成的设备损害**。尤其是其中一些依托root实现的功能，如果你不知道在做什么请不要开启。

漫流没有使用任何漫步者或任何制造商专有的图形资产。**漫流的控制协议实现全部来源于抓取明文的蓝牙控制协议本身**，适配过程中**并没有涉及**反编译专有APP，调用官方服务器 API，篡改设备本身固件等行为。

---
## 已适配机型

| 槽位 ID                         | 机型               | 传输 / 加密             | 协议文档                                                      |
| :---------------------------- | :--------------- | :------------------ | :-------------------------------------------------------- |
| `edifier_fit900nb`            | EDIFIER Fit900NB | RFCOMM / 明文         | [protocol-fit900nb.md](docs/protocol-fit900nb.md)         |
| `edifier_huazai_zero_pro`     | 漫步者•花再 Zero Pro  | RFCOMM / XOR `0xA5` | [protocol-zero-pro.md](docs/protocol-zero-pro.md)         |
| `edifier_huazai_zero_air_pro` | 花再 Zero Air Pro  | RFCOMM / 明文         | [protocol-zero-air-pro.md](docs/protocol-zero-air-pro.md) |
| `edifier_generic_rfcomm`      | 通用兼容模式           | RFCOMM 探测           | *(自适应探测)*                                                 |

---

## 如何协助适配机型

1. 连接未适配耳机，通过应用内「导出脱敏适配报告」选项导出特征与响应帧（会自动屏蔽真实 MAC与个人信息）。
2. 提交至 GitHub Issues 并附带耳机完整型号。
3. 如果具备抓包环境，可使用 [`scripts/decode_btsnoop.py`](scripts/decode_btsnoop.py) 解析后直接提交 PR。

---

## 开发与构建

```bash
./gradlew testDebugUnitTest assembleDebug assembleRelease
```

* **作者**：[blog](https://pgntgz.org/) · [GitHub](https://github.com/pgntgz) · [Discord](https://discord.com/users/1293906307232825497) · [Matrix](https://matrix.to/#/@pgntgz:tchncs.de)
* **参考致谢**：早期经典机型协议思路参考了 MIT 协议项目 [`wh201906/mEDIFIER`](https://github.com/wh201906/mEDIFIER)。

---

## 许可证

```text
本程序是自由软件：你可以再分发之和/或依照由自由软件基金会发布的 GNU 通用公共许可证修改之，
无论是版本 3 许可证，还是（按你的决定）任何以后版都可以。

发布该程序是希望它能有用，但是并无保障；甚至连可销售和符合某个特定的目的都不保证。
请参看 GNU 通用公共许可证，了解详情。

你应该随程序获得一份 GNU 通用公共许可证的复本。如果没有，请看 <https://www.gnu.org/licenses/>。
```
