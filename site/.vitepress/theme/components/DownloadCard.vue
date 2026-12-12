<script setup lang="ts">
import { computed } from 'vue'
import { useData } from 'vitepress'
import rel from '../../release.json'

const MIRROR = 'https://dl.wedeep.top/'

const props = defineProps<{ inline?: boolean }>()

const { lang } = useData()
const en = computed(() => lang.value.startsWith('en'))

const url = computed(() => (rel.app.file ? MIRROR + rel.app.file : ''))
const text = computed(() =>
  en.value
    ? { desc: 'Requires Android 8.0 or later', btn: 'Download APK', off: 'Not available yet' }
    : { desc: '需要 Android 8.0 及以上', btn: '下载 APK', off: '暂未提供' },
)
</script>

<template>
  <div class="dl vp-raw" :class="{ 'is-inline': props.inline }">
    <p v-if="props.inline" class="dl-ver-line">{{ rel.version }}</p>
    <p class="dl-desc">{{ text.desc }}</p>
    <a v-if="url" class="dl-btn" :href="url">{{ text.btn }}</a>
    <span v-else class="dl-btn is-off" aria-disabled="true">{{ text.off }}</span>
  </div>
</template>

<style scoped>
.dl {
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
}

.dl-ver-line {
  margin: 0 0 20px;
  font-size: 13px;
  line-height: 1.5;
  color: var(--vp-c-text-3);
}

.dl-desc {
  margin: 0;
  font-size: 15px;
  line-height: 1.6;
  color: var(--vp-c-text-2);
}

.dl-btn {
  display: inline-block;
  min-width: 200px;
  margin-top: 28px;
  padding: 0 32px;
  border-radius: 999px;
  font-size: 15px;
  font-weight: 600;
  line-height: 46px;
  color: var(--vp-button-brand-text);
  background: var(--vp-button-brand-bg);
  text-decoration: none;
  transition: background-color .2s;
}

.dl-btn:hover {
  color: var(--vp-button-brand-hover-text);
  background: var(--vp-button-brand-hover-bg);
}

.dl-btn:focus-visible {
  outline: 2px solid var(--vp-c-brand-1);
  outline-offset: 2px;
}

.dl-btn.is-off {
  color: var(--vp-c-text-3);
  background: var(--vp-c-default-soft);
  cursor: not-allowed;
}

.dl.is-inline {
  margin: 20px 0 8px;
  padding: 36px 24px 40px;
  border-radius: 12px;
  background: var(--vp-c-bg-soft);
}

@media (max-width: 640px) {
  .dl-btn {
    width: 100%;
  }

  .dl.is-inline {
    padding: 28px 16px 28px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .dl-btn {
    transition: none;
  }
}
</style>
