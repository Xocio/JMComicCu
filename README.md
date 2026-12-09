<p align="center"><img src="docs/images/banner.svg" alt="JMComicCu" width="560"></p>

# JMComicCu

[English](README.en.md) | 简体中文

> 本项目面向成年用户；未满 18 周岁请勿下载、编译、安装或使用。

JMComicCu 是一个 Android 第三方漫画客户端。界面基于 [ZeroUI](https://github.com/Xocio/ZeroUI)，同一套页面可以在 Miuix 与 Material 3 两种风格间切换；协议、网络与图片处理沿用 [JMComicX](https://github.com/Sakura-TWT/JMComicX) 的 `core` 模块。

JMComicCu 与 JMComic / 禁漫天堂及其关联方没有隶属、合作、授权或官方认可关系。仓库不提供、不存储漫画内容，应用显示的数据来自用户主动访问的第三方服务。

## 项目说明

本项目是重复造轮子的项目。已有 [JMComicX](https://github.com/Sakura-TWT/JMComicX)、[jmcomic-miuix](https://github.com/137458/jmcomic-miuix) 等优秀的项目，我原本想在它们的基础上完善，但是懒得提交 PR，毕竟受制于人，所以干脆基于 [ZeroUI](https://github.com/Xocio/ZeroUI)，参考上面两个仓库重新写了一份自用，并以 GPL-3.0 开源。

你可以自由选择更好的项目，谢谢！

## 功能

- 首页：按口味推荐的信息流（口味数据只保存在本机），双击标题回到顶部。
- 分类：排行榜（周榜、月榜）、每周必看、连载、最新、精选、随机、热门标签、作者、小说与文章。
- 搜索：标题、标签、作者、禁漫号，搜索历史、热门标签与排行榜。
- 详情：封面、作者、标签、简介、评论、章节目录与相关推荐。
- 阅读：竖向连续、横向翻页（左右方向可选）与横屏双页，分段图片还原，缩放，预加载，自动滚动与翻页。
- 账号：登录、注册、找回密码、签到、任务与称号、收藏夹、标签收藏、云端阅读历史。
- 书架：本地分组书架与新章节提醒，桌面小组件。
- 下载：离线下载，导出为文件夹或 zip，可限制仅 Wi-Fi。
- 外观：Miuix 与 Material 3 两种风格，Liquid Glass 底栏、顶栏模糊、自定义配色，适配平板。
- 其他：简体中文、English、Русский 界面，数据备份与恢复，应用内更新。

## 模块

```text
:app  ──▶  :kit   界面框架（ZeroUI）
  │
  └────▶  :core  协议、网络、线路、会话、图片还原（纯 Kotlin，来自 JMComicX）
```

| 模块 | 内容 |
| --- | --- |
| `:core` | API 路由、Token、响应解密、动态域名与线路选择、Cookie 会话、章节模板、图片分段还原 |
| `:kit` | ZeroUI 设计系统：主题、组件、导航、动效、液态玻璃 |
| `:app` | 页面与状态：`comic`（数据仓库、图片请求、分页）与 `feature/*`（首页、排行、搜索、详情、阅读、我的、设置） |
| `:baselineprofile` | 生成 Baseline Profile 并测量冷启动 |

## 环境

- JDK 21
- Android SDK 37（platform 37.2）
- 运行要求 Android 13（API 33）及以上

## 常用命令

```bash
./gradlew :app:assembleDebug
./gradlew :core:test testDebugUnitTest lintDebug
bash tools/ci.sh
```

`core` 中的真实环境测试默认跳过，设置环境变量 `JMX_LIVE=1` 后才会联网运行。

## 致谢

- [Sakura-TWT/JMComicX](https://github.com/Sakura-TWT/JMComicX)：`core` 模块与图片还原实现的原项目。
- [137458/jmcomic-miuix](https://github.com/137458/jmcomic-miuix)：功能与交互的参考。
- [HapeLee/JMComicX](https://github.com/HapeLee/JMComicX)：JMComicX 的分支，`core` 模块取自此处。
- [Xocio/ZeroUI](https://github.com/Xocio/ZeroUI)：界面框架。
- [compose-miuix-ui/miuix](https://github.com/compose-miuix-ui/miuix)、Jetpack Compose、OkHttp、Coil 等开源项目。

第三方代码与依赖的许可证见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。

## 许可证

[GPL-3.0](LICENSE)

## 免责声明

本项目仅用于技术研究与学习交流，不提供商业化服务。用户应自行确认所在地法律法规、平台规则和账号服务条款，并对账号登录、内容访问和缓存行为承担责任。漫画、图片、文本及相关内容的版权归原作者与权利方所有。
