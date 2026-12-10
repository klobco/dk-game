const PUBLIC_ROUTES = ['/login', '/register']

export default defineNuxtRouteMiddleware(async (to) => {
  // Shared reports can be read by anyone with the link, logged in or not.
  if (to.path.startsWith('/report/')) return
  const { load } = useAuth()
  const me = await load()
  const isPublic = PUBLIC_ROUTES.includes(to.path)
  if (!me && !isPublic) return navigateTo('/login')
  if (me && isPublic) return navigateTo('/worlds')
  // The server checks the role on every admin request; this only keeps players away from empty screens.
  if (to.path.startsWith('/admin') && !me?.admin) return navigateTo('/worlds')
})
