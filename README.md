# Trajectory (轨迹) 📍

**Trajectory** 是一款基于 **Jetpack Compose** 与 **Kotlin** 开发的现代 Android 轨迹记录与地图可视化应用。应用支持后台持续定位、自定义采样频率、基于 OpenStreetMap (osmdroid) 的轨迹渲染、逆地理编码地址解析以及多语言动态切换。

---

## 🌟 核心特性

- 📍 **后台高精度位置记录**
  - 基于 Android **前台服务 (Foreground Service)** 与 `LocationManager`，即使应用处于后台或设备锁屏状态也能稳定记录轨迹。
  - 支持前台服务通知展示，实时查看当前记录状态。

- ⏱️ **自定义采样频率**
  - 提供多档灵活的定位采集间隔设置（30秒、1分钟、2分钟、5分钟、10分钟、15分钟）。
  - 基于高效的纳米级时间戳采样校验 (`LocationSampler`)，兼顾记录精度与设备续航。

- 🗺️ **地图轨迹可视化**
  - 集成 **osmdroid (OpenStreetMap)** 开源地图引擎。
  - 智能显示**起点 (绿色)**、**终点 (红色)** 以及**途经点 (蓝色)** 标记。
  - 自动计算轨迹外包矩形 (BoundingBox)，平滑缩放与调整视野。
  - 点击轨迹点可弹出详细卡片，查看具体地址、坐标及准确记录时间。

- 🏠 **逆地理编码与地址解析**
  - 内置异步逆地理编码服务，将 GPS 经纬度坐标解析为可读的具体地址，且解析过程不阻塞定位数据的本地写入。

- 💾 **本地 SQLite 数据存储**
  - 使用原生的 SQLite (`SQLiteOpenHelper`) 实现轨迹点数据的持久化保存。
  - 支持轨迹记录统计、最新位置预览及一键数据清空（含二次确认弹窗）。

- 🌐 **多语言界面支持 (i18n)**
  - 支持跟随系统语言、简体中文 (`zh-CN`)、繁体中文 (`zh-TW`) 及英文 (`en`) 的应用内实时切换。

- 🎨 **现代 Jetpack Compose UI**
  - 全面基于 **Material 3** 设计规范打造。
  - 采用 **Edge-to-Edge** 沉浸式状态栏与导航栏设计，结合流畅的动画与状态响应式布局。

---

## 🛠️ 技术栈

| 模块 | 技术方案 |
| --- | --- |
| **语言** | Kotlin |
| **UI 框架** | Jetpack Compose (Material 3, Material Icons Extended) |
| **架构模式** | MVVM (ViewModel, Flow, StateFlow, Coroutines) |
| **导航** | Jetpack Navigation Compose |
| **地图引擎** | osmdroid (`org.osmdroid:osmdroid-android`) |
| **定位服务** | Android Location API / Play Services Location |
| **本地存储** | SQLite (`SQLiteOpenHelper`) + SharedPreferences |
| **构建工具** | Gradle (Kotlin DSL), Android Gradle Plugin 8.x+ |
| **目标 SDK** | `compileSdk` 37 / `targetSdk` 37 / `minSdk` 24 |

---

## 📁 项目结构

```text
com.movement.trajectory
├── MainActivity.kt               # 应用入口 Activity
├── data
│   ├── db
│   │   └── TrackDatabaseHelper.kt  # SQLite 数据库帮助类 (轨迹点增删改查)
│   ├── model
│   │   └── TrackPoint.kt           # 轨迹点数据模型
│   └── pref
│       └── PreferenceManager.kt    # SharedPreferences 偏好配置管理 (采样间隔/语言)
├── service
│   ├── LocationManagerHelper.kt   # 定位获取与逆地理编码辅助类
│   ├── LocationSampler.kt         # 采样间隔校验器
│   └── LocationService.kt        # 后台前台定位服务 (Foreground Service)
└── ui
    ├── components
    │   ├── PrimaryGradientButton.kt# 渐变主按钮组件
    │   ├── StatusCard.kt          # 首页状态卡片组件
    │   └── TrackMapCanvas.kt      # 地图轨迹渲染画布 (osmdroid)
    ├── home
    │   ├── HomeScreen.kt          # 首页 (控制开始/停止记录、状态统计)
    │   └── HomeViewModel.kt       # 首页 ViewModel
    ├── navigation
    │   └── AppNavigation.kt       # 导航图路由管理
    ├── settings
    │   ├── SettingsScreen.kt      # 设置页 (间隔设置、语言切换、清空数据)
    │   └── SettingsViewModel.kt   # 设置 ViewModel
    ├── theme
    │   ├── Color.kt               # 配色方案
    │   ├── Theme.kt               # 主题配置 (Material 3)
    │   └── Type.kt                # 字体排版
    └── track
        ├── TrackScreen.kt         # 轨迹地图查看页
        └── TrackViewModel.kt      # 轨迹页 ViewModel
```

---

## 🚀 编译与运行

### 环境要求
- **Android Studio**: Ladybug (2024.2.1) 或更高版本
- **JDK**: 11 或更高
- **Android 设备/模拟器**: Android 7.0 (API 24) 及以上

### 构建步骤
1. 克隆或下载本仓库项目：
   ```bash
   git clone <repository-url>
   cd Trajectory
   ```
2. 使用 Android Studio 打开项目。
3. 等待 Gradle 自动完成依赖同步 (Gradle Sync)。
4. 连接 Android 设备或启动模拟器，点击 **Run 'app'** (或使用终端运行构建)：
   ```bash
   ./gradlew assembleDebug
   ```

---

## 🔑 权限说明

应用运行需要以下主要权限：

- `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION`: 获取精确/粗略位置信息。
- `ACCESS_BACKGROUND_LOCATION`: 后台持续获取定位（需要用户授权）。
- `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_LOCATION`: 运行前台定位服务。
- `POST_NOTIFICATIONS`: 发送前台服务状态通知 (Android 13+)。
- `INTERNET` / `ACCESS_NETWORK_STATE`: 下载 OpenStreetMap 地图瓦片及逆地理编码请求。

---

## 📄 许可证

本项目采用 [MIT License](LICENSE) 许可证。
