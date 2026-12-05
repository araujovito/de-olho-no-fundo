import './site.css';

export const metadata = {
  title: 'RURA11 | De Olho no Fundo',
  description: 'Ficha patrimonial e fontes oficiais do RURA11.',
};

export default function Layout({ children }) {
  return <html lang="pt-BR"><body>{children}</body></html>;
}
