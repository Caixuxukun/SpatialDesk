# SpatialDesk 0.10.0 / Minecraft 26.4.1

使用 Java 25、Gradle 9.9.4、Loom 1.20.2、Loader 0.20.1 和 Fabric API 0.170.1+26.4.1。已对照客户端检查 Mixin 目标，核对 Iris 1.12.5 阴影回调签名。渲染测试使用新版 FrontendRenderPass 校验兼容和不兼容的子通道，底层 GPU 接口使用测试替身。未实测完整游戏、VDD 接管或具体光影画面。以下为 26.3 版本历史。

# 发布确认（2026-10-24）

用户在试用 0.9.9 后明确反馈“实测正确”，确认本次窗口阴影修复在其游戏环境生效。该结论来自用户实测，不代表自动化工具已覆盖全部光影包。以下为按版本记录的开发期验证状态。

# 0.9.9 验证记录（2026-10-24）

- 本机 latest.log 确认 0.9.8 在 BSL 和 iTRP 中都因颜色附件数量不匹配而停用阴影；尚未完成一次成功绘制提交。
- ENTITY_SNIPPET 缺少颜色目标声明，补充 ColorTargetState.DEFAULT，RGBA 全写、不混合。保留原版深度状态与双面绘制。
- WindowShadowPassTest 使用实际 FrontendRenderPass.setPipeline 验证：旧版空颜色状态列表稳定复现日志里的 IllegalStateException，修复版通过相同验证。仅底层 GPU 设备和纹理使用 stub，没有宣称执行真实 GPU 绘制。
- Gradle build 和 36 项测试通过，包含前两次的管线构造、真实着色器资源绑定检查，以及本次渲染通道兼容性检查。
- 尚未完成 Minecraft / BSL / iTRP 中实际 shadowtex / shadowcolor 像素和地面阴影视觉验证。

# 0.9.8 验证记录（2026-10-24）

- latest.log 确认 0.9.7 已匹配 SHADOW_ENTITIES_CUTOUT，但首次在 iTRP 下编译基础管线时报 Unable to find shader defined uniform (Sampler1)，之后阴影停用；随后切换 BSL 未恢复。
- 补齐 Sampler1 布局与 overlay 纹理绑定，并按 Iris 世界管线身份重置失败状态。
- 新增 WindowShadowBindingsTest：从当前 Minecraft 依赖读取真实 entity.vsh/fsh，递归展开 include，经 shaderc 预处理 ALPHA_CUTOUT 分支后，验证所有活动 sampler 和 uniform block 都包含在生产管线布局中，包括原先遗漏的 Sampler1。
- Gradle build 和 35 项测试通过，包含原有 8 个 shader 编译检查。新测试检查真实源码的资源契约，但不运行 Iris 或驱动 GPU 管线。
- 尚未完成修复版 Minecraft / BSL / iTRP 阴影像素验证。

# 0.9.7 验证记录（2026-10-24）

- 本机 latest.log 确认加载 SpatialDesk 0.9.6，阴影回调已注册；在 BSL_v10.1 下首次绘制抛出 IdentifierException: minecraft:spatialdesk:pipeline/window_shadow，随后 Window shadows disabled after render failure。
- 使用 Identifier.fromNamespaceAndPath 创建管线标识，修复日志中的直接失败原因。
- 新增 WindowShadowsTest，实际调用生产代码的 createPipeline 并验证成功创建，无需 OpenGL 上下文。
- 未完成修复版在 Minecraft / BSL / iTRP 中的投影效果验证，不将管线构建成功视为实际阴影正确。

# 0.9.6 验证记录（2026-10-24）

- 核对本机 Iris 1.11.7 JAR 的公开阴影回调与管线分配接口。
- 对照 Iris 26.3 源码确认回调时机、阴影 framebuffer 重定向、投影 uniform 和扩展 ENTITY 顶点格式；使用 BufferBuilder 填充 Iris 扩展属性。
- 读取本机 iTRP 的 Shadow.glsl：存在投影变形和专用颜色编码，因此复用光影包 shader，不绕过它写原始附件。
- Gradle build、现有 33 项测试（包含 8 个 shader 编译检查）通过。这些测试不覆盖实际 Iris 回调执行。
- 尚未在真实 Minecraft 中验证 shadowtex / shadowcolor 像素、iTRP 阴影表现或帧耗时。此版为待实机验证的原型。

# 0.9.5 验证记录（2026-10-24）

- 读取本机 iTRP intelfix 包，核对 FSR2_SCALE=1 为 floor(宽高×0.6667)，地形写入缩小区域；TAA 对 NDC 做偏移。未修改光影包或用户设置。
- Iris 1.11.7 字节码核实可选反射适配所用的方法；只读取当前管线缓存 uniform，不重新计算或修改 Iris 状态。校验内部尺寸与缩放比例一致后启用映射。
- OpenGL 实际像素回读使用本版 depth_remap 片元着色器，覆盖 1、21/32、1/2、10/32 四档缩放及半像素抖动、正反向深度、主深度清空、手部覆盖和应用纹理颜色。
- Gradle build 与 33 项测试通过，包括 8 个着色器编译检查。
- 未启动 Minecraft 完成 iTRP 游戏内视觉回归，也未实测大量其他光影的兼容覆盖率。

## 0.9.4 验证记录（2026-10-23）

- 将空间窗口移到 render3dHud 开头绘制：Iris 世界 final 合成已结束，原版手持物品和屏幕效果尚未绘制。继续使用保留的世界深度，地形遮挡不变。
- OpenGL 像素回读模拟世界遮挡 → 窗口 → 独立深度阶段的手持物品：手部区域覆盖窗口、其他窗口区域保留，正向与反向深度均通过。
- Gradle build 和 29 项测试通过。尚未在完整游戏场景中验证手部与具体光影包。

## 0.9.3 验证记录（2026-10-23）

- 核实 Minecraft 26.3 的 render3dHud 在常规模式下清空主深度缓冲，导致此前晚绘制的窗口不受地形遮挡。
- 在 render3dHud 开始时 GPU 复制世界深度；晚绘制的窗口使用保留深度作为附件。尺寸或格式改变时重建，关闭时释放；每帧消费快照，避免使用过期内容。
- 实际 OpenGL 像素回读：复制世界深度后清空原深度，分别用正向、反向 Z 绘制；近处遮挡保留背景色，远处仍显示应用颜色，全部通过。应用纹理颜色回归亦通过。
- Gradle build 与 29 项测试通过。完整 Minecraft + Iris 光影包画面尚未实测。

## 0.9.2 验证记录（2026-10-23）

- 修复 0.9.1 把深度方向写入玻璃阶段标记位，导致应用纹理被屏蔽的问题。世界窗口始终采样应用纹理；VDD 背景独立生成纯玻璃。
- 实际 OpenGL 隐藏测试上下文编译本版片元着色器，绑定已知颜色纹理，分别传入 -1、0、1 标记值绘制并回读像素，三次颜色完全一致，通过。
- Gradle build 和 29 项测试通过（包含 7 个着色器编译检查）。
- 无 VDD 直切路径、缩放动画、退出游戏全屏的分支已删除。接管入口、交接及持续状态都要求 VDD 会话存在。
- 本轮仍未完成真实 Minecraft + Iris 光影包的完整视觉回归。

## 0.9.1 验证记录（2026-10-23）

- 构建通过，29 项测试，包括 7 个 GLSL 着色器编译检查；新增投影深度测试覆盖 OpenGL 与零到一深度范围的正向、反向矩阵。
- 对照 Minecraft 26.3 字节码核实 Hud.extractCrosshair、GameRenderer.render → renderLevel 调用和 render3dHud 注入点。
- 对照本机 Iris 1.11.7 字节码及上游 26.3 分支，核实 final / 色彩转换时机与深度处理。渲染改到 renderLevel 返回后；不在阴影 pass 绘制，不依赖 Iris 私有类。
- 本次未启动真实 Minecraft 光影包回归；视觉兼容性与游戏内性能仍待实测。

## 0.9.0 验证记录（2026-10-23）

- Gradle build 成功，27 项测试通过，包括 7 个着色器编译检查。
- 本机已安装 virtual-display-rs v0.3.1（驱动报告 0.3.0.0）。
- 原生独立 Java 验证程序同时创建 1280×720、1600×900、720×1280、1920×1080 四个输出，逐个确认 EDID 身份、独立桌面及尺寸。
- 关闭其中的输出后，其余输出仍可解析；重新创建 1024×768 成功。
- 测试自建窗口自动最大化，获得 Windows Graphics Capture 画面；增删其他屏幕后，原窗口保持最大化并恢复捕获。
- 屏幕切换期间观察到一次 WGC CreateForMonitor 暂时失败并回退 GDI，随后恢复 WGC；不承诺切换过程完全没有短暂停顿。
- 退出后全部临时屏清理，原有桌面分辨率和坐标保持一致。
- 本轮没有在真实 Minecraft 内测量游戏帧率，也没有用 PCL2 完成操作回归。60 Hz / 60 FPS 为配置目标，不是实测保证。

0.9.7 构建结果：Gradle build 成功，34 项测试通过（含 WindowShadowsTest 和 8 个 shader 编译检查）。
