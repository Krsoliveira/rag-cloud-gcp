import type { SVGProps } from 'react';

const paths = {
  chat: (
    <>
      <path d="M21 11.5a8.5 8.5 0 0 1-8.5 8.5H5l1.4-3.5A8.5 8.5 0 1 1 21 11.5Z" />
    </>
  ),
  documents: (
    <>
      <path d="M6 3h8l5 5v13H6z" />
      <path d="M14 3v6h5M9 13h7M9 17h5" />
    </>
  ),
  search: (
    <>
      <circle cx="10.5" cy="10.5" r="6.5" />
      <path d="m16 16 5 5" />
    </>
  ),
  spark: (
    <>
      <path d="m12 2 2.3 7.7L22 12l-7.7 2.3L12 22l-2.3-7.7L2 12l7.7-2.3z" />
    </>
  ),
  plus: (
    <>
      <path d="M12 5v14M5 12h14" />
    </>
  ),
  moon: (
    <>
      <path d="M20.5 14A8.5 8.5 0 0 1 10 3.5 8.5 8.5 0 1 0 20.5 14Z" />
    </>
  ),
  sun: (
    <>
      <circle cx="12" cy="12" r="4" />
      <path d="M12 2v2m0 16v2M2 12h2m16 0h2M5 5l1.5 1.5m11 11L19 19M19 5l-1.5 1.5m-11 11L5 19" />
    </>
  ),
  logout: (
    <>
      <path d="M10 4H5v16h5m5-12 4 4-4 4m-6-4h10" />
    </>
  ),
  send: (
    <>
      <path d="m3 11 18-8-8 18-2-8-8-2Zm8 2 10-10" />
    </>
  ),
  history: (
    <>
      <path d="M3 12a9 9 0 1 0 3-6.7L3 8m0-5v5h5M12 7v5l3 2" />
    </>
  ),
  layers: (
    <>
      <path d="m12 3 9 5-9 5-9-5 9-5Zm-9 9 9 5 9-5M3 16l9 5 9-5" />
    </>
  ),
  shield: (
    <>
      <path d="m12 3 8 3v6c0 4-3 7-8 9-5-2-8-5-8-9V6z" />
      <path d="m8.5 12 2.5 2.5 4.5-5" />
    </>
  ),
  arrow: (
    <>
      <path d="M5 12h14m-6-6 6 6-6 6" />
    </>
  ),
  menu: (
    <>
      <path d="M3 6h18M3 12h18M3 18h18" />
    </>
  ),
} as const;

export type IconName = keyof typeof paths;

export function Icon({ name, ...props }: SVGProps<SVGSVGElement> & { name: IconName }) {
  return (
    <svg
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth="1.7"
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
      {...props}
    >
      {paths[name]}
    </svg>
  );
}

export function BrandMark() {
  return (
    <svg className="brand-symbol" viewBox="0 0 40 40" fill="none" aria-hidden="true">
      <path d="m20 3 16 9-16 9L4 12 20 3Z" fill="#83E3C1" />
      <path d="m4 18 16 9 16-9v7l-16 9L4 25v-7Z" fill="#40B991" />
      <path
        d="m4 29 16 9 16-9"
        stroke="#83E3C1"
        strokeWidth="3"
        strokeLinecap="round"
        strokeLinejoin="round"
      />
    </svg>
  );
}

export function KnowledgeIllustration() {
  return (
    <svg className="knowledge-illustration" viewBox="0 0 180 120" fill="none" aria-hidden="true">
      <defs>
        <linearGradient id="paper" x1="55" y1="20" x2="122" y2="102" gradientUnits="userSpaceOnUse">
          <stop stopColor="#BDF1D6" />
          <stop offset="1" stopColor="#63C89D" />
        </linearGradient>
        <linearGradient
          id="back-paper"
          x1="44"
          y1="27"
          x2="115"
          y2="100"
          gradientUnits="userSpaceOnUse"
        >
          <stop stopColor="#438866" />
          <stop offset="1" stopColor="#21543E" />
        </linearGradient>
      </defs>
      <circle cx="90" cy="60" r="49" stroke="currentColor" strokeOpacity=".23" />
      <circle
        cx="90"
        cy="60"
        r="58"
        stroke="currentColor"
        strokeOpacity=".17"
        strokeDasharray="3 4"
      />
      <path
        d="m45 32 55-14 17 67-55 14-17-67Z"
        fill="url(#back-paper)"
        stroke="#66AC80"
        strokeWidth="1.5"
      />
      <path
        d="m65 23 51 7 10 12-8 57-62-9 9-67Z"
        fill="#123B29"
        fillOpacity=".2"
        transform="translate(2 4)"
      />
      <path
        d="m65 23 51 7 10 12-8 57-62-9 9-67Z"
        fill="url(#paper)"
        stroke="#C8F5DC"
        strokeWidth="1.4"
        strokeLinejoin="round"
      />
      <path d="m116 30-2 12 12 0-10-12Z" fill="#48AA7B" stroke="#C8F5DC" strokeLinejoin="round" />
      <path
        d="m70 47 32 5m-34 5 37 5m-39 5 30 4m-32 6 22 3"
        stroke="#286847"
        strokeWidth="2.7"
        strokeLinecap="round"
      />
      <path d="m137 17 3 9 9 3-9 3-3 9-3-9-9-3 9-3 3-9Z" fill="#A9E8BE" stroke="#4BAA78" />
      <circle cx="36" cy="77" r="3" fill="#6DC793" />
      <circle cx="146" cy="85" r="2" fill="#6DC793" />
    </svg>
  );
}
