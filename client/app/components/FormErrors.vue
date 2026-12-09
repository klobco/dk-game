<script setup lang="ts">
import { ApiError } from '~/composables/useApi'

const props = defineProps<{ error: unknown }>()
const { t } = useI18n()
const fieldErrors = computed(() => (props.error instanceof ApiError ? props.error.fields : []))
</script>

<template>
  <div v-if="error" class="error" role="alert">
    <p>{{ t(errorKey(error)) }}</p>
    <ul v-if="fieldErrors.length">
      <li v-for="f in fieldErrors" :key="f.field">{{ f.field }}: {{ t(`fields.${f.code}`) }}</li>
    </ul>
  </div>
</template>
