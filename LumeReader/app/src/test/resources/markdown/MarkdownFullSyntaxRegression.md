# 📘 Markdown 全语法与内嵌 SVG 矢量图形终极指南

> **文档说明**：本文档是一份集大成的 Markdown 语法测试与参考手册。它不仅涵盖了标准 CommonMark 语法、GitHub Flavored Markdown (GFM) 扩展语法、LaTeX 数学公式、HTML 混排技巧，还深度集成了**大量原生内嵌 SVG（可缩放矢量图形）代码**，适用于测试 Markdown 渲染器的兼容性、学习高级排版技巧以及作为技术文档模板使用。

---

## 📑 目录 (Table of Contents)

- [1. 基础文本与段落排版](#1-基础文本与段落排版)
  - [1.1 标题层级](#11-标题层级)
  - [1.2 字体样式与强调](#12-字体样式与强调)
  - [1.3 段落、换行与分割线](#13-段落换行与分割线)
- [2. 列表与任务清单](#2-列表与任务清单)
  - [2.1 无序列表与有序列表](#21-无序列表与有序列表)
  - [2.2 嵌套混合列表](#22-嵌套混合列表)
  - [2.3 GFM 任务清单 (Task Lists)](#23-gfm-任务清单-task-lists)
- [3. 引用块与提示框 (Admonitions)](#3-引用块与提示框-admonitions)
  - [3.1 多层嵌套引用](#31-多层嵌套引用)
  - [3.2 GitHub 风格警告框 (Alerts)](#32-github-风格警告框-alerts)
- [4. 链接、图片与脚注](#4-链接图片与脚注)
  - [4.1 各种链接写法](#41-各种链接写法)
  - [4.2 图片与尺寸控制](#42-图片与尺寸控制)
  - [4.3 学术脚注 (Footnotes)](#43-学术脚注-footnotes)
- [5. 代码块与语法高亮](#5-代码块与语法高亮)
  - [5.1 行内代码与转义字符](#51-行内代码与转义字符)
  - [5.2 多语言代码块与 Diff 对比](#52-多语言代码块与-diff-对比)
- [6. 复杂表格与对齐控制](#6-复杂表格与对齐控制)
- [7. LaTeX 数学公式与科学符号](#7-latex-数学公式与科学符号)
  - [7.1 行内公式与块级公式](#71-行内公式与块级公式)
  - [7.2 矩阵、微积分与化学方程式](#72-矩阵微积分与化学方程式)
- [8. HTML 混排与交互元素](#8-html-混排与交互元素)
  - [8.1 折叠面板 (Details & Summary)](#81-折叠面板-details--summary)
  - [8.2 键盘按键、上下标与高亮](#82-键盘按键上下标与高亮)
- [9. 内嵌 SVG 矢量图形大全 (Core Showcase)](#9-内嵌-svg-矢量图形大全-core-showcase)
  - [9.1 基础几何图形与渐变徽章](#91-基础几何图形与渐变徽章)
  - [9.2 系统架构图与数据流向图](#92-系统架构图与数据流向图)
  - [9.3 数据可视化：柱状图、折线图与仪表盘](#93-数据可视化柱状图折线图与仪表盘)
  - [9.4 数学几何图形：黄金螺旋与坐标系](#94-数学几何图形黄金螺旋与坐标系)
  - [9.5 状态机与算法流程图](#95-状态机与算法流程图)
  - [9.6 响应式横幅 Banner 与装饰分割线](#96-响应式横幅-banner-与装饰分割线)
- [10. 参考文献与脚注定义](#10-参考文献与脚注定义)

---

## 1. 基础文本与段落排版

### 1.1 标题层级

Markdown 支持使用 `#` 号表示 1 到 6 级标题，同时支持 Setext 风格的 `===` 和 `---` 一二级标题。

# 一级标题 (Heading 1)
## 二级标题 (Heading 2)
### 三级标题 (Heading 3)
#### 四级标题 (Heading 4)
##### 五级标题 (Heading 5)
###### 六级标题 (Heading 6)

### 1.2 字体样式与强调

在技术文档中，合理使用强调语法可以极大提升可读性：

* **粗体文本 (Bold)**：使用双星号 `**文本**` 或双下划线 `__文本__`。
* *斜体文本 (Italic)*：使用单星号 `*文本*` 或单下划线 `_文本_`。
* ***粗斜体文本 (Bold & Italic)***：使用三星号 `***文本***` 或 `___文本___`。
* ~~删除线文本 (Strikethrough)~~：使用双波浪线 `~~文本~~`（GFM 扩展）。
* ==高亮文本 (Highlight)==：部分引擎支持双等号 `==文本==`（或使用 `<mark>文本</mark>`）。
* <u>下划线文本 (Underline)</u>：通过内嵌 HTML 标签 `<u>文本</u>` 实现。

### 1.3 段落、换行与分割线

段落之间通过一个或多个空行分隔。如果需要在段落内部进行强制硬换行（Hard Break），可以在行尾添加**两个以上的空格**，或者使用反斜杠 `\`，亦或是直接使用 `<br>` 标签。

这是第一行文本，行尾带有反斜杠。\
这是紧接着的第二行文本（没有产生段落间距）。

下面展示了三种不同语法生成的水平分割线（`---`、`***`、`___`）：

---
***
___

---

## 2. 列表与任务清单

### 2.1 无序列表与有序列表

**无序列表（支持 `*`、`-`、`+` 符号）：**
* 苹果 (Apple)
- 香蕉 (Banana)
+ 橙子 (Orange)

**有序列表（数字加点，Markdown 会自动维护序号）：**
1. 需求分析与系统设计
2. 核心模块代码开发
3. 单元测试与集成测试
4. 生产环境灰度发布

### 2.2 嵌套混合列表

列表支持任意深度的缩进嵌套，并且可以在列表项中包含段落、引用甚至代码块：

1. **前端工程化架构**
   * 构建工具选型
     - Vite（开发环境极速冷启动）
     - Webpack（复杂微前端兼容方案）
   * 状态管理方案
     1. Zustand（轻量级原子化状态）
     2. Redux Toolkit（大型企业级标准）
2. **后端微服务治理**
   > 注意：在分布式系统中，服务熔断与降级策略必须在网关层和业务层双重配置。
   
   ```bash
   # 启动服务注册中心示例
   docker-compose up -d consul-server
   ```

### 2.3 GFM 任务清单 (Task Lists)

- [x] 完成 Markdown 基础语法规范整理
- [x] 编写 LaTeX 数学公式测试集
- [x] 设计并嵌入 6 组高精度 SVG 矢量图表
- [ ] 进行多平台渲染器兼容性验证（Typora / GitHub / Obsidian / VS Code）
- [ ] 发布最终版本至开源知识库

---

## 3. 引用块与提示框 (Admonitions)

### 3.1 多层嵌套引用

> **一级引用**：代码是写给人看的，顺便能在机器上运行。 —— *Donald Knuth*
>
> > **二级引用**：过早的优化是万恶之源（Premature optimization is the root of all evil）。
> >
> > > **三级引用**：在关键路径上，97% 的情况下我们应该忘记微小的效率提升；我们应该把精力集中在那关键的 3% 上。

### 3.2 GitHub 风格警告框 (Alerts)

现代 Markdown 渲染器（如 GitHub、Obsidian、VitePress）普遍支持以下五种语义化提示框：

> [!NOTE]
> **信息提示 (Note)**：即使用户只是快速浏览文档，也应该注意到的重要背景信息。

> [!TIP]
> **实用技巧 (Tip)**：在编写内嵌 SVG 时，务必显式声明 `viewBox` 属性，以确保图形在不同分辨率设备上都能无损缩放。

> [!IMPORTANT]
> **关键说明 (Important)**：某些严格的 Markdown 解析器可能会出于 XSS 安全考虑过滤 `<script>` 标签，但纯静态 `<svg>` 标签通常被安全允许。

> [!WARNING]
> **警告 (Warning)**：在表格内部使用管道符 `|` 时，必须使用 `\|` 进行转义，否则会破坏表格列结构。

> [!CAUTION]
> **危险操作 (Caution)**：直接修改生产环境数据库 Schema 可能导致不可逆的数据丢失，请务必提前执行全量备份！

---

## 4. 链接、图片与脚注

### 4.1 各种链接写法

* **行内链接**：访问 [GitHub 官方网站](https://github.com "全球最大的代码托管平台") 获取更多开源项目。
* **引用式链接**：查阅 [CommonMark 官方规范][cm-spec] 或 [MDN SVG 权威指南][mdn-svg]。
* **自动链接与邮箱**：<https://www.w3.org/Graphics/SVG/> 以及联系邮箱 <developer@example.com>。
* **文内锚点跳转**：点击返回 [目录 (Table of Contents)](#-目录-table-of-contents)。

[cm-spec]: https://spec.commonmark.org/ "CommonMark Specification"
[mdn-svg]: https://developer.mozilla.org/zh-CN/docs/Web/SVG "MDN Web Docs - SVG"

### 4.2 图片与尺寸控制

由于纯 Markdown 图片语法 `![alt](url)` 无法直接控制宽高，我们可以结合内嵌 SVG Data URI 或 HTML `<img>` 标签实现完全离线、永不失效的矢量图像展示：

<div align="center">
  <img src="data:image/svg+xml;utf8,%3Csvg xmlns='http://www.w3.org/2000/svg' width='320' height='60' viewBox='0 0 320 60'%3E%3Cdefs%3E%3ClinearGradient id='g' x1='0%25' y1='0%25' x2='100%25' y2='0%25'%3E%3Cstop offset='0%25' stop-color='%234F46E5'/%3E%3Cstop offset='100%25' stop-color='%2306B6D4'/%3E%3C/linearGradient%3E%3C/defs%3E%3Crect width='320' height='60' rx='12' fill='url(%23g)'/%3E%3Ctext x='160' y='36' font-family='sans-serif' font-size='16' font-weight='bold' fill='white' text-anchor='middle'%3EData URI 内嵌 SVG 图像测试%3C/text%3E%3C/svg%3E" alt="Data URI SVG" />
  <p><em>图 4-1：通过 Base64/UTF-8 Data URI 渲染的离线矢量图片</em></p>
</div>

### 4.3 学术脚注 (Footnotes)

Markdown 扩展语法支持学术论文级别的自动编号脚注。例如：可缩放矢量图形（SVG）是一种基于可扩展标记语言（XML）的二维矢量图形格式[^1]，由万维网联盟（W3C）自 1999 年起开始制定标准[^2]。此外，现代浏览器均已原生支持硬件加速的 SVG 渲染管线[^long-note]。

---

## 5. 代码块与语法高亮

### 5.1 行内代码与转义字符

在正文中使用反引号包裹行内代码，例如 `const svgNS = "http://www.w3.org/2000/svg";`。如果需要在行内代码中显示反引号本身，可以使用双反引号包裹：`` `模板字符串` ``。

常用转义字符示例：\*星号\*、\#井号\#、\[方括号\]、\\反斜杠\\、\`反引号\`。

### 5.2 多语言代码块与 Diff 对比

**TypeScript 异步并发控制示例：**

```typescript
interface TaskResult<T> {
  status: 'fulfilled' | 'rejected';
  value?: T;
  reason?: unknown;
}

/**
 * 带并发限制的 Promise 执行器
 */
async function runWithConcurrency<T>(
  tasks: (() => Promise<T>)[],
  limit: number
): Promise<TaskResult<T>[]> {
  const results: TaskResult<T>[] = new Array(tasks.length);
  let currentIndex = 0;

  async function worker(): Promise<void> {
    while (currentIndex < tasks.length) {
      const index = currentIndex++;
      try {
        const value = await tasks[index]();
        results[index] = { status: 'fulfilled', value };
      } catch (reason) {
        results[index] = { status: 'rejected', reason };
      }
    }
  }

  const workers = Array.from({ length: Math.min(limit, tasks.length) }, () => worker());
  await Promise.all(workers);
  return results;
}
```

**Python 数据处理示例：**

```python
import math
from dataclasses import dataclass

@dataclass
class Point2D:
    x: float
    y: float

    def distance_to(self, other: "Point2D") -> float:
        return math.hypot(self.x - other.x, self.y - other.y)

p1, p2 = Point2D(0.0, 0.0), Point2D(3.0, 4.0)
print(f"欧几里得距离: {p1.distance_to(p2):.2f}")
```

**Diff 代码变更对比块：**

```diff
- const oldConfig = { timeout: 3000, retries: 1 };
+ const newConfig = { timeout: 5000, retries: 3, backoff: 'exponential' };
  function connect() {
-   return legacyConnect(oldConfig);
+   return modernConnect(newConfig);
  }
```

---

## 6. 复杂表格与对齐控制

表格支持左对齐（`:---`）、居中对齐（`:---:`）和右对齐（`---:`），并且单元格内可以嵌套行内代码、强调语法甚至迷你 SVG 图标：

| 图形格式 | 底层数据结构 | 缩放失真度 | 文件体积特征 | 适用核心场景 | 推荐指数 |
| :--- | :---: | :---: | :---: | :--- | :---: |
| **SVG** | XML 矢量节点树 | 零失真（无限放大） | 随路径复杂度变化 | UI 图标、数据图表、Logo、架构图 | ⭐⭐⭐⭐⭐ |
| **PNG** | 无损压缩位图矩阵 | 放大出现锯齿 | 较大（含 Alpha 通道） | 透明背景截图、精细界面素材 | ⭐⭐⭐⭐ |
| **WebP** | 现代有损/无损混合 | 放大出现锯齿 | 极小（比 JPEG 小 30%） | 现代 Web 页面照片与动图 | ⭐⭐⭐⭐⭐ |
| **Canvas** | JS 像素缓冲区指令 | 需手动适配 DPR | 仅脚本逻辑体积 | 高频粒子动画、复杂 2D 游戏 | ⭐⭐⭐⭐ |

---

## 7. LaTeX 数学公式与科学符号

### 7.1 行内公式与块级公式

质能方程 $E = mc^2$ 揭示了质量与能量的等价性，而欧拉恒等式 $e^{i\pi} + 1 = 0$ 则将五个最基本的数学常数联系在一起。

正态分布（高斯分布）的概率密度函数定义为：

$$
f(x \mid \mu, \sigma^2) = \frac{1}{\sqrt{2\pi\sigma^2}} \exp\left( -\frac{(x - \mu)^2}{2\sigma^2} \right)
$$

### 7.2 矩阵、微积分与化学方程式

**三维旋转矩阵（绕 $Z$ 轴旋转 $\theta$ 角）：**

$$
R_z(\theta) = \begin{bmatrix}
\cos\theta & -\sin\theta & 0 \\
\sin\theta & \cos\theta & 0 \\
0 & 0 & 1
\end{bmatrix}
$$

**麦克斯韦方程组（微分形式）与化学反应式：**

$$
\begin{aligned}
\nabla \cdot \mathbf{E} &= \frac{\rho}{\varepsilon_0} \\
\nabla \cdot \mathbf{B} &= 0 \\
\nabla \times \mathbf{E} &= -\frac{\partial \mathbf{B}}{\partial t} \\
\nabla \times \mathbf{B} &= \mu_0 \mathbf{J} + \mu_0 \varepsilon_0 \frac{\partial \mathbf{E}}{\partial t}
\end{aligned}
$$

光合作用总反应方程式：$\text{6CO}_2 + \text{6H}_2\text{O} \xrightarrow{\text{光能 / 叶绿体}} \text{C}_6\text{H}_{12}\text{O}_6 + \text{6O}_2\uparrow$

---

## 8. HTML 混排与交互元素

### 8.1 折叠面板 (Details & Summary)

<details>
<summary>👉 <strong>点击展开查看：SVG 核心优化技巧清单（内嵌 HTML 折叠组件）</strong></summary>

1. **移除编辑器冗余元数据**：删除 Adobe Illustrator 或 Figma 导出的 `xmlns:xlink` 冗余命名空间及注释。
2. **合并同类路径**：将具有相同 `fill` 和 `stroke` 属性的 `<path>` 合并，减少 DOM 节点数量。
3. **精简浮点数精度**：将坐标小数位保留 1~2 位（如 `12.34567` 精简为 `12.35`），可缩减 40% 以上体积。
4. **复用 `<defs>` 定义**：对于重复出现的渐变、滤镜和复杂组件，使用 `<defs>` 配合 `<use href="#id"/>` 实例化。

</details>

### 8.2 键盘按键、上下标与高亮

* **快捷键组合**：按下 <kbd>Ctrl</kbd> + <kbd>Shift</kbd> + <kbd>P</kbd> 打开命令面板，或按 <kbd>Cmd</kbd> + <kbd>S</kbd> 保存文档。
* **上下标表示**：水的分子式是 H<sub>2</sub>O，计算机存储单位 $2^{10}$ 等于 1024（即 2<sup>10</sup> = 1024）。
* **语义化标签**：<mark>这段文字被高亮标记</mark>，而 <abbr title="Scalable Vector Graphics">SVG</abbr> 是现代 Web 图形的基石。

---

## 9. 内嵌 SVG 矢量图形大全 (Core Showcase)

以下章节直接内嵌了 **6 大类、十余组纯手工编写的高精度原生 SVG 矢量图形**。您可以直接查看渲染效果，或复制源码用于自己的技术文档。

### 9.1 基础几何图形与渐变徽章

这组 SVG 展示了线性渐变（`linearGradient`）、径向渐变（`radialGradient`）、高斯模糊投影滤镜（`feDropShadow`）以及自定义状态徽章（Badges）的构建方式。

<div align="center">
<svg width="100%" height="140" viewBox="0 0 800 140" xmlns="http://www.w3.org/2000/svg">
  <defs>
    <linearGradient id="grad1" x1="0%" y1="0%" x2="100%" y2="100%">
      <stop offset="0%" stop-color="#6366F1"/>
      <stop offset="100%" stop-color="#EC4899"/>
    </linearGradient>
    <radialGradient id="grad2" cx="35%" cy="35%" r="65%">
      <stop offset="0%" stop-color="#6EE7B7"/>
      <stop offset="50%" stop-color="#10B981"/>
      <stop offset="100%" stop-color="#047857"/>
    </radialGradient>
    <linearGradient id="grad3" x1="0%" y1="0%" x2="0%" y2="100%">
      <stop offset="0%" stop-color="#F59E0B"/>
      <stop offset="100%" stop-color="#D97706"/>
    </linearGradient>
    <filter id="shadow" x="-10%" y="-10%" width="130%" height="130%">
      <feDropShadow dx="0" dy="4" stdDeviation="4" flood-color="#000000" flood-opacity="0.18"/>
    </filter>
  </defs>

  <!-- 背景卡片 -->
  <rect x="10" y="10" width="780" height="120" rx="12" fill="#F8FAFC" stroke="#E2E8F0" stroke-width="1.5"/>

  <!-- 1. 圆角矩形 + 阴影 -->
  <rect x="45" y="30" width="80" height="80" rx="16" fill="url(#grad1)" filter="url(#shadow)"/>
  <text x="85" y="75" font-family="sans-serif" font-size="12" fill="#FFF" font-weight="bold" text-anchor="middle">Rect</text>

  <!-- 2. 径向渐变球体 -->
  <circle cx="205" cy="70" r="40" fill="url(#grad2)" filter="url(#shadow)"/>
  <text x="205" y="75" font-family="sans-serif" font-size="12" fill="#FFF" font-weight="bold" text-anchor="middle">Circle</text>

  <!-- 3. 多边形六边形 -->
  <polygon points="325,30 360,50 360,90 325,110 290,90 290,50" fill="url(#grad3)" filter="url(#shadow)"/>
  <text x="325" y="75" font-family="sans-serif" font-size="12" fill="#FFF" font-weight="bold" text-anchor="middle">Polygon</text>

  <!-- 4. 贝塞尔曲线路径 -->
  <path d="M 410,95 C 410,35 470,35 470,95 S 530,155 530,55" fill="none" stroke="#3B82F6" stroke-width="5" stroke-linecap="round"/>
  <circle cx="410" cy="95" r="4" fill="#1D4ED8"/>
  <circle cx="470" cy="95" r="4" fill="#1D4ED8"/>
  <circle cx="530" cy="55" r="4" fill="#1D4ED8"/>
  <text x="470" y="118" font-family="sans-serif" font-size="11" fill="#475569" text-anchor="middle">Cubic Bezier Path</text>

  <!-- 5. 自定义技术栈徽章组 -->
  <g transform="translate(580, 32)">
    <rect width="175" height="24" rx="4" fill="#1E293B"/>
    <path d="M 110,0 H 171 A 4,4 0 0 1 175,4 V 20 A 4,4 0 0 1 171,24 H 110 Z" fill="#0EA5E9"/>
    <text x="55" y="16" font-family="monospace" font-size="11" fill="#F8FAFC" text-anchor="middle">Markdown Spec</text>
    <text x="142" y="16" font-family="monospace" font-size="11" fill="#FFFFFF" font-weight="bold" text-anchor="middle">v3.1 GFM</text>
  </g>

  <g transform="translate(580, 64)">
    <rect width="175" height="24" rx="4" fill="#1E293B"/>
    <path d="M 110,0 H 171 A 4,4 0 0 1 175,4 V 20 A 4,4 0 0 1 171,24 H 110 Z" fill="#10B981"/>
    <text x="55" y="16" font-family="monospace" font-size="11" fill="#F8FAFC" text-anchor="middle">SVG Engine</text>
    <text x="142" y="16" font-family="monospace" font-size="11" fill="#FFFFFF" font-weight="bold" text-anchor="middle">PASSED</text>
  </g>

  <g transform="translate(580, 96)">
    <rect width="175" height="24" rx="4" fill="#1E293B"/>
    <path d="M 110,0 H 171 A 4,4 0 0 1 175,4 V 20 A 4,4 0 0 1 171,24 H 110 Z" fill="#8B5CF6"/>
    <text x="55" y="16" font-family="monospace" font-size="11" fill="#F8FAFC" text-anchor="middle">Vector Loss</text>
    <text x="142" y="16" font-family="monospace" font-size="11" fill="#FFFFFF" font-weight="bold" text-anchor="middle">0.00%</text>
  </g>
</svg>
</div>

---

### 9.2 系统架构图与数据流向图

在技术设计文档（RFC / Design Doc）中，使用原生 SVG 绘制架构图不仅清晰美观，而且可以直接在 Git 中进行文本 Diff 版本管理！

<div align="center">
<svg width="100%" height="320" viewBox="0 0 820 320" xmlns="http://www.w3.org/2000/svg">
  <defs>
    <!-- 箭头标记 -->
    <marker id="arrow" viewBox="0 0 10 10" refX="8" refY="5" markerWidth="6" markerHeight="6" orient="auto-start-reverse">
      <path d="M 0 1 L 10 5 L 0 9 z" fill="#64748B"/>
    </marker>
    <marker id="arrow-blue" viewBox="0 0 10 10" refX="8" refY="5" markerWidth="6" markerHeight="6" orient="auto-start-reverse">
      <path d="M 0 1 L 10 5 L 0 9 z" fill="#2563EB"/>
    </marker>
    <!-- 网格背景纹理 -->
    <pattern id="grid" width="20" height="20" patternUnits="userSpaceOnUse">
      <path d="M 20 0 L 0 0 0 20" fill="none" stroke="#E2E8F0" stroke-width="0.6"/>
    </pattern>
  </defs>

  <!-- 画布背景 -->
  <rect width="820" height="320" rx="12" fill="#FFFFFF" stroke="#CBD5E1" stroke-width="1.5"/>
  <rect width="820" height="320" rx="12" fill="url(#grid)"/>

  <!-- 标题栏 -->
  <text x="410" y="28" font-family="sans-serif" font-size="15" font-weight="bold" fill="#0F172A" text-anchor="middle">现代云原生微服务分布式系统架构图 (SVG Vector Diagram)</text>

  <!-- 1. 客户端层 -->
  <g transform="translate(30, 70)">
    <rect width="120" height="190" rx="8" fill="#EFF6FF" stroke="#3B82F6" stroke-width="1.5"/>
    <text x="60" y="25" font-family="sans-serif" font-size="12" font-weight="bold" fill="#1D4ED8" text-anchor="middle">客户端接入层</text>
    <rect x="15" y="42" width="90" height="36" rx="6" fill="#FFFFFF" stroke="#93C5FD"/>
    <text x="60" y="64" font-family="sans-serif" font-size="11" fill="#1E3A8A" text-anchor="middle">Web SPA 应用</text>
    <rect x="15" y="90" width="90" height="36" rx="6" fill="#FFFFFF" stroke="#93C5FD"/>
    <text x="60" y="112" font-family="sans-serif" font-size="11" fill="#1E3A8A" text-anchor="middle">iOS / Android</text>
    <rect x="15" y="138" width="90" height="36" rx="6" fill="#FFFFFF" stroke="#93C5FD"/>
    <text x="60" y="160" font-family="sans-serif" font-size="11" fill="#1E3A8A" text-anchor="middle">OpenAPI 客户</text>
  </g>

  <!-- 连接线: 客户端 -> API 网关 -->
  <line x1="150" y1="165" x2="205" y2="165" stroke="#2563EB" stroke-width="2" marker-end="url(#arrow-blue)"/>
  <text x="177" y="157" font-family="monospace" font-size="10" fill="#2563EB" text-anchor="middle">HTTPS</text>

  <!-- 2. API 网关层 -->
  <g transform="translate(210, 95)">
    <rect width="110" height="140" rx="8" fill="#F0FDF4" stroke="#16A34A" stroke-width="1.5"/>
    <text x="55" y="26" font-family="sans-serif" font-size="12" font-weight="bold" fill="#15803D" text-anchor="middle">API 网关集群</text>
    <text x="55" y="52" font-family="sans-serif" font-size="10" fill="#166534" text-anchor="middle">• JWT 鉴权认证</text>
    <text x="55" y="72" font-family="sans-serif" font-size="10" fill="#166534" text-anchor="middle">• 令牌桶限流</text>
    <text x="55" y="92" font-family="sans-serif" font-size="10" fill="#166534" text-anchor="middle">• 动态路由分发</text>
    <text x="55" y="112" font-family="sans-serif" font-size="10" fill="#166534" text-anchor="middle">• TLS 1.3 卸载</text>
  </g>

  <!-- 连接线: 网关 -> 微服务群 -->
  <path d="M 320,130 L 385,95" fill="none" stroke="#64748B" stroke-width="1.8" marker-end="url(#arrow)"/>
  <path d="M 320,165 L 385,165" fill="none" stroke="#64748B" stroke-width="1.8" marker-end="url(#arrow)"/>
  <path d="M 320,200 L 385,235" fill="none" stroke="#64748B" stroke-width="1.8" marker-end="url(#arrow)"/>
  <text x="352" y="158" font-family="monospace" font-size="9" fill="#475569" text-anchor="middle">gRPC</text>

  <!-- 3. 核心业务微服务层 -->
  <g transform="translate(390, 55)">
    <rect width="175" height="220" rx="8" fill="#FAF5FF" stroke="#9333EA" stroke-width="1.5" stroke-dasharray="5,3"/>
    <text x="87" y="22" font-family="sans-serif" font-size="12" font-weight="bold" fill="#6B21A8" text-anchor="middle">K8s 核心微服务网格</text>

    <rect x="18" y="34" width="139" height="46" rx="6" fill="#FFFFFF" stroke="#C084FC" stroke-width="1.2"/>
    <text x="87" y="54" font-family="sans-serif" font-size="11" font-weight="bold" fill="#581C87" text-anchor="middle">用户中心服务 (Go)</text>
    <text x="87" y="70" font-family="monospace" font-size="9" fill="#7E22CE" text-anchor="middle">Pods: 4 | CPU: 32%</text>

    <rect x="18" y="92" width="139" height="46" rx="6" fill="#FFFFFF" stroke="#C084FC" stroke-width="1.2"/>
    <text x="87" y="112" font-family="sans-serif" font-size="11" font-weight="bold" fill="#581C87" text-anchor="middle">订单交易引擎 (Rust)</text>
    <text x="87" y="128" font-family="monospace" font-size="9" fill="#7E22CE" text-anchor="middle">Pods: 8 | P99: 4.2ms</text>

    <rect x="18" y="150" width="139" height="46" rx="6" fill="#FFFFFF" stroke="#C084FC" stroke-width="1.2"/>
    <text x="87" y="170" font-family="sans-serif" font-size="11" font-weight="bold" fill="#581C87" text-anchor="middle">AI 向量检索 (Python)</text>
    <text x="87" y="186" font-family="monospace" font-size="9" fill="#7E22CE" text-anchor="middle">GPU: A100 x 2</text>
  </g>

  <!-- 连接线: 微服务 -> 数据存储层 -->
  <line x1="565" y1="100" x2="625" y2="100" stroke="#64748B" stroke-width="1.8" marker-end="url(#arrow)"/>
  <line x1="565" y1="165" x2="625" y2="165" stroke="#64748B" stroke-width="1.8" marker-end="url(#arrow)"/>
  <line x1="565" y1="230" x2="625" y2="230" stroke="#64748B" stroke-width="1.8" marker-end="url(#arrow)"/>

  <!-- 4. 数据持久化与中间件层 -->
  <g transform="translate(630, 55)">
    <rect width="160" height="220" rx="8" fill="#FFFBEB" stroke="#D97706" stroke-width="1.5"/>
    <text x="80" y="22" font-family="sans-serif" font-size="12" font-weight="bold" fill="#B45309" text-anchor="middle">存储与消息中间件</text>

    <!-- Redis -->
    <rect x="15" y="34" width="130" height="44" rx="6" fill="#FEF2F2" stroke="#EF4444"/>
    <text x="80" y="53" font-family="sans-serif" font-size="11" font-weight="bold" fill="#991B1B" text-anchor="middle">Redis 分布式缓存</text>
    <text x="80" y="68" font-family="monospace" font-size="9" fill="#B91C1C" text-anchor="middle">Hit Rate: 99.4%</text>

    <!-- PostgreSQL -->
    <rect x="15" y="92" width="130" height="44" rx="6" fill="#EFF6FF" stroke="#2563EB"/>
    <text x="80" y="111" font-family="sans-serif" font-size="11" font-weight="bold" fill="#1E40AF" text-anchor="middle">PostgreSQL 主从集群</text>
    <text x="80" y="126" font-family="monospace" font-size="9" fill="#1D4ED8" text-anchor="middle">pgvector + ACID</text>

    <!-- Kafka -->
    <rect x="15" y="150" width="130" height="44" rx="6" fill="#F0FDF4" stroke="#059669"/>
    <text x="80" y="169" font-family="sans-serif" font-size="11" font-weight="bold" fill="#065F46" text-anchor="middle">Apache Kafka 总线</text>
    <text x="80" y="184" font-family="monospace" font-size="9" fill="#047857" text-anchor="middle">Throughput: 120k/s</text>
  </g>

  <!-- 底部状态说明 -->
  <text x="410" y="302" font-family="sans-serif" font-size="11" fill="#64748B" text-anchor="middle">图 9-2：全矢量架构图，支持无损缩放与文本 Diff 审阅</text>
</svg>
</div>

---

### 9.3 数据可视化：柱状图、折线图与仪表盘

无需加载庞大的 ECharts 或 D3.js 外部脚本，直接利用 SVG 即可在静态 Markdown 文档中呈现丰富的数据报表：

<div align="center">
<svg width="100%" height="260" viewBox="0 0 820 260" xmlns="http://www.w3.org/2000/svg">
  <defs>
    <linearGradient id="barGrad" x1="0%" y1="0%" x2="0%" y2="100%">
      <stop offset="0%" stop-color="#3B82F6"/>
      <stop offset="100%" stop-color="#1D4ED8"/>
    </linearGradient>
    <linearGradient id="areaGrad" x1="0%" y1="0%" x2="0%" y2="100%">
      <stop offset="0%" stop-color="#10B981" stop-opacity="0.35"/>
      <stop offset="100%" stop-color="#10B981" stop-opacity="0.0"/>
    </linearGradient>
  </defs>

  <rect width="820" height="260" rx="12" fill="#0F172A"/>

  <!-- 左侧：月度性能吞吐量柱状图 -->
  <g transform="translate(30, 25)">
    <text x="0" y="15" font-family="sans-serif" font-size="13" font-weight="bold" fill="#F8FAFC">2026 Q1-Q2 系统 QPS 吞吐量 (千次/秒)</text>
    
    <!-- 坐标轴网格线 -->
    <line x1="35" y1="40" x2="360" y2="40" stroke="#334155" stroke-dasharray="3,3"/>
    <line x1="35" y1="85" x2="360" y2="85" stroke="#334155" stroke-dasharray="3,3"/>
    <line x1="35" y1="130" x2="360" y2="130" stroke="#334155" stroke-dasharray="3,3"/>
    <line x1="35" y1="175" x2="360" y2="175" stroke="#64748B" stroke-width="1.5"/>

    <!-- Y轴刻度 -->
    <text x="28" y="44" font-family="monospace" font-size="10" fill="#94A3B8" text-anchor="end">150k</text>
    <text x="28" y="89" font-family="monospace" font-size="10" fill="#94A3B8" text-anchor="end">100k</text>
    <text x="28" y="134" font-family="monospace" font-size="10" fill="#94A3B8" text-anchor="end">50k</text>
    <text x="28" y="179" font-family="monospace" font-size="10" fill="#94A3B8" text-anchor="end">0</text>

    <!-- 柱子 -->
    <rect x="52" y="115" width="28" height="60" rx="3" fill="url(#barGrad)"/>
    <text x="66" y="108" font-family="monospace" font-size="9" fill="#93C5FD" text-anchor="middle">65k</text>
    <text x="66" y="192" font-family="sans-serif" font-size="10" fill="#CBD5E1" text-anchor="middle">1月</text>

    <rect x="104" y="98" width="28" height="77" rx="3" fill="url(#barGrad)"/>
    <text x="118" y="91" font-family="monospace" font-size="9" fill="#93C5FD" text-anchor="middle">84k</text>
    <text x="118" y="192" font-family="sans-serif" font-size="10" fill="#CBD5E1" text-anchor="middle">2月</text>

    <rect x="156" y="80" width="28" height="95" rx="3" fill="url(#barGrad)"/>
    <text x="170" y="73" font-family="monospace" font-size="9" fill="#93C5FD" text-anchor="middle">105k</text>
    <text x="170" y="192" font-family="sans-serif" font-size="10" fill="#CBD5E1" text-anchor="middle">3月</text>

    <rect x="208" y="68" width="28" height="107" rx="3" fill="url(#barGrad)"/>
    <text x="222" y="61" font-family="monospace" font-size="9" fill="#93C5FD" text-anchor="middle">118k</text>
    <text x="222" y="192" font-family="sans-serif" font-size="10" fill="#CBD5E1" text-anchor="middle">4月</text>

    <rect x="260" y="54" width="28" height="121" rx="3" fill="url(#barGrad)"/>
    <text x="274" y="47" font-family="monospace" font-size="9" fill="#93C5FD" text-anchor="middle">134k</text>
    <text x="274" y="192" font-family="sans-serif" font-size="10" fill="#CBD5E1" text-anchor="middle">5月</text>

    <rect x="312" y="42" width="28" height="133" rx="3" fill="#38BDF8"/>
    <text x="326" y="35" font-family="monospace" font-size="9" fill="#7DD3FC" font-weight="bold" text-anchor="middle">148k</text>
    <text x="326" y="192" font-family="sans-serif" font-size="10" fill="#CBD5E1" text-anchor="middle">6月</text>
  </g>

  <!-- 中间分割线 -->
  <line x1="415" y1="25" x2="415" y2="235" stroke="#1E293B" stroke-width="2"/>

  <!-- 右侧：环形进度仪表盘 + 面积折线图 -->
  <g transform="translate(440, 25)">
    <text x="0" y="15" font-family="sans-serif" font-size="13" font-weight="bold" fill="#F8FAFC">SLA 可用性指标与延迟趋势</text>

    <!-- 环形仪表盘 (stroke-dasharray 计算: 周长 2 * pi * 42 ≈ 264) -->
    <g transform="translate(65, 110)">
      <circle r="42" fill="none" stroke="#1E293B" stroke-width="10"/>
      <circle r="42" fill="none" stroke="#10B981" stroke-width="10"
              stroke-dasharray="256 264" stroke-linecap="round" transform="rotate(-90)"/>
      <text x="0" y="-2" font-family="monospace" font-size="15" font-weight="bold" fill="#10B981" text-anchor="middle">99.98%</text>
      <text x="0" y="14" font-family="sans-serif" font-size="9" fill="#94A3B8" text-anchor="middle">SLA 可用率</text>
    </g>

    <!-- 面积折线图 -->
    <g transform="translate(140, 45)">
      <polygon points="0,120 0,85 45,70 90,78 135,50 180,42 210,30 210,120" fill="url(#areaGrad)"/>
      <polyline points="0,85 45,70 90,78 135,50 180,42 210,30" fill="none" stroke="#10B981" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round"/>
      <circle cx="0" cy="85" r="3.5" fill="#10B981"/>
      <circle cx="45" cy="70" r="3.5" fill="#10B981"/>
      <circle cx="90" cy="78" r="3.5" fill="#10B981"/>
      <circle cx="135" cy="50" r="3.5" fill="#10B981"/>
      <circle cx="180" cy="42" r="3.5" fill="#10B981"/>
      <circle cx="210" cy="30" r="4.5" fill="#34D399" stroke="#0F172A" stroke-width="1.5"/>
      <text x="105" y="140" font-family="sans-serif" font-size="10" fill="#94A3B8" text-anchor="middle">缓存命中率稳步提升趋势</text>
    </g>
  </g>
</svg>
</div>

---

### 9.4 数学几何图形：黄金螺旋与坐标系

利用 SVG 的 `<path>` 圆弧指令（`A rx ry x-axis-rotation large-arc-flag sweep-flag x y`），我们可以精确绘制斐波那契黄金分割矩形与黄金螺旋曲线（Golden Spiral），以及三角函数正余弦波形图。

<div align="center">
<svg width="100%" height="250" viewBox="0 0 820 250" xmlns="http://www.w3.org/2000/svg">
  <rect width="820" height="250" rx="12" fill="#FFFBEB" stroke="#FDE68A" stroke-width="1.5"/>

  <!-- 左侧：斐波那契黄金螺旋 (缩放比例 1 unit = 10px) -->
  <g transform="translate(40, 20)">
    <text x="170" y="14" font-family="sans-serif" font-size="13" font-weight="bold" fill="#78350F" text-anchor="middle">斐波那契黄金分割矩形与螺旋 (φ ≈ 1.618)</text>
    <g transform="translate(30, 28)">
      <!-- 21x13 黄金矩形细分 -->
      <rect x="0" y="0" width="130" height="130" fill="#FEF3C7" stroke="#D97706" stroke-width="1"/>
      <rect x="130" y="0" width="80" height="80" fill="#FDE68A" stroke="#D97706" stroke-width="1"/>
      <rect x="160" y="80" width="50" height="50" fill="#FCD34D" stroke="#D97706" stroke-width="1"/>
      <rect x="130" y="100" width="30" height="30" fill="#FBBF24" stroke="#D97706" stroke-width="1"/>
      <rect x="130" y="80" width="20" height="20" fill="#F59E0B" stroke="#D97706" stroke-width="1"/>
      <rect x="150" y="80" width="10" height="10" fill="#D97706" stroke="#B45309" stroke-width="1"/>
      <rect x="150" y="90" width="10" height="10" fill="#B45309" stroke="#92400E" stroke-width="1"/>

      <!-- 连续四分之一圆弧构成黄金螺旋 -->
      <path d="M 0,130 A 130,130 0 0 1 130,0
               A 80,80 0 0 1 210,80
               A 50,50 0 0 1 160,130
               A 30,30 0 0 1 130,100
               A 20,20 0 0 1 150,80
               A 10,10 0 0 1 160,90
               A 10,10 0 0 1 150,100"
            fill="none" stroke="#DC2626" stroke-width="2.5" stroke-linecap="round"/>

      <text x="65" y="70" font-family="monospace" font-size="12" fill="#92400E" text-anchor="middle">13²</text>
      <text x="170" y="45" font-family="monospace" font-size="11" fill="#92400E" text-anchor="middle">8²</text>
      <text x="185" y="110" font-family="monospace" font-size="10" fill="#92400E" text-anchor="middle">5²</text>
    </g>
    <text x="140" y="185" font-family="sans-serif" font-size="11" fill="#92400E" text-anchor="middle">数列：1, 1, 2, 3, 5, 8, 13, 21...</text>
  </g>

  <!-- 右侧：笛卡尔坐标系与三角函数波形 -->
  <g transform="translate(360, 20)">
    <text x="210" y="14" font-family="sans-serif" font-size="13" font-weight="bold" fill="#1E3A8A" text-anchor="middle">笛卡尔坐标系：y = sin(x) 与 y = cos(x)</text>
    
    <!-- 坐标轴 -->
    <line x1="20" y1="105" x2="410" y2="105" stroke="#475569" stroke-width="1.5"/>
    <line x1="40" y1="30" x2="40" y2="180" stroke="#475569" stroke-width="1.5"/>
    <text x="415" y="109" font-family="serif" font-style="italic" font-size="12" fill="#334155">x</text>
    <text x="36" y="25" font-family="serif" font-style="italic" font-size="12" fill="#334155">y</text>

    <!-- 虚线辅助线 (+1 / -1) -->
    <line x1="40" y1="45" x2="400" y2="45" stroke="#94A3B8" stroke-dasharray="4,4"/>
    <line x1="40" y1="165" x2="400" y2="165" stroke="#94A3B8" stroke-dasharray="4,4"/>
    <text x="32" y="49" font-family="monospace" font-size="10" fill="#475569" text-anchor="end">+1</text>
    <text x="32" y="169" font-family="monospace" font-size="10" fill="#475569" text-anchor="end">-1</text>

    <!-- 正弦波 sin(x) (一个周期 360px) -->
    <path d="M 40,105 C 100,105 100,45 130,45 C 160,45 160,105 220,105 C 280,105 280,165 310,165 C 340,165 340,105 400,105"
          fill="none" stroke="#2563EB" stroke-width="2.5"/>

    <!-- 余弦波 cos(x) -->
    <path d="M 40,45 C 70,45 70,105 130,105 C 190,105 190,165 220,165 C 250,165 250,105 310,105 C 370,105 370,45 400,45"
          fill="none" stroke="#E11D48" stroke-width="2" stroke-dasharray="6,3"/>

    <!-- 图例 -->
    <line x1="110" y1="198" x2="135" y2="198" stroke="#2563EB" stroke-width="2.5"/>
    <text x="142" y="202" font-family="monospace" font-size="11" fill="#1E40AF">y = sin(x)</text>

    <line x1="240" y1="198" x2="265" y2="198" stroke="#E11D48" stroke-width="2" stroke-dasharray="6,3"/>
    <text x="272" y="202" font-family="monospace" font-size="11" fill="#9F1239">y = cos(x)</text>
  </g>
</svg>
</div>

---

### 9.5 状态机与算法流程图

在编写通信协议（如 TCP 状态机）或业务审批流说明时，SVG 有限状态机（FSM）图能够清晰展示状态迁移条件。

<div align="center">
<svg width="100%" height="180" viewBox="0 0 820 180" xmlns="http://www.w3.org/2000/svg">
  <defs>
    <marker id="fsm-arrow" viewBox="0 0 10 10" refX="8" refY="5" markerWidth="6" markerHeight="6" orient="auto">
      <path d="M 0 1 L 10 5 L 0 9 z" fill="#475569"/>
    </marker>
  </defs>

  <rect width="820" height="180" rx="12" fill="#F8FAFC" stroke="#CBD5E1" stroke-width="1.5"/>
  <text x="410" y="24" font-family="sans-serif" font-size="13" font-weight="bold" fill="#1E293B" text-anchor="middle">分布式任务调度有限状态机 (Finite State Machine)</text>

  <!-- 初始黑点 -->
  <circle cx="45" cy="95" r="10" fill="#0F172A"/>
  <line x1="55" y1="95" x2="98" y2="95" stroke="#475569" stroke-width="1.8" marker-end="url(#fsm-arrow)"/>

  <!-- 状态 1: PENDING -->
  <rect x="102" y="70" width="110" height="50" rx="25" fill="#E0F2FE" stroke="#0284C7" stroke-width="2"/>
  <text x="157" y="99" font-family="monospace" font-size="12" font-weight="bold" fill="#0369A1" text-anchor="middle">PENDING</text>

  <!-- 迁移: PENDING -> RUNNING -->
  <line x1="212" y1="95" x2="296" y2="95" stroke="#475569" stroke-width="1.8" marker-end="url(#fsm-arrow)"/>
  <text x="254" y="87" font-family="monospace" font-size="10" fill="#334155" text-anchor="middle">dispatch()</text>

  <!-- 状态 2: RUNNING -->
  <rect x="300" y="70" width="115" height="50" rx="25" fill="#FEF3C7" stroke="#D97706" stroke-width="2"/>
  <text x="357" y="99" font-family="monospace" font-size="12" font-weight="bold" fill="#B45309" text-anchor="middle">RUNNING</text>

  <!-- 迁移: RUNNING -> SUCCEEDED -->
  <path d="M 415,82 L 515,52" fill="none" stroke="#16A34A" stroke-width="1.8" marker-end="url(#fsm-arrow)"/>
  <text x="462" y="56" font-family="monospace" font-size="10" fill="#15803D" text-anchor="middle">exit(0)</text>

  <!-- 状态 3: SUCCEEDED -->
  <rect x="520" y="28" width="125" height="46" rx="23" fill="#DCFCE7" stroke="#16A34A" stroke-width="2"/>
  <text x="582" y="55" font-family="monospace" font-size="12" font-weight="bold" fill="#15803D" text-anchor="middle">SUCCEEDED</text>

  <!-- 迁移: RUNNING -> FAILED -->
  <path d="M 415,108 L 515,138" fill="none" stroke="#DC2626" stroke-width="1.8" marker-end="url(#fsm-arrow)"/>
  <text x="462" y="138" font-family="monospace" font-size="10" fill="#B91C1C" text-anchor="middle">timeout / err</text>

  <!-- 状态 4: FAILED -->
  <rect x="520" y="116" width="125" height="46" rx="23" fill="#FEE2E2" stroke="#DC2626" stroke-width="2"/>
  <text x="582" y="143" font-family="monospace" font-size="12" font-weight="bold" fill="#B91C1C" text-anchor="middle">FAILED</text>

  <!-- 重试回环: FAILED -> PENDING -->
  <path d="M 520,152 C 380,175 220,175 157,124" fill="none" stroke="#64748B" stroke-width="1.5" stroke-dasharray="4,3" marker-end="url(#fsm-arrow)"/>
  <text x="340" y="166" font-family="monospace" font-size="10" fill="#475569" text-anchor="middle">retry(backoff) [attempts &lt; 3]</text>

  <!-- 终止双圆环 -->
  <line x1="645" y1="51" x2="725" y2="90" stroke="#475569" stroke-width="1.5" marker-end="url(#fsm-arrow)"/>
  <line x1="645" y1="139" x2="725" y2="102" stroke="#475569" stroke-width="1.5" marker-end="url(#fsm-arrow)"/>
  <circle cx="742" cy="95" r="14" fill="none" stroke="#0F172A" stroke-width="2"/>
  <circle cx="742" cy="95" r="9" fill="#0F172A"/>
</svg>
</div>

---

### 9.6 响应式横幅 Banner 与装饰分割线

GitHub 个人主页（Profile README）和开源仓库首页经常使用极具科技感的 SVG Banner 和波浪分割线来提升视觉吸引力：

<div align="center">
<svg width="100%" height="150" viewBox="0 0 820 150" xmlns="http://www.w3.org/2000/svg">
  <defs>
    <linearGradient id="cyberGrad" x1="0%" y1="0%" x2="100%" y2="100%">
      <stop offset="0%" stop-color="#0F172A"/>
      <stop offset="50%" stop-color="#1E1B4B"/>
      <stop offset="100%" stop-color="#312E81"/>
    </linearGradient>
    <linearGradient id="neonLine" x1="0%" y1="0%" x2="100%" y2="0%">
      <stop offset="0%" stop-color="#06B6D4" stop-opacity="0"/>
      <stop offset="50%" stop-color="#22D3EE" stop-opacity="1"/>
      <stop offset="100%" stop-color="#818CF8" stop-opacity="0"/>
    </linearGradient>
  </defs>

  <rect width="820" height="150" rx="14" fill="url(#cyberGrad)"/>

  <!-- 装饰性几何光环 -->
  <circle cx="720" cy="75" r="95" fill="none" stroke="#4F46E5" stroke-width="1" stroke-opacity="0.4"/>
  <circle cx="720" cy="75" r="65" fill="none" stroke="#06B6D4" stroke-width="1.5" stroke-dasharray="8,6" stroke-opacity="0.6"/>
  <circle cx="100" cy="75" r="80" fill="none" stroke="#EC4899" stroke-width="1" stroke-opacity="0.3"/>

  <!-- 主标题与副标题 -->
  <text x="410" y="65" font-family="sans-serif" font-size="24" font-weight="bold" fill="#FFFFFF" letter-spacing="2" text-anchor="middle">MARKDOWN × SVG VECTOR ENGINE</text>
  <rect x="160" y="80" width="500" height="2" fill="url(#neonLine)"/>
  <text x="410" y="108" font-family="monospace" font-size="13" fill="#A5B4FC" text-anchor="middle">无限分辨率 · 零外部依赖 · 极致技术文档美学</text>
</svg>
</div>

**纯矢量波浪装饰分割线：**

<svg width="100%" height="24" viewBox="0 0 820 24" xmlns="http://www.w3.org/2000/svg">
  <path d="M 0,12 Q 20.5,2 41,12 T 82,12 T 123,12 T 164,12 T 205,12 T 246,12 T 287,12 T 328,12 T 369,12 T 410,12 T 451,12 T 492,12 T 533,12 T 574,12 T 615,12 T 656,12 T 697,12 T 738,12 T 779,12 T 820,12"
        fill="none" stroke="#6366F1" stroke-width="2" stroke-linecap="round"/>
</svg>

---

## 10. 参考文献与脚注定义

[^1]: **W3C SVG 1.1 / SVG 2 Specification**: Scalable Vector Graphics (SVG) 是基于 XML 的开放标准矢量图形语言，支持 DOM 操作、CSS 样式控制与 SMIL/CSS 动画。
[^2]: **CommonMark & GitHub Flavored Markdown (GFM)**: GFM 在严格遵循 CommonMark 规范的基础上，扩展了表格（Tables）、任务列表（Task Lists）、删除线（Strikethrough）、自动链接（Autolinks）以及预警框（Alerts）等实用特性。
[^long-note]: **SVG 渲染性能提示**：在现代浏览器（Blink / WebKit / Gecko 内核）中，静态 `<svg>` 元素会被直接光栅化为 GPU 纹理图层，因此在高分屏（Retina / 4K）设备上能够呈现比传统位图锐利数倍的边缘清晰度，同时保持极低的内存占用。