import { useCallback, useEffect, useRef, useState, type FormEvent } from 'react';
import { ApiError, api } from '../services/api';
import type { CitacaoPersistida, Conversa, MensagemConversa } from '../types/api';
import { Icon, KnowledgeIllustration, type IconName } from './Icon';
import { TextoComTabelas } from './TextoComTabelas';
import { CATEGORIAS, ROTULOS_CATEGORIA } from '../constants/categorias';

interface ChatPanelProps {
  token: string;
}

const SUGESTOES = [
  {
    titulo: 'Resumir um tema',
    pergunta: 'Resuma os principais pontos dos meus documentos sobre ',
    icon: 'layers',
  },
  {
    titulo: 'Encontrar informações',
    pergunta: 'O que meus documentos dizem sobre ',
    icon: 'search',
  },
  {
    titulo: 'Comparar conteúdos',
    pergunta: 'Compare as informações dos meus documentos sobre ',
    icon: 'documents',
  },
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
  const campoPergunta = useRef<HTMLTextAreaElement>(null);
  const historico = useRef<HTMLDetailsElement>(null);
  const areaMensagens = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (areaMensagens.current) {
      areaMensagens.current.scrollTop = areaMensagens.current.scrollHeight;
    }
  }, [mensagens, enviando]);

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
    if (historico.current) historico.current.open = false;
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
    if (historico.current) historico.current.open = false;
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
    <section className="conversation-workspace" aria-label="Assistente com citações verificadas">
      <div className="conversation-toolbar">
        <div className="toolbar-title">
          <span className="toolbar-icon">
            <Icon name="chat" />
          </span>
          <strong>Conversa</strong>
        </div>
        <div className="toolbar-actions">
          <details className="history-menu" ref={historico}>
            <summary>
              <Icon name="history" /> Histórico
            </summary>
            <div className="history-popover">
              <div className="popover-heading">Conversas recentes</div>
              {conversas.length === 0 ? (
                <p>Suas conversas aparecerão aqui.</p>
              ) : (
                conversas.map((conv) => (
                  <button
                    key={conv.id}
                    type="button"
                    disabled={enviando}
                    className={`conversa-item ${conversaAtivaId === conv.id ? 'active' : ''}`}
                    onClick={() => void abrirConversa(conv.id)}
                  >
                    {conv.titulo}
                  </button>
                ))
              )}
            </div>
          </details>
          <button
            type="button"
            className="btn btn-secondary"
            onClick={novaConversa}
            disabled={enviando}
          >
            <Icon name="plus" /> Nova conversa
          </button>
        </div>
      </div>

      <div className="conversation-body" ref={areaMensagens} aria-live="polite">
        {mensagens.length === 0 ? (
          <div className="welcome-chat">
            <div className="welcome-art">
              <KnowledgeIllustration />
            </div>
            <div className="welcome-copy">
              <div className="eyebrow">
                <Icon name="spark" /> ASSISTENTE DOCUMENTAL
              </div>
              <h2>O que você quer descobrir?</h2>
              <p>
                Explore sua base de conhecimento com respostas fundamentadas nos seus documentos.
              </p>
            </div>
            <div className="suggestion-grid" aria-label="Sugestões de perguntas">
              {SUGESTOES.map((sug) => (
                <button
                  key={sug.titulo}
                  type="button"
                  className="suggestion-card"
                  onClick={() => {
                    setPergunta(sug.pergunta);
                    campoPergunta.current?.focus();
                  }}
                >
                  <span className="suggestion-icon">
                    <Icon name={sug.icon as IconName} />
                  </span>
                  <strong>{sug.titulo}</strong>
                  <span>
                    Preparar pergunta <Icon name="arrow" />
                  </span>
                </button>
              ))}
            </div>
          </div>
        ) : (
          <div className="message-list">
            {mensagens.map((msg) => (
              <article
                key={msg.id}
                className={`msg ${msg.papel === 'USUARIO' ? 'msg-user' : 'msg-ai'}`}
              >
                <div className="msg-role">{msg.papel === 'USUARIO' ? 'Você' : 'Assistente'}</div>
                {msg.papel === 'ASSISTENTE' ? (
                  <TextoComTabelas texto={msg.conteudo} />
                ) : (
                  <p className="msg-text">{msg.conteudo}</p>
                )}
                {msg.papel === 'ASSISTENTE' && renderCitacoes(msg.citacoes)}
              </article>
            ))}
            {enviando && (
              <div className="thinking" role="status">
                <Icon name="spark" /> Consultando seus documentos...
              </div>
            )}
          </div>
        )}
      </div>
      <div className="composer-area">
        {erro && (
          <div className="alert alert-error" role="alert">
            {erro}
          </div>
        )}
        {ultimoPolicyGate && (
          <div className="alert alert-warning" role="status">
            Não encontramos evidências suficientes para sustentar a resposta.
          </div>
        )}
        <form className="composer-box" onSubmit={handleSubmit}>
          <label className="sr-only" htmlFor="chat-pergunta">
            Sua pergunta
          </label>
          <textarea
            id="chat-pergunta"
            ref={campoPergunta}
            placeholder="Faça uma pergunta sobre seus documentos..."
            value={pergunta}
            onChange={(e) => setPergunta(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === 'Enter' && !e.shiftKey && !e.nativeEvent.isComposing) {
                e.preventDefault();
                void enviarPergunta(pergunta);
              }
            }}
          />
          <div className="composer-bottom">
            <div className="category-control">
              <Icon name="layers" />
              <label htmlFor="chat-categoria">Categoria</label>
              <select
                id="chat-categoria"
                value={categoria}
                onChange={(e) => setCategoria(e.target.value)}
              >
                <option value="">Todas</option>
                {CATEGORIAS.map((cat) => (
                  <option key={cat} value={cat}>
                    {ROTULOS_CATEGORIA[cat]}
                  </option>
                ))}
              </select>
            </div>
            <button
              type="submit"
              className="btn btn-primary send-button"
              disabled={enviando || !pergunta.trim()}
            >
              {enviando ? 'Consultando...' : 'Perguntar'} <Icon name="send" />
            </button>
          </div>
        </form>
        <p className="composer-hint">Tecla Enter para enviar · Shift + Enter para nova linha</p>
      </div>
    </section>
  );
}
