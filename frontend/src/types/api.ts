export interface UsuarioResumo {
  id: string;
  nome: string;
  email: string;
}

export interface AuthResponse {
  usuario: UsuarioResumo;
  accessToken: string;
  refreshToken: string;
  expiresInSeconds: number;
}

export interface TokensResponse {
  accessToken: string;
  refreshToken: string;
  expiresInSeconds: number;
}

export interface PaginaResultado<T> {
  itens: T[];
  pagina: number;
  tamanho: number;
  total: number;
}

export type StatusDocumento = 'AGUARDANDO' | 'PROCESSANDO' | 'INDEXADO' | 'ERRO';

export interface DocumentoResponse {
  id: string;
  nomeOriginal: string;
  categoria: string;
  tipoArquivo: string;
  tamanhoBytes: number;
  status: StatusDocumento;
  mensagemErro: string | null;
  versao: number;
  criadoEm: string;
  atualizadoEm: string;
}

export interface ChunkResponse {
  id: string;
  chunkIndex: number;
  paginaInicio: number | null;
  paginaFim: number | null;
  secao: string | null;
  conteudo: string;
  tokenCount: number;
  embeddingModelVersion: string;
}

export interface ResultadoBuscaChunk {
  chunkId: string;
  documentoId: string;
  categoria: string;
  secao: string | null;
  paginaInicio: number | null;
  paginaFim: number | null;
  conteudo: string;
  scoreVetorial: number;
  scoreLexical: number;
  scoreRrf: number;
}

export interface CitacaoPersistida {
  chunkId: string;
  documentoId: string;
  secao: string | null;
  paginaInicio: number | null;
  paginaFim: number | null;
  trecho: string;
}

export interface RespostaChat {
  conversaId: string;
  resposta: string;
  evidenciaSuficiente: boolean;
  citacoes: CitacaoPersistida[];
}

export interface Conversa {
  id: string;
  usuarioId: string;
  titulo: string;
  criadoEm: string;
  atualizadoEm: string;
}

export interface MensagemConversa {
  id: string;
  conversaId: string;
  usuarioId: string;
  papel: 'USUARIO' | 'ASSISTENTE';
  conteudo: string;
  citacoes: CitacaoPersistida[];
  criadoEm: string;
}

export interface ProblemDetail {
  type?: string;
  title?: string;
  status?: number;
  detail?: string;
  instance?: string;
  codigo?: string;
  campos?: Array<{ campo: string; mensagem: string }>;
}
