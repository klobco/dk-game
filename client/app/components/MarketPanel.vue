<script setup lang="ts">
import { RESOURCE_KEYS, type ResourceKey, type Resources } from '~/utils/resources'
import { formatDuration } from '~/utils/format'
import { secondsUntil } from '~/utils/time'
import { distance } from '~/utils/map'
import type { VillageRef } from '~/utils/army'

interface OwnOffer { id: number; sell: ResourceKey; sellAmount: number; buy: ResourceKey; buyAmount: number; lots: number; merchants: number; createdAt: string }
interface Offer {
  id: number; seller: VillageRef; sell: ResourceKey; sellAmount: number; buy: ResourceKey; buyAmount: number
  lots: number; distance: number; travelSeconds: number; merchantsNeeded: number; maxLots: number; blockedBy: string | null
}
interface Trip { id: number; kind: 'trade' | 'trade_return'; from: VillageRef; to: VillageRef; merchants: number; goods: Resources; departsAt: string; arrivesAt: string }
interface MarketView {
  marketLevel: number; merchants: number; merchantsFree: number; carryPerMerchant: number; maxRatio: number
  secondsPerTile: number; ownOffers: OwnOffer[]; offers: Offer[]; trips: Trip[]
}

// Market screen: send resources with merchants, post offers and take other players' offers.
// The server checks everything; this screen only shows estimates.
const { t } = useI18n()
const route = useRoute()
const displayName = useVillageName()
const { village, current, now, offset, load: reloadVillage } = useVillageState()
const view = ref<MarketView | null>(null)
const error = ref<unknown>(null)
const working = ref(false)
const tab = ref<'send' | 'offers' | 'mine'>(route.query.x !== undefined ? 'send' : 'offers')

const base = computed(() => `/api/villages/${village.value?.id}/market`)

async function load() {
  try {
    view.value = await api<MarketView>(base.value)
    error.value = null
  } catch (e) {
    error.value = e
  }
}

async function call(path: string, opts: Record<string, unknown>) {
  working.value = true
  try {
    view.value = await api<MarketView>(path, opts)
    error.value = null
    await reloadVillage()
    return true
  } catch (e) {
    error.value = e
    return false
  } finally {
    working.value = false
  }
}

const carry = computed(() => view.value?.carryPerMerchant ?? 1000)
const merchantsFor = (amount: number) => Math.ceil(amount / carry.value)

// ---- Send resources ----
const targetX = ref<number | null>(route.query.x !== undefined ? Number(route.query.x) : null)
const targetY = ref<number | null>(route.query.y !== undefined ? Number(route.query.y) : null)
const goods = reactive<Record<ResourceKey, number | null>>({ timber: null, stone: null, ore: null })
const sendTotal = computed(() => RESOURCE_KEYS.reduce((s, r) => s + (goods[r] || 0), 0))
const sendMerchants = computed(() => merchantsFor(sendTotal.value))
const sendSeconds = computed(() => {
  if (!view.value || !village.value || targetX.value == null || targetY.value == null) return null
  const d = distance(village.value.x, village.value.y, targetX.value, targetY.value)
  return d > 0 ? Math.max(1, Math.round(d * view.value.secondsPerTile)) : null
})

// Fills one resource with as much as the free merchants can still carry.
function fillMax(r: ResourceKey) {
  if (!view.value || !current.value) return
  const others = sendTotal.value - (goods[r] || 0)
  const room = view.value.merchantsFree * carry.value - others
  goods[r] = Math.max(0, Math.min(Math.floor(current.value[r]), room))
}

async function sendGoods() {
  const ok = await call(`${base.value}/send`, {
    method: 'POST',
    body: { x: targetX.value, y: targetY.value, timber: goods.timber || 0, stone: goods.stone || 0, ore: goods.ore || 0 },
  })
  if (ok) RESOURCE_KEYS.forEach((r) => { goods[r] = null })
}

// ---- Create an offer ----
const sell = ref<ResourceKey>('timber')
const buy = ref<ResourceKey>('stone')
const sellAmount = ref<number | null>(1000)
const buyAmount = ref<number | null>(1000)
const lots = ref<number | null>(1)
const offerRatio = computed(() => (sellAmount.value && buyAmount.value ? buyAmount.value / sellAmount.value : 0))
const ratioOk = computed(() => {
  const max = view.value?.maxRatio ?? 3
  return offerRatio.value > 0 && offerRatio.value <= max && offerRatio.value >= 1 / max
})
const offerMerchants = computed(() => merchantsFor(sellAmount.value || 0) * (lots.value || 0))

function postOffer() {
  return call(`${base.value}/offers`, {
    method: 'POST',
    body: { sell: sell.value, sellAmount: sellAmount.value, buy: buy.value, buyAmount: buyAmount.value, lots: lots.value },
  })
}

function cancelOffer(id: number) {
  return call(`${base.value}/offers/${id}`, { method: 'DELETE' })
}

// ---- Other players' offers ----
const filterSell = ref<ResourceKey | ''>('')
const filterBuy = ref<ResourceKey | ''>('')
const takeLots = reactive<Record<number, number>>({})
const offers = computed(() => (view.value?.offers ?? [])
  .filter(o => (!filterSell.value || o.sell === filterSell.value) && (!filterBuy.value || o.buy === filterBuy.value)))

function accept(o: Offer) {
  return call(`${base.value}/offers/${o.id}/accept`, { method: 'POST', body: { lots: takeLots[o.id] || 1 } })
}

function ratio(a: number, b: number) {
  return (b / a).toFixed(2)
}

function villageName(v: VillageRef) {
  return `${displayName(v.name)} ${t('village.coords', { x: v.x, y: v.y })}`
}

// Merchants coming home free up; reload when a trip ends.
const nextTrip = computed(() => view.value?.trips.reduce<number | null>((min, trip) => {
  const left = secondsUntil(trip.arrivesAt, now.value, offset.value)
  return min == null ? left : Math.min(min, left)
}, null) ?? null)
watch(nextTrip, (left, before) => {
  if (left === 0 && before && before > 0) setTimeout(() => { load(); reloadVillage() }, 800)
})

onMounted(load)
</script>

<template>
  <section class="market">
    <FormErrors :error="error" />
    <p v-if="view" class="merchants">
      <GameIcon name="building.market" :size="28" />
      <strong>{{ t('market.merchants', { free: view.merchantsFree, total: view.merchants }) }}</strong>
      <small class="muted">{{ t('market.carryEach', { amount: view.carryPerMerchant }) }}</small>
    </p>

    <nav class="tabs" role="tablist">
      <button v-for="k in (['offers', 'mine', 'send'] as const)" :key="k" type="button" role="tab"
        :class="{ active: tab === k }" :aria-selected="tab === k" @click="tab = k">
        {{ t(`market.tab.${k}`) }}
      </button>
    </nav>

    <!-- Other players' offers -->
    <template v-if="tab === 'offers' && view">
      <div class="filters">
        <label>{{ t('market.theyOffer') }}
          <select v-model="filterSell"><option value="">{{ t('market.any') }}</option><option v-for="r in RESOURCE_KEYS" :key="r" :value="r">{{ t(`resources.${r}`) }}</option></select>
        </label>
        <label>{{ t('market.theyWant') }}
          <select v-model="filterBuy"><option value="">{{ t('market.any') }}</option><option v-for="r in RESOURCE_KEYS" :key="r" :value="r">{{ t(`resources.${r}`) }}</option></select>
        </label>
      </div>
      <p v-if="!offers.length" class="muted">{{ t('market.noOffers') }}</p>
      <table v-else class="table">
        <thead>
          <tr><th>{{ t('market.seller') }}</th><th>{{ t('market.theyOffer') }}</th><th>{{ t('market.theyWant') }}</th><th>{{ t('market.lots') }}</th><th>{{ t('market.travel') }}</th><th /></tr>
        </thead>
        <tbody>
          <tr v-for="o in offers" :key="o.id">
            <td>
              <div>{{ villageName(o.seller) }}</div>
              <small v-if="o.seller.playerName" class="muted">{{ o.seller.playerName }}</small>
            </td>
            <td class="amt"><GameIcon :name="`resource.${o.sell}`" :size="22" /> {{ o.sellAmount }}</td>
            <td class="amt">
              <GameIcon :name="`resource.${o.buy}`" :size="22" /> {{ o.buyAmount }}
              <small class="muted">({{ ratio(o.sellAmount, o.buyAmount) }})</small>
            </td>
            <td>{{ o.lots }}</td>
            <td>⏱ {{ formatDuration(o.travelSeconds) }}</td>
            <td class="act">
              <small v-if="o.blockedBy" class="muted">{{ t(`errors.${o.blockedBy}`) }}</small>
              <template v-else>
                <input v-model.number="takeLots[o.id]" type="number" min="1" :max="o.maxLots" placeholder="1" class="lots-input" :aria-label="t('market.lots')">
                <button type="button" class="small-btn" :disabled="working" @click="accept(o)">{{ t('market.accept') }}</button>
              </template>
            </td>
          </tr>
        </tbody>
      </table>
    </template>

    <!-- Own offers -->
    <template v-if="tab === 'mine' && view">
      <form class="offer-form" @submit.prevent="postOffer">
        <h3>{{ t('market.newOffer') }}</h3>
        <div class="row">
          <label>{{ t('market.iOffer') }}
            <span class="pair">
              <input v-model.number="sellAmount" type="number" min="1" required>
              <select v-model="sell"><option v-for="r in RESOURCE_KEYS" :key="r" :value="r">{{ t(`resources.${r}`) }}</option></select>
            </span>
          </label>
          <label>{{ t('market.iWant') }}
            <span class="pair">
              <input v-model.number="buyAmount" type="number" min="1" required>
              <select v-model="buy"><option v-for="r in RESOURCE_KEYS" :key="r" :value="r">{{ t(`resources.${r}`) }}</option></select>
            </span>
          </label>
          <label>{{ t('market.lots') }}
            <input v-model.number="lots" type="number" min="1" max="100" required class="lots-input">
          </label>
        </div>
        <p class="muted">
          {{ t('market.offerSummary', { merchants: offerMerchants, total: (sellAmount || 0) * (lots || 0) }) }}
          <span v-if="sell === buy" class="short"> · {{ t('errors.same_resource') }}</span>
          <span v-else-if="!ratioOk" class="short"> · {{ t('market.ratioHint', { max: view.maxRatio }) }}</span>
        </p>
        <button type="submit" :disabled="working || sell === buy || !ratioOk || offerMerchants > view.merchantsFree">{{ t('market.post') }}</button>
      </form>

      <h3>{{ t('market.myOffers') }}</h3>
      <p v-if="!view.ownOffers.length" class="muted">{{ t('market.noOwnOffers') }}</p>
      <table v-else class="table">
        <thead><tr><th>{{ t('market.iOffer') }}</th><th>{{ t('market.iWant') }}</th><th>{{ t('market.lots') }}</th><th>{{ t('market.merchantsShort') }}</th><th /></tr></thead>
        <tbody>
          <tr v-for="o in view.ownOffers" :key="o.id">
            <td class="amt"><GameIcon :name="`resource.${o.sell}`" :size="22" /> {{ o.sellAmount }}</td>
            <td class="amt"><GameIcon :name="`resource.${o.buy}`" :size="22" /> {{ o.buyAmount }}</td>
            <td>{{ o.lots }}</td>
            <td>{{ o.merchants }}</td>
            <td class="act"><button type="button" class="secondary small-btn" :disabled="working" @click="cancelOffer(o.id)">{{ t('market.cancel') }}</button></td>
          </tr>
        </tbody>
      </table>
    </template>

    <!-- Send resources -->
    <form v-if="tab === 'send' && view" class="send-form" @submit.prevent="sendGoods">
      <div class="row">
        <label>X <input v-model.number="targetX" type="number" required class="coord"></label>
        <label>Y <input v-model.number="targetY" type="number" required class="coord"></label>
      </div>
      <div class="row">
        <label v-for="r in RESOURCE_KEYS" :key="r" class="res">
          <span><GameIcon :name="`resource.${r}`" :size="22" /> {{ t(`resources.${r}`) }}</span>
          <span class="pair">
            <input v-model.number="goods[r]" type="number" min="0" placeholder="0">
            <button type="button" class="link" @click="fillMax(r)">{{ t('market.max') }}</button>
          </span>
        </label>
      </div>
      <p class="muted">
        {{ t('market.sendSummary', { merchants: sendMerchants, free: view.merchantsFree }) }}
        <template v-if="sendSeconds"> · ⏱ {{ formatDuration(sendSeconds) }}</template>
      </p>
      <button type="submit" :disabled="working || sendTotal <= 0 || sendMerchants > view.merchantsFree || targetX == null || targetY == null">{{ t('market.send') }}</button>
    </form>

    <template v-if="view?.trips.length">
      <h3>{{ t('market.trips') }}</h3>
      <ul class="trips">
        <li v-for="trip in view.trips" :key="trip.id">
          <span class="badge">{{ t(trip.kind === 'trade' ? 'market.tripOut' : 'market.tripBack') }}</span>
          <span>{{ villageName(trip.kind === 'trade' ? trip.to : trip.from) }}</span>
          <strong>{{ formatDuration(secondsUntil(trip.arrivesAt, now, offset)) }}</strong>
          <small class="muted">{{ t('market.merchantsCount', { count: trip.merchants }) }}</small>
          <template v-if="trip.kind === 'trade'">
            <span v-for="r in RESOURCE_KEYS" v-show="trip.goods[r] > 0" :key="r" class="amt"><GameIcon :name="`resource.${r}`" :size="20" /> {{ trip.goods[r] }}</span>
          </template>
        </li>
      </ul>
    </template>
  </section>
</template>

<style scoped>
.market h3 { margin: 1rem 0 .4rem; }
.merchants { display: flex; align-items: center; gap: .5rem; flex-wrap: wrap; }
.tabs { display: flex; gap: .3rem; border-bottom: 1px solid var(--line); margin: .5rem 0; }
.tabs button { background: none; color: var(--ink); border: 1px solid transparent; border-bottom: none; border-radius: 6px 6px 0 0; padding: .4rem .8rem; }
.tabs button.active { background: var(--panel); border-color: var(--line); font-weight: 600; }
.filters, .row { display: flex; flex-wrap: wrap; gap: .6rem 1rem; align-items: flex-end; margin: .4rem 0; }
.filters label, .row label { display: grid; gap: .2rem; font-size: .9rem; }
.pair { display: flex; gap: .3rem; align-items: center; }
.pair input { width: 7rem; }
.coord { width: 5rem; }
.lots-input { width: 4.5rem; }
.table { width: 100%; border-collapse: collapse; margin-top: .4rem; }
.table th, .table td { text-align: left; padding: .4rem; border-bottom: 1px solid var(--line); vertical-align: middle; }
.amt { white-space: nowrap; }
.act { text-align: right; white-space: nowrap; }
.act input { margin-right: .3rem; }
.small-btn { padding: .3rem .6rem; font-size: .85rem; }
.short { color: var(--danger); }
.trips { list-style: none; padding: 0; margin: 0; display: grid; gap: .4rem; }
.trips li { display: flex; flex-wrap: wrap; gap: .5rem; align-items: center; border-left: 4px solid #b08a3a; padding-left: .6rem; }
.badge { font-size: .8rem; padding: .05rem .4rem; border-radius: 4px; background: var(--line); }
</style>
