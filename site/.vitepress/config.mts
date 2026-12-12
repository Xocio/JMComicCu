import { defineConfig } from 'vitepress'
import { readFileSync } from 'node:fs'
import { fileURLToPath } from 'node:url'

const release = JSON.parse(
  readFileSync(fileURLToPath(new URL('./release.json', import.meta.url)), 'utf-8')
)

export default defineConfig({
  base: '/',
  title: 'JMComicCu',
  description: '开源的 JMComic 第三方客户端',
  lang: 'zh-CN',
  cleanUrls: true,
  lastUpdated: true,

  head: [
    ['link', { rel: 'icon', href: '/logo.svg' }],
  ],

  themeConfig: {
    logo: '/logo.svg',
    socialLinks: [
      { icon: 'github', link: 'https://github.com/Xocio/JMComicCu' },
    ],
    search: {
      provider: 'local',
    },
  },

  locales: {
    root: {
      label: '简体中文',
      lang: 'zh-CN',
      themeConfig: {
        nav: [
          { text: '下载', link: '/download' },
          {
            text: release.version,
            items: [
              { text: '更新日志', link: 'https://github.com/Xocio/JMComicCu/blob/main/CHANGELOG.md' },
              { text: 'GitHub Releases', link: 'https://github.com/Xocio/JMComicCu/releases' },
            ],
          },
        ],
        footer: {
          message: '基于 <a href="https://github.com/Xocio/JMComicCu/blob/main/LICENSE" target="_blank" rel="noopener">GPL-3.0</a> 许可发布。本项目面向成年用户，未满 18 周岁请勿下载或使用。',
          copyright: 'Copyright © 2026 Xocio',
        },
        docFooter: { prev: '上一页', next: '下一页' },
        outline: { label: '本页目录' },
        lastUpdated: { text: '最后更新' },
        returnToTopLabel: '回到顶部',
        sidebarMenuLabel: '菜单',
        darkModeSwitchLabel: '主题',
        lightModeSwitchTitle: '切换到浅色模式',
        darkModeSwitchTitle: '切换到深色模式',
      },
    },

    en: {
      label: 'English',
      lang: 'en-US',
      link: '/en/',
      themeConfig: {
        nav: [
          { text: 'Download', link: '/en/download' },
          {
            text: release.version,
            items: [
              { text: 'Changelog', link: 'https://github.com/Xocio/JMComicCu/blob/main/CHANGELOG.md' },
              { text: 'GitHub Releases', link: 'https://github.com/Xocio/JMComicCu/releases' },
            ],
          },
        ],
        footer: {
          message: 'Released under the <a href="https://github.com/Xocio/JMComicCu/blob/main/LICENSE" target="_blank" rel="noopener">GPL-3.0</a> License. For adults only; do not download or use if you are under 18.',
          copyright: 'Copyright © 2026 Xocio',
        },
      },
    },
  },
})
