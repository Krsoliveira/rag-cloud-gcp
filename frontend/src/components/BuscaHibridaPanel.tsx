import { useState, type FormEvent } from 'react';
import { ApiError, api } from '../services/api';
import type { ResultadoBuscaChunk } from '../types/api';
import { Icon } from './Icon';
import { CATEGORIAS, ROTULOS_CATEGORIA } from '../constants/categorias';

interface BuscaHibridaPanelProps {
  token: string;
}

export function BuscaHibridaPanel({ token }: BuscaHibridaPanelProps) {
  const [pergunta, setPergunta] = useState('');
  const [categoria, setCategoria] = useState('');
  const [topK, setTopK] = useState(8);
  const [resultados, setResultados] = useState<ResultadoBuscaChunk[] | null>(null);
  const [buscando, setBuscando] = useState(false);
  const [erro, setErro] = useState<string | null>(null);

  async function handleSubmit(event: FormEvent) {
    event.preventDefault();
    setErro(null);
    if (!pergunta.trim()) {
      setErro('Digite uma consulta para executar a busca híbrida.');
      return;
    }

    setBuscando(true);
    try {
      const res = await api.buscarHibrido(token, {
        pergunta: pergunta.trim(),
        categoria: categoria || undefined,
        topK,
      });
      setResultados(res.resultados);
    } catch (err) {
      setErro(err instanceof ApiError ? err.message : 'Erro ao executar a busca híbrida.');
    } finally {
      setBuscando(false);
    }
  }

  return (
    <section className="card" aria-labelledby="busca-heading">
      <div className="section-heading">
        <span className="section-icon">
          <Icon name="search" />
        </span>
        <h2 id="busca-heading" className="card-title">
          Consultar trechos
        </h2>
      </div>
      <p className="card-subtitle">
        Pesquise por palavras ou significado nos seus documentos. Os resultados mostram as
        pontuações de cada método.
      </p>

      {erro && (
        <div className="alert alert-error" role="alert">
          {erro}
        </div>
      )}

      <form className="search-form" onSubmit={handleSubmit} noValidate>
        <div className="field">
          <label htmlFor="busca-pergunta">Consulta</label>
          <input
            id="busca-pergunta"
            className="input"
            type="text"
            placeholder="Ex.: autenticação no Cloud Run"
            value={pergunta}
            onChange={(e) => setPergunta(e.target.value)}
          />
        </div>

        <div className="field">
          <label htmlFor="busca-categoria">Categoria</label>
          <select
            id="busca-categoria"
            className="select"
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

        <div className="field">
          <label htmlFor="busca-topk">Resultados</label>
          <select
            id="busca-topk"
            className="select tabular-nums"
            value={topK}
            onChange={(e) => setTopK(Number(e.target.value))}
          >
            <option value={3}>3</option>
            <option value={5}>5</option>
            <option value={8}>8</option>
            <option value={12}>12</option>
          </select>
        </div>

        <button type="submit" className="btn btn-primary" disabled={buscando}>
          {buscando ? 'Buscando...' : 'Buscar'}
        </button>
      </form>

      {buscando && (
        <div style={{ marginTop: '20px' }}>
          <div className="skeleton" />
          <div className="skeleton" />
        </div>
      )}

      {!buscando && resultados === null && (
        <div className="empty-state">
          <p>Informe termos ou perguntas acima para consultar os resultados da busca.</p>
        </div>
      )}

      {!buscando && resultados !== null && resultados.length === 0 && (
        <div className="empty-state">
          <p>Nenhum trecho encontrado para essa consulta e filtro.</p>
          {categoria && (
            <button
              type="button"
              className="btn btn-secondary btn-sm"
              onClick={() => setCategoria('')}
            >
              Limpar filtro de categoria
            </button>
          )}
        </div>
      )}

      {!buscando && resultados && resultados.length > 0 && (
        <div className="results-list">
          {resultados.map((item, idx) => (
            <article key={item.chunkId} className="chunk-card" style={{ marginBottom: 0 }}>
              <div className="score-bar">
                <span className="badge badge-accent tabular-nums">#{idx + 1}</span>
                <span className="badge badge-success tabular-nums">
                  Pontuação combinada (RRF) {item.scoreRrf.toFixed(4)}
                </span>
                <span className="badge badge-neutral tabular-nums">
                  Vetorial {item.scoreVetorial.toFixed(3)}
                </span>
                <span className="badge badge-neutral tabular-nums">
                  Textual {item.scoreLexical.toFixed(3)}
                </span>
                <span className="badge badge-neutral">{item.categoria}</span>
              </div>
              <div className="chunk-meta">
                {item.secao && <strong>{item.secao}</strong>}
                {item.paginaInicio != null && (
                  <span className="tabular-nums">Pág. {item.paginaInicio}</span>
                )}
                <span className="mono">{item.chunkId.slice(0, 8)}</span>
              </div>
              <p className="chunk-body">{item.conteudo}</p>
            </article>
          ))}
        </div>
      )}
    </section>
  );
}
