# 天色隐私说明 / TianSe Privacy Notice

生效日期：2026-08-07

天色不要求注册账号，不含广告，也未集成统计分析、行为追踪或遥测服务。

## 我们如何处理数据

- **位置**：在获得系统授权后，App 使用设备位置生成当前位置的天色。位置权限可以随时在 Android 系统设置中撤销。
- **联网请求**：仅在刷新天气与时区时，所选地点的经纬度会通过 HTTPS 直接发送给 Open-Meteo。Open-Meteo 对请求的处理适用其[服务条款](https://open-meteo.com/en/terms)。
- **本地数据**：保存的城市、城市顺序、当前选择、偏好与小组件配置保存在设备本地。
- **本地计算**：城市检索和太阳位置计算在设备上完成，不会上传搜索词或城市列表。

你可以通过清除 App 数据或卸载 App 删除本地保存的信息。本项目没有自建服务器，也不会出售个人信息。

完整源代码公开于：https://github.com/MorpheLeong/tianse

---

TianSe requires no account and includes no ads, analytics, tracking, or telemetry. With permission, device location is used to render the local sky. Selected coordinates are sent directly to Open-Meteo over HTTPS only when weather and timezone data are refreshed. Saved cities, preferences, widget settings, city search, and solar calculations remain on the device. Local data can be removed by clearing app data or uninstalling the app.