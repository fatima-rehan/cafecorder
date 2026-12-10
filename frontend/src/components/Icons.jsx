// Outline icons that fill in when on. currentColor, so they take the button's text colour.
const svgProps = { width: 18, height: 18, viewBox: '0 0 24 24', strokeWidth: 2, stroke: 'currentColor', strokeLinejoin: 'round', 'aria-hidden': true }

export function HeartIcon({ filled }) {
  return (
    <svg {...svgProps} fill={filled ? 'currentColor' : 'none'}>
      <path d="M12 20.5s-7.5-4.6-9.3-9.2C1.4 7.9 3.6 4.5 7 4.5c2 0 3.5 1.1 5 3 1.5-1.9 3-3 5-3 3.4 0 5.6 3.4 4.3 6.8-1.8 4.6-9.3 9.2-9.3 9.2z" />
    </svg>
  )
}

export function BookmarkIcon({ filled }) {
  return (
    <svg {...svgProps} fill={filled ? 'currentColor' : 'none'}>
      <path d="M6.5 3.5h11a1 1 0 0 1 1 1v16l-6.5-4.2-6.5 4.2v-16a1 1 0 0 1 1-1z" />
    </svg>
  )
}
