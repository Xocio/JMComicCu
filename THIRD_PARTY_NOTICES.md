# 第三方声明

JMComicCu 以 GPL-3.0 发布，其中包含以下第三方代码与依赖，它们继续遵循各自的许可证。

## 源代码

| 目录 / 文件 | 来源 | 许可证 |
| --- | --- | --- |
| `core/` | [Sakura-TWT/JMComicX](https://github.com/Sakura-TWT/JMComicX) 的 `core` 模块（取自其分支 [HapeLee/JMComicX](https://github.com/HapeLee/JMComicX)），保留原包名 `io.kazusa.jmcomic.core` | GPL-3.0 |
| `app/.../comic/ComicImages.kt` 中的分段图片还原解码器 | 根据 JMComicX 阅读器的实现改写 | GPL-3.0 |
| `kit/`、`app/` 的界面框架 | [Xocio/ZeroUI](https://github.com/Xocio/ZeroUI) | Apache-2.0 |
| `kit/src/main/java/com/zeroui/kit/effect` 中带 `compose-miuix-ui contributors` 版权头的文件 | Miuix | Apache-2.0 |
| `kit/src/main/java/com/zeroui/kit/glass` 中的液态玻璃控件与手势动画 | AndroidLiquidGlass 示例 | Apache-2.0 |

上述 Apache-2.0 代码调整了包名、内部依赖和参数。

## 依赖

| 项目 | 许可证 | 地址 |
| --- | --- | --- |
| Jetpack Compose、AndroidX | Apache-2.0 | https://developer.android.com/jetpack/androidx |
| Miuix | Apache-2.0 | https://github.com/compose-miuix-ui/miuix |
| Backdrop | Apache-2.0 | https://github.com/Kyant0/AndroidLiquidGlass |
| Shapes | Apache-2.0 | https://github.com/Kyant0/Shapes |
| MaterialKolor | MIT | https://github.com/jordond/MaterialKolor |
| AboutLibraries | Apache-2.0 | https://github.com/mikepenz/AboutLibraries |
| OkHttp | Apache-2.0 | https://github.com/square/okhttp |
| Coil | Apache-2.0 | https://github.com/coil-kt/coil |
| kotlinx.serialization、kotlinx.coroutines | Apache-2.0 | https://github.com/Kotlin |

许可证全文：

- GPL-3.0：见仓库根目录 [LICENSE](LICENSE)
- Apache-2.0：https://www.apache.org/licenses/LICENSE-2.0
