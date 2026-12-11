<script setup lang="ts">
// Renders a message with its tags as components (never as HTML). Villages and players come resolved from the
// server through `tags`; ones it does not know show as plain text.
import { h, type VNode } from 'vue'
import { NuxtLink } from '#components'
import VillageLink from '~/components/VillageLink.vue'
import PlayerLink from '~/components/PlayerLink.vue'
import TribeLink from '~/components/TribeLink.vue'
import { NO_TAGS, parseTags, type ResolvedTags, type TagNode } from '~/utils/bbcode'

const props = withDefaults(defineProps<{ body: string; tags?: ResolvedTags }>(), { tags: () => NO_TAGS })
const { t } = useI18n()
const route = useRoute()
const tree = computed(() => parseTags(props.body))

function render(nodes: TagNode[]): (VNode | string)[] {
  return nodes.map((n, i): VNode | string => {
    switch (n.type) {
      // A quote is a block of its own, so the line break typed after it is not needed.
      case 'text': return nodes[i - 1]?.type === 'quote' ? n.text.replace(/^\r?\n/, '') : n.text
      case 'b': return h('strong', render(n.children))
      case 'i': return h('em', render(n.children))
      case 'u': return h('u', render(n.children))
      case 's': return h('s', render(n.children))
      case 'quote':
        return h('blockquote', { class: 'msg-quote' }, [
          n.author ? h('div', { class: 'msg-quote-author' }, t('messages.wrote', { name: n.author })) : null,
          h('div', render(n.children)),
        ])
      case 'coord': {
        const v = props.tags.villages[`${n.x}|${n.y}`]
        if (v) return h(VillageLink, { name: v.name, x: v.x, y: v.y })
        if (!route.params.id) return t('village.coords', { x: n.x, y: n.y })
        return h(NuxtLink, { to: { path: `/village/${route.params.id}/map`, query: { x: n.x, y: n.y } }, class: 'game-link' },
          () => t('village.coords', { x: n.x, y: n.y }))
      }
      case 'player': {
        const p = props.tags.players[n.name.toLowerCase()]
        return p ? h(PlayerLink, { name: p.name, id: p.id }) : h('span', { class: 'game-name unknown' }, n.name)
      }
      case 'tribe': {
        const tr = props.tags.tribes?.[n.name.toLowerCase()]
        return tr ? h(TribeLink, { tag: tr.tag, id: tr.id, title: tr.name }) : h('span', { class: 'game-name unknown' }, n.name)
      }
      case 'report':
        return h(NuxtLink, { to: `/report/${n.token}`, class: 'game-link' }, () => `📜 ${t('messages.reportLink')}`)
    }
  })
}

const Body = () => h('div', { class: 'msg-body' }, render(tree.value))
</script>

<template>
  <Body />
</template>

<style scoped>
.msg-body { white-space: pre-wrap; overflow-wrap: anywhere; line-height: 1.45; }
.msg-body :deep(.msg-quote) { margin: .3rem 0; padding: .3rem .6rem; border-left: 3px solid var(--line); background: rgba(0, 0, 0, .04); }
.msg-body :deep(.msg-quote-author) { font-size: .85rem; font-weight: 600; color: var(--muted, #6b5a45); }
.msg-body :deep(.unknown) { text-decoration: underline dotted; }
</style>
