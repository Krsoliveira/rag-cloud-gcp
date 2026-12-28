// Os valores fazem parte do contrato da API. Os rótulos são exclusivos da interface.
export const CATEGORIAS = ['geral', 'estudos', 'arquitetura', 'nuvem', 'pessoal'] as const;

export type Categoria = (typeof CATEGORIAS)[number];

export const ROTULOS_CATEGORIA: Record<Categoria, string> = {
  geral: 'Geral',
  estudos: 'Estudos',
  arquitetura: 'Arquitetura',
  nuvem: 'Nuvem',
  pessoal: 'Pessoal',
};
