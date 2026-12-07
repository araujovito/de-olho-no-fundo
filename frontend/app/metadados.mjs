// Título, descrição, Open Graph e Twitter de cada página. As imagens de compartilhamento são PNG estáticos de
// 1200 × 630 em public/og/, gerados por scripts/imagens-og.sh com um gráfico real (amostras da API, sem posição
// restrita). O endereço público do site vem de FUNDO_SITE_URL (compose.aws.yaml, infra/, docs/deploy-aws.md); sem ele,
// os links ficam relativos ao servidor local.
export const SITE = 'Carteira Aberta';

export const IMAGENS = {
  ficha: 'RURA11: os 10 maiores devedores em % do PL, com a fonte, num gráfico de barras ordenadas',
  lookthrough: 'Como o PL do RURA11 se divide: direta, indireta até o emissor e não detalhada, por competência da CDA',
  comparador: '% do PL rastreável até o devedor em três Fiagros de crédito, um painel por fundo na mesma escala',
  sobre: SITE + ': cada número com endereço no documento oficial',
};

const LOCAL = 'http://127.0.0.1:3000';
const HOST_LOCAL = /^(127\.0\.0\.1|localhost|\[::1\])$/;

/**
 * Base absoluta das URLs de metadados (Open Graph exige URL absoluta): só a origem de FUNDO_SITE_URL, sem caminho, para
 * que "/sobre" nunca vire "//sobre" nem "/algo/sobre". Endereço público sai sempre em https (o CloudFront redireciona
 * o http, e a prévia de link não deve apontar para um endereço que redireciona); http só no servidor local.
 */
export function baseDoSite(env = process.env) {
  const url = env.FUNDO_SITE_URL?.trim();
  try {
    if (url && /^https?:\/\//i.test(url)) {
      const u = new URL(url);
      if (!HOST_LOCAL.test(u.hostname)) u.protocol = 'https:';
      return new URL(u.origin);
    }
  } catch { /* cai no padrão */ }
  return new URL(LOCAL);
}

/** "//x" seria lido como outro domínio (URL relativa ao protocolo): o caminho sai sempre com uma barra só no começo. */
const soUmaBarra = caminho => '/' + String(caminho).replace(/^\/+/, '');

/** URL absoluta de um caminho do site, como o Next monta o canonical e o og:url a partir do metadataBase. */
export function enderecoAbsoluto(caminho, env = process.env) {
  return new URL(soUmaBarra(caminho), baseDoSite(env)).href;
}

/**
 * Metadados de uma página. O título da aba, o Open Graph e o Twitter usam a mesma marca. imagem: chave de IMAGENS; idioma: 'pt' ou 'en'.
 */
export function metadados({ titulo, descricao, caminho, imagem = 'ficha', idioma = 'pt' }) {
  caminho = soUmaBarra(caminho);
  const completo = titulo + ' | ' + SITE;
  const img = { url: '/og/' + imagem + '.png', width: 1200, height: 630, alt: IMAGENS[imagem] ?? IMAGENS.sobre, type: 'image/png' };
  return {
    title: { absolute: completo },
    description: descricao,
    alternates: { canonical: caminho },
    openGraph: { type: 'website', siteName: SITE, locale: idioma === 'en' ? 'en_US' : 'pt_BR', title: completo,
      description: descricao, url: caminho, images: [img] },
    twitter: { card: 'summary_large_image', title: completo, description: descricao, images: [{ url: img.url, alt: img.alt }] },
  };
}
