// Título, descrição, Open Graph e Twitter de cada página. As imagens de compartilhamento são PNG estáticos de
// 1200 × 630 em public/og/, gerados por scripts/imagens-og.sh com um gráfico real (amostras da API, sem posição
// restrita). O endereço público do site vem de FUNDO_SITE_URL (compose.aws.yaml, infra/, docs/deploy-aws.md); sem ele,
// os links ficam relativos ao servidor local.
export const SITE = 'De Olho no Fundo';

export const IMAGENS = {
  ficha: 'RURA11: os 10 maiores devedores em % do PL, com a fonte, num gráfico de barras ordenadas',
  lookthrough: 'Como o PL do RURA11 se divide: direta, indireta até o emissor e não detalhada, por competência da CDA',
  comparador: '% do PL rastreável até o devedor em três Fiagros de crédito, um painel por fundo na mesma escala',
  sobre: 'De Olho no Fundo: cada número com endereço no documento oficial',
};

/** Base absoluta das URLs de metadados (Open Graph exige URL absoluta). */
export function baseDoSite(env = process.env) {
  const url = env.FUNDO_SITE_URL;
  try {
    if (url && /^https?:\/\//.test(url)) return new URL(url);
  } catch { /* cai no padrão */ }
  return new URL('http://127.0.0.1:3000');
}

/**
 * Metadados de uma página. titulo vira "<titulo> | De Olho no Fundo" pelo template do layout; no Open Graph e no
 * Twitter vai com o nome do site. imagem: chave de IMAGENS; idioma: 'pt' ou 'en'.
 */
export function metadados({ titulo, descricao, caminho, imagem = 'ficha', idioma = 'pt' }) {
  const completo = titulo + ' | ' + SITE;
  const img = { url: '/og/' + imagem + '.png', width: 1200, height: 630, alt: IMAGENS[imagem] ?? IMAGENS.sobre, type: 'image/png' };
  return {
    title: titulo,
    description: descricao,
    alternates: { canonical: caminho },
    openGraph: { type: 'website', siteName: SITE, locale: idioma === 'en' ? 'en_US' : 'pt_BR', title: completo,
      description: descricao, url: caminho, images: [img] },
    twitter: { card: 'summary_large_image', title: completo, description: descricao, images: [{ url: img.url, alt: img.alt }] },
  };
}
