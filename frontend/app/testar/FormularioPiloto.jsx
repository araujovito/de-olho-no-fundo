'use client';
import {useRef,useState} from 'react';
export default function FormularioPiloto(){
  const [aviso,setAviso]=useState('');
  const [chave,setChave]=useState('');
  const [ocupado,setOcupado]=useState(false);
  const tentativa=useRef(null);
  async function enviar(evento,e){
    e.preventDefault();
    if(ocupado)return;
    const f=e.currentTarget;
    const d=new FormData(f);
    const email=d.get('email')?.trim().toLowerCase();
    let segredo=d.get('chave');
    if(evento==='cadastro'){
      if(!d.get('consentimento'))return;
      if(tentativa.current?.email!==email) tentativa.current={email,chave:Array.from(crypto.getRandomValues(new Uint8Array(32)),b=>b.toString(16).padStart(2,'0')).join('')};
      segredo=tentativa.current.chave;
    }
    setOcupado(true);
    setAviso('');
    try{
      const r=await fetch('/participar',{method:'POST',credentials:'omit',headers:{'Content-Type':'application/json'},body:JSON.stringify({evento,email,chave:segredo,...(evento==='cadastro'?{consentimento:'convite-v1'}:{})})});
      if(r.status!==204)throw Error();
      if(evento==='cadastro'){
        setChave(segredo);
        setAviso('Solicitação recebida ou já existente. Guarde a chave se este for seu primeiro pedido. Não verificamos a titularidade do e-mail nem enviamos convite automaticamente.');
      }else{
        setAviso('Solicitação processada. Se o e-mail e a chave corresponderem, o contato foi excluído.');
        f.reset();
      }
    }catch{setAviso('Não foi possível confirmar. Tente novamente.');}
    finally{setOcupado(false);}
  }
  return <>
    <p>O pedido é opcional. O e-mail será usado somente para um eventual convite ao teste, por até 30 dias. Nenhuma mensagem é enviada automaticamente. Contamos pedidos registrados por dia, sem e-mail na contagem. Você pode apagar o contato com a chave gerada no primeiro pedido. Não informe dados financeiros ou documentos pessoais.</p>
    <form method="post" action="/participar" onSubmit={e=>enviar('cadastro',e)}>
      <label>E-mail <input name="email" type="email" required maxLength={254} /></label>
      <label style={{display:'block',marginBlock:12}}><input required type="checkbox" name="consentimento"/> Autorizo guardar meu e-mail para o convite, conforme o aviso acima.</label>
      <button disabled={ocupado}>Pedir convite</button>
    </form>
    {chave&&<div><p>Chave de exclusão (copie e guarde; não é enviada por e-mail):</p><output style={{display:'block',overflowWrap:'anywhere'}}>{chave}</output></div>}
    <h2>Excluir contato</h2>
    <form method="post" action="/participar" onSubmit={e=>enviar('exclusao',e)}>
      <label>E-mail <input name="email" type="email" required maxLength={254}/></label>
      <label style={{display:'block',marginBlock:12}}>Chave <input name="chave" required pattern="[0-9a-f]{64}" minLength={64} maxLength={64} autoComplete="off"/></label>
      <button disabled={ocupado}>Solicitar exclusão</button>
    </form>
    <p role="status">{aviso}</p>
  </>;
}
