import { useEffect, useRef, useState } from 'react'
import { api, assetUrl, cafeKey } from '../api.js'
import { photoFor } from '../drinkArt.js'
import { formatPlace, formatRating } from '../format.js'
import { KINDS, kindLabel } from '../kinds.js'
import CafeMap from './CafeMap.jsx'
import CafeVisits from './CafeVisits.jsx'
import GalleryGrid from './GalleryGrid.jsx'
import { BookmarkIcon, HeartIcon } from './Icons.jsx'
import Rating from './Rating.jsx'
import VisitDetail from './VisitDetail.jsx'

const TABS = [
  { value: 'top', label: 'Top cafes' },
  { value: 'photos', label: 'Photos' },
  { value: 'map', label: 'Map' },
]

const SORTS = [
  { value: 'RECENT', label: 'Newest' },
  { value: 'TOP', label: 'Top rated' },
]

const FEED_ERROR = "Can't load the feed right now."
// matches FeedService.PAGE_SIZE; a full page means there may be more
const PAGE_SIZE = 30

// Public: what everyone has shared. Works signed in or not.
export default function Explore({ signedIn, onSignUp }) {
  const [tab, setTab] = useState('top')
  const [topSort, setTopSort] = useState('TOP')
  const [photoSort, setPhotoSort] = useState('RECENT')
  // each tab keeps its own sort; the map has none
  const [sort, setSort] = tab === 'top' ? [topSort, setTopSort] : [photoSort, setPhotoSort]
  const [kind, setKind] = useState('') // '' = all types
  const [city, setCity] = useState('') // '' = all cities
  const [cities, setCities] = useState([])
  const filters = `${kind}|${city}`
  // for the empty messages: "No matcha spots in Dubai yet"
  const spots = kind ? `${kindLabel(kind).toLowerCase()} spots` : 'cafes'
  const inCity = city ? ` in ${city}` : ''
  // what the photo list currently shows, so a late "Load more" for an old filter is ignored
  const photoQuery = `${photoSort}|${filters}`
  const photoQueryRef = useRef(photoQuery)
  photoQueryRef.current = photoQuery
  const [topCafes, setTopCafes] = useState(null)
  const [photos, setPhotos] = useState(null)
  const [photoPage, setPhotoPage] = useState(0)
  const [morePhotos, setMorePhotos] = useState(false)
  const [loadingMore, setLoadingMore] = useState(false)
  const [mapCafes, setMapCafes] = useState(null)
  const [viewing, setViewing] = useState(null)
  // { cafe, visits } while a top cafe's posts are open; hidden (not closed) while one of them is viewed
  const [cafeView, setCafeView] = useState(null)
  const [error, setError] = useState('')

  // the city filter only matters once there's more than one city to pick from
  useEffect(() => {
    api.feed.cities().then(setCities).catch(() => setCities([]))
  }, [])

  // each effect drops answers that arrive after the filters have changed again
  useEffect(() => {
    let current = true
    setTopCafes(null)
    api.feed.topCafes(topSort, kind, city).then((cafes) => current && setTopCafes(cafes)).catch(() => current && setError(FEED_ERROR))
    return () => { current = false }
  }, [topSort, kind, city])

  // a new sort or filter starts over from the first page
  useEffect(() => {
    let current = true
    setPhotos(null)
    api.feed.photos(photoSort, kind, city).then((page) => {
      if (!current) return
      setPhotos(page)
      setPhotoPage(0)
      setMorePhotos(page.length === PAGE_SIZE)
    }).catch(() => current && setError(FEED_ERROR))
    return () => { current = false }
  }, [photoSort, kind, city])

  async function loadMorePhotos() {
    const asked = photoQuery
    setLoadingMore(true)
    try {
      const page = await api.feed.photos(photoSort, kind, city, photoPage + 1)
      if (asked !== photoQueryRef.current) return
      // skip anything already shown, in case new posts shifted the pages
      setPhotos((shown) => [...shown, ...page.filter((p) => !shown.some((s) => s.id === p.id))])
      setPhotoPage((n) => n + 1)
      setMorePhotos(page.length === PAGE_SIZE)
    } catch {
      setError(FEED_ERROR)
    } finally {
      setLoadingMore(false)
    }
  }

  // only fetched once the map is opened, and again when a filter changes
  // a ref, not state: changing it mustn't re-run the effect (that would cancel the request it just made)
  const mapFilters = useRef(null) // the filters mapCafes was loaded for
  useEffect(() => {
    if (tab !== 'map' || mapFilters.current === filters) return
    let current = true
    let loaded = false
    mapFilters.current = filters
    setMapCafes(null)
    api.feed.map(kind, city).then((cafes) => {
      if (!current) return
      loaded = true
      setMapCafes(cafes)
    }).catch(() => {
      if (!current) return
      mapFilters.current = null // try again next time the map is opened
      setError(FEED_ERROR)
    })
    return () => {
      current = false
      // left before it loaded: forget it so it's fetched again
      if (!loaded && mapFilters.current === filters) mapFilters.current = null
    }
  }, [tab, kind, city, filters])

  // what you've liked and saved, for filled hearts and "✓ Want to go"
  const [liked, setLiked] = useState(() => new Set())
  const [saved, setSaved] = useState([])
  // your own posts can be viewed but not liked or saved
  const [own, setOwn] = useState(() => new Set())
  useEffect(() => {
    if (!signedIn) return
    api.likes.mine().then((ids) => setLiked(new Set(ids))).catch(() => {})
    api.saved.list().then(setSaved).catch(() => {})
    api.visits.ids().then((ids) => setOwn(new Set(ids))).catch(() => {})
  }, [signedIn])
  const savedEntry = (cafe) => saved.find((s) => cafeKey(s) === cafeKey(cafe))

  // shown straight away, put back if the request fails
  async function toggleLike(visit) {
    if (!signedIn) return onSignUp()
    const wasLiked = liked.has(visit.id)
    const change = (on) => {
      setLiked((ids) => {
        const next = new Set(ids)
        if (on) next.add(visit.id)
        else next.delete(visit.id)
        return next
      })
      const bump = (v) => (v.id === visit.id ? { ...v, likes: (v.likes ?? 0) + (on ? 1 : -1) } : v)
      setPhotos((list) => list?.map(bump))
      setViewing((v) => v && bump(v))
      setCafeView((v) => v?.visits ? { ...v, visits: v.visits.map(bump) } : v)
      setTopCafes((list) => list?.map((c) => (postsOf(c).includes(visit.id) ? { ...c, likes: (c.likes ?? 0) + (on ? 1 : -1) } : c)))
    }
    change(!wasLiked)
    try {
      await (wasLiked ? api.likes.unlike(visit.id) : api.likes.like(visit.id))
    } catch (err) {
      change(wasLiked)
      if (err.status !== 401) setError("Couldn't save that like. Try again.")
    }
  }

  // a top cafe counts as liked if you liked any of its posts. Liking it likes the best-rated post that
  // isn't yours; unliking takes back every like you gave its posts. Only your posts = view only.
  const postsOf = (c) => c.visitIds ?? [c.visitId]
  const othersPost = (c) => postsOf(c).find((id) => !own.has(id))
  const likedCafe = (c) => postsOf(c).some((id) => liked.has(id))
  function toggleCafeLike(c) {
    if (!signedIn) return onSignUp()
    const mine = postsOf(c).filter((id) => liked.has(id))
    if (mine.length === 0) return toggleLike({ id: othersPost(c) })
    return Promise.all(mine.map((id) => toggleLike({ id })))
  }

  // a top cafe or map pin with one post opens it; with more it opens tiles of all of them
  async function openCafe(c) {
    const ids = postsOf(c)
    try {
      if (ids.length <= 1) return setViewing(await api.feed.post(ids[0]))
      setCafeView({ cafe: c, visits: null })
      const visits = await api.feed.posts(ids)
      setCafeView((v) => v?.cafe === c ? { cafe: c, visits } : v)
    } catch {
      setCafeView(null)
      setError("Couldn't open that cafe. Try again.")
    }
  }

  async function toggleSave(visitId, cafe) {
    if (!signedIn) return onSignUp()
    const entry = savedEntry(cafe)
    const bumpSaves = (by) =>
      setTopCafes((list) => list?.map((c) => (cafeKey(c) === cafeKey(cafe) ? { ...c, saves: Math.max(0, (c.saves ?? 0) + by) } : c)))
    try {
      if (entry) {
        await api.saved.remove(entry.id)
        setSaved((list) => list.filter((s) => s.id !== entry.id))
        bumpSaves(-1)
      } else {
        const added = await api.saved.add(visitId)
        setSaved((list) => [added, ...list.filter((s) => s.id !== added.id)])
        bumpSaves(1)
      }
    } catch (err) {
      if (err.status !== 401) setError("Couldn't update your Want to go list. Try again.")
    }
  }

  return (
    <>
      <header className="page-head">
        <h2>Explore</h2>
        <p className="muted">What people are drinking, and where.</p>
      </header>

      {!signedIn && (
        <div className="cta">
          <p><strong>Keep your own cafe logbook.</strong></p>
          <button className="btn btn-primary" onClick={onSignUp}>Sign up free</button>
        </div>
      )}

      <section className="controls">
        <div className="control-group">
          <div className="segmented" role="group" aria-label="Feed">
            {TABS.map((t) => (
              <button key={t.value} className={tab === t.value ? 'active' : ''} onClick={() => setTab(t.value)}>
                {t.label}
              </button>
            ))}
          </div>
          {tab !== 'map' && (
            <div className="segmented" role="group" aria-label="Sort">
              {SORTS.map((s) => (
                <button key={s.value} className={sort === s.value ? 'active' : ''} onClick={() => setSort(s.value)}>
                  {s.label}
                </button>
              ))}
            </div>
          )}
        </div>
        <div className="control-group">
          <select value={kind} onChange={(e) => setKind(e.target.value)} aria-label="Type of place">
            <option value="">All types</option>
            {KINDS.map((k) => <option key={k.value} value={k.value}>{k.label}</option>)}
          </select>
          {cities.length > 1 && (
            <select value={city} onChange={(e) => setCity(e.target.value)} aria-label="City">
              <option value="">All cities</option>
              {cities.map((c) => <option key={c} value={c}>{c}</option>)}
            </select>
          )}
        </div>
      </section>

      {error && <p className="banner">{error}</p>}

      {tab === 'top' && topCafes && (
        topCafes.length === 0 ? (
          <p className="empty">
            No rated {spots}{inCity} yet. Be the first to share one.
          </p>
        ) : (
          <ol className="leaderboard">
            {topCafes.map((c, i) => (
              <li
                key={`${c.name}|${c.neighbourhood}`}
                className={`leader${c.visitId != null ? ' openable' : ''}`}
                onClick={() => c.visitId != null && openCafe(c)}
              >
                <span className="leader-rank" aria-label={`Rank ${i + 1}`}>{i + 1}</span>
                <img className="leader-photo" src={assetUrl(c.coverPhoto) || photoFor({ order: '' })} alt="" loading="lazy" />
                <div className="leader-text">
                  <h3>
                    {c.visitId != null
                      ? <button className="leader-open" onClick={(e) => { e.stopPropagation(); openCafe(c) }}>{c.name}</button>
                      : c.name}
                  </h3>
                  <p className="muted">{formatPlace(c)}</p>
                  <div className="leader-score">
                    <Rating value={Math.round(c.averageRating)} />
                    <span className="muted">
                      {formatRating(c.averageRating)} · {c.visits} {c.visits === 1 ? 'visit' : 'visits'}
                    </span>
                  </div>
                </div>
                {c.visitId != null && othersPost(c) == null && (c.likes > 0 || c.saves > 0) && (
                  <div className="leader-actions">
                    {c.likes > 0 && (
                      <span className="icon-toggle static" title={`${c.likes} ${c.likes === 1 ? 'person' : 'people'} liked this`}>
                        <HeartIcon /><span className="icon-count">{c.likes}</span>
                      </span>
                    )}
                    {c.saves > 0 && (
                      <span className="icon-toggle static" title={`${c.saves} ${c.saves === 1 ? 'person' : 'people'} saved this`}>
                        <BookmarkIcon /><span className="icon-count">{c.saves}</span>
                      </span>
                    )}
                  </div>
                )}
                {c.visitId != null && othersPost(c) != null && (
                  <div className="leader-actions" onClick={(e) => e.stopPropagation()}>
                    <button
                      className={`icon-toggle${likedCafe(c) ? ' on' : ''}`}
                      aria-pressed={likedCafe(c)}
                      aria-label={`Like ${c.name}`}
                      title={likedCafe(c) ? 'Liked' : 'Like'}
                      onClick={() => toggleCafeLike(c)}
                    >
                      <HeartIcon filled={likedCafe(c)} />
                      {c.likes > 0 && <span className="icon-count">{c.likes}</span>}
                    </button>
                    <button
                      className={`icon-toggle${savedEntry(c) ? ' on' : ''}`}
                      aria-pressed={Boolean(savedEntry(c))}
                      aria-label={`Save ${c.name} to Want to go`}
                      title={savedEntry(c) ? 'On your Want to go list' : 'Save to Want to go'}
                      onClick={() => toggleSave(othersPost(c), c)}
                    >
                      <BookmarkIcon filled={Boolean(savedEntry(c))} />
                      {c.saves > 0 && <span className="icon-count">{c.saves}</span>}
                    </button>
                  </div>
                )}
              </li>
            ))}
          </ol>
        )
      )}

      {tab === 'photos' && photos && (
        photos.length === 0
          ? <p className="empty">{kind || city ? `No ${spots} shared${inCity} yet.` : 'Nothing shared yet.'}</p>
          : (
            <>
              <GalleryGrid visits={photos} onOpen={setViewing} showAuthor showLikes />
              {morePhotos && (
                <div className="load-more">
                  <button className="btn btn-outline" onClick={loadMorePhotos} disabled={loadingMore}>
                    {loadingMore ? 'Loading…' : 'Load more'}
                  </button>
                </div>
              )}
            </>
          )
      )}

      {tab === 'map' && (
        <>
          {mapCafes?.length === 0 && (
            <p className="empty">
              No {spots} on the map{inCity} yet. Add an address when you log a visit to pin it here.
            </p>
          )}
          <CafeMap cafes={mapCafes ?? []} onOpenCafe={openCafe} />
        </>
      )}

      {cafeView && !viewing && (
        <CafeVisits
          cafe={cafeView.cafe}
          visits={cafeView.visits}
          onOpen={setViewing}
          onClose={() => setCafeView(null)}
        />
      )}

      {viewing && (
        <VisitDetail
          visit={viewing}
          social={own.has(viewing.id) ? { own: true } : {
            liked: liked.has(viewing.id),
            saved: Boolean(savedEntry(viewing)),
            onLike: () => toggleLike(viewing),
            onSave: () => toggleSave(viewing.id, viewing),
          }}
          onClose={() => setViewing(null)}
        />
      )}
    </>
  )
}
