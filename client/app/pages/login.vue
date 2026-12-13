<script setup lang="ts">
const { t } = useI18n()
const { login } = useAuth()
const email = ref('')
const password = ref('')
const error = ref<unknown>(null)
const busy = ref(false)

async function submit() {
  busy.value = true
  error.value = null
  try {
    await login(email.value, password.value)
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
    <SceneBanner />
    <h1>{{ t('auth.login') }}</h1>
    <p class="muted">{{ t('app.tagline') }}</p>
    <form @submit.prevent="submit">
      <label>{{ t('auth.email') }} <input v-model="email" type="email" autocomplete="email" required /></label>
      <label>{{ t('auth.password') }} <input v-model="password" type="password" autocomplete="current-password" required /></label>
      <FormErrors :error="error" />
      <button type="submit" :disabled="busy">{{ t('auth.login') }}</button>
    </form>
    <p class="muted">{{ t('auth.noAccount') }} <NuxtLink to="/register">{{ t('auth.register') }}</NuxtLink></p>
  </section>
</template>
