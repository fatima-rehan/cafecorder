import { useEffect } from 'react'
import { formatPlace, formatRating } from '../format.js'
import GalleryGrid from './GalleryGrid.jsx'

// A top cafe or map pin with more than one shared visit: every post as a tile, each one opens that post
export default function CafeVisits({ cafe, visits, onOpen, onClose }) {
  useEffect(() => {
    const onKey = (e) => e.key === 'Escape' && onClose()
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [onClose])

  return (
    <div className="overlay" onMouseDown={(e) => e.target === e.currentTarget && onClose()}>
      <article className="dialog cafe-visits" role="dialog" aria-label={cafe.name}>
        <header className="dialog-head">
          <div>
            <h2>{cafe.name}</h2>
            <p className="muted">
              {[
                cafe.neighbourhood ? formatPlace(cafe) : [cafe.address, cafe.city].filter(Boolean).join(', '),
                `${cafe.visits} visits`,
                cafe.averageRating != null && `${formatRating(cafe.averageRating)} average`,
              ].filter(Boolean).join(' · ')}
            </p>
          </div>
          <button className="detail-close cafe-visits-close" onClick={onClose} aria-label="Close">✕</button>
        </header>
        {visits ? <GalleryGrid visits={visits} onOpen={onOpen} showAuthor showLikes byOrder /> : <p className="muted">Loading…</p>}
      </article>
    </div>
  )
}
