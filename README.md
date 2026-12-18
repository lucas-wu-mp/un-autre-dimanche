# 又一个星期日 · Un autre dimanche

画上是星期日。第一次见它的那天，却是个星期一。

《又一个星期日》是为 PICO 空间系统设计的一段塞纳河漫游。灵感来自创作者相隔四年，在芝加哥艺术博物馆两次站到修拉同一幅画前的经历。可以在窗里放大看一块草地，再走进同一片树荫。沿途的日光会把你带到一个想请人拍照的年轻人身边。

## 在 PICO 中体验

- 应用为 Android Spatial，使用 Kotlin、Compose 与 PICO Spatial SDK 6.2.8。包名为 `studio.dimanche.returning`，1.0.0（1）。使用 PICO 空间系统的 arm64 模拟器或兼容设备，普通 Android 手机缺少对应运行环境。
- 共享空间内点画作或「细看原画」打开旁边的细节窗。将视线转向新窗，放大后拖动查看。绘画来自公版高清复制图，原画细节窗按需解码 7,680 × 5,112 图像。
- 选「走进画里」进入全空间。第二次可选「接着上次走」或「从头漫游」。第一次要装载场景，请等窗中提示出现后再操作。
- 通过系统空间指针选择按钮。可尝试看向按钮并捏合，或用手柄瞄准确认。请先坐稳，用低速体验。可以在暂停页选「慢一点」，不适时点「停下」或「暂停」。
- 轻点「向前走」持续前进，再点「停下」。在岸上可以上下自行车。左右转每次 15°。「加速」从静止也能起步，再点「常速」恢复巡航。「第一人称」和「跟拍」切换视角，保留位置和分数。
- 沿默认朝向前进到第一座栈桥，选「上船」。从「划桨」向下拖动划一次，斜向左下或右下可只划一侧。选「连续划」可放松双手。「展翼」起飞，离开桥身再「收翼」，落到水面会乘船。飞行时可升高，在暂停页可调高度。
- 每点日光加 10 分。拾起六点后到第二座红旗栈桥，选「靠岸」「打招呼」「接过相机」。可以拖动取景，调整远近，再「按下快门」。显影后可继续漫游或回到展厅翻看旧相簿。没有时间限制，错过码头可用「暂停 → 回栈桥」。
- 相机是剧情交互，不启用系统摄像头。结尾使用根据两次到访经历创作的插画。仅在应用本地保存旅程进度、相簿解锁和音量开关，运行时无须账号、联网、模型服务或额外下载。

## 构建与维护

仓库根目录就是单应用 Android Gradle 工程。使用 JDK 17、Android SDK 35，设置 ANDROID_HOME。Gradle Wrapper 8.13、AGP 8.13.2、Kotlin 2.0.0，minSdk 26，compileSdk 和 targetSdk 35。初次构建需要连接公开 Maven 源及 Gradle 分发服务。

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug
./gradlew assembleRelease
```

Windows 使用 gradlew.bat。开发测试包在 `app/build/outputs/apk/debug/app-debug.apk`。可通过 PICO 开发者工具安装到指定的已授权测试设备。Release 构建只输出一个未签名 APK 到 `app/build/outputs/apk/release/`，交由发布渠道签名。不要提交本机签名、local.properties 或令牌。

| 文件 | 作用 |
| --- | --- |
| DimancheApp.kt、Gallery.kt | 共享空间主窗、作品细节窗、旧相簿窗与进度 |
| PaintedStage.kt | 全空间场景、指针与拖动交互、暂停和生命周期 |
| Journey.kt | 运动、碰撞、换乘、视角、拾光、相遇与存档 |
| Repertoire.kt、Riverside.kt | 加载并复用网格、贴图与动作，绘制两岸，管理可见性和资源释放 |
| Riversong.kt | 环境声、音乐与操作反馈 |
| app/src/test | 十项自动测试，含首轮流程、存档、落地、快慢速、靠泊边界、靠泊边界、栈桥、遮挡、过桥与长序列随机操作 |

先在 Three.js 中搭建和验证轻量场景，再把本作网格、贴图、动作和布局导出到 `app/src/main/assets/river`。本仓库直接使用这些本地资源，在 PICO Spatial SDK 中运行场景与玩法。构建无需 Node 或 WebView。

素材和许可见 `app/src/main/assets/credits.txt`、`FONT-LICENSE.txt`、`THREE-LICENSE.txt`。画作为芝加哥艺术博物馆藏乔治·修拉《大碗岛的星期天下午》，图源 Wikimedia Commons。作品未获得馆方背书。

模拟器可验证流程，实机仍需检查对应系统版本上的双眼显示、追踪、交互、帧时、发热、退出恢复及连续运行稳定性。
