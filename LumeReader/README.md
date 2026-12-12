# Lume 阅读 · Android 本地阅读器

Material 3 风格的纯本地离线阅读 App，支持 **Markdown / TXT / EPUB / PDF** 四种格式。
无账号、无联网请求、无广告；书籍文件只通过系统文件选择器授权读取，**不复制、不上传**，从书架移除也不会删除源文件。

> 当前版本：1.6.8（versionCode 26）

## 技术栈与约束

- Kotlin 2.0.21 · Jetpack Compose · Material 3 · DataStore Preferences · 系统 PdfRenderer
- AGP 8.5.2 / Gradle 8.7 / JDK 17 / compileSdk 34 / minSdk 26 / targetSdk 34
- **正文全部原生渲染**：Compose `Text` + 自研预分页，无 WebView、无 HTML 排版、无 JS 桥
- **零第三方集成库**：依赖只有 AndroidX 与 Kotlin 官方组件，全部列在 `app/build.gradle.kts`
- **直开源文件**：通过 SAF `openFileDescriptor` 按需读取，导入不复制源文件
- 四种格式各有独立解析器，但共用同一套分页（`Slice` / `Page`）与渲染管线

## 功能

| 模块 | 说明 |
| --- | --- |
| 书库 | 封面网格 / 列表双视图，MD3 顶栏与筛选芯片，书名搜索，继续阅读只显示最近一本 |
| 导入 | 系统文件选择器多选导入，只列出受支持的 MIME 类型；也支持从其他 App「用 Lume 打开」/ 分享进入 |
| Markdown | 自研解析：标题层级、GFM 表格、引用 / 列表 / 代码块、行内样式、链接，自动生成目录 |
| TXT | 编码嗅探（UTF-8 / UTF-16 / GB18030），空行分段，识别「第 N 章 / Chapter N」生成目录 |
| EPUB | 自研 ZIP / OPF / nav / ncx 解析，章节阅读、层级可折叠目录、fragment 锚点跳转、内嵌图片、章间自动续翻 |
| PDF | 系统 PdfRenderer 逐页渲染，按真实宽高比自适应屏幕宽度，不裁剪、无页码、无圆角 |
| 阅读 | 左右翻页 / 上下连续滚动两种模式，页间淡分割线；字号、行距、页边距、两端对齐、内置三族字体与导入字体 |
| 外观 | 跟随系统 / 纸白 / 米黄 / 夜间四套纸张配色；浅色 / 深色 / 跟随系统主题，动态取色与 4 套种子色 |
| 进度 | 内容锚点（块索引 + 字符偏移）+ 页内滚动比例保存，与字号、行距、屏幕尺寸无关；底部只读进度行与精确跳转面板 |
| 书签 | 任意位置添加，目录面板中查看 / 跳转 / 删除 |
| 性能 | 后台整章预分页、协作式取消、AnnotatedString 组合内缓存、按字节预算淘汰的位图缓存、可靠写盘通道 |

## 工程结构

```
app/src/main/java/com/lume/reader/
├── LumeApp.kt               # Application + 手工依赖容器 + ViewModel 工厂
├── MainActivity.kt          # 入口，处理 ACTION_VIEW / ACTION_SEND 外部打开
├── data/
│   ├── Book.kt              # 书籍 / 书签 / 目录模型，格式枚举
│   ├── LibraryRepository.kt # 书库存储（DataStore）、SAF 读取、进度与书签
│   ├── SettingsRepository.kt# 阅读与外观设置
│   └── FontStore.kt         # 自定义字体导入与管理
├── format/
│   ├── TextRead.kt          # 编码嗅探与流式文本读取
│   ├── MarkdownParser.kt    # Markdown → RichDoc
│   ├── TxtParser.kt         # 分段与章节识别
│   ├── RichDoc.kt           # 统一内容块模型（Block）
│   ├── HtmlBlocks.kt        # EPUB XHTML 流式分词与空白折叠
│   ├── EpubBook.kt          # EPUB 解析（OPF / nav / ncx / 资源）
│   ├── NavTocParser.kt      # 层级目录解析
│   ├── ZipChannel.kt        # 自研 ZIP 读取与前缀解压
│   ├── BookProbe.kt         # 导入时元信息与封面提取
│   ├── PdfBook.kt           # PdfRenderer 封装
│   └── Paper.kt             # 纸张配色
├── ui/
│   ├── LibraryScreen.kt     # 书架界面
│   ├── ReaderScreen.kt      # 阅读器容器（顶栏 / 底部进度 / 沉浸模式 / 重排定位）
│   ├── components/          # 封面、跳转面板、进度行
│   ├── reader/              # 分页器、原生阅读器、PDF 阅读器、样式
│   ├── sheets/              # 目录树、阅读设置、外观设置
│   └── theme/               # M3 配色与字体
└── vm/                      # LibraryViewModel / ReaderViewModel / JumpMath
app/src/test/                # JVM 单元测试（48 项）
```

## 构建

### 环境要求

- **JDK 17**
- **Android SDK Platform 34** 与 **Build-Tools 34.0.0**
- 首次构建需要联网：Gradle Wrapper 下载 Gradle 8.7，Gradle 下载 AGP / AndroidX / Kotlin 依赖

### Android Studio（推荐）

1. 解压后，用 Android Studio（2024.1 / Koala 或更新版本）打开**本目录**（含 `settings.gradle.kts` 的那一层）；
2. IDE 会自动生成本机的 `local.properties`（`sdk.dir` 指向你的 SDK），等待 Gradle Sync 完成后直接 Run 即可。

> 源码包内**不含** `local.properties`，因为它记录的是本机 SDK 的绝对路径，不应随工程分发。

### 命令行

```bash
# 设置 ANDROID_HOME（或先让 Android Studio 生成 local.properties）
export ANDROID_HOME=/path/to/Android/Sdk

./gradlew assembleDebug          # 调试包
./gradlew assembleRelease        # 发布包，用仓库内置 keystore 签名
./gradlew testReleaseUnitTest    # 48 项 JVM 单元测试
```

Release 签名使用 `app/lume-release.keystore`，alias `lume`，密码 `lume1234`。该密钥仅用于本地构建与自测，正式分发请自行替换。

产物路径：`app/build/outputs/apk/<buildType>/app-*.apk`

### Gradle 镜像说明

`gradle/wrapper/gradle-wrapper.properties` 默认指向腾讯云镜像以便国内下载。若该地址在你的网络不可达，把 `distributionUrl` 改为官方地址即可：

```
distributionUrl=https\://services.gradle.org/distributions/gradle-8.7-bin.zip
```

依赖仓库在 `settings.gradle.kts` 中使用标准的 `google()` / `mavenCentral()` / `gradlePluginPortal()`，不需要任何额外的 init 脚本或私有仓库配置。

## 使用

1. 打开 App，点右下角「导入」选择 md / txt / epub / pdf 文件；也可在文件管理器里用 Lume 阅读直接打开；
2. 点封面进入阅读；点屏幕中央呼出 / 收起工具栏；
3. 左右翻页模式下点左右两侧翻页，连续滚动模式下只靠滑动翻页，点击仅呼出工具栏；
4. 工具栏提供：返回 · 书签 · 层级目录（可折叠） · 阅读设置；
5. 点底部进度行展开跳转面板，可拖动滑块预览或输入精确页码 / 章号，必须点「跳转」才落位；进度线本身只读，不会误触；
6. 长按封面可移除书籍，源文件不受影响；
7. 自定义字体在阅读设置中导入 ttf / otf / ttc，保存在应用私有目录。
