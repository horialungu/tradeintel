/** Simple vector mark: a globe (circle + meridian) crossed by a rising trend line. */
export function Logo({ size = 36 }: { size?: number }) {
  return (
    <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 40 40" width={size} height={size} role="img" aria-label="Global Trade Intelligence">
      <defs>
        <linearGradient id="gti-bg" x1="0" y1="0" x2="1" y2="1">
          <stop offset="0" stopColor="#4f7bff" />
          <stop offset="1" stopColor="#1b3fb8" />
        </linearGradient>
      </defs>
      <rect width="40" height="40" rx="10" fill="url(#gti-bg)" />
      <g fill="none" stroke="#fff" strokeLinecap="round" strokeLinejoin="round">
        <circle cx="20" cy="20" r="12.5" strokeOpacity=".45" strokeWidth="1.6" />
        <ellipse cx="20" cy="20" rx="5.2" ry="12.5" strokeOpacity=".45" strokeWidth="1.6" />
        <path d="M11 25 L17 19 L21.5 22.5 L29 14" strokeWidth="2.6" />
      </g>
      <circle cx="29" cy="14" r="2.2" fill="#fff" />
    </svg>
  )
}