<script setup lang="ts">
import { newWorld, type AdminWorld, type WorldSettings } from '~/utils/admin'

definePageMeta({ layout: 'admin' })
const { t } = useI18n()
const router = useRouter()
const versions = ref<string[]>([])
const form = ref<WorldSettings>(newWorld('default-1'))
const error = ref<unknown>(null)
const saving = ref(false)

onMounted(async () => {
  try {
    versions.value = await api<string[]>('/api/admin/balance-versions')
    if (versions.value.length && !versions.value.includes(form.value.configVersion)) form.value.configVersion = versions.value[versions.value.length - 1]!
  } catch (e) {
    error.value = e
  }
})

async function save() {
  saving.value = true
  error.value = null
  try {
    const w = await api<AdminWorld>('/api/admin/worlds', { method: 'POST', body: form.value })
    await router.replace(`/admin/worlds/${w.id}`)
  } catch (e) {
    error.value = e
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div>
    <NuxtLink to="/admin/worlds">← {{ t('admin.nav.worlds') }}</NuxtLink>
    <h1>{{ t('admin.world.create') }}</h1>
    <AdminWorldForm v-model="form" :versions="versions" :saving="saving" @submit="save">
      <FormErrors :error="error" />
    </AdminWorldForm>
  </div>
</template>
