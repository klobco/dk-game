<script setup lang="ts">
const { locale, locales, t } = useI18n()
const { changeLocale } = useAuth()

async function onChange(event: Event) {
  const code = (event.target as HTMLSelectElement).value as 'en' | 'sk' | 'cs'
  await changeLocale(code)
}
</script>

<template>
  <label class="language">
    <span class="sr-only">{{ t('nav.language') }}</span>
    <select :value="locale" @change="onChange">
      <option v-for="l in locales" :key="l.code" :value="l.code">{{ l.name }}</option>
    </select>
  </label>
</template>
