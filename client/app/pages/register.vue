<script setup lang="ts">
const { t } = useI18n()
const { register } = useAuth()
const email = ref('')
const password = ref('')
const error = ref<unknown>(null)
const busy = ref(false)

async function submit() {
  busy.value = true
  error.value = null
  try {
    await register(email.value, password.value)
    await navigateTo('/worlds')
  } catch (e) {
    error.value = e
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <section class="card narrow">
    <SceneBanner :buildings="['granary', 'keep', 'market']" />
    <h1>{{ t('auth.register') }}</h1>
    <p class="muted">{{ t('app.tagline') }}</p>
    <form @submit.prevent="submit">
      <label>{{ t('auth.email') }} <input v-model="email" type="email" autocomplete="email" required /></label>
      <label>
        {{ t('auth.password') }}
        <input v-model="password" type="password" autocomplete="new-password" minlength="8" required />
        <small class="muted">{{ t('auth.passwordHint') }}</small>
      </label>
      <FormErrors :error="error" />
      <button type="submit" :disabled="busy">{{ t('auth.register') }}</button>
    </form>
    <p class="muted">{{ t('auth.haveAccount') }} <NuxtLink to="/login">{{ t('auth.login') }}</NuxtLink></p>
  </section>
</template>
