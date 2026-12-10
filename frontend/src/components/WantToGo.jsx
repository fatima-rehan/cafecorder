import { useEffect, useState } from 'react'
import { api, assetUrl } from '../api.js'
import { photoFor } from '../drinkArt.js'
import { formatPlace } from '../format.js'
import VisitForm from './VisitForm.jsx'

// Cafes saved from Explore. Logging a visit to one takes it off the list.
export default function WantToGo({ onExplore }) {
  const [cafes, setCafes] = useState(null)
  const [neighbourhoods, setNeighbourhoods] = useState([])
  const [logging, setLogging] = useState(null) // the saved cafe being logged
  const [notice, setNotice] = useState('')
  const [error, setError] = useState('')

  useEffect(() => {
    api.saved.list().then(setCafes).catch((err) => {
      setCafes([])
      if (err.status !== 401) setError("Can't load your list right now.")
    })
    api.visits.neighbourhoods().then(setNeighbourhoods).catch(() => {})
  }, [])

  async function remove(cafe) {
    try {
      await api.saved.remove(cafe.id)
      setCafes((list) => list.filter((c) => c.id !== cafe.id))
    } catch (err) {
      if (err.status !== 401) setError("Couldn't remove that. Try again.")
    }
  }

  // errors are thrown back to VisitForm so it can show them under the fields
  async function logVisit(payload) {
    await api.visits.create(payload)
    const done = logging
    setLogging(null)
    setNotice(`${done.name} is in your logbook now.`)
    remove(done)
  }

  return (
    <>
      <header className="page-head">
        <h2>Want to go</h2>
        <p className="muted">Cafes you saved from Explore.</p>
      </header>

      {error && <p className="banner">{error}</p>}
      {notice && <p className="notice" role="status">{notice}</p>}

      {cafes?.length === 0 && (
        <div className="empty">
          <p>Nothing saved yet. Tap the bookmark on a post or a top cafe in Explore.</p>
          <button className="btn btn-outline" onClick={onExplore}>Go to Explore</button>
        </div>
      )}

      {cafes?.length > 0 && (
        <ul className="saved-list">
          {cafes.map((c) => (
            <li key={c.id} className="saved-cafe">
              <img src={assetUrl(c.photoUrl) || photoFor({ order: '' })} alt="" loading="lazy" />
              <div className="saved-text">
                <h3>{c.name}</h3>
                <p className="muted">{formatPlace(c)}</p>
                {c.address && <p className="muted saved-address">{c.address}</p>}
              </div>
              <div className="saved-actions">
                <button className="btn btn-primary" onClick={() => setLogging(c)}>Log a visit</button>
                <button className="btn btn-ghost" onClick={() => remove(c)}>Remove</button>
              </div>
            </li>
          ))}
        </ul>
      )}

      {logging && (
        <VisitForm
          draft={{
            name: logging.name,
            neighbourhood: logging.neighbourhood,
            city: logging.city ?? '',
            address: logging.address ?? '',
            latitude: logging.latitude,
            longitude: logging.longitude,
          }}
          neighbourhoods={neighbourhoods}
          onSave={logVisit}
          onClose={() => setLogging(null)}
        />
      )}
    </>
  )
}
