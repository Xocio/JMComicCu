# Download

<script setup>
import rel from '../.vitepress/release.json'
const MIRROR = 'https://dl.wedeep.top/'
const GH = 'https://github.com/Xocio/JMComicCu/releases'
const files = [{ label: 'JMComicCu app', fit: 'Android 8.0+', a: rel.app }]
  .map((f) => ({ ...f, file: f.a?.file || '', sha: f.a?.sha256 || '', url: f.a?.file ? MIRROR + f.a.file : '' }))
</script>

::: tip Direct mirror
GitHub is slow or unreachable in some regions, so this site serves a **direct mirror**. Both channels distribute the same file; verify it with the SHA-256 below.
:::

<DownloadCard inline />

## All files

<table class="dl-table">
  <thead>
    <tr><th>Component</th><th>Requires</th><th>File</th><th>Download</th></tr>
  </thead>
  <tbody>
    <tr v-for="f in files" :key="f.label">
      <td><strong>{{ f.label }}</strong></td>
      <td>{{ f.fit }}</td>
      <td><code v-if="f.file">{{ f.file }}</code><span v-else class="dl-na">Not available yet</span></td>
      <td><template v-if="f.url"><a :href="f.url">Mirror</a> · <a :href="GH">GitHub</a></template><a v-else :href="GH">GitHub</a></td>
    </tr>
  </tbody>
</table>

::: details Checksum (SHA-256)

<div class="dl-sums">
  <template v-for="f in files" :key="f.file">
    <div v-if="f.file" class="dl-sum"><span>{{ f.file }}</span><code>{{ f.sha }}</code></div>
  </template>
</div>

Do not use repackaged copies from unknown sources. To verify:

- **On the phone** — view the file's SHA-256 in a file manager such as MT Manager.
- **On a computer** — run `certutil -hashfile <file> SHA256` on Windows, or `sha256sum <file>` on Linux / macOS.

:::

## Requirements

- Android 8.0 (API 26) or later
- Allow your browser or file manager to install unknown apps

## Notice

For adults only; do not download, install or use if you are under 18. JMComicCu is not affiliated with, partnered with, authorized or endorsed by JMComic or its related parties. Neither the repository nor this site provides or stores comic content.
