# GY CrossKit InAppMessage

在 Kuikly 根窗口展示弹窗或横幅。一个控制器管理同一会话的页面限制、优先级、展示前检查和倒计时。可以只用它展示本地公告，无需推送账号、网络、系统通知权限或业务路由。

当前为 **0.1.0 本地开发版**，尚未发布 SDK。基于 Kotlin 2.2.21-1.0.0、Kuikly 2.31.0-2.0.21-ohos 和 ui-components 1.0.0。Android minSdk 24、compileSdk 36、Java 11 字节码，另提供 iosArm64、iosSimulatorArm64、iosX64、ohosArm64 的 KMP 变体。原生系统版本和渲染器跟随宿主 Kuikly。没有独立 Pod、HAR 或系统通知接收器。

## 快速接入

先见[本地验证](#本地验证)。在宿主 Gradle 中将 `com.github.gycrosskit.in-app-message` 限定到本地 `build/maven`，并为 ui-components 提供 JitPack 仓库。完整配置和用例见[独立工程](verification-consumer/settings.gradle.kts)及[可编译示例](verification-consumer/src/commonMain/kotlin/Example.kt)。

```kotlin
commonMain.dependencies {
    implementation("com.github.gycrosskit.in-app-message:in-app-message:0.1.0")
}
```

所有入口在主线程调用。每个账号会话持有一个控制器，在当前可见根窗口的 ProvideKuiklyTheme 和全屏 Box 中最后挂载一次。宿主负责上报实际栈顶、前后台、系统授权框和互斥浮层，切勿在页面重组时反复提交消息。

```kotlin
import io.github.gycrosskit.inappmessage.*

val notices = InAppMessageController()

// 在根窗口的 Composable 中调用
InAppMessageHost(notices, DisplayContext(page = currentPage, blocked = !foreground || occupied)) {
    if (it.action == Action.Primary) openNotice(it.id)
}

// 在本地业务事件中提交
notices.submit(Banner("maintenance", "今晚 22 点进行系统维护"))
notices.submit(MessageDialog(
    id = "event-42", title = "活动提醒", text = "活动已开始",
    negativeText = "我知道了", positiveText = "立即进入",
    priority = 80, pages = PageRule.Include(setOf("HOME", "MINE")),
))
```

## 生命周期与接入约定

- 默认允许本地消息。远程消息通过构造参数 `beforeShow` 提交挂起检查。宿主按 ID 查业务数据，设置网络超时，向后端原子领取，并在返回前复核会话、场次及点击状态。相同请求结果未知时由宿主复用 requestId，组件不自行重试网络或持久化。
- `Decision.Allow` 消耗本会话本 ID 的机会。领取完成时已不安全则放弃。拒绝用 `Reject` 移除当前候选。暂时失败用 `Defer`，等待上下文变化或同 ID 重新提交，异常同样延后。单次只检查一条，其他符合条件的消息可以跳过已延后项。
- 未知页传 null。隐私、登录、支付、播放器、画中画、后台等由宿主传 blocked。若远端页面规则、模板或页面标识无法识别，宿主应跳过该消息，不能降级为 All。Include 和 Exclude 的页面集合必须非空。按优先级降序，同级按首次提交顺序，已显示项不被抢占。
- 相同 ID 在展示前合并并复核最新规则，展示后不重置倒计时。改变业务目标需换 ID。有效期 `expiresAtMillis` 是按客户端时钟换算的毫秒时间戳。关播、权限变化或通知点击抢占时由宿主调用 `remove(id)`，可取消在途检查及展示，不模拟用户关闭。退出账号或切换环境时调用 `clear()`，取消所有工作并重置已消费记录，宿主必须拦截旧账号迟到数据。
- 窗口重建复用控制器。卸载时释放回调、定时器和在途检查，重新挂载复核期限和上下文。切后台要主动更新 blocked，不能只卸载。进程退出后由宿主重新查询。跨设备去重及同场约束归服务端。

## 展示与回调

`Visible` 表示内容已进入组合，不代表用户确实看到。弹窗返回键等同次按钮，蒙层不关闭，不自动消失。主按钮触发 `Primary`，省略 positiveText 可仅展示关闭操作。横幅整卡点击关闭，最多三行，显示 5 秒。用户关闭、横幅超时和可见后进入受限页面触发 `Closed`。业务截止触发 `Expired`，可能发生在可见之前。按钮文案、标题及本地化由宿主提供。

```kotlin
val remote = InAppMessageController { message ->
    when {
        !sessionReady() -> Decision.Defer
        claimAndRecheck(message.id) -> Decision.Allow
        else -> Decision.Reject
    }
}
```

示例中的 sessionReady、claimAndRecheck、openNotice 均由宿主实现。建议记录 ID、领取结果和 action，不把正文、凭据或跳转链接作为去重键。点击后需要实时校验的业务由宿主处理。

## 本地验证

在具备 JDK 21、Android SDK、Xcode 和鸿蒙 KMP 工具链的 Mac 上执行 `bash scripts/verify.sh`。脚本仅生成本地 Maven 制品，验证元数据和依赖，运行 Android 单元测试、独立 APK 打包、iOS 编译及模拟器 framework 链接、鸿蒙 KMP 编译，并检查推送依赖与合并清单。首次构建需要获取依赖。消费工程是编译探针，无可启动 Activity。真实窗口、返回键、读屏、键盘、大字号和跨端渲染需在实际宿主验收。

[变更记录](CHANGELOG.md) · [Apache License 2.0](LICENSE)

[平台与维护说明](docs/功能与平台差异.md) · [问题反馈](https://github.com/gycrosskit/in-app-message/issues) · [版本记录](https://github.com/gycrosskit/in-app-message/releases)
