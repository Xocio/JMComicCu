---
layout: page
title: Download
description: Download JMComicCu
navbar: false
footer: false
---

<script setup>
import rel from '../.vitepress/release.json'
</script>

<style>
.VPLocalNav { display: none !important; }
</style>

<a class="dl-home" href="/en/">
  <img src="/logo.svg" alt="" />
  <span>JMComicCu</span>
</a>

<div class="dl-wrap">
  <header class="dl-head">
    <img class="dl-logo" src="/logo.svg" alt="JMComicCu" />
    <h1 class="dl-title">Download JMComicCu</h1>
    <p class="dl-sub">{{ rel.version }}</p>
  </header>
  <DownloadCard />
  <p class="dl-foot"><a href="https://github.com/Xocio/JMComicCu">Source code</a><span class="dl-dot">·</span><a href="/en/download">All files</a></p>
</div>
