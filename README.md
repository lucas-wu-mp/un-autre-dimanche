# 又一个星期日 · Un autre dimanche

一个关于两次到访、同一幅画与四年光阴的空间游戏。共享空间展陈修拉的画，进入 Full Stage 后能漫步、骑行、划桨、展翼、拾光与拍照。所有运算和内容均在本地完成。公开版结尾为插画，未放入作者私人照片。

## 构建

仓库根目录就是 Android Gradle 工程。使用 JDK 17、Android SDK 35、Gradle 8.13，依赖见 settings.gradle 与 app/build.gradle。打开根目录后运行 `./gradlew :app:testDebugUnitTest :app:assembleDebug`。开发包位于 `app/build/outputs/apk/debug/app-debug.apk`，可用 PICO 开发者工具安装到已授权的兼容 arm64 设备或模拟器。执行 `./gradlew :app:assembleRelease` 产出未签名包，按赛事渠道完成正式构建与签名。仓库不包含私钥。运行时需要 PICO 空间系统，普通 Android 手机不适用。

## 操作

在窗中点画作或「细看原画」打开局部放大镜。点「走进画里」，用空间指针选择按钮。点击前进，再点可停。点「加速」会前进并提速，再点「常速」降速。「第一人称」和「跟拍」可切换。两侧转向每次 15°。栈桥附近可换乘，向下拖动划桨，或连续划。展翼飞行，再点收翼。六点日光后在第二个栈桥靠岸，和挥手的人打招呼，接过相机，拖动调整构图，按下快门。可返回展厅或继续逛。暂停可减速、调高低、转身、退一步、回栈桥、静音。重入可续游。

## 结构与验证

Journey.kt 管理移动、交互、积分与序列化。Riverside.kt、Repertoire.kt 读取本地网格、贴图、动作片段并在空间中绘制。Gallery.kt 和 PaintedStage.kt 管理窗口、场景和交互。资源预先导出，Android 构建无需启动网页或安装 Node。素材及许可见 app/src/main/assets/credits.txt、FONT-LICENSE.txt 和 THREE-LICENSE.txt。兼容性、刷新率、双眼显示、手柄和捏合操作需要用目标 PICO Space Pro 再测。模拟器的输入与帧回调不能替代真机验收。
