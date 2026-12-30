# 暗夜时钟 NightClock v1.9

把一台老安卓手机变成床头大字时钟：纯黑背景、超大数字、随环境光自动调光、显示时段、颜色自定、支持简体中文 / English。无第三方库、无网络权限、无广告。

## 下载

- **NightClock.apk**（见本页 Release Assets）：353,907 字节（≈ 346 KB）
- 版本：versionCode 14 / versionName 1.9
- 系统：Android 4.4（API 19）及以上，targetSdk 35
- SHA-256：`ce912094cd73cbbfc358216694c16c6c0aa037efb5126cd21d6fb9fc19d32389`
- 签名证书 SHA-256：`1cfcf6eed8de54b08b9eba4853acdfe8dad7fa7eac318d7fb88850b18c6612b2`（个人侧载证书，与 v1.7 / v1.8 相同，可直接覆盖升级）

安装：`adb install -r NightClock.apk`，或把 APK 拷到手机点击安装（需允许「未知来源」）。

## 本版内容

- **中英文双语（简体中文 / English）**：设置页最上方新增「语言 · Language」卡片，可选 跟随系统（默认）/ 中文 / English，点选立即生效、无需重启——设置页就地重建，主时钟、预览、样式说明、充电管理文案、页脚同步切换；日期格式随语言变化（`12月30日 星期三` ↔ `Wed, Dec 30`，带年份 `Wed, Dec 30, 2026`）；英文系统下应用名显示为 NightClock。
- **翻页卡：秒数变成第三张同样的卡**：显示秒时是时 · 分 · 秒三张等大的翻页卡（与小时 / 分钟卡相同的圆角卡、Rubik 数字、切线、唇边与铰链缺口），不再使用分钟卡右侧的小号秒数字；关闭「显示秒」时仍是两张卡；12 小时制的 AM/PM 仍在小时卡左下角。
- **翻页卡：分体翻页动画**：每次数字变化播放 430 ms 的经典翻页牌动作——上半张旧数字沿中线翻落并逐渐压暗，露出新数字的上半；随后下半张新数字从折线处翻下盖住旧数字的下半。只有真正变化的卡片才翻（秒卡每秒，分卡 / 小时卡在进位时）。
- **应用截图**：`docs/screenshots/` 新增 18 张真机截图（9 种时钟样式、中文与英文设置页、时 · 分 · 秒三卡翻页钟与翻页动画逐帧拼图），本页下方内嵌一部分。
- 其余功能与 v1.8 相同：九种时钟样式（涂鸦 / 胖圆 / 衬线为 G3 连续曲线）、时钟大小滑块、自动亮度防闪烁延迟、显示时段外黑屏待机不熄屏、Material 3 设置页与 Hex 颜色输入、不 root 方案说明、常亮 / 默认桌面 / 盖锁屏、root 充电管理（80% 停 / 20% 启）。

## 截图

均为 v1.9 在 Redmi K30 Ultra（2400×1080 横屏，Android 12 / MIUI 14）上的真机截图，全部 18 张见仓库 [docs/screenshots](https://github.com/detectivelz/NightClock/tree/v1.9/docs/screenshots)。

**翻页卡（时 · 分 · 秒三张等大的卡）**

![翻页卡：时 · 分 · 秒三张同样的翻页卡](https://raw.githubusercontent.com/detectivelz/NightClock/v1.9/docs/screenshots/03-flip-cards.png)

**翻页动画逐帧（21:08:59 → 21:09:00：上半张旧数字翻落压暗，随后下半张新数字翻下；小时卡 21 不动）**

![翻页动画逐帧](https://raw.githubusercontent.com/detectivelz/NightClock/v1.9/docs/screenshots/18-flip-animation.png)

| 中文界面 | English |
| --- | --- |
| ![液晶时钟](https://raw.githubusercontent.com/detectivelz/NightClock/v1.9/docs/screenshots/01-home-lcd.png) | ![English clock：Wed, Dec 30](https://raw.githubusercontent.com/detectivelz/NightClock/v1.9/docs/screenshots/14-english-clock.png) |
| ![设置页：语言 · Language](https://raw.githubusercontent.com/detectivelz/NightClock/v1.9/docs/screenshots/10-settings-zh-top.png) | ![Clock Settings](https://raw.githubusercontent.com/detectivelz/NightClock/v1.9/docs/screenshots/15-settings-en-top.png) |
| ![充电管理](https://raw.githubusercontent.com/detectivelz/NightClock/v1.9/docs/screenshots/12-settings-zh-charging.png) | ![Charging](https://raw.githubusercontent.com/detectivelz/NightClock/v1.9/docs/screenshots/17-settings-en-charging.png) |

## 签名说明

仓库不包含签名密钥（`nightclock.keystore` 已列入 `.gitignore`）。Release 中的 APK 使用作者的个人证书签名，仅用于个人侧载；自行构建请自备 keystore 并通过 `NC_KS_PASS` 环境变量提供密码，详见 README「重新编译」。

完整功能说明、参考图实测数据与逐项验证记录见 [README.md](README.md)。

---

# NightClock v1.9 (English)

A lightweight app that turns an old Android phone into a bedside clock: pure black background, huge digits, ambient-light auto dimming, display schedule, custom colour, and a 简体中文 / English interface. No third-party libraries, no network permission, no ads.

## Download

- **NightClock.apk** (Release asset): 353,907 bytes
- versionCode 14 / versionName 1.9
- Android 4.4 (API 19) and above, targetSdk 35
- SHA-256: `ce912094cd73cbbfc358216694c16c6c0aa037efb5126cd21d6fb9fc19d32389`
- Signing certificate SHA-256: `1cfcf6eed8de54b08b9eba4853acdfe8dad7fa7eac318d7fb88850b18c6612b2` (personal sideload certificate, same as v1.7 / v1.8 — upgrades in place)

Install with `adb install -r NightClock.apk`, or copy the APK to the phone and tap it (allow "Unknown sources").

## What's new

- **Chinese / English interface**: a new "语言 · Language" card at the top of Settings with System (default) / 中文 / English. Switching takes effect immediately without restarting — the settings page is rebuilt in place, and the clock, preview, style hints, charging status texts and footer all switch together. The date line follows the language (`12月30日 星期三` ↔ `Wed, Dec 30`, with year `Wed, Dec 30, 2026`), and the app is named **NightClock** on English systems.
- **Flip Cards: seconds are now a third identical card**: with "Show seconds" on, the clock shows three equal flip cards — HH · MM · SS — using the same rounded card, Rubik digits, split line, lip and hinge notches; the small seconds next to the minute card are gone. With seconds off it is still two cards. In 12-hour mode AM/PM still sits in the hour card's lower-left corner.
- **Flip Cards: split-flap animation**: every digit change plays a 430 ms split-flap flip — the upper leaf with the old digit falls along the split line and darkens, revealing the top half of the new digit; then the lower leaf with the new digit swings down over the old bottom half. Only cards whose digits actually change flip (the seconds card every second, minutes and hours when they carry).
- **Screenshots**: 18 real-device screenshots in `docs/screenshots/` — all nine clock styles, the Chinese and English settings pages, the three-card flip clock and a frame-by-frame montage of the flip animation. A selection is embedded above.
- Everything else is the same as v1.8: nine clock styles (Marker / Bubble / Serif are G3-continuous curves), clock size slider, anti-flicker brightness delay, black standby outside the display schedule without letting the screen sleep, Material 3 settings with Hex colour input, non-root charging notes, keep-awake / default home / show over lock screen, and root-only charging control (stop at 80%, resume at 20%).

Full details and verification logs are in [README.md](README.md) (Chinese).
