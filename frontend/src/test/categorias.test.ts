import { describe, expect, it } from 'vitest';
import { CATEGORIAS, ROTULOS_CATEGORIA } from '../constants/categorias';

describe('categorias da interface', () => {
  it('preserva os valores enviados à API e fornece um rótulo para cada valor', () => {
    expect(CATEGORIAS).toEqual(['geral', 'estudos', 'arquitetura', 'nuvem', 'pessoal']);
    expect(CATEGORIAS.map((categoria) => ROTULOS_CATEGORIA[categoria])).toEqual([
      'Geral',
      'Estudos',
      'Arquitetura',
      'Nuvem',
      'Pessoal',
    ]);
  });
});
