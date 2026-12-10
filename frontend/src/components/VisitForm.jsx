import { useCallback, useEffect, useState } from 'react'
import { assetUrl } from '../api.js'
import { money } from '../format.js'
import { KINDS } from '../kinds.js'
import { searchAddresses, searchCities } from '../places.js'
import Autocomplete from './Autocomplete.jsx'
import PhotoAdjuster from './PhotoAdjuster.jsx'

const today = () => new Date().toLocaleDateString('en-CA') // YYYY-MM-DD in local time

const EMPTY = {
  name: '',
  neighbourhood: '',
  visitDate: today(),
  order: '',
  price: '',
  rating: 0,
  studySession: false,
  hasWifi: true,
  hasOutlets: false,
  seating: 'GOOD',
  laptopPolicy: '',
  noiseLevel: 'MODERATE',
  photoUrl: '',
  shared: true,
  showName: true,
  extras: [], // [{ name, price }] for anything besides the main order
  address: '',
  city: '',
  latitude: null,
  longitude: null,
  kinds: [],
  notes: '',
  shareNotes: false,
}

const Required = () => <span className="req" aria-hidden="true">*</span>

// API response -> form fields (studySpot comes back, studySession goes out)
function fromVisit(v) {
  return {
    name: v.name,
    neighbourhood: v.neighbourhood,
    visitDate: v.visitDate,
    order: v.order,
    price: v.price == null ? '' : String(v.price),
    rating: v.rating,
    studySession: v.studySpot,
    hasWifi: v.hasWifi ?? EMPTY.hasWifi,
    hasOutlets: v.hasOutlets ?? EMPTY.hasOutlets,
    seating: v.seating ?? EMPTY.seating,
    laptopPolicy: v.laptopPolicy ?? '',
    noiseLevel: v.noiseLevel ?? EMPTY.noiseLevel,
    photoUrl: v.photoUrl ?? '',
    shared: v.shared !== false,
    showName: v.showName !== false,
    extras: (v.extras ?? []).map((x) => ({ name: x.name, price: x.price == null ? '' : String(x.price) })),
    address: v.address ?? '',
    city: v.city ?? '',
    latitude: v.latitude ?? null,
    longitude: v.longitude ?? null,
    kinds: v.kinds ?? [],
    notes: v.notes ?? '',
    shareNotes: Boolean(v.shareNotes),
  }
}

function toPayload(form) {
  const payload = {
    ...form,
    price: form.price === '' ? null : Number(form.price),
    photoUrl: form.photoUrl || null,
    laptopPolicy: form.laptopPolicy.trim() || null,
    address: form.address.trim() || null,
    city: form.city.trim() || null,
    notes: form.notes.trim() || null,
    shareNotes: form.shared && form.shareNotes && Boolean(form.notes.trim()),
    // rows left completely blank are dropped; half-filled ones go through so the backend can flag them
    extras: form.extras
      .filter((x) => x.name.trim() || x.price !== '')
      .map((x) => ({ name: x.name, price: x.price === '' ? null : Number(x.price) })),
  }
  if (!form.studySession) {
    Object.assign(payload, { hasWifi: null, hasOutlets: null, seating: null, laptopPolicy: null, noiseLevel: null })
  }
  return payload
}

// visit = null for a new visit, or the visit being edited
// draft = fields to start a new visit with, like a cafe from the "want to go" list
export default function VisitForm({ visit, draft, neighbourhoods, onSave, onClose }) {
  const [form, setForm] = useState(visit ? fromVisit(visit) : { ...EMPTY, ...draft })
  const [errors, setErrors] = useState({})
  const [message, setMessage] = useState('')
  const [saving, setSaving] = useState(false)
  const [adjusting, setAdjusting] = useState(null) // photo being positioned, before it's saved to the form
  // where address suggestions are centred: the picked city, or the starting pin (when editing or from a draft)
  const [cityCenter, setCityCenter] = useState(
    form.latitude != null ? { latitude: form.latitude, longitude: form.longitude } : null,
  )

  useEffect(() => {
    const onKey = (e) => e.key === 'Escape' && onClose()
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [onClose])

  const set = (field) => (e) => {
    const value = e.target.type === 'checkbox' ? e.target.checked : e.target.value
    setForm((f) => ({ ...f, [field]: value }))
  }

  // Typing a city or address by hand is fine; picking a suggestion also gives exact coordinates.
  // Editing the address after picking clears the pin so the server looks the new one up.
  const typeCity = (city) => {
    setForm((f) => ({ ...f, city }))
    setCityCenter(null)
  }
  const pickCity = (c) => {
    setForm((f) => ({ ...f, city: c.name }))
    setCityCenter({ latitude: c.latitude, longitude: c.longitude })
  }
  const typeAddress = (address) => setForm((f) => ({ ...f, address, latitude: null, longitude: null }))
  const pickAddress = (p) =>
    setForm((f) => ({
      ...f,
      address: p.street || p.name,
      latitude: p.latitude,
      longitude: p.longitude,
      // only fill what's still empty, never overwrite what they typed
      name: f.name || (p.isCafe ? p.name : ''),
      city: f.city || p.city,
      neighbourhood: f.neighbourhood || p.area,
    }))
  const findAddress = useCallback((q, signal) => searchAddresses(q, cityCenter, signal), [cityCenter])

  const setExtra = (i, field) => (e) =>
    setForm((f) => ({ ...f, extras: f.extras.map((x, j) => (j === i ? { ...x, [field]: e.target.value } : x)) }))
  const addExtra = () => setForm((f) => ({ ...f, extras: [...f.extras, { name: '', price: '' }] }))
  const removeExtra = (i) => setForm((f) => ({ ...f, extras: f.extras.filter((_, j) => j !== i) }))

  const toggleKind = (kind) =>
    setForm((f) => ({ ...f, kinds: f.kinds.includes(kind) ? f.kinds.filter((k) => k !== kind) : [...f.kinds, kind] }))

  const total = [form.price, ...form.extras.map((x) => x.price)].reduce((sum, p) => sum + (Number(p) || 0), 0)

  function pickPhoto(e) {
    const file = e.target.files?.[0]
    e.target.value = '' // lets you pick the same file again after removing it
    if (!file) return
    setErrors(({ photoUrl: _, ...rest }) => rest)
    setAdjusting(URL.createObjectURL(file))
  }

  function stopAdjusting() {
    if (adjusting?.startsWith('blob:')) URL.revokeObjectURL(adjusting)
    setAdjusting(null)
  }

  function applyPhoto(photoUrl) {
    setForm((f) => ({ ...f, photoUrl }))
    stopAdjusting()
  }

  function badPhoto() {
    stopAdjusting()
    setErrors((x) => ({ ...x, photoUrl: "Couldn't read that image. Try a JPG or PNG." }))
  }

  async function submit(e) {
    e.preventDefault()
    setSaving(true)
    setErrors({})
    setMessage('')
    try {
      await onSave(toPayload(form))
    } catch (err) {
      setErrors(err.fields ?? {})
      setMessage(err.message)
      setSaving(false)
    }
  }

  const fieldError = (name) => errors[name] && <span className="field-error">{errors[name]}</span>

  return (
    <div className="overlay" onMouseDown={(e) => e.target === e.currentTarget && onClose()}>
      <form className="dialog" onSubmit={submit} noValidate aria-label={visit ? 'Edit visit' : 'Log a visit'}>
        <header className="dialog-head">
          <h2>{visit ? 'Edit visit' : 'Log a visit'}</h2>
          <button type="button" className="btn btn-ghost" onClick={onClose} aria-label="Close">✕</button>
        </header>

        <div className="photo-field">
          {adjusting ? (
            <PhotoAdjuster src={adjusting} onDone={applyPhoto} onCancel={stopAdjusting} onError={badPhoto} />
          ) : (
            <>
              {form.photoUrl ? (
                <img src={assetUrl(form.photoUrl)} alt="Your photo" />
              ) : (
                <div className="photo-empty">Add a photo of your drink or the cafe</div>
              )}
              <div className="photo-actions">
                <label className="btn btn-ghost photo-pick">
                  {form.photoUrl ? 'Change photo' : 'Choose photo'}
                  <input type="file" accept="image/*" onChange={pickPhoto} className="visually-hidden" />
                </label>
                {/* uploads only: a photo from another site can't be redrawn on a canvas */}
                {form.photoUrl.startsWith('data:') && (
                  <button type="button" className="btn btn-ghost" onClick={() => setAdjusting(form.photoUrl)}>
                    Adjust
                  </button>
                )}
                {form.photoUrl && (
                  <button type="button" className="btn btn-ghost" onClick={() => setForm((f) => ({ ...f, photoUrl: '' }))}>
                    Remove
                  </button>
                )}
              </div>
            </>
          )}
          {fieldError('photoUrl')}
        </div>

        <div className="grid-2">
          <label>
            <span>Cafe<Required /></span>
            <input value={form.name} onChange={set('name')} placeholder="All Is Well" aria-required="true" />
            {fieldError('name')}
          </label>
          <label>
            City
            <Autocomplete
              value={form.city}
              onChange={typeCity}
              onPick={pickCity}
              search={searchCities}
              minLength={2}
              placeholder="Toronto"
              render={(c) => (
                <>
                  <strong>{c.name}</strong>
                  <span className="muted">{[c.region, c.country].filter(Boolean).join(', ')}</span>
                </>
              )}
            />
            {fieldError('city')}
          </label>
        </div>

        <label>
          Address
          <Autocomplete
            value={form.address}
            onChange={typeAddress}
            onPick={pickAddress}
            search={findAddress}
            placeholder={form.city ? `Search cafes or streets in ${form.city}` : 'Search a cafe or street address'}
            render={(p) => (
              <>
                <strong>{p.isCafe ? p.name : p.street}</strong>
                <span className="muted">{[p.isCafe ? p.street : p.area, p.city, p.country].filter(Boolean).join(', ')}</span>
              </>
            )}
          />
          <span className="hint">
            {form.latitude != null ? 'Pinned on the map.' : 'Pick a suggestion to pin the cafe on the map.'}
          </span>
          {fieldError('address')}
          {fieldError('coordinatesPaired')}
        </label>

        <div className="grid-2">
          <label>
            <span>Area<Required /></span>
            <input value={form.neighbourhood} onChange={set('neighbourhood')} list="areas" placeholder="Ossington" aria-required="true" />
            <datalist id="areas">
              {neighbourhoods.map((n) => <option key={n} value={n} />)}
            </datalist>
            {fieldError('neighbourhood')}
          </label>
          <label>
            <span>Date<Required /></span>
            <input type="date" value={form.visitDate} max={today()} onChange={set('visitDate')} aria-required="true" />
            {fieldError('visitDate')}
          </label>
        </div>

        <div className="kind-field">
          <span id="kind-label">Type of place <span className="hint">Pick any.</span></span>
          <div className="kind-picker" role="group" aria-labelledby="kind-label">
            {KINDS.map((k) => (
              <button
                type="button"
                key={k.value}
                className={form.kinds.includes(k.value) ? 'kind-chip on' : 'kind-chip'}
                aria-pressed={form.kinds.includes(k.value)}
                onClick={() => toggleKind(k.value)}
              >
                {k.label}
              </button>
            ))}
          </div>
          {fieldError('kinds')}
        </div>

        <div className="order-row">
          <label>
            <span>What you ordered<Required /></span>
            <input value={form.order} onChange={set('order')} placeholder="Iced Vanilla Latte" aria-required="true" />
            {fieldError('order')}
          </label>
          <label>
            Price
            <input type="number" inputMode="decimal" min="0" step="0.01" value={form.price} onChange={set('price')} placeholder="5.75" />
            {fieldError('price')}
          </label>
        </div>

        <div className="extras">
          {form.extras.map((x, i) => (
            <div className="extra-row" key={i}>
              <label>
                Also ordered
                <input value={x.name} onChange={setExtra(i, 'name')} placeholder="Almond croissant" />
                {fieldError(`extras[${i}].name`)}
              </label>
              <label>
                Price
                <input type="number" inputMode="decimal" min="0" step="0.01" value={x.price} onChange={setExtra(i, 'price')} placeholder="4.25" />
                {fieldError(`extras[${i}].price`)}
              </label>
              <button type="button" className="btn btn-ghost extra-remove" onClick={() => removeExtra(i)} aria-label={`Remove item ${i + 1}`}>✕</button>
            </div>
          ))}
          {form.extras.length < 10 && (
            <button type="button" className="btn btn-ghost add-extra" onClick={addExtra}>+ Add another item</button>
          )}
          {form.extras.length > 0 && [form.price, ...form.extras.map((x) => x.price)].some((p) => p !== '') && (
            <p className="muted extras-total">Total {money.format(total)}</p>
          )}
          {fieldError('extras')}
        </div>

        <div className="rating-input">
          <span>Rating</span>
          <div>
            {[1, 2, 3, 4, 5].map((n) => (
              <button
                type="button"
                key={n}
                className={n <= form.rating ? 'bean on' : 'bean'}
                aria-label={`${n} out of 5`}
                aria-pressed={n <= form.rating}
                // tapping the current rating again clears it back to unrated
                onClick={() => setForm((f) => ({ ...f, rating: f.rating === n ? 0 : n }))}
              />
            ))}
            <span className="muted">{form.rating ? `${form.rating}/5` : 'Unrated'}</span>
          </div>
          {fieldError('rating')}
        </div>

        <label>
          Notes
          <textarea value={form.notes} onChange={set('notes')} maxLength={1000} rows={3} placeholder="yumm!" />
          {fieldError('notes')}
        </label>

        <label className="toggle">
          <input type="checkbox" checked={form.studySession} onChange={set('studySession')} />
          This was a work session
        </label>

        {form.studySession && (
          <fieldset className="study-fields">
            <div className="grid-2">
              <label className="check">
                <input type="checkbox" checked={form.hasWifi} onChange={set('hasWifi')} /> Wifi
              </label>
              <label className="check">
                <input type="checkbox" checked={form.hasOutlets} onChange={set('hasOutlets')} /> Outlets
              </label>
              <label>
                Seating
                <select value={form.seating} onChange={set('seating')}>
                  <option value="GOOD">Good</option>
                  <option value="LIMITED">Limited</option>
                  <option value="NONE">None</option>
                </select>
              </label>
              <label>
                Noise
                <select value={form.noiseLevel} onChange={set('noiseLevel')}>
                  <option value="QUIET">Quiet</option>
                  <option value="MODERATE">Moderate</option>
                  <option value="LOUD">Loud</option>
                </select>
              </label>
            </div>
            <label>
              Laptop policy
              <input value={form.laptopPolicy} onChange={set('laptopPolicy')} placeholder="No laptops after 5pm" />
              {fieldError('laptopPolicy')}
            </label>
            {fieldError('studyDetailsComplete')}
          </fieldset>
        )}

        <label className="toggle share-toggle">
          <input type="checkbox" checked={form.shared} onChange={set('shared')} />
          <span>
            Share on the public feed
            <span className="hint">Others see the photo, cafe, order, price, rating and work session details.</span>
          </span>
        </label>
        {form.shared && (
          <label className="toggle share-toggle name-toggle">
            <input type="checkbox" checked={form.showName} onChange={set('showName')} />
            <span>
              Show my name
              <span className="hint">Turn off to post without your name.</span>
            </span>
          </label>
        )}
        {form.shared && form.notes.trim() && (
          <label className="toggle share-toggle name-toggle">
            <input type="checkbox" checked={form.shareNotes} onChange={set('shareNotes')} />
            <span>
              Share my note
              <span className="hint">Turn on to show your note on the post.</span>
            </span>
          </label>
        )}

        <p className="hint required-note"><Required /> Required</p>
        {message && <p className="form-error" role="alert">{message}</p>}

        <footer className="dialog-actions">
          <button type="button" className="btn btn-ghost" onClick={onClose}>Cancel</button>
          <button type="submit" className="btn btn-primary" disabled={saving}>
            {saving ? 'Saving…' : 'Save visit'}
          </button>
        </footer>
      </form>
    </div>
  )
}
