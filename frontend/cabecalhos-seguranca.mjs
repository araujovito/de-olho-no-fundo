// Defesa de navegador sem dependência de IP, cookies ou dados do visitante.
// CSP inicial: frame, objetos e base URL. Uma CSP de scripts completa exige
// inventário/nonce ou hashes de SSR e ensaio separado; não fingimos cobri-la.
export const CABECALHOS_PUBLICOS = Object.freeze([
  { key: 'X-Content-Type-Options', value: 'nosniff' },
  { key: 'X-Frame-Options', value: 'DENY' },
  { key: 'Referrer-Policy', value: 'strict-origin-when-cross-origin' },
  { key: 'Permissions-Policy', value: 'camera=(), microphone=(), geolocation=()' },
  { key: 'Content-Security-Policy', value: "frame-ancestors 'none'; object-src 'none'; base-uri 'self'" },
]);
