import { preload } from 'react-dom';
import { SITE, baseDoSite } from './metadados.mjs';
import DicasDosGraficos from './componentes/DicasDosGraficos';
import FocoDasTabelas from './componentes/FocoDasTabelas';
import './site.css';
import './ousado/ousado.css';
import './ousado/relatorio.css';
import './ousado/relatorio-risco.css';
import './ousado/relatorio-lookthrough.css';
import './ousado/relatorio-devedor.css';
import './ousado/relatorio-tabela-celular.css';
import './ousado/relatorio-risco-celular.css';
import './ousado/relatorio-tabelas-restantes.css';
import './ousado/relatorio-teclado.css';
// FIIs de papel ("boletim impresso"): base comum e um arquivo por tela; tudo sob .papel, não afeta as outras páginas.
import './fundos-papel/papel.css';
import './fundos-papel/pecas.css';
import './fundos-papel/catalogo.css';
import './fundos-papel/ficha.css';
import './fundos-papel/comparar.css';
import './fundos-papel/acabamento.css';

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

// Direções visuais em avaliação (app/ousado/direcao.mjs). O script do <head> roda antes da pintura: com ?direcao=x|y|z
// grava o cookie que o servidor lê nas próximas páginas e marca o <html>; com ?direcao=atual apaga o cookie. Sem
// JavaScript, a direção vem só de FUNDO_DIRECAO (atributo abaixo) ou do ?direcao= da própria página (atributo na
// Moldura); páginas sem mudança de estrutura recebem só os tokens.
const ESCOLHER_DIRECAO = `(function(){try{var h=document.documentElement,d=new URLSearchParams(location.search).get('direcao'),ok=/^[xyz]$/;
if(d==='atual'){document.cookie='direcao=;path=/;max-age=0;samesite=lax';h.removeAttribute('data-direcao');return}
if(ok.test(d||''))document.cookie='direcao='+d+';path=/;max-age=2592000;samesite=lax';
else{var m=document.cookie.match(/(?:^|; )direcao=([xyz])/);d=m?m[1]:null}
if(ok.test(d||''))h.setAttribute('data-direcao',d)}catch(e){}})()`;

export default function Layout({ children }) {
  // Só a fonte principal é pré-carregada; a Plex Mono (identificadores) baixa quando aparece um <code>.
  preload('/fonts/ibm-plex-sans-latin.woff2', { as: 'font', type: 'font/woff2', crossOrigin: 'anonymous' });
  const fixa = /^[xyz]$/.test(process.env.FUNDO_DIRECAO ?? '') ? process.env.FUNDO_DIRECAO : undefined;
  return <html lang="pt-BR" data-direcao={fixa} suppressHydrationWarning>
    <head><script dangerouslySetInnerHTML={{ __html: ESCOLHER_DIRECAO }} /></head>
    <body>{children}<DicasDosGraficos /><FocoDasTabelas /></body></html>;
}
