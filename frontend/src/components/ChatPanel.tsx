import { useCallback, useEffect, useState, type FormEvent } from 'react';
import { ApiError, api } from '../services/api';
import type { CitacaoPersistida, Conversa, MensagemConversa } from '../types/api';

interface ChatPanelProps {
  token: string;
}

const CATEGORIAS = ['geral', 'estudos', 'arquitetura', 'nuvem', 'pessoal'];

const SUGESTOES = [
  'Como autenticar Cloud Run sem chaves JSON estáticas?',
  'Como funciona a busca híbrida com HNSW e RRF no pgvector?',
  'Quais são as principais recomendações de segurança de upload?',
];

export function ChatPanel({ token }: ChatPanelProps) {
  const [conversas, setConversas] = useState<Conversa[]>([]);
  const [conversaAtivaId, setConversaAtivaId] = useState<string | null>(null);
  const [mensagens, setMensagens] = useState<MensagemConversa[]>([]);
  const [pergunta, setPergunta] = useState('');
  const [categoria, setCategoria] = useState('');
  const [enviando, setEnviando] = useState(false);
  const [erro, setErro] = useState<string | null>(null);
  const [ultimoPolicyGate, setUltimoPolicyGate] = useState<boolean | null>(null);

  const carregarConversas = useCallback(async () => {
    try {
      const res = await api.listarConversas(token, 0, 20);
      setConversas(res.itens);
    } catch {
      // Lista de conversas é auxiliar; erro de chat é exibido inline.
    }
  }, [token]);

  useEffect(() => {
    void carregarConversas();
  }, [carregarConversas]);

  async function abrirConversa(conversaId: string) {
    setConversaAtivaId(conversaId);
    setErro(null);
    setUltimoPolicyGate(null);
    try {
      const lista = await api.listarMensagens(token, conversaId);
      setMensagens(lista);
    } catch (err) {
      setErro(err instanceof ApiError ? err.message : 'Erro ao carregar mensagens da conversa.');
    }
  }

  function novaConversa() {
    setConversaAtivaId(null);
    setMensagens([]);
    setErro(null);
    setUltimoPolicyGate(null);
  }

  async function enviarPergunta(texto: string) {
    const limpa = texto.trim();
    if (!limpa || enviando) return;
    setErro(null);
    setEnviando(true);

    const otimistaUser: MensagemConversa = {
      id: `tmp-u-${Date.now()}`,
      conversaId: conversaAtivaId ?? 'nova',
      usuarioId: 'me',
      papel: 'USUARIO',
      conteudo: limpa,
      citacoes: [],
      criadoEm: new Date().toISOString(),
    };
    setMensagens((prev) => [...prev, otimistaUser]);
    setPergunta('');

    try {
      const resp = await api.conversar(token, {
        conversaId: conversaAtivaId ?? undefined,
        pergunta: limpa,
        categoria: categoria || undefined,
        topK: 5,
      });
      setConversaAtivaId(resp.conversaId);
      setUltimoPolicyGate(!resp.evidenciaSuficiente);

      const msgAi: MensagemConversa = {
        id: `tmp-a-${Date.now()}`,
        conversaId: resp.conversaId,
        usuarioId: 'me',
        papel: 'ASSISTENTE',
        conteudo: resp.resposta,
        citacoes: resp.citacoes,
        criadoEm: new Date().toISOString(),
      };
      setMensagens((prev) => [...prev, msgAi]);
      await carregarConversas();
    } catch (err) {
      setMensagens((prev) => prev.filter((m) => m.id !== otimistaUser.id));
      setPergunta(limpa);
      setErro(err instanceof ApiError ? err.message : 'Não foi possível gerar a resposta.');
    } finally {
      setEnviando(false);
    }
  }

  function handleSubmit(event: FormEvent) {
    event.preventDefault();
    void enviarPergunta(pergunta);
  }

  function renderCitacoes(citacoes: CitacaoPersistida[]) {
    if (!citacoes || citacoes.length === 0) return null;
    return (
      <div className="citations-grid" aria-label="Fontes citadas">
        {citacoes.map((c) => (
          <div key={c.chunkId} className="citation-card">
            <div className="citation-meta">
              <span className="badge badge-accent mono">{c.chunkId.slice(0, 8)}</span>
              {c.secao && <span>{c.secao}</span>}
              {c.paginaInicio != null && (
                <span className="tabular-nums">Pág. {c.paginaInicio}</span>
              )}
            </div>
            <p className="msg-text">{c.trecho}</p>
          </div>
        ))}
      </div>
    );
  }

  return (
    <div className="chat-layout">
      <aside className="card" aria-label="Conversas recentes">
        <button
          type="button"
          className="btn btn-primary"
          style={{ width: '100%' }}
          onClick={novaConversa}
        >
          Nova conversa
        </button>

        <div className="sidebar-list">
          {conversas.length === 0 ? (
            <p className="brand-subtitle" style={{ margin: '8px 0 0' }}>
              Suas conversas aparecerão aqui.
            </p>
          ) : (
            conversas.map((conv) => (
              <button
                key={conv.id}
                type="button"
                className={`conversa-item ${conversaAtivaId === conv.id ? 'active' : ''}`}
                onClick={() => void abrirConversa(conv.id)}
              >
                {conv.titulo}
              </button>
            ))
          )}
        </div>
      </aside>

      <section className="card chat-panel" aria-labelledby="chat-heading">
        <header className="chat-header">
          <div>
            <h2 id="chat-heading" className="card-title" style={{ marginBottom: 0 }}>
              Assistente RAG com citações verificadas
            </h2>
            <div className="brand-subtitle">
              Respostas renderizadas em texto seguro — zero HTML vindo do modelo.
            </div>
          </div>

          <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
            <label htmlFor="chat-categoria" className="brand-subtitle" style={{ fontWeight: 600 }}>
              Categoria:
            </label>
            <select
              id="chat-categoria"
              className="select"
              style={{ width: 'auto' }}
              value={categoria}
              onChange={(e) => setCategoria(e.target.value)}
            >
              <option value="">Todas</option>
              {CATEGORIAS.map((cat) => (
                <option key={cat} value={cat}>
                  {cat}
                </option>
              ))}
            </select>
          </div>
        </header>

        {erro && (
          <div className="alert alert-error" role="alert">
            {erro}
          </div>
        )}

        {ultimoPolicyGate && (
          <div className="alert alert-warning" role="status">
            Policy gate acionado: não foram encontradas evidências mínimas na base para sustentar a
            resposta.
          </div>
        )}

        <div className="chat-messages" aria-live="polite">
          {mensagens.length === 0 ? (
            <div className="empty-state">
              <p>
                Faça uma pergunta sobre seus documentos indexados. As respostas incluem citações
                auditáveis aos trechos recuperados.
              </p>
              <div className="chips" style={{ justifyContent: 'center' }}>
                {SUGESTOES.map((sug) => (
                  <button
                    key={sug}
                    type="button"
                    className="btn btn-secondary btn-sm"
                    onClick={() => void enviarPergunta(sug)}
                  >
                    {sug}
                  </button>
                ))}
              </div>
            </div>
          ) : (
            mensagens.map((msg) => (
              <article
                key={msg.id}
                className={`msg ${msg.papel === 'USUARIO' ? 'msg-user' : 'msg-ai'}`}
              >
                <div className="msg-role">{msg.papel === 'USUARIO' ? 'Você' : 'Assistente'}</div>
                <p className="msg-text">{msg.conteudo}</p>
                {msg.papel === 'ASSISTENTE' && renderCitacoes(msg.citacoes)}
              </article>
            ))
          )}
        </div>

        <form className="chat-composer" onSubmit={handleSubmit} noValidate>
          <div className="composer-row">
            <div className="field" style={{ flex: 1 }}>
              <label htmlFor="chat-pergunta">Sua pergunta</label>
              <textarea
                id="chat-pergunta"
                className="textarea"
                placeholder="Pergunte com base nos seus documentos..."
                value={pergunta}
                onChange={(e) => setPergunta(e.target.value)}
                onKeyDown={(e) => {
                  if (e.key === 'Enter' && !e.shiftKey) {
                    e.preventDefault();
                    void enviarPergunta(pergunta);
                  }
                }}
              />
            </div>
            <button type="submit" className="btn btn-primary" disabled={enviando}>
              {enviando ? 'Consultando...' : 'Perguntar'}
            </button>
          </div>
        </form>
      </section>
    </div>
  );
}
