const PUBLIC_ROUTES = ['/login', '/register']

export default defineNuxtRouteMiddleware(async (to) => {
  const { load } = useAuth()
  const me = await load()
  const isPublic = PUBLIC_ROUTES.includes(to.path)
  if (!me && !isPublic) return navigateTo('/login')
  if (me && isPublic) return navigateTo('/worlds')
})
