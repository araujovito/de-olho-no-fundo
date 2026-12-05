import { preload } from 'react-dom';
import './site.css';

export const metadata = {
  title: 'RURA11 | De Olho no Fundo',
  description: 'Ficha patrimonial e fontes oficiais do RURA11.',
};

export default function Layout({ children }) {
  // Só a fonte principal é pré-carregada; a Plex Mono (identificadores) baixa quando aparece um <code>.
  preload('/fonts/ibm-plex-sans-latin.woff2', { as: 'font', type: 'font/woff2', crossOrigin: 'anonymous' });
  return <html lang="pt-BR"><body>{children}</body></html>;
}
