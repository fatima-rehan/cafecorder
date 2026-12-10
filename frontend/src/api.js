const ORIGIN = import.meta.env.VITE_API_URL ?? 'http://localhost:8080'
const BASE = ORIGIN + '/api'
const TOKEN_KEY = 'cafecorder-token'

// The login token lives in memory, with a copy in localStorage so a refresh keeps you signed in.
// localStorage can throw (private mode, blocked storage), so every access is wrapped.
let token = null
try {
  token = localStorage.getItem(TOKEN_KEY)
} catch {
  // no storage: you'll just need to log in again after a refresh
}

export function setToken(next) {
  token = next
  try {
    if (next) localStorage.setItem(TOKEN_KEY, next)
    else localStorage.removeItem(TOKEN_KEY)
  } catch {
    // same as above
  }
}

export const hasToken = () => Boolean(token)

// uploaded photos come back as "/api/photos/..." links on the backend; outside links and data: URLs pass through
export const assetUrl = (url) => (url?.startsWith('/api/') ? ORIGIN + url : url)

// App registers this: a 401 on a request that carried a token means it expired or the account is gone
let onUnauthorized = () => {}
export function setUnauthorizedHandler(fn) {
  onUnauthorized = fn
}

// open: true for public endpoints, which never need the token (and shouldn't log you out over a stale one)
async function request(path, { method = 'GET', body, open = false } = {}) {
  const sentToken = open ? null : token
  const headers = {}
  if (body !== undefined) headers['Content-Type'] = 'application/json'
  if (sentToken) headers.Authorization = `Bearer ${sentToken}`

  let res
  try {
    res = await fetch(BASE + path, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) })
  } catch {
    const error = new Error("Can't reach CafeCorder right now. Try again in a moment.")
    error.status = 0
    error.fields = {}
    throw error
  }

  if (res.status === 204) return null
  const data = await res.json().catch(() => null)
  if (!res.ok) {
    // the backend sends ProblemDetail JSON: { detail, errors: { field: message } }
    const error = new Error(data?.detail ?? `Request failed (${res.status})`)
    error.status = res.status
    error.fields = data?.errors ?? {}
    if (res.status === 401 && sentToken) onUnauthorized()
    throw error
  }
  return data
}

export const api = {
  auth: {
    register: (data) => request('/auth/register', { method: 'POST', body: data }),
    login: (data) => request('/auth/login', { method: 'POST', body: data }),
    me: () => request('/auth/me'),
  },
  visits: {
    list: (neighbourhood, kind, sort) => request(`/visits?${query({ sort, neighbourhood, kind })}`),
    stats: () => request('/visits/stats'),
    // every visit id you own, so Explore can make your posts view only
    ids: () => request('/visits/ids'),
    reactions: (id) => request(`/visits/${id}/reactions`),
    neighbourhoods: () => request('/visits/neighbourhoods'),
    create: (visit) => request('/visits', { method: 'POST', body: visit }),
    update: (id, visit) => request(`/visits/${id}`, { method: 'PUT', body: visit }),
    remove: (id) => request(`/visits/${id}`, { method: 'DELETE' }),
  },
  feed: {
    photos: (sort, kind, city, page = 0) => request(`/feed/photos?${query({ sort, kind, city, page })}`, { open: true }),
    post: (id) => request(`/feed/visits/${id}`, { open: true }),
    posts: (ids) => request(`/feed/visits?ids=${ids.join(',')}`, { open: true }),
    topCafes: (sort, kind, city) => request(`/feed/top-cafes?${query({ sort, kind, city })}`, { open: true }),
    map: (kind, city) => request(`/feed/map?${query({ kind, city })}`, { open: true }),
    cities: () => request('/feed/cities', { open: true }),
  },
  // counts come with the feed; these are just what you've liked
  likes: {
    mine: () => request('/likes'),
    like: (visitId) => request(`/likes/${visitId}`, { method: 'PUT' }),
    unlike: (visitId) => request(`/likes/${visitId}`, { method: 'DELETE' }),
  },
  // the "want to go" list
  saved: {
    list: () => request('/saved'),
    add: (visitId) => request('/saved', { method: 'POST', body: { visitId } }),
    remove: (id) => request(`/saved/${id}`, { method: 'DELETE' }),
  },
}

// same cafe = same name + neighbourhood, ignoring case (as on the backend)
export const cafeKey = ({ name, neighbourhood }) => `${name.toLowerCase()}|${neighbourhood.toLowerCase()}`

// query string without the empty filters, so "All" sends no kind at all
function query(params) {
  const q = new URLSearchParams()
  for (const [key, value] of Object.entries(params)) {
    if (value !== '' && value != null) q.set(key, value)
  }
  return q
}
