<script setup lang="ts">
import type { AdminWorld } from '~/utils/admin'

definePageMeta({ layout: 'admin' })
const { t, locale } = useI18n()
const worlds = ref<AdminWorld[]>([])
const error = ref<unknown>(null)

onMounted(async () => {
  try {
    worlds.value = await api<AdminWorld[]>('/api/admin/worlds')
  } catch (e) {
    error.value = e
  }
})
const date = (iso: string) => new Date(iso).toLocaleDateString(locale.value)
</script>

<template>
  <div>
    <div class="head">
      <h1>{{ t('admin.nav.worlds') }}</h1>
      <NuxtLink to="/admin/worlds/new" class="button">＋ {{ t('admin.world.create') }}</NuxtLink>
    </div>
    <FormErrors :error="error" />
    <div class="scroll">
      <div class="table-scroll">
        <table class="admin-table">
          <thead>
            <tr>
              <th>#</th><th>{{ t('admin.world.name') }}</th><th>{{ t('admin.world.m.speed') }}</th><th>{{ t('admin.world.mapSize') }}</th>
              <th>{{ t('admin.world.players') }}</th><th>{{ t('admin.world.villages') }}</th><th>{{ t('admin.world.startsAt') }}</th><th>{{ t('admin.world.status') }}</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="w in worlds" :key="w.id">
              <td>{{ w.id }}</td>
              <td><NuxtLink :to="`/admin/worlds/${w.id}`">{{ w.settings.name }}</NuxtLink></td>
              <td>{{ w.settings.speed }}×</td>
              <td>{{ w.settings.mapSize }}</td>
              <td>{{ w.stats.players }}</td>
              <td>{{ w.stats.villages }} <small class="muted">({{ w.stats.abandoned }} {{ t('admin.world.abandonedShort') }})</small></td>
              <td>{{ date(w.settings.startsAt) }}</td>
              <td>{{ w.settings.openForJoin ? t('admin.world.open') : t('admin.world.closed') }}</td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>
  </div>
</template>

<style scoped>
.head { display: flex; justify-content: space-between; align-items: center; gap: .5rem; flex-wrap: wrap; margin-bottom: .6rem; }
.head h1 { margin: 0; }
.scroll { overflow-x: auto; }
</style>
