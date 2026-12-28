import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { App } from '../App';

function jsonResponse(body: unknown, status = 200, headers: Record<string, string> = {}) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json', ...headers },
  });
}

describe('RAG Cloud GCP Frontend', () => {
  beforeEach(() => {
    sessionStorage.clear();
    localStorage.clear();
    vi.restoreAllMocks();
  });

  it('renova a sessão expirada antes de repetir a consulta', async () => {
    sessionStorage.setItem(
      'rag-cloud-session',
      JSON.stringify({
        usuario: { id: 'u1', nome: 'Ana Demo', email: 'demo@exemplo.test' },
        accessToken: 'expired',
        refreshToken: 'refresh-old',
        expiresInSeconds: 0,
      }),
    );
    const fetchMock = vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
      const url = String(input);
      if (url.includes('/auth/refresh')) {
        return jsonResponse({
          accessToken: 'fresh',
          refreshToken: 'refresh-new',
          expiresInSeconds: 900,
        });
      }
      if (new Headers(init?.headers).get('Authorization') === 'Bearer expired') {
        return jsonResponse({ detail: 'Sessão expirada' }, 401);
      }
      return jsonResponse({ itens: [], pagina: 0, tamanho: 20, total: 0 });
    });
    const user = userEvent.setup();
    render(<App />);
    await waitFor(() => expect(sessionStorage.getItem('rag-cloud-session')).toContain('fresh'));
    await user.click(screen.getByRole('tab', { name: 'Documentos' }));
    expect(
      await screen.findByText(
        'Nenhum documento enviado ainda. Selecione um arquivo acima para começar.',
      ),
    ).toBeInTheDocument();
    expect(
      fetchMock.mock.calls.filter(([url]) => String(url).includes('/auth/refresh')),
    ).toHaveLength(1);
  });

  it('mantem dados preenchidos no erro 429 e permite login + alternar tema', async () => {
    const user = userEvent.setup();
    const fetchMock = vi
      .spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(
        jsonResponse({ detail: 'Limite excedido.' }, 429, { 'Retry-After': '30' }),
      )
      .mockResolvedValueOnce(
        jsonResponse({
          usuario: { id: 'u1', nome: 'Ana Demo', email: 'demo@exemplo.test' },
          accessToken: 'tok-abc',
          refreshToken: 'ref-abc',
          expiresInSeconds: 900,
        }),
      )
      .mockResolvedValueOnce(jsonResponse({ itens: [], pagina: 0, tamanho: 20, total: 0 }));

    render(<App />);

    await user.click(screen.getByRole('button', { name: /Alternar tema/i }));
    expect(document.documentElement.dataset.theme).toBe('dark');

    const emailInput = screen.getByLabelText('E-mail');
    const senhaInput = screen.getByLabelText('Senha');

    await user.type(emailInput, 'demo@exemplo.test');
    await user.type(senhaInput, 'SenhaForte123');
    await user.click(screen.getByRole('button', { name: 'Entrar na plataforma' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('30 s');
    expect(emailInput).toHaveValue('demo@exemplo.test');
    expect(senhaInput).toHaveValue('SenhaForte123');

    await user.click(screen.getByRole('button', { name: 'Entrar na plataforma' }));
    expect(
      await screen.findByRole('heading', { name: 'Assistente de conhecimento' }),
    ).toBeInTheDocument();
    expect(fetchMock).toHaveBeenCalled();
  });

  it('renderiza resposta do chat e citacoes sem executar HTML malicioso (anti-XSS)', async () => {
    sessionStorage.setItem(
      'rag-cloud-session',
      JSON.stringify({
        usuario: { id: 'u1', nome: 'Ana Demo', email: 'demo@exemplo.test' },
        accessToken: 'tok-abc',
        refreshToken: 'ref-abc',
        expiresInSeconds: 900,
      }),
    );

    const payloadXss = '<img src=x onerror=alert(1)> Conteúdo seguro';
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      const url = String(input);
      if (url.includes('/api/v1/conversas')) {
        return jsonResponse({ itens: [], pagina: 0, tamanho: 20, total: 0 });
      }
      if (url.includes('/api/v1/chat')) {
        return jsonResponse({
          conversaId: 'c1',
          resposta: payloadXss,
          evidenciaSuficiente: true,
          citacoes: [
            {
              chunkId: '11111111-2222-3333-4444-555555555555',
              documentoId: 'doc-1',
              secao: 'Segurança',
              paginaInicio: 2,
              paginaFim: 2,
              trecho: payloadXss,
            },
          ],
        });
      }
      return jsonResponse({});
    });

    const user = userEvent.setup();
    render(<App />);

    await user.type(screen.getByLabelText('Sua pergunta'), 'Teste XSS');
    await user.click(screen.getByRole('button', { name: 'Perguntar' }));

    await waitFor(() => {
      expect(screen.getAllByText(payloadXss)).toHaveLength(2);
    });
    expect(document.querySelector('img')).toBeNull();
  });

  it('lista documentos, abre inspetor de chunks, limpa filtro vazio e confirma exclusao', async () => {
    sessionStorage.setItem(
      'rag-cloud-session',
      JSON.stringify({
        usuario: { id: 'u1', nome: 'Ana Demo', email: 'demo@exemplo.test' },
        accessToken: 'tok-abc',
        refreshToken: 'ref-abc',
        expiresInSeconds: 900,
      }),
    );

    const doc = {
      id: 'doc-1',
      nomeOriginal: 'guia-cloud-run.pdf',
      categoria: 'nuvem',
      tipoArquivo: 'PDF',
      tamanhoBytes: 245760,
      status: 'INDEXADO',
      mensagemErro: null,
      versao: 1,
      criadoEm: '2026-12-20T18:00:00Z',
      atualizadoEm: '2026-12-20T18:01:00Z',
    };

    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
      const url = String(input);
      if (url.includes('/api/v1/conversas')) {
        return jsonResponse({ itens: [], pagina: 0, tamanho: 20, total: 0 });
      }
      if (url.includes('/chunks')) {
        return jsonResponse({
          itens: [
            {
              id: 'ch-1',
              chunkIndex: 0,
              paginaInicio: 1,
              paginaFim: 1,
              secao: 'Autenticação GCP',
              conteudo: 'Use Workload Identity Federation em Cloud Run.',
              tokenCount: 142,
              embeddingModelVersion: 'gemini-embedding-001:768',
            },
          ],
          pagina: 0,
          tamanho: 20,
          total: 1,
        });
      }
      if (url.includes('/api/v1/documentos/doc-1') && init?.method === 'DELETE') {
        return new Response(null, { status: 204 });
      }
      if (url.includes('categoria=pessoal')) {
        return jsonResponse({ itens: [], pagina: 0, tamanho: 20, total: 0 });
      }
      if (url.includes('/api/v1/documentos')) {
        return jsonResponse({ itens: [doc], pagina: 0, tamanho: 20, total: 1 });
      }
      return jsonResponse({});
    });

    const user = userEvent.setup();
    render(<App />);

    await user.click(screen.getByRole('tab', { name: 'Documentos' }));
    expect(await screen.findByText('guia-cloud-run.pdf')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Ver trechos' }));
    expect(await screen.findByText('Autenticação GCP')).toBeInTheDocument();
    expect(screen.getByText('142 unidades de texto')).toBeInTheDocument();

    await user.selectOptions(screen.getByLabelText('Filtrar categoria:'), 'pessoal');
    expect(await screen.findByRole('button', { name: 'Limpar filtro' })).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Limpar filtro' }));
    expect(await screen.findByText('guia-cloud-run.pdf')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Excluir' }));
    expect(screen.getByRole('alertdialog', { name: 'Confirmar exclusão' })).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Confirmar exclusão' }));
    expect(await screen.findByText(/removido com sucesso/i)).toBeInTheDocument();
  });

  it('exibe scores RRF, vetorial e lexical na busca hibrida', async () => {
    sessionStorage.setItem(
      'rag-cloud-session',
      JSON.stringify({
        usuario: { id: 'u1', nome: 'Ana Demo', email: 'demo@exemplo.test' },
        accessToken: 'tok-abc',
        refreshToken: 'ref-abc',
        expiresInSeconds: 900,
      }),
    );

    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      const url = String(input);
      if (url.includes('/api/v1/conversas')) {
        return jsonResponse({ itens: [], pagina: 0, tamanho: 20, total: 0 });
      }
      if (url.includes('/api/v1/busca')) {
        return jsonResponse({
          resultados: [
            {
              chunkId: 'aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee',
              documentoId: 'doc-1',
              categoria: 'banco',
              secao: 'HNSW',
              paginaInicio: 3,
              paginaFim: 3,
              conteudo: 'Índice HNSW com vector_cosine_ops.',
              scoreVetorial: 0.912,
              scoreLexical: 0.451,
              scoreRrf: 0.0328,
            },
          ],
        });
      }
      return jsonResponse({});
    });

    const user = userEvent.setup();
    render(<App />);

    await user.click(screen.getByRole('tab', { name: 'Busca híbrida' }));
    await user.type(screen.getByLabelText('Consulta'), 'HNSW cosseno');
    await user.click(screen.getByRole('button', { name: 'Buscar' }));

    expect(await screen.findByText('Pontuação combinada (RRF) 0.0328')).toBeInTheDocument();
    expect(screen.getByText('Vetorial 0.912')).toBeInTheDocument();
    expect(screen.getByText('Textual 0.451')).toBeInTheDocument();
  });
});
