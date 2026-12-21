# 深色模式动态壁纸 · Style B（极简晴空）动效与交互规格（MOTION_SPEC）

遵循 [安卓动态交互设计] 与 [浩科性能与交互流畅度标准]（仅驱动合成层属性，杜绝每帧重排或动态修改模糊半径；严格响应系统 `ANIMATOR_DURATION_SCALE` 减少动态效果开关）。

| 动效 ID | 页面/对象 ID | 目的 | 触发与前置状态 | 起始 → 目标状态 | 变化属性/锚点 | 时长与曲线 | 中断/反向与业务落点 | 减少动态效果替代 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `M-01` | `home / seg_override` | 表达「自动 / 强制日间 / 强制夜间」三段切换的空间连续性 | 点击任一分段按钮 | 白色高光滑块 `translationX` 从原段移至目标段，文字色切换 | `translationX` (px), `textColor` | `200ms`, `FastOutSlowInInterpolator` | 业务状态立即持久化并调用 `DarkWallpaperService.updateNightMode()`；连点时 `animate().cancel()` 直接向最新目标滑动 | 直接跳转至最终位置与字色 |
| `M-02` | `home / card_trigger_expand` | 切换触发规则（系统/定时/日出日落/四时段）展开对应参数面板 | 更改触发模式 | 对应配置区块平滑淡入/显隐 | `alpha` (`0→1`), `TransitionManager.beginDelayedTransition` (`AutoTransition`, `180ms`) | `180ms`, `DecelerateInterpolator` | 连续切换先取消旧过渡，最终可见性严格绑定 `preferencesGlobal.nightModeTrigger` | 无动画直接 `View.VISIBLE/GONE` |
| `M-03` | `global / primary_pill_cta` | 为「应用动态壁纸」「全屏预览」「保存」等核心胶囊提供轻盈实体按压反馈 | `ACTION_DOWN` / `ACTION_UP` / `ACTION_CANCEL` | `scaleX/Y: 1.0 → 0.975 → 1.0` | `scaleX`, `scaleY`, pivot 居中 | 按下 `90ms` / 松手 `130ms`, `DecelerateInterpolator` | 业务点击事件仍由原生 `OnClickListener` 提交，不依赖动画结束回调 | 仅保留原生轻触 Ripple |
| `M-04` | `fullscreen_preview / slot_switch` | 应用内全屏日夜/四时段对比切换柔和衔接 | 点击 `黎明/日间/黄昏/夜间` 或 `主屏/锁屏` | 预览层 `alpha: 1.0 → 0.72 → 1.0` + 顶部/底部状态栏文字对比色同步 | `alpha`, 中心锚点 | `90ms + 140ms`, `AccelerateDecelerateInterpolator` | 快速连点取消前动画，状态以最新 `currentSlot` 为准；点击画面 `180ms` 淡显/淡隐控制岛 | 直接替换内容无淡出 |
| `M-05` | `dialog / bottom_sheet` | 规则配置、多图轮播管理、更新弹窗的层级浮现 | 点击行项或手动检查更新 | 遮罩淡入 + 弹层底部/居中平滑展开 | `translationY`, `alpha` | 系统 Material 3 标准 `220ms` 入 / `180ms` 出 | 返回键与点击外部安全关闭且不丢已保存设置；异步导入/导出中禁止重复提交 | 系统减少动态效果自动降级淡变 |
| `M-06` | `service / unlock_blend` | 锁屏解锁进入主屏壁纸无缝视觉衔接 | 手机从锁屏解锁（开启独立锁屏与过渡动效） | `BlendImages` 驱动淡入淡出 / 微缩放 / 柔焦淡化 | `alpha` / `scale`（合成层 Canvas 60fps 节拍） | 可配置 `150–600ms`（默认 `280ms`），三次缓出 | 再次锁屏或尺寸旋转立即终止旧混合并直接重绘最新壁纸 | 关闭「解锁过渡」或系统关闭动画时直接切换 |
