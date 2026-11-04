# BEX UI 组件库

基于 Compose Foundation、UI 和 Animation，自行管理视觉与交互，不依赖 Material 组件。

- `BexAppLogo.kt`：软件品牌 Logo，与系统启动图使用同源素材；欢迎区和加载页共用品牌尺寸，侧栏复用小规格。启动过渡位于 `startup/BexStartupScreen.kt`，轻微缩放与淡出均使用 BexMotion，退出后卸载，不保留持续动画。

- `BexModelLogo.kt`：模型图片显示、预制 Logo 目录与自动匹配。品牌图片保留原色，以 Crop 铺满圆形裁剪区域；列表使用 BexStyle.icon，当前模型按钮通过 fillContainer 填满原有控件区域。通用图标使用主题色。
- `BexForm.kt`：统一字段标签、下方说明、输入/选择共用外框 BexInputSurface 与高级设置入口；BexField 和 BexDropdown 共用标签→控件→说明顺序。
- `BexTheme.kt`：不可变深浅色主题、字体样式。
- `BexDisplayMode.kt`：根据已保存的显示模式切换应用资源的 night 配置，统一复用两份颜色 XML；与 BexLanguage 嵌套提供资源，不重建页面或覆盖输入草稿。
- `BexControls.kt`：文字、面板、按钮、图标、顶部栏、分隔线及设置输入框。
- `BexOverlays.kt`：侧边抽屉、确认弹窗和加载指示器。
- 聊天专用的状态型输入组合留在 `chat/ChatInput.kt`，使用 Foundation BasicTextField；业务流程仍交给执行层。

## 使用约束

页面复用上述基础组件。文字仅维护在 `app/src/main/language/cn.xml` 和 `en.xml`，构建后通过 Android 多语言资源 ID 引用；按钮点击区域统一使用 BexStyle.touch/compactTouch，使用 Foundation 点击语义支持焦点、键盘和无障碍。输入、选择、滚动及输入法交互交给 Foundation。确认与关于信息使用 Compose UI Dialog；侧栏与页面转场在同一 Activity 窗口中进行，支持系统返回并隔离底层可访问语义。

输入的文本读取局限于编辑器、占位符和发送按钮。欢迎语、抽屉位移与透明度在 graphicsLayer 阶段读取动画状态；加载指示器在 Canvas 绘制阶段读取动画状态。不为按钮叠加涟漪、阴影或尺寸动画。消息和会话列表使用稳定 key 与 contentType。

这些是控制开销的实现选择，不能视为已经证实性能提升。后续经开发者授权后在设备上测量帧耗时、输入响应、内存等指标，再决定优化方向。

## 视觉规格与扩展

`res/values/dimens.xml` 是固定尺寸与字体的唯一来源，`BexStyle` 读取尺寸，`BexTheme` 读取字号和行高。颜色在 `values/bex_colors.xml` 与 `values-night/bex_colors.xml`。不得在组件或页面中新增裸 dp/sp，也不能为单项需求添加随意规格。

底栏统一为资源定义的触控区、可见控件高度和图标尺寸。`BexToolButton` 负责圆形和胶囊的共同对齐；`BexMenuItem` 负责纵向列表行、说明、选中标记和高亮。

`BexComposer` 的插槽：`editor`、`accessories`、`leading`、`trailing`、`popup`。例如后续附件预览放入 accessories；增加按钮放入 leading/trailing；注册新的 BexComposerMenu 并用按钮打开其 id，即可增加菜单而不修改容器。菜单行使用 BexMenuItem 的 leading/trailing 插槽扩展图标和辅助内容。

界面语言由执行层保存选择，`BexLanguage` 提供局部语言资源上下文；设置页可即时切换简体中文与英文，不重建页面或修改用户消息。

## 侧边栏与圆角

`BexDrawer` 负责模态容器、遮罩、位移和统一右侧圆角。宽度比例来自 `res/values/fractions.xml`，最大宽度来自 dimens。`BexSidebar` 固定展示品牌、最近标题和底部 footer，仅最近会话列表在溢出可用高度时允许滚动；顶部不再展示导航入口；业务层通过插槽传入操作和会话数据。`BexSidebarBrand`、`BexSidebarAction`、`BexSidebarRecent` 为可复用子组件。

全项目非圆形控件只引用 `bex_corner_radius`，统一通过 BexShapes 创建形状；不得把间距档位用作圆角半径，也不得新增本地圆角。圆形/胶囊与贴边直角只使用 BexShapes 的命名形状。

## 成对过渡动画

`BexMotion` 是动画参数唯一入口，参数源仍是 `res/values/dimens.xml`。每个场景包含 `enter_ms` 和 `exit_ms` 一对时长；统一的 enter/exit 曲线各使用 x1、y1、x2、y2 四个 fraction 控制点。百分比 40% 表示无量纲 0.4，不参与屏幕密度或字号缩放。

调用 `val motion = BexMotion.page/drawer/menu/welcome`，在 transitionSpec 中按目标方向调用 `motion.spec(targetState)`。位移与透明度共用同一对参数，支持动画中途反向。加载指示器使用独立的 BexMotion.loading 连续旋转规格。菜单退出后才移除 Popup；侧栏保留组合并移出屏幕，列表状态不因关闭被销毁；页面或生命周期整体销毁时按 Compose 生命周期立即取消动画。

禁止在其他文件调用 tween、spring 或 CubicBezierEasing 创建局部动画规格，构建前统一检查。

透明度也属于成对动画规格：`enter_alpha` / `exit_alpha` 在 dimens 中定义目标值，`motion.alpha(targetState)` 取出目标，仍使用 `motion.spec(targetState)` 插值。抽屉和菜单从透明到不透明，退出反向；欢迎语进入键盘展开状态时变淡，退出恢复。遮罩使用 `bex_motion_scrim_max_alpha`，侧栏与遮罩同窗口绘制，避免系统窗口动画与 Compose 动画叠加。

## active 与外框的圆角关系

外框使用 BexShapes.panel（唯一基础半径 bex_corner_radius），内层高亮使用 BexShapes.active：半径 = max(外框半径 - bex_active_inset, 0)。bex_active_inset 是现有间距档位的资源别名，不新增随意圆角。菜单、最近会话列表和底栏的背景内缩同步使用该 inset；最近会话的文字内边距补足到既有标题对齐线。通用按钮的选中、按压与悬停统一使用 active 形状；真正的圆形图标按钮仍为圆形。

## 字重

全局唯一字重入口为 `BexTheme.defaultWeight = FontWeight.Normal`。全部文字档位和编辑器共享它，BexText 也强制使用默认字重；页面与其他组件不得另设粗细，构建检查会拦截。

## 设置页顶部栏

所有设置首页和子面板复用 `BexSettingsHeader(title, onBack)`，左侧是带无障碍返回说明的箭头图标，右侧紧接当前标题。禁止各设置面板自行拼接“返回”文字按钮与标题；返回回调交给导航层。

## 导航宿主与动画生命周期

- BexPageOverlay：稳定底层之上的二级页面，同步位移与透明度，退出完成后才移除。聊天输入、设置草稿和各页滚动状态由对应的稳定宿主持有。
- BexDrawer：同窗口且保留组合，尺寸直接由窗口约束计算，不用 onSizeChanged 回写状态来决定首帧位移。隐藏时清理可访问语义并禁止焦点进入；关闭时停止问候语计时任务。
- BexMenuState：仅一个菜单实例，不同菜单之间按“退出完成→进入下一个”切换，同一入口再次点击切换展开/收起，允许反向并取消旧切换意图，不积压重复打开请求；退出使用当前内容快照，不随配置结果改动高度。
- 动画是否还在执行由 currentState、targetState 与 isIdle 一起判断；不能只看两个状态，否则进入途中返回会提前卸载内容。
- BexSettingsHeader 的箭头和标题为同一个紧凑点击区，避免按钮和标题各自的内边距叠加。

导航流程和对照分析见仓库根目录 docs/ui-navigation-review.md。以上实现独立编写，不复制参考项目代码。

设置页在保留的侧栏上方显示，返回只关闭设置；切换最近会话不关闭侧栏。聊天页不以会话 ID 整体重建，编辑状态和滚动状态按会话缓存。输入框菜单的宿主处理外部空白点击，Popup 不再同时触发外部关闭；选择已选中模型/思考档位不保存配置、不关闭菜单，退出动画期间不允许再次点击选项。

输入框菜单按钮使用 BexMenuState.toggle，并以 isRequested(id) 派生图标、背景与无障碍展开状态；添加按钮为 ＋/－，思考按钮为下/上箭头。退出回调携带菜单 id 并检查目标状态，不能关闭已重新展开的菜单。不同菜单只保存一个最新待切换目标。

菜单按钮图标使用 BexAnimatedMenuIcon：ADD 保留横线、竖线旋转并淡出，CHEVRON 使用同一张图标旋转到另一方向。动画状态只在 graphicsLayer 读取，连续点击从当前位置反向，不移除和重建图标。BexMotion.control 复用菜单进出时长/曲线/透明度端点，旋转角度同样集中在 dimens.xml。

设置分组标题必须位于选项卡片外部；标题使用 BexFormLabel，BexMenuHeading 仅用于菜单。首页顺序为模型、通用、关于；外观页仅展示统一资源参数，源代码入口的外部跳转通过执行层回调完成。


## 设置选择器与三级编辑器

- `BexDropdown` 是统一的服务商/模型选择器：锚点等宽 Popup，不把选项插入表单流，复用 `BexInputMenu`、`BexMotion.menu` 与 `BexShapes`。长列表通过带稳定 key 的 LazyColumn 按需组合，选中项重复点击不触发选择回调；页面退出关闭浮层。
- `BexPageOverlay(keepComposed = true)` 支持预先组合并保留编辑页，隐藏时屏蔽焦点/无障碍，仍在绘制阶段读取动画进度。`onOpened` 表示进入过渡真正结束；不要在动画第一帧创建大型表单或重置滚动。
- `BexRetainedPage` 只在完全被上层覆盖时跳过底页绘制，保留其组合/列表状态；上层开始退出就恢复绘制，避免返回时空白。
- 设置底部操作通过 `SettingsListFrame.footer` 固定承载；模型编辑页保存/删除等权重并排，测试连接为内容区整行按钮。


选择器等宽约束：`BexDropdown` 自己持有标题、可见外框和浮层锚点；锚点宽度在内容内缩之前读取，浮层复用同一宽度。页面不得再用带内边距的 `SettingsGroup` 等外框包裹选择器，否则外框与菜单会相差两侧内缩宽度。


模型菜单层级：`BexComposerMenu.lazyContent` 提供惰性菜单插槽；连接列表与具体模型列表复用 `BexInputMenu`，通过 `BexMenuState.navigate` 在旧层退出后显示新层，保留统一宽度、圆角、位移和透明度。模型菜单按钮按整个菜单组反映展开状态；二级返回先回到连接列表，不直接关闭输入区域或底层聊天。

BexChoice 可通过 imageResource 提供图片，BexDropdown 在选中值和选项行统一展示。连接使用 logoKey 保存展示偏好，空值表示自动、generic 表示通用图标；不存储构建生成的资源整数 ID，也不将 Logo 选择计入连接指纹。

表单内容左边界统一为 BexStyle.formInset（activeInset + md）。SettingsGroup 的标题与卡片内部文字对齐；卡片内的行保留 md，独立表单开关使用 inPanel=false。分组标题上下使用 sectionGap（lg），字段内部使用 fieldGap（sm）；标题不另加纵向 padding，隐藏提示不注册空列表项。详细规范见[界面设计规范](../../../../../../../../../docs/ui-guidelines.md)。
