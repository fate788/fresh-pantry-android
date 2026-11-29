# 鲜期

鲜期是一款原生 Android 家庭食材管理应用。买回来的食材记下名称、数量、储存位置和包装上的到期日。食材按日期排列，首页可筛出已到期或两天内到期的记录。用完后将它移出清单。购物清单可随手添加，买到后打勾。

[Android APK](https://fate788.github.io/personal-blog/downloads/fresh.apk) · [网页体验](https://fate788.github.io/personal-blog/demos/fresh/index.html?v=1.0) · [博客作品页](https://fate788.github.io/personal-blog/projects/fresh/index.html)

![鲜期实屏](docs/preview.webp)

## 使用

- **食材**：添加、编辑、按冷藏／冷冻／常温分类，或筛选临期。日期由你按包装标示填写。
- **购物**：逐项记录，已买可以勾选或取消勾选，也可以删除。再次添加已购的同名商品，会把它放回待买清单。
- **设置**：到期提醒默认关闭。开启后，系统会在每天预计 19:00 之后检查已过期、今天或明天到期的食材。通知无提示音，送达时间由 Android 调度。Android 13 或更新系统会在开启时请求通知权限。 [Android 定时任务](https://developer.android.com/develop/background-work/services/alarms) · [通知权限](https://developer.android.com/develop/ui/views/notifications/notification-permission)

应用在设备上的 SQLite 保存食材和购物数据，无登录、无网络请求。首次打开是空清单，示例需要手动添加。

## 构建

可安装的体验包使用调试签名，最低支持 Android 8.0。自行构建需要 JDK 17 与 Android SDK 35。Windows 用 `gradlew.bat`，Linux 和 macOS 用 `./gradlew`。

```sh
./gradlew :app:assembleDebug
npm run build:preview
```

Android APK 位于 `app/build/outputs/apk/debug/app-debug.apk`。网页构建需要 Node.js 22，双击 `dist/index.html` 可离线查看。浏览器体验支持记录、编辑、筛选、用完撤销和购物清单，手机提醒由 Android 应用提供。

Android 15 模拟器的验收包含飞行模式录入、强制关闭后恢复、两天内筛选、购物勾选持久化、通知授权和调度登记。另用独立测试程序触发正式应用的接收器，核对静默送达、日期范围、移除后排除和同日去重。 [APK 校验值与验收记录](docs/verified-emulator.json) · [通知验收记录](docs/verified-reminder.json)
