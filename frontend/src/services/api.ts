import type {
  AuthResponse,
  ChunkResponse,
  Conversa,
  DocumentoResponse,
  MensagemConversa,
  PaginaResultado,
  ProblemDetail,
  RespostaChat,
  ResultadoBuscaChunk,
  TokensResponse,
} from '../types/api';

const BASE_URL = (import.meta.env.VITE_API_BASE_URL ?? '').replace(/\/$/, '');
export const SESSION_KEY = 'rag-cloud-session';
export const SESSION_UPDATED = 'rag-cloud-session-updated';

let refreshInFlight: Promise<string | null> | null = null;

function readSession(): AuthResponse | null {
  try {
    const raw = sessionStorage.getItem(SESSION_KEY);
    return raw ? (JSON.parse(raw) as AuthResponse) : null;
  } catch {
    return null;
  }
}

async function renewSession(expiredToken: string): Promise<string | null> {
  const session = readSession();
  if (!session?.refreshToken) return null;
  if (session.accessToken !== expiredToken) return session.accessToken;
  if (refreshInFlight) return refreshInFlight;

  refreshInFlight = (async () => {
    try {
      const response = await fetch(`${BASE_URL}/api/v1/auth/refresh`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ refreshToken: session.refreshToken }),
      });
      if (!response.ok) {
        if (
          (response.status === 401 || response.status === 403) &&
          readSession()?.accessToken === expiredToken
        ) {
          sessionStorage.removeItem(SESSION_KEY);
          window.dispatchEvent(new CustomEvent(SESSION_UPDATED, { detail: null }));
        }
        return null;
      }
      const tokens = (await response.json()) as TokensResponse;
      if (
        !tokens.accessToken ||
        !tokens.refreshToken ||
        readSession()?.accessToken !== expiredToken
      )
        return null;
      const updated = { ...session, ...tokens };
      sessionStorage.setItem(SESSION_KEY, JSON.stringify(updated));
      window.dispatchEvent(new CustomEvent(SESSION_UPDATED, { detail: updated }));
      return tokens.accessToken;
    } catch {
      return null;
    } finally {
      refreshInFlight = null;
    }
  })();
  return refreshInFlight;
}

export class ApiError extends Error {
  readonly status: number;
  readonly retryAfter?: string;
  readonly problem?: ProblemDetail;

  constructor(message: string, status: number, problem?: ProblemDetail, retryAfter?: string) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.problem = problem;
    this.retryAfter = retryAfter;
  }
}

async function request<T>(
  path: string,
  options: RequestInit = {},
  token?: string | null,
): Promise<T> {
  const headers = new Headers(options.headers);
  if (token) {
    headers.set('Authorization', `Bearer ${token}`);
  }
  if (options.body && !(options.body instanceof FormData) && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json');
  }

  let response = await fetch(`${BASE_URL}${path}`, {
    ...options,
    headers,
  });
  if (response.status === 401 && token) {
    const renewed = await renewSession(token);
    if (renewed) {
      headers.set('Authorization', `Bearer ${renewed}`);
      response = await fetch(`${BASE_URL}${path}`, { ...options, headers });
    }
  }

  if (response.status === 204) {
    return undefined as T;
  }

  if (!response.ok) {
    let problem: ProblemDetail | undefined;
    try {
      problem = (await response.json()) as ProblemDetail;
    } catch {
      problem = undefined;
    }
    const retryAfter = response.headers.get('Retry-After') ?? undefined;
    const message =
      problem?.detail ??
      (response.status === 429
        ? 'Limite de tentativas excedido. Aguarde antes de tentar novamente.'
        : `Falha na requisição (HTTP ${response.status}).`);
    throw new ApiError(message, response.status, problem, retryAfter);
  }

  return (await response.json()) as T;
}

export const api = {
  registrar(payload: { email: string; nome: string; senha: string }) {
    return request<AuthResponse>('/api/v1/auth/registrar', {
      method: 'POST',
      body: JSON.stringify(payload),
    });
  },

  login(payload: { email: string; senha: string }) {
    return request<AuthResponse>('/api/v1/auth/login', {
      method: 'POST',
      body: JSON.stringify(payload),
    });
  },

  refresh(refreshToken: string) {
    return request<TokensResponse>('/api/v1/auth/refresh', {
      method: 'POST',
      body: JSON.stringify({ refreshToken }),
    });
  },

  logout(refreshToken: string) {
    return request<void>('/api/v1/auth/logout', {
      method: 'POST',
      body: JSON.stringify({ refreshToken }),
    });
  },

  uploadDocumento(token: string, arquivo: File, categoria: string) {
    const form = new FormData();
    form.append('arquivo', arquivo);
    form.append('categoria', categoria);
    return request<DocumentoResponse>(
      '/api/v1/documentos',
      {
        method: 'POST',
        body: form,
      },
      token,
    );
  },

  listarDocumentos(token: string, categoria: string, pagina = 0, tamanho = 20) {
    const params = new URLSearchParams({
      pagina: String(pagina),
      tamanho: String(tamanho),
    });
    if (categoria) {
      params.set('categoria', categoria);
    }
    return request<PaginaResultado<DocumentoResponse>>(
      `/api/v1/documentos?${params.toString()}`,
      {},
      token,
    );
  },

  listarChunks(token: string, documentoId: string, pagina = 0, tamanho = 20) {
    const params = new URLSearchParams({
      pagina: String(pagina),
      tamanho: String(tamanho),
    });
    return request<PaginaResultado<ChunkResponse>>(
      `/api/v1/documentos/${encodeURIComponent(documentoId)}/chunks?${params.toString()}`,
      {},
      token,
    );
  },

  removerDocumento(token: string, documentoId: string) {
    return request<void>(
      `/api/v1/documentos/${encodeURIComponent(documentoId)}`,
      { method: 'DELETE' },
      token,
    );
  },

  buscarHibrido(token: string, payload: { pergunta: string; categoria?: string; topK?: number }) {
    return request<{ resultados: ResultadoBuscaChunk[] }>(
      '/api/v1/busca',
      {
        method: 'POST',
        body: JSON.stringify(payload),
      },
      token,
    );
  },

  conversar(
    token: string,
    payload: { conversaId?: string; pergunta: string; categoria?: string; topK?: number },
  ) {
    return request<RespostaChat>(
      '/api/v1/chat',
      {
        method: 'POST',
        body: JSON.stringify(payload),
      },
      token,
    );
  },

  listarConversas(token: string, pagina = 0, tamanho = 20) {
    const params = new URLSearchParams({
      pagina: String(pagina),
      tamanho: String(tamanho),
    });
    return request<PaginaResultado<Conversa>>(`/api/v1/conversas?${params.toString()}`, {}, token);
  },

  listarMensagens(token: string, conversaId: string) {
    return request<MensagemConversa[]>(
      `/api/v1/conversas/${encodeURIComponent(conversaId)}/mensagens`,
      {},
      token,
    );
  },
};
