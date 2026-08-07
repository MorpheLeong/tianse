# 天色 TianSe

> **v1.0 Beta** · 用太阳的位置与天空的颜色，呈现某地此刻的时间感。

天色是一款 Android 应用。首页会根据所选地点、日期与太阳位置生成具有方向感的动态天色，并展示当地时间、日出与日落；桌面小组件也可以分别选择不同城市。项目中还藏着「天色实验室」，留给愿意探索的人发现。

## 主要功能

- 简体中文、繁体中文、英文、日文、韩文均可搜索城市；名称显示跟随系统语言
- 城市搜索与太阳位置计算可在本地完成
- 首页与 2×2、4×2 小组件共享天色模型
- 城市卡片显示各地当前时间与天色，可拖动排序
- 界面支持五种语言，并跟随系统浅色／深色模式

## 如何实现

- 太阳位置：根据经纬度、日期和时区在设备端计算，并映射为方向性渐变
- 城市检索：由 GeoNames 数据生成精简的多语言本地索引
- 天气与时区：联网刷新时使用 Open-Meteo API
- 界面：Kotlin、Jetpack Compose、Material 3 与 Glance

## 使用

允许定位后，首页会显示当前位置；也可以进入城市设置搜索并保存地点。长按城市卡片可调整顺序，左滑可删除；添加桌面小组件时可单独选择城市。

## 数据与致谢

- [GeoNames](https://www.geonames.org/)：城市与多语言地名数据，[CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)
- [Open-Meteo](https://open-meteo.com/)：天气与时区数据，[CC BY 4.0](https://open-meteo.com/en/license)
- 太阳计算参考 [NOAA Solar Calculator](https://gml.noaa.gov/grad/solcalc/calcdetails.html) 所述算法

详细说明见 [PRIVACY.md](PRIVACY.md) 和 App 设置页底部。

## 构建

需要 JDK 17 与 Android SDK：

    ./gradlew assembleDebug

APK 位于 app/build/outputs/apk/debug/app-debug.apk。

## 许可

Copyright © 2026 bugseekerL

本项目依照 [GNU GPL v3 或更高版本](LICENSE) 发布。你可以使用、研究、修改和再发布；公开分发修改版或衍生作品时，必须继续以 GPL 提供相应源代码。