<script setup lang="ts">
import { TRIBE_PERMISSIONS, TRIBE_ROLES, assignableRoles, roleCan, type TribeMember, type TribeRole } from '~/utils/tribe'

// Members with their roles; leaders change roles and remove members below them. The table at the bottom shows
// what every role may do.
const { t, locale } = useI18n()
const confirm = useConfirm()
const { home, busy, act } = useTribe()
const { village } = useVillageState()
const myRole = computed(() => home.value?.role ?? 'RECRUIT')
const when = (iso: string) => new Date(iso).toLocaleDateString(locale.value)

function options(m: TribeMember): TribeRole[] {
  if (m.playerId === village.value?.playerId) return []
  return assignableRoles(myRole.value, m.role)
}

async function setRole(m: TribeMember, role: string) {
  if (role === m.role) return
  if (role === 'FOUNDER' && !(await confirm({ text: t('tribe.members.handOverConfirm', { name: m.name }), danger: true }))) {
    await act('PUT', `/tribe/members/${m.playerId}/role`, { role: m.role })
    return
  }
  await act('PUT', `/tribe/members/${m.playerId}/role`, { role })
}

async function kick(m: TribeMember) {
  if (!(await confirm({ text: t('tribe.members.kickConfirm', { name: m.name }), danger: true }))) return
  await act('DELETE', `/tribe/members/${m.playerId}`)
}

// Forum access per role (the hidden, important and general forums are for these roles and up).
const FORUMS: { key: string; min: TribeRole }[] = [
  { key: 'forumHidden', min: 'TRUSTED' },
  { key: 'forumImportant', min: 'MEMBER' },
  { key: 'forumGeneral', min: 'RECRUIT' },
]
const rank = (r: TribeRole) => TRIBE_ROLES.indexOf(r)
</script>

<template>
  <div v-if="home?.tribe" class="members">
    <div class="scroll">
      <table class="table">
        <thead>
          <tr>
            <th>#</th><th>{{ t('tribe.members.name') }}</th><th>{{ t('tribe.members.role') }}</th>
            <th>{{ t('tribe.members.points') }}</th><th>{{ t('tribe.members.villages') }}</th><th>{{ t('tribe.members.joined') }}</th><th />
          </tr>
        </thead>
        <tbody>
          <tr v-for="(m, i) in home.members" :key="m.playerId" :class="{ me: m.playerId === village?.playerId }">
            <td>{{ i + 1 }}</td>
            <td><PlayerLink :name="m.name" :id="m.playerId" /></td>
            <td>
              <select v-if="options(m).length" :value="m.role" :disabled="busy" :aria-label="t('tribe.members.role')" @change="setRole(m, ($event.target as HTMLSelectElement).value)">
                <option v-if="!options(m).includes(m.role)" :value="m.role">{{ t(`tribe.role.${m.role}`) }}</option>
                <option v-for="r in options(m)" :key="r" :value="r">{{ t(`tribe.role.${r}`) }}</option>
              </select>
              <span v-else class="role" :class="m.role.toLowerCase()">{{ t(`tribe.role.${m.role}`) }}</span>
            </td>
            <td>{{ m.points.toLocaleString() }}</td>
            <td>{{ m.villages }}</td>
            <td>{{ when(m.joinedAt) }}</td>
            <td><button v-if="options(m).length" type="button" class="secondary" :disabled="busy" @click="kick(m)">{{ t('tribe.members.kick') }}</button></td>
          </tr>
        </tbody>
      </table>
    </div>

    <h2 class="bar-head head">{{ t('tribe.rights.title') }}</h2>
    <div class="scroll">
      <table class="table rights">
        <thead>
          <tr>
            <th>{{ t('tribe.members.role') }}</th>
            <th v-for="p in TRIBE_PERMISSIONS" :key="p">{{ t(`tribe.rights.${p}`) }}</th>
            <th v-for="f in FORUMS" :key="f.key">{{ t(`tribe.rights.${f.key}`) }}</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="r in TRIBE_ROLES" :key="r" :class="{ me: r === myRole }">
            <th>{{ t(`tribe.role.${r}`) }}</th>
            <td v-for="p in TRIBE_PERMISSIONS" :key="p" class="mark" :class="{ yes: roleCan(r, p) }">{{ roleCan(r, p) ? '✔' : '–' }}</td>
            <td v-for="f in FORUMS" :key="f.key" class="mark" :class="{ yes: rank(r) <= rank(f.min) }">{{ rank(r) <= rank(f.min) ? '✔' : '–' }}</td>
          </tr>
        </tbody>
      </table>
    </div>
    <p class="muted hint">{{ t('tribe.rights.hint') }}</p>
  </div>
</template>

<style scoped>
.members { display: grid; gap: .6rem; }
.scroll { overflow-x: auto; }
.table { width: 100%; border-collapse: separate; border-spacing: 0; background: var(--panel); }
.table th, .table td { text-align: left; padding: .55rem .7rem; border-bottom: 1px solid var(--line); white-space: nowrap; }
.table tbody th { background: none; }
.table tr.me { background: #f3e2b5; }
.head { margin: .6rem 0 0; padding: .55rem .8rem; font-size: 1.02rem; font-style: normal; }
.mark { text-align: center !important; color: var(--muted); }
.mark.yes { color: var(--good); font-weight: 700; }
.rights thead th:not(:first-child) { text-align: center; white-space: normal; font-size: .85rem; }
.role { font-weight: 600; }
.role.founder, .role.leader { color: var(--accent); }
.hint { font-size: .85rem; margin: 0; }
select { padding: .2rem .3rem; }
td button { padding: .15rem .5rem; }
</style>
