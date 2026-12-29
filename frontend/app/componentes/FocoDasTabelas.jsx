'use client';

import { useEffect } from 'react';
import { ligarFocoTabelas } from './foco-tabela.mjs';

export default function FocoDasTabelas() {
  useEffect(() => ligarFocoTabelas(document), []);
  return null;
}
