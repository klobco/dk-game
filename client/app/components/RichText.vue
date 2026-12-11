<script setup lang="ts">
// A text with message tags whose villages, players and tribes are looked up by itself.
const props = defineProps<{ body: string; worldId: number }>()
const { tags, resolve } = useTagResolver(() => props.worldId)
watch(() => props.body, b => resolve([b]), { immediate: true })
</script>

<template>
  <MessageBody :body="body" :tags="tags" />
</template>
