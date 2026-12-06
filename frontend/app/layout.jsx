import { preload } from 'react-dom';
import { SITE, baseDoSite } from './metadados.mjs';
import DicasDosGraficos from './componentes/DicasDosGraficos';
import './site.css';

// Ícones: app/icon.svg (vetorial) e app/favicon.ico (16, 32 e 48 px), servidos pelo Next a partir dos arquivos.
// metadataBase lê FUNDO_SITE_URL a cada requisição nas páginas dinâmicas (o valor do servidor em produção, não o do
// build); nas estáticas (/sobre, /en/about, 404) vale o do build, que a imagem recebe como argumento.
export function generateMetadata() {
  return {
    metadataBase: baseDoSite(),
    title: { default: SITE, template: '%s | ' + SITE },
    description: 'Ficha de Fiagro com a fonte de cada número: devedores, look-through e divergências entre documentos oficiais.',
    applicationName: SITE,
    formatDetection: { telephone: false },
  };
}

export const viewport = { themeColor: '#0a2d5c', colorScheme: 'light' };

export default function Layout({ children }) {
  // Só a fonte principal é pré-carregada; a Plex Mono (identificadores) baixa quando aparece um <code>.
  preload('/fonts/ibm-plex-sans-latin.woff2', { as: 'font', type: 'font/woff2', crossOrigin: 'anonymous' });
  return <html lang="pt-BR"><body>{children}<DicasDosGraficos /></body></html>;
}
