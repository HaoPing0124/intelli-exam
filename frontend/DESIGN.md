# IntelliExam Design System (`DESIGN.md`)

> 融合 **Awesome Design (DESIGN.md 语义规范)**、**HeroUI Pro**（4px 间距节律、大圆角几何与字阶）、**BoardUI**（仪表盘指标卡、动态 ECharts 图表与数据表）以及 **Bencho**（弹簧触感按钮、滑动分段控件与数据刷新入场动效）的 Vue 3 统一设计语言。

## 1. 色彩语义（Light Surface Hierarchy）
- **画布背景 (`--bg-canvas`)**：`#F5F7FB`（柔和冷灰，突出白色卡片层次）
- **主表面 (`--bg-surface`)**：`#FFFFFF`（纯白卡片，配合 `1px solid rgba(15, 23, 42, 0.07)` 细描边与柔阴影）
- **次表面 (`--bg-subtle`)**：`#F1F5F9`（分段滑块底槽、表头、次级提示区）
- **品牌主色 (`--accent`)**：`#0F766E`（深青绿），悬停 `#115E59`，浅底 `#ECFDF5` / `#E6F7F4`
- **文字层级**：主文字 `#0F172A`，次文字 `#475569`，弱化文字 `#64748B`
- **语义状态**：成功 `#059669`、警告 `#D97706`、危险 `#DC2626`、信息 `#2563EB`

## 2. 排版与 HeroUI Pro 几何规范
- **字体栈**：`'Plus Jakarta Sans Variable', 'PingFang SC', 'Noto Sans SC', 'Microsoft YaHei UI', sans-serif`
- **字阶与行高**：
  - 页面主标题：`24px / 32px`，字重 `700`，字距 `-0.025em`
  - 区块标题：`16px / 24px`，字重 `650`，字距 `-0.015em`
  - 正文：`14px / 22px`，字重 `450`
  - 辅助说明 / 标签：`12px / 18px`，字重 `500`
  - 所有数字、指标、时间、金额、Token 强制启用 `font-variant-numeric: tabular-nums`
- **圆角体系（HeroUI Pro）**：
  - 卡片容器：`--radius-card: 20px`
  - 内嵌面板 / 表单卡片：`--radius-panel: 16px`
  - 按钮 / 输入框：`--radius-control: 12px`
  - 徽章 / 分段滑块 / 状态胶囊：`--radius-pill: 9999px`
- **4px 间距节律**：卡片内边距 `20px–24px`，块间距 `16px–20px`，元素间距 `8px / 12px`。

## 3. Bencho 弹簧交互与数据刷新动效
- **弹簧曲线**：`--ease-spring: cubic-bezier(0.34, 1.56, 0.64, 1)`、`--ease-smooth: cubic-bezier(0.22, 1, 0.36, 1)`
- **按钮触感**：悬停轻微上浮 `translateY(-1px)` + 柔阴影扩散；按下弹性回弹 `scale(0.965)`；点击刷新时图标旋转 + 内容区触发 `shimmer` 骨架屏或 `stagger-enter` 渐进浮现动效。
- **分段控件 (`BenchoSegmented`)**：使用真实滑动白色指示胶囊随选中项弹簧平滑位移。
- **侧栏菜单 (`WorkSpace`)**：深色玻璃质感导航，悬停轻微右移 `translateX(3px)`，激活项带渐变高亮与左侧发光竖条，路由切换带 `page-glide` 淡入位移过渡。

## 4. BoardUI 数据仪表盘规范
- **`BoardKpiCard`**：数值刷新时通过 `requestAnimationFrame` 平滑滚动计数，加载态展示流光骨架屏，支持状态胶囊与图标底托。
- **`BoardChartCard`**：基于 ECharts 6 封装，统一启用 `cubicOut` 入场/更新动画（`700ms`）、圆角柱体/渐变面积折线、毛玻璃悬浮 Tooltip 与自适应容器监听。
