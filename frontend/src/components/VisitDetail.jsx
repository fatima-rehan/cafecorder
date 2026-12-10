import { useEffect, useState } from 'react'
import { api } from '../api.js'
import { photoFor } from '../drinkArt.js'
import { formatDate, formatPlace, money } from '../format.js'
import { BookmarkIcon, HeartIcon } from './Icons.jsx'
import KindTags from './KindTags.jsx'
import Rating from './Rating.jsx'
import StudyChips from './StudyChips.jsx'

// Your own visit (with Edit/Delete), or someone's shared visit from the feed (read-only).
// social = { liked, saved, onLike, onSave } for feed posts; { own: true } for your own, which are view only
export default function VisitDetail({ visit, social, onEdit, onDelete, onClose }) {
  const [confirming, setConfirming] = useState(false)
  const editable = Boolean(onEdit)
  // on your own visit: how many other people liked it and saved the cafe
  const [reactions, setReactions] = useState(null)

  useEffect(() => {
    if (!editable) return
    let current = true
    api.visits.reactions(visit.id).then((r) => current && setReactions(r)).catch(() => {})
    return () => { current = false }
  }, [editable, visit.id])

  useEffect(() => {
    const onKey = (e) => e.key === 'Escape' && onClose()
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [onClose])

  return (
    <div className="overlay" onMouseDown={(e) => e.target === e.currentTarget && onClose()}>
      <article className="dialog detail" role="dialog" aria-label={visit.name}>
        <div className="detail-photo">
          <img src={photoFor(visit)} alt={`${visit.order} at ${visit.name}`} />
          <button className="detail-close" onClick={onClose} aria-label="Close">✕</button>
        </div>

        <div className="detail-body">
          <header className="card-head">
            <div>
              <h2>{visit.name}</h2>
              <p className="muted">{formatPlace(visit)} · {formatDate(visit.visitDate)}</p>
              {visit.address && (
                <p className="muted detail-address">
                  {visit.latitude != null ? (
                    <a href={`https://www.openstreetmap.org/?mlat=${visit.latitude}&mlon=${visit.longitude}#map=18/${visit.latitude}/${visit.longitude}`} target="_blank" rel="noopener">
                      {visit.address}
                    </a>
                  ) : visit.address}
                </p>
              )}
            </div>
            {(visit.total ?? visit.price) != null && <span className="price">{money.format(visit.total ?? visit.price)}</span>}
          </header>

          {visit.extras?.length ? (
            <ul className="order-lines">
              {[{ name: visit.order, price: visit.price }, ...visit.extras].map((x, i) => (
                <li key={i}><span>{x.name}</span><span>{x.price != null && money.format(x.price)}</span></li>
              ))}
            </ul>
          ) : (
            <p className="order">{visit.order}</p>
          )}
          <Rating value={visit.rating} />
          <KindTags kinds={visit.kinds} />
          {visit.notes && <p className="detail-notes">{visit.notes}</p>}
          {visit.author && <p className="muted byline">Shared by {visit.author}</p>}
          {editable && visit.shared === false && <p className="muted byline">Private: only you can see this visit</p>}
          {editable && visit.shared !== false && visit.showName === false && <p className="muted byline">Shared without your name</p>}
          {/* posts from before the details were shared only say it was a work session */}
          {visit.studySpot && visit.seating && <StudyChips visit={visit} />}
          {visit.studySpot && !visit.seating && <span className="study-tag">Work session</span>}
        </div>

        {social && (!social.own || visit.likes > 0) && (
          <footer className="dialog-actions social-actions">
            {visit.likes > 0 && (
              <span className="muted like-count">
                {visit.likes} {visit.likes === 1 ? 'person' : 'people'} liked this
              </span>
            )}
            {!social.own && (
              <>
                <button className={`btn btn-outline${social.liked ? ' on' : ''}`} aria-pressed={social.liked} onClick={social.onLike}>
                  <HeartIcon filled={social.liked} />{social.liked ? 'Liked' : 'Like'}
                </button>
                <button className={`btn btn-outline${social.saved ? ' on' : ''}`} aria-pressed={social.saved} onClick={social.onSave}>
                  <BookmarkIcon filled={social.saved} />{social.saved ? 'Saved' : 'Want to go'}
                </button>
              </>
            )}
          </footer>
        )}

        {editable && (
          <footer className="dialog-actions">
            {reactions && !confirming && (reactions.likes > 0 || reactions.saves > 0) && (
              <span className="reactions">
                {reactions.likes > 0 && (
                  <span title={`${reactions.likes} ${reactions.likes === 1 ? 'person' : 'people'} liked this`}>
                    <HeartIcon filled />{reactions.likes}
                  </span>
                )}
                {reactions.saves > 0 && (
                  <span title={`${reactions.saves} ${reactions.saves === 1 ? 'person' : 'people'} saved this cafe`}>
                    <BookmarkIcon filled />{reactions.saves}
                  </span>
                )}
              </span>
            )}
            {confirming ? (
              <>
                <span className="muted confirm-text">Delete this visit?</span>
                <button className="btn btn-ghost" onClick={() => setConfirming(false)}>Keep</button>
                <button className="btn btn-primary btn-danger" onClick={() => onDelete(visit)}>Delete</button>
              </>
            ) : (
              <>
                <button className="btn btn-ghost danger" onClick={() => setConfirming(true)}>Delete</button>
                <button className="btn btn-primary" onClick={() => onEdit(visit)}>Edit visit</button>
              </>
            )}
          </footer>
        )}
      </article>
    </div>
  )
}
