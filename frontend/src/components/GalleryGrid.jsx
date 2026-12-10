import { photoFor } from '../drinkArt.js'
import { formatPlace } from '../format.js'

// showAuthor and showLikes are for the public feed; your own gallery shows likes only once a visit is opened
export default function GalleryGrid({ visits, onOpen, showAuthor = false, showLikes = false }) {
  return (
    <section className="gallery">
      {visits.map((v) => (
        <button key={v.id} className="tile" onClick={() => onOpen?.(v)}>
          <img src={photoFor(v, { thumb: true })} alt={`${v.order} at ${v.name}`} loading="lazy" />
          <span className="tile-tags">
            {v.studySpot && <span className="tile-tag">Work session</span>}
            {v.shared === false && <span className="tile-tag tile-tag-private">Private</span>}
          </span>
          {showLikes && v.likes > 0 && <span className="tile-likes" aria-label={`${v.likes} likes`}>♥ {v.likes}</span>}
          <span className="tile-caption">
            <strong>{v.name}</strong>
            <span>{showAuthor && v.author ? `${formatPlace(v)} · ${v.author}` : formatPlace(v)}</span>
          </span>
        </button>
      ))}
    </section>
  )
}
