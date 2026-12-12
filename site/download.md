# 下载

<script setup>
import rel from './.vitepress/release.json'
const MIRROR = 'https://dl.wedeep.top/'
const GH = 'https://github.com/Xocio/JMComicCu/releases'
const files = [{ label: 'JMComicCu 应用', fit: 'Android 8.0+', a: rel.app }]
  .map((f) => ({ ...f, file: f.a?.file || '', sha: f.a?.sha256 || '', url: f.a?.file ? MIRROR + f.a.file : '' }))
</script>

::: tip 国内用户请走直链
GitHub 在部分网络环境下无法访问或速度极慢，本站提供**国内直链**，无需代理即可下载。两个渠道分发的是同一份文件，可用下方 SHA-256 自行校验。
:::

<DownloadCard inline />

## 全部文件

<table class="dl-table">
  <thead>
    <tr><th>组件</th><th>适用</th><th>文件</th><th>下载</th></tr>
  </thead>
  <tbody>
    <tr v-for="f in files" :key="f.label">
      <td><strong>{{ f.label }}</strong></td>
      <td>{{ f.fit }}</td>
      <td><code v-if="f.file">{{ f.file }}</code><span v-else class="dl-na">暂未提供</span></td>
      <td><template v-if="f.url"><a :href="f.url">国内直链</a> · <a :href="GH">GitHub</a></template><a v-else :href="GH">GitHub</a></td>
    </tr>
  </tbody>
</table>

::: details 文件校验（SHA-256）

<div class="dl-sums">
  <template v-for="f in files" :key="f.file">
    <div v-if="f.file" class="dl-sum"><span>{{ f.file }}</span><code>{{ f.sha }}</code></div>
  </template>
</div>

请勿使用来源不明的二次打包版本。校验方式：

- **手机上** —— 用 MT 管理器等文件管理器查看文件的 SHA-256。
- **电脑上** —— Windows 执行 `certutil -hashfile 文件名 SHA256`，Linux / macOS 执行 `sha256sum 文件名`。

:::

## 环境要求

- Android 8.0（API 26）及以上
- 安装时需要允许浏览器或文件管理器安装未知来源应用

## 声明

本项目面向成年用户；未满 18 周岁请勿下载、安装或使用。JMComicCu 与 JMComic / 禁漫天堂及其关联方没有隶属、合作、授权或官方认可关系，仓库与本站不提供、不存储漫画内容。
